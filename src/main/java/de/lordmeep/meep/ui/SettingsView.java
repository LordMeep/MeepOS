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
 * Settings-Übersicht (Options) und World-Options im Meep-Stil.
 * Aktionen: back, done, cancel, apply, fov (Slider), tile:<id>, row:<id>, seg:<id>:<i>, lock:<id>.
 */
public final class SettingsView {

    private SettingsView() {
    }

    // =====================================================================================
    // Rahmen
    // =====================================================================================

    private static double[] header(Ui u, String crumb, String title, double maxW) {
        double vw = u.f.vw, vh = u.f.vh;
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.78f));
        double w = Math.min(maxW, vw - 96), x = (vw - w) / 2;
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
        return new double[]{x, w, 100};
    }

    private static void hitClipped(Ui u, String id, double x, double y, double w, double h, double r, Rectangle2D view) {
        Rectangle2D rect = new Rectangle2D.Double(x, y, w, h).createIntersection(view);
        if (rect.getWidth() > 0 && rect.getHeight() > 0) u.hit(id, rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight(), r);
    }

    // =====================================================================================
    // Options (Übersicht)
    // =====================================================================================

    public static final class Tile {
        public String id, icon = "box", title, desc = "", hint;
        public boolean enabled = true, accent;
    }

    public static final class OptionsModel {
        public String crumb = "Home";
        public int fov = 70;
        public String fovLabel = "70";
        public List<Tile> tiles = new ArrayList<>();
        public double scroll, maxScroll;
    }

    /** Slider-Geometrie (vom Screen fürs Ziehen gelesen). */
    public static double fovX, fovW;
    public static final int FOV_MIN = 30, FOV_MAX = 110;

    public static void options(Ui u, OptionsModel m) {
        double[] p = header(u, m.crumb, "Settings", 1000);
        double x = p[0], w = p[1], y = p[2];
        Theme.Accent a = Theme.accent();

        // FOV-Karte
        double fh = 84;
        u.glass(x, y, w, fh, 18);
        u.rr(x + 20, y + 22, 40, 40, 12, Ui.lg(x + 20, y + 22, x + 60, y + 62, Ui.alpha(a.c1(), 0.28f), Ui.alpha(a.c2(), 0.22f)));
        u.drawIcon("eye", x + 29, y + 31, 22, c(lighten(a.c1())), 2f);
        u.text("Field of view", x + 76, y + 22, Fonts.inter(Fonts.SEMIBOLD, 15), c(TEXT_BRIGHT));
        u.text("How much of the world you see at once", x + 76, y + 44, Fonts.inter(Fonts.REGULAR, 12.5f), c(MUTED));
        double sx = x + w * 0.46, sw = w - (sx - x) - 120;
        fovX = sx;
        fovW = sw;
        double t = (m.fov - FOV_MIN) / (double) (FOV_MAX - FOV_MIN);
        double ty = y + fh / 2;
        float sp = u.hp("fov");
        u.rr(sx, ty - 3, sw, 6, 3, c(0xffffff, 0.10f));
        u.rr(sx, ty - 3, sw * t, 6, 3, Ui.lg(sx, 0, sx + sw, 0, a.c1(), a.c2()));
        double kx = sx + sw * t, kr = 9 + 2 * sp;
        u.shadow(kx - kr, ty - kr + 2, kr * 2, kr * 2, kr, 0.4f, 0x000000);
        u.rr(kx - kr, ty - kr, kr * 2, kr * 2, kr, c(TEXT_BRIGHT));
        u.hit("fov", sx - 12, y + 12, sw + 24, fh - 24, 10);
        Font vf = Fonts.inter(Fonts.BOLD, 14);
        u.textRight(m.fovLabel, x + w - 22, ty - 9, vf, c(TEXT_BRIGHT));
        y += fh + 22;

        // Kacheln
        int cols = w > 820 ? 3 : 2;
        double gap = 12, tw = (w - gap * (cols - 1)) / cols, th = 70;
        int rows = (m.tiles.size() + cols - 1) / cols;
        double viewH = u.f.vh - 84 - y, contentH = rows * (th + gap) - gap;
        m.maxScroll = Math.max(0, contentH - viewH);
        m.scroll = Math.max(0, Math.min(m.maxScroll, u.scrollFor("sv1", m.scroll)));
        Rectangle2D view = new Rectangle2D.Double(x - 12, y - 6, w + 24, viewH + 6);
        Shape old = u.g.getClip();
        u.g.clip(view);
        for (int i = 0; i < m.tiles.size(); i++) {
            Tile tl = m.tiles.get(i);
            double tx = x + (i % cols) * (tw + gap), tyy = y + (i / cols) * (th + gap) - m.scroll;
            if (tyy + th < y - 6 || tyy > y + viewH) continue;
            String id = "tile:" + tl.id;
            float hp = tl.enabled ? u.hp(id) : 0;
            u.rr(tx, tyy, tw, th, 16, c(0xffffff, 0.035f + 0.04f * hp));
            u.strokeRr(tx, tyy, tw, th, 16, c(tl.accent ? lighten(a.c1()) : 0xffffff, tl.accent ? 0.35f : 0.07f + 0.06f * hp));
            u.rr(tx + 18, tyy + 15, 40, 40, 12, tl.enabled
                    ? Ui.lg(tx + 18, tyy + 15, tx + 58, tyy + 55, Ui.alpha(a.c1(), 0.24f), Ui.alpha(a.c2(), 0.18f)) : c(0xffffff, 0.05f));
            u.drawIcon(tl.icon, tx + 27, tyy + 24, 22, c(tl.enabled ? lighten(a.c1()) : DIM), 2f);
            double lx = tx + 72, lw = tw - 72 - 40;
            u.text(u.fit(tl.title, Fonts.inter(Fonts.SEMIBOLD, 14.5f), lw), lx, tyy + 16, Fonts.inter(Fonts.SEMIBOLD, 14.5f), c(tl.enabled ? TEXT_BRIGHT : DIM));
            String sub = !tl.enabled && tl.hint != null ? tl.hint : tl.desc;
            u.text(u.fit(sub, Fonts.inter(Fonts.REGULAR, 12), lw), lx, tyy + 39, Fonts.inter(Fonts.REGULAR, 12), c(MUTED));
            if (tl.enabled) {
                u.drawIcon("chevron-right", tx + tw - 34, tyy + 25, 20, c(hp > 0 ? TEXT : DIM), 2f);
                hitClipped(u, id, tx, tyy, tw, th, 16, view);
            }
        }
        u.g.setClip(old);
        if (m.maxScroll > 0) {
            u.scrollbar("sv1", x + w + 14, y, viewH, contentH, m.scroll, m.maxScroll, 4, false);
        }
        double fy = u.f.vh - 64;
        u.button("done", x + w - 150, fy, 150, 42, "Done", Ui.Style.PRIMARY, "check");
    }

    // =====================================================================================
    // World options
    // =====================================================================================

    public enum Kind { SEGMENT, TOGGLE, LINK, PORT, VALUE }

    public static final class Row {
        public Kind kind;
        public String id, title, sub = "", hint, value;
        public boolean enabled = true, on;
        public String[] options;
        public int selected = -1;
        // Schloss (Difficulty)
        public boolean lock, locked, lockEnabled;
        // Port
        public TextField field;
        public String error;
    }

    public static final class Section {
        public String title;
        public List<Row> rows = new ArrayList<>();
    }

    public static final class WorldModel {
        public String crumb = "Game menu";
        public List<Section> sections = new ArrayList<>();
        public boolean canApply;
        public double scroll, maxScroll;
    }

    private static double rowHeight(Row r) {
        return r.kind == Kind.SEGMENT ? 86 : 64;
    }

    public static void world(Ui u, WorldModel m) {
        double[] p = header(u, m.crumb, "World options", 860);
        double x = p[0], w = p[1], top = p[2];
        double viewH = u.f.vh - 80 - top;
        double contentH = 0;
        for (Section s : m.sections) {
            contentH += 34;
            for (Row r : s.rows) contentH += rowHeight(r) + 8;
            contentH += 16;
        }
        m.maxScroll = Math.max(0, contentH - viewH);
        m.scroll = Math.max(0, Math.min(m.maxScroll, u.scrollFor("sv2", m.scroll)));
        Rectangle2D view = new Rectangle2D.Double(x - 12, top, w + 24, viewH);
        Shape old = u.g.getClip();
        u.g.clip(view);
        double y = top - m.scroll;
        for (Section s : m.sections) {
            u.text(s.title.toUpperCase(), x + 4, y + 8, Fonts.inter(Fonts.BOLD, 11), c(MUTED));
            y += 34;
            for (Row r : s.rows) {
                double h = rowHeight(r);
                if (y + h >= top && y <= top + viewH) row(u, r, x, y, w, h, view, y >= top && y + h <= top + viewH);
                y += h + 8;
            }
            y += 16;
        }
        u.g.setClip(old);
        if (m.maxScroll > 0) {
            u.scrollbar("sv2", x + w + 14, top, viewH, contentH, m.scroll, m.maxScroll, 4, false);
        }
        double fy = u.f.vh - 64;
        u.rr(0, fy - 14, u.f.vw, 1, 0, c(0xffffff, 0.06f));
        if (m.canApply) u.button("apply", x + w - 170, fy, 170, 42, "Apply changes", Ui.Style.PRIMARY, "check");
        else {
            u.rr(x + w - 170, fy, 170, 42, 10, c(0xffffff, 0.04f));
            Font bf = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
            u.textMid("Apply changes", x + w - 85 - u.width("Apply changes", bf) / 2, fy + 21, bf, c(DIM));
        }
        u.button("cancel", x + w - 170 - 12 - 120, fy, 120, 42, "Cancel", Ui.Style.SECONDARY, null);
    }

    private static void row(Ui u, Row r, double x, double y, double w, double h, Rectangle2D view, boolean fullyVisible) {
        String id = "row:" + r.id;
        boolean clickable = r.enabled && (r.kind == Kind.TOGGLE || r.kind == Kind.LINK || r.kind == Kind.VALUE);
        float hp = clickable ? u.hp(id) : 0;
        u.rr(x, y, w, h, 14, c(0xffffff, 0.035f + 0.03f * hp));
        u.strokeRr(x, y, w, h, 14, c(0xffffff, 0.07f));
        Font tf = Fonts.inter(Fonts.SEMIBOLD, 14), sf = Fonts.inter(Fonts.REGULAR, 12);
        int titleCol = r.enabled ? TEXT : DIM;
        String sub = !r.enabled && r.hint != null && !r.hint.isBlank() ? r.hint : r.sub;
        double ctrlW = switch (r.kind) {
            case TOGGLE -> 60;
            case LINK -> 40;
            case PORT -> 200;
            case VALUE -> 140;
            default -> 0;
        };
        u.text(u.fit(r.title, tf, w - 36 - ctrlW), x + 18, y + (r.kind == Kind.SEGMENT ? 12 : 13), tf, c(titleCol));
        if (sub != null && !sub.isBlank()) {
            u.text(u.fit(sub, sf, w - 36 - ctrlW - (r.kind == Kind.SEGMENT ? 0 : 20)), x + 18,
                    y + (r.kind == Kind.SEGMENT ? 32 : 35), sf, c(!r.enabled && r.hint != null ? WARN : MUTED));
        }
        switch (r.kind) {
            case TOGGLE -> {
                if (fullyVisible) {
                    if (r.enabled) u.toggle(id, x + w - 18 - 42, y + (h - 24) / 2, r.on);
                    else {
                        // ausgegraut und gar nicht anklickbar, wie beim Erstellen einer Hardcore-Welt
                        u.withAlpha(0.35f, () -> u.toggle(id, x + w - 18 - 42, y + (h - 24) / 2, false));
                        u.f.hits.removeIf(hh -> hh.id().equals(id));
                    }
                }
            }
            case LINK -> u.drawIcon("chevron-right", x + w - 36, y + (h - 20) / 2, 20, c(r.enabled ? (hp > 0 ? TEXT : MUTED) : DIM), 2f);
            case VALUE -> {
                Font vf = Fonts.inter(Fonts.BOLD, 12);
                String v = r.value == null ? "" : r.value;
                double cw = u.width(v, vf) + 20;
                u.rr(x + w - 18 - cw, y + (h - 26) / 2, cw, 26, 8, c(0xffffff, r.enabled ? 0.08f : 0.04f));
                u.textMid(v, x + w - 18 - cw + 10, y + h / 2, vf, c(r.enabled ? TEXT : DIM));
            }
            case PORT -> {
                if (fullyVisible) {
                    double fw = 180, fx = x + w - 18 - fw;
                    if (r.enabled) {
                        u.textField("f:port", fx, y + (h - 36) / 2, fw, 36, r.field, Fonts.inter(Fonts.MEDIUM, 13.5f), null, 0);
                        if (r.error != null) u.strokeRr(fx, y + (h - 36) / 2, fw, 36, 8, c(BAD, 0.8f));
                    } else {
                        u.rr(fx, y + (h - 36) / 2, fw, 36, 8, c(0xffffff, 0.03f));
                        u.text(r.field.text.isEmpty() ? r.field.placeholder : r.field.text, fx + 12, y + h / 2 - 8,
                                Fonts.inter(Fonts.MEDIUM, 13.5f), c(DIM));
                    }
                }
                if (r.error != null) u.text(u.fit(r.error, sf, w - 260), x + 18, y + 35, sf, c(BAD));
            }
            case SEGMENT -> {
                Font f = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
                double sx = x + 18, sy = y + 50;
                Theme.Accent a = Theme.accent();
                for (int i = 0; i < r.options.length; i++) {
                    String sid = "seg:" + r.id + ":" + i;
                    boolean on = r.selected == i;
                    float p = r.enabled ? u.hp(sid) : 0;
                    double bw = u.width(r.options[i], f) + 26;
                    if (on) {
                        u.rr(sx, sy, bw, 28, 9, Ui.lg(sx, 0, sx + bw, 0, Ui.alpha(a.c1(), r.enabled ? 0.28f : 0.12f), Ui.alpha(a.c2(), r.enabled ? 0.26f : 0.1f)));
                        u.strokeRr(sx, sy, bw, 28, 9, c(lighten(a.c1()), r.enabled ? 0.5f : 0.2f));
                    } else {
                        u.rr(sx, sy, bw, 28, 9, c(0xffffff, 0.04f + 0.04f * p));
                    }
                    u.textMid(r.options[i], sx + 13, sy + 14, f, c(!r.enabled ? DIM : on ? TEXT_BRIGHT : SOFT));
                    if (r.enabled) hitClipped(u, sid, sx, sy, bw, 28, 9, view);
                    sx += bw + 6;
                }
                if (r.lock) {
                    String lid = "lock:" + r.id;
                    float lp = r.lockEnabled ? u.hp(lid) : 0;
                    double lx = x + w - 18 - 120, ly = y + 48;
                    u.rr(lx, ly, 120, 32, 10, c(r.locked ? WARN : 0xffffff, r.locked ? 0.14f : 0.05f + 0.05f * lp));
                    u.strokeRr(lx, ly, 120, 32, 10, c(r.locked ? WARN : 0xffffff, r.locked ? 0.4f : 0.09f));
                    u.drawIcon(r.locked ? "lock" : "unlock", lx + 12, ly + 8, 16, c(r.locked ? WARN : r.lockEnabled ? SOFT : DIM), 2f);
                    u.textMid(r.locked ? "Locked" : "Lock", lx + 36, ly + 16, Fonts.inter(Fonts.SEMIBOLD, 12.5f), c(r.locked ? WARN : r.lockEnabled ? SOFT : DIM));
                    if (r.lockEnabled) hitClipped(u, lid, lx, ly, 120, 32, 10, view);
                }
            }
        }
        if (clickable) hitClipped(u, id, x, y, w, h, 14, view);
    }
}
