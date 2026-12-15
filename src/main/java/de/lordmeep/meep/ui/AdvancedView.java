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
 * Unterseiten von „Create world“: Game rules, Experiments, Data packs. Reine Zeichen-Logik.
 * Gemeinsame Aktionen: back, done, cancel.
 */
public final class AdvancedView {

    public static final double MAX_W = 1040;

    private AdvancedView() {
    }

    // =====================================================================================
    // Rahmen
    // =====================================================================================

    /** Hintergrund, Kopf mit Zurück-Button + Brotkrumen. Liefert {x, width, top}. */
    public static double[] page(Ui u, String crumb, String title, String subtitle) {
        return page(u, crumb, title, subtitle, MAX_W, 48);
    }

    /** Wie oben, aber breiter (maxW) und mit eigenem Rand links/rechts (z. B. Meepedia: viel Inhalt in der Mitte) */
    public static double[] page(Ui u, String crumb, String title, String subtitle, double maxW, double margin) {
        double vw = u.f.vw, vh = u.f.vh;
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.8f));
        double w = Math.min(maxW, vw - 2 * margin), x = (vw - w) / 2;

        float bp = u.hp("back");
        u.rr(x, 28, 40, 40, 20, c(0xffffff, 0.06f + 0.06f * bp));
        u.strokeRr(x, 28, 40, 40, 20, c(0xffffff, 0.10f));
        u.drawIcon("arrow-left", x + 10, 38, 20, c(TEXT), 2f);
        u.hit("back", x, 28, 40, 40, 20);

        Font bf = Fonts.inter(Fonts.MEDIUM, 12.5f);
        double tx = x + 56;
        float cp = u.hp("back:crumb");
        double bw = u.text(crumb, tx, 28, bf, c(Ui.mix(0x7dd3fc, 0xbae6fd, cp)));
        u.hit("back:crumb", tx - 4, 24, bw + 8, 22, 6);
        double bx = tx + bw + u.text("  /  ", tx + bw, 28, bf, c(DIM));
        u.text(title, bx, 28, bf, c(SOFT));
        u.text(title, tx, 44, Fonts.display(28), c(TEXT_BRIGHT));
        if (subtitle != null && !subtitle.isEmpty()) {
            u.textRight(subtitle, x + w, 52, Fonts.inter(Fonts.MEDIUM, 13), c(MUTED));
        }
        return new double[]{x, w, 96};
    }

    /** Fußleiste mit Buttons (rechts) und optional Link-Aktion links. */
    static void footer(Ui u, double x, double w, String leftId, String leftLabel, String leftIcon, boolean cancel) {
        double vh = u.f.vh, fy = vh - 72;
        u.rr(0, fy - 1, u.f.vw, 1, 0, c(0xffffff, 0.06f));
        double bx = x + w - 150;
        u.button("done", bx, fy + 16, 150, 42, "Done", Ui.Style.PRIMARY, "check");
        if (cancel) u.button("cancel", bx - 12 - 120, fy + 16, 120, 42, "Cancel", Ui.Style.SECONDARY, null);
        if (leftId != null) u.button(leftId, x, fy + 16, u.width(leftLabel, Fonts.inter(Fonts.SEMIBOLD, 13.5f)) + 58, 42, leftLabel,
                Ui.Style.SECONDARY, leftIcon);
    }

    static void hitClipped(Ui u, String id, double x, double y, double w, double h, double r, Rectangle2D view) {
        Rectangle2D rect = new Rectangle2D.Double(x, y, w, h).createIntersection(view);
        if (rect.getWidth() > 0 && rect.getHeight() > 0) u.hit(id, rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight(), r);
    }

    static void scrollbar(Ui u, String id, double x, double top, double viewH, double contentH, double scroll, double max) {
        u.scrollbar(id, x, top, viewH, contentH, scroll, max, 4, false);
    }

    private static void chips(Ui u, String prefix, List<String[]> items, String selected, double x, double y, double maxX) {
        Font ff = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
        double fx = x;
        for (String[] f : items) {
            String id = prefix + f[0];
            boolean on = f[0].equals(selected);
            float p = u.hp(id);
            double w = u.width(f[1], ff) + 26;
            if (fx + w > maxX) break;
            if (on) {
                u.rr(fx, y, w, 30, 15, c(Theme.accent().c1(), 0.16f));
                u.strokeRr(fx, y, w, 30, 15, c(lighten(Theme.accent().c1()), 0.45f));
            } else {
                u.rr(fx, y, w, 30, 15, c(0xffffff, 0.04f + 0.04f * p));
                u.strokeRr(fx, y, w, 30, 15, c(0xffffff, 0.08f));
            }
            u.textMid(f[1], fx + 13, y + 15, ff, c(on ? TEXT_BRIGHT : SOFT));
            u.hit(id, fx, y, w, 30, 15);
            fx += w + 8;
        }
    }

    private static void iconButton(Ui u, String id, String icon, double x, double y, double s, boolean enabled, Rectangle2D view) {
        float p = enabled ? u.hp(id) : 0;
        u.rr(x, y, s, s, 9, c(0xffffff, enabled ? 0.05f + 0.07f * p : 0.02f));
        u.strokeRr(x, y, s, s, 9, c(0xffffff, enabled ? 0.10f : 0.04f));
        double is = s * 0.5;
        u.drawIcon(icon, x + (s - is) / 2, y + (s - is) / 2, is, c(enabled ? TEXT : DIM), 2.2f);
        if (enabled) hitClipped(u, id, x, y, s, s, 9, view);
    }

    // =====================================================================================
    // Game rules
    // =====================================================================================

    public static final class Rule {
        public String id, name, desc = "", category;
        public boolean bool, boolValue, changed;
        public TextField field;
        public boolean invalid;
    }

    public static final class RulesModel {
        public List<Rule> rules = new ArrayList<>();
        public List<String[]> categories = new ArrayList<>();
        public String category = "all";
        public TextField search;
        public int changed;
        public double scroll, maxScroll;
        public boolean loading;
        public String crumb = "Create world";
    }

    public static void gameRules(Ui u, RulesModel m) {
        double[] p = page(u, m.crumb, "Game rules", m.changed == 0 ? "All defaults" : m.changed + (m.changed == 1 ? " rule changed" : " rules changed"));
        double x = p[0], w = p[1], y = p[2];
        u.textField("f:search", x, y, 300, 36, m.search, Fonts.inter(Fonts.MEDIUM, 13.5f), null, 0, 36);
        u.drawIcon("search", x + 12, y + 10, 16, c(MUTED), 2f);
        List<String[]> cats = new ArrayList<>();
        cats.add(new String[]{"all", "All"});
        cats.addAll(m.categories);
        if (m.changed > 0) cats.add(new String[]{"changed", "Changed"});
        chips(u, "cat:", cats, m.category, x + 316, y + 3, x + w);

        double top = y + 56, viewH = u.f.vh - 72 - top - 8;
        Rectangle2D view = new Rectangle2D.Double(x - 8, top, w + 16, viewH);
        // Inhalt aufbauen: Kategorie-Überschriften nur bei „All“
        double rowH = 62, headH = 40, gap = 8;
        double contentH = 0;
        String lastCat = null;
        boolean grouped = "all".equals(m.category);
        for (Rule r : m.rules) {
            if (grouped && !r.category.equals(lastCat)) {
                contentH += headH;
                lastCat = r.category;
            }
            contentH += rowH + gap;
        }
        m.maxScroll = Math.max(0, contentH - viewH);
        m.scroll = Math.max(0, Math.min(m.maxScroll, u.scrollFor("adv", m.scroll)));

        Shape old = u.g.getClip();
        u.g.clip(view);
        double ry = top - m.scroll;
        lastCat = null;
        Font nf = Fonts.inter(Fonts.SEMIBOLD, 14), df = Fonts.inter(Fonts.REGULAR, 12), idf = Fonts.inter(Fonts.MEDIUM, 11);
        Theme.Accent a = Theme.accent();
        for (Rule r : m.rules) {
            if (grouped && !r.category.equals(lastCat)) {
                lastCat = r.category;
                if (ry + headH > top - 2 && ry < top + viewH) u.text(r.category.toUpperCase(), x + 4, ry + 16, Fonts.inter(Fonts.BOLD, 11), c(MUTED));
                ry += headH;
            }
            if (ry + rowH >= top && ry <= top + viewH) {
                String rid = "rule:" + r.id;
                float hp = r.bool ? u.hp(rid) : 0;
                u.rr(x, ry, w, rowH, 14, c(0xffffff, 0.035f + 0.03f * hp));
                u.strokeRr(x, ry, w, rowH, 14, c(r.changed ? lighten(a.c1()) : 0xffffff, r.changed ? 0.35f : 0.07f));
                double tx = x + 18;
                if (r.changed) {
                    u.rr(tx, ry + 18, 7, 7, 3.5, c(lighten(a.c1())));
                    tx += 14;
                }
                double nw = u.text(u.fit(r.name, nf, w * 0.55), tx, ry + 12, nf, c(TEXT));
                u.text(r.id, tx + nw + 10, ry + 14, idf, c(DIM));
                double ctrlW = r.bool ? 60 : 170;
                if (!r.desc.isEmpty()) u.text(u.fit(r.desc, df, w - (tx - x) - ctrlW - 80), tx, ry + 34, df, c(MUTED));
                double cx = x + w - 18;
                // Steuerelemente registrieren eigene Hits – nur zeichnen, wenn ganz sichtbar
                boolean vis = ry + 14 >= top && ry + rowH - 14 <= top + viewH;
                if (!vis) {
                    // nichts
                } else if (r.bool) {
                    u.toggle(rid, cx - 44, ry + 18, r.boolValue);
                    hitClipped(u, rid, x, ry, w, rowH, 14, view);
                    cx -= 44 + 12;
                } else {
                    double s = 32, fy = ry + (rowH - s) / 2;
                    iconButton(u, "inc:" + r.id, "plus", cx - s, fy, s, true, view);
                    double fw = 84;
                    u.textField("f:r:" + r.id, cx - s - 6 - fw, fy, fw, s, r.field, Fonts.inter(Fonts.SEMIBOLD, 13.5f), null, 0);
                    if (r.invalid) u.strokeRr(cx - s - 6 - fw, fy, fw, s, 8, c(BAD, 0.8f));
                    iconButton(u, "dec:" + r.id, "minus", cx - s - 6 - fw - 6 - s, fy, s, true, view);
                    cx -= 2 * s + fw + 12 + 12;
                }
                if (r.changed && vis) {
                    double s = 30;
                    iconButton(u, "reset:" + r.id, "refresh", cx - s, ry + (rowH - s) / 2, s, true, view);
                }
            }
            ry += rowH + gap;
        }
        if (m.loading) u.text("Retrieving game rules…", x + 4, top + 10, Fonts.inter(Fonts.REGULAR, 13.5f), c(MUTED));
        else if (m.rules.isEmpty()) u.text("No game rules match.", x + 4, top + 10, Fonts.inter(Fonts.REGULAR, 13.5f), c(MUTED));
        u.g.setClip(old);
        scrollbar(u, "adv", x + w + 14, top, viewH, contentH, m.scroll, m.maxScroll);
        footer(u, x, w, m.changed > 0 ? "resetall" : null, "Reset all", "refresh", true);
    }

    // =====================================================================================
    // Experiments
    // =====================================================================================

    public static final class Experiment {
        public String title, desc = "";
        public boolean on;
    }

    public static final class ExperimentsModel {
        public List<Experiment> items = new ArrayList<>();
    }

    public static void experiments(Ui u, ExperimentsModel m) {
        int on = 0;
        for (Experiment e : m.items) if (e.on) on++;
        double[] p = page(u, "Create world", "Experiments", on == 0 ? "None enabled" : on + " enabled");
        double x = p[0], w = p[1], y = p[2];

        // Hinweis
        double ih = 76;
        u.rr(x, y, w, ih, 16, c(WARN, 0.08f));
        u.strokeRr(x, y, w, ih, 16, c(WARN, 0.30f));
        u.drawIcon("alert", x + 20, y + 26, 24, c(WARN), 2f);
        u.text("Experimental features can be unstable and may break your world.", x + 60, y + 18, Fonts.inter(Fonts.SEMIBOLD, 14), c(TEXT));
        u.text("Once a world is created with them, they can't be turned off again. Make backups.", x + 60, y + 40,
                Fonts.inter(Fonts.REGULAR, 12.5f), c(MUTED));
        y += ih + 20;

        double rowH = 78, gap = 10;
        Rectangle2D view = new Rectangle2D.Double(x - 8, y, w + 16, u.f.vh - 80 - y);
        Theme.Accent a = Theme.accent();
        for (int i = 0; i < m.items.size(); i++) {
            Experiment e = m.items.get(i);
            String id = "exp:" + i;
            float hp = u.hp(id);
            u.rr(x, y, w, rowH, 16, e.on ? Ui.lg(x, y, x + w, y, Ui.alpha(a.c1(), 0.14f), Ui.alpha(a.c2(), 0.08f)) : c(0xffffff, 0.035f + 0.03f * hp));
            u.strokeRr(x, y, w, rowH, 16, c(e.on ? lighten(a.c1()) : 0xffffff, e.on ? 0.45f : 0.07f));
            u.rr(x + 18, y + 19, 40, 40, 12, c(0xffffff, 0.06f));
            u.drawIcon("flask", x + 27, y + 28, 22, c(e.on ? lighten(a.c1()) : SOFT), 2f);
            u.text(e.title, x + 74, y + 18, Fonts.inter(Fonts.SEMIBOLD, 15), c(TEXT_BRIGHT));
            List<String> lines = DisconnectedView.wrap(u, e.desc, Fonts.inter(Fonts.REGULAR, 12.5f), w - 74 - 100, 2);
            for (int l = 0; l < lines.size(); l++) u.text(lines.get(l), x + 74, y + 40 + l * 17, Fonts.inter(Fonts.REGULAR, 12.5f), c(MUTED));
            u.toggle(id, x + w - 20 - 44, y + (rowH - 26) / 2, e.on);
            hitClipped(u, id, x, y, w, rowH, 16, view);
            y += rowH + gap;
        }
        if (m.items.isEmpty()) u.text("There are no experiments in this version.", x, y, Fonts.inter(Fonts.REGULAR, 13.5f), c(MUTED));
        footer(u, x, w, null, null, null, true);
    }

    // =====================================================================================
    // Data packs
    // =====================================================================================

    public static final class Pack {
        public String title, desc = "", warning;
        public boolean required, canUp, canDown, canToggle = true;
        public int c1 = 0x60a5fa, c2 = 0x6366f1;
        public java.awt.image.BufferedImage icon;
    }

    public static final class PacksModel {
        public List<Pack> available = new ArrayList<>(), active = new ArrayList<>();
        public TextField search;
        public String crumb = "Create world", title = "Data packs";
        public double scrollA, scrollB, maxA, maxB;
        public String status = "";
    }

    /** x-Grenze zwischen den Spalten (für Mausrad). */
    public static double splitX;

    public static void dataPacks(Ui u, PacksModel m) {
        double[] p = page(u, m.crumb, m.title, m.active.size() + " active");
        double x = p[0], w = p[1], y = p[2];
        u.textField("f:search", x, y, 300, 36, m.search, Fonts.inter(Fonts.MEDIUM, 13.5f), null, 0, 36);
        u.drawIcon("search", x + 12, y + 10, 16, c(MUTED), 2f);
        if (!m.status.isEmpty()) u.text(m.status, x + 316, y + 10, Fonts.inter(Fonts.REGULAR, 12.5f), c(MUTED));
        u.button("refresh", x + w - 40, y, 40, 36, "", Ui.Style.SECONDARY, "refresh");

        double top = y + 56, gap = 24, colW = (w - gap) / 2, viewH = u.f.vh - 72 - top - 8;
        splitX = x + colW + gap / 2;
        m.scrollA = column(u, "a", "Available", m.available, x, top, colW, viewH, m.scrollA, true, m);
        m.scrollB = column(u, "b", "Active", m.active, x + colW + gap, top, colW, viewH, m.scrollB, false, m);
        footer(u, x, w, "folder", "Open pack folder", "folder", false);
        u.text("Drag .zip files onto this window to add them. Click + to activate.", x + 210, u.f.vh - 72 + 30, Fonts.inter(Fonts.REGULAR, 12), c(DIM));
    }

    private static double column(Ui u, String key, String title, List<Pack> packs, double x, double top, double w, double viewH, double scroll,
                                 boolean available, PacksModel m) {
        u.text(title.toUpperCase(), x + 4, top, Fonts.inter(Fonts.BOLD, 11), c(MUTED));
        u.textRight(String.valueOf(packs.size()), x + w - 4, top, Fonts.inter(Fonts.BOLD, 11), c(DIM));
        double ly = top + 24, lh = viewH - 24;
        u.rr(x, ly, w, lh, 18, c(0xffffff, 0.025f));
        u.strokeRr(x, ly, w, lh, 18, c(0xffffff, 0.06f));
        double rowH = 66, gap = 6, pad = 8;
        double contentH = packs.size() * (rowH + gap) - gap + pad * 2;
        double max = Math.max(0, contentH - lh);
        scroll = Math.max(0, Math.min(max, u.scrollFor("col" + key, scroll)));
        if (available) m.maxA = max;
        else m.maxB = max;
        Rectangle2D view = new Rectangle2D.Double(x, ly, w, lh);
        Shape old = u.g.getClip();
        u.g.clip(view);
        double ry = ly + pad - scroll;
        Font tf = Fonts.inter(Fonts.SEMIBOLD, 13.5f), df = Fonts.inter(Fonts.REGULAR, 12);
        for (int i = 0; i < packs.size(); i++, ry += rowH + gap) {
            if (ry + rowH < ly || ry > ly + lh) continue;
            Pack pk = packs.get(i);
            double rx = x + pad, rw = w - pad * 2;
            String rid = key + ":" + i;
            float hp = pk.canToggle ? u.hp(rid) : 0;
            u.rr(rx, ry, rw, rowH, 12, c(0xffffff, 0.03f + 0.04f * hp));
            // Icon
            if (pk.icon != null) {
                Shape oc = u.g.getClip();
                u.g.clip(new java.awt.geom.RoundRectangle2D.Double(rx + 12, ry + 13, 40, 40, 20, 20));
                Object hint = u.g.getRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION);
                u.g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, pk.icon.getWidth() <= 64
                        ? java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                u.g.drawImage(pk.icon, (int) Math.round(rx + 12), (int) Math.round(ry + 13), 40, 40, null);
                if (hint != null) u.g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, hint);
                u.g.setClip(oc);
            } else {
                u.rr(rx + 12, ry + 13, 40, 40, 10, Ui.lg(rx + 12, ry + 13, rx + 52, ry + 53, pk.c1, pk.c2));
                String letter = pk.title.isEmpty() ? "?" : pk.title.substring(0, 1).toUpperCase();
                Font lf = Fonts.display(17);
                u.textMid(letter, rx + 32 - u.width(letter, lf) / 2, ry + 33, lf, c(0xffffff));
            }
            double tx = rx + 64, btnW = available ? 40 : 108;
            double tw = u.text(u.fit(pk.title, tf, rw - 64 - btnW - 24), tx, ry + 14, tf, c(TEXT));
            if (pk.required) chipInline(u, "Required", tx + tw + 8, ry + 14, MUTED);
            else if (pk.warning != null) chipInline(u, pk.warning, tx + tw + 8, ry + 14, WARN);
            if (!pk.desc.isEmpty()) u.text(u.fit(pk.desc, df, rw - 64 - btnW - 24), tx, ry + 36, df, c(MUTED));
            double bx = rx + rw - 12;
            double s = 32, by = ry + (rowH - s) / 2;
            if (available) {
                iconButton(u, "add:" + i, "plus", bx - s, by, s, pk.canToggle, view);
            } else {
                iconButton(u, "remove:" + i, "minus", bx - s, by, s, pk.canToggle, view);
                iconButton(u, "down:" + i, "chevron-down", bx - 2 * s - 6, by, s, pk.canDown, view);
                iconButton(u, "up:" + i, "chevron-up", bx - 3 * s - 12, by, s, pk.canUp, view);
            }
        }
        if (packs.isEmpty()) {
            String t = available ? (m.search != null && !m.search.text.isEmpty() ? "No packs match." : "Nothing else to add.") : "No active packs.";
            u.textMid(t, x + w / 2 - u.width(t, Fonts.inter(Fonts.REGULAR, 13)) / 2, ly + 40, Fonts.inter(Fonts.REGULAR, 13), c(DIM));
        }
        u.g.setClip(old);
        if (max > 0) scrollbar(u, "col" + key, x + w - 8, ly + 6, lh - 12, contentH, scroll, max);
        return scroll;
    }

    private static void chipInline(Ui u, String t, double x, double y, int color) {
        Font f = Fonts.inter(Fonts.BOLD, 10);
        double w = u.width(t, f) + 12;
        u.rr(x, y - 1, w, 18, 6, c(color, 0.14f));
        u.textMid(t, x + 6, y + 8, f, c(color));
    }
}
