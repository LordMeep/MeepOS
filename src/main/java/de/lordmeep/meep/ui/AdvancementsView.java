package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Advancements: Kategorien links, Baum oder Liste in der Mitte, Details rechts.
 * Aktionen: back, back:crumb, view:tree|list, cat:i, node:i, filter:i, fit, zoom:in|out, almost:i.
 */
public final class AdvancementsView {

    private AdvancementsView() {
    }

    public static final int DONE = 2, OPEN = 1, LOCKED = 0;
    public static final int TASK = 0, GOAL = 1, CHALLENGE = 2;

    public static final class Cat {
        public String title, icon;
        public int done, total;
        public boolean server;
    }

    public static final class Node {
        public String title, desc, icon, parentTitle, doneDate;
        public int type, state, parent = -1;
        public double gx, gy;
        /** Fortschritt 0..1 und Text wie „38 / 53“ (null = keine Teilschritte). */
        public float progress;
        public String progressText;
        public List<String> missing = List.of();
        public int missingCount;
        public boolean namedCriteria;
    }

    public static final class Model {
        public boolean list;
        public final List<Cat> cats = new ArrayList<>();
        public int cat;
        public int doneAll, totalAll;
        public final List<Node> nodes = new ArrayList<>();
        public int selected = -1;
        public BufferedImage background;
        // Baum
        public double panX, panY, zoom = 1;
        // Liste
        public TextField search;
        public int filter;
        public double listScroll, listMax, sideScroll, sideMax, detailScroll, detailMax;
        public String empty = "No advancements here.";
        /** Rechteck der Baumfläche (für Ziehen/Zoomen im Screen). */
        public double[] canvas = new double[4];
        /** Fast fertig (Indizes in nodes), für die Übersicht ohne Auswahl. */
        public final List<Integer> almost = new ArrayList<>();
    }

    public static final double SX = 128, SY = 78, NODE = 46;

    public static void draw(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.82f));
        double x = 48, w = vw - 96;
        header(u, m, x, w);
        double top = 96, bottom = vh - 28;
        double sideW = 232, detailW = 300, gap = 16;
        sidebar(u, m, x, top, sideW, bottom - top);
        double mx = x + sideW + gap;
        if (m.list) {
            list(u, m, mx, top, x + w - mx, bottom - top);
        } else {
            double cw = x + w - detailW - gap - mx;
            tree(u, m, mx, top, cw, bottom - top);
            detail(u, m, x + w - detailW, top, detailW, bottom - top);
        }
    }

    // ------------------------------------------------------------------ Kopf

    private static void header(Ui u, Model m, double x, double w) {
        Theme.Accent a = Theme.accent();
        ProgressTabs.header(u, x, true);

        // Gesamtfortschritt
        Font sf = Fonts.inter(Fonts.MEDIUM, 12.5f);
        String tot = m.doneAll + " / " + m.totalAll + " done";
        double cw = u.width(tot, sf) + 52;
        double cx = x + w - cw;
        u.rr(cx, 27, cw, 42, 12, c(0xffffff, 0.04f));
        u.strokeRr(cx, 27, cw, 42, 12, c(0xffffff, 0.08f));
        ring(u, cx + 25, 48, 9, m.totalAll == 0 ? 0 : m.doneAll / (double) m.totalAll, lighten(a.c1()), 3.2f);
        u.text(tot, cx + 42, 40, sf, c(SOFT));

        // Baum | Liste
        String[][] segs = {{"tree", "Tree", "hierarchy"}, {"list", "List", "list"}};
        Font tf = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
        double total = 8;
        for (String[] s : segs) total += u.width(s[1], tf) + 58 + 4;
        double sx = cx - 12 - total;
        u.rr(sx, 27, total, 42, 13, c(0xffffff, 0.04f));
        u.strokeRr(sx, 27, total, 42, 13, c(0xffffff, 0.08f));
        double px = sx + 4;
        for (String[] s : segs) {
            double tw = u.width(s[1], tf) + 58;
            boolean on = s[0].equals(m.list ? "list" : "tree");
            String id = "view:" + s[0];
            float hp = u.hp(id);
            if (on) {
                u.rr(px, 31, tw, 34, 10, Ui.lg(px, 31, px + tw, 31, Ui.alpha(a.c1(), 0.22f), Ui.alpha(a.c2(), 0.18f)));
                u.strokeRr(px, 31, tw, 34, 10, c(lighten(a.c1()), 0.45f));
            } else if (hp > 0) u.rr(px, 31, tw, 34, 10, c(0xffffff, 0.05f * hp));
            int col = on ? TEXT_BRIGHT : Ui.mix(MUTED, TEXT, hp);
            u.drawIcon(s[2], px + 14, 40, 16, c(col), 2f);
            u.textMid(s[1], px + 38, 48, tf, c(col));
            if (!on) u.hit(id, px, 31, tw, 34, 10);
            px += tw + 4;
        }
    }

    private static void ring(Ui u, double cx, double cy, double r, double p, int color, float sw) {
        var g = u.g;
        Object aa = g.getRenderingHint(RenderingHints.KEY_ANTIALIASING);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setStroke(new BasicStroke(sw, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setPaint(c(0xffffff, 0.12f));
        g.draw(new Arc2D.Double(cx - r, cy - r, r * 2, r * 2, 0, 360, Arc2D.OPEN));
        if (p > 0) {
            g.setPaint(c(color));
            g.draw(new Arc2D.Double(cx - r, cy - r, r * 2, r * 2, 90, -360 * Math.min(1, p), Arc2D.OPEN));
        }
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, aa);
    }

    // ------------------------------------------------------------------ Kategorien

    private static void sidebar(Ui u, Model m, double x, double y, double w, double h) {
        Theme.Accent a = Theme.accent();
        u.rr(x, y, w, h, 18, c(0x0d1117, 0.84f));
        u.strokeRr(x, y, w, h, 18, c(0xffffff, 0.09f));
        double ly = y + 12, lh = h - 20;
        u.hit("passive:side", x, ly, w, lh, 0);
        // Inhalt messen
        boolean anyServer = false, anyVanilla = false;
        for (Cat ct : m.cats) {
            anyServer |= ct.server;
            anyVanilla |= !ct.server;
        }
        double contentH = 26 + m.cats.size() * 52 + (anyServer && anyVanilla ? 34 : 0);
        m.sideMax = Math.max(0, contentH - lh);
        m.sideScroll = Math.max(0, Math.min(m.sideMax, u.scrollFor("side", m.sideScroll)));
        Rectangle2D view = new Rectangle2D.Double(x + 4, ly, w - 8, lh);
        Shape old = u.g.getClip();
        u.g.clip(view);
        double ry = ly - m.sideScroll;
        Font lf = Fonts.inter(Fonts.BOLD, 11.5f);
        u.text(anyVanilla ? "CATEGORIES" : "FROM THIS SERVER", x + 20, ry + 4, lf, c(MUTED));
        ry += 26;
        boolean serverHead = !anyVanilla;
        for (int i = 0; i < m.cats.size(); i++) {
            Cat ct = m.cats.get(i);
            if (ct.server && !serverHead) {
                serverHead = true;
                u.rr(x + 20, ry + 14, 7, 7, 3.5, c(0xfbbf24));
                u.text("FROM THIS SERVER", x + 33, ry + 10, lf, c(MUTED));
                ry += 34;
            }
            String id = "cat:" + i;
            boolean on = i == m.cat;
            float hp = u.hp(id);
            double rx = x + 10, rw = w - 20;
            if (on) {
                u.rr(rx, ry, rw, 48, 12, Ui.lg(rx, ry, rx + rw, ry, Ui.alpha(a.c1(), 0.16f), Ui.alpha(a.c2(), 0.12f)));
                u.strokeRr(rx, ry, rw, 48, 12, c(lighten(a.c1()), 0.35f));
            } else if (hp > 0) u.rr(rx, ry, rw, 48, 12, c(0xffffff, 0.05f * hp));
            u.rr(rx + 8, ry + 9, 30, 30, 8, c(0xffffff, 0.06f));
            if (ct.icon != null) u.f.item(ct.icon, rx + 11, ry + 12, 24, view);
            Font nf = Fonts.inter(Fonts.SEMIBOLD, 14);
            u.text(u.fit(ct.title, nf, rw - 90), rx + 48, ry + 8, nf, c(on ? TEXT_BRIGHT : TEXT));
            u.text(ct.done + " / " + ct.total, rx + 48, ry + 27, Fonts.inter(Fonts.MEDIUM, 11.5f), c(MUTED));
            ring(u, rx + rw - 22, ry + 24, 10, ct.total == 0 ? 0 : ct.done / (double) ct.total, ct.server ? 0xfbbf24 : lighten(a.c1()), 3.2f);
            AdvancedView.hitClipped(u, id, rx, ry, rw, 48, 12, view);
            ry += 52;
        }
        u.g.setClip(old);
        if (m.sideMax > 0) AdvancedView.scrollbar(u, "side", x + w - 8, ly, lh, contentH, m.sideScroll, m.sideMax);
    }

    // ------------------------------------------------------------------ Baum

    private static void tree(Ui u, Model m, double x, double y, double w, double h) {
        Theme.Accent a = Theme.accent();
        m.canvas = new double[]{x, y, w, h};
        Shape old = u.g.getClip();
        java.awt.geom.RoundRectangle2D clip = new java.awt.geom.RoundRectangle2D.Double(x, y, w, h, 36, 36);
        u.g.clip(clip);
        u.rr(x, y, w, h, 18, c(0x090c11, 0.9f));
        // Hintergrund des Baums (z. B. Stein, Netherrack oder vom Server), stark abgedunkelt
        if (m.background != null) {
            Object ip = u.g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
            u.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            double tile = 48 * m.zoom;
            double ox = x + ((m.panX % tile) + tile) % tile - tile, oy = y + ((m.panY % tile) + tile) % tile - tile;
            for (double ty = oy; ty < y + h; ty += tile)
                for (double tx = ox; tx < x + w; tx += tile)
                    u.g.drawImage(m.background, (int) Math.floor(tx), (int) Math.floor(ty), (int) Math.ceil(tile) + 1, (int) Math.ceil(tile) + 1, null);
            u.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, ip);
            u.rr(x, y, w, h, 0, c(0x07090d, 0.80f));
        }
        // Punktraster
        double step = 22;
        u.g.setPaint(c(0xffffff, 0.06f));
        double gx0 = x + ((m.panX % step) + step) % step, gy0 = y + ((m.panY % step) + step) % step;
        for (double gy = gy0; gy < y + h; gy += step)
            for (double gx = gx0; gx < x + w; gx += step) u.g.fill(new Rectangle2D.Double(gx, gy, 1.2, 1.2));
        u.hit("passive:canvas", x, y, w, h, 18);

        double z = m.zoom, ns = NODE * z;
        double ox = x + 60 + m.panX, oy = y + 50 + m.panY;
        Rectangle2D view = new Rectangle2D.Double(x, y, w, h);
        // Linien
        var g = u.g;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        for (int pass = 0; pass < 2; pass++) {
            for (Node n : m.nodes) {
                if (n.parent < 0) continue;
                Node p = m.nodes.get(n.parent);
                boolean lit = n.state == DONE;
                if ((pass == 1) != lit) continue;
                double x1 = ox + p.gx * SX * z, y1 = oy + p.gy * SY * z, x2 = ox + n.gx * SX * z, y2 = oy + n.gy * SY * z;
                double mx = (x1 + x2) / 2;
                Path2D path = new Path2D.Double();
                path.moveTo(x1 + ns / 2, y1);
                path.lineTo(mx, y1);
                path.lineTo(mx, y2);
                path.lineTo(x2 - ns / 2, y2);
                g.setStroke(new BasicStroke((float) Math.max(1.4, (lit ? 2.6 : 2) * z), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.setPaint(lit ? c(lighten(a.c1()), 0.8f) : c(0xffffff, 0.16f));
                g.draw(path);
            }
        }
        // Knoten
        Font lf = Fonts.inter(Fonts.SEMIBOLD, 11.5f);
        for (int i = 0; i < m.nodes.size(); i++) {
            Node n = m.nodes.get(i);
            double cx = ox + n.gx * SX * z, cy = oy + n.gy * SY * z;
            double nx = cx - ns / 2, ny = cy - ns / 2;
            if (nx > x + w + 80 || nx + ns < x - 80 || ny > y + h + 40 || ny + ns < y - 40) continue;
            String id = "node:" + i;
            float hp = u.hp(id);
            boolean sel = i == m.selected;
            double r = n.type == GOAL ? ns / 2 : 10 * z;
            if (n.type == CHALLENGE && n.state != LOCKED) {
                u.rr(nx - 5 * z, ny - 5 * z, ns + 10 * z, ns + 10 * z, r + 5 * z, c(0xc084fc, 0.16f + 0.10f * hp));
            }
            if (sel) {
                u.strokeRr(nx - 6 * z, ny - 6 * z, ns + 12 * z, ns + 12 * z, r + 6 * z, c(0xf0f6fc, 0.95f));
            }
            if (n.state == DONE) {
                u.rr(nx, ny, ns, ns, r, Ui.lg(nx, ny, nx + ns, ny + ns, Ui.alpha(a.c1(), 0.34f), Ui.alpha(a.c2(), 0.30f)));
            } else u.rr(nx, ny, ns, ns, r, c(n.state == OPEN ? 0x161b22 : 0x0d1117, 0.96f));
            int border = n.type == CHALLENGE && n.state != LOCKED ? 0xd8b4fe : n.state == DONE ? lighten(a.c1()) : 0xffffff;
            float ba = n.state == DONE || (n.type == CHALLENGE && n.state != LOCKED) ? 0.9f : n.state == OPEN ? 0.28f + 0.3f * hp : 0.14f + 0.2f * hp;
            g.setStroke(n.state == LOCKED ? new BasicStroke((float) (2 * z), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND, 1f, new float[]{(float) (5 * z), (float) (4 * z)}, 0f)
                    : new BasicStroke((float) (2 * z)));
            g.setPaint(c(border, ba));
            g.draw(new java.awt.geom.RoundRectangle2D.Double(nx + z, ny + z, ns - 2 * z, ns - 2 * z, (r - z) * 2, (r - z) * 2));
            if (n.icon != null) u.f.item(n.icon, cx - 13 * z, cy - 13 * z, 26 * z, view);
            if (n.state == DONE) {
                double cs = 18 * z;
                u.rr(nx + ns - cs + 6 * z, ny + ns - cs + 6 * z, cs, cs, cs / 2, c(lighten(a.c1())));
                u.drawIcon("check", nx + ns - cs + 9 * z, ny + ns - cs + 9 * z, 12 * z, c(0x05121a), 3f);
            }
            if (z >= 0.7) {
                String lab = u.fit(n.title, lf, SX * z - 12);
                double lw = u.width(lab, lf);
                u.text(lab, cx - lw / 2, ny + ns + 7, lf, c(n.state == LOCKED ? DIM : Ui.mix(TEXT, TEXT_BRIGHT, hp)));
            }
            AdvancedView.hitClipped(u, id, nx, ny, ns, ns, r, view);
        }
        if (m.nodes.isEmpty()) u.text(m.empty, x + 24, y + 24, Fonts.inter(Fonts.REGULAR, 14), c(MUTED));

        // Legende und Zoom
        Font kf = Fonts.inter(Fonts.REGULAR, 11.5f);
        double lx = x + 14, lyy = y + h - 26;
        lx = legend(u, lx, lyy, "Done", lighten(a.c1()), 3, kf);
        lx = legend(u, lx, lyy, "Open", 0x8b949e, 3, kf);
        lx = legend(u, lx, lyy, "Goal", 0x8b949e, 6, kf);
        legend(u, lx, lyy, "Challenge", 0xd8b4fe, 3, kf);
        double bx = x + w - 14 - 172, by = y + h - 50;
        u.rr(bx, by, 172, 42, 12, c(0x0d1117, 0.92f));
        u.strokeRr(bx, by, 172, 42, 12, c(0xffffff, 0.10f));
        smallBtn(u, "zoom:out", bx + 5, by + 5, 32, "minus", null);
        smallBtn(u, "zoom:in", bx + 41, by + 5, 32, "plus", null);
        smallBtn(u, "fit", bx + 77, by + 5, 90, null, "Show all");
        u.g.setClip(old);
        u.strokeRr(x, y, w, h, 18, c(0xffffff, 0.09f));
    }

    private static double legend(Ui u, double x, double y, String label, int color, double r, Font f) {
        u.strokeRr(x, y + 1, 12, 12, r, c(color, 0.9f));
        u.text(label, x + 18, y, f, c(MUTED));
        return x + 18 + u.width(label, f) + 16;
    }

    private static void smallBtn(Ui u, String id, double x, double y, double w, String icon, String label) {
        float hp = u.hp(id);
        u.rr(x, y, w, 32, 8, c(0xffffff, 0.05f + 0.07f * hp));
        if (icon != null) u.drawIcon(icon, x + (w - 16) / 2, y + 8, 16, c(SOFT), 2f);
        if (label != null) {
            Font f = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
            u.textMid(label, x + (w - u.width(label, f)) / 2, y + 16, f, c(SOFT));
        }
        u.hit(id, x, y, w, 32, 8);
    }

    // ------------------------------------------------------------------ Details

    private static void detail(Ui u, Model m, double x, double y, double w, double h) {
        Theme.Accent a = Theme.accent();
        u.rr(x, y, w, h, 18, c(0x0d1117, 0.84f));
        u.strokeRr(x, y, w, h, 18, c(0xffffff, 0.09f));
        double px = x + 20, pw = w - 40;
        u.hit("passive:detail", x, y, w, h, 18);
        Shape old = u.g.getClip();
        Rectangle2D view = new Rectangle2D.Double(x + 2, y + 2, w - 4, h - 4);
        u.g.clip(view);
        double cy = y + 20 - m.detailScroll;
        if (m.selected < 0 || m.selected >= m.nodes.size()) {
            // Übersicht der Kategorie
            Cat ct = m.cat < m.cats.size() ? m.cats.get(m.cat) : null;
            if (ct != null) {
                u.text(ct.server ? "FROM THIS SERVER" : "CATEGORY", px, cy, Fonts.inter(Fonts.BOLD, 11.5f), c(ct.server ? 0xfbbf24 : MUTED));
                cy += 20;
                u.text(u.fit(ct.title, Fonts.display(22), pw), px, cy, Fonts.display(22), c(TEXT_BRIGHT));
                cy += 40;
                cy = bar(u, px, cy, pw, "Progress", ct.done + " / " + ct.total, ct.total == 0 ? 0 : ct.done / (float) ct.total);
                cy += 22;
                if (!m.almost.isEmpty()) {
                    u.text("ALMOST DONE", px, cy, Fonts.inter(Fonts.BOLD, 11.5f), c(MUTED));
                    cy += 22;
                    for (int k = 0; k < m.almost.size(); k++) {
                        Node n = m.nodes.get(m.almost.get(k));
                        String id = "almost:" + k;
                        float hp = u.hp(id);
                        u.rr(px - 8, cy, pw + 16, 52, 10, c(0xffffff, 0.03f + 0.05f * hp));
                        u.rr(px, cy + 10, 32, 32, 8, c(0xffffff, 0.06f));
                        if (n.icon != null) u.f.item(n.icon, px + 4, cy + 14, 24, view);
                        Font nf = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
                        u.text(u.fit(n.title, nf, pw - 50), px + 44, cy + 10, nf, c(TEXT_BRIGHT));
                        u.rr(px + 44, cy + 34, pw - 44, 4, 2, c(0xffffff, 0.08f));
                        u.rr(px + 44, cy + 34, Math.max(4, (pw - 44) * n.progress), 4, 2, Ui.lg(px, 0, px + pw, 0, a.c1(), a.c2()));
                        u.hit(id, px - 8, cy, pw + 16, 52, 10);
                        cy += 58;
                    }
                } else {
                    for (String line : DisconnectedView.wrap(u, "Click an advancement to see what it needs and what's still missing.", Fonts.inter(Fonts.REGULAR, 13), pw, 4)) {
                        u.text(line, px, cy, Fonts.inter(Fonts.REGULAR, 13), c(MUTED));
                        cy += 19;
                    }
                }
            }
        } else {
            Node n = m.nodes.get(m.selected);
            u.rr(px, cy, 56, 56, 14, c(0xffffff, 0.06f));
            if (n.icon != null) u.f.item(n.icon, px + 12, cy + 12, 32, view);
            String kicker = switch (n.type) {
                case CHALLENGE -> "CHALLENGE";
                case GOAL -> "GOAL";
                default -> "ADVANCEMENT";
            };
            int kc = n.type == CHALLENGE ? 0xd8b4fe : n.type == GOAL ? 0x93c5fd : MUTED;
            u.text(kicker, px + 70, cy + 6, Fonts.inter(Fonts.BOLD, 11.5f), c(kc));
            List<String> tl = DisconnectedView.wrap(u, n.title, Fonts.display(20), pw - 70, 2);
            double ty = cy + 22;
            for (String t : tl) {
                u.text(t, px + 70, ty, Fonts.display(20), c(TEXT_BRIGHT));
                ty += 24;
            }
            cy = Math.max(cy + 70, ty + 8);
            Font df = Fonts.inter(Fonts.REGULAR, 13.5f);
            for (String line : DisconnectedView.wrap(u, n.desc == null ? "" : n.desc, df, pw, 6)) {
                u.text(line, px, cy, df, c(SOFT));
                cy += 20;
            }
            cy += 12;
            if (n.state == DONE) {
                u.rr(px, cy, pw, 36, 10, c(lighten(a.c1()), 0.10f));
                u.drawIcon("check", px + 12, cy + 10, 16, c(lighten(a.c1())), 2.5f);
                u.text(n.doneDate == null ? "Done" : "Done · " + n.doneDate, px + 36, cy + 10, Fonts.inter(Fonts.SEMIBOLD, 13), c(TEXT_BRIGHT));
                cy += 50;
            } else if (n.progressText != null) {
                cy = bar(u, px, cy, pw, "Progress", n.progressText, n.progress) + 18;
            } else {
                u.text(n.state == LOCKED ? "Not unlocked yet" : "Not done yet", px, cy, Fonts.inter(Fonts.MEDIUM, 13), c(MUTED));
                cy += 30;
            }
            if (n.state != DONE && n.missingCount > 0) {
                if (n.namedCriteria) {
                    u.text("STILL MISSING · " + n.missingCount, px, cy, Fonts.inter(Fonts.BOLD, 11.5f), c(MUTED));
                    cy += 22;
                    Font cf = Fonts.inter(Fonts.REGULAR, 12);
                    double fx = px;
                    for (String s : n.missing) {
                        double cw = Math.min(pw, u.width(s, cf) + 20);
                        if (fx + cw > px + pw) {
                            fx = px;
                            cy += 32;
                        }
                        u.rr(fx, cy, cw, 26, 13, c(0xffffff, 0.05f));
                        u.strokeRr(fx, cy, cw, 26, 13, c(0xffffff, 0.10f));
                        u.text(u.fit(s, cf, cw - 20), fx + 10, cy + 6, cf, c(TEXT));
                        fx += cw + 6;
                    }
                    cy += 40;
                } else if (n.missingCount > 1) {
                    u.rr(px, cy, pw, 62, 10, c(0xffffff, 0.04f));
                    u.strokeRr(px, cy, pw, 62, 10, c(0xffffff, 0.08f));
                    double yy = cy + 10;
                    for (String line : DisconnectedView.wrap(u, "The steps only have internal names, so MeepOS shows how many are done.",
                            Fonts.inter(Fonts.REGULAR, 12), pw - 24, 3)) {
                        u.text(line, px + 12, yy, Fonts.inter(Fonts.REGULAR, 12), c(MUTED));
                        yy += 16;
                    }
                    cy += 76;
                }
            }
            Font ff = Fonts.inter(Fonts.REGULAR, 12);
            Cat ct = m.cat < m.cats.size() ? m.cats.get(m.cat) : null;
            if (ct != null) {
                u.text("Part of " + ct.title, px, cy, ff, c(MUTED));
                cy += 18;
            }
            if (n.parentTitle != null) {
                u.text(u.fit("Unlocked after " + n.parentTitle, ff, pw), px, cy, ff, c(MUTED));
                cy += 18;
            }
        }
        double contentH = cy + m.detailScroll - (y + 20) + 20;
        m.detailMax = Math.max(0, contentH - (h - 20));
        u.g.setClip(old);
        if (m.detailMax > 0) AdvancedView.scrollbar(u, "detail", x + w - 8, y + 10, h - 20, contentH, m.detailScroll, m.detailMax);
    }

    private static double bar(Ui u, double x, double y, double w, String label, String value, float p) {
        Theme.Accent a = Theme.accent();
        Font f = Fonts.inter(Fonts.REGULAR, 12.5f), vf = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
        u.text(label, x, y, f, c(MUTED));
        u.textRight(value, x + w, y, vf, c(TEXT_BRIGHT));
        u.rr(x, y + 24, w, 6, 3, c(0xffffff, 0.08f));
        u.rr(x, y + 24, Math.max(6, w * Math.min(1, p)), 6, 3, Ui.lg(x, 0, x + w, 0, a.c1(), a.c2()));
        return y + 30;
    }

    // ------------------------------------------------------------------ Liste

    public static final String[] FILTERS = {"All", "Almost done", "Open", "Done"};

    /** Was die Liste gerade zeigt (Indizes in nodes, gruppiert): wird vom Screen gefüllt. */
    public static final class Group {
        public String title;
        public final List<Integer> items = new ArrayList<>();
    }

    public static final List<Group> GROUPS = new ArrayList<>();
    public static int[] filterCounts = new int[4];

    private static void list(Ui u, Model m, double x, double y, double w, double h) {
        Theme.Accent a = Theme.accent();
        u.textField("f:search", x, y, 280, 40, m.search, Fonts.inter(Fonts.MEDIUM, 13.5f), null, 0, 38);
        u.drawIcon("search", x + 13, y + 12, 16, c(MUTED), 2f);
        double fx = x + 292;
        Font cf = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
        for (int i = 0; i < FILTERS.length; i++) {
            String lab = FILTERS[i] + "  " + filterCounts[i];
            String id = "filter:" + i;
            boolean on = i == m.filter;
            double cw = u.width(lab, cf) + 28;
            float hp = u.hp(id);
            u.rr(fx, y + 3, cw, 34, 17, on ? c(lighten(a.c1()), 0.14f) : c(0xffffff, 0.04f + 0.04f * hp));
            u.strokeRr(fx, y + 3, cw, 34, 17, on ? c(lighten(a.c1()), 0.45f) : c(0xffffff, 0.08f));
            u.textMid(lab, fx + 14, y + 20, cf, c(on ? TEXT_BRIGHT : Ui.mix(MUTED, TEXT, hp)));
            if (!on) u.hit(id, fx, y + 3, cw, 34, 17);
            fx += cw + 8;
        }
        double ty = y + 52, th = h - 52;
        u.rr(x, ty, w, th, 18, c(0x0d1117, 0.84f));
        u.strokeRr(x, ty, w, th, 18, c(0xffffff, 0.09f));
        double ly = ty + 10, lh = th - 20, rowH = 58;
        u.hit("passive:list", x, ly, w, lh, 0);
        double contentH = 0;
        for (Group gr : GROUPS) contentH += 30 + gr.items.size() * rowH;
        m.listMax = Math.max(0, contentH - lh);
        m.listScroll = Math.max(0, Math.min(m.listMax, u.scrollFor("list", m.listScroll)));
        Rectangle2D view = new Rectangle2D.Double(x + 4, ly, w - 8, lh);
        Shape old = u.g.getClip();
        u.g.clip(view);
        double ry = ly - m.listScroll;
        Font hf = Fonts.inter(Fonts.BOLD, 11.5f), nf = Fonts.inter(Fonts.SEMIBOLD, 14), kf = Fonts.inter(Fonts.BOLD, 10.5f), df = Fonts.inter(Fonts.REGULAR, 12.5f);
        for (Group gr : GROUPS) {
            u.text(gr.title, x + 24, ry + 10, hf, c(MUTED));
            ry += 30;
            for (int idx : gr.items) {
                if (ry + rowH < ly || ry > ly + lh) {
                    ry += rowH;
                    continue;
                }
                Node n = m.nodes.get(idx);
                String id = "node:" + idx;
                float hp = u.hp(id);
                double rx = x + 12, rw = w - 24;
                if (hp > 0) u.rr(rx, ry, rw, rowH - 2, 12, c(0xffffff, 0.06f * hp));
                u.rr(rx + 12, ry + 9, 40, 40, 10, c(0xffffff, 0.06f));
                if (n.icon != null) u.f.item(n.icon, rx + 18, ry + 15, 28, view);
                double tx = rx + 66;
                double rightW = 190;
                double tw = u.text(u.fit(n.title, nf, rw - 66 - rightW - 120), tx, ry + 11, nf, c(TEXT_BRIGHT));
                String kind = n.type == CHALLENGE ? "CHALLENGE" : n.type == GOAL ? "GOAL" : "TASK";
                u.text(kind, tx + tw + 10, ry + 14, kf, c(n.type == CHALLENGE ? 0xd8b4fe : n.type == GOAL ? 0x93c5fd : MUTED));
                u.text(u.fit(n.desc == null ? "" : n.desc, df, rw - 66 - rightW - 20), tx, ry + 32, df, c(MUTED));
                double bx = rx + rw - 12 - 170;
                if (n.state == DONE) {
                    String d = n.doneDate == null ? "Done" : n.doneDate;
                    Font sf = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
                    double dw = u.width(d, sf);
                    u.drawIcon("check", rx + rw - 12 - dw - 22, ry + 20, 16, c(lighten(a.c1())), 2.5f);
                    u.textRight(d, rx + rw - 12, ry + 21, sf, c(lighten(a.c1())));
                } else {
                    String pt = n.progressText != null ? n.progressText : n.state == LOCKED ? "Locked" : "Not started";
                    u.textRight(pt, rx + rw - 12, ry + 13, Fonts.inter(Fonts.SEMIBOLD, 12.5f), c(TEXT_BRIGHT));
                    u.rr(bx, ry + 35, 170, 5, 2.5, c(0xffffff, 0.08f));
                    if (n.progress > 0) u.rr(bx, ry + 35, Math.max(5, 170 * n.progress), 5, 2.5, Ui.lg(bx, 0, bx + 170, 0, a.c1(), a.c2()));
                }
                AdvancedView.hitClipped(u, id, rx, ry, rw, rowH - 2, 12, view);
                ry += rowH;
            }
        }
        if (GROUPS.isEmpty() || contentH == 0) u.text(m.empty, x + 24, ly + 14, Fonts.inter(Fonts.REGULAR, 13.5f), c(MUTED));
        u.g.setClip(old);
        if (m.listMax > 0) AdvancedView.scrollbar(u, "list", x + w - 8, ly, lh, contentH, m.listScroll, m.listMax);
    }
}
