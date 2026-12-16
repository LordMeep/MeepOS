package de.lordmeep.meep;

import java.lang.reflect.Field;

import de.lordmeep.meep.data.MeepConfig;
import de.lordmeep.meep.data.MeepData;
import de.lordmeep.meep.screen.MeepPauseScreen;
import de.lordmeep.meep.screen.MeepTitleScreen;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

public final class MeepOS implements ClientModInitializer {

    private static Field showPauseMenuField;

    private Vec3 lastPos;
    private Level lastLevel;
    private boolean wasDead, inWorld;
    private int saveTimer;

    @Override
    public void onInitializeClient() {
        // Begleit-Mods (Meepedia & Co.) anmelden
        for (var ep : net.fabricmc.loader.api.FabricLoader.getInstance().getEntrypointContainers("meepos", de.lordmeep.meep.api.MeepOSPlugin.class)) {
            try {
                ep.getEntrypoint().register(de.lordmeep.meep.api.MeepCompanions.instance());
            } catch (Throwable t) {
                System.err.println("[MeepOS] Begleit-Mod " + ep.getProvider().getMetadata().getId() + " konnte sich nicht anmelden: " + t);
            }
        }
        MeepConfig.load(FabricLoader.getInstance().getConfigDir());
        de.lordmeep.meep.data.Accounts.load(FabricLoader.getInstance().getConfigDir());
        MeepData.load(FabricLoader.getInstance().getConfigDir());
        try {
            showPauseMenuField = PauseScreen.class.getDeclaredField("showPauseMenu");
            showPauseMenuField.setAccessible(true);
        } catch (ReflectiveOperationException e) {
            showPauseMenuField = null;
        }

        ClientPlayConnectionEvents.JOIN.register((handler, sender, mc) -> {
            de.lordmeep.meep.screen.MeepSplash.skip(); // schon gespielt: beim Verlassen kein „Press any key“ mehr
            onJoin(mc);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
            if (inWorld) MeepData.endSession();
            de.lordmeep.meep.data.ServerPacks.onLeave(mc);
            inWorld = false;
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
            MeepData.save();
            de.lordmeep.meep.data.ServerPacks.onStop(mc);
        });
        ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> MeepData.addMined());
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientTickEvents.END_CLIENT_TICK.register(de.lordmeep.meep.screen.MeepReload::tick);
        ClientTickEvents.END_CLIENT_TICK.register(de.lordmeep.meep.data.ScreenshotTags::tick);
        de.lordmeep.meep.data.Reminders.load(FabricLoader.getInstance().getConfigDir());
        ClientTickEvents.END_CLIENT_TICK.register(de.lordmeep.meep.data.Reminders::tick);
        de.lordmeep.meep.data.Calendar.load(FabricLoader.getInstance().getConfigDir());
        de.lordmeep.meep.data.Inbox.load(FabricLoader.getInstance().getConfigDir());
        de.lordmeep.meep.screen.ReminderCards.load();
        de.lordmeep.meep.data.HudLayout.load(FabricLoader.getInstance().getConfigDir());
        ClientTickEvents.END_CLIENT_TICK.register(de.lordmeep.meep.data.Calendar::tick);
        de.lordmeep.meep.screen.TimerOverlay.init();
        // Meep Console: Strg + Taste (Standard K), ingame und in jedem Screen
        CONSOLE_KEY = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(new net.minecraft.client.KeyMapping(
                "key.meepos.console", com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD, com.mojang.blaze3d.platform.InputConstants.KEY_K, MEEP_CATEGORY));
        NOTES_KEY = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.registerKeyMapping(new net.minecraft.client.KeyMapping(
                "key.meepos.notes", com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD, com.mojang.blaze3d.platform.InputConstants.KEY_N, MEEP_CATEGORY));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (NOTES_KEY.consumeClick()) {
                if (mc.gui.screen() == null) {
                    // gerade ein Screenshot gemacht? Dann genau den öffnen
                    String shot = de.lordmeep.meep.screen.ShotToast.activeName();
                    de.lordmeep.meep.screen.MeepNotesScreen.open(shot != null ? "screenshots" : null, shot);
                }
            }
            // Selbst abfragen statt consumeClick: teilt sich die Taste mit einer anderen Mod (z. B. Iris auf K),
            // bekommt sonst nur eine der beiden den Klick
            while (CONSOLE_KEY.consumeClick()) {
            }
            var bound = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper.getBoundKeyOf(CONSOLE_KEY);
            boolean down = bound.getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYBOARD && bound.getValue() > 0
                    && com.mojang.blaze3d.platform.InputConstants.isKeyDown(bound.getValue());
            if (down && !consoleKeyWasDown && mc.gui.screen() == null && ctrlDown()) de.lordmeep.meep.screen.MeepConsoleScreen.open();
            consoleKeyWasDown = down;
            de.lordmeep.meep.screen.TimerOverlay.tick(mc);
            de.lordmeep.meep.screen.Vibes.tick(mc);
            de.lordmeep.meep.screen.Transition.tick();
            de.lordmeep.meep.screen.MeepConsoleScreen.tickSnapshot();
        });
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("meepos", "timers"), (g, delta) -> {
                    if (Minecraft.getInstance().gui.screen() != null) return;
                    // Absturzsicherung: ein Fehler in einer Einblendung darf nie das Spiel beenden
                    hudSafe("timers", () -> de.lordmeep.meep.screen.TimerOverlay.render(g, null, -1, -1));
                    hudSafe("console_dock", () -> de.lordmeep.meep.screen.MeepConsoleScreen.renderDocked(g, null, -1, -1));
                    hudSafe("shot", () -> de.lordmeep.meep.screen.ShotToast.render(g, null, -1, -1));
                    hudSafe("toast", () -> de.lordmeep.meep.screen.MeepToast.render(g));
                });
        // Reload-Kasten: im Spiel über dem HUD, sonst über dem jeweiligen Screen
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
                net.minecraft.resources.Identifier.fromNamespaceAndPath("meepos", "reload_toast"), (g, delta) -> {
                    if (Minecraft.getInstance().gui.screen() == null) hudSafe("reload", () -> de.lordmeep.meep.screen.MeepReload.render(g));
                });
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            // Fabric setzt die Events eines Screens bei jedem init zurück – also jedes Mal neu anmelden
            {
                net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterExtract(screen).register((s, g, mx, my, delta) -> {
                    hudSafe("reload", () -> de.lordmeep.meep.screen.MeepReload.render(g));
                    hudSafe("timers", () -> de.lordmeep.meep.screen.TimerOverlay.render(g, s, mx, my));
                    hudSafe("console_dock", () -> de.lordmeep.meep.screen.MeepConsoleScreen.renderDocked(g, s, mx, my));
                    hudSafe("shot", () -> de.lordmeep.meep.screen.ShotToast.render(g, s, mx, my));
                    hudSafe("toast", () -> de.lordmeep.meep.screen.MeepToast.render(g));
                });
                net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents.allowKeyPress(screen).register((s, e) -> {
                    if (!(s instanceof de.lordmeep.meep.screen.MeepConsoleScreen) && e.hasControlDown() && isConsoleKey(e)) {
                        de.lordmeep.meep.screen.MeepConsoleScreen.open();
                        return false;
                    }
                    return true;
                });
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).register(
                        (s, e) -> !(de.lordmeep.meep.screen.ShotToast.click(s, e) || de.lordmeep.meep.screen.TimerOverlay.click(s, e)
                                || de.lordmeep.meep.screen.MeepConsoleScreen.dockClick(s, e)));
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseDrag(screen).register(
                        (s, e, dx, dy) -> !de.lordmeep.meep.screen.TimerOverlay.drag(s, e));
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseRelease(screen).register(
                        (s, e) -> !de.lordmeep.meep.screen.TimerOverlay.release());
            }
        });
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide() && inWorld && hand == net.minecraft.world.InteractionHand.MAIN_HAND) {
                boolean sneakItem = player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty());
                if (!sneakItem) countInteraction(level.getBlockState(hit.getBlockPos()));
            }
            return net.minecraft.world.InteractionResult.PASS;
        });
    }

    /** Vom Mixin aufgerufen: Vanilla-Titel- und Pausemenü durch die Meep-Versionen ersetzen. */
    /** Screen, zu dem nach dem Schließen von Blockwrapped zurückgekehrt wird (nur wenn aus einem Meep-Menü geöffnet). */
    private static Screen returnAfterWrapped;

    public static void returnAfterWrapped(Screen screen) {
        returnAfterWrapped = screen;
    }

    private static boolean isWrapped(Screen s) {
        return s != null && s.getClass().getName().startsWith("de.lordmeep.blockwrapped.");
    }

    public static final net.minecraft.client.KeyMapping.Category MEEP_CATEGORY = net.minecraft.client.KeyMapping.Category.register(
            net.minecraft.resources.Identifier.fromNamespaceAndPath("meepos", "main"));
    private static net.minecraft.client.KeyMapping CONSOLE_KEY, NOTES_KEY;

    public static boolean isNotesKey(net.minecraft.client.input.KeyEvent e) {
        return NOTES_KEY != null && !NOTES_KEY.isUnbound() && NOTES_KEY.matches(e);
    }
    private static boolean consoleKeyWasDown;

    /** Taste der Konsole (mit Strg) – auch aus Screens heraus. */
    public static boolean isConsoleKey(net.minecraft.client.input.KeyEvent e) {
        return CONSOLE_KEY != null && !CONSOLE_KEY.isUnbound() && CONSOLE_KEY.matches(e);
    }

    static boolean ctrlDown() {
        return com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_LCONTROL)
                || com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_RCONTROL);
    }

    private static boolean vanillaOnce;
    private static final java.util.Set<String> HUD_OFF = new java.util.HashSet<>();

    /** Einblendung zeichnen; wirft sie einen Fehler, wird sie für diese Sitzung abgeschaltet statt das Spiel abstürzen zu lassen. */
    /** Debug-Ausgabe, nur im Entwicklermodus. */
    /** Links für Settings › About › Community – leer = „Coming soon“. */
    public static final String MODRINTH_URL = "https://modrinth.com/mod/meepos";
    public static final String GITHUB_URL = "https://github.com/LordMeep/MeepOS";
    public static final String DISCORD_URL = "https://discord.com/invite/yN6YUmFx4h";
    public static final String SUPPORT_URL = "https://buymeacoffee.com/lordmeep";
    /** Ziel für das Feedback-Formular (eigene Zwischenstation, z. B. Cloudflare Worker) – leer = Senden noch aus. */
    public static final String FEEDBACK_ENDPOINT = "https://feedback.meepos.org";

    public static void debug(String msg) {
        if (MeepConfig.devMode) System.out.println("[MeepOS/debug] " + msg);
    }

    private static void hudSafe(String name, Runnable r) {
        if (HUD_OFF.contains(name)) return;
        try {
            r.run();
        } catch (Throwable t) {
            HUD_OFF.add(name);
            if (MeepConfig.devMode) de.lordmeep.meep.screen.MeepToast.show("bug", "MeepOS: \"" + name + "\" turned off", t.getClass().getSimpleName() + " – see latest.log");
            System.err.println("[Meep] Einblendung \"" + name + "\" abgeschaltet nach Fehler:");
            t.printStackTrace();
        }
    }

    /** Den nächsten Screen nicht ersetzen (z. B. „Open advanced settings“). */
    public static void showVanillaOnce() {
        vanillaOnce = true;
    }

    public static Screen replace(Screen screen) {
        if (screen != null && !(screen instanceof de.lordmeep.meep.screen.MeepScreen) && de.lordmeep.meep.screen.ScreenGuard.isBroken(screen.getClass()))
            return screen; // Meep-Version ist in dieser Sitzung schon einmal abgestürzt: vanilla lassen
        Screen r = replaceInner(screen);
        if (r != screen && r instanceof de.lordmeep.meep.screen.MeepScreen ms && screen != null && !(screen instanceof de.lordmeep.meep.screen.MeepScreen))
            ms.vanillaFallback = screen;
        return r;
    }

    private static Screen replaceInner(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        if (vanillaOnce && screen != null) {
            vanillaOnce = false;
            return screen;
        }
        if (screen == null && returnAfterWrapped != null && isWrapped(mc.gui.screen())) {
            Screen back = returnAfterWrapped;
            returnAfterWrapped = null;
            return back;
        }
        if (!isWrapped(screen)) returnAfterWrapped = null;
        if (!MeepConfig.replaceMenus) return screen;
        if (mc.hasShiftDown()) return screen; // Shift = Vanilla-Screen
        // setScreen(null) ohne Welt baut intern einen Vanilla-TitleScreen (z. B. beim Schließen von Wrapped)
        if (screen == null) return mc.level != null ? null
                : de.lordmeep.meep.screen.ScreenGuard.isBroken(TitleScreen.class) ? new TitleScreen() : new MeepTitleScreen();
        try {
            if (screen.getClass() == TitleScreen.class) return new MeepTitleScreen();
            if (screen.getClass() == net.minecraft.client.gui.screens.debug.DebugOptionsScreen.class && MeepConfig.modernDebugOptions)
                return new de.lordmeep.meep.screen.MeepDebugOptionsScreen(null);
            if (screen.getClass() == PauseScreen.class && showsPauseMenu((PauseScreen) screen)) return new MeepPauseScreen();
            if (screen.getClass() == net.minecraft.client.gui.screens.DisconnectedScreen.class) {
                var acc = (de.lordmeep.meep.mixin.DisconnectedScreenAccessor) screen;
                var cur = mc.getCurrentServer();
                String name = null, address = null;
                if (cur != null && cur.ip != null && !cur.isLan()) {
                    name = cur.name;
                    address = cur.ip;
                } else {
                    MeepData.LastPlayed lp = MeepData.last();
                    if (lp != null && lp.server() && System.currentTimeMillis() - lp.time() < 30_000L) {
                        name = lp.name();
                        address = lp.address();
                    }
                }
                var details = acc.meep$details();
                return new de.lordmeep.meep.screen.MeepDisconnectedScreen(acc.meep$parent(), screen.getTitle(),
                        details == null ? null : details.reason(), acc.meep$buttonText(), name, address);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.worldselection.SelectWorldScreen.class) {
                return new de.lordmeep.meep.screen.MeepSingleplayerScreen(((de.lordmeep.meep.mixin.SelectWorldScreenAccessor) screen).meep$lastScreen());
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.class) {
                return new de.lordmeep.meep.screen.MeepCreateWorldScreen((net.minecraft.client.gui.screens.worldselection.CreateWorldScreen) screen);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.options.OptionsScreen.class) {
                return new de.lordmeep.meep.screen.MeepSettingsScreen((net.minecraft.client.gui.screens.options.OptionsScreen) screen);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.WorldOptionsScreen.class) {
                return new de.lordmeep.meep.screen.MeepWorldOptionsScreen((net.minecraft.client.gui.screens.WorldOptionsScreen) screen);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.options.OnlineOptionsScreen.class) {
                return de.lordmeep.meep.screen.MeepAboutPageScreen.online((net.minecraft.client.gui.screens.options.OnlineOptionsScreen) screen);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.telemetry.TelemetryInfoScreen.class) {
                return de.lordmeep.meep.screen.MeepAboutPageScreen.telemetry((net.minecraft.client.gui.screens.telemetry.TelemetryInfoScreen) screen);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.CreditsAndAttributionScreen.class) {
                return de.lordmeep.meep.screen.MeepAboutPageScreen.credits((net.minecraft.client.gui.screens.CreditsAndAttributionScreen) screen);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.AccessibilityOnboardingScreen.class) {
                return new de.lordmeep.meep.screen.MeepWelcomeScreen(((de.lordmeep.meep.mixin.OnboardingScreenAccessor) screen).meep$onClose());
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.multiplayer.SafetyScreen.class) {
                return de.lordmeep.meep.screen.MeepPromptScreen.of((net.minecraft.client.gui.screens.multiplayer.SafetyScreen) screen);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.ConfirmLinkScreen.class) {
                return de.lordmeep.meep.screen.MeepPromptScreen.of((net.minecraft.client.gui.screens.ConfirmLinkScreen) screen);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.ConfirmScreen.class) {
                return de.lordmeep.meep.screen.MeepPromptScreen.of((net.minecraft.client.gui.screens.ConfirmScreen) screen);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.BackupConfirmScreen.class) {
                return de.lordmeep.meep.screen.MeepPromptScreen.of((net.minecraft.client.gui.screens.BackupConfirmScreen) screen);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.worldselection.ConfirmExperimentalFeaturesScreen.class) {
                return de.lordmeep.meep.screen.MeepPromptScreen.of((net.minecraft.client.gui.screens.worldselection.ConfirmExperimentalFeaturesScreen) screen);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.advancements.AdvancementsScreen.class) {
                return new de.lordmeep.meep.screen.MeepAdvancementsScreen(((de.lordmeep.meep.mixin.AdvancementsScreenAccessor) screen).meep$lastScreen());
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.social.SocialInteractionsScreen.class) {
                return new de.lordmeep.meep.screen.MeepSocialScreen(((de.lordmeep.meep.mixin.SocialScreenAccessor) screen).meep$lastScreen());
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.achievement.StatsScreen.class) {
                return new de.lordmeep.meep.screen.MeepStatsScreen(((de.lordmeep.meep.mixin.StatsScreenAccessor) screen).meep$lastScreen());
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.CreateFlatWorldScreen.class) {
                return new de.lordmeep.meep.screen.MeepFlatWorldScreen((net.minecraft.client.gui.screens.CreateFlatWorldScreen) screen);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.CreateBuffetWorldScreen.class) {
                return new de.lordmeep.meep.screen.MeepBiomeScreen((net.minecraft.client.gui.screens.CreateBuffetWorldScreen) screen);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.worldselection.ExperimentsScreen.class) {
                return new de.lordmeep.meep.screen.MeepExperimentsScreen((net.minecraft.client.gui.screens.worldselection.ExperimentsScreen) screen);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.packs.PackSelectionScreen.class
                    && screen.getTitle().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                    && ("dataPack.title".equals(tc.getKey()) || "resourcePack.title".equals(tc.getKey()))) {
                return new de.lordmeep.meep.screen.MeepDataPacksScreen((net.minecraft.client.gui.screens.packs.PackSelectionScreen) screen,
                        "resourcePack.title".equals(tc.getKey()));
            }
            if (screen.getClass().getName().equals("com.terraformersmc.modmenu.gui.ModsScreen")) {
                return de.lordmeep.meep.screen.MeepModsScreen.fromModMenu(screen);
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.options.InWorldGameRulesScreen.class) {
                var acc = (de.lordmeep.meep.mixin.InWorldGameRulesAccessor) screen;
                return new de.lordmeep.meep.screen.MeepGameRulesScreen(acc.meep$lastScreen(), acc.meep$connection());
            }
            if (screen.getClass() == net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class) {
                return new de.lordmeep.meep.screen.MeepMultiplayerScreen(lastScreen(screen));
            }
        } catch (Throwable t) {
            System.err.println("[Meep] Screen konnte nicht ersetzt werden: " + t);
        }
        return screen;
    }

    private static java.lang.reflect.Field lastScreenField;

    /** Elternscreen des Vanilla-Multiplayer-Screens (für „Zurück“). */
    private static Screen lastScreen(Screen screen) {
        try {
            if (lastScreenField == null) {
                lastScreenField = net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen.class.getDeclaredField("lastScreen");
                lastScreenField.setAccessible(true);
            }
            return (Screen) lastScreenField.get(screen);
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean showsPauseMenu(PauseScreen screen) {
        try {
            return showPauseMenuField == null || showPauseMenuField.getBoolean(screen);
        } catch (IllegalAccessException e) {
            return true;
        }
    }

    private void onJoin(Minecraft mc) {
        inWorld = true;
        lastPos = null;
        wasDead = false;
        if (mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null) {
            var server = mc.getSingleplayerServer();
            String levelId = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName().toString();
            MeepData.startSession(false, levelId, server.getWorldData().getLevelName(), "");
        } else {
            ServerData sd = mc.getCurrentServer();
            String ip = sd == null || sd.ip == null ? "" : sd.ip.trim();
            String name = sd == null || sd.name == null || sd.name.isBlank() ? ip : sd.name;
            if (!ip.isEmpty()) MeepData.startSession(true, ip, name, ip);
            de.lordmeep.meep.data.ServerPacks.onJoin(mc, ip);
        }
    }

    private static void countInteraction(net.minecraft.world.level.block.state.BlockState state) {
        var b = state.getBlock();
        if (b instanceof net.minecraft.world.level.block.ChestBlock || b instanceof net.minecraft.world.level.block.EnderChestBlock
                || b instanceof net.minecraft.world.level.block.BarrelBlock || b instanceof net.minecraft.world.level.block.ShulkerBoxBlock) {
            MeepData.count(MeepData.CHESTS, 1);
            return;
        }
        boolean door = (b instanceof net.minecraft.world.level.block.DoorBlock d && d.type().canOpenByHand())
                || (b instanceof net.minecraft.world.level.block.TrapDoorBlock && b != net.minecraft.world.level.block.Blocks.IRON_TRAPDOOR)
                || b instanceof net.minecraft.world.level.block.FenceGateBlock;
        var open = net.minecraft.world.level.block.state.properties.BlockStateProperties.OPEN;
        if (door && state.hasProperty(open) && !state.getValue(open)) MeepData.count(MeepData.DOORS, 1);
    }

    private static java.lang.reflect.Field bitingField;
    static {
        try {
            bitingField = net.minecraft.world.entity.projectile.FishingHook.class.getDeclaredField("biting");
            bitingField.setAccessible(true);
        } catch (Exception e) {
            bitingField = null;
        }
    }
    private long tickCount, lastBiteTick = -1000;
    private boolean hookWasPresent, wasOnGround = true;

    private void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (!inWorld || p == null || mc.level == null || mc.isPaused()) return;
        MeepData.addTick();

        Vec3 pos = p.position();
        if (lastPos != null && lastLevel == mc.level) {
            double d = pos.distanceTo(lastPos);
            if (d < 12) MeepData.addCm(Math.round(d * 100));
        }
        lastPos = pos;
        lastLevel = mc.level;

        tickCount++;
        // Sprünge: vom Boden abgehoben, während Springen gedrückt ist
        boolean onGround = p.onGround();
        if (wasOnGround && !onGround && p.getDeltaMovement().y > 0.3 && mc.options.keyJump.isDown() && !p.getAbilities().flying) {
            MeepData.count(MeepData.JUMPS, 1);
        }
        wasOnGround = onGround;
        // Fische: Haken verschwindet kurz nach einem Anbiss
        var hook = p.fishing;
        if (hook != null && bitingField != null) {
            try {
                if (bitingField.getBoolean(hook)) lastBiteTick = tickCount;
            } catch (IllegalAccessException ignored) {
            }
        }
        if (hook == null && hookWasPresent && tickCount - lastBiteTick < 30) {
            MeepData.count(MeepData.FISH, 1);
            lastBiteTick = -1000;
        }
        hookWasPresent = hook != null;

        boolean dead = p.isDeadOrDying();
        if (dead && !wasDead) {
            MeepData.addDeath();
            if (MeepConfig.deathPoint) {
                int dx = p.getBlockX(), dy = p.getBlockY(), dz = p.getBlockZ();
                String dim = p.level().dimension().identifier().getPath().replace('_', ' ');
                boolean saved = de.lordmeep.meep.data.QuickNotes.addWaypoint("Died here #death", dx, dy, dz, null);
                de.lordmeep.meep.screen.MeepToast.show("skull", "You died at " + dx + " " + dy + " " + dz,
                        dim + (saved ? " · saved to Meep Notes" : ""));
            }
        }
        wasDead = dead;

        if (tickCount % 20 == 0) de.lordmeep.meep.data.DurabilityGuard.tick(p);

        if (++saveTimer >= 20 * 60) {
            saveTimer = 0;
            MeepData.save();
        }
    }
}
