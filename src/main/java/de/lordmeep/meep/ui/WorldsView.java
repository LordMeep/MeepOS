package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.BAD;
import static de.lordmeep.meep.ui.Theme.DIM;
import static de.lordmeep.meep.ui.Theme.MUTED;
import static de.lordmeep.meep.ui.Theme.SOFT;
import static de.lordmeep.meep.ui.Theme.TEXT;
import static de.lordmeep.meep.ui.Theme.TEXT_BRIGHT;
import static de.lordmeep.meep.ui.Theme.WARN;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Singleplayer als Kachelraster plus Dialoge „Edit world“ und „Delete world?“. Reines Java.
 * Aktionen: create, sort, filter:*, world:i, play:i, wedit:i, wmore:i, menu:*, dlg:*, plus Seitenleiste.
 */
public final class WorldsView {

    public static final class World {
        public String name = "", folder = "", mode = "Survival", version = "", lastPlayed = "", time;
        public BufferedImage icon;
        public int c1 = 0x4ade80, c2 = 0x0ea5e9;
        public boolean cheats, hardcore, locked, warn;
        public String warning = "";
    }

    public static final class Edit {
        public TextField name;
        public String folder = "", mode = "", size = "…", lastBackup = "", backups = "";
        public BufferedImage icon;
        public int c1 = 0x4ade80, c2 = 0x0ea5e9;
        public boolean confirmDelete;
        public String status = "";
    }

    public static final class Model {
        public String account = "Player";
        public boolean wrapped, loading;
        public List<World> worlds = new ArrayList<>();
        public int total;
        public String played = "";
        public String filter = "all", sort = "Last played";
        public TextField search;
        public double scroll, maxScroll;
        public int menuFor = -1;
        public Edit edit;
        public String error;
    }

    /** Position des „…“-Buttons (vom Screen gesetzt). */
    public static double menuX, menuY;

    private WorldsView() {
    }

    public static void draw(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.45f));
        ShellView.sidebar(u, "singleplayer", m.account, m.wrapped);
        double x0 = ShellView.contentLeft() + 36, right = vw - 36, cw = right - x0;

        u.text("Singleplayer", x0, 30, Fonts.display(30), c(TEXT_BRIGHT));
        String sub = m.total + (m.total == 1 ? " world" : " worlds") + (m.played.isEmpty() ? "" : " · " + m.played + " played this year");
        u.text(sub, x0, 70, Fonts.inter(Fonts.REGULAR, 13), c(MUTED));

        double bx = right - 150;
        u.button("create", bx, 30, 150, 42, "Create world", Ui.Style.PRIMARY, "plus");
        double sw = Math.min(240, bx - 10 - (x0 + 260));
        if (sw > 120 && m.search != null) {
            bx -= 10 + sw;
            m.search.placeholder = "Search worlds";
            u.textField("search", bx, 30, sw, 42, m.search, Fonts.inter(Fonts.REGULAR, 13.5f), null, 0, 42);
            u.drawIcon("search", bx + 14, 30 + 12, 18, c(m.search.focused ? lighten(Theme.accent().c1()) : MUTED), 2f);
        }

        // Filter + Sortierung
        double fx = x0, fy = 98;
        String[][] filters = {{"all", "All " + m.total}, {"survival", "Survival"}, {"creative", "Creative"}, {"hardcore", "Hardcore"}};
        Font ff = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
        for (String[] f : filters) {
            String id = "filter:" + f[0];
            boolean on = m.filter.equals(f[0]);
            double w = u.width(f[1], ff) + 26;
            float p = u.hp(id);
            if (on) {
                u.rr(fx, fy, w, 30, 15, c(Theme.accent().c1(), 0.16f));
                u.strokeRr(fx, fy, w, 30, 15, c(lighten(Theme.accent().c1()), 0.45f));
            } else {
                u.rr(fx, fy, w, 30, 15, c(0xffffff, 0.04f + 0.04f * p));
                u.strokeRr(fx, fy, w, 30, 15, c(0xffffff, 0.08f));
            }
            u.textMid(f[1], fx + 13, fy + 15, ff, c(on ? TEXT_BRIGHT : SOFT));
            u.hit(id, fx, fy, w, 30, 15);
            fx += w + 8;
        }
        Font sf = Fonts.inter(Fonts.REGULAR, 12.5f), sfb = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
        double sortW = u.width("Sort: ", sf) + u.width(m.sort, sfb) + 22;
        double sx = right - sortW;
        float sp = u.hp("sort");
        if (sp > 0) u.rr(sx - 10, fy, sortW + 16, 30, 10, c(0xffffff, 0.05f * sp));
        double tx = sx + u.textMid("Sort: ", sx, fy + 15, sf, c(MUTED));
        tx += u.textMid(m.sort, tx, fy + 15, sfb, c(TEXT));
        u.drawIcon("chevron-updown", tx + 4, fy + 8, 14, c(MUTED), 2f);
        u.hit("sort", sx - 10, fy, sortW + 16, 30, 10);

        if (m.loading) {
            u.text("Loading worlds…", x0, 170, Fonts.inter(Fonts.MEDIUM, 14), c(MUTED));
        } else if (m.error != null) {
            u.text(m.error, x0, 170, Fonts.inter(Fonts.MEDIUM, 14), c(BAD));
        } else {
            grid(u, m, x0, cw, 150, vh);
        }

        ShellView.overlay(u); // aufgeklappte Leiste über dem Inhalt, aber unter Menüs und Dialogen
        if (m.menuFor >= 0 && m.menuFor < m.worlds.size() && m.edit == null) menu(u, m);
        if (m.edit != null) editDialog(u, m.edit);
    }

    // ---------- Raster ----------

    private static void grid(Ui u, Model m, double x0, double cw, double top, double vh) {
        double gap = 16, th = 228;
        int cols = Math.max(2, (int) ((cw + gap) / 300));
        double tw = (cw - gap * (cols - 1)) / cols;
        int count = m.worlds.size() + 1;
        int rows = (count + cols - 1) / cols;
        double contentH = rows * th + (rows - 1) * gap, viewH = vh - top - 24;
        m.maxScroll = Math.max(0, contentH - viewH);
        m.scroll = Math.max(0, Math.min(m.maxScroll, u.scrollFor("grid", m.scroll)));
        Shape oldClip = u.g.getClip();
        Rectangle2D view = new Rectangle2D.Double(x0 - 24, top - 12, cw + 48, viewH + 12);
        u.g.clip(view);
        for (int i = 0; i < count; i++) {
            double x = x0 + (i % cols) * (tw + gap), y = top + (i / cols) * (th + gap) - m.scroll;
            if (y + th < top - 12 || y > top + viewH) continue;
            if (i == m.worlds.size()) newTile(u, x, y, tw, th, view);
            else tile(u, m, i, m.worlds.get(i), x, y, tw, th, view);
        }
        if (m.worlds.isEmpty() && m.search != null && !m.search.text.isEmpty()) {
            u.text("No worlds match “" + m.search.text + "”.", x0, top + th + 30, Fonts.inter(Fonts.REGULAR, 13.5f), c(MUTED));
        }
        u.g.setClip(oldClip);
        if (m.maxScroll > 0) {
            u.scrollbar("grid", x0 + cw + 18, top, viewH, contentH, m.scroll, m.maxScroll, 4, false);
        }
    }

    private static void hitClipped(Ui u, String id, double x, double y, double w, double h, double r, Rectangle2D view) {
        Rectangle2D rect = new Rectangle2D.Double(x, y, w, h).createIntersection(view);
        if (rect.getWidth() > 0 && rect.getHeight() > 0) u.hit(id, rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight(), r);
    }

    /** Bild-Bereich (Welt-Icon groß, sonst Verlauf mit Blockmuster). */
    public static void artwork(Ui u, BufferedImage icon, int c1, int c2, double x, double y, double w, double h, double r, boolean roundBottom) {
        Shape old = u.g.getClip();
        u.g.clip(roundBottom ? new RoundRectangle2D.Double(x, y, w, h, r * 2, r * 2)
                : new RoundRectangle2D.Double(x, y, w, h + r * 2, r * 2, r * 2));
        u.g.clip(new Rectangle2D.Double(x, y, w, h));
        if (icon != null) {
            double s = Math.max(w / icon.getWidth(), h / icon.getHeight());
            double iw = icon.getWidth() * s, ih = icon.getHeight() * s;
            u.g.drawImage(icon, (int) Math.round(x + (w - iw) / 2), (int) Math.round(y + (h - ih) / 2), (int) Math.ceil(iw), (int) Math.ceil(ih), null);
        } else {
            u.rr(x, y, w, h, 0, Ui.lg(x, y, x + w, y + h, c1, c2));
            u.g.setPaint(c(0xffffff, 0.07f));
            double cell = 18;
            for (double gx = x; gx < x + w; gx += cell) {
                for (double gy = y; gy + cell <= y + h + 2; gy += cell) {
                    if (((int) ((gx - x) / cell) + (int) ((gy - y) / cell)) % 3 == 0) u.g.fill(new Rectangle2D.Double(gx, gy, cell - 2, cell - 2));
                }
            }
        }
        u.rr(x, y + h * 0.45, w, h * 0.55, 0, Ui.lg(0, y + h * 0.45, 0, y + h, Ui.alpha(0x000000, 0.01f), Ui.alpha(0x000000, 0.45f)));
        u.g.setClip(old);
    }

    private static void chip(Ui u, String text, double x, double y, int bg, int fg, boolean alignRight) {
        Font f = Fonts.inter(Fonts.BOLD, 11);
        double w = u.width(text, f) + 16;
        double cx = alignRight ? x - w : x;
        u.rr(cx, y, w, 22, 7, c(bg, 0.72f));
        u.textMid(text, cx + 8, y + 11, f, c(fg));
    }

    private static int modeColor(World w) {
        return w.hardcore ? 0xef4444 : switch (w.mode) {
            case "Creative" -> 0x8b5cf6;
            case "Adventure" -> 0xf59e0b;
            case "Spectator" -> 0x64748b;
            default -> 0x16a34a;
        };
    }

    private static void tile(Ui u, Model m, int i, World w, double x, double y, double tw, double th, Rectangle2D view) {
        String id = "world:" + i;
        u.beginCard(id, x, y, tw, th, 20);
        u.glass(x, y, tw, th, 20);
        hitClipped(u, id, x, y, tw, th, 20, view);
        float focus = u.f.focusProg.getOrDefault(id, 0f);
        boolean hovered = focus > 0.5f && m.edit == null;

        double ih = 118;
        artwork(u, w.icon, w.c1, w.c2, x, y, tw, ih, 20, false);
        chip(u, w.hardcore ? "Hardcore" : w.mode, x + 12, y + 12, modeColor(w), 0xffffff, false);
        if (!w.version.isEmpty()) chip(u, w.version, x + tw - 12, y + 12, 0x0b0f15, SOFT, true);
        if (hovered && !w.locked) {
            float p = u.hp("play:" + i);
            Theme.Accent a = Theme.accent();
            double cx = x + tw / 2, cy = y + ih / 2, r = 27 + 2 * p;
            // weicher Schein statt Ringe
            double gr = r + 18;
            u.g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Double(cx, cy + 3), (float) gr, new float[]{(float) (r / gr), 1f},
                    new java.awt.Color[]{c(a.c1(), 0.26f + 0.12f * p), c(a.c1(), 0f)}));
            u.g.fill(new java.awt.geom.Ellipse2D.Double(cx - gr, cy + 3 - gr, gr * 2, gr * 2));
            u.g.setPaint(Ui.lg(cx - r, cy - r, cx + r, cy + r, a.c1(), a.c2()));
            u.g.fill(new java.awt.geom.Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
            // Dreieck größer und optisch mittig (Schwerpunkt in die Mitte, minimal nach rechts)
            double s = 30;
            Icons.play(u.g, cx - s * 11.67 / 24 + 1, cy - s / 2, s, c(a.onAccent()));
            u.hit("play:" + i, cx - r, cy - r, r * 2, r * 2, r);
        }

        double px = x + 18, py = y + ih + 14;
        Font nf = Fonts.inter(Fonts.BOLD, 16);
        u.text(u.fit(w.name, nf, tw - 36), px, py, nf, c(TEXT_BRIGHT));
        Font lf = Fonts.inter(Fonts.REGULAR, 12), bf = Fonts.inter(Fonts.BOLD, 12);
        double lx = px + u.text("Last played ", px, py + 24, lf, c(MUTED));
        u.text(w.lastPlayed, lx, py + 24, bf, c(TEXT));
        if (w.time != null) {
            double tw2 = u.width(w.time, bf);
            u.text(w.time, x + tw - 18 - tw2, py + 24, bf, c(TEXT));
            u.textRight("Playtime ", x + tw - 18 - tw2, py + 24, lf, c(MUTED));
        }

        double by = y + th - 18 - 26;
        double cx = px;
        Font tf = Fonts.inter(Fonts.SEMIBOLD, 11.5f);
        List<String[]> tags = new ArrayList<>();
        if (w.warn) tags.add(new String[]{w.warning, "warn"});
        else {
            if (w.cheats) tags.add(new String[]{"Cheats", ""});
            tags.add(new String[]{w.folder.equals(w.name) ? "Saved world" : w.folder, ""});
        }
        for (String[] t : tags) {
            double ww = Math.min(u.width(t[0], tf) + 18, tw * 0.45);
            boolean warn = t[1].equals("warn");
            u.rr(cx, by, ww, 26, 8, c(warn ? WARN : 0xffffff, warn ? 0.14f : 0.06f));
            u.textMid(u.fit(t[0], tf, ww - 18), cx + 9, by + 13, tf, c(warn ? WARN : SOFT));
            cx += ww + 6;
        }
        if (hovered) {
            u.button("wmore:" + i, x + tw - 18 - 30, by, 30, 26, "", Ui.Style.SECONDARY, null);
            for (int d = -1; d <= 1; d++) {
                u.g.setPaint(c(TEXT));
                u.g.fill(new java.awt.geom.Ellipse2D.Double(x + tw - 18 - 15 + d * 5 - 1.5, by + 13 - 1.5, 3, 3));
            }
            u.button("wedit:" + i, x + tw - 18 - 30 - 6 - 30, by, 30, 26, "", Ui.Style.SECONDARY, "edit");
        }
        u.endCard();
    }

    private static void newTile(Ui u, double x, double y, double w, double h, Rectangle2D view) {
        float p = u.hp("new-tile");
        Theme.Accent a = Theme.accent();
        u.rr(x, y, w, h, 20, c(0xffffff, 0.02f + 0.03f * p));
        u.g.setStroke(new BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND, 1f, new float[]{6, 6}, 0));
        u.g.setPaint(c(p > 0 ? lighten(a.c1()) : 0xffffff, 0.18f + 0.3f * p));
        u.g.draw(new RoundRectangle2D.Double(x + 0.75, y + 0.75, w - 1.5, h - 1.5, 40, 40));
        u.g.setStroke(new BasicStroke(1f));
        double cx = x + w / 2, cy = y + h / 2 - 12;
        u.rr(cx - 23, cy - 23, 46, 46, 14, c(0xffffff, 0.06f + 0.06f * p));
        u.drawIcon("plus", cx - 11, cy - 11, 22, c(p > 0 ? TEXT_BRIGHT : SOFT), 2.2f);
        Font f = Fonts.inter(Fonts.SEMIBOLD, 14);
        u.text("New world", cx - u.width("New world", f) / 2, cy + 34, f, c(p > 0 ? TEXT_BRIGHT : SOFT));
        hitClipped(u, "new-tile", x, y, w, h, 20, view);
    }

    // ---------- Menü ----------

    private static void menu(Ui u, Model m) {
        World w = m.worlds.get(m.menuFor);
        u.hit("menu:close", 0, 0, u.f.vw, u.f.vh, 0);
        String[][] items = {
                {"menu:play", "arrow-right", "Play"},
                {"menu:edit", "edit", "Edit world"},
                {"menu:backup", "copy", "Make backup"},
                {"menu:folder", "box", "Open world folder"},
                {"-", null, null},
                {"menu:delete", "trash", "Delete world"}};
        double mw = 220, ih = 36, h = 12;
        for (String[] it : items) h += it[0].equals("-") ? 9 : ih;
        double x = Math.min(u.f.vw - mw - 12, menuX), y = menuY;
        if (y + h > u.f.vh - 12) y = u.f.vh - 12 - h;
        u.shadow(x, y + 6, mw, h, 14, 0.5f, 0x000000);
        u.rr(x, y, mw, h, 14, c(0x151b24));
        u.strokeRr(x, y, mw, h, 14, c(0xffffff, 0.12f));
        double iy = y + 6;
        Font f = Fonts.inter(Fonts.MEDIUM, 13);
        for (String[] it : items) {
            if (it[0].equals("-")) {
                u.g.setPaint(c(0xffffff, 0.08f));
                u.g.fill(new Rectangle2D.Double(x + 10, iy + 4, mw - 20, 1));
                iy += 9;
                continue;
            }
            boolean disabled = w.locked && (it[0].equals("menu:play") || it[0].equals("menu:delete") || it[0].equals("menu:edit"));
            float p = disabled ? 0 : u.hp(it[0]);
            boolean danger = it[0].equals("menu:delete");
            if (p > 0) u.rr(x + 6, iy, mw - 12, ih, 9, c(danger ? BAD : 0xffffff, (danger ? 0.12f : 0.07f) * p));
            int fg = disabled ? DIM : danger ? 0xfca5a5 : TEXT;
            u.drawIcon(it[1], x + 16, iy + 9, 18, c(disabled ? DIM : danger ? 0xfca5a5 : SOFT), 1.9f);
            u.textMid(it[2], x + 44, iy + ih / 2, f, c(fg));
            if (!disabled) u.hit(it[0], x + 6, iy, mw - 12, ih, 9);
            iy += ih;
        }
    }

    // ---------- Edit-Dialog ----------

    private static void editDialog(Ui u, Edit e) {
        double vw = u.f.vw, vh = u.f.vh;
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.62f));
        u.hit("dlg:backdrop", 0, 0, vw, vh, 0);
        double w = 640, h = 580, x = (vw - w) / 2, y = (vh - h) / 2;
        u.shadow(x, y + 16, w, h, 24, 0.55f, 0x000000);
        u.rr(x, y, w, h, 22, c(Theme.DIALOG, 0.97f));
        u.hit("dlg:panel", x, y, w, h, 22);

        artwork(u, e.icon, e.c1, e.c2, x, y, w, 120, 22, false);
        u.rr(x, y, w, 120, 0, Ui.lg(0, y, 0, y + 120, Ui.alpha(0x0f141c, 0.15f), Ui.alpha(0x0f141c, 0.9f)));
        u.strokeRr(x, y, w, h, 22, c(0xffffff, 0.10f));
        float cp = u.hp("dlg:cancel-x");
        u.rr(x + w - 18 - 36, y + 18, 36, 36, 10, c(0x000000, 0.35f + 0.2f * cp));
        u.drawIcon("close", x + w - 18 - 27, y + 27, 18, c(TEXT_BRIGHT), 2f);
        u.hit("dlg:cancel-x", x + w - 18 - 36, y + 18, 36, 36, 10);
        Font mf = Fonts.inter(Fonts.BOLD, 11);
        double mw = u.width(e.mode, mf) + 16;
        u.rr(x + 28, y + 52, mw, 22, 7, c(0x16a34a, 0.75f));
        u.textMid(e.mode, x + 36, y + 63, mf, c(0xffffff));
        u.text("Edit world", x + 28, y + 80, Fonts.display(26), c(TEXT_BRIGHT));

        double fy = y + 144;
        u.text("World name", x + 28, fy, Fonts.inter(Fonts.SEMIBOLD, 12.5f), c(SOFT));
        u.textField("f:wname", x + 28, fy + 22, w - 56, 46, e.name, Fonts.inter(Fonts.MEDIUM, 14.5f), "folder: " + e.folder, DIM);

        String[][] actions = {
                {"dlg:backup", "copy", "Make backup", e.lastBackup},
                {"dlg:folder", "box", "Open world folder", e.size},
                {"dlg:backups", "clock", "Backups folder", e.backups},
                {"dlg:icon", "refresh", "Reset icon", "Uses next screenshot"},
                {"dlg:more", "gear", "More options", "Optimize, export …"},
                {"dlg:copyseed", "info", "Copy folder name", e.folder}};
        double ay = fy + 22 + 46 + 18, gap = 10, aw = (w - 56 - 2 * gap) / 3, ah = 74;
        for (int i = 0; i < actions.length; i++) {
            double ax = x + 28 + (i % 3) * (aw + gap), yy = ay + (i / 3) * (ah + gap);
            String id = actions[i][0];
            float p = u.hp(id);
            u.rr(ax, yy, aw, ah, 14, c(0xffffff, 0.04f + 0.04f * p));
            u.strokeRr(ax, yy, aw, ah, 14, c(0xffffff, 0.08f + 0.08f * p));
            u.drawIcon(actions[i][1], ax + 14, yy + 14, 18, c(p > 0 ? lighten(Theme.accent().c1()) : SOFT), 1.9f);
            u.text(u.fit(actions[i][2], Fonts.inter(Fonts.SEMIBOLD, 13.5f), aw - 28), ax + 14, yy + 38, Fonts.inter(Fonts.SEMIBOLD, 13.5f), c(TEXT));
            u.text(u.fit(actions[i][3], Fonts.inter(Fonts.REGULAR, 11.5f), aw - 28), ax + 14, yy + 56, Fonts.inter(Fonts.REGULAR, 11.5f), c(DIM));
            u.hit(id, ax, yy, aw, ah, 14);
        }

        // Löschen
        double dy = ay + 2 * (ah + gap) + 6, dh = 64;
        u.rr(x + 28, dy, w - 56, dh, 14, c(BAD, e.confirmDelete ? 0.14f : 0.07f));
        u.strokeRr(x + 28, dy, w - 56, dh, 14, c(BAD, e.confirmDelete ? 0.45f : 0.22f));
        u.text(e.confirmDelete ? "Really delete this world?" : "Delete world", x + 46, dy + 14, Fonts.inter(Fonts.SEMIBOLD, 13.5f), c(0xfca5a5));
        u.text(e.confirmDelete ? "This can't be undone – the folder is gone for good." : "Removes the world and its folder for good.",
                x + 46, dy + 34, Fonts.inter(Fonts.REGULAR, 12), c(MUTED));
        if (e.confirmDelete) {
            u.button("dlg:delete-yes", x + w - 46 - 120, dy + 13, 120, 38, "Delete now", Ui.Style.DANGER, "trash");
            u.button("dlg:delete-no", x + w - 46 - 120 - 8 - 90, dy + 13, 90, 38, "Keep", Ui.Style.SECONDARY, null);
        } else {
            u.button("dlg:delete", x + w - 46 - 110, dy + 13, 110, 38, "Delete…", Ui.Style.DANGER, null);
        }

        double fy2 = y + h - 80;
        u.g.setPaint(c(0xffffff, 0.07f));
        u.g.fill(new Rectangle2D.Double(x, fy2, w, 1));
        if (!e.status.isEmpty()) u.textMid(u.fit(e.status, Fonts.inter(Fonts.MEDIUM, 12.5f), w - 320), x + 28, fy2 + 40, Fonts.inter(Fonts.MEDIUM, 12.5f), c(Theme.GOOD));
        u.button("dlg:ok", x + w - 28 - 130, fy2 + 18, 130, 44, "Save", Ui.Style.PRIMARY, null);
        u.button("dlg:cancel", x + w - 28 - 130 - 10 - 110, fy2 + 18, 110, 44, "Cancel", Ui.Style.SECONDARY, null);
    }
}
