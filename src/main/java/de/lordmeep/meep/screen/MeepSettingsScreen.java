package de.lordmeep.meep.screen;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import com.mojang.blaze3d.Blaze3D;

import de.lordmeep.meep.data.MeepConfig;
import de.lordmeep.meep.data.OptionHelp;
import de.lordmeep.meep.mixin.AccessibilityOptionsInvoker;
import de.lordmeep.meep.mixin.ChatOptionsInvoker;
import de.lordmeep.meep.mixin.ControlsOptionsInvoker;
import de.lordmeep.meep.mixin.MouseOptionsInvoker;
import de.lordmeep.meep.mixin.OptionInstanceAccessor;
import de.lordmeep.meep.mixin.TooltipAccessor;
import de.lordmeep.meep.mixin.VideoOptionsInvoker;
import de.lordmeep.meep.ui.Frame;
import de.lordmeep.meep.ui.SettingsListView;
import de.lordmeep.meep.ui.SettingsListView.Kind;
import de.lordmeep.meep.ui.SettingsListView.Row;
import de.lordmeep.meep.ui.SettingsListView.Section;
import de.lordmeep.meep.ui.SettingsListView.Tab;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.options.VideoSettingsScreen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.LanguageInfo;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.PlayerModelPart;

/**
 * Meep-Settings: eine Seite mit Tabs links und allen Einstellungen als Liste rechts (statt der Vanilla-Untermenüs).
 * Der Vanilla-OptionsScreen läuft unsichtbar mit – für Links (Resource Packs, Online, Telemetry, Credits) und für
 * Buttons, die andere Mods dort einfügen.
 */
public class MeepSettingsScreen extends MeepScreen {

    @Override
    protected double sidebarWidth() {
        return SettingsListView.SIDEBAR;
    }

    private static String lastTab = "video";

    /** Ids aller Tabs (für die Konsole: open settings &lt;tab&gt;). */
    public static List<String> tabIds() {
        List<String> out = new ArrayList<>();
        for (TabInfo t : TABS) out.add(t.id());
        return out;
    }

    public static String lastTabOr(String fallback) {
        return lastTab == null ? fallback : lastTab;
    }
    /** Von Unterseiten gesetzt: beim nächsten Öffnen diesen Tab bzw. diese Suche zeigen. */
    static String pendingTab, pendingSearch;
    /** Key-binds-Filter beim nächsten Öffnen (z. B. aus dem Mods-Screen): Modus und ggf. Kategorie. */
    public static String pendingKeyMode, pendingKeyCategory;
    private static final Map<String, Double> SCROLL = new HashMap<>();

    private final OptionsScreen vanilla;
    private final Options options;
    private final TextField search = new TextField("", "Search all settings", 48);
    private String tab = lastTab;
    private boolean vanillaReady;
    private final List<AbstractWidget> vanillaButtons = new ArrayList<>();

    // Key binds
    private static String keyMode = "name";
    /** Suche: "all" = Einstellungen und Bereiche, "settings" = nur Einstellungen, "sections" = nur Bereiche. */
    private static String searchMode = "all";
    private static final String[][] SEARCH_MODES = {
            {"all", "Everything", "search", "Settings and sections"},
            {"settings", "Settings", "sliders", "Single settings you can change right here"},
            {"sections", "Sections", "layers", "Jump to a whole area, like Chat or Tools"},
    };
    private final TextField keySearch = new TextField("", "Search key binds by name", 48);
    private final TextField langSearch = new TextField("", "Search languages", 48);
    private boolean captureFilter, keyMenuOpen, catMenuOpen;
    private com.mojang.blaze3d.platform.InputConstants.Key filterKey;
    private String filterCategory;
    private net.minecraft.client.KeyMapping listening;
    /** Konflikt-Sprung: Ziel je Zeile, ausstehender Scroll, Aufleuchten. */
    private final Map<String, net.minecraft.client.KeyMapping> jumpTargets = new HashMap<>();
    private String pendingScrollTo, flashRow;
    private long flashStart;
    private static final long FLASH_MS = 1400;
    private final Map<String, net.minecraft.client.KeyMapping> rowKeys = new HashMap<>();
    private String keyNote = "";
    private final List<String> keyCategories = new ArrayList<>();

    private static final String[][] KEY_MODES = {
            {"name", "Name", "type", "Search by what the key bind does"},
            {"key", "Key", "keyboard", "Press a key to see what it's bound to"},
            {"unbound", "Unbound", "ban", "Key binds without a key"},
            {"category", "Category", "layers", "Pick one category"},
            {"conflicts", "Conflicts", "alert", "Keys used by more than one action"},
            {"changed", "Changed", "refresh", "Everything you changed from default"},
            {"mods", "Mods", "plug", "Key binds added by mods"}};

    // Slider ziehen
    private String dragId;
    private Object pending;
    private String pendingId;

    // für Textur-Neuladen beim Schließen (wie Vanilla-Video)
    private int oldMipmaps, oldAniso;
    private TextureFilteringMethod oldFiltering;

    /** Eine Zeile → was sie tut. */
    private final Map<String, Runnable> clickActions = new HashMap<>();
    private final Map<String, Runnable> resetActions = new HashMap<>();
    private final Map<String, Runnable> deleteActions = new HashMap<>();
    private final TextField remText = new TextField("", "New reminder, e.g. Feed the cat", 80);
    private final TextField remMin = new TextField("30", "30", 3);
    private String remNote = "";
    private final Map<String, OptionInstance<?>> rowOptions = new HashMap<>();
    private final Map<String, String> rowInfo = new HashMap<>();
    private final Map<String, String> rowTitle = new HashMap<>();
    private final Map<String, OptionHelp.Impact> rowImpact = new HashMap<>();
    /** Lautstärke-Zeilen → ihre SoundSource. */
    private final Map<String, SoundSource> rowSound = new HashMap<>();

    public MeepSettingsScreen(OptionsScreen vanilla) {
        super("Settings");
        this.vanilla = vanilla;
        this.options = net.minecraft.client.Minecraft.getInstance().options;
        this.oldMipmaps = options.mipmapLevels().get();
        this.oldAniso = options.maxAnisotropyBit().get();
        this.oldFiltering = options.textureFiltering().get();
    }

    @Override
    protected void init() {
        super.init();
        fields.put("f:search", search);
        fields.put("f:keysearch", keySearch);
        fields.put("f:langsearch", langSearch);
        fields.put("f:remtext", remText);
        fields.put("f:remmin", remMin);
        if (pendingTab != null) {
            tab = pendingTab;
            pendingTab = null;
        }
        if (pendingKeyMode != null) {
            setKeyMode(pendingKeyMode);
            filterCategory = pendingKeyCategory;
            pendingKeyMode = null;
            pendingKeyCategory = null;
        }
        if (pendingSearch != null) {
            search.setText(pendingSearch);
            focus(search);
            pendingSearch = null;
        }
        if (!vanillaReady) {
            vanillaReady = true;
            try {
                vanilla.init(width, height);
            } catch (Throwable t) {
                System.err.println("[Meep] OptionsScreen init: " + t);
            }
            for (AbstractWidget w : VanillaWidgets.all(vanilla)) {
                if (w instanceof AbstractSliderButton || !(w instanceof AbstractButton) || !w.visible) continue;
                if (VanillaWidgets.key(w).equals("gui.done")) continue;
                vanillaButtons.add(w);
            }
        }
    }

    @Override
    protected Collection<TextField> visibleFields() {
        if (tab.equals("keys") && keyMode.equals("name") && search.text.isEmpty()) return List.of(search, keySearch);
        if (tab.equals("language") && search.text.isEmpty()) return List.of(search, langSearch);
        if (tab.equals("meep") && search.text.isEmpty()) return List.of(search, remText, remMin);
        return List.of(search);
    }

    // =====================================================================================
    // Optionen allgemein
    // =====================================================================================

    private static OptionInstanceAccessor acc(OptionInstance<?> o) {
        return (OptionInstanceAccessor) (Object) o;
    }

    private static String caption(OptionInstance<?> o) {
        try {
            return VanillaWidgets.strip(acc(o).meep$caption().getString());
        } catch (Throwable t) {
            return o.toString();
        }
    }

    private String valueText(OptionInstance<?> o, Object value) {
        try {
            String full = VanillaWidgets.strip(acc(o).meep$toStringFn().apply(value).getString());
            String cap = caption(o);
            if (full.startsWith(cap + ": ")) return full.substring(cap.length() + 2);
            if (full.startsWith(cap + ":")) return full.substring(cap.length() + 1).trim();
            return full;
        } catch (Throwable t) {
            return String.valueOf(value);
        }
    }

    private static String tooltip(OptionInstance<?> o) {
        try {
            Tooltip t = acc(o).meep$tooltip().apply(o.get());
            return t == null ? "" : VanillaWidgets.strip(((TooltipAccessor) t).meep$message().getString()).replace('\n', ' ');
        } catch (Throwable e) {
            return "";
        }
    }

    private static boolean changed(OptionInstance<?> o) {
        try {
            return !Objects.equals(o.get(), acc(o).meep$initial());
        } catch (Throwable t) {
            return false;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void setValue(OptionInstance o, Object v) {
        if (o.values() instanceof OptionInstance.CycleableValueSet cv) cv.valueSetter().set(o, v);
        else o.set(v);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void cycle(OptionInstance o, int dir) {
        if (o.values() instanceof OptionInstance.CycleableValueSet cv) {
            List list = cv.valueListSupplier().getSelectedList();
            if (list.isEmpty()) return;
            int i = list.indexOf(o.get());
            Object next = list.get(Math.floorMod(i + dir, list.size()));
            setValue(o, next);
        } else if (o.values() instanceof OptionInstance.SliderableValueSet sv) {
            java.util.Optional n = dir > 0 ? sv.next(o.get()) : sv.previous(o.get());
            n.ifPresent(o::set);
        }
    }

    // Meep-eigene Optionen (wie Vanilla-Optionen gebaut, damit sie in Liste, Suche und Reset funktionieren)
    private static final OptionInstance<Boolean> SMOOTH_SCROLL = OptionInstance.createBoolean("meep.options.smoothScroll", true, v -> {
        MeepConfig.smoothScroll = v;
        MeepConfig.save();
    });
    private static final OptionInstance<Integer> SMOOTH_STRENGTH = new OptionInstance<>("meep.options.smoothScrollStrength",
            OptionInstance.noTooltip(), (cap, v) -> Options.genericValueLabel(cap, net.minecraft.network.chat.Component.literal(v + "%")),
            new OptionInstance.IntRange(10, 100), 50, v -> {
                MeepConfig.smoothScrollStrength = v;
                MeepConfig.save();
            });

    private static final OptionInstance<Integer> CAL_CARD = new OptionInstance<>("meep.options.calendarCard",
            OptionInstance.noTooltip(), (cap, v) -> net.minecraft.network.chat.Component.literal(v == 0 ? "Stay until closed" : "Close after " + v * 5 + " min"),
            new OptionInstance.IntRange(0, 24), 6, v -> {
                MeepConfig.calendarCardMinutes = v * 5;
                MeepConfig.save();
            });

    private static final OptionInstance<Integer> F3_ANIM = new OptionInstance<>("meep.options.f3Anim",
            OptionInstance.noTooltip(), (cap, v) -> Options.genericValueLabel(cap, net.minecraft.network.chat.Component.literal(v == 0 ? "Off" : v * 10 + " ms")),
            new OptionInstance.IntRange(0, 50), 15, v -> {
                MeepConfig.f3AnimMs = v * 10;
                MeepConfig.save();
            });

    private static final OptionInstance<Integer> DURABILITY_AT = new OptionInstance<>("meep.options.durabilityAt",
            OptionInstance.noTooltip(), (cap, v) -> net.minecraft.network.chat.Component.literal(v + " left"),
            new OptionInstance.IntRange(1, 100), 10, v -> {
                MeepConfig.durabilityAt = v;
                MeepConfig.save();
            });

    private static final OptionInstance<Integer> RECONNECT_SECONDS = new OptionInstance<>("meep.options.reconnectSeconds",
            OptionInstance.noTooltip(), (cap, v) -> net.minecraft.network.chat.Component.literal(v + " s"),
            new OptionInstance.IntRange(3, 60), 10, v -> {
                MeepConfig.autoReconnectSeconds = v;
                MeepConfig.save();
            });

    private static final OptionInstance<Integer> PANEL_OPACITY = new OptionInstance<>("meep.options.panelOpacity",
            OptionInstance.noTooltip(), (cap, v) -> Options.genericValueLabel(cap, net.minecraft.network.chat.Component.literal(v + "%")),
            new OptionInstance.IntRange(0, 100), 50, v -> {
                de.lordmeep.meep.ui.Palette.opacity = v;
                MeepConfig.save();
            });

    private static final OptionInstance<Integer> UI_VOLUME = new OptionInstance<>("meep.options.uiSoundVolume",
            OptionInstance.noTooltip(), (cap, v) -> Options.genericValueLabel(cap, net.minecraft.network.chat.Component.literal(v + "%")),
            new OptionInstance.IntRange(0, 100), 60, v -> {
                MeepConfig.uiSoundVolume = v;
                MeepConfig.save();
                UiSounds.hover(); // Vorhören
            });

    private static final Map<String, OptionInstance<Integer>> REMINDER_SLIDERS = new java.util.HashMap<>();

    private static final OptionInstance<Integer> VIBE_VOLUME = new OptionInstance<>("meep.options.vibeVolume",
            OptionInstance.noTooltip(), (cap, v) -> Options.genericValueLabel(cap, net.minecraft.network.chat.Component.literal(v + "%")),
            new OptionInstance.IntRange(0, 100), 70, v -> {
                MeepConfig.vibeVolume = v;
                MeepConfig.save();
            });

    static {
        VIBE_VOLUME.set(MeepConfig.vibeVolume);
        java.util.List<String[]> vs = new java.util.ArrayList<>();
        for (Vibes.Vibe v : Vibes.ALL) vs.add(new String[]{v.icon(), Integer.toHexString(v.bg()), Integer.toHexString(v.fg())});
        SettingsListView.VIBES = vs.toArray(new String[0][]);
        UI_VOLUME.set(MeepConfig.uiSoundVolume);
        PANEL_OPACITY.set(de.lordmeep.meep.ui.Palette.opacity);
        SMOOTH_SCROLL.set(MeepConfig.smoothScroll);
        SMOOTH_STRENGTH.set(MeepConfig.smoothScrollStrength);
        CAL_CARD.set(MeepConfig.calendarCardMinutes / 5);
    }

    private boolean enabled(OptionInstance<?> o) {
        if (o == SMOOTH_STRENGTH) return MeepConfig.smoothScroll;
        if (o == options.maxAnisotropyBit()) return options.textureFiltering().get() == TextureFilteringMethod.ANISOTROPIC;
        return true;
    }

    /** Baut eine Zeile aus einer Vanilla-Option. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private Row optionRow(String id, OptionInstance<?> o) {
        Row r = new Row();
        r.id = id;
        r.label = caption(o);
        Object value = id.equals(pendingId) ? pending : o.get();
        Object vs = o.values();
        if (vs instanceof OptionInstance.SliderableValueSet sv) {
            r.kind = Kind.SLIDER;
            r.frac = sv.toSliderValue(value);
        } else if (value instanceof Boolean b && vs instanceof OptionInstance.CycleableValueSet) {
            r.kind = Kind.TOGGLE;
            r.on = b;
        } else if (vs instanceof OptionInstance.CycleableValueSet) {
            r.kind = Kind.CYCLE;
        } else {
            r.kind = Kind.VALUE;
        }
        r.value = valueText(o, value);
        r.changed = changed(o);
        r.enabled = enabled(o);
        rowOptions.put(id, o);
        rowTitle.put(id, r.label);
        OptionHelp.Help help = null;
        try {
            help = OptionHelp.get(VanillaWidgets.key(acc(o).meep$caption()));
        } catch (Throwable ignored) {
        }
        String tip = tooltip(o);
        if (help != null) {
            rowInfo.put(id, help.text());
            rowImpact.put(id, help.impact());
        } else {
            rowInfo.put(id, tip.isEmpty() ? r.label + ": " + r.value : tip);
        }
        return r;
    }

    private Row link(String id, String label, String sub, String info, Runnable action) {
        Row r = new Row();
        r.id = id;
        r.label = label;
        r.sub = sub;
        r.kind = Kind.LINK;
        clickActions.put(id, action);
        rowTitle.put(id, label);
        rowInfo.put(id, info);
        return r;
    }

    private Section section(String title, String prefix, OptionInstance<?>... opts) {
        Section s = new Section(title);
        int i = 0;
        for (OptionInstance<?> o : opts) {
            if (o == null) continue;
            s.rows.add(optionRow(prefix + "." + (i++) + "." + caption(o), o));
        }
        return s;
    }

    // =====================================================================================
    // Tabs
    // =====================================================================================

    private record TabInfo(String group, String id, String icon, String label, String description) {}

    private static final List<TabInfo> TABS = List.of(
            new TabInfo("GAME", "video", "monitor", "Video", "Display, quality and performance"),
            new TabInfo("GAME", "audio", "music", "Audio", "Volume and sound output"),
            new TabInfo("GAME", "controls", "mouse", "Controls", "Mouse and movement"),
            new TabInfo("GAME", "keys", "keyboard", "Key binds", "Which key does what"),
            new TabInfo("GAME", "chat", "chat", "Chat", "How chat looks and behaves"),
            new TabInfo("GAME", "skin", "person", "Skin", "Visible skin layers and main hand"),
            new TabInfo("GAME", "language", "globe", "Language", "Game language and font"),
            new TabInfo("GAME", "access", "eye", "Accessibility", "Narrator, subtitles, motion and contrast"),
            new TabInfo("MORE", "meep", "palette", "MeepOS", "Accent color, menus and animations"),
            new TabInfo("MORE", "console", "console", "Console", "Guide, variables and macros of the Meep Console"),
            new TabInfo("MORE", "mods", "plug", "Mods", "Settings other mods add here"),
            new TabInfo("MORE", "packs", "layers", "Resource packs", "Textures, sounds and fonts"),
            new TabInfo("MORE", "about", "info", "About", "Version, account, telemetry and credits"));

    /** Tab-Liste für die Seitenleiste (auch für die About-Unterseiten). */
    static void fillTabs(SettingsListView.Model m, net.minecraft.client.Minecraft mc) {
        for (TabInfo t : TABS) {
            Tab tb = new Tab(t.group(), t.id(), t.icon(), t.label());
            tb.external = t.id().equals("packs");
            if (t.id().equals("language")) {
                LanguageInfo li = mc.getLanguageManager().getLanguage(mc.getLanguageManager().getSelected());
                tb.meta = li == null ? "" : li.name();
            }
            if (t.id().equals("packs")) {
                // nur eigene Packs aus dem resourcepacks-Ordner zählen (Mods bringen viele unsichtbare mit)
                long own = mc.getResourcePackRepository().getSelectedIds().stream().filter(pid -> pid.startsWith("file/")).count();
                tb.meta = own == 0 ? "" : own + " active";
            }
            m.tabs.add(tb);
        }
    }

    /** Settings direkt in einem Tab öffnen (z. B. Logo → MeepOS), ohne ihn als „zuletzt“ zu merken. Läuft über den Vanilla-Screen, damit Shift greift. */
    public static void open(Screen parent, String tab) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if ("console".equals(tab)) {
            mc.gui.setScreen(new MeepConsoleHubScreen(parent, null));
            return;
        }
        // Nur dieser Besuch startet im Tab – der Settings-Knopf öffnet weiter dort, wo man zuletzt selbst war
        pendingTab = tab;
        mc.gui.setScreen(new OptionsScreen(parent, mc.options));
    }

    /** Merkt sich den Tab, der beim nächsten Öffnen der Settings aktiv ist. */
    static void rememberTab(String id) {
        lastTab = id;
    }

    private TabInfo info(String id) {
        for (TabInfo t : TABS) if (t.id.equals(id)) return t;
        return TABS.get(0);
    }

    private List<Section> sectionsFor(String id) {
        List<Section> out = new ArrayList<>();
        switch (id) {
            case "video" -> {
                List<OptionInstance<?>> display = new ArrayList<>();
                display.add(options.fov());
                Boolean bwvOn = bwvEnabled();
                for (OptionInstance<?> o : VideoOptionsInvoker.meep$displayOptions(options)) {
                    // Mit Borderless Windowed Vulkan: „Fullscreen“ wird zu „Display mode“ mit drei Stufen
                    if (bwvOn != null && o == options.fullscreen()) {
                        // Borderless Windowed Vulkan macht aus „Vollbild an“ ein randloses Vollbild, solange es aktiviert ist
                        String cur = !options.fullscreen().get() ? "windowed" : bwvOn ? "borderless" : "fullscreen";
                        if (!cur.equals(DISPLAY_MODE.get())) DISPLAY_MODE.set(cur);
                        display.add(DISPLAY_MODE);
                    } else display.add(o);
                }
                out.add(section("Display", "video.display", display.toArray(OptionInstance[]::new)));
                List<OptionInstance<?>> quality = new ArrayList<>();
                quality.add(options.graphicsPreset());
                for (OptionInstance<?> o : VideoOptionsInvoker.meep$qualityOptions(options)) quality.add(o);
                out.add(section("Quality", "video.quality", quality.toArray(OptionInstance[]::new)));
                out.add(section("Preferences", "video.prefs", VideoOptionsInvoker.meep$preferenceOptions(options)));
                String bl = borderlessMod();
                Boolean bwv = bwvEnabled();
                if (bwv != null) {
                    // steckt in „Display mode“ (siehe oben)
                } else if (bl != null) {
                    Section bs = new Section("Window");
                    bs.rows.add(link("video.borderless", "Borderless fullscreen", bl, "Switch between fullscreen, borderless and windowed. Opens the video page where " + bl + " adds its option.", this::openBorderless));
                    out.add(bs);
                }
                if (FabricLoader.getInstance().isModLoaded("iris")) {
                    Section sh = new Section("Shaders");
                    sh.rows.add(link("video.iris", "Shader packs", "Iris", "Pick, configure and reload shader packs.", this::openIris));
                    out.add(1, sh);
                }
            }
            case "audio" -> {
                Section vol = new Section("Volume");
                boolean ctrl = ctrlDown();
                vol.hint = ctrl ? "Ctrl held · all unlocked volumes move together" : "Hold Ctrl while dragging to set all unlocked volumes";
                vol.hintActive = ctrl;
                List<SoundSource> sources = new ArrayList<>();
                sources.add(SoundSource.MASTER);
                for (SoundSource src : SoundSource.values()) if (src != SoundSource.MASTER) sources.add(src);
                for (SoundSource src : sources) {
                    Row r = optionRow("audio.vol." + src.getName(), options.getSoundSourceOptionInstance(src));
                    r.lockable = true;
                    r.locked = MeepConfig.lockedVolumes.contains(src.getName());
                    r.linked = ctrl && !r.locked;
                    rowSound.put(r.id, src);
                    rowInfo.put(r.id, "Drag to change. Hold Ctrl to set every unlocked volume to the same value. The lock keeps this one fixed.");
                    vol.rows.add(r);
                }
                out.add(vol);
                out.add(section("Output", "audio.out", options.soundDevice(), options.showSubtitles(), options.directionalAudio()));
                out.add(section("Music", "audio.music", options.musicFrequency(), options.musicToast()));
            }
            case "controls" -> {
                List<OptionInstance<?>> mouse = new ArrayList<>(List.of(MouseOptionsInvoker.meep$options(options)));
                int at = mouse.indexOf(options.mouseWheelSensitivity());
                mouse.add(at < 0 ? mouse.size() : at + 1, SMOOTH_SCROLL);
                mouse.add(at < 0 ? mouse.size() : at + 2, SMOOTH_STRENGTH);
                out.add(section("Mouse", "controls.mouse", mouse.toArray(OptionInstance[]::new)));
                out.add(section("Movement", "controls.move", ControlsOptionsInvoker.meep$options(options)));
                Section more = new Section(null);
                more.rows.add(link("controls.keys", "Key binds", "Change which key does what", "Opens the key binds tab.", () -> switchTab("keys")));
                out.add(more);
            }
            case "keys" -> out.addAll(keySections());
            case "chat" -> out.add(section("Chat", "chat", ChatOptionsInvoker.meep$options(options)));
            case "skin" -> {
                Section layers = new Section("Skin layers");
                for (PlayerModelPart part : PlayerModelPart.values()) {
                    Row r = new Row();
                    r.id = "skin." + part.name();
                    r.kind = Kind.TOGGLE;
                    r.label = VanillaWidgets.strip(part.getName().getString());
                    r.on = options.isModelPartEnabled(part);
                    r.changed = !r.on;
                    clickActions.put(r.id, () -> options.setModelPart(part, !options.isModelPartEnabled(part)));
                    rowTitle.put(r.id, r.label);
                    rowInfo.put(r.id, "Shows or hides this layer of your skin for everyone.");
                    layers.rows.add(r);
                }
                out.add(layers);
                out.add(section("Hands", "skin.hand", options.mainHand()));
            }
            case "language" -> {
                out.add(section("Font", "lang.font", options.forceUnicodeFont(), options.japaneseGlyphVariants()));
                Section langs = new Section("Languages");
                String selected = minecraft.getLanguageManager().getSelected();
                String lq = langSearch.text.strip().toLowerCase(Locale.ROOT);
                for (Map.Entry<String, LanguageInfo> e : minecraft.getLanguageManager().getLanguages().entrySet()) {
                    if (!lq.isEmpty() && !(e.getValue().name() + " " + e.getValue().region() + " " + e.getKey()).toLowerCase(Locale.ROOT).contains(lq)) continue;
                    Row r = new Row();
                    String code = e.getKey();
                    r.id = "lang." + code;
                    r.kind = Kind.RADIO;
                    r.label = e.getValue().name();
                    r.sub = e.getValue().region();
                    r.on = code.equals(selected);
                    clickActions.put(r.id, () -> selectLanguage(code));
                    rowTitle.put(r.id, r.label);
                    rowInfo.put(r.id, r.label + " (" + r.sub + ") · reloads resources in the background.");
                    langs.rows.add(r);
                }
                out.add(langs);
            }
            case "access" -> out.add(section("Accessibility", "access", AccessibilityOptionsInvoker.meep$options(options)));
            case "meep" -> out.addAll(meepSections());
            case "mods" -> {
                Section all = new Section(null);
                int total = (int) FabricLoader.getInstance().getAllMods().stream().filter(c -> c.getContainingMod().isEmpty()).count();
                Row br = link("mods.browse", "Installed mods", total + " mods · details, configs, links and updates",
                        "Browse every installed mod: what it does, who made it, what it needs, and its settings.", () -> MeepTitleScreen.openMods(this));
                all.rows.add(br);
                out.add(all);
                // Knöpfe, die andere Mods ins Optionsmenü hängen, öffnen hier oft nichts – ihre Einstellungen
                // findet man zuverlässig über „Installed mods“
            }
            case "about" -> {
                Section mc = new Section("Minecraft");
                addVanillaLink(mc, "about.online", "options.online", "Online", "Realms notifications and server settings");
                addVanillaLink(mc, "about.telemetry", "options.telemetry", "Telemetry data", "Which optional data Minecraft sends to Mojang");
                addVanillaLink(mc, "about.credits", "options.credits_and_attribution", "Credits & attribution", "The people behind Minecraft · licenses");
                out.add(mc);
                Section community = new Section("Community");
                community.rows.add(link("community.feedback", "Send feedback", "Tell me what you like, what's broken or what's missing",
                        "Opens a short form. You decide whether your name and your mod list are included.",
                        () -> minecraft.gui.setScreen(new MeepFeedbackScreen(this))));
                community.rows.add(link("community.discord", "Discord", "Chat with other players and get help",
                        "Opens an invite to the MeepOS Discord server.", () -> openCommunity(de.lordmeep.meep.MeepOS.DISCORD_URL)));
                community.rows.add(link("community.modrinth", "MeepOS on Modrinth", "Updates, changelog and reviews",
                        "Opens the MeepOS page on Modrinth, where new versions come out.", () -> openCommunity(de.lordmeep.meep.MeepOS.MODRINTH_URL)));
                community.rows.add(link("community.github", "Source code on GitHub", "MeepOS is open source · LGPL-3.0",
                        "Opens the MeepOS repository on GitHub. Read the code, report bugs or follow every change.",
                        () -> openCommunity(de.lordmeep.meep.MeepOS.GITHUB_URL)));
                community.rows.add(link("community.licenses", "Licenses & credits", "How MeepOS is made · license, fonts, sounds",
                        "MeepOS' license (LGPL-3.0), a note on how it is made, and credits for fonts and sounds.",
                        () -> minecraft.gui.setScreen(MeepAboutPageScreen.licenses(this))));
                community.rows.add(link("community.support", "Support MeepOS", "Buy me a coffee – completely optional ♥",
                        "MeepOS is and stays free, with no ads and nothing to buy. If you'd like to say thanks, you can buy me a coffee. You get nothing extra for it – that's on purpose.",
                        () -> openCommunity(de.lordmeep.meep.MeepOS.SUPPORT_URL)));
                out.add(community);

                Section files = new Section("Files");
                Row b = new Row();
                b.id = "files";
                b.kind = Kind.BUTTONS;
                b.label = "";
                b.buttons = new String[]{"Game folder", "Screenshots", "Logs", "Copy system info"};
                files.rows.add(b);
                out.add(files);

                Section comp = new Section("Mod compatibility");
                var overlaps = de.lordmeep.meep.data.ModOverlap.scan(MeepConfig.devMode);
                if (overlaps.isEmpty()) {
                    Row none = new Row();
                    none.id = "compat.none";
                    none.kind = Kind.VALUE;
                    none.label = "No overlaps found";
                    none.sub = "No other mod changes the same parts of the game as MeepOS.";
                    none.value = "";
                    comp.rows.add(none);
                } else {
                    for (var o : overlaps) {
                        Row r = new Row();
                        r.id = "compat." + o.modId();
                        r.kind = Kind.VALUE;
                        r.label = o.modName();
                        String parts = String.join(", ", o.classes());
                        r.sub = "Also changes: " + (parts.length() > 90 ? parts.substring(0, 87) + "…" : parts);
                        r.value = o.classes().size() == 1 ? "1 place" : o.classes().size() + " places";
                        rowTitle.put(r.id, o.modName());
                        rowInfo.put(r.id, "This mod changes the same parts of Minecraft as MeepOS: " + parts
                                + ". That's usually fine – but if something looks or behaves oddly there, try the game without this mod first."
                                + (MeepConfig.devMode ? "\n\n" + String.join("\n", o.mixins()) : ""));
                        comp.rows.add(r);
                    }
                }
                out.add(comp);

                Section dev = new Section("Developer");
                dev.rows.add(meepToggle("devmode", "Developer mode", "Shows technical details: every overlap with Fabric API too, exact mixin names, and logs MeepOS debug messages to latest.log.",
                        MeepConfig.devMode, false, () -> {
                            MeepConfig.devMode = !MeepConfig.devMode;
                            de.lordmeep.meep.data.ModOverlap.refresh();
                        }));
                if (MeepConfig.devMode) {
                    Row rep = new Row();
                    rep.id = "devreport";
                    rep.kind = Kind.BUTTONS;
                    rep.label = "";
                    rep.buttons = new String[]{"Copy debug report", "Rescan mods"};
                    dev.rows.add(rep);
                }
                out.add(dev);
            }
            default -> {
            }
        }
        return out;
    }

    // =====================================================================================
    // MeepOS
    // =====================================================================================

    private Row meepToggle(String id, String label, String help, boolean value, boolean def, Runnable toggle) {
        Row r = new Row();
        r.id = "meep." + id;
        r.kind = Kind.TOGGLE;
        r.label = label;
        r.on = value;
        r.changed = value != def;
        clickActions.put(r.id, () -> {
            toggle.run();
            MeepConfig.save();
        });
        resetActions.put(r.id, () -> {
            if (r.on != def) toggle.run();
            MeepConfig.save();
        });
        rowTitle.put(r.id, label);
        rowInfo.put(r.id, help);
        return r;
    }

    private List<Section> meepSections() {
        List<Section> out = new ArrayList<>();
        Section look = new Section("Appearance");
        Row sw = new Row();
        sw.id = "meep.accent";
        sw.kind = Kind.SWATCHES;
        sw.label = "Accent color";
        sw.sub = de.lordmeep.meep.ui.Theme.accent().name();
        sw.selected = de.lordmeep.meep.ui.Theme.accentIndex;
        sw.changed = de.lordmeep.meep.ui.Theme.accentIndex != 0;
        resetActions.put(sw.id, () -> {
            de.lordmeep.meep.ui.Theme.accentIndex = 0;
            MeepConfig.save();
        });
        rowTitle.put(sw.id, "Accent color");
        rowInfo.put(sw.id, "Color of highlights, buttons and sliders in every Meep menu.");
        look.rows.add(sw);
        Row th = new Row();
        th.id = "meep.theme";
        th.kind = Kind.SWATCHES;
        th.label = "Theme";
        th.sub = de.lordmeep.meep.ui.Palette.current().name();
        th.selected = de.lordmeep.meep.ui.Palette.mode;
        th.changed = de.lordmeep.meep.ui.Palette.mode != 0;
        resetActions.put(th.id, () -> {
            de.lordmeep.meep.ui.Palette.mode = 0;
            MeepConfig.save();
        });
        rowTitle.put(th.id, "Theme");
        rowInfo.put(th.id, "Colors of panels, cards and text in every Meep menu – dark, tinted or light.");
        look.rows.add(th);
        Row vb = new Row();
        vb.id = "meep.vibe";
        vb.kind = Kind.SWATCHES;
        vb.label = "Vibe";
        vb.sub = Vibes.selected().name();
        vb.selected = Vibes.index();
        vb.changed = !MeepConfig.vibe.equals("none");
        resetActions.put(vb.id, () -> Vibes.select(0));
        rowTitle.put(vb.id, "Vibe");
        rowInfo.put(vb.id, "Background sounds and effects in the main menu and pause menu – rain, a fireplace, forest, ocean, night, snowfall or classical piano.");
        look.rows.add(vb);
        if (!MeepConfig.vibe.equals("none")) {
            look.rows.add(meepToggle("vibefx", "Vibe effects", "Rain, embers, leaves or snow drifting behind the main menu.", MeepConfig.vibeEffects, true,
                    () -> MeepConfig.vibeEffects = !MeepConfig.vibeEffects));
            VIBE_VOLUME.set(MeepConfig.vibeVolume);
            Row vv = optionRow("meep.vibevolume", VIBE_VOLUME);
            rowInfo.put(vv.id, "Volume of the vibe sounds. Minecraft's Master and Interface volume also apply.");
            look.rows.add(vv);
        }
        PANEL_OPACITY.set(de.lordmeep.meep.ui.Palette.opacity);
        Row op = optionRow("meep.opacity", PANEL_OPACITY);
        rowInfo.put(op.id, "How see-through the panels are in the pause menu, Meep Notes and other menus over the game. 50% is the default.");
        look.rows.add(op);
        look.rows.add(meepToggle("ripples", "Click ripples", "A soft ripple where you click.", de.lordmeep.meep.ui.Theme.ripples, true,
                () -> de.lordmeep.meep.ui.Theme.ripples = !de.lordmeep.meep.ui.Theme.ripples));
        look.rows.add(meepToggle("motion", "Reduced motion", "Turns off zooms, glides and fades. Hover glow stays.", de.lordmeep.meep.ui.Theme.reducedMotion, false,
                () -> de.lordmeep.meep.ui.Theme.reducedMotion = !de.lordmeep.meep.ui.Theme.reducedMotion));
        out.add(look);

        Section snd = new Section("Sounds");
        snd.rows.add(meepToggle("hoversnd", "Hover sounds", "A soft wooden tick when you move onto a button.", MeepConfig.hoverSounds, true,
                () -> MeepConfig.hoverSounds = !MeepConfig.hoverSounds));
        snd.rows.add(meepToggle("clicksnd", "Click sounds", "A gentle water drop when you click, matching the ripple.", MeepConfig.clickSounds, true,
                () -> MeepConfig.clickSounds = !MeepConfig.clickSounds));
        snd.rows.add(meepToggle("startsnd", "Start sound", "The Meep sound when you leave the \"Press any key\" screen.", MeepConfig.startSound, true,
                () -> MeepConfig.startSound = !MeepConfig.startSound));
        UI_VOLUME.set(MeepConfig.uiSoundVolume);
        Row vol = optionRow("meep.uivolume", UI_VOLUME);
        rowInfo.put(vol.id, "Volume of the Meep menu sounds. Minecraft's Master and Interface volume also apply.");
        snd.rows.add(vol);
        out.add(snd);

        Section menu = new Section("Main menu");
        menu.rows.add(meepToggle("splash", "\"Press any key\" start screen", "The zoomed-in start screen after launching the game.", MeepConfig.startSplash, true,
                () -> MeepConfig.startSplash = !MeepConfig.startSplash));
        menu.rows.add(meepToggle("player", "Your skin", "Shows your player on the right side of the main menu.", MeepConfig.showPlayer, true,
                () -> MeepConfig.showPlayer = !MeepConfig.showPlayer));
        menu.rows.add(meepToggle("clock", "Clock", "Date and time in the top right corner.", de.lordmeep.meep.ui.Theme.showClock, true,
                () -> de.lordmeep.meep.ui.Theme.showClock = !de.lordmeep.meep.ui.Theme.showClock));
        menu.rows.add(meepToggle("inbox", "Inbox", "Replies from the MeepOS team to your feedback, behind the letter button in the top right. MeepOS only checks for replies if you have sent something. Off: nothing is checked and the button is hidden.",
                MeepConfig.inbox, true, () -> MeepConfig.inbox = !MeepConfig.inbox));
        menu.rows.add(meepToggle("clock24", "24-hour time", "Show times like 17:30 instead of 5:30 PM – everywhere in MeepOS: clock, calendar, chat, notes and screenshots.",
                MeepConfig.clock24, false, () -> MeepConfig.clock24 = !MeepConfig.clock24));
        menu.rows.add(meepToggle("continue", "\"Continue playing\" card", "Jump back into the world or server you played last.", de.lordmeep.meep.ui.Theme.showContinue, true,
                () -> de.lordmeep.meep.ui.Theme.showContinue = !de.lordmeep.meep.ui.Theme.showContinue));
        menu.rows.add(meepToggle("today", "Today's stats card", "Play time, blocks and distance for today.", de.lordmeep.meep.ui.Theme.showToday, true,
                () -> de.lordmeep.meep.ui.Theme.showToday = !de.lordmeep.meep.ui.Theme.showToday));
        menu.rows.add(meepToggle("compact", "Compact sidebar", "Only icons on the left – the menu slides open when you move the mouse there.",
                MeepConfig.compactSidebar, true, () -> MeepConfig.compactSidebar = !MeepConfig.compactSidebar));
        menu.rows.add(meepToggle("compactcards", "Compact cards", "The cards at the bottom shrink to slim strips – they open when you move the mouse over them.",
                MeepConfig.compactCards, true, () -> MeepConfig.compactCards = !MeepConfig.compactCards));
        menu.rows.add(meepToggle("lightweight", "Lightweight mode", "For slower PCs and laptops: no background particles, no skin preview, no cross-fades, and menu animations at 30 fps.",
                MeepConfig.lightweight, false, () -> {
                    MeepConfig.lightweight = !MeepConfig.lightweight;
                    if (MeepConfig.lightweight) MeepConfig.highQuality = false;
                }));
        menu.rows.add(meepToggle("highquality", "High quality mode", "For fast PCs: menu animations at your full frame rate and softer, slightly longer fades between pages. Uses more CPU while menus move.",
                MeepConfig.highQuality, false, () -> {
                    MeepConfig.highQuality = !MeepConfig.highQuality;
                    if (MeepConfig.highQuality) MeepConfig.lightweight = false;
                }));
        menu.rows.add(meepToggle("calm", "Calm mode", "After a few seconds without input, everything except the greeting fades away. Move the mouse to bring it back.",
                MeepConfig.calmMode, true, () -> MeepConfig.calmMode = !MeepConfig.calmMode));
        out.add(menu);

        Section chatSec = new Section("Chat");
        chatSec.rows.add(meepToggle("modernchat", "Modern chat", "One calm surface instead of black bars, filters, the time on hover and a right-click menu to copy messages. Messages keep their colours and font.",
                MeepConfig.modernChat, true, () -> MeepConfig.modernChat = !MeepConfig.modernChat));
        chatSec.rows.add(meepToggle("chatshort", "Short closed chat", "While the chat is closed, show at most 5 lines.",
                MeepConfig.chatShort, true, () -> MeepConfig.chatShort = !MeepConfig.chatShort));
        chatSec.rows.add(meepToggle("chatgroup", "Group repeated messages", "The same message several times in a row becomes one line with \"×4\". Click the badge in the open chat to unfold it.",
                MeepConfig.chatGroup, true, () -> MeepConfig.chatGroup = !MeepConfig.chatGroup));
        chatSec.rows.add(meepToggle("chatdividers", "Hide divider lines", "Empty lines and lines like ──── are hidden while the chat is closed. In the open chat they are dimmed.",
                MeepConfig.chatHideDividers, true, () -> MeepConfig.chatHideDividers = !MeepConfig.chatHideDividers));
        chatSec.rows.add(meepToggle("chatmentions", "Highlight mentions", "Messages that mention your name get a soft highlight.",
                MeepConfig.chatMentions, true, () -> MeepConfig.chatMentions = !MeepConfig.chatMentions));
        chatSec.rows.add(meepToggle("chathistory", "Long chat history", "Keep up to 5000 lines instead of 100, and keep the chat when you switch servers or worlds.",
                MeepConfig.chatLongHistory, true, () -> MeepConfig.chatLongHistory = !MeepConfig.chatLongHistory));
        out.add(chatSec);

        Section tabSec = new Section("Tab list & scoreboard");
        tabSec.rows.add(meepToggle("moderntab", "Modern tab list", "A calm, rounded tab list with small ping bars. Everything the server sends stays exactly the same: header and footer lines, name colours and prefixes, order and custom layouts.",
                MeepConfig.modernTab, true, () -> MeepConfig.modernTab = !MeepConfig.modernTab));
        tabSec.rows.add(meepToggle("modernscore", "Modern scoreboard", "A calm, rounded scoreboard on the right. All lines, colours and the title come from the server unchanged.",
                MeepConfig.modernScoreboard, true, () -> MeepConfig.modernScoreboard = !MeepConfig.modernScoreboard));
        tabSec.rows.add(meepToggle("scorenumbers", "Scoreboard numbers", "Show the numbers (usually red) on the right side of the scoreboard.",
                MeepConfig.scoreNumbers, false, () -> MeepConfig.scoreNumbers = !MeepConfig.scoreNumbers));
        tabSec.rows.add(link("meep.layout.tab", "Edit tab list layout", "Move and resize the tab list",
                "Opens a preview with example data. Drag to move, drag the corner or scroll to resize, double-click to reset.",
                () -> minecraft.gui.setScreen(new MeepHudEditorScreen(this, "tab"))));
        tabSec.rows.add(link("meep.layout.score", "Edit scoreboard layout", "Move and resize the scoreboard",
                "Opens a preview with example data. Drag to move, drag the corner or scroll to resize, double-click to reset.",
                () -> minecraft.gui.setScreen(new MeepHudEditorScreen(this, "scoreboard"))));
        out.add(tabSec);

        Section dbg = new Section("Debug screen & game modes");
        boolean other = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("betterf3");
        dbg.rows.add(meepToggle("moderndebug", "Modern F3 screen", "F3 as calm cards: position, world, what you look at, performance and system. Everything comes from Minecraft's own F3 entries, mods included, and follows what you set in F3 + F6."
                + (other ? " BetterF3 is installed: while this is on, MeepOS' version is shown instead." : ""),
                MeepConfig.modernDebug, true, () -> MeepConfig.modernDebug = !MeepConfig.modernDebug));
        F3_ANIM.set(MeepConfig.f3AnimMs / 10);
        Row f3a = optionRow("meep.f3anim", F3_ANIM);
        f3a.label = "F3 animation";
        rowTitle.put(f3a.id, f3a.label);
        rowInfo.put(f3a.id, "How long F3 takes to slide in and out. Off opens and closes it instantly.");
        dbg.rows.add(f3a);
        dbg.rows.add(meepToggle("moderndebugopts", "Modern F3 + F6 options", "Choose what F3 shows with readable names, groups, search and presets.",
                MeepConfig.modernDebugOptions, true, () -> MeepConfig.modernDebugOptions = !MeepConfig.modernDebugOptions));
        dbg.rows.add(meepToggle("moderngamemode", "Modern game mode switcher", "F3 + F4 shows a small, rounded switcher that says what each game mode does. Same keys as vanilla.",
                MeepConfig.modernGameModeSwitcher, true, () -> MeepConfig.modernGameModeSwitcher = !MeepConfig.modernGameModeSwitcher));
        dbg.rows.add(link("meep.layout.f3", "Edit F3 layout", "Move and resize each F3 card",
                "Opens a preview with example cards. Drag to move, drag the corner or scroll to resize, double-click to reset.",
                () -> minecraft.gui.setScreen(new MeepHudEditorScreen(this, "f3"))));
        out.add(dbg);
        if (!MeepConfig.chatHidden.isEmpty()) {
            Section hid = new Section("Hidden chat messages");
            for (String pat : new java.util.ArrayList<>(MeepConfig.chatHidden)) {
                Row t = new Row();
                t.id = "meep.hidden." + Integer.toHexString(pat.hashCode());
                t.kind = Kind.VALUE;
                t.label = pat.length() > 60 ? pat.substring(0, 57) + "…" : pat;
                t.sub = "Hidden in chat · numbers can differ";
                t.value = "";
                t.deletable = true;
                deleteActions.put(t.id, () -> {
                    MeepConfig.chatHidden.remove(pat);
                    MeepConfig.save();
                    de.lordmeep.meep.chat.ModernChat.refilter();
                });
                rowTitle.put(t.id, "Hidden message");
                rowInfo.put(t.id, "Messages that look like this are not shown in chat. Remove the rule with the trash button to see them again.");
                hid.rows.add(t);
            }
            out.add(hid);
        }

        Section tools = new Section("Tools");
        tools.rows.add(meepToggle("deathpoint", "Death point", "When you die, a toast shows where, and the spot is saved as a waypoint in Meep Notes (#death).",
                MeepConfig.deathPoint, false, () -> MeepConfig.deathPoint = !MeepConfig.deathPoint));
        tools.rows.add(meepToggle("durability", "Durability guard", "Warns you before a tool breaks and can lock it, so a good pickaxe never breaks by accident.",
                MeepConfig.durabilityGuard, false, () -> MeepConfig.durabilityGuard = !MeepConfig.durabilityGuard));
        if (MeepConfig.durabilityGuard) {
            DURABILITY_AT.set(MeepConfig.durabilityAt);
            Row da = optionRow("meep.durabilityat", DURABILITY_AT);
            da.label = "Durability limit";
            rowTitle.put(da.id, "Durability limit");
            rowInfo.put(da.id, "When a protected tool has this much durability left, you get a toast – and if locking is on, it can't be used until you repair it.");
            tools.rows.add(da);
            tools.rows.add(meepToggle("durablock", "Lock the tool", "At the limit, the tool can't mine, attack or be used anymore. Off: only a warning.",
                    MeepConfig.durabilityBlock, true, () -> MeepConfig.durabilityBlock = !MeepConfig.durabilityBlock));
            tools.rows.add(meepToggle("duraench", "Only enchanted tools", "Plain tools are not protected.",
                    MeepConfig.durabilityOnlyEnchanted, true, () -> MeepConfig.durabilityOnlyEnchanted = !MeepConfig.durabilityOnlyEnchanted));
            tools.rows.add(meepToggle("duranether", "Netherite", "Protect netherite tools, weapons and armor.",
                    MeepConfig.durabilityNetherite, true, () -> MeepConfig.durabilityNetherite = !MeepConfig.durabilityNetherite));
            tools.rows.add(meepToggle("duradia", "Diamond", "Protect diamond tools, weapons and armor.",
                    MeepConfig.durabilityDiamond, true, () -> MeepConfig.durabilityDiamond = !MeepConfig.durabilityDiamond));
            tools.rows.add(meepToggle("durairon", "Iron", "Protect iron (and chainmail) tools, weapons and armor.",
                    MeepConfig.durabilityIron, false, () -> MeepConfig.durabilityIron = !MeepConfig.durabilityIron));
            tools.rows.add(meepToggle("duraother", "Everything else", "Wood, stone, gold, bows, tridents, maces, shears, fishing rods …",
                    MeepConfig.durabilityOther, false, () -> MeepConfig.durabilityOther = !MeepConfig.durabilityOther));
        }
        out.add(tools);

        Section conn = new Section("Servers");
        conn.rows.add(meepToggle("reconnect", "Auto-reconnect", "After a kick or a lost connection, MeepOS joins again after a short countdown. You can cancel it on the disconnect screen.",
                MeepConfig.autoReconnect, true, () -> MeepConfig.autoReconnect = !MeepConfig.autoReconnect));
        if (MeepConfig.autoReconnect) {
            RECONNECT_SECONDS.set(MeepConfig.autoReconnectSeconds);
            Row rs = optionRow("meep.reconnectsec", RECONNECT_SECONDS);
            rs.label = "Countdown";
            rowTitle.put(rs.id, "Countdown");
            rowInfo.put(rs.id, "How long MeepOS waits before joining again. It tries up to 3 times in a row.");
            conn.rows.add(rs);
        }
        conn.rows.add(meepToggle("packsperserver", "Resource packs per server", "Each server remembers the resource packs you used there last. Outside of servers your normal packs come back.",
                MeepConfig.packsPerServer, false, () -> MeepConfig.packsPerServer = !MeepConfig.packsPerServer));
        out.add(conn);

        Section misc = new Section("Behaviour");
        misc.rows.add(meepToggle("reload", "Reload resource packs in the background", "Keeps playing while packs reload, with a small notice instead of the loading screen.",
                MeepConfig.backgroundReload, true, () -> MeepConfig.backgroundReload = !MeepConfig.backgroundReload));
        Row tip = new Row();
        tip.id = "meep.shift";
        tip.kind = Kind.VALUE;
        tip.label = "Vanilla menus";
        tip.value = "Hold Shift while opening";
        rowTitle.put(tip.id, tip.label);
        rowInfo.put(tip.id, "Hold Shift while clicking a menu button to get the normal Minecraft screen instead.");
        misc.rows.add(tip);
        out.add(misc);

        Section rem = new Section("Reminders");
        for (var rm : de.lordmeep.meep.data.Reminders.all()) {
            Row t = new Row();
            t.id = "meep.rem." + rm.id;
            t.kind = Kind.TOGGLE;
            t.label = rm.text;
            t.sub = rm.on ? "Every " + rm.minutes + " min · next in " + de.lordmeep.meep.console.TimerManager.clock(de.lordmeep.meep.data.Reminders.remaining(rm))
                    : rm.builtin ? "Every " + rm.minutes + " min" : "Your reminder · every " + rm.minutes + " min";
            t.on = rm.on;
            t.changed = rm.on;
            clickActions.put(t.id, () -> de.lordmeep.meep.data.Reminders.setOn(rm, !rm.on));
            if (!rm.builtin) {
                t.deletable = true;
                deleteActions.put(t.id, () -> de.lordmeep.meep.data.Reminders.remove(rm));
            }
            resetActions.put(t.id, () -> de.lordmeep.meep.data.Reminders.setOn(rm, false));
            rowTitle.put(t.id, rm.text);
            rowInfo.put(t.id, "Shows a small toast every " + rm.minutes + " minutes while the game is open – in menus and in game."
                    + (rm.builtin ? "" : " Remove it in the console with: reminder remove " + rm.text));
            rem.rows.add(t);
            if (rm.on) {
                OptionInstance<Integer> oi = REMINDER_SLIDERS.computeIfAbsent(rm.id, k -> new OptionInstance<>("meep.options.reminder",
                        OptionInstance.noTooltip(), (cap, v) -> net.minecraft.network.chat.Component.literal("Every " + v + " min"),
                        new OptionInstance.IntRange(1, 120), rm.minutes, v -> de.lordmeep.meep.data.Reminders.setMinutes(rm, v)));
                if (oi.get() != rm.minutes) oi.set(rm.minutes);
                Row sl = optionRow("meep.remint." + rm.id, oi);
                sl.label = "Interval";
                rowInfo.put(sl.id, "How often \"" + rm.text + "\" shows up.");
                rem.rows.add(sl);
            }
        }
        Row add = new Row();
        add.id = "meep.rem.add";
        add.kind = Kind.ADD;
        add.label = "New reminder";
        add.sub = remNote;
        add.field = remText;
        add.field2 = remMin;
        add.fieldId = "f:remtext";
        add.field2Id = "f:remmin";
        add.unit = "min";
        rowTitle.put(add.id, "New reminder");
        rowInfo.put(add.id, remNote.isEmpty() ? "Type what it should say and how often, then Add. Works in the console too: reminder 30m \"Feed the cat\""
                : remNote);
        rem.rows.add(add);
        Row cal = optionRow("meep.calcard", CAL_CARD);
        cal.label = "Calendar reminder cards";
        rowTitle.put(cal.id, "Calendar reminder cards");
        rowInfo.put(cal.id, "Calendar reminders stay as a card at the top right until you click Done or Snooze in chat or the pause menu. "
                + "If you don't answer, they close themselves after this time.");
        rem.rows.add(cal);
        out.add(rem);

        Section comp = new Section("Companion mods");
        var fl = FabricLoader.getInstance();
        String[][] mods = {{"meepedia", "Meepedia", "The Minecraft wiki, right in your game"},
                {"blockwrapped", "Blockwrapped", "Your Minecraft year in review"}};
        for (String[] md : mods) {
            boolean loaded = fl.isModLoaded(md[0]);
            Row r;
            if (md[0].equals("blockwrapped") && loaded) {
                r = link("meep.mod." + md[0], md[1], md[2], "Opens your Wrapped.",
                        () -> de.lordmeep.meep.integration.BlockwrappedBridge.open(minecraft, this));
            } else if (loaded && de.lordmeep.meep.api.MeepCompanions.get(md[0]) != null) {
                r = link("meep.mod." + md[0], md[1], md[2], "Opens " + md[1] + ".",
                        () -> de.lordmeep.meep.api.MeepCompanions.open(md[0], this));
            } else {
                r = new Row();
                r.id = "meep.mod." + md[0];
                r.kind = Kind.VALUE;
                r.label = md[1];
                r.sub = md[2];
                r.value = loaded ? "Installed" : "Not installed";
                r.enabled = loaded;
                rowTitle.put(r.id, md[1]);
                rowInfo.put(r.id, md[2] + ".");
            }
            comp.rows.add(r);
        }
        out.add(comp);
        return out;
    }

    // =====================================================================================
    // Key binds
    // =====================================================================================

    private static String keyLabel(net.minecraft.client.KeyMapping km) {
        return VanillaWidgets.strip(net.minecraft.client.resources.language.I18n.get(km.getName()));
    }

    private static String catLabel(net.minecraft.client.KeyMapping km) {
        return VanillaWidgets.strip(km.getCategory().label().getString());
    }

    /** F3-Kombis (Debug-Kategorie außer F3 selbst) liegen auf einer eigenen Ebene: F3+A kollidiert nicht mit A. */
    private static boolean isDebugCombo(net.minecraft.client.KeyMapping km) {
        if (!km.getCategory().equals(net.minecraft.client.KeyMapping.Category.DEBUG)) return false;
        String n = km.getName();
        return !n.equals("key.debug.modifier") && !n.equals("key.debug.overlay");
    }

    /** Gruppierungsschlüssel für Konflikte: Ebene + Taste. */
    private static String conflictKey(net.minecraft.client.KeyMapping km) {
        return (isDebugCombo(km) ? "debug:" : isCtrlCombo(km) ? "ctrl:" : "normal:") + km.saveString();
    }

    /** Meep Console: wird immer mit Strg gedrückt. */
    private static boolean isCtrlCombo(net.minecraft.client.KeyMapping km) {
        return km.getName().equals("key.meepos.console");
    }

    private static boolean isF3Base(net.minecraft.client.KeyMapping km) {
        String n = km.getName();
        return n.equals("key.debug.modifier") || n.equals("key.debug.overlay");
    }

    private String debugModifierName() {
        for (net.minecraft.client.KeyMapping km : options.keyMappings)
            if (km.getName().equals("key.debug.modifier") && !km.isUnbound())
                return VanillaWidgets.strip(km.getTranslatedKeyMessage().getString());
        return "F3";
    }

    private List<Section> keySections() {
        net.minecraft.client.KeyMapping[] all = options.keyMappings.clone();
        java.util.Arrays.sort(all);
        // Konflikte: gleiche Taste, beide belegt
        Map<String, List<net.minecraft.client.KeyMapping>> byKey = new HashMap<>();
        for (net.minecraft.client.KeyMapping km : all) if (!km.isUnbound()) byKey.computeIfAbsent(conflictKey(km), k -> new ArrayList<>()).add(km);

        keyCategories.clear();
        for (net.minecraft.client.KeyMapping km : all) if (!keyCategories.contains(catLabel(km))) keyCategories.add(catLabel(km));

        String q = keySearch.text.trim().toLowerCase(Locale.ROOT);
        Map<String, Section> sections = new LinkedHashMap<>();
        int count = 0;
        for (net.minecraft.client.KeyMapping km : all) {
            List<net.minecraft.client.KeyMapping> same = km.isUnbound() ? List.of() : byKey.getOrDefault(conflictKey(km), List.of());
            // F3 (Modifier) und F3 (Debug-Overlay) teilen sich absichtlich eine Taste
            if (isF3Base(km)) same = same.stream().filter(o -> o == km || !isF3Base(o)).toList();
            boolean conflict = same.size() > 1;
            boolean show = switch (keyMode) {
                case "name" -> q.isEmpty() || keyLabel(km).toLowerCase(Locale.ROOT).contains(q);
                case "key" -> filterKey == null || (!km.isUnbound() && km.matches(filterKey));
                case "unbound" -> km.isUnbound();
                case "category" -> filterCategory == null || catLabel(km).equals(filterCategory);
                case "conflicts" -> conflict;
                case "changed" -> !km.isDefault();
                case "mods" -> !km.getCategory().id().getNamespace().equals("minecraft");
                default -> true;
            };
            if (!show) continue;
            count++;
            Row r = new Row();
            r.id = "km." + km.getName();
            r.kind = Kind.KEY;
            r.label = keyLabel(km);
            r.value = km.isUnbound() ? "" : (isDebugCombo(km) ? debugModifierName() + " + " : isCtrlCombo(km) ? "Ctrl + " : "") + VanillaWidgets.strip(km.getTranslatedKeyMessage().getString());
            r.changed = !km.isDefault();
            r.conflict = conflict;
            r.listening = km == listening;
            if (conflict) {
                // nächste Aktion mit derselben Taste, alphabetisch nach Name (am Ende wieder von vorn)
                List<net.minecraft.client.KeyMapping> sorted = new ArrayList<>(same);
                sorted.sort(java.util.Comparator.comparing((net.minecraft.client.KeyMapping k) -> keyLabel(k).toLowerCase(Locale.ROOT)).thenComparing(net.minecraft.client.KeyMapping::getName));
                jumpTargets.put(r.id, sorted.get((sorted.indexOf(km) + 1) % sorted.size()));
                r.jump = true;
            }
            if (r.id.equals(flashRow)) {
                float t = (System.currentTimeMillis() - flashStart) / (float) FLASH_MS;
                r.flash = t >= 1 ? 0 : (float) Math.pow(1 - t, 1.6);
            }
            if (conflict) {
                net.minecraft.client.KeyMapping other = same.get(0) == km ? same.get(1) : same.get(0);
                String more = same.size() > 2 ? " +" + (same.size() - 2) : "";
                r.sub = "also used by " + keyLabel(other) + (other.getCategory().equals(km.getCategory()) ? "" : " (" + catLabel(other) + ")") + more;
            }
            rowKeys.put(r.id, km);
            rowTitle.put(r.id, r.label);
            String def = km.getDefaultKey().equals(com.mojang.blaze3d.platform.InputConstants.UNKNOWN) ? "none"
                    : VanillaWidgets.strip(km.getDefaultKey().getDisplayName().getString());
            rowInfo.put(r.id, catLabel(km) + " · default: " + def + ". Click the key, then press a new one. Esc cancels; Backspace or None removes the key.");
            sections.computeIfAbsent(catLabel(km), Section::new).rows.add(r);
        }
        String label = switch (keyMode) {
            case "unbound" -> count == 1 ? " key bind without a key" : " key binds without a key";
            case "conflicts" -> count == 1 ? " key bind shares its key" : " key binds share a key";
            case "changed" -> count == 1 ? " key bind changed from default" : " key binds changed from default";
            case "mods" -> count == 1 ? " key bind from mods" : " key binds from mods";
            default -> " key binds";
        };
        keyNote = count == 0 ? "Nothing here – all good" : count + label;
        return new ArrayList<>(sections.values());
    }

    private void bindKey(com.mojang.blaze3d.platform.InputConstants.Key key) {
        if (listening == null) return;
        listening.setKey(key);
        net.minecraft.client.KeyMapping.resetMapping();
        options.save();
        listening = null;
        markDirty();
    }

    private void setKeyMode(String mode) {
        keyMode = mode;
        keyMenuOpen = false;
        catMenuOpen = false;
        captureFilter = mode.equals("key") && filterKey == null;
        SCROLL.put("keys", 0.0);
        if (mode.equals("name")) {
            focus(keySearch);
        } else {
            focus(null);
        }
    }

    private static final java.util.Set<String> KNOWN_VANILLA = java.util.Set.of("options.skinCustomisation", "options.sounds", "options.video",
            "options.controls", "options.language", "options.chat", "options.resourcepack", "options.accessibility", "options.telemetry",
            "options.credits_and_attribution", "options.online");

    private AbstractWidget vanillaButton(String key) {
        for (AbstractWidget w : vanillaButtons) if (VanillaWidgets.key(w).equals(key)) return w;
        return null;
    }

    private void addVanillaLink(Section s, String id, String key, String label, String sub) {
        AbstractWidget w = vanillaButton(key);
        if (w == null) return;
        Row r = link(id, label, sub, sub + ".", () -> VanillaWidgets.click(w));
        r.enabled = w.isActive();
        if (!r.enabled) {
            String tip = VanillaWidgets.tooltip(w);
            if (tip != null && !tip.isBlank()) r.sub = tip;
        }
        s.rows.add(r);
    }

    // =====================================================================================
    // Aktionen
    // =====================================================================================

    private static boolean ctrlDown() {
        return com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_LCONTROL)
                || com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_RCONTROL);
    }

    private void switchTab(String id) {
        switch (id) {
            case "console" -> {
                minecraft.gui.setScreen(new MeepConsoleHubScreen(this, null));
                return;
            }
            case "packs" -> {
                AbstractWidget w = vanillaButton("options.resourcepack");
                if (w != null) VanillaWidgets.click(w);
                return;
            }

            default -> {
            }
        }
        SCROLL.put(tab, scrollOf(tab));
        tab = id;
        lastTab = id;
        if (!search.text.isEmpty()) {
            search.setText("");
            focus(null);
        }
    }

    private double scrollOf(String id) {
        return SCROLL.getOrDefault(id, 0.0);
    }

    /** Iris-Shaderauswahl über Iris' öffentliche API (per Reflection, Iris ist optional). */
    /** Name eines geladenen Mods für randloses Vollbild (z. B. Cubes Without Borders, Borderless Windowed) oder null. */
    private static String borderlessMod() {
        for (var c : FabricLoader.getInstance().getAllMods()) {
            String id = c.getMetadata().getId().toLowerCase(Locale.ROOT), name = c.getMetadata().getName();
            String n = name.toLowerCase(Locale.ROOT);
            if (id.contains("borderless") || n.contains("borderless") || n.contains("without borders") || id.equals("cwb")) return name;
        }
        return null;
    }

    private static final String BWV = "me.cutebow.borderless_windowed_vulkan.BorderlessWindowedVulkanConfig";

    /** Fenster / Vollbild / Randlos (nur mit Borderless Windowed Vulkan). */
    private static final OptionInstance<String> DISPLAY_MODE = new OptionInstance<>("meep.options.displayMode",
            OptionInstance.noTooltip(), (cap, v) -> net.minecraft.network.chat.Component.literal(switch (v) {
                case "fullscreen" -> "Fullscreen";
                case "borderless" -> "Borderless fullscreen";
                default -> "Windowed";
            }), new OptionInstance.Enum<>(List.of("windowed", "fullscreen", "borderless"), com.mojang.serialization.Codec.STRING), "windowed", v -> {
                net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
                boolean border = v.equals("borderless"), full = v.equals("fullscreen");
                // Randlos = Vollbild an + Borderless Windowed Vulkan an (der Mod schaltet dann das exklusive Vollbild ab)
                setBwv(border);
                boolean fs = full || border;
                if (mc.options.fullscreen().get() != fs) mc.options.fullscreen().set(fs);
                mc.options.save();
            });

    /** Zustand von Borderless Windowed Vulkan, oder null wenn der Mod fehlt bzw. sich geändert hat. */
    private static Boolean bwvEnabled() {
        if (!FabricLoader.getInstance().isModLoaded("borderless_windowed_vulkan")) return null;
        try {
            Object cfg = Class.forName(BWV).getMethod("get").invoke(null);
            return cfg.getClass().getField("enabled").getBoolean(cfg);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void setBwv(boolean on) {
        try {
            Class<?> c = Class.forName(BWV);
            Object cfg = c.getMethod("get").invoke(null);
            cfg.getClass().getField("enabled").setBoolean(cfg, on);
            Object handler = c.getField("HANDLER").get(null);
            handler.getClass().getMethod("save").invoke(handler);
        } catch (Throwable t) {
            System.err.println("[Meep] Borderless umschalten: " + t);
        }
    }

    private void openBorderless() {
        de.lordmeep.meep.MeepOS.showVanillaOnce();
        minecraft.gui.setScreen(new net.minecraft.client.gui.screens.options.VideoSettingsScreen(this, minecraft, options));
    }

    private void openIris() {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object inst = api.getMethod("getInstance").invoke(null);
            Object screen = api.getMethod("openMainIrisScreenObj", Object.class).invoke(inst, this);
            if (screen instanceof net.minecraft.client.gui.screens.Screen sc) minecraft.gui.setScreen(sc);
        } catch (Throwable t) {
            System.err.println("[Meep] Iris-Screen nicht verfügbar: " + t);
        }
    }

    private void addReminder() {
        String text = remText.text.strip();
        int min;
        try {
            min = Integer.parseInt(remMin.text.strip());
        } catch (NumberFormatException e) {
            min = -1;
        }
        if (text.isEmpty()) {
            remNote = "Type what the reminder should say first.";
        } else if (min < 1 || min > 600) {
            remNote = "How often? Use minutes between 1 and 600.";
        } else {
            var res = de.lordmeep.meep.data.Reminders.addOrReuse(text, min);
            remNote = res.message();
            if (res.ok()) {
                remText.setText("");
                focus(null);
            }
            MeepToast.show(res.ok() ? "clock" : "alert", res.ok() ? "Reminder ready" : "Already there", remNote);
            markDirty();
            return;
        }
        MeepToast.show("alert", "New reminder", remNote);
        markDirty();
    }

    @Override
    protected void onSubmit(TextField tf) {
        if (tf == remText || tf == remMin) addReminder();
        else super.onSubmit(tf);
    }

    private void selectLanguage(String code) {
        var lm = minecraft.getLanguageManager();
        if (code.equals(lm.getSelected())) return;
        lm.setSelected(code);
        options.languageCode = code;
        options.save();
        minecraft.reloadResourcePacks();
    }

    private void resetTab() {
        for (Section s : sectionsFor(tab)) {
            for (Row r : s.rows) {
                OptionInstance<?> o = rowOptions.get(r.id);
                if (o != null) resetOption(o);
            }
        }
        if (tab.equals("skin")) for (PlayerModelPart p : PlayerModelPart.values()) options.setModelPart(p, true);
        if (tab.equals("meep")) MeepConfig.resetAppearance();
        if (tab.equals("keys")) {
            for (net.minecraft.client.KeyMapping km : options.keyMappings) km.setKey(km.getDefaultKey());
            net.minecraft.client.KeyMapping.resetMapping();
            options.save();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void resetOption(OptionInstance o) {
        try {
            Object init = acc(o).meep$initial();
            if (!Objects.equals(o.get(), init)) setValue(o, init);
        } catch (Throwable ignored) {
        }
    }

    private void openCommunity(String url) {
        if (url == null || url.isBlank()) {
            MeepToast.show("clock", "Coming soon", "This link goes live together with the MeepOS release");
            return;
        }
        net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, java.net.URI.create(url));
    }

    private void fileButton(int i) {
        Path dir = minecraft.gameDirectory.toPath();
        switch (i) {
            case 0 -> Blaze3D.openPath(dir);
            case 1 -> Blaze3D.openPath(dir.resolve("screenshots"));
            case 2 -> Blaze3D.openPath(dir.resolve("logs"));
            case 3 -> minecraft.keyboardHandler.setClipboard(systemInfo());
            default -> {
            }
        }
    }

    private String systemInfo() {
        var fl = FabricLoader.getInstance();
        String meep = fl.getModContainer("meepos").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
        return "Minecraft " + SharedConstants.getCurrentVersion().name() + "\nFabric Loader "
                + fl.getModContainer("fabricloader").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?")
                + "\nMeepOS " + meep + "\nMods: " + fl.getAllMods().size() + "\nJava " + System.getProperty("java.version")
                + "\nOS " + System.getProperty("os.name") + " " + System.getProperty("os.version");
    }

    @Override
    protected void onAction(String id) {
        int c = id.indexOf(':');
        String kind = c > 0 ? id.substring(0, c) : id, rid = c > 0 ? id.substring(c + 1) : "";
        switch (kind) {
            case "back" -> onClose();
            case "tab" -> switchTab(rid);
            case "resettab" -> resetTab();
            case "jump" -> {
                net.minecraft.client.KeyMapping target = jumpTargets.get(rid);
                if (target != null) {
                    String tid = "km." + target.getName();
                    // Ziel im aktuellen Filter unsichtbar → dessen Kategorie öffnen
                    if (!rowKeys.containsKey(tid)) {
                        setKeyMode("category");
                        filterCategory = catLabel(target);
                    }
                    pendingScrollTo = tid;
                    flashRow = tid;
                    flashStart = System.currentTimeMillis();
                }
            }
            case "unbind" -> {
                net.minecraft.client.KeyMapping km = rowKeys.get(rid);
                if (km != null) {
                    km.setKey(com.mojang.blaze3d.platform.InputConstants.UNKNOWN);
                    net.minecraft.client.KeyMapping.resetMapping();
                    options.save();
                    if (listening == km) listening = null;
                }
            }
            case "key" -> {
                net.minecraft.client.KeyMapping km = rowKeys.get(rid);
                if (km != null) {
                    listening = km;
                    focus(null);
                }
            }
            case "kf" -> {
                if (!search.text.isEmpty() && (rid.equals("menu") || rid.startsWith("mode:") || rid.equals("close") || rid.equals("panel"))) {
                    if (rid.equals("menu")) keyMenuOpen = !keyMenuOpen;
                    else if (rid.startsWith("mode:")) {
                        searchMode = rid.substring(5);
                        keyMenuOpen = false;
                        SCROLL.put("search", 0.0);
                    } else if (rid.equals("close")) keyMenuOpen = false;
                    markDirty();
                    return;
                }
                if (rid.equals("menu")) {
                    keyMenuOpen = !keyMenuOpen;
                    catMenuOpen = false;
                } else if (rid.startsWith("mode:")) {
                    setKeyMode(rid.substring(5));
                } else if (rid.equals("cat")) {
                    catMenuOpen = !catMenuOpen;
                    keyMenuOpen = false;
                } else if (rid.startsWith("catsel:")) {
                    int i = Integer.parseInt(rid.substring(7));
                    filterCategory = i < 0 || i >= keyCategories.size() ? null : keyCategories.get(i);
                    catMenuOpen = false;
                    SCROLL.put("keys", 0.0);
                } else if (rid.equals("capture")) {
                    captureFilter = true;
                } else if (rid.equals("clearkey")) {
                    filterKey = null;
                } else if (rid.equals("close")) {
                    keyMenuOpen = false;
                    catMenuOpen = false;
                }
            }
            case "vibe" -> Vibes.select(Integer.parseInt(rid));
            case "theme" -> {
                de.lordmeep.meep.ui.Palette.mode = Integer.parseInt(rid);
                MeepConfig.save();
            }
            case "accent" -> {
                de.lordmeep.meep.ui.Theme.accentIndex = Integer.parseInt(rid);
                MeepConfig.save();
            }
            case "lock" -> {
                SoundSource src = rowSound.get(rid);
                if (src != null) {
                    if (!MeepConfig.lockedVolumes.remove(src.getName())) MeepConfig.lockedVolumes.add(src.getName());
                    MeepConfig.save();
                }
            }
            case "banner" -> {
                // Den echten „Video Settings…“-Button klicken: Sodium/Reese's hängen sich genau dort ein
                AbstractWidget w = vanillaButton("options.video");
                if (w != null) VanillaWidgets.click(w);
                else minecraft.gui.setScreen(new VideoSettingsScreen(this, minecraft, options));
            }
            case "row" -> {
                Runnable a = clickActions.get(rid);
                if (a != null) a.run();
                else {
                    OptionInstance<?> o = rowOptions.get(rid);
                    if (o != null) cycle(o, 1);
                }
            }
            case "next" -> {
                OptionInstance<?> o = rowOptions.get(rid);
                if (o != null) cycle(o, 1);
            }
            case "prev" -> {
                OptionInstance<?> o = rowOptions.get(rid);
                if (o != null) cycle(o, -1);
            }
            case "reset" -> {
                OptionInstance<?> o = rowOptions.get(rid);
                net.minecraft.client.KeyMapping km = rowKeys.get(rid);
                Runnable ra = resetActions.get(rid);
                if (ra != null) {
                    ra.run();
                } else if (km != null) {
                    km.setKey(km.getDefaultKey());
                    net.minecraft.client.KeyMapping.resetMapping();
                    options.save();
                } else if (o != null) resetOption(o);
                else if (rid.startsWith("skin.")) {
                    for (PlayerModelPart p : PlayerModelPart.values()) if (rid.equals("skin." + p.name())) options.setModelPart(p, true);
                }
            }
            case "btn" -> {
                int k = rid.lastIndexOf(':');
                if (k > 0 && rid.startsWith("files")) fileButton(Integer.parseInt(rid.substring(k + 1)));
                if (k > 0 && rid.startsWith("devreport")) {
                    if (rid.endsWith(":0")) {
                        minecraft.keyboardHandler.setClipboard(systemInfo() + "\n\n" + de.lordmeep.meep.data.ModOverlap.report());
                        MeepToast.show("copy", "Debug report copied", "Paste it into a bug report or a message");
                    } else {
                        de.lordmeep.meep.data.ModOverlap.refresh();
                    }
                }
                if (rid.startsWith("meep.rem.add")) addReminder();
            }
            case "rowdel" -> {
                Runnable a = deleteActions.get(rid);
                if (a != null) a.run();
            }
            default -> {
            }
        }
        markDirty();
    }

    // ---------- Tasten ----------

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int key = event.key();
        if (listening != null) {
            if (event.isEscape()) {
                listening = null;
                markDirty();
            } else if (key == com.mojang.blaze3d.platform.InputConstants.KEY_BACKSPACE || key == com.mojang.blaze3d.platform.InputConstants.KEY_DELETE) {
                bindKey(com.mojang.blaze3d.platform.InputConstants.UNKNOWN);
            } else {
                bindKey(com.mojang.blaze3d.platform.InputConstants.getKey(event));
            }
            return true;
        }
        if (captureFilter) {
            if (!event.isEscape()) filterKey = com.mojang.blaze3d.platform.InputConstants.getKey(event);
            captureFilter = false;
            markDirty();
            return true;
        }
        if ((keyMenuOpen || catMenuOpen) && event.isEscape()) {
            keyMenuOpen = catMenuOpen = false;
            markDirty();
            return true;
        }
        // Strg+F im Key-binds-Tab: Namenssuche
        if (tab.equals("keys") && search.text.isEmpty() && event.hasControlDown() && key == com.mojang.blaze3d.platform.InputConstants.KEY_F) {
            if (!keyMode.equals("name")) setKeyMode("name");
            focus(keySearch);
            keySearch.selectAll();
            markDirty();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (listening != null && event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
            // „None“ im Tasten-Feld: Taste entfernen statt Linksklick zu belegen
            Frame.Hit h = frame.hitAt(event.x() * (frame.vw / width), event.y() * (frame.vh / height));
            if (h != null && h.id().startsWith("unbind:")) {
                bindKey(com.mojang.blaze3d.platform.InputConstants.UNKNOWN);
                return true;
            }
        }
        if (listening != null) {
            bindKey(com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return true;
        }
        if (captureFilter) {
            filterKey = com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(event.button());
            captureFilter = false;
            markDirty();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    // ---------- Slider ----------

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void dragTo(double vx, boolean commit) {
        OptionInstance o = rowOptions.get(dragId);
        double[] geo = SettingsListView.SLIDERS.get(dragId);
        if (o == null || geo == null || !(o.values() instanceof OptionInstance.SliderableValueSet sv)) return;
        double f = Math.max(0, Math.min(1, (vx - geo[0]) / Math.max(1, geo[1])));
        Object v = sv.fromSliderValue(f);
        SoundSource dragged = rowSound.get(dragId);
        if (dragged != null && ctrlDown()) {
            for (SoundSource src : SoundSource.values()) {
                if (src != dragged && MeepConfig.lockedVolumes.contains(src.getName())) continue;
                OptionInstance so = options.getSoundSourceOptionInstance(src);
                if (!Objects.equals(so.get(), v)) so.set(v);
            }
            markDirty();
            return;
        }
        if (sv.applyValueImmediately() || commit) {
            if (!Objects.equals(o.get(), v)) o.set(v);
            pending = null;
            pendingId = null;
        } else {
            pending = v;
            pendingId = dragId;
        }
        markDirty();
    }

    @Override
    protected void onClick(Frame.Hit hit, double vx, double vy, boolean doubleClick) {
        if (hit != null && hit.id().startsWith("sl:")) {
            dragId = hit.id().substring(3);
            dragTo(vx, false);
            return;
        }
        super.onClick(hit, vx, vy, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragId != null) {
            dragTo(event.x() * (frame.vw / width), false);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragId != null) {
            dragTo(event.x() * (frame.vw / width), true);
            dragId = null;
        }
        return super.mouseReleased(event);
    }

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        if (vx < SettingsListView.SIDEBAR) return true;
        String key = search.text.isEmpty() ? tab : "search";
        SCROLL.put(key, scrollOf(key) - amount * 60);
        return true;
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        if (tf == keySearch) SCROLL.put("keys", 0.0);
        else if (tf == langSearch) SCROLL.put("language", 0.0);
        else SCROLL.put("search", 0.0);
    }

    @Override
    protected boolean onFieldEscape(TextField tf) {
        if (!tf.text.isEmpty()) {
            tf.setText("");
            return true;
        }
        focus(null);
        return true;
    }

    // =====================================================================================
    // Zeichnen
    // =====================================================================================

    @Override
    protected boolean extraAnimating(long now) {
        return flashRow != null && System.currentTimeMillis() - flashStart < FLASH_MS + 100;
    }

    @Override
    protected String redrawKey() {
        return options.languageCode + "|" + tab + "|" + de.lordmeep.meep.ui.Theme.accentIndex + "|" + de.lordmeep.meep.ui.Palette.mode + de.lordmeep.meep.ui.Palette.opacity + "|" + MeepConfig.vibe + MeepConfig.vibeEffects + "|" + (tab.equals("audio") && ctrlDown()) + "|" + keySearch.text + "|" + langSearch.text;
    }

    @Override
    protected boolean redrawAllOnHover() {
        return true; // die Infozeile unten erklärt die Zeile unter der Maus
    }

    @Override
    protected String transitionKey() {
        return tab;
    }

    @Override
    protected void draw(Ui u) {
        clickActions.clear();
        resetActions.clear();
        rowOptions.clear();
        rowImpact.clear();
        rowSound.clear();
        rowKeys.clear();
        jumpTargets.clear();
        rowInfo.clear();
        rowTitle.clear();

        SettingsListView.Model m = new SettingsListView.Model();
        m.search = search;
        m.query = search.text.trim();
        fillTabs(m, minecraft);
        m.active = tab;

        if (!m.query.isEmpty()) {
            buildSearch(m);
        } else {
            TabInfo ti = info(tab);
            m.title = ti.label();
            m.sections = sectionsFor(tab);
            int changed = 0;
            for (Section s : m.sections) for (Row r : s.rows) if (r.changed) changed++;
            m.subtitle = ti.description() + (changed > 0 ? " · " + changed + " changed from default" : "");
            m.resetTab = changed > 0 && !tab.equals("language");
            if (tab.equals("video")) {
                if (FabricLoader.getInstance().isModLoaded("sodium")) {
                    m.banner = new SettingsListView.Banner();
                    m.banner.icon = "bolt";
                    m.banner.title = "Sodium video settings";
                    m.banner.sub = "Performance, advanced graphics and culling options";
                }
                if (options.isRestartRequiredToApplyVideoSettings()) {
                    m.notice = new SettingsListView.Banner();
                    m.notice.warning = true;
                    m.notice.icon = "alert";
                    m.notice.title = "Restart required";
                    m.notice.sub = "Some video changes only apply after restarting the game.";
                }
            }
            if (tab.equals("language")) {
                m.filterField = langSearch;
                m.filterId = "f:langsearch";
            }
            if (tab.equals("about")) {
                m.about = new SettingsListView.AboutCard();
                m.about.title = "MeepOS";
                m.about.version = FabricLoader.getInstance().getModContainer("meepos").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("");
                m.about.sub = "Minecraft " + SharedConstants.getCurrentVersion().name() + " · Fabric · "
                        + FabricLoader.getInstance().getAllMods().size() + " mods · Java " + Runtime.version().feature();
                m.about.account = minecraft.getUser().getName();
                m.about.accountSub = "Microsoft account";
            }
            if (tab.equals("mods") && m.sections.isEmpty()) m.empty = "None of your mods add a settings button here.";
            if (tab.equals("keys")) {
                SettingsListView.KeyFilter f = new SettingsListView.KeyFilter();
                f.modes = KEY_MODES;
                for (String[] md : KEY_MODES) {
                    if (md[0].equals(keyMode)) {
                        f.modeLabel = md[1];
                        f.modeIcon = md[2];
                    }
                }
                f.input = switch (keyMode) {
                    case "name" -> SettingsListView.KeyFilter.Input.TEXT;
                    case "key" -> SettingsListView.KeyFilter.Input.KEY;
                    case "category" -> SettingsListView.KeyFilter.Input.CATEGORY;
                    default -> SettingsListView.KeyFilter.Input.NONE;
                };
                f.field = keySearch;
                f.capturing = captureFilter;
                f.captured = filterKey == null ? null : VanillaWidgets.strip(filterKey.getDisplayName().getString());
                f.category = filterCategory;
                f.categories.addAll(keyCategories);
                f.menuOpen = keyMenuOpen;
                f.catOpen = catMenuOpen;
                f.note = keyNote;
                m.keyFilter = f;
                if (m.sections.isEmpty()) m.empty = keyMode.equals("name") ? "No key bind matches." : keyNote;
                if (listening != null) {
                    m.infoTitle = keyLabel(listening);
                }
            }
        }
        m.scroll = scrollOf(m.query.isEmpty() ? tab : "search");
        if (pendingScrollTo != null && m.query.isEmpty()) {
            m.scrollTo = pendingScrollTo;
            pendingScrollTo = null;
        }

        // Infozeile: Zeile unter der Maus
        String hov = frame.hover;
        String rid = null;
        if (hov != null) {
            int c = hov.indexOf(':');
            if (c > 0) rid = hov.substring(c + 1);
        }
        if (hov != null && hov.startsWith("accent:")) {
            var acc = de.lordmeep.meep.ui.Theme.ACCENTS[Integer.parseInt(rid)];
            m.infoTitle = acc.name();
            m.infoText = "Click to use this accent color in every Meep menu.";
        } else if (hov != null && hov.startsWith("vibe:")) {
            var vb = Vibes.ALL[Integer.parseInt(rid)];
            m.infoTitle = vb.name();
            m.infoText = vb.info();
        } else if (hov != null && hov.startsWith("theme:")) {
            var md = de.lordmeep.meep.ui.Palette.MODES[Integer.parseInt(rid)];
            m.infoTitle = md.name() + " theme";
            m.infoText = md.light() ? "Light panels with dark text in every Meep menu." : "Dark panels in every Meep menu" + (md.sat() > 0 ? ", tinted " + md.name().toLowerCase(java.util.Locale.ROOT) + "." : ".");
        } else if (hov != null && hov.startsWith("lock:") && rowSound.containsKey(rid)) {
            boolean locked = MeepConfig.lockedVolumes.contains(rowSound.get(rid).getName());
            m.infoTitle = locked ? "Locked" : "Lock this volume";
            m.infoText = locked ? "Stays where it is when you change all volumes with Ctrl. Click to unlock."
                    : "Locked volumes don't move when you hold Ctrl and change all volumes at once.";
        } else if (hov != null && hov.startsWith("jump:") && jumpTargets.containsKey(rid)) {
            net.minecraft.client.KeyMapping t = jumpTargets.get(rid);
            m.infoTitle = "Jump to " + keyLabel(t);
            m.infoText = "Next action on the same key (" + catLabel(t) + "). Keep clicking to cycle through all of them.";
        } else if (rid != null && rowTitle.containsKey(rid)) {
            m.infoTitle = rowTitle.get(rid);
            m.infoText = rowInfo.getOrDefault(rid, "");
            OptionHelp.Impact imp = rowImpact.get(rid);
            if (imp != null) {
                m.infoImpact = imp.label;
                m.infoImpactColor = imp.color;
            }
        } else if (hov != null && hov.startsWith("tab:")) {
            TabInfo ti = info(hov.substring(4));
            m.infoTitle = ti.label();
            m.infoText = ti.description();
        } else if (!m.query.isEmpty()) {
            m.infoTitle = "Search";
            m.infoText = "Change settings right here, or press Esc to clear the search.";
        } else {
            m.infoTitle = info(tab).label();
            m.infoText = "Hover a setting to see what it does.";
        }

        SettingsListView.draw(u, m);
        SCROLL.put(m.query.isEmpty() ? tab : "search", m.scroll);
    }

    private void buildSearch(SettingsListView.Model m) {
        String q = m.query.toLowerCase(Locale.ROOT);
        Section results = new Section("Settings");
        Section areas = new Section("Sections");
        int count = 0, areaCount = 0;
        java.util.Set<String> tabsHit = new java.util.LinkedHashSet<>();
        for (TabInfo t : TABS) {
            if (List.of("packs", "mods", "keys", "console").contains(t.id())) continue;
            for (Section s : sectionsFor(t.id())) {
                // Bereich als Treffer
                if (!searchMode.equals("settings") && s.title != null && !s.rows.isEmpty() && s.title.toLowerCase(Locale.ROOT).contains(q)) {
                    String first = s.rows.get(0).id;
                    String tabId = t.id();
                    int n = s.rows.size();
                    Row r = link("area." + tabId + "." + s.title, s.title, t.label() + " · " + n + (n == 1 ? " setting" : " settings"),
                            "Jumps to the " + s.title + " section in " + t.label() + ".", () -> {
                                search.setText("");
                                switchTab(tabId);
                                pendingScrollTo = first;
                                flashRow = first;
                                flashStart = System.currentTimeMillis();
                            });
                    r.tab = t.label();
                    r.tabIcon = t.icon();
                    areas.rows.add(r);
                    areaCount++;
                }
                if (searchMode.equals("sections") || t.id().equals("about")) continue;
                for (Row r : s.rows) {
                    if (r.kind == Kind.RADIO || r.kind == Kind.BUTTONS || r.kind == Kind.ADD) continue;
                    String hay = (r.label + " " + r.value + " " + (r.sub == null ? "" : r.sub) + " " + rowInfo.getOrDefault(r.id, "")).toLowerCase(Locale.ROOT);
                    if (!hay.contains(q)) continue;
                    r.tab = t.label();
                    r.tabIcon = t.icon();
                    results.rows.add(r);
                    tabsHit.add(t.label());
                    count++;
                }
            }
        }
        // Tabs selbst als Treffer
        Section tabs = new Section("Tabs");
        if (!searchMode.equals("settings")) {
            for (TabInfo t : TABS) {
                if ((t.label() + " " + t.description()).toLowerCase(Locale.ROOT).contains(q)) {
                    Row r = link("goto." + t.id(), t.label(), t.description(), "Opens the " + t.label() + " tab.", () -> switchTab(t.id()));
                    tabs.rows.add(r);
                }
            }
        }
        if (!areas.rows.isEmpty()) m.sections.add(areas);
        if (!results.rows.isEmpty()) m.sections.add(results);
        if (!tabs.rows.isEmpty()) m.sections.add(tabs);
        m.title = "Results for “" + m.query + "”";
        String areaText = areaCount == 0 ? "" : areaCount + (areaCount == 1 ? " section" : " sections");
        String setText = count == 0 ? "" : count + (count == 1 ? " setting" : " settings") + " in " + tabsHit.size() + (tabsHit.size() == 1 ? " tab" : " tabs");
        String both = areaText.isEmpty() ? setText : setText.isEmpty() ? areaText : setText + " · " + areaText;
        m.subtitle = both.isEmpty() ? "Nothing found" : both;
        if (m.sections.isEmpty()) m.empty = "Nothing matches. Try another word.";

        // Filter: Einstellungen oder Bereiche
        SettingsListView.KeyFilter f = new SettingsListView.KeyFilter();
        f.modes = SEARCH_MODES;
        for (String[] md : SEARCH_MODES) {
            if (md[0].equals(searchMode)) {
                f.modeLabel = md[1];
                f.modeIcon = md[2];
            }
        }
        f.input = SettingsListView.KeyFilter.Input.NONE;
        f.note = both.isEmpty() ? "Nothing found for “" + m.query + "”" : both;
        f.menuOpen = keyMenuOpen;
        m.keyFilter = f;
    }

    // =====================================================================================
    // Schließen
    // =====================================================================================

    @Override
    public void removed() {
        options.save();
        if (options.mipmapLevels().get() != oldMipmaps || options.maxAnisotropyBit().get() != oldAniso
                || options.textureFiltering().get() != oldFiltering) {
            minecraft.updateMaxMipLevel(options.mipmapLevels().get());
            minecraft.delayTextureReload();
            oldMipmaps = options.mipmapLevels().get();
            oldAniso = options.maxAnisotropyBit().get();
            oldFiltering = options.textureFiltering().get();
        }
        super.removed();
    }

    @Override
    public void onClose() {
        vanilla.onClose();
    }

}
