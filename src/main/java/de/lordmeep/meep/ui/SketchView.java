package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import de.lordmeep.meep.data.Sketches;

/** Skizzen: Übersicht (Raster) und Zeichenfläche mit Werkzeugen. */
public final class SketchView {

    private SketchView() {
    }

    public static final class Model {
        // Übersicht
        public List<Sketches.Sketch> list = new ArrayList<>();
        public double scroll;
        // Editor
        public Sketches.Sketch sketch;
        public Sketches.Stroke live;
        public TextField name, text;
        public double[] textAt;      // Stelle des Text-Werkzeugs (Flächen-Koordinaten)
        public double[] hover;       // Maus auf der Fläche (für den Radierer)
        public String tool = "pen", doneLabel = "Done";
        public int color, width = 1;
        public boolean canUndo, canRedo, confirmClear;
    }

    /** Lage der Zeichenfläche beim letzten Zeichnen (virtuelle Pixel). */
    public static Rectangle2D canvas;

    public static double[] toCanvas(double vx, double vy) {
        if (canvas == null) return null;
        return new double[]{(vx - canvas.getX()) / canvas.getWidth() * Sketches.W, (vy - canvas.getY()) / canvas.getHeight() * Sketches.H};
    }

    public static void draw(Ui u, Model m) {
        if (m.sketch != null) editor(u, m);
        else gallery(u, m);
    }

    // ------------------------------------------------------------------ Übersicht

    private static void gallery(Ui u, Model m) {
        canvas = null;
        double vw = u.f.vw, vh = u.f.vh;
        double x0 = NotesView.L(), x = x0 + 32, w = vw - x0 - 64;
        NotesView.panelToggle(u, "toggle:left", x0 + 16, 26, true);
        x += 50;
        w -= 50;
        Font tf = Fonts.display(22);
        double tw = u.text("Sketches", x, 30, tf, c(TEXT_BRIGHT));
        u.text(m.list.size() + (m.list.size() == 1 ? " sketch" : " sketches"), x + tw + 12, 38, Fonts.inter(Fonts.MEDIUM, 12.5f), c(DIM));
        u.button("sk:new", x + w - 150, 26, 150, 38, "New sketch", Ui.Style.PRIMARY, "plus");
        double top = 84, bottom = vh - 12;
        double gap = 16;
        int cols = Math.max(1, (int) ((w + gap) / (300 + gap)));
        double cw = (w - (cols - 1) * gap) / cols, th = cw * 9 / 16, cellH = th + 46;
        int n = m.list.size() + 1;
        int rows = (n + cols - 1) / cols;
        double contentH = rows * (cellH + gap);
        double max = Math.max(0, contentH - (bottom - top));
        m.scroll = Math.max(0, Math.min(max, u.scrollFor("sketches", m.scroll)));
        Shape old = u.g.getClip();
        Rectangle2D view = new Rectangle2D.Double(x0, top, vw - x0, bottom - top);
        u.g.clip(view);
        Theme.Accent a = Theme.accent();
        for (int i = 0; i < n; i++) {
            double cx = x + (i % cols) * (cw + gap), cy = top + (i / cols) * (cellH + gap) - m.scroll;
            if (cy + cellH < top || cy > bottom) continue;
            if (i == 0) { // neue Skizze
                float p = u.hp("sk:new2");
                u.g.setStroke(new java.awt.BasicStroke(1.5f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND, 1f, new float[]{6f, 6f}, 0f));
                u.strokeRr(cx, cy, cw, th, 12, c(p > 0 ? lighten(a.c1()) : 0xffffff, p > 0 ? 0.8f : 0.25f));
                u.rr(cx, cy, cw, th, 12, c(a.c1(), 0.04f + 0.08f * p));
                u.drawIcon("plus", cx + cw / 2 - 14, cy + th / 2 - 24, 28, c(lighten(a.c1())), 2.2f);
                Font f = Fonts.inter(Fonts.SEMIBOLD, 14);
                u.text("New sketch", cx + cw / 2 - u.width("New sketch", f) / 2, cy + th / 2 + 12, f, c(SOFT));
                hitIn(u, "sk:new2", cx, cy, cw, th, view);
                continue;
            }
            Sketches.Sketch k = m.list.get(i - 1);
            String id = "sk:open:" + k.id;
            float p = u.hp(id);
            BufferedImage img = Sketches.thumb(k);
            Shape o2 = u.g.getClip();
            u.g.clip(new RoundRectangle2D.Double(cx, cy, cw, th, 24, 24));
            final double fx = cx, fy = cy;
            Palette.raw(() -> {
                u.g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                u.g.drawImage(img, (int) Math.round(fx), (int) Math.round(fy), (int) Math.round(cw), (int) Math.round(th), null);
            });
            u.g.setClip(o2);
            u.strokeRr(cx, cy, cw, th, 12, c(p > 0 ? lighten(a.c1()) : 0xffffff, p > 0 ? 0.7f : 0.10f));
            Font nf = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
            u.text(u.fit(k.name, nf, cw - 4), cx + 2, cy + th + 8, nf, c(TEXT_BRIGHT));
            u.text(java.time.Instant.ofEpochMilli(k.modified).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("MMM d, yyyy · ", java.util.Locale.ENGLISH)) + Fmt.timeOf(k.modified)
                    + " · " + k.strokes.size() + (k.strokes.size() == 1 ? " stroke" : " strokes"), cx + 2, cy + th + 27, Fonts.inter(Fonts.REGULAR, 11.5f), c(DIM));
            hitIn(u, id, cx, cy, cw, cellH, view);
        }
        u.g.setClip(old);
        if (max > 0) u.scrollbar("sketches", vw - 10, top, bottom - top, contentH, m.scroll, max, 4, false);
    }

    private static void hitIn(Ui u, String id, double x, double y, double w, double h, Rectangle2D view) {
        double y0 = Math.max(y, view.getY()), y1 = Math.min(y + h, view.getMaxY());
        if (y1 > y0) u.hit(id, x, y0, w, y1 - y0, 12);
    }

    // ------------------------------------------------------------------ Editor

    private static BufferedImage cache;
    private static String cacheKey;

    private static void editor(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        double x0 = NotesView.L();
        Theme.Accent a = Theme.accent();
        // Kopf
        NotesView.panelToggle(u, "toggle:left", x0 + 16, 12, true);
        float bp = u.hp("sk:back");
        double hx = x0 + 66;
        u.rr(hx, 14, 34, 34, 10, c(0xffffff, 0.05f + 0.06f * bp));
        u.drawIcon("arrow-left", hx + 8, 22, 18, c(TEXT), 2f);
        u.hit("sk:back", hx, 14, 34, 34, 10);
        u.drawIcon("sketch", hx + 48, 22, 18, c(0xf472b6), 2f);
        u.textField("f:skname", hx + 74, 12, 280, 38, m.name, Fonts.inter(Fonts.SEMIBOLD, 15), null, 0, 12);
        u.button("sk:done", vw - 24 - 150, 12, 150, 38, m.doneLabel, Ui.Style.PRIMARY, "check");
        u.rr(x0, 62, vw - x0, 1, 0, c(0xffffff, 0.06f));
        // Werkzeuge
        double tx = x0 + 24, ty = 74;
        String[][] tools = {{"pen", "pencil", "P"}, {"marker", "marker", "M"}, {"line", "line", "L"}, {"arrow", "arrow-ur", "A"}, {"rect", "square", "R"}, {"ellipse", "circle", "O"}, {"text", "type", "T"}, {"eraser", "eraser", "E"}};
        for (String[] t : tools) {
            String id = "sk:tool:" + t[0];
            boolean on = m.tool.equals(t[0]);
            float p = u.hp(id);
            u.rr(tx, ty, 36, 38, 10, on ? Ui.lg(tx, ty, tx + 36, ty + 38, a.c1(), a.c2()) : c(0xffffff, 0.04f + 0.06f * p));
            u.drawIcon(t[1], tx + 9, ty + 10, 18, c(on ? a.onAccent() : SOFT), 2f);
            u.hit(id, tx, ty, 36, 38, 10);
            tx += 39;
        }
        tx += 14;
        u.rr(tx - 8, ty + 6, 1, 26, 0, c(0xffffff, 0.08f));
        for (int i = 0; i < Sketches.COLORS.length; i++) {
            String id = "sk:color:" + i;
            boolean on = m.color == i;
            float p = u.hp(id);
            double s = 22 + 2 * p;
            if (on) u.strokeRr(tx - 3, ty + 5, 28, 28, 14, c(lighten(a.c1()), 0.9f));
            u.rr(tx + 11 - s / 2, ty + 19 - s / 2, s, s, s / 2, c(Sketches.COLORS[i]));
            if (Sketches.COLORS[i] == 0x0d1117) u.strokeRr(tx, ty + 8, 22, 22, 11, c(0xffffff, 0.3f));
            u.hit(id, tx - 3, ty + 5, 28, 28, 14);
            tx += 27;
        }
        tx += 14;
        u.rr(tx - 8, ty + 6, 1, 26, 0, c(0xffffff, 0.08f));
        for (int i = 0; i < Sketches.WIDTHS.length; i++) {
            String id = "sk:width:" + i;
            boolean on = m.width == i;
            float p = u.hp(id);
            u.rr(tx, ty, 34, 38, 10, on ? c(a.c1(), 0.22f) : c(0xffffff, 0.03f + 0.05f * p));
            double d = 4 + i * 4;
            u.rr(tx + 17 - d / 2, ty + 19 - d / 2, d, d, d / 2, c(on ? lighten(a.c1()) : SOFT));
            u.hit(id, tx, ty, 34, 38, 10);
            tx += 38;
        }
        tx += 14;
        u.rr(tx - 8, ty + 6, 1, 26, 0, c(0xffffff, 0.08f));
        String bgLabel = m.sketch.bg.equals("grid") ? "Grid" : m.sketch.bg.equals("dots") ? "Dots" : "Blank";
        u.button("sk:bg", tx, ty, 88, 38, bgLabel, Ui.Style.SECONDARY, "grid");
        tx += 96;
        iconButton(u, "sk:undo", tx, ty, "undo", m.canUndo);
        iconButton(u, "sk:redo", tx + 42, ty, "redo", m.canRedo);
        if (m.confirmClear) u.button("sk:clear", tx + 88, ty, 120, 38, "Clear all?", Ui.Style.DANGER, "trash");
        else iconButton(u, "sk:clear", tx + 88, ty, "trash", !m.sketch.strokes.isEmpty());
        // Fläche (16:9, so groß wie möglich)
        double top = ty + 54, availW = vw - x0 - 48, availH = vh - top - 18;
        double cw = Math.min(availW, availH * 16 / 9), ch = cw * 9 / 16;
        double cx = x0 + 24 + (availW - cw) / 2, cy = top;
        canvas = new Rectangle2D.Double(cx, cy, cw, ch);
        u.shadow(cx, cy + 6, cw, ch, 14, 0.4f, 0x000000);
        Shape old = u.g.getClip();
        u.g.clip(new RoundRectangle2D.Double(cx, cy, cw, ch, 24, 24));
        // fertige Striche einmal in Bildschirmauflösung zeichnen und zwischenspeichern
        AffineTransform at = u.g.getTransform();
        double sc = at.getScaleX();
        int pw = (int) Math.round(cw * sc), ph = (int) Math.round(ch * sc);
        String key = m.sketch.id + "|" + m.sketch.version + "|" + m.sketch.strokes.size() + "|" + m.sketch.bg + "|" + pw + "x" + ph + "|" + System.identityHashCode(m.sketch.strokes);
        if (cache == null || !key.equals(cacheKey) || cache.getWidth() != pw || cache.getHeight() != ph) {
            cache = Sketches.render(m.sketch, Math.max(1, pw), Math.max(1, ph), true);
            cacheKey = key;
        }
        Palette.raw(() -> {
            u.g.setTransform(new AffineTransform());
            u.g.drawImage(cache, (int) Math.round(at.getTranslateX() + cx * sc), (int) Math.round(at.getTranslateY() + cy * sc), null);
            u.g.setTransform(at);
            // Strich, der gerade gezogen wird
            if (m.live != null && !m.live.tool.equals("eraser")) {
                Graphics2D g2 = (Graphics2D) u.g.create();
                g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                g2.translate(cx, cy);
                g2.scale(cw / Sketches.W, ch / Sketches.H);
                Sketches.paint(g2, m.live);
                g2.dispose();
            }
        });
        // Radierer-Kreis
        if (m.tool.equals("eraser") && m.hover != null) {
            double r = (10 + Sketches.WIDTHS[m.width] * 2) * cw / Sketches.W;
            double hx2 = cx + m.hover[0] * cw / Sketches.W, hy2 = cy + m.hover[1] * ch / Sketches.H;
            u.g.setStroke(new java.awt.BasicStroke(1.5f));
            u.g.setPaint(c(0xffffff, 0.7f));
            u.g.draw(new java.awt.geom.Ellipse2D.Double(hx2 - r, hy2 - r, r * 2, r * 2));
        }
        u.g.setClip(old);
        u.strokeRr(cx, cy, cw, ch, 12, c(0xffffff, 0.12f));
        u.hit("passive:sk:canvas", cx, cy, cw, ch, 12);
        // Text-Werkzeug: Eingabe an der geklickten Stelle
        if (m.textAt != null) {
            double fx = cx + m.textAt[0] * cw / Sketches.W, fy = cy + m.textAt[1] * ch / Sketches.H;
            double fw = Math.min(360, cx + cw - fx - 8);
            u.textField("f:sktext", fx, fy, Math.max(140, fw), 36, m.text, Fonts.inter(Fonts.SEMIBOLD, 14), "Enter", DIM, 10);
        }
        if (m.sketch.strokes.isEmpty() && m.live == null && m.textAt == null) {
            String t = "Draw with the mouse · P pen · M marker · L line · A arrow · R rect · O circle · T text · E eraser · Ctrl+Z undo";
            Font f = Fonts.inter(Fonts.REGULAR, 13);
            u.text(u.fit(t, f, cw - 40), cx + cw / 2 - Math.min(u.width(t, f), cw - 40) / 2, cy + ch / 2 - 8, f, c(0xffffff, 0.35f));
        }
    }

    private static void iconButton(Ui u, String id, double x, double y, String icon, boolean enabled) {
        float p = enabled ? u.hp(id) : 0f;
        u.rr(x, y, 38, 38, 10, c(0xffffff, 0.04f + 0.06f * p));
        u.drawIcon(icon, x + 10, y + 10, 18, c(enabled ? SOFT : DIM, enabled ? 1f : 0.5f), 2f);
        if (enabled) u.hit(id, x, y, 38, 38, 10);
    }
}
