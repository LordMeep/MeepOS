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
 * Superflat anpassen, Superflat-Vorlagen und Einzel-Biom („Single biome“). Reine Zeichen-Logik.
 * Aktionen: back, done, cancel, layer:i, layer:i:up|down|del, presets, code:copy, code:apply, preset:i, biome:i.
 */
public final class FlatWorldView {

    private FlatWorldView() {
    }

    // =====================================================================================
    // Schichten
    // =====================================================================================

    public static final class Layer {
        public String block, name;
        public int height, from, to;
    }

    public static final class LayersModel {
        /** Oben → unten (oberste Schicht zuerst). */
        public final List<Layer> layers = new ArrayList<>();
        public int selected = -1;
        public String biome = "";
        public TextField code;
        public String codeNote = "";
        public boolean codeError;
        public double scroll, max;
    }

    public static void layers(Ui u, LayersModel m) {
        int total = 0;
        for (Layer l : m.layers) total += l.height;
        double[] p = AdvancedView.page(u, "Create world", "Superflat", total + (total == 1 ? " block" : " blocks") + " tall");
        double x = p[0], w = p[1], y = p[2];
        Theme.Accent a = Theme.accent();
        double gap = 24, rightW = Math.min(340, w * 0.36), leftW = w - rightW - gap;
        double viewTop = y, viewH = u.f.vh - 80 - viewTop;

        // ---------- Liste der Schichten (Karte)
        u.text("LAYERS", x + 4, viewTop, Fonts.inter(Fonts.BOLD, 11), c(MUTED));
        u.textRight("Top to bottom", x + leftW - 4, viewTop, Fonts.inter(Fonts.BOLD, 11), c(DIM));
        double ly = viewTop + 24, lh = viewH - 24;
        u.rr(x, ly, leftW, lh, 18, c(0xffffff, 0.025f));
        u.strokeRr(x, ly, leftW, lh, 18, c(0xffffff, 0.06f));
        double rowH = 58, rg = 6, pad = 8;
        double contentH = Math.max(0, m.layers.size() * (rowH + rg) - rg) + pad * 2;
        m.max = Math.max(0, contentH - lh);
        m.scroll = Math.max(0, Math.min(m.max, u.scrollFor("layers", m.scroll)));
        Rectangle2D view = new Rectangle2D.Double(x, ly, leftW, lh);
        Shape old = u.g.getClip();
        u.g.clip(view);
        Font nf = Fonts.inter(Fonts.SEMIBOLD, 14), sf = Fonts.inter(Fonts.REGULAR, 12);
        double ry = ly + pad - m.scroll;
        for (int i = 0; i < m.layers.size(); i++, ry += rowH + rg) {
            if (ry + rowH < ly || ry > ly + lh) continue;
            Layer l = m.layers.get(i);
            double rx = x + pad, rw = leftW - pad * 2;
            String id = "layer:" + i;
            boolean sel = i == m.selected;
            float hp = u.hp(id);
            u.rr(rx, ry, rw, rowH, 12, sel ? Ui.lg(rx, ry, rx + rw, ry, Ui.alpha(a.c1(), 0.16f), Ui.alpha(a.c2(), 0.08f)) : c(0xffffff, 0.03f + 0.04f * hp));
            if (sel) u.strokeRr(rx, ry, rw, rowH, 12, c(lighten(a.c1()), 0.45f));
            AdvancedView.hitClipped(u, id, rx, ry, rw, rowH, 12, view);
            u.rr(rx + 10, ry + 9, 40, 40, 10, c(0xffffff, 0.06f));
            u.f.item(l.block, rx + 18, ry + 17, 24, view);
            double tx = rx + 62;
            double btnArea = 3 * 34 + 92;
            u.text(u.fit(l.name, nf, rw - 62 - btnArea - 12), tx, ry + 11, nf, c(TEXT_BRIGHT));
            String range = l.height == 1 ? "Y " + l.from : "Y " + l.from + " to " + l.to;
            u.text(range, tx, ry + 31, sf, c(MUTED));
            // Höhe mit − / +
            double bx = rx + rw - 10 - 34;
            iconBtn(u, id + ":del", "trash", bx, ry + 12, 34, true, view, true);
            bx -= 12 + 30;
            iconBtn(u, id + ":up", "plus", bx, ry + 14, 30, true, view, false);
            String hs = "× " + l.height;
            Font hf = Fonts.inter(Fonts.SEMIBOLD, 13);
            double hw = Math.max(44, u.width(hs, hf) + 16);
            bx -= hw + 4;
            u.rr(bx, ry + 15, hw, 28, 8, c(0xffffff, 0.05f));
            u.textMid(hs, bx + (hw - u.width(hs, hf)) / 2, ry + 29, hf, c(TEXT));
            bx -= 4 + 30;
            iconBtn(u, id + ":down", "minus", bx, ry + 14, 30, l.height > 1, view, false);
        }
        if (m.layers.isEmpty()) {
            u.text("No layers – the world will be empty void.", x + 22, ly + 22, Fonts.inter(Fonts.REGULAR, 13.5f), c(MUTED));
        }
        u.g.setClip(old);
        if (m.max > 0) AdvancedView.scrollbar(u, "layers", x + leftW + 6, ly, lh, contentH, m.scroll, m.max);

        // ---------- Rechte Spalte: Biom + Code
        double cx = x + leftW + gap;
        u.text("WORLD", cx + 4, viewTop, Fonts.inter(Fonts.BOLD, 11), c(MUTED));
        double cy = viewTop + 24;
        u.rr(cx, cy, rightW, 74, 16, c(0xffffff, 0.035f));
        u.strokeRr(cx, cy, rightW, 74, 16, c(0xffffff, 0.07f));
        u.rr(cx + 16, cy + 17, 40, 40, 12, c(0xffffff, 0.06f));
        u.drawIcon("tree", cx + 26, cy + 27, 20, c(lighten(a.c1())), 2f);
        u.text("Biome", cx + 70, cy + 16, Fonts.inter(Fonts.REGULAR, 12), c(MUTED));
        u.text(u.fit(m.biome, Fonts.inter(Fonts.SEMIBOLD, 14.5f), rightW - 86), cx + 70, cy + 34, Fonts.inter(Fonts.SEMIBOLD, 14.5f), c(TEXT_BRIGHT));
        cy += 74 + 12;
        u.button("presets", cx, cy, rightW, 42, "Browse presets", Ui.Style.SECONDARY, "layers");
        cy += 42 + 26;

        u.text("PRESET CODE", cx + 4, cy, Fonts.inter(Fonts.BOLD, 11), c(MUTED));
        cy += 22;
        u.textField("f:code", cx, cy, rightW, 40, m.code, Fonts.mono(false, 12.5f), null, 0, 14);
        cy += 40 + 10;
        double hb = (rightW - 10) / 2;
        u.button("code:copy", cx, cy, hb, 38, "Copy", Ui.Style.SECONDARY, "copy");
        u.button("code:apply", cx + hb + 10, cy, hb, 38, "Apply code", Ui.Style.SECONDARY, "check");
        cy += 38 + 12;
        String note = m.codeNote.isEmpty() ? "Share this code or paste one from a friend." : m.codeNote;
        for (String line : DisconnectedView.wrap(u, note, Fonts.inter(Fonts.REGULAR, 12), rightW - 8, 3)) {
            u.text(line, cx + 4, cy, Fonts.inter(Fonts.REGULAR, 12), c(m.codeError ? WARN : DIM));
            cy += 17;
        }

        AdvancedView.footer(u, x, w, null, null, null, true);
    }

    private static void iconBtn(Ui u, String id, String icon, double x, double y, double s, boolean enabled, Rectangle2D view, boolean danger) {
        float hp = enabled ? u.hp(id) : 0;
        int base = danger ? 0xf87171 : 0xffffff;
        u.rr(x, y, s, s, s / 2, c(danger && hp > 0 ? base : 0xffffff, enabled ? 0.05f + 0.08f * hp : 0.02f));
        u.drawIcon(icon, x + (s - 16) / 2, y + (s - 16) / 2, 16, c(!enabled ? DIM : danger && hp > 0 ? base : SOFT, enabled ? 1f : 0.5f), 2f);
        if (enabled) AdvancedView.hitClipped(u, id, x, y, s, s, s / 2, view);
    }

    // =====================================================================================
    // Vorlagen
    // =====================================================================================

    public static final class Preset {
        public String name, icon, summary;
    }

    public static final class PresetsModel {
        public final List<Preset> presets = new ArrayList<>();
        public int selected = -1;
        public double scroll, max;
    }

    public static void presets(Ui u, PresetsModel m) {
        double[] p = AdvancedView.page(u, "Superflat", "Presets", m.presets.size() + " presets");
        double x = p[0], w = p[1], y = p[2];
        Theme.Accent a = Theme.accent();
        double cols = w > 820 ? 3 : 2, gap = 12, tileW = (w - gap * (cols - 1)) / cols, tileH = 84;
        double viewTop = y, viewH = u.f.vh - 80 - viewTop;
        int rows = (int) Math.ceil(m.presets.size() / cols);
        double contentH = Math.max(0, rows * (tileH + gap) - gap);
        m.max = Math.max(0, contentH - viewH);
        m.scroll = Math.max(0, Math.min(m.max, u.scrollFor("presets", m.scroll)));
        Rectangle2D view = new Rectangle2D.Double(x - 8, viewTop, w + 16, viewH);
        Shape old = u.g.getClip();
        u.g.clip(view);
        Font nf = Fonts.inter(Fonts.SEMIBOLD, 14.5f), sf = Fonts.inter(Fonts.REGULAR, 12);
        for (int i = 0; i < m.presets.size(); i++) {
            int col = (int) (i % cols), row = (int) (i / cols);
            double tx = x + col * (tileW + gap), ty = viewTop + row * (tileH + gap) - m.scroll;
            if (ty + tileH < viewTop || ty > viewTop + viewH) continue;
            Preset pr = m.presets.get(i);
            String id = "preset:" + i;
            boolean sel = i == m.selected;
            float hp = u.hp(id);
            u.rr(tx, ty, tileW, tileH, 16, sel ? Ui.lg(tx, ty, tx + tileW, ty, Ui.alpha(a.c1(), 0.16f), Ui.alpha(a.c2(), 0.08f)) : c(0xffffff, 0.035f + 0.035f * hp));
            u.strokeRr(tx, ty, tileW, tileH, 16, c(sel ? lighten(a.c1()) : 0xffffff, sel ? 0.5f : 0.07f));
            u.rr(tx + 16, ty + 18, 48, 48, 12, c(0xffffff, 0.06f));
            if (pr.icon != null) u.f.item(pr.icon, tx + 24, ty + 26, 32, view);
            u.text(u.fit(pr.name, nf, tileW - 96), tx + 78, ty + 20, nf, c(TEXT_BRIGHT));
            List<String> lines = DisconnectedView.wrap(u, pr.summary, sf, tileW - 96, 2);
            for (int l = 0; l < lines.size(); l++) u.text(lines.get(l), tx + 78, ty + 42 + l * 16, sf, c(MUTED));
            if (sel) u.drawIcon("check", tx + tileW - 32, ty + 14, 18, c(lighten(a.c1())), 2.2f);
            AdvancedView.hitClipped(u, id, tx, ty, tileW, tileH, 16, view);
        }
        if (m.presets.isEmpty()) u.text("No presets available.", x, viewTop + 8, Fonts.inter(Fonts.REGULAR, 13.5f), c(MUTED));
        u.g.setClip(old);
        if (m.max > 0) AdvancedView.scrollbar(u, "presets", x + w + 10, viewTop, viewH, contentH, m.scroll, m.max);
        AdvancedView.footer(u, x, w, null, null, null, true);
        u.text("Double-click a preset to use it right away.", x, u.f.vh - 72 + 30, Fonts.inter(Fonts.REGULAR, 12), c(DIM));
    }

    // =====================================================================================
    // Einzel-Biom
    // =====================================================================================

    public static final class Biome {
        public String name, id;
    }

    public static final class BiomesModel {
        public final List<Biome> biomes = new ArrayList<>();
        public int selected = -1;
        public String selectedName = "";
        public TextField search;
        public double scroll, max;
    }

    public static void biomes(Ui u, BiomesModel m) {
        double[] p = AdvancedView.page(u, "Create world", "Single biome", m.selectedName);
        double x = p[0], w = p[1], y = p[2];
        Theme.Accent a = Theme.accent();
        u.textField("f:search", x, y, Math.min(360, w), 38, m.search, Fonts.inter(Fonts.MEDIUM, 13.5f), null, 0, 36);
        u.drawIcon("search", x + 12, y + 11, 16, c(MUTED), 2f);
        u.textRight(m.biomes.size() + (m.biomes.size() == 1 ? " biome" : " biomes"), x + w, y + 12, Fonts.inter(Fonts.MEDIUM, 12.5f), c(DIM));
        double viewTop = y + 56, viewH = u.f.vh - 80 - viewTop;
        double cols = w > 820 ? 3 : 2, gap = 10, tileW = (w - gap * (cols - 1)) / cols, tileH = 58;
        int rows = (int) Math.ceil(m.biomes.size() / cols);
        double contentH = Math.max(0, rows * (tileH + gap) - gap);
        m.max = Math.max(0, contentH - viewH);
        m.scroll = Math.max(0, Math.min(m.max, u.scrollFor("biomes", m.scroll)));
        Rectangle2D view = new Rectangle2D.Double(x - 8, viewTop, w + 16, viewH);
        Shape old = u.g.getClip();
        u.g.clip(view);
        Font nf = Fonts.inter(Fonts.SEMIBOLD, 13.5f), sf = Fonts.inter(Fonts.REGULAR, 11.5f);
        for (int i = 0; i < m.biomes.size(); i++) {
            int col = (int) (i % cols), row = (int) (i / cols);
            double tx = x + col * (tileW + gap), ty = viewTop + row * (tileH + gap) - m.scroll;
            if (ty + tileH < viewTop || ty > viewTop + viewH) continue;
            Biome b = m.biomes.get(i);
            String id = "biome:" + i;
            boolean sel = i == m.selected;
            float hp = u.hp(id);
            u.rr(tx, ty, tileW, tileH, 14, sel ? Ui.lg(tx, ty, tx + tileW, ty, Ui.alpha(a.c1(), 0.16f), Ui.alpha(a.c2(), 0.08f)) : c(0xffffff, 0.035f + 0.035f * hp));
            u.strokeRr(tx, ty, tileW, tileH, 14, c(sel ? lighten(a.c1()) : 0xffffff, sel ? 0.5f : 0.06f));
            u.drawIcon(biomeIcon(b.id), tx + 16, ty + 19, 20, c(sel ? lighten(a.c1()) : SOFT), 2f);
            u.text(u.fit(b.name, nf, tileW - 80), tx + 50, ty + 11, nf, c(TEXT_BRIGHT));
            u.text(u.fit(b.id, sf, tileW - 80), tx + 50, ty + 31, sf, c(DIM));
            if (sel) u.drawIcon("check", tx + tileW - 32, ty + 20, 18, c(lighten(a.c1())), 2.2f);
            AdvancedView.hitClipped(u, id, tx, ty, tileW, tileH, 14, view);
        }
        if (m.biomes.isEmpty()) u.text("No biome matches.", x, viewTop + 8, Fonts.inter(Fonts.REGULAR, 13.5f), c(MUTED));
        u.g.setClip(old);
        if (m.max > 0) AdvancedView.scrollbar(u, "biomes", x + w + 10, viewTop, viewH, contentH, m.scroll, m.max);
        AdvancedView.footer(u, x, w, null, null, null, true);
    }

    private static String biomeIcon(String id) {
        String p = id.substring(id.indexOf(':') + 1);
        if (p.contains("swamp") || p.contains("mangrove")) return "rain";
        if (p.contains("ocean") || p.contains("river") || p.contains("beach")) return "waves";
        if (p.contains("snow") || p.contains("frozen") || p.contains("ice") || p.equals("grove")) return "snow";
        if (p.contains("desert") || p.contains("badlands") || p.contains("savanna") || p.contains("nether") || p.contains("basalt") || p.contains("crimson") || p.contains("warped")) return "flame";
        if (p.contains("end") || p.contains("void")) return "moon";
        if (p.contains("peak") || p.contains("hill") || p.contains("slope") || p.contains("mountain")) return "chart";
        if (p.contains("cave") || p.contains("deep_dark")) return "circle";
        return "tree";
    }
}
