package de.lordmeep.meep.screen;

import de.lordmeep.meep.data.MeepData;
import de.lordmeep.meep.integration.BlockwrappedBridge;
import de.lordmeep.meep.ui.Fmt;
import de.lordmeep.meep.ui.Theme;
import de.lordmeep.meep.ui.PauseView;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.gui.screens.WorldOptionsScreen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;

/** Meep-Pausemenü. */
public final class MeepPauseScreen extends MeepScreen {

    private final boolean wrapped = BlockwrappedBridge.installed();
    private final long placeTicks;

    public MeepPauseScreen() {
        super("Game paused");
        var mc = net.minecraft.client.Minecraft.getInstance();
        MeepData.LastPlayed lp = MeepData.last();
        placeTicks = lp == null ? -1 : BlockwrappedBridge.ticksAt(mc, lp.server(), lp.server() ? lp.address() : lp.name());
    }

    private static final java.util.Map<String, Long> TILE_START = new java.util.HashMap<>();
    private static final long APPEAR_MS = 380;
    private final long openedAtMs = System.currentTimeMillis();

    private static String[] tile(String key, MeepData.Counts s) {
        return switch (key) {
            case MeepData.DISTANCE -> new String[]{"Distance", Fmt.km(s.cm)};
            case MeepData.MINED -> new String[]{"Blocks mined", Fmt.num(s.mined)};
            case MeepData.DEATHS -> new String[]{"Deaths", Fmt.num(s.deaths)};
            case MeepData.JUMPS -> new String[]{"Jumps", Fmt.num(MeepData.extra(key))};
            case MeepData.FISH -> new String[]{"Fish caught", Fmt.num(MeepData.extra(key))};
            case MeepData.CRAFTED -> new String[]{"Items crafted", Fmt.num(MeepData.extra(key))};
            case MeepData.CHESTS -> new String[]{"Chests opened", Fmt.num(MeepData.extra(key))};
            case MeepData.DOORS -> new String[]{"Doors opened", Fmt.num(MeepData.extra(key))};
            default -> null;
        };
    }

    // ---------- Kompakte Seitenleiste (wie im Hauptmenü, aber ohne Ruhemodus)

    private float sideLin = de.lordmeep.meep.data.MeepConfig.compactSidebar ? 0f : 1f, sideP = sideLin;
    private boolean sideOpen = !de.lordmeep.meep.data.MeepConfig.compactSidebar, sideMoving;
    private long hoverStart = -1, leaveStart = -1, lastAnim;
    private double mouseVX = -1;

    private double statsScroll, statsTarget;
    private boolean statsMoving;

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        // Mausrad über der Session-Reihe: seitlich scrollen
        if (PauseView.statsMax > 0 && "passive:statsrow".equals(frame.hover) || PauseView.statsMax > 0 && frame.hover != null && frame.hover.startsWith("stats:")) {
            statsTarget = Math.max(0, Math.min(PauseView.statsMax, statsTarget - amount * 80));
            markDirty();
            return true;
        }
        return false;
    }

    private void tickSide(long now) {
        // Session-Reihe weich nachziehen
        if (Math.abs(statsTarget - statsScroll) > 0.5) {
            statsScroll += (statsTarget - statsScroll) * (Theme.reducedMotion ? 1 : 0.25);
            statsMoving = true;
        } else {
            statsScroll = statsTarget;
            statsMoving = false;
        }
        float dt = lastAnim == 0 ? 0f : Math.min(0.05f, (now - lastAnim) / 1000f);
        lastAnim = now;
        if (!de.lordmeep.meep.data.MeepConfig.compactSidebar) sideOpen = true;
        else {
            boolean inside = mouseVX >= 0 && mouseVX < PauseView.sideWidth(sideP);
            if (inside) {
                leaveStart = -1;
                if (hoverStart < 0) hoverStart = now;
                if (!sideOpen && now - hoverStart >= 150) sideOpen = true;
            } else {
                hoverStart = -1;
                if (leaveStart < 0) leaveStart = now;
                if (sideOpen && now - leaveStart >= 400) sideOpen = false;
            }
        }
        float target = sideOpen ? 1f : 0f;
        sideLin = Theme.reducedMotion ? target : sideLin < target ? Math.min(target, sideLin + dt / 0.32f) : Math.max(target, sideLin - dt / 0.32f);
        float t = sideLin, ns = t * t * (3 - 2 * t);
        sideMoving = ns != sideP;
        sideP = ns;
    }

    @Override
    protected void init() {
        super.init();
        lastAnim = 0;
        try { // aktuelle Mausposition (z. B. nach dem Zurückkommen aus den Einstellungen)
            mouseVX = minecraft.mouseHandler.xpos() * frame.vw / Math.max(1, minecraft.getWindow().getScreenWidth());
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void mouseMoved(double x, double y) {
        super.mouseMoved(x, y);
        mouseVX = x * (frame.vw / Math.max(1, width));
    }

    @Override
    public void extractRenderState(net.minecraft.client.gui.GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        tickSide(System.currentTimeMillis());
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    @Override
    protected boolean extraAnimating(long now) {
        if (sideMoving || statsMoving) return true;
        for (long start : TILE_START.values()) if (now < start + APPEAR_MS + 60) return true;
        return false;
    }

    @Override
    protected String redrawKey() {
        MeepData.Counts s = MeepData.session();
        StringBuilder k = new StringBuilder();
        k.append(de.lordmeep.meep.data.Calendar.ringing().size()).append('|');
        k.append(s.ticks / 1200).append('|').append(ping()).append('|').append(online()).append('|').append(s.mined)
                .append('|').append(s.deaths).append('|').append(s.cm / 10000);
        for (String key : MeepData.firstSeen().keySet()) k.append('|').append(key).append(MeepData.extra(key));
        k.append('|').append(de.lordmeep.meep.data.MeepConfig.pauseHidden.hashCode()).append('|').append(Math.round(sideP * 300));
        return k.toString();
    }

    private int ping() {
        if (minecraft.player == null || minecraft.getConnection() == null || minecraft.isLocalServer()) return -1;
        PlayerInfo info = minecraft.getConnection().getPlayerInfo(minecraft.player.getUUID());
        return info == null ? -1 : info.getLatency();
    }

    private int online() {
        return minecraft.getConnection() == null ? -1 : minecraft.getConnection().getOnlinePlayers().size();
    }

    @Override
    protected void draw(Ui u) {
        PauseView.Model m = new PauseView.Model();
        boolean local = minecraft.isLocalServer();
        m.multiplayer = !local;
        MeepData.LastPlayed lp = MeepData.last();
        if (local && minecraft.getSingleplayerServer() != null) {
            m.where = minecraft.getSingleplayerServer().getWorldData().getLevelName();
            m.whereSub = "Singleplayer world";
        } else {
            ServerData sd = minecraft.getCurrentServer();
            m.where = sd != null && sd.name != null && !sd.name.isBlank() ? sd.name : lp != null ? lp.name() : "Server";
            m.whereSub = sd != null ? sd.ip : "";
        }
        MeepData.Counts s = MeepData.session();
        m.sessionTime = Fmt.duration(s.ticks);
        m.ping = ping();
        m.online = online();
        m.yourTime = placeTicks > 0 ? Fmt.hours(placeTicks + s.ticks) : null;
        java.util.List<String[]> tiles = new java.util.ArrayList<>();
        java.util.List<Float> appear = new java.util.ArrayList<>();
        tiles.add(new String[]{"Playtime", Fmt.duration(s.ticks)});
        appear.add(1f);
        long now = System.currentTimeMillis();
        int stagger = 0;
        TILE_START.keySet().retainAll(MeepData.firstSeen().keySet()); // neue Session: alte Animationen vergessen
        for (String key : MeepData.firstSeen().keySet()) {
            String[] t = tile(key, s);
            if (t == null) continue;
            // Kacheln, die seit dem letzten Öffnen dazugekommen sind, blenden nacheinander ein
            Long start = TILE_START.get(key);
            if (start == null) {
                start = Math.max(now, openedAtMs + 120) + stagger * 70L;
                TILE_START.put(key, start);
                stagger++;
            }
            tiles.add(t);
            appear.add(Theme.reducedMotion ? 1f : Math.max(0f, Math.min(1f, (now - start) / (float) APPEAR_MS)));
        }
        m.sessionStats = tiles.toArray(new String[0][]);
        m.appear = new float[appear.size()];
        for (int i = 0; i < m.appear.length; i++) m.appear[i] = appear.get(i);
        m.wrapped = wrapped;
        m.worldOptions = local && minecraft.level != null;
        m.hidden = de.lordmeep.meep.data.MeepConfig.pauseHidden;
        m.side = sideP;
        m.statsScroll = statsScroll;
        PauseView.draw(u, m);
        statsTarget = Math.max(0, Math.min(PauseView.statsMax, statsTarget));
    }

    @Override
    protected void onAction(String id) {
        if (id.startsWith("nav:comp:")) {
            de.lordmeep.meep.api.MeepCompanions.open(id.substring(9), this);
            return;
        }
        switch (id) {
            case "reminder:stop" -> {
                de.lordmeep.meep.data.Calendar.stopAll();
                markDirty();
            }
            case "back" -> onClose();
            case "nav:wrapped" -> BlockwrappedBridge.open(minecraft, this);
            case "nav:notes" -> minecraft.gui.setScreen(new MeepNotesScreen(this));
            case "nav:singleplayer" -> minecraft.gui.setScreen(new MeepSingleplayerScreen(this));
            case "nav:multiplayer" -> minecraft.gui.setScreen(new MeepMultiplayerScreen(this));
            case "nav:progress" -> Progress.open(this);
            case "nav:advancements" -> {
                if (minecraft.player != null) minecraft.gui.setScreen(new MeepAdvancementsScreen(this));
            }
            case "nav:stats" -> {
                if (minecraft.player != null) minecraft.gui.setScreen(new MeepStatsScreen(this));
            }
            case "nav:settings" -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options));
            case "nav:world" -> {
                if (minecraft.level != null) minecraft.gui.setScreen(new WorldOptionsScreen(this, minecraft.level));
            }
            case "disconnect" -> minecraft.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
            case "quitgame" -> {
                // Erst sauber trennen (Singleplayer: Welt speichern), dann Minecraft beenden
                de.lordmeep.meep.data.MeepData.save();
                minecraft.disconnectFromWorld(ClientLevel.DEFAULT_QUIT_MESSAGE);
                minecraft.stop();
            }
            case "logo" -> MeepSettingsScreen.open(this, "meep");
            default -> {
                if (id.equals("stats:prev") || id.equals("stats:next")) {
                    double step = (frame.vw - PauseView.sideWidth(sideP) - 56 - 36 + 14) / 4;
                    statsTarget = Math.max(0, Math.min(PauseView.statsMax, statsTarget + (id.endsWith("next") ? step : -step)));
                    markDirty();
                } else if (id.startsWith("hide:")) {
                    de.lordmeep.meep.data.MeepConfig.pauseHidden.add(id.substring(5));
                    de.lordmeep.meep.data.MeepConfig.save();
                    markDirty();
                } else if (id.startsWith("unhide:")) {
                    de.lordmeep.meep.data.MeepConfig.pauseHidden.remove(id.substring(7));
                    de.lordmeep.meep.data.MeepConfig.save();
                    markDirty();
                }
            }
        }
    }
}
