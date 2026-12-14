package de.lordmeep.meep.screen;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;

import de.lordmeep.meep.MeepOS;
import de.lordmeep.meep.console.ConsoleEngine;
import de.lordmeep.meep.console.TimerManager;
import de.lordmeep.meep.data.MeepConfig;
import de.lordmeep.meep.ui.ConsoleView;
import de.lordmeep.meep.ui.Frame;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * Die Meep-Konsole (Strg+K) als frei verschiebbares Fenster über dem Spiel oder dem aktuellen Menü.
 * Solange sie offen ist, ist die Maus frei; das Spiel läuft weiter (kein Pause-Screen) und bleibt scharf.
 */
public class MeepConsoleScreen extends MeepScreen {

    public static final TimerManager TIMERS = new TimerManager();
    private static ConsoleEngine engine;
    private static double scroll;
    /** Die gerade offene Konsole (für Rückmeldungen aus Befehlen). */
    private static MeepConsoleScreen current;

    private final Screen parent;
    private final TextField input = new TextField("", "", 512);
    private List<ConsoleEngine.Suggestion> suggestions = new ArrayList<>();
    private int selected;
    private boolean suggestionsHidden;
    /** Mit Strg+Leertaste geöffnet: auch ohne Eingabe, Teiltreffer, lange Liste. */
    private boolean forced;
    private int historyIndex = -1;
    private String historyDraft = "";
    private boolean collapsed;
    private String footer = "Mouse is free while open";
    private boolean footerGood;
    private long footerUntil;

    // Ziehen / Größe ändern
    private int dragMode; // 0 nichts, 1 verschieben, 2 Größe
    private double dragVX, dragVY;
    private final double[] dragStart = new double[4];

    public MeepConsoleScreen(Screen parent) {
        super("Meep Console");
        this.parent = parent;
        if (engine == null) engine = new ConsoleEngine(ENV);
        // Aus dem angedockten Zustand zurück: eingeklappt weitermachen
        if (docked) {
            collapsed = true;
            docked = false;
        }
    }

    // ------------------------------------------------------------------ Angedockt (eingeklappt, Hintergrund bedienbar)

    /**
     * Eingeklappte Konsole, während der Hintergrund (Menü oder Spiel) den Fokus hat: wird als Leiste über allem
     * gezeichnet; ein Klick darauf (oder Strg + K) holt die Konsole zurück.
     */
    private static boolean docked;
    private static final OverlayCanvas DOCK = new OverlayCanvas("console_dock");
    private static final TextField DOCK_INPUT = new TextField("", "Click here or press Ctrl + K to type", 512);

    public static boolean docked() {
        return docked;
    }

    private static double[] dockRect(double vw) {
        double[] r = MeepConfig.consoleRect;
        double w = Math.max(ConsoleView.MIN_W, Math.min(vw - 20, r[2]));
        double x = Math.max(-w + 120, Math.min(vw - 120, r[0]));
        double y = Math.max(0, Math.min(720 - ConsoleView.TITLE_H, r[1]));
        return new double[]{x, y, w, ConsoleView.collapsedHeight()};
    }

    /** Über dem HUD (screen == null) oder über einem Menü zeichnen. */
    public static void renderDocked(GuiGraphicsExtractor g, Screen screen, int mouseX, int mouseY) {
        if (!docked || screen instanceof MeepConsoleScreen) return;
        Minecraft mc = Minecraft.getInstance();
        int guiW = g.guiWidth(), guiH = g.guiHeight();
        double vw = DOCK.virtualWidth(mc);
        boolean interactive = screen != null;
        double mvx = interactive ? mouseX * (vw / guiW) : -1, mvy = interactive ? mouseY * (720.0 / guiH) : -1;
        var hov = interactive ? DOCK.frame.hitAt(mvx, mvy) : null;
        double[] r = dockRect(vw);
        String key = "d" + (hov == null ? "" : hov.id()) + (int) r[0] + "," + (int) r[1] + "," + (int) r[2] + "|" + de.lordmeep.meep.ui.Theme.accentIndex
                + "|" + (engine == null ? 0 : engine.jobs.size());
        DOCK.render(mc, g, guiW, guiH, mvx, mvy, u -> {
            ConsoleView.Model m = new ConsoleView.Model();
            m.x = r[0];
            m.y = r[1];
            m.w = r[2];
            m.h = r[3];
            m.collapsed = true;
            m.subtitle = interactive ? "Click to type" : "Ctrl + K to type";
            m.lines = List.of();
            int running = 0;
            if (engine != null) for (ConsoleEngine.Job j : engine.jobs) if (j.visible()) running++;
            m.running = running;
            m.input = DOCK_INPUT;
            m.suggestions = List.of();
            m.footer = "";
            ConsoleView.draw(u, m);
        }, key, 0xffffffff);
    }

    /** Klick auf die angedockte Leiste: zurückholen (oder mit × schließen). true = Klick gehörte ihr. */
    public static boolean dockClick(Screen s, MouseButtonEvent e) {
        if (!docked || s instanceof MeepConsoleScreen || e.button() != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) return false;
        Minecraft mc = Minecraft.getInstance();
        double vw = DOCK.virtualWidth(mc);
        double x = e.x() * (vw / s.width), y = e.y() * (720.0 / s.height);
        double[] r = dockRect(vw);
        if (x < r[0] || x > r[0] + r[2] || y < r[1] || y > r[1] + r[3]) return false;
        var hit = DOCK.frame.hitAt(x, y);
        if (hit != null && hit.id().equals("c:close")) {
            docked = false;
            return true;
        }
        if (hit != null && hit.id().startsWith("c:hub:")) {
            docked = false;
            mc.gui.setScreen(new MeepConsoleHubScreen(new MeepConsoleScreen(s), hit.id().substring(6)));
            return true;
        }
        boolean expand = hit != null && hit.id().equals("c:min");
        MeepConsoleScreen c = new MeepConsoleScreen(s);
        if (expand) c.collapsed = false;
        mc.gui.setScreen(c);
        return true;
    }

    /** Eingeklappt und daneben geklickt: Konsole andocken, der Hintergrund bekommt den Fokus (und den Klick). */
    private boolean undockToBackground(MouseButtonEvent event, boolean doubleClick) {
        if (!collapsed) return false;
        double vx = event.x() * (frame.vw / width), vy = event.y() * (frame.vh / height);
        double[] r = MeepConfig.consoleRect;
        if (vx >= r[0] && vx <= r[0] + r[2] && vy >= r[1] && vy <= r[1] + ConsoleView.collapsedHeight()) return false;
        if (TimerOverlay.click(this, event)) return false; // Karten oben rechts bleiben normal klickbar
        MeepConfig.save();
        docked = true;
        Screen back = parent;
        if (back != null && !(back instanceof MeepScreen)) MeepOS.showVanillaOnce();
        minecraft.gui.setScreen(back);
        // Der Klick selbst gilt dem Hintergrund (z. B. ein Knopf in den Einstellungen)
        Screen now = minecraft.gui.screen();
        if (now != null && !(now instanceof MeepConsoleScreen)) {
            try {
                now.mouseClicked(event, doubleClick);
            } catch (Throwable ignored) {
            }
        }
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && undockToBackground(event, doubleClick)) return true;
        return super.mouseClicked(event, doubleClick);
    }

    /** Konsole öffnen (über dem aktuellen Screen, oder ingame ohne Screen). */
    public static void open() {
        Minecraft mc = Minecraft.getInstance();
        Screen cur = mc.gui.screen();
        if (cur instanceof MeepConsoleScreen) return;
        // angedockt: wieder normal öffnen (eingeklappt, wie sie war – siehe Konstruktor)
        mc.gui.setScreen(new MeepConsoleScreen(cur));
    }

    /** Laufende Skripte (für die Anzeige über HUD und Menüs). */
    public static List<ConsoleEngine.Job> jobs() {
        return engine == null ? List.of() : engine.jobs;
    }

    /** Bereitgelegte / laufende / fertige Makros (Karten oben rechts). */
    public static List<ConsoleEngine.MacroCard> cards() {
        return engine == null ? List.of() : engine.cards;
    }

    /** Schlüssel der aktuellen Welt / des Servers (null im Menü). */
    public static String currentScope() {
        return snapScope;
    }

    /** Die Konsole (wird beim ersten Zugriff angelegt, z. B. von den Konsolen-Seiten in den Einstellungen). */
    public static ConsoleEngine engine() {
        if (engine == null) engine = new ConsoleEngine(ENV);
        return engine;
    }

    public Screen parent() {
        return parent;
    }

    /** Text, der beim nächsten Öffnen in der Eingabe steht (z. B. „Try“ im Guide). */
    private static String pendingInput;

    /** Konsole mit vorbereiteter Eingabe öffnen (Enter führt sie aus). */
    public static void openWith(Screen parent, String text) {
        pendingInput = text;
        Minecraft.getInstance().gui.setScreen(parent instanceof MeepConsoleScreen cs ? cs : new MeepConsoleScreen(parent));
    }

    @Override
    protected void init() {
        super.init();
        current = this;
        fields.put("c:input", input);
        focus(input);
        clampRect();
        if (pendingInput != null) {
            // mehrzeilige Beispiele: nur die erste Zeile vorbereiten, Rest über die Zwischenablage
            String t = pendingInput;
            pendingInput = null;
            int nl = t.indexOf('\n');
            if (nl >= 0) {
                minecraft.keyboardHandler.setClipboard(t);
                input.setText(t.substring(0, nl));
                flash("The whole example is in your clipboard – paste it with Ctrl + V", true);
            } else {
                input.setText(t);
                flash("Press Enter to run it", true);
            }
            refreshSuggestions();
            suggestionsHidden = true;
        }
    }

    @Override
    protected Collection<TextField> visibleFields() {
        return List.of(input);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void resize(int w, int h) {
        super.resize(w, h);
        if (parent != null) parent.resize(w, h);
    }

    @Override
    public void tick() {
        super.tick();
        if (parent != null) parent.tick();
    }

    /** Hintergrund: das Menü darunter, oder ingame gar nichts (Welt scharf, kein Abdunkeln). */
    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        if (parent != null) parent.extractRenderStateWithTooltipAndSubtitles(g, -1, -1, delta);
    }

    @Override
    public void onClose() {
        MeepConfig.save();
        Screen back = parent;
        if (back != null && !(back instanceof MeepScreen)) MeepOS.showVanillaOnce();
        minecraft.gui.setScreen(back);
    }

    // ------------------------------------------------------------------ Zeichnen

    @Override
    protected String redrawKey() {
        return input.text + "|" + engine.version.get() + "|" + engine.jobs.size() + "|" + (System.currentTimeMillis() < footerUntil) + "|" + selected + "|" + suggestions.size();
    }

    @Override
    protected void draw(Ui u) {
        clampRect();
        double[] r = MeepConfig.consoleRect;
        ConsoleView.Model m = new ConsoleView.Model();
        m.x = r[0];
        m.y = r[1];
        m.w = r[2];
        m.h = r[3];
        m.collapsed = collapsed;
        m.subtitle = subtitle();
        m.lines = engine.snapshot();
        int running = 0;
        for (ConsoleEngine.Job j : engine.jobs) if (j.visible()) running++;
        m.running = running;
        m.input = input;
        m.more = engine.inBlock();
        m.suggestions = suggestionsHidden ? List.of() : suggestions;
        m.selected = selected;
        m.scroll = scroll;
        boolean flash = System.currentTimeMillis() < footerUntil;
        m.footer = flash ? footer : "Mouse is free while open";
        m.footerGood = flash && footerGood;
        ConsoleView.draw(u, m);
        scroll = m.scroll;
    }

    private String subtitle() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return parent == null ? "" : "Menu";
        String where = mc.getCurrentServer() != null && !mc.isLocalServer() ? mc.getCurrentServer().name
                : mc.getSingleplayerServer() != null ? mc.getSingleplayerServer().getWorldData().getLevelName() : "World";
        String dim = dimension();
        return where + " · " + (dim == null ? "" : dim.substring(0, 1).toUpperCase(Locale.ROOT) + dim.substring(1));
    }

    private void clampRect() {
        double[] r = MeepConfig.consoleRect;
        double vw = frame.vw, vh = frame.vh;
        r[2] = Math.max(ConsoleView.MIN_W, Math.min(vw - 20, r[2]));
        r[3] = Math.max(ConsoleView.MIN_H, Math.min(vh - 20, r[3]));
        r[0] = Math.max(-r[2] + 120, Math.min(vw - 120, r[0]));
        r[1] = Math.max(0, Math.min(vh - ConsoleView.TITLE_H, r[1]));
    }

    private void flash(String text, boolean good) {
        footer = text;
        footerGood = good;
        footerUntil = System.currentTimeMillis() + 2500;
        markDirty();
    }

    // ------------------------------------------------------------------ Eingabe

    private void refreshSuggestions() {
        String upToCaret = input.text.substring(0, Math.min(input.caret, input.text.length()));
        suggestions = forced ? engine.suggest(upToCaret, true) : input.text.isEmpty() ? new ArrayList<>() : engine.suggest(upToCaret);
        selected = 0;
        suggestionsHidden = false;
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        historyIndex = -1;
        refreshSuggestions();
    }

    @Override
    protected void onSubmit(TextField tf) {
        String cmd = input.text;
        forced = false;
        input.setText("");
        suggestions = new ArrayList<>();
        historyIndex = -1;
        scroll = 0;
        if (!cmd.isBlank()) {
            List<String> h = MeepConfig.consoleHistory;
            h.remove(cmd);
            h.add(cmd);
            while (h.size() > 100) h.remove(0);
        }
        Screen before = minecraft.gui.screen();
        engine.run(cmd);
        // im Block: nächste Zeile schon passend einrücken
        if (engine.inBlock()) input.setText(engine.nextIndent());
        // Befehl hat einen anderen Screen geöffnet (open, world, join): Konsole ist schon weg
        if (minecraft.gui.screen() != before) MeepConfig.save();
        markDirty();
    }

    @Override
    protected boolean onFieldEscape(TextField tf) {
        if (!suggestions.isEmpty() && !suggestionsHidden) {
            suggestionsHidden = true;
            forced = false;
            return true;
        }
        if (engine.inBlock()) {
            engine.cancelBlock();
            input.setText("");
            markDirty();
            return true;
        }
        onClose();
        return true;
    }

    private void applySuggestion() {
        if (suggestions.isEmpty() || suggestionsHidden) return;
        ConsoleEngine.Suggestion s = suggestions.get(Math.max(0, Math.min(selected, suggestions.size() - 1)));
        String t = input.text;
        int caret = Math.min(input.caret, t.length());
        int from = Math.min(s.from(), caret);
        // Rest des Worts hinter dem Cursor mit ersetzen (Vorschlag mitten im Wort)
        int end = caret;
        while (end < t.length() && (Character.isLetterOrDigit(t.charAt(end)) || t.charAt(end) == '_')) end++;
        input.setText(t.substring(0, from) + s.insert() + t.substring(end));
        input.caret = input.anchor = from + s.insert().length();
        forced = false;
        refreshSuggestions();
        // gleicher Text nochmal vorgeschlagen? Dann zu
        if (suggestions.size() == 1 && suggestions.get(0).insert().equals(s.insert())) suggestions = new ArrayList<>();
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int key = event.key();
        boolean ctrl = event.hasControlDown();
        if (ctrl && MeepOS.isConsoleKey(event)) {
            onClose();
            return true;
        }
        if (ctrl && key == InputConstants.KEY_C && !input.hasSelection()) {
            int n = engine.stopAll();
            flash(n == 0 ? "Nothing is running" : n == 1 ? "Stopped 1 script" : "Stopped " + n + " scripts", n > 0);
            return true;
        }
        if (ctrl && key == InputConstants.KEY_L) {
            engine.clearLines();
            markDirty();
            return true;
        }
        if (ctrl && key == InputConstants.KEY_SPACE) {
            forced = true;
            refreshSuggestions();
            if (suggestions.isEmpty()) flash("Nothing to suggest here", false);
            markDirty();
            return true;
        }
        boolean sugOpen = !suggestions.isEmpty() && !suggestionsHidden;
        if (key == InputConstants.KEY_TAB) {
            if (event.hasShiftDown()) {
                // Shift+Tab: bis zu 4 Leerzeichen am Zeilenanfang entfernen
                String t = input.text;
                int n = 0;
                while (n < 4 && n < t.length() && t.charAt(n) == ' ') n++;
                if (n > 0) {
                    int caret = input.caret;
                    input.setText(t.substring(n));
                    input.caret = input.anchor = Math.max(0, caret - n);
                    onFieldChanged(input);
                }
            } else if (sugOpen) {
                applySuggestion();
            } else {
                // Tab ohne offene Vorschläge: 4 Leerzeichen einrücken
                input.insert("    ");
                suggestions = new ArrayList<>();
            }
            markDirty();
            return true;
        }
        if (key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN) {
            boolean up = key == InputConstants.KEY_UP;
            if (sugOpen) {
                selected = Math.floorMod(selected + (up ? -1 : 1), suggestions.size());
            } else {
                List<String> h = MeepConfig.consoleHistory;
                if (h.isEmpty()) return true;
                if (historyIndex < 0) {
                    if (!up) return true;
                    historyDraft = input.text;
                    historyIndex = h.size() - 1;
                } else {
                    historyIndex += up ? -1 : 1;
                }
                if (historyIndex < 0) historyIndex = 0;
                if (historyIndex >= h.size()) {
                    historyIndex = -1;
                    input.setText(historyDraft);
                } else {
                    input.setText(h.get(historyIndex));
                }
                suggestions = new ArrayList<>();
            }
            markDirty();
            return true;
        }
        if (key == InputConstants.KEY_PAGEUP || key == InputConstants.KEY_PAGEDOWN) {
            scroll += (key == InputConstants.KEY_PAGEUP ? 1 : -1) * (MeepConfig.consoleRect[3] - 120);
            markDirty();
            return true;
        }
        if (focusedField == null) focus(input);
        return super.keyPressed(event);
    }

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        double[] r = MeepConfig.consoleRect;
        if (vx < r[0] || vx > r[0] + r[2] || vy < r[1] || vy > r[1] + r[3]) return false;
        scroll += amount * 42;
        return true;
    }

    @Override
    protected void onAction(String id) {
        // alles läuft über onClick (braucht Koordinaten fürs Ziehen)
    }

    @Override
    protected void onClick(Frame.Hit hit, double vx, double vy, boolean doubleClick) {
        String id = hit == null ? "" : hit.id();
        double[] r = MeepConfig.consoleRect;
        if (id.equals("passive:c:title") || id.equals("passive:c:resize")) {
            if (doubleClick && id.equals("passive:c:title")) {
                collapsed = !collapsed;
            } else {
                dragMode = id.equals("passive:c:title") ? 1 : 2;
                dragVX = vx;
                dragVY = vy;
                System.arraycopy(r, 0, dragStart, 0, 4);
            }
        } else if (id.equals("c:close")) {
            onClose();
            return;
        } else if (id.startsWith("c:hub:")) {
            minecraft.gui.setScreen(new MeepConsoleHubScreen(this, id.substring(6)));
            return;
        } else if (id.equals("c:clear")) {
            engine.clearLines();
            scroll = 0;
        } else if (id.equals("c:min")) {
            collapsed = !collapsed;
        } else if (id.startsWith("c:sug:")) {
            selected = Integer.parseInt(id.substring(6));
            applySuggestion();
        } else if (id.startsWith("c:line:")) {
            int i = Integer.parseInt(id.substring(7));
            List<ConsoleEngine.Line> snap = engine.snapshot();
            if (i < snap.size()) {
                ConsoleEngine.Line l = snap.get(i);
                String copy = l.kind() == ConsoleEngine.Kind.INPUT ? l.text() : l.copy() != null ? l.copy() : l.text();
                if (l.kind() == ConsoleEngine.Kind.ROW && l.copy() != null) {
                    // Welt-/Serverliste, Beispiele aus help: in die Eingabe übernehmen
                    input.setText(l.copy());
                    refreshSuggestions();
                    suggestionsHidden = true;
                    flash("Press Enter to run it", true);
                } else if (l.kind() == ConsoleEngine.Kind.INPUT && doubleClick) {
                    input.setText(l.text());
                    refreshSuggestions();
                } else {
                    minecraft.keyboardHandler.setClipboard(copy);
                    flash("Copied: " + copy + (l.kind() == ConsoleEngine.Kind.INPUT ? "  · double-click to reuse" : ""), true);
                }
            }
        }
        focus(input);
        markDirty();
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragMode != 0) {
            double vx = event.x() * (frame.vw / width), vy = event.y() * (frame.vh / height);
            double[] r = MeepConfig.consoleRect;
            if (dragMode == 1) {
                r[0] = dragStart[0] + vx - dragVX;
                r[1] = dragStart[1] + vy - dragVY;
            } else {
                r[2] = dragStart[2] + vx - dragVX;
                r[3] = dragStart[3] + vy - dragVY;
            }
            clampRect();
            markDirty();
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragMode != 0) {
            dragMode = 0;
            MeepConfig.save();
        }
        return super.mouseReleased(event);
    }

    // ------------------------------------------------------------------ Spiel-Anbindung

    static String dimension() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        String path = mc.level.dimension().identifier().getPath();
        return switch (path) {
            case "the_nether" -> "nether";
            case "the_end" -> "end";
            default -> path;
        };
    }

    /** Stand pro Tick, damit Skripte aus ihrem Thread Position usw. lesen können, ohne aufs Spiel zu warten. */
    private static volatile double[] snapPos;
    private static volatile String snapDim, snapScope, snapScopeName;
    private static volatile boolean snapScreen;

    public static void tickSnapshot() {
        GameEnv g = ENV;
        snapPos = g.positionImpl();
        snapDim = g.dimensionImpl();
        snapScope = g.scopeImpl();
        snapScopeName = g.scopeNameImpl();
        snapScreen = Minecraft.getInstance().gui.screen() != null;
    }

    private static final GameEnv ENV = new GameEnv();

    private static final class GameEnv implements ConsoleEngine.Env {
        /** Auf dem Spiel-Thread ausführen (Skripte laufen in eigenen Threads). */
        private static <T> T main(java.util.function.Supplier<T> s) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.isSameThread()) return s.get();
            try {
                return mc.submit(s).get(10, java.util.concurrent.TimeUnit.SECONDS);
            } catch (java.util.concurrent.ExecutionException e) {
                if (e.getCause() instanceof RuntimeException re) throw re;
                throw new ConsoleEngine.ConsoleError("The game had a problem: " + e.getCause());
            } catch (java.util.concurrent.TimeoutException e) {
                throw new ConsoleEngine.ConsoleError("The game didn't answer in time.");
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ConsoleEngine.ConsoleError("Stopped.");
            }
        }

        private static boolean onMain() {
            return Minecraft.getInstance().isSameThread();
        }

        @Override
        public double[] position() {
            return onMain() ? positionImpl() : snapPos;
        }

        @Override
        public String dimension() {
            return onMain() ? dimensionImpl() : snapDim;
        }

        @Override
        public String scope() {
            return onMain() ? scopeImpl() : snapScope;
        }

        @Override
        public String scopeName() {
            return onMain() ? scopeNameImpl() : snapScopeName;
        }

        @Override
        public List<String> servers() {
            return main(this::serversImpl);
        }

        @Override
        public String open(String target, String arg) {
            return main(() -> openImpl(target, arg));
        }

        @Override
        public String loadWorld(String name) {
            return main(() -> loadWorldImpl(name));
        }

        @Override
        public String joinServer(String name) {
            return main(() -> joinServerImpl(name));
        }

        @Override
        public Object query(String key, double[] pos, String arg) {
            return main(() -> queryImpl(key, pos, arg));
        }

        @Override
        public boolean screenOpen() {
            return onMain() ? Minecraft.getInstance().gui.screen() != null : snapScreen;
        }

        @Override
        public void alert(String text) {
            main(() -> {
                Minecraft mc = Minecraft.getInstance();
                mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_PLING, 1.4f));
                if (mc.player != null) mc.player.sendOverlayMessage(net.minecraft.network.chat.Component.literal("🔔 " + text));
                return null;
            });
        }

        private Path meepFile(String name) {
            return FabricLoader.getInstance().getConfigDir().resolve("meep").resolve(name);
        }

        @Override
        public String readFile(String name) {
            try {
                Path f = meepFile(name);
                return Files.exists(f) ? Files.readString(f) : null;
            } catch (Exception e) {
                return null;
            }
        }

        @Override
        public String writeFile(String name, String text) {
            try {
                Path f = meepFile(name);
                Files.createDirectories(f.getParent());
                Files.writeString(f, text);
                return f.toAbsolutePath().toString();
            } catch (Exception e) {
                throw new ConsoleEngine.ConsoleError("Couldn't write " + name + ": " + e.getMessage());
            }
        }

        /** Gedrückt gehaltene Tasten (zum Loslassen bei stop). */
        private final java.util.Set<net.minecraft.client.KeyMapping> held = java.util.concurrent.ConcurrentHashMap.newKeySet();

        @Override
        public String action(String what, double[] args) {
            return main(() -> actionImpl(what, args));
        }

        private String actionImpl(String what, double[] args) {
            Minecraft mc = Minecraft.getInstance();
            if (what.equals("release")) {
                for (var k : held) k.setDown(false);
                held.clear();
                return null;
            }
            var p = mc.player;
            if (p == null) return "You're not in a world right now.";
            if (!mc.hasSingleplayerServer()) return "Player actions only work in singleplayer.";
            var o = mc.options;
            switch (what) {
                case "look" -> {
                    p.setYRot((float) args[0]);
                    p.setXRot((float) args[1]);
                    p.yRotO = p.getYRot();
                    p.xRotO = p.getXRot();
                    return null;
                }
                case "select" -> {
                    p.getInventory().setSelectedSlot((int) args[0]);
                    return null;
                }
                default -> {
                }
            }
            String[] parts = what.split(":", 2);
            if (parts.length != 2) return "Unknown action " + what;
            net.minecraft.client.KeyMapping k = switch (parts[1]) {
                case "attack" -> o.keyAttack;
                case "use" -> o.keyUse;
                case "jump" -> o.keyJump;
                case "sneak" -> o.keyShift;
                case "sprint" -> o.keySprint;
                case "forward" -> o.keyUp;
                case "back" -> o.keyDown;
                case "left" -> o.keyLeft;
                case "right" -> o.keyRight;
                case "drop" -> o.keyDrop;
                default -> null;
            };
            if (k == null) return "Unknown action " + parts[1];
            switch (parts[0]) {
                case "click" -> ((de.lordmeep.meep.mixin.KeyMappingAccessor) k).meep$setClickCount(((de.lordmeep.meep.mixin.KeyMappingAccessor) k).meep$getClickCount() + 1);
                case "down" -> {
                    k.setDown(true);
                    held.add(k);
                }
                case "up" -> {
                    k.setDown(false);
                    held.remove(k);
                }
                default -> {
                    return "Unknown action " + what;
                }
            }
            return null;
        }
        private static Minecraft mc() {
            return Minecraft.getInstance();
        }

        /** Screen, zu dem geöffnete Menüs zurückkehren (das, was unter der Konsole lag). */
        private Screen back() {
            Screen s = mc().gui.screen();
            return s instanceof MeepConsoleScreen c ? c.parent() : s;
        }

        private double[] positionImpl() {
            var p = mc().player;
            return p == null ? null : new double[]{p.getX(), p.getY(), p.getZ()};
        }

        private String dimensionImpl() {
            return MeepConsoleScreen.dimension();
        }

        @Override
        public List<String> worlds() {
            List<String> out = new ArrayList<>();
            Path saves = FabricLoader.getInstance().getGameDir().resolve("saves");
            if (!Files.isDirectory(saves)) return out;
            try (Stream<Path> s = Files.list(saves)) {
                s.filter(p -> Files.isRegularFile(p.resolve("level.dat"))).forEach(p -> out.add(p.getFileName().toString()));
            } catch (Exception ignored) {
            }
            out.sort(String.CASE_INSENSITIVE_ORDER);
            return out;
        }

        private ServerList serverList() {
            ServerList l = new ServerList(mc());
            l.load();
            return l;
        }

        private List<String> serversImpl() {
            List<String> out = new ArrayList<>();
            ServerList l = serverList();
            for (int i = 0; i < l.size(); i++) out.add(l.get(i).name);
            return out;
        }

        @Override
        public List<String> modIds() {
            List<String> out = new ArrayList<>();
            for (var c : FabricLoader.getInstance().getAllMods()) if (c.getContainingMod().isEmpty()) out.add(c.getMetadata().getId());
            out.sort(String.CASE_INSENSITIVE_ORDER);
            return out;
        }

        @Override
        public List<String> settingsTabs() {
            return MeepSettingsScreen.tabIds();
        }

        private String openImpl(String target, String arg) {
            Minecraft mc = mc();
            Screen back = back();
            switch (target) {
                case "settings", "options" -> {
                    String tab = arg == null ? null : arg.strip().toLowerCase(Locale.ROOT);
                    if (tab != null && !MeepSettingsScreen.tabIds().contains(tab))
                        return "There's no settings tab '" + arg + "'. Tabs: " + String.join(", ", MeepSettingsScreen.tabIds());
                    MeepSettingsScreen.open(back, tab == null ? MeepSettingsScreen.lastTabOr("video") : tab);
                }
                case "keys", "keybinds" -> MeepSettingsScreen.open(back, "keys");
                case "mods" -> {
                    if (arg != null) {
                        String id = arg.strip().toLowerCase(Locale.ROOT);
                        if (FabricLoader.getInstance().getModContainer(id).isEmpty()) return "No mod with the id '" + arg + "'.";
                        MeepModsScreen.preselect(id);
                    }
                    MeepTitleScreen.openMods(back);
                }
                case "worlds", "singleplayer" -> {
                    if (mc.level != null) return "Leave your world first.";
                    mc.gui.setScreen(new SelectWorldScreen(back));
                }
                case "servers", "multiplayer" -> {
                    if (mc.level != null) return "Leave your world first.";
                    mc.gui.setScreen(new JoinMultiplayerScreen(back));
                }
                case "notes" -> mc.gui.setScreen(new MeepNotesScreen(back));
                case "screenshots" -> {
                    MeepNotesScreen.openSection("screenshots");
                    mc.gui.setScreen(new MeepNotesScreen(back));
                }
                case "shot" -> {
                    String name = arg == null || arg.isBlank() || arg.strip().equals("last") ? "last" : arg.strip().endsWith(".png") ? arg.strip() : arg.strip() + ".png";
                    mc.gui.setScreen(new MeepNotesScreen(back, name));
                }
                case "folder", "game" -> folder(FabricLoader.getInstance().getGameDir());
                case "wrapped", "blockwrapped" -> {
                    if (!de.lordmeep.meep.integration.BlockwrappedBridge.open(mc, back)) return "Blockwrapped isn't installed.";
                }
                default -> {
                    return "Can't open '" + target + "'. Try: " + String.join(", ", ConsoleEngine.OPEN_TARGETS);
                }
            }
            return null;
        }

        private void folder(Path p) {
            try {
                Files.createDirectories(p);
                Blaze3D.openPath(p);
                if (current != null) current.flash("Opened " + p.getFileName(), true);
            } catch (Exception e) {
                if (current != null) current.flash("Couldn't open the folder", false);
            }
        }

        private String loadWorldImpl(String name) {
            Minecraft mc = mc();
            String n = name.strip();
            String match = null;
            for (String w : worlds()) if (w.equalsIgnoreCase(n)) match = w;
            if (match == null) for (String w : worlds()) if (w.toLowerCase(Locale.ROOT).startsWith(n.toLowerCase(Locale.ROOT))) {
                match = w;
                break;
            }
            if (match == null) return "No world called '" + name + "'.";
            String sc = scopeImpl();
            if (sc != null && sc.equals("world:" + match)) return "You're already in " + match + ".";
            Screen back = leave() ? new MeepTitleScreen() : back();
            String m = match;
            mc.createWorldOpenFlows().openWorld(m, () -> mc.gui.setScreen(back));
            return null;
        }

        private String joinServerImpl(String name) {
            Minecraft mc = mc();
            ServerList l = serverList();
            ServerData found = null;
            for (int i = 0; i < l.size(); i++) if (l.get(i).name.equalsIgnoreCase(name.strip())) found = l.get(i);
            if (found == null) for (int i = 0; i < l.size(); i++) if (l.get(i).name.toLowerCase(Locale.ROOT).startsWith(name.strip().toLowerCase(Locale.ROOT))) {
                found = l.get(i);
                break;
            }
            if (found == null) return "No server called '" + name + "' in your list.";
            String sc = scopeImpl();
            if (sc != null && sc.equals("server:" + found.ip.trim().toLowerCase(Locale.ROOT))) return "You're already on " + found.name + ".";
            Screen back = leave() ? new MeepTitleScreen() : back();
            ConnectScreen.startConnecting(back, mc, ServerAddress.parseString(found.ip), found, false, null);
            return null;
        }

        /** In einer Welt / auf einem Server? Dann sauber trennen (Singleplayer: speichern). Liefert true, wenn getrennt wurde. */
        private boolean leave() {
            Minecraft mc = mc();
            if (mc.level == null) return false;
            de.lordmeep.meep.data.MeepData.save();
            mc.disconnectFromWorld(net.minecraft.client.multiplayer.ClientLevel.DEFAULT_QUIT_MESSAGE);
            return true;
        }

        @Override
        public TimerManager timers() {
            return TIMERS;
        }

        private String scopeImpl() {
            Minecraft mc = mc();
            if (mc.level == null) return null;
            if (mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null) {
                Path root = mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
                return "world:" + root.toAbsolutePath().normalize().getFileName();
            }
            ServerData sd = mc.getCurrentServer();
            return sd == null || sd.ip == null ? "server:?" : "server:" + sd.ip.trim().toLowerCase(Locale.ROOT);
        }

        private String scopeNameImpl() {
            Minecraft mc = mc();
            if (mc.level == null) return null;
            if (mc.hasSingleplayerServer() && mc.getSingleplayerServer() != null) return mc.getSingleplayerServer().getWorldData().getLevelName();
            ServerData sd = mc.getCurrentServer();
            return sd == null ? "this server" : sd.name;
        }

        private Object queryImpl(String key, double[] pos, String arg) {
            Minecraft mc = mc();
            // ohne Welt verfügbar
            switch (key) {
                case "singleplayer" -> {
                    return mc.hasSingleplayerServer() && mc.player != null;
                }
                case "fps" -> {
                    return (double) mc.getFps();
                }
                case "memory" -> {
                    Runtime rt = Runtime.getRuntime();
                    return (double) ((rt.totalMemory() - rt.freeMemory()) / (1024 * 1024));
                }
                case "mods" -> {
                    return modIds();
                }
                case "shaders" -> {
                    try {
                        if (!FabricLoader.getInstance().isModLoaded("iris")) return false;
                        Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
                        Object inst = api.getMethod("getInstance").invoke(null);
                        return (Boolean) api.getMethod("isShaderPackInUse").invoke(inst);
                    } catch (Throwable t) {
                        return null;
                    }
                }
                default -> {
                }
            }
            var p = mc.player;
            var level = mc.level;
            if (p == null || level == null) return null;
            switch (key) {
                case "name" -> {
                    return p.getGameProfile().name();
                }
                case "target" -> {
                    if (mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult bh && bh.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) {
                        var bp = bh.getBlockPos();
                        return new double[]{bp.getX(), bp.getY(), bp.getZ()};
                    }
                    return null;
                }
                case "light", "skylight" -> {
                    net.minecraft.core.BlockPos bp = net.minecraft.core.BlockPos.containing(pos[0], pos[1], pos[2]);
                    if (!level.hasChunkAt(bp)) return null;
                    return (double) level.getBrightness(key.equals("light") ? net.minecraft.world.level.LightLayer.BLOCK : net.minecraft.world.level.LightLayer.SKY, bp);
                }
                case "freeslots" -> {
                    int n = 0;
                    var items = p.getInventory().getNonEquipmentItems();
                    for (var st : items) if (st.isEmpty()) n++;
                    return (double) n;
                }
                case "slot" -> {
                    return (double) (p.getInventory().getSelectedSlot() + 1);
                }
                case "entities" -> {
                    double r = pos[0];
                    var box = p.getBoundingBox().inflate(r);
                    var list = level.getEntities(p, box, e -> e.isAlive() && e.distanceTo(p) <= r && (arg == null
                            || net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals(arg)));
                    return (double) list.size();
                }
                default -> {
                }
            }
            switch (key) {
                case "biome", "block" -> {
                    net.minecraft.core.BlockPos bp = net.minecraft.core.BlockPos.containing(pos[0], pos[1], pos[2]);
                    if (!level.hasChunkAt(bp)) return null;
                    if (key.equals("biome")) return level.getBiome(bp).unwrapKey().map(k -> k.identifier().getPath()).orElse("unknown");
                    return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(bp).getBlock()).getPath();
                }
                case "facing" -> {
                    String[] d = {"south", "west", "north", "east"};
                    return d[Math.floorMod(Math.round(p.getYRot() / 90f), 4)];
                }
                case "yaw" -> {
                    return Math.round(net.minecraft.util.Mth.wrapDegrees(p.getYRot()) * 10) / 10.0;
                }
                case "pitch" -> {
                    return Math.round(p.getXRot() * 10) / 10.0;
                }
                case "health" -> {
                    return Math.round(p.getHealth() * 10) / 10.0;
                }
                case "food" -> {
                    return (double) p.getFoodData().getFoodLevel();
                }
                case "level" -> {
                    return (double) p.experienceLevel;
                }
                case "held" -> {
                    var st = p.getMainHandItem();
                    return st.isEmpty() ? "nothing" : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
                }
                case "count" -> {
                    String want = arg.contains(":") ? arg : "minecraft:" + arg;
                    long n = 0;
                    var inv = p.getInventory();
                    for (int i = 0; i < inv.getContainerSize(); i++) {
                        var st = inv.getItem(i);
                        if (!st.isEmpty() && net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).toString().equals(want)) n += st.getCount();
                    }
                    return (double) n;
                }
                case "time" -> {
                    long t = Math.floorMod(level.getOverworldClockTime() + 6000, 24000L);
                    long h = t / 1000, min = (t % 1000) * 60 / 1000;
                    return String.format(Locale.ROOT, "%02d:%02d", h, min);
                }
                case "day" -> {
                    return (double) (level.getOverworldClockTime() / 24000L);
                }
                case "weather" -> {
                    return level.isThundering() ? "thunder" : level.isRaining() ? "rain" : "clear";
                }
                case "world" -> {
                    return scopeNameImpl();
                }
                case "players" -> {
                    var conn = mc.getConnection();
                    if (conn == null) return List.of();
                    List<String> names = new ArrayList<>();
                    for (var info : conn.getOnlinePlayers()) names.add(info.getProfile().name());
                    names.sort(String.CASE_INSENSITIVE_ORDER);
                    return names;
                }
                case "ping" -> {
                    var conn = mc.getConnection();
                    var info = conn == null ? null : conn.getPlayerInfo(p.getUUID());
                    return info == null ? null : (double) info.getLatency();
                }
                default -> {
                    return null;
                }
            }
        }

        private Path varsFile() {
            return FabricLoader.getInstance().getConfigDir().resolve("meep").resolve("console_vars.json");
        }

        @Override
        public String loadVars() {
            try {
                Path f = varsFile();
                return Files.exists(f) ? Files.readString(f) : null;
            } catch (Exception e) {
                return null;
            }
        }

        @Override
        public void saveVars(String json) {
            try {
                Path f = varsFile();
                Files.createDirectories(f.getParent());
                Files.writeString(f, json);
            } catch (Exception e) {
                System.err.println("[Meep] Konsolen-Variablen konnten nicht gespeichert werden: " + e);
            }
        }
    }
}
