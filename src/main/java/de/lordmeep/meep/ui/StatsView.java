package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;

/**
 * Statistiken (ersetzt den Vanilla-Statistik-Screen): Tabs General · Items · Mobs.
 * Aktionen: back, back:crumb, tab:general|items|mobs, cat:&lt;i&gt;, sort:&lt;col&gt;, row:&lt;i&gt;.
 */
public final class StatsView {

    private StatsView() {
    }

    public static final class Hero {
        public String icon, label, value, sub;
    }

    public static final class Line {
        public String label, value;
        /** 0..1 für einen Vergleichsbalken, -1 = keiner. */
        public double bar = -1;
    }

    public static final class Card {
        public String title;
        public final List<Line> lines = new ArrayList<>();
        public double scroll, max;
    }

    public static final class Row {
        public String icon;   // Item-Id für das Icon (oder null)
        public String name;
        public String[] values;
        public int[] raw;
    }

    public static final class Model {
        public String tab = "general";
        public String scope = "";
        public boolean loading;
        // General
        public final List<Hero> heroes = new ArrayList<>();
        public final List<Card> cards = new ArrayList<>();
        // Items / Mobs
        public TextField search;
        public String[] cats = new String[0];
        public int cat;
        public String[] columns = new String[0];
        public int sortCol;
        public boolean sortAsc;
        public final List<Row> rows = new ArrayList<>();
        public String countLabel = "";
        public double scroll, max;
        public String empty = "";
    }

    public static void draw(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.82f));
        double x = 48, w = vw - 96;
        header(u, m, x, w);
        double top = 28 + 40 + 26;
        if (m.tab.equals("general")) general(u, m, x, w, top);
        else table(u, m, x, w, top);
        footer(u, x, w);
    }

    private static void header(Ui u, Model m, double x, double w) {
        Theme.Accent a = Theme.accent();
        ProgressTabs.header(u, x, false);

        // Rechts: Bereich-Chip, davor die Tabs
        Font sf = Fonts.inter(Fonts.MEDIUM, 12.5f);
        double cw = u.width(m.scope, sf) + 38;
        double cx = x + w - cw;
        u.rr(cx, 27, cw, 42, 12, c(0xffffff, 0.04f));
        u.strokeRr(cx, 27, cw, 42, 12, c(0xffffff, 0.08f));
        u.rr(cx + 14, 44, 8, 8, 4, c(0xfbbf24));
        u.text(m.scope, cx + 30, 40, sf, c(SOFT));

        String[][] tabs = {{"general", "General"}, {"items", "Items"}, {"mobs", "Mobs"}};
        Font tf = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
        double total = 8;
        for (String[] t : tabs) total += u.width(t[1], tf) + 36 + 4;
        double sx = cx - 12 - total;
        u.rr(sx, 27, total, 42, 13, c(0xffffff, 0.04f));
        u.strokeRr(sx, 27, total, 42, 13, c(0xffffff, 0.08f));
        double px = sx + 4;
        for (String[] t : tabs) {
            double tw = u.width(t[1], tf) + 36;
            boolean on = t[0].equals(m.tab);
            String id = "tab:" + t[0];
            float hp = u.hp(id);
            if (on) {
                u.rr(px, 31, tw, 34, 10, Ui.lg(px, 31, px + tw, 31, Ui.alpha(a.c1(), 0.22f), Ui.alpha(a.c2(), 0.18f)));
                u.strokeRr(px, 31, tw, 34, 10, c(lighten(a.c1()), 0.45f));
            } else if (hp > 0) u.rr(px, 31, tw, 34, 10, c(0xffffff, 0.05f * hp));
            u.textMid(t[1], px + 18, 48, tf, c(on ? TEXT_BRIGHT : Ui.mix(MUTED, TEXT, hp)));
            if (!on) u.hit(id, px, 31, tw, 34, 10);
            px += tw + 4;
        }
    }

    // ------------------------------------------------------------------ General

    private static void general(Ui u, Model m, double x, double w, double top) {
        Theme.Accent a = Theme.accent();
        int n = Math.max(1, m.heroes.size());
        double gap = 14, hw = (w - gap * (n - 1)) / n, hh = 112;
        for (int i = 0; i < m.heroes.size(); i++) {
            Hero h = m.heroes.get(i);
            double hx = x + i * (hw + gap);
            boolean first = i == 0;
            u.rr(hx, top, hw, hh, 18, first ? Ui.lg(hx, top, hx + hw, top + hh, Ui.alpha(a.c1(), 0.16f), Ui.alpha(a.c2(), 0.12f)) : c(0x0d1117, 0.82f));
            u.strokeRr(hx, top, hw, hh, 18, first ? c(lighten(a.c1()), 0.35f) : c(0xffffff, 0.09f));
            int lc = first ? lighten(a.c1()) : MUTED;
            u.drawIcon(h.icon, hx + 18, top + 16, 17, c(lc), 2f);
            Font lf = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
            u.text(u.fit(h.label, lf, hw - 60), hx + 42, top + 17, lf, c(lc));
            Font vf = Fonts.display(30);
            u.text(u.fit(h.value, vf, hw - 36), hx + 18, top + 42, vf, c(TEXT_BRIGHT));
            if (h.sub != null) {
                Font sf = Fonts.inter(Fonts.REGULAR, 11.5f);
                u.text(u.fit(h.sub, sf, hw - 36), hx + 18, top + 82, sf, c(MUTED));
            }
        }
        double cy = top + hh + 16, ch = u.f.vh - 64 - cy;
        int cn = Math.max(1, m.cards.size());
        double cw = (w - gap * (cn - 1)) / cn;
        for (int i = 0; i < m.cards.size(); i++) card(u, m.cards.get(i), i, x + i * (cw + gap), cy, cw, ch);
        if (m.loading && m.heroes.isEmpty())
            u.text("Loading your statistics…", x, top + 10, Fonts.inter(Fonts.REGULAR, 14), c(MUTED));
    }

    private static void card(Ui u, Card cd, int ci, double x, double y, double w, double h) {
        Theme.Accent a = Theme.accent();
        u.rr(x, y, w, h, 18, c(0x0d1117, 0.82f));
        u.strokeRr(x, y, w, h, 18, c(0xffffff, 0.09f));
        u.text(cd.title, x + 18, y + 16, Fonts.inter(Fonts.BOLD, 11.5f), c(MUTED));
        double ly = y + 40, lh = h - 48, rowH = 36;
        double contentH = cd.lines.size() * rowH;
        cd.max = Math.max(0, contentH - lh);
        String sid = "card" + ci;
        cd.scroll = Math.max(0, Math.min(cd.max, u.scrollFor(sid, cd.scroll)));
        Rectangle2D view = new Rectangle2D.Double(x + 6, ly, w - 12, lh);
        Shape old = u.g.getClip();
        u.g.clip(view);
        Font lf = Fonts.inter(Fonts.REGULAR, 13.5f), vf = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
        for (int i = 0; i < cd.lines.size(); i++) {
            double ry = ly + i * rowH - cd.scroll;
            if (ry + rowH < ly || ry > ly + lh) continue;
            Line l = cd.lines.get(i);
            String id = "line:" + ci + ":" + i;
            float hp = u.hp(id);
            if (hp > 0) u.rr(x + 10, ry, w - 20, rowH - 2, 9, c(0xffffff, 0.06f * hp));
            double vwid = u.width(l.value, vf);
            u.text(u.fit(l.label, lf, w - 56 - vwid), x + 20, ry + 9, lf, c(SOFT));
            u.textRight(l.value, x + w - 20, ry + 9, vf, c(TEXT_BRIGHT));
            if (l.bar >= 0) {
                double bx = x + 20, bw = w - 40 - 100;
                u.rr(bx, ry + rowH - 7, bw, 3, 1.5, c(0xffffff, 0.06f));
                u.rr(bx, ry + rowH - 7, Math.max(3, bw * Math.min(1, l.bar)), 3, 1.5, Ui.lg(bx, 0, bx + bw, 0, a.c1(), a.c2()));
            }
            AdvancedView.hitClipped(u, "passive:" + id, x + 10, ry, w - 20, rowH - 2, 9, view);
        }
        if (cd.lines.isEmpty()) u.text("Nothing yet", x + 20, ly + 8, lf, c(DIM));
        u.g.setClip(old);
        if (cd.max > 0) AdvancedView.scrollbar(u, sid, x + w - 8, ly, lh, contentH, cd.scroll, cd.max);
        u.hit("passive:" + sid + ":area", x, ly, w, lh, 0);
    }

    // ------------------------------------------------------------------ Items / Mobs

    private static void table(Ui u, Model m, double x, double w, double top) {
        Theme.Accent a = Theme.accent();
        double y = top;
        u.textField("f:search", x, y, 300, 40, m.search, Fonts.inter(Fonts.MEDIUM, 13.5f), null, 0, 38);
        u.drawIcon("search", x + 13, y + 12, 16, c(MUTED), 2f);
        double fx = x + 312;
        Font cf = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
        for (int i = 0; i < m.cats.length; i++) {
            String id = "cat:" + i;
            boolean on = i == m.cat;
            double cw = u.width(m.cats[i], cf) + 28;
            float hp = u.hp(id);
            u.rr(fx, y + 3, cw, 34, 17, on ? c(lighten(a.c1()), 0.14f) : c(0xffffff, 0.04f + 0.04f * hp));
            u.strokeRr(fx, y + 3, cw, 34, 17, on ? c(lighten(a.c1()), 0.45f) : c(0xffffff, 0.08f));
            u.textMid(m.cats[i], fx + 14, y + 20, cf, c(on ? TEXT_BRIGHT : Ui.mix(MUTED, TEXT, hp)));
            if (!on) u.hit(id, fx, y + 3, cw, 34, 17);
            fx += cw + 8;
        }
        u.textRight(m.countLabel, x + w, y + 13, Fonts.inter(Fonts.MEDIUM, 12.5f), c(MUTED));

        double ty = y + 54, th = u.f.vh - 64 - ty;
        u.rr(x, ty, w, th, 18, c(0x0d1117, 0.82f));
        u.strokeRr(x, ty, w, th, 18, c(0xffffff, 0.09f));
        int nc = m.columns.length;
        double nameW = Math.max(260, w - 20 - nc * 120), colW = (w - 20 - nameW) / Math.max(1, nc);
        double hx = x + 10;
        // Kopfzeile
        Font hf = Fonts.inter(Fonts.BOLD, 11.5f);
        u.text(m.tab.equals("mobs") ? "MOB" : "ITEM", hx + 10, ty + 14, hf, c(MUTED));
        for (int c = 0; c < nc; c++) {
            String id = "sort:" + c;
            boolean on = c == m.sortCol;
            float hp = u.hp(id);
            String lab = m.columns[c].toUpperCase(java.util.Locale.ROOT) + (on ? (m.sortAsc ? "  ↑" : "  ↓") : "");
            double cx = hx + nameW + (c + 1) * colW;
            u.textRight(lab, cx - 10, ty + 14, hf, c(on ? lighten(a.c1()) : Ui.mix(MUTED, TEXT, hp)));
            u.hit(id, cx - colW, ty + 6, colW, 28, 8);
        }
        u.rr(x + 10, ty + 38, w - 20, 1, 0, c(0xffffff, 0.07f));
        double ly = ty + 42, lh = th - 48, rowH = 44;
        double contentH = m.rows.size() * rowH;
        m.max = Math.max(0, contentH - lh);
        m.scroll = Math.max(0, Math.min(m.max, u.scrollFor("table", m.scroll)));
        Rectangle2D view = new Rectangle2D.Double(x + 6, ly, w - 12, lh);
        Shape old = u.g.getClip();
        u.g.clip(view);
        Font nf = Fonts.inter(Fonts.MEDIUM, 13.5f), vf = Fonts.inter(Fonts.REGULAR, 13.5f), vb = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
        for (int i = 0; i < m.rows.size(); i++) {
            double ry = ly + i * rowH - m.scroll;
            if (ry + rowH < ly || ry > ly + lh) continue;
            Row r = m.rows.get(i);
            String id = "row:" + i;
            float hp = u.hp(id);
            if (hp > 0) u.rr(hx, ry, w - 20, rowH, 10, c(0xffffff, 0.06f * hp));
            u.rr(hx + 8, ry + 8, 28, 28, 7, c(0xffffff, 0.06f));
            if (r.icon != null) u.f.item(r.icon, hx + 10, ry + 10, 24, view);
            else u.drawIcon("skull", hx + 14, ry + 14, 16, c(MUTED), 2f);
            u.text(u.fit(r.name, nf, nameW - 60), hx + 48, ry + 14, nf, c(TEXT));
            for (int c = 0; c < nc; c++) {
                double cx = hx + nameW + (c + 1) * colW;
                boolean zero = r.raw[c] == 0;
                u.textRight(zero ? "—" : r.values[c], cx - 10, ry + 14, c == m.sortCol ? vb : vf,
                        c(zero ? DIM : c == m.sortCol ? TEXT_BRIGHT : SOFT));
            }
            AdvancedView.hitClipped(u, "passive:" + id, hx, ry, w - 20, rowH, 10, view);
        }
        if (m.rows.isEmpty()) u.text(m.empty, hx + 10, ly + 14, Fonts.inter(Fonts.REGULAR, 13.5f), c(MUTED));
        u.g.setClip(old);
        if (m.max > 0) AdvancedView.scrollbar(u, "table", x + w - 8, ly, lh, contentH, m.scroll, m.max);
        u.hit("passive:table:area", x, ly, w, lh, 0);
    }

    private static void footer(Ui u, double x, double w) {
        Font kf = Fonts.inter(Fonts.BOLD, 11), tf = Fonts.inter(Fonts.REGULAR, 12.5f);
        double y = u.f.vh - 40, rx = x + w;
        rx -= u.width("Back", tf);
        u.text("Back", rx, y, tf, c(MUTED));
        rx = key(u, "ESC", rx - 8, y, kf) - 22;
        rx -= u.width("Search", tf);
        u.text("Search", rx, y, tf, c(MUTED));
        rx = key(u, "F", rx - 8, y, kf);
        rx -= u.width("+", tf) + 4;
        u.text("+", rx, y, tf, c(DIM));
        key(u, "Ctrl", rx - 4, y, kf);
    }

    /** Taste rechtsbündig bis rx; gibt die linke Kante zurück. */
    private static double key(Ui u, String k, double rx, double y, Font kf) {
        double kw = u.width(k, kf) + 16;
        u.rr(rx - kw, y - 3, kw, 22, 6, c(0xffffff, 0.08f));
        u.strokeRr(rx - kw, y - 3, kw, 22, 6, c(0xffffff, 0.14f));
        u.text(k, rx - kw + 8, y + 1, kf, c(SOFT));
        return rx - kw;
    }
}
