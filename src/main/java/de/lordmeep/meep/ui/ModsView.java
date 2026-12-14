package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Mod-Liste im Meep-Stil: links alle Mods (Suche, Filter, Liste), rechts die Details der gewählten Mod.
 * Aktionen: back, filter:&lt;id&gt;, mod:&lt;id&gt;, cfg:&lt;id&gt;, chip:&lt;id&gt;, act:configure|website|issues|source|file|keys|update,
 * folder.
 */
public final class ModsView {

    public static final double LIST_W = 420, ROW_H = 58;

    private ModsView() {
    }

    // ------------------------------------------------------------------ Model

    public static final class Item {
        public String id, name, version, sub;
        public BufferedImage icon;
        public int c1 = 0x60a5fa, c2 = 0x6366f1;
        public List<String> badges = new ArrayList<>();
        public boolean configurable, update;
        public int children;
    }

    public static final class Chip {
        public String id, label;
        public BufferedImage icon;
        public int c1 = 0x60a5fa, c2 = 0x6366f1;
        public boolean link = true;
    }

    public static final class Fact {
        public String label, value, action;

        public Fact(String label, String value, String action) {
            this.label = label;
            this.value = value;
            this.action = action;
        }
    }

    public static final class Detail {
        public String id, name, version, authors, description, contributors, updateText;
        public BufferedImage icon;
        public int c1 = 0x60a5fa, c2 = 0x6366f1;
        public List<String> badges = new ArrayList<>();
        public boolean configurable, website, issues, source, file, update;
        public Chip parent;
        public List<Fact> facts = new ArrayList<>();
        public List<Chip> requires = new ArrayList<>(), requiredBy = new ArrayList<>(), includes = new ArrayList<>();
    }

    public static final class Filter {
        public String id, label;
        public int count;

        public Filter(String id, String label, int count) {
            this.id = id;
            this.label = label;
            this.count = count;
        }
    }

    public static final class Model {
        public TextField search;
        public String query = "", filter = "mods", selected, count = "", empty, status;
        public List<Filter> filters = new ArrayList<>();
        public List<Item> items = new ArrayList<>();
        public Detail detail;
        public double listScroll, listMax, detailScroll, detailMax;
        /** Gewählte Zeile einmalig in den sichtbaren Bereich holen. */
        public boolean revealSelected;
    }

    // ------------------------------------------------------------------ Zeichnen

    public static void draw(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.8f));
        list(u, m);
        detail(u, m);
    }

    private static void list(Ui u, Model m) {
        double vh = u.f.vh;
        Theme.Accent a = Theme.accent();
        u.rr(0, 0, LIST_W, vh, 0, c(0x0a0d13, 0.9f));
        u.rr(LIST_W - 1, 0, 1, vh, 0, c(0xffffff, 0.07f));
        // Kopf
        float bp = u.hp("back");
        u.rr(24, 28, 38, 38, 19, c(0xffffff, 0.05f + 0.06f * bp));
        u.strokeRr(24, 28, 38, 38, 19, c(0xffffff, 0.10f));
        u.drawIcon("arrow-left", 33, 37, 20, c(TEXT), 2f);
        u.hit("back", 24, 28, 38, 38, 19);
        double tw = u.text("Mods", 74, 38, Fonts.display(24), c(TEXT_BRIGHT));
        u.text(m.count, 74 + tw + 10, 46, Fonts.inter(Fonts.MEDIUM, 12.5f), c(DIM));
        // Suche
        double sy = 88;
        u.textField("f:search", 18, sy, LIST_W - 36, 40, m.search, Fonts.inter(Fonts.MEDIUM, 13.5f), null, 0, 34);
        u.drawIcon("search", 30, sy + 12, 16, c(MUTED), 2f);
        if (m.search.text.isEmpty()) {
            Font kf = Fonts.inter(Fonts.SEMIBOLD, 10.5f);
            double kw = u.width("Ctrl F", kf) + 12, kx = LIST_W - 18 - 10 - kw;
            u.strokeRr(kx, sy + 11, kw, 18, 6, c(0xffffff, 0.12f));
            u.textMid("Ctrl F", kx + 6, sy + 20, kf, c(MUTED));
        }
        // Filter
        double fx = 18, fy = sy + 52;
        boolean searching = !m.query.isEmpty();
        Font ff = Fonts.inter(Fonts.SEMIBOLD, 12.5f), cf = Fonts.inter(Fonts.MEDIUM, 11.5f);
        for (Filter f : m.filters) {
            String id = "filter:" + f.id;
            boolean on = !searching && f.id.equals(m.filter);
            String cnt = Integer.toString(f.count);
            double w = 24 + u.width(f.label, ff) + 6 + u.width(cnt, cf);
            float p = u.hp(id);
            if (on) {
                u.rr(fx, fy, w, 30, 15, Ui.lg(fx, fy, fx + w, fy, Ui.alpha(a.c1(), 0.22f), Ui.alpha(a.c2(), 0.20f)));
                u.strokeRr(fx, fy, w, 30, 15, c(lighten(a.c1()), 0.4f));
            } else {
                u.rr(fx, fy, w, 30, 15, c(0xffffff, 0.04f + 0.05f * p));
                u.strokeRr(fx, fy, w, 30, 15, c(0xffffff, 0.09f));
            }
            double lx = fx + 12 + u.textMid(f.label, fx + 12, fy + 15, ff, c(on ? TEXT_BRIGHT : SOFT)) + 6;
            u.textMid(cnt, lx, fy + 15, cf, c(f.id.equals("updates") ? lighten(a.c1()) : on ? SOFT : DIM));
            u.hit(id, fx, fy, w, 30, 15);
            fx += w + 8;
        }
        // Liste
        double top = fy + 44, bottom = vh - 72, viewH = bottom - top;
        double contentH = m.items.size() * ROW_H + 8;
        m.listMax = Math.max(0, contentH - viewH);
        if (m.revealSelected) {
            for (int i = 0; i < m.items.size(); i++) {
                if (!m.items.get(i).id.equals(m.selected)) continue;
                double ry = i * ROW_H;
                if (ry < m.listScroll) m.listScroll = ry;
                else if (ry + ROW_H > m.listScroll + viewH) m.listScroll = ry + ROW_H - viewH + 8;
            }
            m.revealSelected = false;
        }
        m.listScroll = Math.max(0, Math.min(m.listMax, u.scrollFor("mods", m.listScroll)));
        Rectangle2D view = new Rectangle2D.Double(0, top, LIST_W, viewH);
        Shape old = u.g.getClip();
        u.g.clip(view);
        double y = top - m.listScroll;
        for (Item it : m.items) {
            if (y + ROW_H > top && y < bottom) row(u, m, it, 12, y, LIST_W - 24, view);
            y += ROW_H;
        }
        if (m.items.isEmpty() && m.empty != null) u.text(m.empty, 30, top + 10, Fonts.inter(Fonts.REGULAR, 13.5f), c(MUTED));
        u.g.setClip(old);
        if (m.listMax > 0) {
            u.scrollbar("mods", LIST_W - 7, top, viewH, contentH, m.listScroll, m.listMax, 3, false);
        }
        // Fuß: Ordner
        u.rr(0, bottom, LIST_W - 1, 1, 0, c(0xffffff, 0.06f));
        u.button("folder", 18, bottom + 16, LIST_W - 36, 40, "Open mods folder", Ui.Style.SECONDARY, "folder");
    }

    private static void row(Ui u, Model m, Item it, double x, double y, double w, Rectangle2D view) {
        Theme.Accent a = Theme.accent();
        String id = "mod:" + it.id;
        boolean sel = it.id.equals(m.selected);
        float p = u.hp(id);
        if (sel) {
            u.rr(x, y + 2, w, ROW_H - 4, 12, Ui.lg(x, y, x + w, y, Ui.alpha(a.c1(), 0.18f), Ui.alpha(a.c2(), 0.16f)));
            u.strokeRr(x, y + 2, w, ROW_H - 4, 12, c(lighten(a.c1()), 0.32f));
        } else if (p > 0) {
            u.rr(x, y + 2, w, ROW_H - 4, 12, c(0xffffff, 0.05f * p));
        }
        hit(u, id, x, y + 2, w, ROW_H - 4, 12, view);
        icon(u, it.icon, it.name, it.c1, it.c2, x + 10, y + 11, 36);
        double right = x + w - 12;
        // Konfigurieren
        if (it.configurable) {
            String cid = "cfg:" + it.id;
            float cp = u.hp(cid);
            double bx = right - 30;
            u.rr(bx, y + 14, 30, 30, 9, c(0xffffff, (sel ? 0.06f : 0.03f) + 0.08f * cp));
            if (cp > 0) u.strokeRr(bx, y + 14, 30, 30, 9, c(0xffffff, 0.14f));
            u.drawIcon("gear", bx + 7, y + 21, 16, c(cp > 0 ? TEXT_BRIGHT : MUTED), 2f);
            hit(u, cid, bx, y + 14, 30, 30, 9, view);
            right = bx - 8;
        }
        // Abzeichen
        Font bf = Fonts.inter(Fonts.BOLD, 9.5f);
        double bx = right;
        if (it.update) bx -= badge(u, "UPDATE", bx, y + 20, bf, lighten(a.c1()), true) + 6;
        for (int i = it.badges.size() - 1; i >= 0; i--) bx -= badge(u, it.badges.get(i).toUpperCase(Locale.ROOT), bx, y + 20, bf, MUTED, true) + 6;
        if (it.children > 0) {
            Font kf = Fonts.inter(Fonts.MEDIUM, 11.5f);
            String t = "+" + it.children;
            bx -= u.width(t, kf);
            u.text(t, bx, y + 21, kf, c(DIM));
            bx -= 8;
        }
        double tx = x + 58, maxW = bx - tx - 6;
        u.text(u.fit(it.name, Fonts.inter(Fonts.SEMIBOLD, 14), maxW), tx, y + 11, Fonts.inter(Fonts.SEMIBOLD, 14), c(sel ? TEXT_BRIGHT : TEXT));
        Font sf = Fonts.inter(Fonts.REGULAR, 11.5f);
        u.text(u.fit(it.sub, sf, maxW), tx, y + 31, sf, c(MUTED));
    }

    /** Kleines Abzeichen, rechtsbündig bis right (oder linksbündig ab x). Liefert die Breite. */
    private static double badge(Ui u, String t, double x, double y, Font f, int col, boolean rightAligned) {
        double w = u.width(t, f) + 14;
        double bx = rightAligned ? x - w : x;
        u.rr(bx, y, w, 18, 9, c(col, 0.12f));
        u.strokeRr(bx, y, w, 18, 9, c(col, 0.35f));
        u.textMid(t, bx + 7, y + 9, f, c(col));
        return w;
    }

    /** Mod-Icon (abgerundet) oder ein Farbkachel mit dem Anfangsbuchstaben. */
    public static void icon(Ui u, BufferedImage img, String name, int c1, int c2, double x, double y, double s) {
        double r = s * 0.24;
        if (img == null) {
            u.rr(x, y, s, s, r, Ui.lg(x, y, x + s, y + s, c1, c2));
            String l = name == null || name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
            Font f = Fonts.inter(Fonts.BOLD, (float) (s * 0.44));
            u.textMid(l, x + s / 2 - u.width(l, f) / 2, y + s / 2, f, c(0xffffff));
            return;
        }
        Shape old = u.g.getClip();
        Object hint = u.g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        u.rr(x, y, s, s, r, c(0xffffff, 0.04f));
        u.g.clip(new RoundRectangle2D.Double(x, y, s, s, r * 2, r * 2));
        boolean pixel = img.getWidth() <= 32;
        u.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                pixel ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        AffineTransform t = new AffineTransform();
        t.translate(x, y);
        t.scale(s / img.getWidth(), s / img.getHeight());
        u.g.drawImage(img, t, null);
        u.g.setClip(old);
        if (hint != null) u.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, hint);
    }

    private static void hit(Ui u, String id, double x, double y, double w, double h, double r, Rectangle2D view) {
        Rectangle2D rect = new Rectangle2D.Double(x, y, w, h).createIntersection(view);
        if (rect.getWidth() > 0 && rect.getHeight() > 0) u.hit(id, rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight(), r);
    }

    // ------------------------------------------------------------------ Details

    private static void detail(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        double x = LIST_W + 36, w = Math.min(900, vw - LIST_W - 72), top = 28, bottom = vh - 56;
        // Fuß: Tastenhinweise + Status
        u.rr(LIST_W, bottom, vw - LIST_W, vh - bottom, 0, c(0x0a0d13, 0.96f));
        u.rr(LIST_W, bottom, vw - LIST_W, 1, 0, c(0xffffff, 0.07f));
        SettingsListView.keyHints(u, vw - 36, bottom + 28, new String[][]{{"Esc"}, {"Ctrl", "F"}, {"↑", "↓"}}, new String[]{"Back", "Search", "Select"});
        if (m.status != null) u.text(m.status, x, bottom + 19, Fonts.inter(Fonts.MEDIUM, 12.5f), c(WARN));
        Detail d = m.detail;
        if (d == null) {
            u.text("Pick a mod on the left.", x, top + 10, Fonts.inter(Fonts.REGULAR, 14), c(MUTED));
            return;
        }
        Rectangle2D view = new Rectangle2D.Double(x - 12, top, w + 24, bottom - top - 8);
        double viewH = view.getHeight();
        Shape old = u.g.getClip();
        u.g.clip(view);
        m.detailScroll = Math.max(0, u.scrollFor("detail", m.detailScroll));
        double y0 = top - m.detailScroll, y = y0;
        Theme.Accent a = Theme.accent();

        // Kopfkarte
        double hh = 172;
        u.rr(x, y, w, hh, 18, c(0x121822, 0.86f));
        u.strokeRr(x, y, w, hh, 18, c(0xffffff, 0.07f));
        icon(u, d.icon, d.name, d.c1, d.c2, x + 22, y + 22, 76);
        double nx = x + 118;
        Font nf = Fonts.display(26);
        double nw = u.text(u.fit(d.name, nf, w - 140 - 120), nx, y + 22, nf, c(TEXT_BRIGHT));
        Font vf = Fonts.inter(Fonts.SEMIBOLD, 12);
        if (d.version != null && !d.version.isEmpty()) {
            String v = u.fit(d.version, vf, 160);
            double vwid = u.width(v, vf) + 16;
            u.rr(nx + nw + 12, y + 28, vwid, 22, 11, c(0xffffff, 0.07f));
            u.textMid(v, nx + nw + 20, y + 39, vf, c(SOFT));
        }
        if (d.parent != null) {
            Font pf = Fonts.inter(Fonts.MEDIUM, 12.5f);
            double px = nx + u.text("Part of ", nx, y + 64, pf, c(MUTED));
            String pid = "chip:" + d.parent.id;
            float pp = u.hp(pid);
            double pw = u.text(d.parent.label, px, y + 64, Fonts.inter(Fonts.SEMIBOLD, 12.5f), c(Ui.mix(lighten(a.c1()), 0xffffff, pp * 0.4f)));
            u.rr(px, y + 81, pw, 1, 0, c(lighten(a.c1()), 0.3f + 0.4f * pp));
            hit(u, pid, px - 2, y + 60, pw + 4, 24, 4, view);
            if (d.authors != null && !d.authors.isEmpty())
                u.text(u.fit("  ·  by " + d.authors, pf, w - (px + pw - x) - 30), px + pw, y + 64, pf, c(MUTED));
        } else if (d.authors != null && !d.authors.isEmpty()) {
            u.text(u.fit("by " + d.authors, Fonts.inter(Fonts.MEDIUM, 13), w - 140), nx, y + 64, Fonts.inter(Fonts.MEDIUM, 13), c(MUTED));
        }
        double bx = x + w - 20;
        Font bf = Fonts.inter(Fonts.BOLD, 9.5f);
        if (d.update) bx -= badge(u, "UPDATE AVAILABLE", bx, y + 24, bf, lighten(a.c1()), true) + 6;
        for (int i = d.badges.size() - 1; i >= 0; i--) bx -= badge(u, d.badges.get(i).toUpperCase(Locale.ROOT), bx, y + 24, bf, MUTED, true) + 6;
        // Knöpfe
        double by = y + 112, bxx = x + 118;
        if (d.configurable) {
            u.button("act:configure", bxx, by, 150, 40, "Configure", Ui.Style.PRIMARY, "gear");
            bxx += 160;
        }
        if (d.update && d.updateText != null) {
            u.button("act:update", bxx, by, 150, 40, "Get update", d.configurable ? Ui.Style.SECONDARY : Ui.Style.PRIMARY, "download");
            bxx += 160;
        }
        String[][] links = {{"website", "Website", "globe"}, {"issues", "Issues", "bug"}, {"source", "Source", "code"}, {"file", "Show file", "folder"}};
        boolean[] have = {d.website, d.issues, d.source, d.file};
        for (int i = 0; i < links.length; i++) {
            if (!have[i]) continue;
            double bw = 22 + 18 + 8 + u.width(links[i][1], Fonts.inter(Fonts.SEMIBOLD, 12.8f)) + 4;
            if (bxx + bw > x + w - 16) break;
            u.button("act:" + links[i][0], bxx, by, bw, 40, links[i][1], Ui.Style.SECONDARY, links[i][2]);
            bxx += bw + 8;
        }
        y += hh + 16;

        // Update-Hinweis
        if (d.update && d.updateText != null) {
            u.rr(x, y, w, 46, 14, Ui.lg(x, y, x + w, y, Ui.alpha(a.c1(), 0.12f), Ui.alpha(a.c2(), 0.12f)));
            u.strokeRr(x, y, w, 46, 14, c(lighten(a.c1()), 0.3f));
            u.drawIcon("download", x + 16, y + 14, 18, c(lighten(a.c1())), 2f);
            u.text(u.fit(d.updateText, Fonts.inter(Fonts.MEDIUM, 13), w - 70), x + 46, y + 14, Fonts.inter(Fonts.MEDIUM, 13), c(TEXT));
            y += 46 + 16;
        }

        // Beschreibung
        Font df = Fonts.inter(Fonts.REGULAR, 13.5f);
        String desc = d.description == null || d.description.isBlank() ? "This mod has no description." : d.description;
        List<String> lines = DisconnectedView.wrap(u, desc, df, w - 44, 60);
        double dh = 46 + lines.size() * 21 + 14;
        card(u, x, y, w, dh, "ABOUT");
        double ly = y + 44;
        for (String l : lines) {
            u.text(l, x + 22, ly, df, c(d.description == null || d.description.isBlank() ? MUTED : SOFT));
            ly += 21;
        }
        y += dh + 16;

        // Fakten
        if (!d.facts.isEmpty()) {
            int cols = 2;
            int rows = (d.facts.size() + cols - 1) / cols;
            double fh = 44 + rows * 50 + 6;
            card(u, x, y, w, fh, "DETAILS");
            double cw = (w - 44) / cols;
            for (int i = 0; i < d.facts.size(); i++) {
                Fact f = d.facts.get(i);
                double fx = x + 22 + (i % cols) * cw, fy = y + 42 + (i / cols) * 50;
                u.text(f.label, fx, fy, Fonts.inter(Fonts.MEDIUM, 11.5f), c(DIM));
                Font vf2 = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
                if (f.action != null) {
                    String aid = "act:" + f.action;
                    float ap = u.hp(aid);
                    String t = u.fit(f.value, vf2, cw - 40);
                    double tw2 = u.text(t, fx, fy + 18, vf2, c(Ui.mix(lighten(a.c1()), 0xffffff, ap * 0.4f)));
                    u.drawIcon("arrow-right", fx + tw2 + 6, fy + 20, 14, c(lighten(a.c1())), 2f);
                    hit(u, aid, fx - 4, fy + 12, tw2 + 28, 26, 6, view);
                } else {
                    u.text(u.fit(f.value, vf2, cw - 20), fx, fy + 18, vf2, c(TEXT));
                }
            }
            y += fh + 16;
        }

        // Beziehungen
        y = chips(u, "REQUIRES", d.requires, x, y, w, view);
        y = chips(u, "INCLUDES  " + (d.includes.isEmpty() ? "" : "(" + d.includes.size() + ")"), d.includes, x, y, w, view);
        y = chips(u, "REQUIRED BY", d.requiredBy, x, y, w, view);

        if (d.contributors != null && !d.contributors.isBlank()) {
            List<String> cl = DisconnectedView.wrap(u, d.contributors, Fonts.inter(Fonts.REGULAR, 13), w - 44, 12);
            double ch = 46 + cl.size() * 20 + 12;
            card(u, x, y, w, ch, "CONTRIBUTORS");
            double cy = y + 44;
            for (String l : cl) {
                u.text(l, x + 22, cy, Fonts.inter(Fonts.REGULAR, 13), c(SOFT));
                cy += 20;
            }
            y += ch + 16;
        }

        u.g.setClip(old);
        double contentH = y - y0;
        m.detailMax = Math.max(0, contentH - viewH);
        if (m.detailMax > 0) {
            u.scrollbar("detail", x + w + 14, top, viewH, contentH, Math.min(m.detailScroll, m.detailMax), m.detailMax, 4, false);
        }
    }

    private static void card(Ui u, double x, double y, double w, double h, String title) {
        u.rr(x, y, w, h, 16, c(0x121822, 0.82f));
        u.strokeRr(x, y, w, h, 16, c(0xffffff, 0.07f));
        u.text(title, x + 22, y + 16, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
    }

    /** Karte mit klickbaren Mod-Chips (umbrechend). */
    private static double chips(Ui u, String title, List<Chip> chips, double x, double y, double w, Rectangle2D view) {
        if (chips.isEmpty()) return y;
        Font f = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
        // Layout vorab: Zeilen zählen
        double cx = x + 22, rows = 1, maxX = x + w - 22;
        for (Chip ch : chips) {
            double cw = chipW(u, ch, f);
            if (cx + cw > maxX && cx > x + 22) {
                rows++;
                cx = x + 22;
            }
            cx += cw + 8;
        }
        double h = 44 + rows * 40 + 8;
        card(u, x, y, w, h, title);
        cx = x + 22;
        double cy = y + 42;
        for (Chip ch : chips) {
            double cw = chipW(u, ch, f);
            if (cx + cw > maxX && cx > x + 22) {
                cy += 40;
                cx = x + 22;
            }
            String id = "chip:" + ch.id;
            float p = ch.link ? u.hp(id) : 0;
            u.rr(cx, cy, cw, 32, 10, c(0xffffff, 0.05f + 0.06f * p));
            u.strokeRr(cx, cy, cw, 32, 10, c(0xffffff, 0.09f + 0.08f * p));
            icon(u, ch.icon, ch.label, ch.c1, ch.c2, cx + 6, cy + 6, 20);
            u.textMid(u.fit(ch.label, f, 260), cx + 34, cy + 16, f, c(ch.link ? (p > 0 ? TEXT_BRIGHT : TEXT) : MUTED));
            if (ch.link) hit(u, id, cx, cy, cw, 32, 10, view);
            cx += cw + 8;
        }
        return y + h + 16;
    }

    private static double chipW(Ui u, Chip ch, Font f) {
        return 34 + Math.min(260, u.width(ch.label, f)) + 12;
    }
}
