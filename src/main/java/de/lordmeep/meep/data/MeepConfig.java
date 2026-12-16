package de.lordmeep.meep.data;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

import de.lordmeep.meep.ui.Theme;

/** config/meepos.json – Aussehen und Schalter. */
public final class MeepConfig {

    public static boolean replaceMenus = true;
    public static boolean showPlayer = true;
    /** Hauptmenü: Seitenleiste eingeklappt (nur Icons), klappt beim Drüberfahren auf. */
    public static boolean compactSidebar = true;
    public static boolean compactCards = true;
    /** Uhrzeiten im 24-Stunden-Format statt AM/PM */
    public static boolean clock24 = false;
    /** Für schwache Rechner: keine Partikel, keine Spielerfigur, kein Überblenden, Animationen mit 30 Bildern/s. */
    public static boolean lightweight = false;
    /** High quality: Menü-Animationen mit voller Bildrate, längere weiche Übergänge (für schnelle PCs). */
    public static boolean highQuality = false;
    /** Modernes Chatfenster: runde Hintergründe, Filter, Uhrzeit beim Drüberfahren, Rechtsklick-Menü. */
    public static boolean modernChat = true;
    /** Moderne Tabliste und modernes Scoreboard (Inhalte bleiben wie vom Server) */
    public static boolean modernTab = true;
    public static boolean modernScoreboard = true;
    /** Zahlen (meist rot) rechts im Scoreboard anzeigen */
    public static boolean scoreNumbers = false;
    /** F3 als Karten, F3 + F6 im MeepOS-Stil, kleiner Spielmodus-Wechsler (F3 + F4) */
    public static boolean modernDebug = true;
    public static boolean modernDebugOptions = true;
    /** Nachkommastellen der Koordinaten im F3 (0–3) */
    public static int f3Decimals = 1;
    /** Dauer der F3-Auf-/Zuklapp-Animation in ms (0 = sofort) */
    public static int f3AnimMs = 150;
    /** F3-Einträge, die außerhalb von F3 (immer an) als volle Karte statt minimal erscheinen */
    public static final java.util.Set<String> f3Full = new java.util.LinkedHashSet<>();
    /** Eigene F3-Voreinstellungen: Name → (Eintrag → never/in_overlay/always_on) */
    public static final java.util.Map<String, java.util.Map<String, String>> f3Presets = new java.util.LinkedHashMap<>();
    public static boolean modernGameModeSwitcher = true;
    /** Geschlossener Chat zeigt höchstens 5 Zeilen. */
    public static boolean chatShort = true;
    /** Gleiche Nachricht direkt hintereinander → eine Zeile mit „×N“. */
    public static boolean chatGroup = true;
    /** Trennlinien/Leerzeilen im geschlossenen Chat ausblenden. */
    public static boolean chatHideDividers = true;
    /** Nachrichten mit dem eigenen Namen hervorheben. */
    public static boolean chatMentions = true;
    /** Lange Chat-History (5000 Zeilen), bleibt beim Server-/Weltwechsel erhalten. */
    public static boolean chatLongHistory = true;
    /** Ausgeblendete Chatnachrichten (Muster: Text mit Ziffernfolgen als #). */
    public static final java.util.List<String> chatHidden = new java.util.ArrayList<>();
    /** Todespunkt: Toast + Marker in den Meep Notes. */
    public static boolean deathPoint = false;
    /** Haltbarkeits-Schutz. */
    public static boolean durabilityGuard = false;
    public static int durabilityAt = 10;
    public static boolean durabilityBlock = true;
    public static boolean durabilityNetherite = true, durabilityDiamond = true, durabilityIron = false, durabilityOther = false;
    public static boolean durabilityOnlyEnchanted = true;
    /** Nach Kick/Verbindungsabbruch automatisch neu verbinden. */
    public static boolean autoReconnect = true;
    public static int autoReconnectSeconds = 10;
    /** Resourcepacks pro Server merken. */
    public static boolean packsPerServer = false;
    public static final java.util.Map<String, java.util.List<String>> serverPacks = new java.util.LinkedHashMap<>();
    /** Entwicklermodus: Debug-Infos und Mod-Überschneidungen im Detail. */
    public static boolean devMode = false;
    /** Hauptmenü: nach ein paar Sekunden ohne Eingabe blendet alles bis auf den Gruß aus. */
    public static boolean calmMode = true;
    /** Antworten vom Team auf Feedback (Brief-Knopf oben rechts) */
    public static boolean inbox = true;
    /** Bevorzugter Name für die Begrüßung (leer = Accountname). */
    public static String displayName = "";
    /** Favorisierte Server (Adressen, klein geschrieben). */
    public static final java.util.Set<String> favorites = new java.util.LinkedHashSet<>();
    /** Sortierung der Serverliste: custom, played, recent, name. */
    public static String serverSort = "played";
    /** Ressourcen im Hintergrund neu laden (kleiner Kasten statt Ladescreen). */
    public static boolean backgroundReload = true;
    public static boolean startSplash = true;
    /** Weiches Scrollen in Meep-Menüs; Stärke 10–100 %. */
    public static boolean smoothScroll = true;
    public static int smoothScrollStrength = 50;
    public static boolean hoverSounds = true, clickSounds = true, startSound = true;
    public static int uiSoundVolume = 60;
    /** Kalender-Karten schließen sich nach so vielen Minuten selbst (0 = nie) */
    public static int calendarCardMinutes = 30;
    public static String vibe = "none";
    public static boolean vibeEffects = true;
    public static int vibeVolume = 70, vibeMutedFrom = 0;
    /** Ausgeblendete Karten im Pausemenü ("where", "stat:Jumps" …). */
    public static final java.util.LinkedHashSet<String> pauseHidden = new java.util.LinkedHashSet<>();
    /** Lautstärken, die beim gemeinsamen Verstellen (Strg) festbleiben (SoundSource-Namen). */
    public static final java.util.Set<String> lockedVolumes = new java.util.LinkedHashSet<>();
    /** Konsolenfenster: x, y, Breite, Höhe (virtuelle Pixel); Verlauf der Eingaben (neueste zuletzt). */
    public static final double[] consoleRect = {44, 44, 640, 452};
    public static final java.util.List<String> consoleHistory = new java.util.ArrayList<>();

    private static Path file;

    private MeepConfig() {}

    @SuppressWarnings("unchecked")
    public static void load(Path configDir) {
        file = configDir.resolve("meepos.json");
        try {
            if (!Files.exists(file)) {
                save();
                return;
            }
            Object o = Json.parse(Files.readString(file, StandardCharsets.UTF_8));
            if (!(o instanceof Map<?, ?>)) return;
            Map<String, Object> m = (Map<String, Object>) o;
            Theme.accentIndex = (int) Json.getLong(m, "accent");
            if (m.containsKey("theme")) de.lordmeep.meep.ui.Palette.mode = (int) Math.max(0, Math.min(de.lordmeep.meep.ui.Palette.MODES.length - 1, Json.getLong(m, "theme")));
            if (m.containsKey("panelOpacity")) de.lordmeep.meep.ui.Palette.opacity = (int) Math.max(0, Math.min(100, Json.getLong(m, "panelOpacity")));
            if (m.get("notesPanels") instanceof Map<?, ?> np) {
                de.lordmeep.meep.ui.NotesView.sideOpen = !Boolean.FALSE.equals(np.get("leftOpen"));
                de.lordmeep.meep.ui.NotesView.infoOpen = !Boolean.FALSE.equals(np.get("rightOpen"));
                if (np.get("leftWidth") instanceof Number n1) de.lordmeep.meep.ui.NotesView.sideW = Math.max(de.lordmeep.meep.ui.NotesView.SIDE_MIN, Math.min(de.lordmeep.meep.ui.NotesView.SIDE_MAX, n1.doubleValue()));
                if (np.get("rightWidth") instanceof Number n2) de.lordmeep.meep.ui.NotesView.infoW = Math.max(de.lordmeep.meep.ui.NotesView.INFO_MIN, Math.min(de.lordmeep.meep.ui.NotesView.INFO_MAX, n2.doubleValue()));
            }
            hoverSounds = bool(m, "hoverSounds", true);
            if (m.get("vibe") instanceof String vs) vibe = vs;
            vibeEffects = bool(m, "vibeEffects", true);
            if (m.containsKey("vibeMutedFrom")) vibeMutedFrom = (int) Json.getLong(m, "vibeMutedFrom");
            if (m.containsKey("vibeVolume")) vibeVolume = (int) Math.max(0, Math.min(100, Json.getLong(m, "vibeVolume")));
            clickSounds = bool(m, "clickSounds", true);
            startSound = bool(m, "startSound", true);
            if (m.containsKey("calendarCardMinutes")) calendarCardMinutes = (int) Math.max(0, Math.min(240, Json.getLong(m, "calendarCardMinutes")));
            if (m.containsKey("uiSoundVolume")) uiSoundVolume = (int) Math.max(0, Math.min(100, Json.getLong(m, "uiSoundVolume")));
            pauseHidden.clear();
            if (m.get("pauseHidden") instanceof java.util.List<?> ph) for (Object o2 : ph) pauseHidden.add(String.valueOf(o2));
            Theme.showClock = bool(m, "showClock", true);
            Theme.showContinue = bool(m, "showContinue", true);
            Theme.showToday = bool(m, "showToday", true);
            Theme.ripples = bool(m, "ripples", true);
            Theme.reducedMotion = bool(m, "reducedMotion", false);
            replaceMenus = bool(m, "replaceMenus", true);
            showPlayer = bool(m, "showPlayer", true);
            compactSidebar = bool(m, "compactSidebar", true);
            compactCards = bool(m, "compactCards", true);
            clock24 = bool(m, "clock24", false);
            lightweight = bool(m, "lightweight", false);
            highQuality = bool(m, "highQuality", false);
            modernChat = bool(m, "modernChat", true);
            modernTab = bool(m, "modernTab", true);
            modernScoreboard = bool(m, "modernScoreboard", true);
            scoreNumbers = bool(m, "scoreNumbers", false);
            modernDebug = bool(m, "modernDebug", true);
            modernDebugOptions = bool(m, "modernDebugOptions", true);
            if (m.get("f3AnimMs") instanceof Number fa) f3AnimMs = Math.max(0, Math.min(500, fa.intValue()));
            if (m.get("f3Decimals") instanceof Number fd) f3Decimals = Math.max(0, Math.min(3, fd.intValue()));
            f3Full.clear();
            if (m.get("f3Full") instanceof java.util.List<?> fl) for (Object o2 : fl) f3Full.add(String.valueOf(o2));
            f3Presets.clear();
            if (m.get("f3Presets") instanceof java.util.Map<?, ?> fp) for (var pe : fp.entrySet()) {
                if (!(pe.getValue() instanceof java.util.Map<?, ?> pv)) continue;
                java.util.Map<String, String> one = new java.util.LinkedHashMap<>();
                pv.forEach((k2, v2) -> one.put(String.valueOf(k2), String.valueOf(v2)));
                f3Presets.put(String.valueOf(pe.getKey()), one);
            }
            modernGameModeSwitcher = bool(m, "modernGameModeSwitcher", true);
            chatShort = bool(m, "chatShort", true);
            chatGroup = bool(m, "chatGroup", true);
            chatHideDividers = bool(m, "chatHideDividers", true);
            chatMentions = bool(m, "chatMentions", true);
            chatLongHistory = bool(m, "chatLongHistory", true);
            chatHidden.clear();
            if (m.get("chatHidden") instanceof java.util.List<?> hl) for (Object o2 : hl) chatHidden.add(String.valueOf(o2));
            deathPoint = bool(m, "deathPoint", false);
            durabilityGuard = bool(m, "durabilityGuard", false);
            if (m.get("durabilityAt") instanceof Number dn) durabilityAt = Math.max(1, Math.min(200, dn.intValue()));
            durabilityBlock = bool(m, "durabilityBlock", true);
            durabilityNetherite = bool(m, "durabilityNetherite", true);
            durabilityDiamond = bool(m, "durabilityDiamond", true);
            durabilityIron = bool(m, "durabilityIron", false);
            durabilityOther = bool(m, "durabilityOther", false);
            durabilityOnlyEnchanted = bool(m, "durabilityOnlyEnchanted", true);
            autoReconnect = bool(m, "autoReconnect", true);
            if (m.get("autoReconnectSeconds") instanceof Number rn) autoReconnectSeconds = Math.max(3, Math.min(120, rn.intValue()));
            packsPerServer = bool(m, "packsPerServer", false);
            serverPacks.clear();
            if (m.get("serverPacks") instanceof java.util.Map<?, ?> sp)
                sp.forEach((k, v) -> {
                    if (v instanceof java.util.List<?> l) {
                        java.util.List<String> ids = new java.util.ArrayList<>();
                        for (Object o3 : l) ids.add(String.valueOf(o3));
                        serverPacks.put(String.valueOf(k), ids);
                    }
                });
            devMode = bool(m, "devMode", false);
            calmMode = bool(m, "calmMode", true);
            inbox = bool(m, "inbox", true);
            backgroundReload = bool(m, "backgroundReload", true);
            startSplash = bool(m, "startSplash", true);
            smoothScroll = bool(m, "smoothScroll", true);
            if (m.containsKey("smoothScrollStrength")) smoothScrollStrength = (int) Math.max(10, Math.min(100, Json.getLong(m, "smoothScrollStrength")));
            lockedVolumes.clear();
            if (m.get("lockedVolumes") instanceof java.util.List<?> lv) for (Object o2 : lv) lockedVolumes.add(String.valueOf(o2));
            Object dn = m.get("displayName");
            displayName = dn instanceof String str ? str : "";
            favorites.clear();
            if (m.get("favorites") instanceof java.util.List<?> fl) for (Object o2 : fl) favorites.add(String.valueOf(o2).toLowerCase(java.util.Locale.ROOT));
            if (m.get("consoleRect") instanceof java.util.List<?> cr && cr.size() == 4)
                for (int i = 0; i < 4; i++) consoleRect[i] = ((Number) cr.get(i)).doubleValue();
            consoleHistory.clear();
            if (m.get("consoleHistory") instanceof java.util.List<?> ch) for (Object o2 : ch) consoleHistory.add(String.valueOf(o2));
            Object ss = m.get("serverSort");
            if (ss instanceof String str2) serverSort = str2;
        } catch (Exception e) {
            System.err.println("[Meep] Config konnte nicht gelesen werden: " + e);
        }
    }

    public static void save() {
        if (file == null) return;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("accent", Theme.accentIndex);
        m.put("theme", de.lordmeep.meep.ui.Palette.mode);
        m.put("panelOpacity", de.lordmeep.meep.ui.Palette.opacity);
        m.put("pauseHidden", new java.util.ArrayList<>(pauseHidden));
        m.put("hoverSounds", hoverSounds);
        m.put("vibe", vibe);
        m.put("vibeEffects", vibeEffects);
        m.put("vibeVolume", vibeVolume);
        m.put("vibeMutedFrom", vibeMutedFrom);
        m.put("clickSounds", clickSounds);
        m.put("startSound", startSound);
        m.put("uiSoundVolume", uiSoundVolume);
        m.put("calendarCardMinutes", calendarCardMinutes);
        Map<String, Object> np = new LinkedHashMap<>();
        np.put("leftOpen", de.lordmeep.meep.ui.NotesView.sideOpen);
        np.put("rightOpen", de.lordmeep.meep.ui.NotesView.infoOpen);
        np.put("leftWidth", Math.round(de.lordmeep.meep.ui.NotesView.sideW));
        np.put("rightWidth", Math.round(de.lordmeep.meep.ui.NotesView.infoW));
        m.put("notesPanels", np);
        m.put("showClock", Theme.showClock);
        m.put("showContinue", Theme.showContinue);
        m.put("showToday", Theme.showToday);
        m.put("ripples", Theme.ripples);
        m.put("reducedMotion", Theme.reducedMotion);
        m.put("replaceMenus", replaceMenus);
        m.put("showPlayer", showPlayer);
        m.put("compactSidebar", compactSidebar);
        m.put("compactCards", compactCards);
        m.put("clock24", clock24);
        m.put("lightweight", lightweight);
        m.put("highQuality", highQuality);
        m.put("modernChat", modernChat);
        m.put("modernTab", modernTab);
        m.put("modernScoreboard", modernScoreboard);
        m.put("scoreNumbers", scoreNumbers);
        m.put("modernDebug", modernDebug);
        m.put("modernDebugOptions", modernDebugOptions);
        m.put("f3Decimals", f3Decimals);
        m.put("f3AnimMs", f3AnimMs);
        m.put("f3Full", new java.util.ArrayList<>(f3Full));
        m.put("f3Presets", new java.util.LinkedHashMap<>(f3Presets));
        m.put("modernGameModeSwitcher", modernGameModeSwitcher);
        m.put("chatShort", chatShort);
        m.put("chatGroup", chatGroup);
        m.put("chatHideDividers", chatHideDividers);
        m.put("chatMentions", chatMentions);
        m.put("chatLongHistory", chatLongHistory);
        m.put("chatHidden", new java.util.ArrayList<>(chatHidden));
        m.put("deathPoint", deathPoint);
        m.put("durabilityGuard", durabilityGuard);
        m.put("durabilityAt", durabilityAt);
        m.put("durabilityBlock", durabilityBlock);
        m.put("durabilityNetherite", durabilityNetherite);
        m.put("durabilityDiamond", durabilityDiamond);
        m.put("durabilityIron", durabilityIron);
        m.put("durabilityOther", durabilityOther);
        m.put("durabilityOnlyEnchanted", durabilityOnlyEnchanted);
        m.put("autoReconnect", autoReconnect);
        m.put("autoReconnectSeconds", autoReconnectSeconds);
        m.put("packsPerServer", packsPerServer);
        m.put("serverPacks", new java.util.LinkedHashMap<>(serverPacks));
        m.put("devMode", devMode);
        m.put("calmMode", calmMode);
        m.put("inbox", inbox);
        m.put("backgroundReload", backgroundReload);
        m.put("startSplash", startSplash);
        m.put("smoothScroll", smoothScroll);
        m.put("smoothScrollStrength", smoothScrollStrength);
        m.put("lockedVolumes", new java.util.ArrayList<>(lockedVolumes));
        m.put("displayName", displayName);
        m.put("favorites", new java.util.ArrayList<>(favorites));
        m.put("serverSort", serverSort);
        java.util.List<Object> cr = new java.util.ArrayList<>();
        for (double d : consoleRect) cr.add(Math.round(d));
        m.put("consoleRect", cr);
        m.put("consoleHistory", new java.util.ArrayList<>(consoleHistory.subList(Math.max(0, consoleHistory.size() - 100), consoleHistory.size())));
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, Json.write(m), StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.err.println("[Meep] Config konnte nicht gespeichert werden: " + e);
        }
    }

    public static void resetAppearance() {
        Theme.accentIndex = 0;
        de.lordmeep.meep.ui.Palette.mode = 0;
        de.lordmeep.meep.ui.Palette.opacity = 50;
        Theme.showClock = Theme.showContinue = Theme.showToday = Theme.ripples = true;
        Theme.reducedMotion = false;
        showPlayer = true;
        compactSidebar = true;
        compactCards = true;
        clock24 = false;
        lightweight = false;
        highQuality = false;
        calmMode = true;
        inbox = true;
        backgroundReload = true;
        startSplash = true;
        save();
    }

    private static boolean bool(Map<String, Object> m, String key, boolean def) {
        Object v = m.get(key);
        return v instanceof Boolean b ? b : def;
    }
}
