package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Meep Notes – Notizen als Chats: links Explorer (Ordner und Chats), Mitte Verlauf mit Eingabezeile, rechts Suche,
 * Kapitel und angepinnte Notizen. Aktionen beginnen mit „nb:“.
 */
public final class NotebookView {

    private NotebookView() {
    }

    public static final class Node {
        public String id, label, icon, badge, count;
        public int color, depth;
        public boolean folder, open, selected, renaming, here, divider, pinnedTop;
    }

    public static final class Msg {
        public String id, author, time, body, pos, posSub, shot, sketch;
        public boolean heading, pinned, confirmDelete, selected;
        public List<List<String>> table;
        public List<Double> colW, rowH;
        public int editR = -1, editC = -1;
        public TextField cellTf;
        public List<String> tags = new ArrayList<>();
        public BufferedImage thumb;
    }

    public static final class Result {
        public String id, where, body, pos;
    }

    public static final class Pin {
        public String id, body, pos, where;
    }

    public static final class Model {
        public List<Node> tree = new ArrayList<>();
        public String title, crumb, scopeChip, empty, hereLabel, attachShot;
        public int scopeColor;
        public List<Msg> msgs = new ArrayList<>();
        public TextField compose, search, rename;
        public boolean heading, attachPos, attachOpen, inWorld, hasChannel;
        public String posText;
        public BufferedImage attachThumb;
        public double scroll, maxScroll, treeScroll;
        public String scrollTo; // Eintrag, zu dem gescrollt werden soll
        public double scrollToResult = -1;
        public List<String[]> chapters = new ArrayList<>(); // {id, title, count}
        public List<Pin> pinsHere = new ArrayList<>(), pinsGlobal = new ArrayList<>();
        public String pinsHereLabel;
        public boolean pinsHereOpen = true, pinsGlobalOpen = true;
        public List<Result> results = new ArrayList<>();
        public int trash;
        // Aufleuchten nach einem Sprung (Suche, Kapitel, Pin)
        public String flashId;
        public float flash;
        public boolean tablePick;
        /** Koordinaten-Eingabe (Anhang-Menü › Coordinates…) */
        public boolean coordOpen;
        public TextField coordX, coordY, coordZ;
        public String coordDim = "overworld", coordError;
        /** Suchfilter-Chips: {token, label, aktiv 1/0} */
        public List<String[]> filters = new ArrayList<>();
        // Chat verlinken
        public boolean linkOpen;
        public double linkScroll;
        public List<String[]> linkItems = new ArrayList<>(); // {label, depth, folder 1/0, color hex}
        // Autovervollständigung für :item
        public List<String[]> acItems = new ArrayList<>(); // {iconItem, name, sub}
        public int acIndex;
        public boolean acInCell;
        // Drag & Drop
        public boolean dragging;
        public double dragX, dragY;
        public String dropId, dragLabel, dragIcon;
        public int dropZone;
        // Screenshot-Auswahl
        public boolean pickOpen;
        public double pickScroll;
        public int pickCount;
        public List<Integer> pickSel = new ArrayList<>();
        public List<String> pickLabel = new ArrayList<>(), pickSub = new ArrayList<>(), pickNames = new ArrayList<>();
        public boolean pickSketch;
        /** Ändert sich nur, wenn sich hinter dem Auswahlfenster etwas ändert (für den Zwischenspeicher). */
        public String underKey = "";
        public java.util.function.IntFunction<BufferedImage> pickThumb;
        // Dialog „Neuer Ordner“
        public boolean dialog, dlgLocal;
        public TextField dlgName;
        public String dlgParent;
        public double dlgScroll;
        public List<String[]> dlgTargets = new ArrayList<>(); // {id, name, zusatz, farbe hex, gewählt}
    }

    // ------------------------------------------------------------------ Explorer (linke Leiste)

    static void explorer(Ui u, Model m, double y, double w) {
        double vh = u.f.vh;
        u.rr(18, y - 9, w, 1, 0, c(0xffffff, 0.06f));
        u.text("EXPLORER", 26, y, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
        smallButton(u, "nb:newchat", 18 + w - 26, y - 6, "plus");
        smallButton(u, "nb:newfolder", 18 + w - 56, y - 6, "folder-plus");
        y += 22;
        double top = y, bottom = vh - 104;
        double rowH = 32, contentH = m.tree.size() * rowH + (m.tree.stream().anyMatch(n -> n.divider) ? 11 : 0);
        m.treeScroll = Math.max(0, Math.min(Math.max(0, contentH - (bottom - top)), m.treeScroll));
        Shape old = u.g.getClip();
        Rectangle2D view = new Rectangle2D.Double(0, top - 2, w + 36, bottom - top + 2);
        u.g.clip(view);
        double ry = top - m.treeScroll;
        Theme.Accent a = Theme.accent();
        for (Node n : m.tree) {
            if (ry + rowH > top && ry < bottom) treeRow(u, m, n, 18, ry, w, rowH, a);
            ry += rowH;
            if (n.divider) {
                u.rr(30, ry + 5, w - 24, 1, 0, c(0xffffff, 0.07f));
                ry += 11;
            }
        }
        u.g.setClip(old);
        if (m.dragging && "root".equals(m.dropId)) {
            double ry2 = Math.min(ry + 4, bottom - 40);
            u.g.setStroke(new java.awt.BasicStroke(1.4f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND, 1f, new float[]{5f, 5f}, 0f));
            u.strokeRr(18, ry2, w, 34, 9, c(lighten(a.c1()), 0.8f));
            u.textMid("Make it a global folder", 34, ry2 + 17, Fonts.inter(Fonts.MEDIUM, 12.5f), c(lighten(a.c1())));
        }
        // unten: Papierkorb + Speicherort
        double by = vh - 98;
        u.rr(18, by - 6, w, 1, 0, c(0xffffff, 0.06f));
        float tp = u.hp("nb:trash");
        if (tp > 0) u.rr(18, by, w, 30, 9, c(0xffffff, 0.05f * tp));
        u.drawIcon("trash", 30, by + 7, 16, c(MUTED), 2f);
        u.text("Trash", 54, by + 7, Fonts.inter(Fonts.MEDIUM, 13), c(SOFT));
        u.textRight(Integer.toString(m.trash), 18 + w - 10, by + 8, Fonts.inter(Fonts.MEDIUM, 11.5f), c(DIM));
        u.hit("nb:trash", 18, by, w, 30, 9);
        float fp = u.hp("nb:openfolder");
        u.text("Saved as files in config/meep/notes", 28, by + 36, Fonts.inter(Fonts.REGULAR, 11), c(fp > 0 ? SOFT : DIM));
        u.hit("nb:openfolder", 18, by + 32, w, 20, 6);
    }

    private static void smallButton(Ui u, String id, double x, double y, String icon) {
        float p = u.hp(id);
        u.rr(x, y, 26, 26, 7, c(0xffffff, 0.06f + 0.08f * p));
        u.drawIcon(icon, x + 6, y + 6, 14, c(p > 0 ? TEXT_BRIGHT : SOFT), 2.2f);
        u.hit(id, x, y, 26, 26, 7);
    }

    private static void treeRow(Ui u, Model m, Node n, double x, double y, double w, double h, Theme.Accent a) {
        float p = u.hp(n.id);
        if (n.selected) u.rr(x, y, w, h, 9, Ui.lg(x, y, x + w, y, Ui.alpha(a.c1(), 0.18f), Ui.alpha(a.c2(), 0.12f)));
        else if (p > 0) u.rr(x, y, w, h, 9, c(0xffffff, 0.05f * p));
        double ix = x + 10 + n.depth * 20;
        if (n.folder) {
            u.drawIcon(n.open ? "chevron-down" : "chevron-right", ix, y + 9, 14, c(MUTED), 2.2f);
            u.drawIcon("folder", ix + 18, y + 8, 16, c(n.color), 1.9f);
            ix += 42;
        } else {
            u.drawIcon(n.icon == null ? "message" : n.icon, ix + 18, y + 8, 15, c(n.selected ? lighten(a.c1()) : MUTED), 1.9f);
            ix += 42;
        }
        Font f = Fonts.inter(n.folder || n.selected ? Fonts.SEMIBOLD : Fonts.MEDIUM, 13.2f);
        double right = x + w - 8;
        if (n.badge != null) {
            Font bf = Fonts.inter(Fonts.BOLD, 9.5f);
            double bw = u.width(n.badge, bf) + 10;
            u.rr(right - bw, y + 8, bw, 16, 5, c(n.color, 0.14f));
            u.textMid(n.badge, right - bw + 5, y + 16, bf, c(n.color));
            right -= bw + 6;
        } else if (n.count != null) {
            Font cf = Fonts.inter(Fonts.MEDIUM, 11);
            u.textRight(n.count, right - 2, y + 9, cf, c(n.selected ? lighten(a.c1()) : DIM));
            right -= u.width(n.count, cf) + 8;
        }
        if (n.here && !n.pinnedTop) {
            u.g.setPaint(c(0x3fb950));
            u.g.fill(new java.awt.geom.Ellipse2D.Double(right - 8, y + h / 2 - 3, 6, 6));
            right -= 12;
        }
        if (n.pinnedTop && n.folder) {
            Font hf = Fonts.inter(Fonts.BOLD, 9.5f);
            double hw = u.width("HERE", hf) + 10;
            u.rr(right - hw, y + 8, hw, 16, 5, c(0x3fb950, 0.16f));
            u.textMid("HERE", right - hw + 5, y + 16, hf, c(0x7ee787));
            right -= hw + 6;
        }
        u.hit(n.id, x, y, w, h, 9);
        if (m.dragging && m.dropId != null && n.id.substring(3).equals(m.dropId)) {
            int ac = lighten(a.c1());
            if (m.dropZone == 0) {
                u.rr(x, y, w, h, 9, c(a.c1(), 0.20f));
                u.g.setStroke(new java.awt.BasicStroke(1.6f));
                u.strokeRr(x, y, w, h, 9, c(ac, 0.85f));
            } else {
                double ly = m.dropZone < 0 ? y - 1 : y + h - 1;
                double lx = x + 14 + n.depth * 18;
                u.rr(lx, ly - 1, x + w - lx - 6, 3, 1.5, c(ac, 0.95f));
                u.g.setPaint(c(ac));
                u.g.fill(new java.awt.geom.Ellipse2D.Double(lx - 4, ly - 3.5, 8, 8));
            }
        }
        if (n.renaming) {
            u.textField("f:chrename", ix - 6, y + 2, right - ix + 6, h - 4, m.rename, Fonts.inter(Fonts.MEDIUM, 13), null, 0, 8);
            return;
        }
        u.textMid(u.fit(n.label, f, right - ix - 4), ix, y + h / 2, f, c(n.selected || n.folder ? TEXT_BRIGHT : SOFT));
    }

    // ------------------------------------------------------------------ Mitte

    static void center(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        double x0 = NotesView.L(), x1 = vw - NotesView.R();
        Theme.Accent a = Theme.accent();
        NotesView.panelToggle(u, "toggle:left", x0 + 16, 12, true);
        NotesView.panelToggle(u, "toggle:right", x1 - 54, 12, false);
        // Kopfzeile
        double hx = x0 + 66;
        if (m.hasChannel && m.search.text.isBlank()) {
            u.drawIcon("message", hx, 22, 18, c(lighten(a.c1())), 1.9f);
            Font tf = Fonts.inter(Fonts.BOLD, 16);
            double tw = u.text(u.fit(m.title, tf, 280), hx + 28, 20, tf, c(TEXT_BRIGHT));
            u.text(u.fit(m.crumb, Fonts.inter(Fonts.REGULAR, 12.5f), 260), hx + 40 + tw, 23, Fonts.inter(Fonts.REGULAR, 12.5f), c(MUTED));
            if (m.scopeChip != null) {
                Font cf = Fonts.inter(Fonts.SEMIBOLD, 11.5f);
                double cw = u.width(m.scopeChip, cf) + 20, cx = x1 - 66 - cw;
                u.rr(cx, 19, cw, 24, 8, c(m.scopeColor, 0.12f));
                u.strokeRr(cx, 19, cw, 24, 8, c(m.scopeColor, 0.3f));
                u.textMid(m.scopeChip, cx + 10, 31, cf, c(lighten(m.scopeColor)));
            }
        } else if (!m.search.text.isBlank()) {
            u.drawIcon("search", hx, 22, 18, c(lighten(a.c1())), 2f);
            u.text(m.results.size() + (m.results.size() == 1 ? " note" : " notes") + " for “" + m.search.text.strip() + "”", hx + 28, 20, Fonts.inter(Fonts.BOLD, 16), c(TEXT_BRIGHT));
        }
        u.rr(x0, 62, x1 - x0, 1, 0, c(0xffffff, 0.06f));

        if (!m.search.text.isBlank()) {
            results(u, m, x0, x1);
            return;
        }
        if (!m.hasChannel) {
            empty(u, m, x0, x1);
            return;
        }
        double composerH = 24 + composeFieldH(u, m, x0, x1);
        double top = 70, bottom = vh - composerH, viewH = bottom - top;
        cellAnchor = null;
        messages(u, m, x0, x1, top, bottom, viewH);
        composer(u, m, x0, x1, vh);
        if (m.acInCell && !m.acItems.isEmpty() && cellAnchor != null) autocomplete(u, m, cellAnchor[0], cellAnchor[1], true);
    }

    /** Gezogenes Element an der Maus. */
    static void dragGhost(Ui u, Model m) {
        if (!m.dragging) return;
        Theme.Accent a = Theme.accent();
        Font f = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
        String label = m.dragLabel == null ? "" : m.dragLabel;
        double w = Math.min(280, u.width(label, f) + 46), h = 32, x = m.dragX + 14, y = m.dragY + 10;
        boolean ok = m.dropId != null;
        u.shadow(x, y + 4, w, h, 10, 0.5f, 0x000000);
        u.f.occlude(x, y, w, h);
        u.rr(x, y, w, h, 10, c(0x161d28, 0.96f));
        u.strokeRr(x, y, w, h, 10, ok ? c(lighten(a.c1()), 0.7f) : c(0xffffff, 0.14f));
        u.drawIcon(m.dragIcon == null ? "message" : m.dragIcon, x + 12, y + 9, 14, c(ok ? lighten(a.c1()) : MUTED), 2f);
        u.textMid(u.fit(label, f, w - 46), x + 34, y + h / 2, f, c(TEXT_BRIGHT));
    }

    /** Auswahlfenster für Screenshots: Geometrie. */
    private static double[] pickGeom(Ui u) {
        double vw = u.f.vw, vh = u.f.vh;
        double w = Math.min(900, vw - 120), h = Math.min(620, vh - 70), x = vw / 2 - w / 2, y = vh / 2 - h / 2;
        return new double[]{x, y, w, h};
    }

    /** Teil des Auswahlfensters, der sich beim Scrollen nicht ändert (wird mit dem Hintergrund zwischengespeichert). */
    static void pickerStatic(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        double[] gm = pickGeom(u);
        double x = gm[0], y = gm[1], w = gm[2], h = gm[3];
        u.rr(0, 0, vw, vh, 0, c(0x000000, 0.5f));
        u.shadow(x, y + 8, w, h, 20, 0.6f, 0x000000);
        u.rr(x, y, w, h, 20, c(0x10151d, 0.99f));
        u.strokeRr(x, y, w, h, 20, c(0xffffff, 0.12f));
        u.text(m.pickSketch ? "Attach sketches" : "Attach screenshots", x + 24, y + 20, Fonts.display(20), c(TEXT_BRIGHT));
    }

    private static final java.util.Map<String, BufferedImage> PICK_TILES = new java.util.LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<String, BufferedImage> e) {
            return size() > 160;
        }
    };

    /** Vorskaliertes, abgerundetes Vorschaubild 1:1 auf den Bildschirm kopieren (ohne Skalieren pro Bild). */
    private static void blitThumb(Ui u, String name, BufferedImage img, double x, double y, double tw, double th) {
        java.awt.geom.AffineTransform at = u.g.getTransform();
        double sc = at.getScaleX();
        int pw = (int) Math.round(tw * sc), ph = (int) Math.round(th * sc);
        String key = name + "|" + pw + "x" + ph + "|" + System.identityHashCode(img);
        BufferedImage t = PICK_TILES.get(key);
        if (t == null) {
            t = new BufferedImage(Math.max(1, pw), Math.max(1, ph), BufferedImage.TYPE_INT_ARGB_PRE);
            java.awt.Graphics2D g2 = t.createGraphics();
            g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.setClip(new java.awt.geom.RoundRectangle2D.Double(0, 0, pw, ph, 22 * sc, 22 * sc));
            double s2 = Math.max((double) pw / img.getWidth(), (double) ph / img.getHeight());
            double iw = img.getWidth() * s2, ih = img.getHeight() * s2;
            g2.drawImage(img, (int) Math.round((pw - iw) / 2), (int) Math.round((ph - ih) / 2), (int) Math.round(iw), (int) Math.round(ih), null);
            g2.dispose();
            PICK_TILES.put(key, t);
        }
        int dx = (int) Math.round(at.getTranslateX() + x * sc), dy = (int) Math.round(at.getTranslateY() + y * sc);
        u.g.setTransform(new java.awt.geom.AffineTransform());
        u.g.drawImage(t, dx, dy, null);
        u.g.setTransform(at);
    }

    /** Auswahlfenster: Raster und Knöpfe (jedes Bild neu). */
    static void pickerLive(Ui u, Model m) {
        if (!m.pickOpen) return;
        double vw = u.f.vw, vh = u.f.vh;
        Theme.Accent a = Theme.accent();
        double[] gm = pickGeom(u);
        double x = gm[0], y = gm[1], w = gm[2], h = gm[3];
        u.hit("nb:pick:backdrop", 0, 0, vw, vh, 0);
        u.f.occlude(0, 0, vw, vh);
        u.hit("passive:nb:pick:panel", x, y, w, h, 20);
        int nSel = 0;
        for (int k : m.pickSel) if (k >= 0) nSel++;
        u.text(nSel == 0 ? "Click to select – newest first" : nSel + " selected", x + 24, y + 48, Fonts.inter(Fonts.REGULAR, 12.5f), c(nSel == 0 ? MUTED : lighten(a.c1())));
        int cols = Math.max(2, (int) ((w - 40) / 200));
        double gap = 12, tw = (w - 48 - gap * (cols - 1)) / cols, th = tw * 9 / 16, cellH = th + 44;
        double top = y + 78, bottom = y + h - 76;
        int rows = (m.pickCount + cols - 1) / cols;
        double contentH = rows * (cellH + gap);
        m.pickScroll = Math.max(0, Math.min(Math.max(0, contentH - (bottom - top)), u.scrollFor("nbpick", m.pickScroll)));
        Shape old = u.g.getClip();
        Rectangle2D view = new Rectangle2D.Double(x, top, w, bottom - top);
        u.g.clip(view);
        Font lf = Fonts.inter(Fonts.SEMIBOLD, 12.5f), sf = Fonts.inter(Fonts.REGULAR, 11);
        for (int i = 0; i < m.pickCount; i++) {
            int r = i / cols, cI = i % cols;
            double cx = x + 24 + cI * (tw + gap), cy = top + r * (cellH + gap) - m.pickScroll;
            if (cy + cellH < top || cy > bottom) continue;
            String id = "nb:pick:t:" + i;
            float p = u.hp(id);
            int k = m.pickSel.get(i);
            boolean sel = k >= 0;
            BufferedImage img = m.pickThumb == null ? null : m.pickThumb.apply(i);
            final double fx = cx, fy = cy;
            final String nm = m.pickNames.get(i);
            Palette.raw(() -> {
                if (img != null) blitThumb(u, nm, img, fx, fy, tw, th);
            });
            if (img == null) u.rr(cx, cy, tw, th, 11, c(0x161c27));
            if (sel) u.rr(cx, cy, tw, th, 11, c(0x000000, 0.25f));
            u.g.setStroke(new java.awt.BasicStroke(sel ? 2.4f : 1f));
            u.strokeRr(cx, cy, tw, th, 11, sel ? c(lighten(a.c1()), 0.95f) : c(0xffffff, 0.10f + 0.3f * p));
            if (sel) {
                final int num = k + 1;
                Palette.raw(() -> {
                    u.g.setPaint(new java.awt.GradientPaint((float) (fx + tw - 34), (float) fy, c(a.c1()), (float) (fx + tw - 8), (float) (fy + 26), c(a.c2())));
                    u.g.fill(new java.awt.geom.Ellipse2D.Double(fx + tw - 34, fy + 8, 26, 26));
                    Font nf = Fonts.inter(Fonts.BOLD, 12.5f);
                    String t = Integer.toString(num);
                    u.textMid(t, fx + tw - 21 - u.width(t, nf) / 2, fy + 21, nf, c(0xffffff));
                });
            }
            u.text(u.fit(m.pickLabel.get(i), lf, tw - 4), cx + 2, cy + th + 7, lf, c(sel ? TEXT_BRIGHT : SOFT));
            u.text(u.fit(m.pickSub.get(i), sf, tw - 4), cx + 2, cy + th + 25, sf, c(DIM));
            double vy0 = Math.max(cy, top), vy1 = Math.min(cy + cellH, bottom);
            if (vy1 > vy0) u.hit(id, cx, vy0, tw, vy1 - vy0, 11);
        }
        u.g.setClip(old);
        if (contentH > bottom - top) u.scrollbar("nbpick", x + w - 14, top, bottom - top, contentH, m.pickScroll, contentH - (bottom - top), 3, false);
        double by = y + h - 62;
        if (nSel > 0) u.button("nb:pick:clear", x + 24, by, 110, 42, "Clear", Ui.Style.SECONDARY, null);
        if (m.pickSketch) u.button("nb:pick:new", x + 24 + (nSel > 0 ? 120 : 0), by, 160, 42, "New sketch", Ui.Style.SECONDARY, "plus");
        if (m.pickCount == 0) {
            String t = m.pickSketch ? "No sketches yet – start a new one." : "No screenshots yet.";
            Font f = Fonts.inter(Fonts.REGULAR, 13.5f);
            u.text(t, x + w / 2 - u.width(t, f) / 2, y + h / 2 - 10, f, c(MUTED));
        }
        u.button("nb:pick:cancel", x + w - 24 - 170 - 10 - 120, by, 120, 42, "Cancel", Ui.Style.SECONDARY, null);
        u.button("nb:pick:attach", x + w - 24 - 170, by, 170, 42, nSel <= 1 ? "Attach" : "Attach " + nSel, Ui.Style.PRIMARY, "image");
    }

    /** Dialog „Neuer Ordner“ – über allem (wird zuletzt gezeichnet). */
    static void dialog(Ui u, Model m) {
        if (!m.dialog) return;
        double vw = u.f.vw, vh = u.f.vh;
        Theme.Accent a = Theme.accent();
        u.rr(0, 0, vw, vh, 0, c(0x000000, 0.45f));
        u.hit("nb:dlg:backdrop", 0, 0, vw, vh, 0);
        u.f.occlude(0, 0, vw, vh);
        boolean sub = m.dlgParent != null;
        double w = 460, listH = sub || !m.dlgLocal ? 0 : 292;
        double h = (sub ? 196 : 250) + listH, x = vw / 2 - w / 2, y = vh / 2 - h / 2;
        u.shadow(x, y + 8, w, h, 20, 0.6f, 0x000000);
        u.rr(x, y, w, h, 20, c(0x10151d, 0.99f));
        u.strokeRr(x, y, w, h, 20, c(0xffffff, 0.12f));
        u.hit("passive:nb:dlg:panel", x, y, w, h, 20);
        u.text(sub ? "New subfolder" : "New folder", x + 24, y + 20, Fonts.display(20), c(TEXT_BRIGHT));
        if (sub) u.text(u.fit("Inside “" + m.dlgParent + "”", Fonts.inter(Fonts.REGULAR, 12.5f), w - 48), x + 24, y + 48, Fonts.inter(Fonts.REGULAR, 12.5f), c(MUTED));
        double cy = y + (sub ? 76 : 62);
        u.textField("f:dlgname", x + 24, cy, w - 48, 42, m.dlgName, Fonts.inter(Fonts.MEDIUM, 14), null, 0, 14);
        cy += 58;
        if (!sub) {
            // Global | Lokal
            double sw = (w - 48 - 6) / 2;
            seg(u, "nb:dlg:global", x + 24, cy, sw, "Global", "Visible everywhere", "globe", !m.dlgLocal, 0xc4b5fd);
            seg(u, "nb:dlg:local", x + 24 + sw + 6, cy, sw, "Local", "Only for one world or server", "pin", m.dlgLocal, 0x67e8f9);
            cy += 64;
            if (m.dlgLocal) {
                u.text("WHERE", x + 26, cy, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
                cy += 18;
                double lh = 46, top = cy, bottom = cy + listH - 30;
                double contentH = m.dlgTargets.size() * lh;
                m.dlgScroll = Math.max(0, Math.min(Math.max(0, contentH - (bottom - top)), m.dlgScroll));
                Shape old = u.g.getClip();
                Rectangle2D view = new Rectangle2D.Double(x, top, w, bottom - top);
                u.g.clip(view);
                double ry = top - m.dlgScroll;
                if (m.dlgTargets.isEmpty()) u.text("No worlds or servers found.", x + 26, ry + 12, Fonts.inter(Fonts.REGULAR, 13), c(MUTED));
                for (String[] t : m.dlgTargets) {
                    if (ry + lh > top && ry < bottom) {
                        boolean on = "1".equals(t[4]);
                        int col = Integer.parseInt(t[3], 16);
                        float p = u.hp(t[0]);
                        if (on) u.rr(x + 20, ry, w - 40, lh - 4, 11, c(a.c1(), 0.14f));
                        else if (p > 0) u.rr(x + 20, ry, w - 40, lh - 4, 11, c(0xffffff, 0.05f * p));
                        if (on) u.strokeRr(x + 20, ry, w - 40, lh - 4, 11, c(lighten(a.c1()), 0.5f));
                        u.g.setPaint(c(col));
                        u.g.fill(new java.awt.geom.Ellipse2D.Double(x + 34, ry + lh / 2 - 6, 8, 8));
                        u.text(u.fit(t[1], Fonts.inter(Fonts.SEMIBOLD, 13.5f), w - 140), x + 52, ry + 5, Fonts.inter(Fonts.SEMIBOLD, 13.5f), c(TEXT_BRIGHT));
                        u.text(u.fit(t[2], Fonts.inter(Fonts.REGULAR, 11.5f), w - 140), x + 52, ry + 23, Fonts.inter(Fonts.REGULAR, 11.5f), c(MUTED));
                        if (on) u.drawIcon("check", x + w - 50, ry + 12, 16, c(lighten(a.c1())), 2.4f);
                        double vy0 = Math.max(ry, top), vy1 = Math.min(ry + lh - 4, bottom);
                        if (vy1 > vy0) u.hit(t[0], x + 20, vy0, w - 40, vy1 - vy0, 11);
                    }
                    ry += lh;
                }
                u.g.setClip(old);
                if (contentH > bottom - top) u.scrollbar("nbdlg", x + w - 14, top, bottom - top, contentH, m.dlgScroll, contentH - (bottom - top), 3, false);
                cy = bottom + 10;
            }
        }
        double by = y + h - 62;
        u.button("nb:dlg:cancel", x + w - 24 - 120 - 10 - 150, by, 120, 42, "Cancel", Ui.Style.SECONDARY, null);
        u.button("nb:dlg:create", x + w - 24 - 150, by, 150, 42, "Create", Ui.Style.PRIMARY, "folder-plus");
    }

    private static void seg(Ui u, String id, double x, double y, double w, String title, String sub, String icon, boolean on, int col) {
        Theme.Accent a = Theme.accent();
        float p = u.hp(id);
        u.rr(x, y, w, 54, 12, on ? c(a.c1(), 0.14f) : c(0xffffff, 0.04f + 0.04f * p));
        u.strokeRr(x, y, w, 54, 12, on ? c(lighten(a.c1()), 0.6f) : c(0xffffff, 0.10f));
        u.drawIcon(icon, x + 14, y + 11, 16, c(on ? lighten(col) : MUTED), 2f);
        u.text(title, x + 38, y + 9, Fonts.inter(Fonts.BOLD, 14), c(on ? TEXT_BRIGHT : SOFT));
        u.text(u.fit(sub, Fonts.inter(Fonts.REGULAR, 11), w - 50), x + 38, y + 30, Fonts.inter(Fonts.REGULAR, 11), c(MUTED));
        u.hit(id, x, y, w, 54, 12);
    }

    private static void empty(Ui u, Model m, double x0, double x1) {
        double cx = (x0 + x1) / 2, y = u.f.vh / 2 - 70;
        Theme.Accent a = Theme.accent();
        u.rr(cx - 28, y, 56, 56, 16, Ui.lg(cx - 28, y, cx + 28, y + 56, a.c1(), a.c2()));
        u.drawIcon("message", cx - 14, y + 14, 28, c(a.onAccent()), 2.2f);
        Font f = Fonts.display(22);
        String t = m.empty == null ? "No chat open" : m.empty;
        u.text(t, cx - u.width(t, f) / 2, y + 76, f, c(TEXT_BRIGHT));
        String s = "Pick a chat on the left or start a new one.";
        Font sf = Fonts.inter(Fonts.REGULAR, 13.5f);
        u.text(s, cx - u.width(s, sf) / 2, y + 112, sf, c(MUTED));
        u.button("nb:newchat", cx - 80, y + 146, 160, 42, "New chat", Ui.Style.PRIMARY, "plus");
    }

    // ---------- Verlauf

    private static final Font BODY = Fonts.inter(Fonts.REGULAR, 14);

    /** Löst :item-Platzhalter auf (vom Screen gesetzt, braucht Minecraft). */
    public static RichText.Resolver resolver;

    /** Nachrichtentext mit Stichpunkten, Checkboxen und Chips. Gibt das neue y zurück. */
    private static double body(Ui u, Msg g, double tx, double ty, double tw, Rectangle2D view) {
        List<RichText.Line> lines = RichText.layout(u, g.body, BODY, tw, resolver);
        for (RichText.Line line : lines) drawLine(u, line, tx, ty, view, g.id, BODY);
        return ty + RichText.height(lines) + 1;
    }

    /** Eine formatierte Zeile zeichnen. msgId != null: Checkboxen und Verweise sind klickbar. */
    static void drawLine(Ui u, RichText.Line line, double ox, double oy, Rectangle2D view, String msgId, Font base) {
        Theme.Accent a = Theme.accent();
        Font cf = RichText.chipFont(), sf = RichText.chipSmall();
        double cy = oy + line.y + line.h / 2;
        for (RichText.Seg r : line.segs) {
            double rx = ox + r.x;
            boolean done = (r.style & RichText.S_DONE) != 0, small = (r.style & RichText.S_SMALL) != 0 || line.small;
            int txt = done ? 0x7d8590 : small ? 0x8b949e : 0xd0d7de;
            switch (r.kind) {
                case RichText.TEXT -> {
                    Font f = RichText.font(r.style | (line.small ? RichText.S_SMALL : 0), base);
                    u.textMid(r.text, rx, cy, f, c(txt));
                    if (done && !r.text.isBlank()) u.rr(rx, cy, r.w, 1.3, 0.6, c(txt, 0.9f));
                }
                case RichText.MARK -> {
                    if (r.w > 0) u.textMid(r.text, rx, cy, RichText.font(r.style, base), c(DIM));
                }
                case RichText.BULLET_K -> {
                    u.g.setPaint(c(lighten(a.c1()), 0.9f));
                    u.g.fill(new java.awt.geom.Ellipse2D.Double(rx + 5, cy - 2.5, 5, 5));
                }
                case RichText.NUMBER_K -> u.textRight(r.text, rx + r.w - 7, cy - 9, base, c(lighten(a.c1())));
                case RichText.CHECK_K -> {
                    String id = msgId == null ? "nb:cchk:" + r.s : msgId.equals("-") ? null : "nb:chk:" + msgId + ":" + r.ord;
                    float p = id == null ? 0f : u.hp(id);
                    double bx = rx + 1 + (r.w < 24 ? 1 : 0), by = cy - 8.5;
                    if (r.checked) {
                        u.rr(bx, by, 17, 17, 5, Ui.lg(bx, by, bx + 17, by + 17, a.c1(), a.c2()));
                        u.drawIcon("check", bx + 3, by + 3, 11, c(a.onAccent()), 2.6f);
                    } else {
                        u.rr(bx, by, 17, 17, 5, c(0xffffff, 0.04f + 0.08f * p));
                        u.strokeRr(bx, by, 17, 17, 5, c(p > 0 ? lighten(a.c1()) : 0x8b949e, 0.8f));
                    }
                    if (id != null) clip(u, id, bx - 3, by - 3, 23, 23, 6, view);
                }
                case RichText.ITEM -> {
                    double y0 = cy - RichText.CHIP_H / 2;
                    // Rechtsklick: Meepedia-Seite (wenn installiert)
                    String iid = r.icon != null && msgId != null && !msgId.equals("-") && de.lordmeep.meep.api.MeepCompanions.hasItemPages() ? "nb:item:" + r.icon : null;
                    float ip = iid == null ? 0f : u.hp(iid);
                    u.rr(rx, y0, r.w, RichText.CHIP_H, 7, c(0xffffff, 0.07f + 0.06f * ip));
                    if (iid != null) clip(u, iid, rx, y0, r.w, RichText.CHIP_H, 7, view);
                    u.strokeRr(rx, y0, r.w, RichText.CHIP_H, 7, c(0xffffff, 0.10f));
                    if (r.icon != null) u.f.item(r.icon, rx + 5, y0 + 2, 16, view);
                    else u.drawIcon("box", rx + 7, y0 + 4, 13, c(MUTED), 2f);
                    double tx = rx + 6 + 16 + 5;
                    double w1 = u.textMid(r.text, tx, cy, cf, c(done ? txt : TEXT_BRIGHT));
                    if (r.count != null) u.textMid(r.name, tx + w1 + 5, cy, sf, c(MUTED));
                    if (done) u.rr(rx + 3, cy, r.w - 6, 1.3, 0.6, c(txt, 0.9f));
                }
                case RichText.MENTION -> {
                    u.rr(rx, cy - RichText.CHIP_H / 2, r.w, RichText.CHIP_H, 7, c(a.c1(), 0.16f));
                    u.textMid(r.text, rx + 7, cy, cf, c(lighten(a.c1())));
                }
                case RichText.POS -> {
                    // Koordinaten mitten im Text – Klick kopiert sie
                    String id = "nb:ipos:" + r.name.replace(' ', ',');
                    boolean live = msgId != null && !msgId.equals("-");
                    float p = live ? u.hp(id) : 0f;
                    double y0 = cy - RichText.CHIP_H / 2;
                    int col = "nether".equals(r.icon) ? 0xf87171 : "end".equals(r.icon) ? 0xc084fc : 0x4ade80;
                    u.rr(rx, y0, r.w, RichText.CHIP_H, 7, c(col, 0.12f + 0.08f * p));
                    u.strokeRr(rx, y0, r.w, RichText.CHIP_H, 7, c(col, 0.28f + 0.2f * p));
                    u.drawIcon("pin", rx + 8, y0 + 4, 12, c(lighten(col)), 2f);
                    double w1 = u.textMid(r.text, rx + 25, cy, cf, c(lighten(col)));
                    if (r.sub != null) u.textMid(r.sub, rx + 25 + w1 + 6, cy, sf, c(col, 0.75f));
                    if (done) u.rr(rx + 3, cy, r.w - 6, 1.3, 0.6, c(txt, 0.9f));
                    if (live) clip(u, id, rx, y0, r.w, RichText.CHIP_H, 7, view);
                }
                case RichText.LINK -> {
                    String id = "nb:link:" + r.name;
                    boolean live = msgId != null && !msgId.equals("-");
                    float p = live ? u.hp(id) : 0f;
                    double y0 = cy - RichText.CHIP_H / 2;
                    u.rr(rx, y0, r.w, RichText.CHIP_H, 7, c(0x7dd3fc, 0.10f + 0.08f * p));
                    u.drawIcon("message", rx + 8, y0 + 4, 12, c(0x7dd3fc), 2f);
                    double w1 = u.textMid(r.text, rx + 25, cy, cf, c(0xbae6fd));
                    if (r.sub != null) u.textMid(r.sub, rx + 25 + w1 + 6, cy, sf, c(0x7dd3fc, 0.7f));
                    if (live) clip(u, id, rx, y0, r.w, RichText.CHIP_H, 7, view);
                }
                default -> {
                }
            }
        }
    }

    /** Eingabefeld mit Live-Formatierung (wie Discord): Stichpunkte, Checkboxen, Items … schon beim Tippen. */
    static void richArea(Ui u, String id, double x, double y, double w, double h, TextField tf, double padLeft, List<RichText.Line> lines) {
        float p = u.hp(id);
        Theme.Accent a = Theme.accent();
        double r = 12;
        if (tf.focused) u.strokeRr(x - 3, y - 3, w + 6, h + 6, r + 3, c(a.c1(), 0.16f));
        u.rr(x, y, w, h, r, c(0xffffff, tf.focused ? 0.075f : 0.05f + 0.02f * p));
        u.strokeRr(x, y, w, h, r, tf.focused ? c(lighten(a.c1()), 0.7f) : c(0xffffff, 0.10f + 0.08f * p));
        double ox = x + padLeft, padTop = 9, innerH = h - padTop * 2;
        double contentH = RichText.height(lines);
        int cl = RichText.lineOf(lines, tf.caret);
        RichText.Line cline = lines.isEmpty() ? null : lines.get(cl);
        double ctop = cline == null ? 0 : cline.y, cbot = cline == null ? 22 : cline.y + cline.h;
        if (cbot - tf.vscroll > innerH) tf.vscroll = cbot - innerH;
        if (ctop - tf.vscroll < 0) tf.vscroll = ctop;
        tf.vscroll = Math.max(0, Math.min(Math.max(0, contentH - innerH), tf.vscroll));
        double oy = y + padTop - tf.vscroll;
        final double fox = ox, foy = oy;
        tf.mapper = new TextField.Mapper() {
            @Override
            public int indexAt(double vx, double vy) {
                return RichText.indexAt(Ui.measurer(), lines, RichText.lineAtY(lines, vy - foy), vx - fox, COMPOSE);
            }

            @Override
            public int vertical(int caret, int dir) {
                int li = RichText.lineOf(lines, caret) + dir;
                if (li < 0 || li >= lines.size()) return -1;
                return RichText.indexAt(Ui.measurer(), lines, li, RichText.caretX(Ui.measurer(), lines, caret, COMPOSE), COMPOSE);
            }
        };
        Shape oldClip = u.g.getClip();
        Rectangle2D view = new Rectangle2D.Double(ox - 4, y + 2, w - padLeft - 6, h - 4);
        u.g.clip(view);
        if (tf.text.isEmpty()) u.textMid(tf.placeholder, ox, y + h / 2, COMPOSE, c(DIM));
        // Auswahl
        if (tf.focused && tf.hasSelection()) {
            int s0 = tf.selStart(), s1 = tf.selEnd();
            for (RichText.Line l : lines) {
                for (RichText.Seg sg : l.segs) {
                    int a0 = Math.max(s0, sg.s), a1 = Math.min(s1, sg.e);
                    if (a1 <= a0) continue;
                    double x0, x1;
                    if (sg.kind == RichText.TEXT) {
                        Font f = RichText.font(sg.style, COMPOSE);
                        x0 = sg.x + u.width(sg.text.substring(0, a0 - sg.s), f);
                        x1 = sg.x + u.width(sg.text.substring(0, a1 - sg.s), f);
                    } else {
                        x0 = sg.x;
                        x1 = sg.x + sg.w;
                    }
                    u.rr(ox + x0, oy + l.y + 2, x1 - x0, l.h - 4, 4, c(a.c1(), 0.35f));
                }
            }
        }
        for (RichText.Line l : lines) if (oy + l.y + l.h > y && oy + l.y < y + h) drawLine(u, l, ox, oy, view, null, COMPOSE);
        if (tf.focused && tf.caretVisible(u.f.now == 0 ? System.currentTimeMillis() : u.f.now) && cline != null) {
            double cx = RichText.caretX(u, lines, tf.caret, COMPOSE);
            u.rr(ox + cx, oy + cline.y + cline.h * 0.16, 2, cline.h * 0.68, 1, c(lighten(a.c1())));
        }
        u.g.setClip(oldClip);
        u.hit(id, x, y, w, h, r);
    }

    /** Auswahl „Chat verlinken“: alle Ordner und Chats. */
    static void linkPicker(Ui u, Model m) {
        if (!m.linkOpen) return;
        double vw = u.f.vw, vh = u.f.vh;
        Theme.Accent a = Theme.accent();
        u.rr(0, 0, vw, vh, 0, c(0x000000, 0.45f));
        u.hit("nb:lnk:backdrop", 0, 0, vw, vh, 0);
        u.f.occlude(0, 0, vw, vh);
        double w = 420, h = Math.min(560, vh - 80), x = vw / 2 - w / 2, y = vh / 2 - h / 2;
        u.shadow(x, y + 8, w, h, 20, 0.6f, 0x000000);
        u.rr(x, y, w, h, 20, c(0x10151d, 0.99f));
        u.strokeRr(x, y, w, h, 20, c(0xffffff, 0.12f));
        u.hit("passive:nb:lnk:panel", x, y, w, h, 20);
        u.text("Link a chat", x + 24, y + 20, Fonts.display(20), c(TEXT_BRIGHT));
        u.text("Click a chat to insert a link to it", x + 24, y + 48, Fonts.inter(Fonts.REGULAR, 12.5f), c(MUTED));
        double top = y + 76, bottom = y + h - 70, rowH = 32;
        double contentH = m.linkItems.size() * rowH;
        m.linkScroll = Math.max(0, Math.min(Math.max(0, contentH - (bottom - top)), u.scrollFor("nblnk", m.linkScroll)));
        Shape old = u.g.getClip();
        Rectangle2D view = new Rectangle2D.Double(x, top, w, bottom - top);
        u.g.clip(view);
        double ry = top - m.linkScroll;
        for (int i = 0; i < m.linkItems.size(); i++) {
            String[] it = m.linkItems.get(i); // {label, depth, folder?, color, sub}
            if (ry + rowH > top && ry < bottom) {
                int depth = Integer.parseInt(it[1]);
                boolean folder = it[2].equals("1");
                double ix = x + 22 + depth * 18;
                int col = Integer.parseInt(it[3], 16);
                if (folder) {
                    u.drawIcon("folder", ix, ry + 8, 15, c(col), 1.9f);
                    u.textMid(u.fit(it[0], Fonts.inter(Fonts.SEMIBOLD, 13), x + w - ix - 60), ix + 24, ry + rowH / 2, Fonts.inter(Fonts.SEMIBOLD, 13), c(SOFT));
                } else {
                    String id = "nb:lnk:" + i;
                    float p = u.hp(id);
                    if (p > 0) u.rr(x + 12, ry + 1, w - 24, rowH - 2, 9, c(a.c1(), 0.14f * p));
                    u.drawIcon("message", ix, ry + 9, 14, c(p > 0 ? lighten(a.c1()) : MUTED), 1.9f);
                    u.textMid(u.fit(it[0], Fonts.inter(Fonts.MEDIUM, 13), x + w - ix - 60), ix + 24, ry + rowH / 2, Fonts.inter(Fonts.MEDIUM, 13), c(p > 0 ? TEXT_BRIGHT : SOFT));
                    double vy0 = Math.max(ry, top), vy1 = Math.min(ry + rowH, bottom);
                    if (vy1 > vy0) u.hit(id, x + 12, vy0, w - 24, vy1 - vy0, 9);
                }
            }
            ry += rowH;
        }
        u.g.setClip(old);
        if (contentH > bottom - top) u.scrollbar("nblnk", x + w - 14, top, bottom - top, contentH, m.linkScroll, contentH - (bottom - top), 3, false);
        u.button("nb:lnk:cancel", x + w - 24 - 120, y + h - 58, 120, 40, "Cancel", Ui.Style.SECONDARY, null);
    }

    // ---------- Tabellen

    private static final Font CELL = Fonts.inter(Fonts.REGULAR, 13.5f), CELL_HEAD = Fonts.inter(Fonts.SEMIBOLD, 13.5f);

    /** Lage der gerade bearbeiteten Zelle (für Vorschläge darunter). */
    static double[] cellAnchor;

    private static int cols(Msg g) {
        int n = 1;
        for (List<String> r : g.table) n = Math.max(n, r.size());
        return n;
    }

    private static double cellW(Msg g, double tw) {
        int n = cols(g);
        return Math.max(60, Math.min(240, (tw - 30) / n));
    }

    /** Breite der Spalte c (eigene Breite oder gleichmäßig verteilt). */
    private static double colWidth(Msg g, double tw, int c) {
        if (g.colW != null && c < g.colW.size() && g.colW.get(c) > 0) return Math.max(50, Math.min(900, g.colW.get(c)));
        return cellW(g, tw);
    }

    private static String cell(Msg g, int r, int c) {
        List<String> row = g.table.get(r);
        return c < row.size() ? row.get(c) : "";
    }

    private static double rowH(Ui u, Msg g, int r, double tw) {
        double h = 32;
        if (g.rowH != null && r < g.rowH.size()) h = Math.max(h, Math.min(600, g.rowH.get(r)));
        for (int c = 0; c < cols(g); c++) {
            String t = cell(g, r, c);
            if (t.isEmpty()) continue;
            h = Math.max(h, RichText.height(RichText.layout(u, t, r == 0 ? CELL_HEAD : CELL, colWidth(g, tw, c) - 18, resolver)) + 10);
        }
        return h;
    }

    private static double tableHeight(Ui u, Msg g, double tw) {
        double h = 0;
        for (int r = 0; r < g.table.size(); r++) h += rowH(u, g, r, tw);
        return h;
    }

    /** Zuletzt gezeichnete Spaltenbreiten / Zeilenhöhen je Tabelle (zum Ziehen der Ränder). */
    public static final java.util.Map<String, double[]> LAST_COLS = new java.util.HashMap<>(), LAST_ROWS = new java.util.HashMap<>();
    /** Gerade gezogener Rand ("col:3" / "row:1") der Tabelle mit dieser id. */
    public static String resizing;

    private static double table(Ui u, Msg g, double tx, double ty, double tw, Rectangle2D view, boolean hov) {
        Theme.Accent a = Theme.accent();
        int nc = cols(g);
        double[] cws = new double[nc], xs = new double[nc + 1];
        for (int c = 0; c < nc; c++) {
            cws[c] = colWidth(g, tw, c);
            xs[c + 1] = xs[c] + cws[c];
        }
        double w = xs[nc], h = tableHeight(u, g, tw);
        double[] rhs = new double[g.table.size()];
        for (int r = 0; r < rhs.length; r++) rhs[r] = rowH(u, g, r, tw);
        LAST_COLS.put(g.id, cws);
        LAST_ROWS.put(g.id, rhs);
        u.rr(tx, ty, w, h, 10, c(0xffffff, 0.025f));
        double ry = ty;
        for (int r = 0; r < g.table.size(); r++) {
            double rh = rhs[r];
            if (r == 0) {
                Shape o = u.g.getClip();
                u.g.clip(new java.awt.geom.RoundRectangle2D.Double(tx, ty, w, h, 20, 20));
                u.rr(tx, ry, w, rh, 0, c(a.c1(), 0.10f));
                u.g.setClip(o);
            }
            if (r > 0) u.rr(tx, ry, w, 1, 0, c(0xffffff, 0.08f));
            for (int c = 0; c < nc; c++) {
                double cx = tx + xs[c], cw = cws[c];
                if (c > 0 && r == 0) u.rr(cx, ty, 1, h, 0, c(0xffffff, 0.08f));
                String id = "nb:cell:" + g.id + ":" + r + ":" + c;
                boolean editing = r == g.editR && c == g.editC && g.cellTf != null;
                if (editing) {
                    u.textField("f:cell", cx + 3, ry + 3, cw - 6, rh - 6, g.cellTf, r == 0 ? CELL_HEAD : CELL, null, 0, 8);
                    cellAnchor = new double[]{cx + 3, ry + rh};
                    continue;
                }
                float p = u.hp(id);
                if (p > 0) u.rr(cx + 1, ry + 1, cw - 2, rh - 2, 6, c(0xffffff, 0.05f * p));
                clip(u, id, cx, ry, cw, rh, 4, view);
                String t = cell(g, r, c);
                if (!t.isEmpty()) {
                    Font f = r == 0 ? CELL_HEAD : CELL;
                    Shape o = u.g.getClip();
                    Rectangle2D cv = new Rectangle2D.Double(cx + 4, Math.max(ry, view.getY()), cw - 8, Math.max(0, Math.min(ry + rh, view.getMaxY()) - Math.max(ry, view.getY())));
                    u.g.clip(cv);
                    for (RichText.Line l : RichText.layout(u, t, f, cw - 18, resolver)) drawLine(u, l, cx + 9, ry + 5, cv, "cell~" + g.id + "~" + r + "~" + c, f);
                    u.g.setClip(o);
                }
            }
            ry += rh;
        }
        u.strokeRr(tx, ty, w, h, 10, c(0xffffff, 0.12f));
        // Ränder zum Ziehen (Spaltenbreite / Zeilenhöhe)
        Theme.Accent ra = Theme.accent();
        for (int c = 0; c < nc; c++) {
            String id = "passive:nb:tcol:" + g.id + ":" + c;
            boolean on = u.hp(id) > 0.3f || (g.id + "|col:" + c).equals(resizing);
            double bx = tx + xs[c + 1];
            if (on) u.rr(bx - 1.5, ty, 3, h, 1.5, c(lighten(ra.c1()), 0.9f));
            clip(u, id, bx - 4, ty, 8, h, 0, view);
        }
        double by = ty;
        for (int r = 0; r < rhs.length; r++) {
            by += rhs[r];
            String id = "passive:nb:trow:" + g.id + ":" + r;
            boolean on = u.hp(id) > 0.3f || (g.id + "|row:" + r).equals(resizing);
            if (on) u.rr(tx, by - 1.5, w, 3, 1.5, c(lighten(ra.c1()), 0.9f));
            clip(u, id, tx, by - 3.5, w, 7, 0, view);
        }
        // + Spalte / + Zeile beim Drüberfahren
        if (hov || g.editR >= 0) {
            String ic = "nb:tadd:col:" + g.id, ir = "nb:tadd:row:" + g.id;
            float pc = u.hp(ic), pr = u.hp(ir);
            if (tx + w + 30 < tx + tw + 40) {
                u.rr(tx + w + 6, ty, 22, h, 7, c(a.c1(), 0.10f + 0.14f * pc));
                u.drawIcon("plus", tx + w + 10, ty + h / 2 - 7, 14, c(lighten(a.c1()), 0.6f + 0.4f * pc), 2.2f);
                clip(u, ic, tx + w + 6, ty, 22, h, 7, view);
            }
            u.rr(tx, ty + h + 4, w, 18, 7, c(a.c1(), 0.10f + 0.14f * pr));
            u.drawIcon("plus", tx + w / 2 - 7, ty + h + 6, 14, c(lighten(a.c1()), 0.6f + 0.4f * pr), 2.2f);
            clip(u, ir, tx, ty + h + 4, w, 18, 7, view);
        }
        return ty + h + 24;
    }

    private static double msgHeight(Ui u, Msg g, double w) {
        if (g.heading) return 46;
        double h = 10 + 20 + (g.body.isEmpty() ? 0 : RichText.height(RichText.layout(u, g.body, BODY, w, resolver)) + 1);
        if (g.table != null && !g.table.isEmpty()) h += tableHeight(u, g, w) + 8 + 24;
        if (g.pos != null || !g.tags.isEmpty()) h += 34;
        if (g.shot != null || g.sketch != null) h += 8 + 135;
        return h + 12;
    }

    private static void messages(Ui u, Model m, double x0, double x1, double top, double bottom, double viewH) {
        double tx = x0 + 70, tw = x1 - x0 - 70 - 28;
        double contentH = 10;
        double[] hs = new double[m.msgs.size()];
        for (int i = 0; i < m.msgs.size(); i++) contentH += hs[i] = msgHeight(u, m.msgs.get(i), tw);
        m.maxScroll = Math.max(0, contentH - viewH);
        // zu Kapitel/Pin springen
        if (m.scrollTo != null) {
            double acc = 10;
            for (int i = 0; i < m.msgs.size(); i++) {
                if (m.msgs.get(i).id.equals(m.scrollTo)) {
                    m.scroll = Math.max(0, Math.min(m.maxScroll, m.maxScroll - (acc - 10)));
                    break;
                }
                acc += hs[i];
            }
            m.scrollTo = null;
        }
        m.scroll = Math.max(0, Math.min(m.maxScroll, u.scrollFor("notes", m.scroll))); // 0 = ganz unten
        double y = (contentH <= viewH ? top : top - (m.maxScroll - m.scroll));
        Shape old = u.g.getClip();
        Rectangle2D view = new Rectangle2D.Double(x0, top, x1 - x0, viewH);
        u.g.clip(view);
        if (m.msgs.isEmpty()) {
            String t = "No notes yet – write the first one below.";
            Font f = Fonts.inter(Fonts.REGULAR, 13.5f);
            u.text(t, (x0 + x1) / 2 - u.width(t, f) / 2, top + 40, f, c(MUTED));
        }
        y += 10;
        for (int i = 0; i < m.msgs.size(); i++) {
            Msg g = m.msgs.get(i);
            if (y + hs[i] > top && y < bottom) {
                if (g.selected) {
                    Theme.Accent ac = Theme.accent();
                    u.rr(x0 + 14, y, x1 - x0 - 28, hs[i] - (g.heading ? 4 : 6), 12, c(ac.c1(), 0.13f));
                    u.rr(x0 + 14, y + 6, 3, hs[i] - (g.heading ? 16 : 18), 1.5, c(lighten(ac.c1()), 0.9f));
                }
                msg(u, g, x0, x1, y, hs[i], tw, view);
                if (m.flash > 0 && g.id.equals(m.flashId)) {
                    Theme.Accent ac = Theme.accent();
                    double fx = x0 + 14, fw = x1 - x0 - 28, fh = hs[i] - (g.heading ? 4 : 6);
                    u.rr(fx, y, fw, fh, 12, c(ac.c1(), 0.22f * m.flash));
                    u.g.setStroke(new java.awt.BasicStroke(2f));
                    u.strokeRr(fx, y, fw, fh, 12, c(lighten(ac.c1()), 0.9f * m.flash));
                }
            }
            y += hs[i];
        }
        u.g.setClip(old);
        if (m.maxScroll > 0) u.scrollbar("notes", x1 - 8, top + 4, viewH - 8, contentH, m.scroll, m.maxScroll, 4, true);
    }

    private static boolean hovered(Ui u, String id) {
        String h = u.f.hover;
        return h != null && h.endsWith(":" + id);
    }

    private static void msg(Ui u, Msg g, double x0, double x1, double y, double h, double tw, Rectangle2D view) {
        Theme.Accent a = Theme.accent();
        boolean hov = hovered(u, g.id);
        double rx = x0 + 14, rw = x1 - x0 - 28;
        if (g.heading) {
            u.text(u.fit(g.body, Fonts.display(21), rw - 120), rx + 12, y + 10, Fonts.display(21), c(TEXT_BRIGHT));
            clip(u, "passive:nb:msg:" + g.id, rx, y, rw, h - 4, 12, view);
            if (hov || g.confirmDelete) actions(u, g, x1 - 28, y + 8, view);
            return;
        }
        if (hov || g.pinned) u.rr(rx, y, rw, h - 6, 12, c(0xffffff, hov ? 0.04f : 0.025f));
        clip(u, "passive:nb:msg:" + g.id, rx, y, rw, h - 6, 12, view);
        u.avatar(rx + 12, y + 10, 34, g.author, 0xf59e0b, 0xef4444);
        double tx = x0 + 70, ty = y + 9;
        Font nf = Fonts.inter(Fonts.BOLD, 13.5f);
        double nw = u.text(g.author, tx, ty, nf, c(TEXT_BRIGHT));
        u.text(g.time, tx + nw + 8, ty + 2, Fonts.inter(Fonts.REGULAR, 11.5f), c(DIM));
        if (g.pinned && !hov) {
            Font pf = Fonts.inter(Fonts.MEDIUM, 11);
            double pw = u.width("Pinned", pf);
            u.text("Pinned", x1 - 28 - pw, ty + 2, pf, c(0xfcd34d));
            u.drawIcon("pin-note", x1 - 28 - pw - 16, ty + 2, 12, c(0xfcd34d), 2.2f);
        }
        ty += 22;
        if (!g.body.isEmpty()) ty = body(u, g, tx, ty, tw, view);
        if (g.table != null && !g.table.isEmpty()) ty = table(u, g, tx, ty + 6, tw, view, hov) + 2;
        if (g.pos != null || !g.tags.isEmpty()) {
            ty += 6;
            double cx = tx;
            Font cf = Fonts.inter(Fonts.SEMIBOLD, 12);
            if (g.pos != null) {
                String sub = g.posSub == null ? "" : g.posSub;
                Font sf = Fonts.inter(Fonts.MEDIUM, 12);
                double cw = 30 + u.width(g.pos, cf) + (sub.isEmpty() ? 0 : 8 + u.width(sub, sf)) + 10;
                String id = "nb:coords:" + g.id;
                float p = u.hp(id);
                u.rr(cx, ty, cw, 26, 8, c(0x22c55e, 0.12f + 0.08f * p));
                u.strokeRr(cx, ty, cw, 26, 8, c(0x4ade80, 0.3f + 0.2f * p));
                u.drawIcon("pin", cx + 9, ty + 6, 13, c(0x86efac), 2f);
                double w1 = u.text(g.pos, cx + 27, ty + 6, cf, c(0x86efac));
                if (!sub.isEmpty()) u.text(sub, cx + 27 + w1 + 8, ty + 6, sf, c(0x4ade80, 0.75f));
                clip(u, id, cx, ty, cw, 26, 8, view);
                cx += cw + 6;
            }
            for (String tag : g.tags) {
                String t = "#" + tag, id = "nb:tag:" + tag + ":" + g.id;
                double cw = u.width(t, cf) + 20;
                float p = u.hp(id);
                u.rr(cx, ty, cw, 26, 8, c(0xffffff, 0.06f + 0.06f * p));
                u.text(t, cx + 10, ty + 6, cf, c(SOFT));
                clip(u, id, cx, ty, cw, 26, 8, view);
                cx += cw + 6;
            }
            ty += 28;
        }
        if (g.shot != null || g.sketch != null) {
            ty += 8;
            double sw = 240, sh = 135;
            boolean sk = g.shot == null;
            String id = (sk ? "nb:sketch:" : "nb:shot:") + g.id;
            float p = u.hp(id);
            Shape o2 = u.g.getClip();
            u.g.clip(new java.awt.geom.RoundRectangle2D.Double(tx, ty, sw, sh, 24, 24));
            if (g.thumb != null) {
                double s = Math.max(sw / g.thumb.getWidth(), sh / g.thumb.getHeight());
                double iw = g.thumb.getWidth() * s, ih = g.thumb.getHeight() * s;
                u.g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                u.g.drawImage(g.thumb, (int) Math.round(tx + (sw - iw) / 2), (int) Math.round(ty + (sh - ih) / 2), (int) Math.round(iw), (int) Math.round(ih), null);
            } else u.rr(tx, ty, sw, sh, 0, c(0x161c27));
            u.g.setClip(o2);
            u.strokeRr(tx, ty, sw, sh, 12, c(0xffffff, 0.10f + 0.3f * p));
            final double sx0 = tx, sy0 = ty;
            Palette.raw(() -> {
                String lab = sk ? "SKETCH" : "SCREENSHOT";
                Font lf = Fonts.inter(Fonts.BOLD, 10.5f);
                u.rr(sx0 + 8, sy0 + 8, u.width(lab, lf) + 14, 20, 6, c(0x000000, 0.55f));
                u.text(lab, sx0 + 15, sy0 + 11, lf, c(0xe6edf3));
            });
            clip(u, id, tx, ty, sw, sh, 12, view);
        }
        if (hov || g.confirmDelete) actions(u, g, x1 - 28, y + 6, view);
    }

    /** Knöpfe beim Drüberfahren, rechts oben in der Nachricht (x = rechte Kante). */
    private static void actions(Ui u, Msg g, double right, double y, Rectangle2D view) {
        List<String[]> b = new ArrayList<>();
        if (!g.heading) b.add(new String[]{"nb:pin:" + g.id, "pin-note", g.pinned ? "Unpin" : "Pin"});
        b.add(new String[]{"nb:edit:" + g.id, "pencil", "Edit"});
        if (g.pos != null) b.add(new String[]{"nb:coords:" + g.id, "copy", "Copy coordinates"});
        b.add(new String[]{"nb:del:" + g.id, "trash", g.confirmDelete ? "Delete?" : "Delete"});
        double bw = 30, x = right - bw * b.size() - 4 * (b.size() - 1) - 6;
        if (g.confirmDelete) x -= 54;
        u.rr(x - 4, y - 4, right - x + 8, bw + 8, 10, c(0x151b24, 0.96f));
        u.strokeRr(x - 4, y - 4, right - x + 8, bw + 8, 10, c(0xffffff, 0.10f));
        for (String[] s : b) {
            boolean del = s[0].startsWith("nb:del:");
            double w = del && g.confirmDelete ? bw + 54 : bw;
            float p = u.hp(s[0]);
            u.rr(x, y, w, bw, 8, del && (g.confirmDelete || p > 0) ? c(BAD, 0.2f + 0.1f * p) : c(0xffffff, 0.08f * p));
            u.drawIcon(s[1], x + 8, y + 8, 14, c(del && (g.confirmDelete || p > 0) ? 0xfecaca : p > 0 ? TEXT_BRIGHT : SOFT), 2f);
            if (del && g.confirmDelete) u.text("Delete?", x + 28, y + 8, Fonts.inter(Fonts.SEMIBOLD, 12), c(0xfecaca));
            clip(u, s[0], x, y, w, bw, 8, view);
            x += w + 4;
        }
    }

    private static void clip(Ui u, String id, double x, double y, double w, double h, double r, Rectangle2D view) {
        double y0 = Math.max(y, view.getY()), y1 = Math.min(y + h, view.getY() + view.getHeight());
        if (y1 > y0) u.hit(id, x, y0, w, y1 - y0, r);
    }

    // ---------- Eingabe

    private static final Font COMPOSE = Fonts.inter(Fonts.REGULAR, 14);
    private static final double COMPOSE_LH = 20;

    private static double chipW(Ui u, String text, Font f) {
        return 26 + u.width(text, f) + 22;
    }

    /** x, an dem das Eingabefeld beginnt (nach den Anhang-Chips). */
    private static double composeX(Ui u, Model m, double x0) {
        double cx = x0 + 16 + 48;
        Font cf = Fonts.inter(Fonts.SEMIBOLD, 12);
        if (m.heading) cx += chipW(u, "Heading", cf) + 6;
        if (m.attachPos && m.posText != null) cx += chipW(u, m.posText, cf) + 6;
        if (m.attachShot != null) cx += chipW(u, m.attachShot, cf) + 6;
        return cx;
    }

    /** Höhe des (mehrzeiligen) Eingabefelds: wächst bis 8 Zeilen, danach scrollt es. */
    private static List<RichText.Line> composeLines(Ui u, Model m, double x0, double x1) {
        double cx = composeX(u, m, x0), sx = x1 - 16 - 40;
        double innerW = sx - 8 - cx - 14 - 14;
        return RichText.layout(u, m.compose.text, COMPOSE, innerW, resolver, m.compose.focused ? m.compose.caret : -1);
    }

    private static double composeFieldH(Ui u, Model m, double x0, double x1) {
        double ch = RichText.height(composeLines(u, m, x0, x1));
        return ch <= 23 ? 40 : Math.min(8 * 22, ch) + 18;
    }

    private static void composer(Ui u, Model m, double x0, double x1, double vh) {
        Theme.Accent a = Theme.accent();
        double fieldH = composeFieldH(u, m, x0, x1);
        double x = x0 + 16, w = x1 - x0 - 32, h = 46, y = vh - 14 - h;
        u.f.occlude(x0, y + 46 - fieldH - 6, x1 - x0, fieldH + 20);
        // +
        float pp = Math.max(u.hp("nb:attach"), m.attachOpen ? 1f : 0f);
        u.rr(x + 6, y + 6, 34, 34, 10, c(a.c1(), 0.12f + 0.12f * pp));
        u.drawIcon(m.attachOpen ? "close" : "plus", x + 15, y + 15, 16, c(lighten(a.c1())), 2.2f);
        u.hit("nb:attach", x + 6, y + 6, 34, 34, 10);
        double cx = x + 48;
        Font cf = Fonts.inter(Fonts.SEMIBOLD, 12);
        if (m.heading) cx = chip(u, "nb:noheading", cx, y + 11, "Heading", "heading", 0xa78bfa, cf) + 6;
        if (m.attachPos && m.posText != null) cx = chip(u, "nb:nopos", cx, y + 11, m.posText, "pin", 0x4ade80, cf) + 6;
        if (m.attachShot != null) cx = chip(u, "nb:noshot", cx, y + 11, m.attachShot, "image", 0x7dd3fc, cf) + 6;
        // Senden
        double sx = x + w - 40;
        float sp = u.hp("nb:send");
        boolean can = !m.compose.text.isBlank() || m.attachShot != null;
        u.rr(sx, y + 6, 34, 34, 10, can ? Ui.lg(sx, y, sx + 34, y + 34, a.c1(), a.c2()) : c(0xffffff, 0.06f + 0.04f * sp));
        u.drawIcon("send", sx + 9, y + 15, 16, c(can ? a.onAccent() : DIM), 2f);
        u.hit("nb:send", sx, y + 6, 34, 34, 10);
        richArea(u, "f:compose", cx, y + 43 - fieldH, sx - 8 - cx, fieldH, m.compose, 14, composeLines(u, m, x0, x1));
        if (m.attachOpen) attachMenu(u, m, x, y);
        if (m.tablePick) tablePicker(u, m, x, y);
        if (m.coordOpen) coordPicker(u, m, x, y);
        if (!m.acItems.isEmpty() && !m.acInCell) autocomplete(u, m, cx, y + 43 - fieldH, false);
    }

    private static void autocomplete(Ui u, Model m, double x, double fieldTop, boolean below) {
        Theme.Accent a = Theme.accent();
        double rowH = 34, w = 340, h = 30 + m.acItems.size() * rowH + 6, y = below ? fieldTop + 6 : fieldTop - 8 - h;
        if (below && y + h > u.f.vh - 10) y = Math.max(10, u.f.vh - 10 - h);
        u.shadow(x, y + 6, w, h, 14, 0.5f, 0x000000);
        u.rr(x, y, w, h, 14, c(0x151b24, 0.98f));
        u.strokeRr(x, y, w, h, 14, c(0xffffff, 0.12f));
        u.f.occlude(x, y, w, h);
        u.hit("passive:nb:acpanel", x, y, w, h, 14);
        u.text("ITEMS & MOBS", x + 16, y + 11, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
        u.textRight("Tab ↹", x + w - 16, y + 11, Fonts.inter(Fonts.MEDIUM, 10.5f), c(DIM));
        double ry = y + 28;
        for (int i = 0; i < m.acItems.size(); i++) {
            String[] it = m.acItems.get(i);
            String id = "nb:ac:" + i;
            float p = u.hp(id);
            boolean on = i == m.acIndex;
            if (on) u.rr(x + 6, ry, w - 12, rowH - 2, 9, c(a.c1(), 0.16f));
            else if (p > 0) u.rr(x + 6, ry, w - 12, rowH - 2, 9, c(0xffffff, 0.05f * p));
            if (it[0] != null) u.f.item(it[0], x + 14, ry + 8, 18, null);
            else u.drawIcon("box", x + 16, ry + 10, 14, c(MUTED), 2f);
            Font nf = Fonts.inter(Fonts.SEMIBOLD, 13);
            double nw = u.textMid(u.fit(it[1], nf, w - 150), x + 42, ry + rowH / 2 - 1, nf, c(on ? TEXT_BRIGHT : SOFT));
            u.textMid(u.fit(it[2], Fonts.inter(Fonts.REGULAR, 11), w - 70 - nw), x + 42 + nw + 8, ry + rowH / 2 - 1, Fonts.inter(Fonts.REGULAR, 11), c(DIM));
            u.hit(id, x + 6, ry, w - 12, rowH - 2, 9);
            ry += rowH;
        }
    }

    private static double chip(Ui u, String id, double x, double y, String text, String icon, int col, Font f) {
        double w = 26 + u.width(text, f) + 22;
        float p = u.hp(id);
        u.rr(x, y, w, 24, 8, c(col, 0.12f));
        u.strokeRr(x, y, w, 24, 8, c(col, 0.3f));
        u.drawIcon(icon, x + 8, y + 6, 12, c(lighten(col)), 2f);
        u.text(text, x + 25, y + 5, f, c(lighten(col)));
        u.drawIcon("close", x + w - 17, y + 7, 10, c(lighten(col), 0.6f + 0.4f * p), 2.4f);
        u.hit(id, x, y, w, 24, 8);
        return x + w;
    }

    private static void attachMenu(Ui u, Model m, double x, double cy) {
        List<String[]> items = new ArrayList<>(); // id, label, sub, icon, color
        if (m.inWorld) items.add(new String[]{"nb:att:pos", m.attachPos ? "Remove coordinates" : "Attach coordinates", m.hereLabel, "pin", "4ade80"});
        items.add(new String[]{"nb:att:coords", "Coordinates…", "any place, right where your cursor is", "pin", "4ade80"});
        items.add(new String[]{"nb:att:shot", "Screenshots…", m.attachShot != null ? m.attachShot + " attached" : "pick one or more", "image", "7dd3fc"});
        items.add(new String[]{"nb:att:sketch", "Sketch…", "draw something or pick a sketch", "pencil", "f472b6"});
        items.add(new String[]{"nb:att:link", "Link a chat…", "pick a folder and chat", "message", "7dd3fc"});
        items.add(new String[]{"nb:att:table", "Table…", "choose rows and columns", "grid", "fbbf24"});
        items.add(new String[]{"nb:att:heading", m.heading ? "Normal note" : "Heading (new chapter)", "or start with “# ”", "heading", "a78bfa"});
        double w = 290, h = 34 + items.size() * 48, y = cy - h - 10;
        u.shadow(x, y + 6, w, h, 16, 0.5f, 0x000000);
        u.rr(x, y, w, h, 16, c(0x151b24, 0.98f));
        u.strokeRr(x, y, w, h, 16, c(0xffffff, 0.12f));
        u.hit("passive:nb:attachpanel", x, y, w, h, 16);
        u.f.occlude(x, y, w, h);
        u.text("ATTACH", x + 18, y + 12, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
        double iy = y + 32;
        for (String[] it : items) {
            int col = Integer.parseInt(it[4], 16);
            float p = u.hp(it[0]);
            if (p > 0) u.rr(x + 8, iy, w - 16, 44, 10, c(0xffffff, 0.06f * p));
            u.rr(x + 16, iy + 7, 30, 30, 9, c(col, 0.18f));
            u.drawIcon(it[3], x + 23, iy + 14, 16, c(lighten(col)), 2f);
            u.text(it[1], x + 58, iy + 6, Fonts.inter(Fonts.SEMIBOLD, 13.5f), c(TEXT_BRIGHT));
            if (it[2] != null) u.text(u.fit(it[2], Fonts.inter(Fonts.REGULAR, 11.5f), w - 80), x + 58, iy + 24, Fonts.inter(Fonts.REGULAR, 11.5f), c(MUTED));
            u.hit(it[0], x + 8, iy, w - 16, 44, 10);
            iy += 48;
        }
    }

    /** Koordinaten einfügen: x, y, z und Dimension eintippen – landet als Chip an der Cursor-Stelle. */
    private static void coordPicker(Ui u, Model m, double x, double cy) {
        Theme.Accent a = Theme.accent();
        double w = 360, h = 222, y = cy - h - 10;
        u.shadow(x, y + 6, w, h, 16, 0.5f, 0x000000);
        u.rr(x, y, w, h, 16, c(0x151b24, 0.98f));
        u.strokeRr(x, y, w, h, 16, c(0xffffff, 0.12f));
        u.hit("passive:nb:coordpanel", x, y, w, h, 16);
        u.f.occlude(x, y, w, h);
        u.text("COORDINATES", x + 18, y + 14, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
        if (m.inWorld) {
            Font hf = Fonts.inter(Fonts.SEMIBOLD, 11.5f);
            String t = "Use my position";
            double tw = u.width(t, hf);
            float hp = u.hp("nb:cp:here");
            u.drawIcon("pin", x + w - 18 - tw - 16, y + 13, 12, c(lighten(a.c1()), 0.7f + 0.3f * hp), 2f);
            u.text(t, x + w - 18 - tw, y + 13, hf, c(lighten(a.c1()), 0.7f + 0.3f * hp));
            u.hit("nb:cp:here", x + w - 18 - tw - 22, y + 6, tw + 26, 26, 8);
        }
        double fx = x + 18, fw = (w - 36 - 16) / 3, fy = y + 40;
        String[] lbl = {"X", "Y", "Z"};
        TextField[] tf = {m.coordX, m.coordY, m.coordZ};
        for (int i = 0; i < 3; i++) {
            double bx = fx + i * (fw + 8);
            u.textField("f:cp" + lbl[i].toLowerCase(), bx, fy, fw, 40, tf[i], Fonts.inter(Fonts.MEDIUM, 14), null, 0, 34);
            u.text(lbl[i], bx + 13, fy + 11, Fonts.inter(Fonts.BOLD, 13), c(DIM));
        }
        // Dimension
        String[][] dims = {{"overworld", "Overworld", "4ade80"}, {"nether", "Nether", "f87171"}, {"end", "The End", "c084fc"}};
        double dy = fy + 54, dw = (w - 36 - 16) / 3;
        for (int i = 0; i < 3; i++) {
            String id = "nb:cp:dim:" + dims[i][0];
            boolean on = dims[i][0].equals(m.coordDim);
            int col = Integer.parseInt(dims[i][2], 16);
            float hp = u.hp(id);
            double bx = fx + i * (dw + 8);
            u.rr(bx, dy, dw, 34, 10, c(on ? col : 0xffffff, on ? 0.16f : 0.04f + 0.05f * hp));
            u.strokeRr(bx, dy, dw, 34, 10, on ? c(col, 0.55f) : c(0xffffff, 0.08f));
            Font df = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
            u.textMid(dims[i][1], bx + dw / 2 - u.width(dims[i][1], df) / 2, dy + 17, df, c(on ? lighten(col) : SOFT));
            u.hit(id, bx, dy, dw, 34, 10);
        }
        // Knöpfe
        double by = y + h - 18 - 38;
        if (m.coordError != null) u.text(u.fit(m.coordError, Fonts.inter(Fonts.REGULAR, 11.5f), w - 36 - 200), fx, by + 12, Fonts.inter(Fonts.REGULAR, 11.5f), c(Theme.BAD));
        u.button("nb:cp:insert", x + w - 18 - 100, by, 100, 38, "Insert", Ui.Style.PRIMARY, null);
        u.button("nb:cp:cancel", x + w - 18 - 100 - 8 - 90, by, 90, 38, "Cancel", Ui.Style.SECONDARY, null);
    }

    /** Tabellengröße wählen (wie in Word): Raster, Maus bestimmt Zeilen × Spalten. */
    private static void tablePicker(Ui u, Model m, double x, double cy) {
        int maxR = 8, maxC = 8;
        double cell = 22, gap = 4, pad = 16;
        double w = pad * 2 + maxC * cell + (maxC - 1) * gap, h = 40 + maxR * cell + (maxR - 1) * gap + pad + 6, y = cy - h - 10;
        int hr = 0, hc = 0;
        String hov = u.f.hover;
        if (hov != null && hov.startsWith("nb:tsize:")) {
            String[] p = hov.substring(9).split(":");
            hr = Integer.parseInt(p[0]);
            hc = Integer.parseInt(p[1]);
        }
        Theme.Accent a = Theme.accent();
        u.shadow(x, y + 6, w, h, 16, 0.5f, 0x000000);
        u.rr(x, y, w, h, 16, c(0x151b24, 0.98f));
        u.strokeRr(x, y, w, h, 16, c(0xffffff, 0.12f));
        u.hit("passive:nb:tablepanel", x, y, w, h, 16);
        u.f.occlude(x, y, w, h);
        u.text("TABLE", x + 18, y + 12, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
        u.textRight(hr > 0 ? hr + " × " + hc : "rows × columns", x + w - 18, y + 12, Fonts.inter(Fonts.SEMIBOLD, 11.5f), c(hr > 0 ? lighten(a.c1()) : MUTED));
        for (int r = 1; r <= maxR; r++)
            for (int c = 1; c <= maxC; c++) {
                double cx = x + pad + (c - 1) * (cell + gap), cyy = y + 36 + (r - 1) * (cell + gap);
                boolean on = r <= hr && c <= hc;
                u.rr(cx, cyy, cell, cell, 5, on ? c(a.c1(), 0.45f) : c(0xffffff, 0.06f));
                u.strokeRr(cx, cyy, cell, cell, 5, on ? c(lighten(a.c1()), 0.8f) : c(0xffffff, 0.10f));
                u.hit("nb:tsize:" + r + ":" + c, cx - gap / 2, cyy - gap / 2, cell + gap, cell + gap, 0);
                u.hoverExtent("nb:tsize:" + r + ":" + c, x, y, w, h); // Hovern färbt die ganze Auswahl um
            }
    }

    // ---------- Suchergebnisse

    private static void results(Ui u, Model m, double x0, double x1) {
        double top = 74, y = top;
        Font wf = Fonts.inter(Fonts.MEDIUM, 11.5f);
        if (m.results.isEmpty()) {
            String t = "Nothing found. Search looks at text, #tags and coordinates.";
            Font f = Fonts.inter(Fonts.REGULAR, 13.5f);
            u.text(t, (x0 + x1) / 2 - u.width(t, f) / 2, top + 40, f, c(MUTED));
            return;
        }
        double w = x1 - x0 - 40;
        for (Result r : m.results) {
            if (y > u.f.vh - 20) break;
            String id = "nb:result:" + r.id;
            float p = u.hp(id);
            double h = r.pos != null ? 74 : 54;
            u.rr(x0 + 20, y, w, h, 12, c(0xffffff, 0.03f + 0.04f * p));
            u.text(u.fit(r.where, wf, w - 30), x0 + 34, y + 9, wf, c(lighten(Theme.accent().c1())));
            u.text(u.fit(r.body, BODY, w - 30), x0 + 34, y + 27, BODY, c(TEXT));
            if (r.pos != null) u.text(r.pos, x0 + 34, y + 49, Fonts.inter(Fonts.SEMIBOLD, 12), c(0x86efac));
            u.hit(id, x0 + 20, y, w, h, 12);
            y += h + 8;
        }
    }

    // ------------------------------------------------------------------ Rechte Leiste

    static void right(Ui u, Model m) {
        if (!NotesView.infoOpen) return;
        double vw = u.f.vw, vh = u.f.vh, w = NotesView.infoW, x = vw - w;
        u.rr(x, 0, w, vh, 0, c(0x0a0d13, 0.92f));
        u.rr(x, 0, 1, vh, 0, c(0xffffff, 0.07f));
        u.textField("f:nsearch", x + 16, 14, w - 32, 38, m.search, Fonts.inter(Fonts.REGULAR, 13), "Ctrl F", DIM, 38);
        u.drawIcon("search", x + 30, 25, 16, c(MUTED), 2f);
        double y = 72;
        Theme.Accent a = Theme.accent();
        if (m.search.focused || !m.search.text.isBlank()) {
            // Filter als Chips (setzen/entfernen Schlüsselwörter in der Suche)
            Font ff = Fonts.inter(Fonts.SEMIBOLD, 11.5f);
            double fx = x + 16, fy = 62;
            for (String[] f : m.filters) {
                double fw = u.width(f[1], ff) + 20;
                if (fx + fw > x + w - 16) {
                    fx = x + 16;
                    fy += 30;
                }
                String id = "nb:filter:" + f[0];
                float p = u.hp(id);
                boolean on = f[2].equals("1");
                u.rr(fx, fy, fw, 24, 12, on ? c(a.c1(), 0.28f) : c(0xffffff, 0.05f + 0.05f * p));
                u.strokeRr(fx, fy, fw, 24, 12, on ? c(lighten(a.c1()), 0.7f) : c(0xffffff, 0.10f));
                u.textMid(f[1], fx + 10, fy + 12, ff, c(on ? TEXT_BRIGHT : SOFT));
                u.hit(id, fx, fy, fw, 24, 12);
                fx += fw + 6;
            }
            fy += 32;
            Font hf = Fonts.inter(Fonts.REGULAR, 11);
            for (String line : wrap(u, "Also: before:2026-12-01  after:…  date:…  time:20-22  near:100,-200  in:chat  from:name  item:cobblestone", hf, w - 36)) {
                u.text(line, x + 18, fy, hf, c(DIM));
                fy += 15;
            }
            y = fy + 14;
        }
        if (!m.chapters.isEmpty()) {
            u.text("CHAPTERS", x + 20, y, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
            y += 20;
            for (String[] ch : m.chapters) {
                String id = "nb:chapter:" + ch[0];
                float p = u.hp(id);
                if (p > 0) u.rr(x + 12, y, w - 24, 32, 9, c(0xffffff, 0.05f * p));
                u.rr(x + 22, y + 9, 3, 14, 2, c(lighten(a.c1()), 0.8f));
                u.textMid(u.fit(ch[1], Fonts.inter(Fonts.MEDIUM, 13), w - 90), x + 34, y + 16, Fonts.inter(Fonts.MEDIUM, 13), c(SOFT));
                u.textRight(ch[2], x + w - 24, y + 9, Fonts.inter(Fonts.MEDIUM, 11), c(DIM));
                u.hit(id, x + 12, y, w - 24, 32, 9);
                y += 34;
            }
            y += 14;
        }
        y = pins(u, m.pinsHere, m.pinsHereLabel, "here", m.pinsHereOpen, 0xfcd34d, x, y, w);
        y = pins(u, m.pinsGlobal, "GLOBAL PINS", "global", m.pinsGlobalOpen, 0xc4b5fd, x, y, w);
        if (m.chapters.isEmpty() && m.pinsHere.isEmpty() && m.pinsGlobal.isEmpty()) {
            Font f = Fonts.inter(Fonts.REGULAR, 12.5f);
            double ty = y;
            for (String line : wrap(u, "Headings become chapters here. Pin notes to keep them at hand – pins in global folders show up everywhere.", f, w - 40)) {
                u.text(line, x + 20, ty, f, c(DIM));
                ty += 18;
            }
        }
    }

    private static double pins(Ui u, List<Pin> pins, String label, String key, boolean open, int col, double x, double y, double w) {
        if (pins.isEmpty() || y > u.f.vh - 60) return y;
        String fid = "nb:pinsfold:" + key;
        float fp = u.hp(fid);
        Font lf = Fonts.inter(Fonts.BOLD, 10.5f);
        u.text(u.fit(label, lf, w - 90), x + 20, y, lf, c(fp > 0 ? MUTED : DIM));
        double lw = Math.min(u.width(label, lf), w - 90);
        u.text(Integer.toString(pins.size()), x + 26 + lw, y, Fonts.inter(Fonts.MEDIUM, 10.5f), c(DIM, 0.8f));
        u.drawIcon(open ? "chevron-down" : "chevron-right", x + w - 36, y - 2, 14, c(fp > 0 ? SOFT : MUTED), 2.2f);
        u.hit(fid, x + 12, y - 6, w - 24, 24, 7);
        y += 20;
        if (!open) return y + 10;
        Font f = Fonts.inter(Fonts.REGULAR, 12.5f);
        for (Pin p : pins) {
            if (y > u.f.vh - 60) break;
            List<String> lines = wrap(u, p.body, f, w - 70);
            if (lines.size() > 2) lines = new ArrayList<>(lines.subList(0, 2));
            double h = 16 + (p.where != null ? 17 : 0) + lines.size() * 18 + (p.pos != null ? 18 : 0);
            String id = "nb:pinjump:" + p.id;
            float hp = u.hp(id);
            u.rr(x + 14, y, w - 28, h, 12, c(0xffffff, 0.035f + 0.04f * hp));
            u.strokeRr(x + 14, y, w - 28, h, 12, c(0xffffff, 0.07f));
            double ty = y + 8;
            if (p.where != null) {
                Font wf = Fonts.inter(Fonts.MEDIUM, 10.5f);
                u.drawIcon("folder", x + 25, ty + 1, 11, c(col, 0.8f), 2f);
                u.text(u.fit(p.where, wf, w - (hp > 0.05f ? 104 : 76)), x + 42, ty, wf, c(DIM));
                ty += 17;
            }
            u.drawIcon("pin-note", x + 24, ty + 2, 14, c(col), 2.2f);
            for (String line : lines) {
                u.text(line, x + 46, ty, f, c(0xd0d7de));
                ty += 18;
            }
            if (p.pos != null) u.text(p.pos, x + 46, ty, Fonts.inter(Fonts.MEDIUM, 11), c(0x86efac));
            u.hit(id, x + 14, y, w - 28, h, 12);
            if (hp > 0.05f) { // Entfernen-Knopf oben rechts
                String uid = "nb:unpin:" + p.id;
                float up = u.hp(uid);
                double bx = x + w - 44, by = y + 6;
                u.rr(bx, by, 22, 22, 7, c(up > 0 ? 0xf87171 : 0xffffff, up > 0 ? 0.18f : 0.06f));
                u.drawIcon("close", bx + 5, by + 5, 12, c(up > 0 ? 0xfca5a5 : MUTED, Math.max(hp, up)), 2.2f);
                u.hit(uid, bx, by, 22, 22, 7);
            }
            y += h + 6;
        }
        return y + 14;
    }

    // ------------------------------------------------------------------ Hilfen

    public static List<String> wrap(Ui u, String text, Font f, double maxW) {
        List<String> out = new ArrayList<>();
        for (String para : text.split("\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : para.split(" ")) {
                String t = line.length() == 0 ? word : line + " " + word;
                if (u.width(t, f) > maxW && line.length() > 0) {
                    out.add(line.toString());
                    line = new StringBuilder(word);
                } else line = new StringBuilder(t);
                while (u.width(line.toString(), f) > maxW && line.length() > 1) { // sehr lange Wörter umbrechen
                    int cut = line.length() - 1;
                    while (cut > 1 && u.width(line.substring(0, cut), f) > maxW) cut--;
                    out.add(line.substring(0, cut));
                    line = new StringBuilder(line.substring(cut));
                }
            }
            out.add(line.toString());
        }
        return out;
    }
}
