package de.lordmeep.meep.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.blaze3d.platform.InputConstants;

import de.lordmeep.meep.chat.ModernChat;
import de.lordmeep.meep.chat.ModernDebug;
import de.lordmeep.meep.chat.ModernScoreboard;
import de.lordmeep.meep.chat.ModernTab;
import de.lordmeep.meep.data.HudLayout;
import de.lordmeep.meep.data.MeepConfig;
import de.lordmeep.meep.ui.Theme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Layout-Editor: Tabliste, Scoreboard und F3-Karten mit Beispieldaten – genau so gezeichnet wie im Spiel.
 * Ziehen verschiebt, die Ecke unten rechts (oder das Mausrad) ändert die Größe, Doppelklick setzt zurück.
 */
public class MeepHudEditorScreen extends Screen {

    private final Screen parent;
    private String hover, drag;
    private boolean resizing;
    private double grabX, grabY, startDx, startDy, startScale;
    /** Rechteck des gezogenen Elements beim Greifen (Bildschirm) */
    private float[] start;
    private static boolean grid;
    private static final int GRID = 10;
    private float guideX = Float.NaN, guideY = Float.NaN;
    private long lastClick;
    private String lastClickId;
    /** zuletzt angeklicktes Element (für „Reset card“) */
    private String selected;
    /** Welcher Editor: "tab", "scoreboard" oder "f3" */
    private final String mode;
    /** Vorschau-Größe (nur für diese Sitzung) */
    private static int tabCols = 1, scoreLines = 8;
    private final java.util.function.Supplier<net.minecraft.world.entity.player.PlayerSkin> skin;
    private final String tip;
    private final List<int[]> buttons = new ArrayList<>(); // x, y, w, h, kind
    private final List<String> buttonIds = new ArrayList<>();

    public MeepHudEditorScreen(Screen parent, String mode) {
        super(Component.literal("HUD layout"));
        this.parent = parent;
        this.mode = mode;
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        java.util.function.Supplier<net.minecraft.world.entity.player.PlayerSkin> sk;
        try {
            sk = mc.getSkinManager().createLookup(mc.getGameProfile(), false);
        } catch (Throwable t) {
            sk = () -> DefaultPlayerSkin.get(mc.getUser().getProfileId());
        }
        skin = sk;
        tip = TIPS[(int) (Math.random() * TIPS.length)];
    }

    private static final String[] TIPS = {"Tip: F3 + F6 chooses what the debug screen shows", "Tip: right-click a chat message to copy it",
            "Tip: Ctrl + K opens the Meep Console", "Tip: click the clock in the main menu to plan reminders", "Tip: hold Shift to open the vanilla version of a menu",
            "Tip: drag the corner of an element to resize it"};

    // ------------------------------------------------------------------ Beispieldaten

    private static MutableComponent c(String s, ChatFormatting... f) {
        return Component.literal(s).withStyle(f);
    }

    /** Simulierte Tabliste: der eigene Name in jeder Zelle, so viele, dass es tabCols Spalten werden */
    private List<ModernTab.Row> tabRows() {
        int n = 20 * tabCols; // wie Server-Tablisten: volle Spalten mit je 20 Zeilen
        String name = minecraft.getUser().getName();
        net.minecraft.resources.Identifier tex;
        try {
            tex = skin.get().body().texturePath();
        } catch (Throwable t) {
            tex = DefaultPlayerSkin.getDefaultTexture();
        }
        List<ModernTab.Row> out = new ArrayList<>();
        for (int i = 0; i < n; i++) out.add(new ModernTab.Row(Component.literal(name), null, 30, tex, true, false, false));
        return out;
    }

    /** Simuliertes Scoreboard: ein paar ruhige Daten, so viele Zeilen wie eingestellt */
    private Component[] scoreLines() {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        de.lordmeep.meep.data.MeepData.Counts today = de.lordmeep.meep.data.MeepData.todayOrNull();
        String[] all = {"Hello, " + minecraft.getUser().getName(), "", "Time: " + now.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
                "Date: " + now.format(java.time.format.DateTimeFormatter.ofPattern("MMM d", java.util.Locale.US)), " ",
                "Played today: " + (today == null ? "0 min" : de.lordmeep.meep.ui.Fmt.duration(today.ticks)),
                "Blocks today: " + (today == null ? 0 : today.mined), "FPS: " + minecraft.getFps(), "  ", "Minecraft " + net.minecraft.SharedConstants.getCurrentVersion().name(),
                "Mods: " + net.fabricmc.loader.api.FabricLoader.getInstance().getAllMods().size(), "   ", "Have fun!", "    ", "MeepOS"};
        Component[] out = new Component[scoreLines];
        for (int i = 0; i < scoreLines; i++) out[i] = Component.literal(all[i]);
        return out;
    }

    // ------------------------------------------------------------------ Zeichnen

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mx, int my, float delta) {
        if (minecraft.level == null) super.extractBackground(g, mx, my, delta);
        else g.fill(0, 0, width, height, 0x30000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
        super.extractRenderState(g, mx, my, delta);
        if (grid) {
            for (int x = 0; x < width; x += GRID) g.fill(x, 0, x + 1, height, x % (GRID * 5) == 0 ? 0x22ffffff : 0x10ffffff);
            for (int y = 0; y < height; y += GRID) g.fill(0, y, width, y + 1, y % (GRID * 5) == 0 ? 0x22ffffff : 0x10ffffff);
        }
        HudLayout.BOUNDS.clear();
        HudLayout.recording = true;
        try {
            switch (mode) {
                case "f3" -> {
                    List<List<ModernDebug.Card>> cards = ModernDebug.sample();
                    ModernDebug.drawCards(g, cards.get(0), cards.get(1));
                }
                case "scoreboard" -> {
                    Component[] names = scoreLines();
                    Component[] scores = new Component[names.length];
                    if (de.lordmeep.meep.data.MeepConfig.scoreNumbers)
                        for (int i = 0; i < scores.length; i++) scores[i] = c(Integer.toString(names.length - i), ChatFormatting.RED);
                    ModernScoreboard.draw(g, Component.literal("MeepOS").withStyle(ChatFormatting.BOLD), names, scores);
                }
                default -> {
                    Component head = Component.literal("MeepOS").withStyle(ChatFormatting.BOLD).withColor(Theme.accent().c1()).append(c("\n"))
                            .append(c(tip, ChatFormatting.GRAY));
                    Component foot = c("Have a nice game, " + minecraft.getUser().getName() + "!", ChatFormatting.GRAY);
                    ModernTab.draw(g, width, head, foot, tabRows(), true, 1f, tabCols >= 3);
                }
            }
        } finally {
            HudLayout.recording = false;
        }
        // Hilfslinien beim Ziehen
        Theme.Accent a = Theme.accent();
        int acc = 0xff000000 | a.c1();
        if (drag != null && !Float.isNaN(guideX)) g.fill(Math.round(guideX), 0, Math.round(guideX) + 1, height, 0x99000000 | (a.c1() & 0xffffff));
        if (drag != null && !Float.isNaN(guideY)) g.fill(0, Math.round(guideY), width, Math.round(guideY) + 1, 0x99000000 | (a.c1() & 0xffffff));
        // Rahmen um das Element unter der Maus / beim Ziehen
        hover = drag != null ? drag : hit(mx, my);
        if (hover == null && selected != null && HudLayout.BOUNDS.containsKey(selected)) hover = selected;
        Font font = minecraft.font;
        for (Map.Entry<String, float[]> e : HudLayout.BOUNDS.entrySet()) {
            float[] b = e.getValue();
            boolean on = e.getKey().equals(hover);
            outline(g, b, on ? acc : 0x40ffffff);
            if (on) {
                // Griff zum Vergrößern
                int hx = Math.round(b[0] + b[2]) - 3, hy = Math.round(b[1] + b[3]) - 3;
                g.fill(hx, hy, hx + 7, hy + 7, acc);
                g.fill(hx + 1, hy + 1, hx + 6, hy + 6, 0xffffffff);
                String label = name(e.getKey()) + " · " + Math.round(HudLayout.get(e.getKey()).scale * 100) + "%";
                int lw = font.width(label) + 8;
                int lx = Math.max(2, Math.min(width - lw - 2, Math.round(b[0])));
                int ly = Math.round(b[1]) - 13 < 2 ? Math.round(b[1] + b[3]) + 3 : Math.round(b[1]) - 13;
                ModernChat.round(g, ModernChat.ROUND, lx, ly, lx + lw, ly + 11, 0xee000000 | (a.c1() & 0xffffff));
                g.text(font, label, lx + 4, ly + 2, 0xff000000 | a.onAccent(), false);
            }
        }
        toolbar(g, font, mx, my);
    }

    private static void outline(GuiGraphicsExtractor g, float[] b, int col) {
        int x0 = Math.round(b[0]) - 1, y0 = Math.round(b[1]) - 1, x1 = Math.round(b[0] + b[2]) + 1, y1 = Math.round(b[1] + b[3]) + 1;
        g.fill(x0, y0, x1, y0 + 1, col);
        g.fill(x0, y1 - 1, x1, y1, col);
        g.fill(x0, y0, x0 + 1, y1, col);
        g.fill(x1 - 1, y0, x1, y1, col);
    }

    private static String name(String id) {
        return switch (id) {
            case "tab" -> "Tab list";
            case "scoreboard" -> "Scoreboard";
            case "f3:position" -> "F3 · Position";
            case "f3:world" -> "F3 · World";
            case "f3:performance" -> "F3 · Performance";
            case "f3:memory" -> "F3 · Memory";
            case "f3:system" -> "F3 · System";
            case "f3:stats" -> "F3 · Statistics";
            default -> id.startsWith("f3:looking") ? "F3 · Looking at" : id.startsWith("f3:") ? "F3 · " + id.substring(3) : id;
        };
    }

    /** Leiste unten in der Mitte: Ein-/Ausblenden, zurücksetzen, fertig */
    private void toolbar(GuiGraphicsExtractor g, Font font, int mx, int my) {
        buttons.clear();
        buttonIds.clear();
        String[][] items = switch (mode) {
            case "tab" -> new String[][]{{"cols:1", "1 column"}, {"cols:2", "2"}, {"cols:3", "3"}, {"cols:4", "4"}, {"grid", "Grid"}, {"reset", "Reset"}, {"done", "Done"}};
            case "scoreboard" -> new String[][]{{"lines:-", "-"}, {"lines", scoreLines + (scoreLines == 1 ? " line" : " lines")}, {"lines:+", "+"}, {"grid", "Grid"},
                    {"reset", "Reset"}, {"done", "Done"}};
            default -> selected != null && selected.startsWith("f3:")
                    ? new String[][]{{"dec", "Decimals: " + MeepConfig.f3Decimals}, {"grid", "Grid"}, {"resetSel", "Reset " + name(selected).replace("F3 · ", "")}, {"reset", "Reset all cards"},
                            {"done", "Done"}}
                    : new String[][]{{"dec", "Decimals: " + MeepConfig.f3Decimals}, {"grid", "Grid"}, {"reset", "Reset all cards"}, {"done", "Done"}};
        };
        int total = 0;
        for (String[] it : items) total += font.width(it[1]) + 16 + 4;
        total -= 4;
        String help = "Drag to move (snaps to other elements) · drag the corner or scroll to resize · double-click to reset";
        int barW = Math.max(total, font.width(help)) + 16;
        int x0 = width / 2 - barW / 2, y0 = height - 46;
        ModernChat.round(g, ModernChat.ROUND, x0, y0, x0 + barW, y0 + 40, 0xe00a0d13);
        g.text(font, help, width / 2 - font.width(help) / 2, y0 + 6, 0xff8b949e, false);
        int bx = width / 2 - total / 2, by = y0 + 19;
        Theme.Accent a = Theme.accent();
        for (String[] it : items) {
            int bw = font.width(it[1]) + 16;
            boolean hov = mx >= bx && mx < bx + bw && my >= by && my < by + 15;
            boolean primary = it[0].equals("done");
            boolean toggle = it[0].startsWith("cols:") || it[0].equals("grid");
            boolean on = it[0].equals("cols:" + tabCols) || it[0].equals("grid") && grid;
            int bg = primary ? 0xff000000 | a.c1() : toggle && on ? (hov ? 0x88000000 : 0x60000000) | (a.c1() & 0xffffff) : hov ? 0x33ffffff : 0x18ffffff;
            ModernChat.round(g, ModernChat.ROUND, bx, by, bx + bw, by + 15, bg);
            g.text(font, it[1], bx + 8, by + 4, primary ? 0xff000000 | a.onAccent() : toggle && !on ? 0xff8b949e : 0xffe6edf3, false);
            buttons.add(new int[]{bx, by, bw, 15});
            buttonIds.add(it[0]);
            bx += bw + 4;
        }
    }

    // ------------------------------------------------------------------ Eingaben

    /** Element unter der Maus (das zuletzt gezeichnete liegt oben) */
    private String hit(double mx, double my) {
        String found = null;
        for (Map.Entry<String, float[]> e : HudLayout.BOUNDS.entrySet()) {
            float[] b = e.getValue();
            if (mx >= b[0] - 2 && mx <= b[0] + b[2] + 4 && my >= b[1] - 2 && my <= b[1] + b[3] + 4) found = e.getKey();
        }
        return found;
    }

    private boolean onHandle(String id, double mx, double my) {
        float[] b = HudLayout.BOUNDS.get(id);
        return b != null && Math.abs(mx - (b[0] + b[2])) <= 6 && Math.abs(my - (b[1] + b[3])) <= 6;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent ev, boolean doubleClick) {
        double mx = ev.x(), my = ev.y();
        if (ev.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(ev, doubleClick);
        for (int i = 0; i < buttons.size(); i++) {
            int[] b = buttons.get(i);
            if (mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3]) {
                UiSounds.click();
                switch (buttonIds.get(i)) {
                    case "cols:1" -> tabCols = 1;
                    case "cols:2" -> tabCols = 2;
                    case "cols:3" -> tabCols = 3;
                    case "cols:4" -> tabCols = 4;
                    case "grid" -> grid = !grid;
                    case "dec" -> {
                        MeepConfig.f3Decimals = (MeepConfig.f3Decimals + 1) % 4;
                        MeepConfig.save();
                    }
                    case "resetSel" -> {
                        if (selected != null) HudLayout.reset(selected);
                    }
                    case "lines:-" -> scoreLines = Math.max(1, scoreLines - 1);
                    case "lines:+" -> scoreLines = Math.min(15, scoreLines + 1);
                    case "reset" -> {
                        if (mode.equals("f3")) HudLayout.resetPrefix("f3:");
                        else HudLayout.reset(mode);
                    }
                    case "done" -> onClose();
                    default -> {
                    }
                }
                return true;
            }
        }
        String id = hit(mx, my);
        selected = id;
        if (id == null) return super.mouseClicked(ev, doubleClick);
        long now = System.currentTimeMillis();
        if (id.equals(lastClickId) && now - lastClick < 350) {
            HudLayout.reset(id);
            lastClickId = null;
            return true;
        }
        lastClick = now;
        lastClickId = id;
        drag = id;
        resizing = onHandle(id, mx, my);
        HudLayout.Place p = HudLayout.edit(id);
        float[] b = HudLayout.BOUNDS.get(id);
        if (b == null) {
            drag = null;
            return true;
        }
        grabX = mx;
        grabY = my;
        startDx = p.dx;
        startDy = p.dy;
        startScale = p.scale;
        start = b.clone();
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent ev, double ddx, double ddy) {
        if (drag == null || start == null) return super.mouseDragged(ev, ddx, ddy);
        HudLayout.Place p = HudLayout.edit(drag);
        double mx = ev.x(), my = ev.y();
        guideX = guideY = Float.NaN;
        float x0 = start[0], y0 = start[1], w0 = start[2], h0 = start[3];
        if (resizing) {
            // schräg ziehen, Seitenverhältnis bleibt: Mausweg auf die Diagonale projiziert, linke obere Ecke bleibt stehen
            double f = ((mx - x0) * w0 + (my - y0) * h0) / Math.max(1, (double) w0 * w0 + (double) h0 * h0);
            float s = (float) Math.max(0.4, Math.min(3.0, startScale * f));
            s = Math.round(s * 20) / 20f;
            // rechte untere Ecke an Kanten anderer Elemente einrasten
            float right = x0 + w0 * s / (float) startScale, bottom = y0 + h0 * s / (float) startScale;
            float[] sx = snap(new float[]{right}, true), sy = snap(new float[]{bottom}, false);
            if (sx != null && Math.abs(sx[0]) < 0.5f) guideX = right + sx[0];
            if (sy != null && Math.abs(sy[0]) < 0.5f) guideY = bottom + sy[0];
            p.scale = s;
            // Anker so verschieben, dass die linke obere Ecke bleibt, wo sie war
            float x = start[6], y = start[7], ax = start[10], ay = start[11];
            p.dx = x0 - start[12] - ax - (x - ax) * s;
            p.dy = y0 - start[13] - ay - (y - ay) * s;
            return true;
        }
        float ddX = (float) (mx - grabX), ddY = (float) (my - grabY);
        float left = x0 + ddX, top = y0 + ddY;
        // an Kanten und Mitten anderer Elemente (und der Bildmitte) einrasten, sonst ans Raster
        float[] adjX = snap(new float[]{left, left + w0 / 2, left + w0}, true);
        float[] adjY = snap(new float[]{top, top + h0 / 2, top + h0}, false);
        if (adjX != null) {
            ddX += adjX[0];
            guideX = adjX[1];
        } else if (grid) ddX += Math.round(left / GRID) * GRID - left;
        if (adjY != null) {
            ddY += adjY[0];
            guideY = adjY[1];
        } else if (grid) ddY += Math.round(top / GRID) * GRID - top;
        p.dx = (float) startDx + ddX;
        p.dy = (float) startDy + ddY;
        return true;
    }

    /** Kleinste Verschiebung (≤ 5 px), mit der eine der Kanten auf eine Linie eines anderen Elements fällt: {Verschiebung, Linie} */
    private float[] snap(float[] edges, boolean horizontal) {
        List<Float> lines = new ArrayList<>();
        lines.add(horizontal ? width / 2f : height / 2f);
        lines.add(4f);
        lines.add((horizontal ? width : height) - 4f);
        for (Map.Entry<String, float[]> e : HudLayout.BOUNDS.entrySet()) {
            if (e.getKey().equals(drag)) continue;
            float[] b = e.getValue();
            float a = horizontal ? b[0] : b[1], len = horizontal ? b[2] : b[3];
            lines.add(a);
            lines.add(a + len / 2);
            lines.add(a + len);
        }
        float best = 5.01f, bestLine = 0;
        boolean found = false;
        for (float edge : edges)
            for (float l : lines) {
                float d = l - edge;
                if (Math.abs(d) < Math.abs(best)) {
                    best = d;
                    bestLine = l;
                    found = true;
                }
            }
        return found ? new float[]{best, bestLine} : null;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent ev) {
        if (drag != null) {
            drag = null;
            start = null;
            guideX = guideY = Float.NaN;
            HudLayout.save();
            return true;
        }
        return super.mouseReleased(ev);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        String id = hit(mx, my);
        if (id == null || sy == 0) return super.mouseScrolled(mx, my, sx, sy);
        HudLayout.Place p = HudLayout.edit(id);
        p.scale = Math.max(0.4f, Math.min(3f, Math.round((p.scale + (sy > 0 ? 0.05f : -0.05f)) * 20) / 20f));
        HudLayout.save();
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent ev) {
        if (ev.key() == InputConstants.KEY_ESCAPE) {
            onClose();
            return true;
        }
        return super.keyPressed(ev);
    }

    @Override
    public void onClose() {
        HudLayout.save();
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return true;
    }
}
