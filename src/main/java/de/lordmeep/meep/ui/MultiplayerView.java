package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.BAD;
import static de.lordmeep.meep.ui.Theme.DIM;
import static de.lordmeep.meep.ui.Theme.GOOD;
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
 * Multiplayer als Kachelraster plus die Dialoge „Add/Edit server“, „Direct connect“ und „Delete?“.
 * Reines Java (Vorschau ohne Minecraft möglich).
 *
 * Aktionen: add, direct, sort, filter:*, tile:i, join:i, edit:i, more:i, menu:*, dlg:*, plus die der Seitenleiste.
 */
public final class MultiplayerView {

    public static final int PINGING = 0, ONLINE = 1, OFFLINE = 2, INCOMPATIBLE = 3;

    /** Ein farbiger Textabschnitt (MOTD). */
    public record Run(String text, int color, boolean bold) {}

    public static final class Tile {
        public String name = "", address = "", letter = "?";
        public BufferedImage icon;
        public int state = PINGING;
        public long ping = -1;
        public List<List<Run>> motd = new ArrayList<>();
        public String motdPlain = "";
        public int online = -1, max = -1;
        public String version = "";
        public String yourTime, lastPlayed;
        public boolean favorite, lan;
        public int gradient1 = 0xfde047, gradient2 = 0xf59e0b;
    }

    public static final class Dialog {
        public static final int ADD = 0, EDIT = 1, DIRECT = 2, CONFIRM = 3;
        public int type;
        public TextField name, address;
        public int pack; // 0 Prompt, 1 Enabled, 2 Disabled
        public Tile preview;
        public String status = "", trailing = "";
        public int statusColor = MUTED;
        public List<String[]> recent = new ArrayList<>(); // {address, when}
        public boolean saveAfter;
        public String title = "", text = "";
    }

    public static final class Model {
        public String account = "Player";
        public boolean wrapped;
        public List<Tile> tiles = new ArrayList<>();
        public int saved, onlineCount;
        public String filter = "all", sort = "Most played";
        public TextField search;
        public double scroll;
        public double maxScroll; // wird beim Zeichnen gesetzt
        public int menuFor = -1;
        public Dialog dialog;
    }

    private MultiplayerView() {
    }

    public static void draw(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.45f));
        ShellView.sidebar(u, "multiplayer", m.account, m.wrapped);

        double x0 = ShellView.contentLeft() + 36, right = vw - 36, cw = right - x0;

        // Kopf
        u.text("Multiplayer", x0, 30, Fonts.display(30), c(TEXT_BRIGHT));
        String sub = m.saved + (m.saved == 1 ? " server saved" : " servers saved") + " · " + m.onlineCount + " online";
        u.text(sub, x0, 70, Fonts.inter(Fonts.REGULAR, 13), c(MUTED));

        double bx = right - 136;
        u.button("add", bx, 30, 136, 42, "Add server", Ui.Style.PRIMARY, "plus");
        bx -= 10 + 134;
        u.button("direct", bx, 30, 134, 42, "Direct connect", Ui.Style.SECONDARY, null);
        double sw = Math.min(240, bx - 10 - (x0 + 260));
        if (sw > 120 && m.search != null) {
            bx -= 10 + sw;
            m.search.placeholder = "Search servers";
            u.textField("search", bx, 30, sw, 42, m.search, Fonts.inter(Fonts.REGULAR, 13.5f), null, 0, 42);
            u.drawIcon("search", bx + 14, 30 + 12, 18, c(m.search.focused ? lighten(Theme.accent().c1()) : MUTED), 2f);
        }

        // Filter + Sortierung
        double fx = x0, fy = 98;
        String[][] filters = {{"all", "All " + m.saved}, {"online", "Online"}, {"fav", "Favorites"}, {"recent", "Recently played"}};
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
        Font sf = Fonts.inter(Fonts.REGULAR, 12.5f);
        String sortLabel = "Sort: ";
        double sortW = u.width(sortLabel, sf) + u.width(m.sort, Fonts.inter(Fonts.SEMIBOLD, 12.5f)) + 22;
        double sx = right - sortW;
        float sp = u.hp("sort");
        if (sp > 0) u.rr(sx - 10, fy, sortW + 16, 30, 10, c(0xffffff, 0.05f * sp));
        double tx = sx + u.textMid(sortLabel, sx, fy + 15, sf, c(MUTED));
        tx += u.textMid(m.sort, tx, fy + 15, Fonts.inter(Fonts.SEMIBOLD, 12.5f), c(TEXT));
        u.drawIcon("chevron-updown", tx + 4, fy + 8, 14, c(MUTED), 2f);
        u.hit("sort", sx - 10, fy, sortW + 16, 30, 10);

        // Raster
        grid(u, m, x0, cw, 150, vh);

        ShellView.overlay(u); // aufgeklappte Leiste über dem Inhalt, aber unter Menüs und Dialogen
        if (m.menuFor >= 0 && m.menuFor < m.tiles.size() && m.dialog == null) contextMenu(u, m);
        if (m.dialog != null) dialog(u, m);
    }

    // =====================================================================================
    // Raster
    // =====================================================================================

    private static void grid(Ui u, Model m, double x0, double cw, double top, double vh) {
        double gap = 16, th = 228;
        int cols = Math.max(2, (int) ((cw + gap) / 300));
        double tw = (cw - gap * (cols - 1)) / cols;
        int count = m.tiles.size() + 1; // + „Add server“
        int rows = (count + cols - 1) / cols;
        double contentH = rows * th + (rows - 1) * gap;
        double viewH = vh - top - 24;
        m.maxScroll = Math.max(0, contentH - viewH);
        m.scroll = Math.max(0, Math.min(m.maxScroll, u.scrollFor("grid", m.scroll)));

        Shape oldClip = u.g.getClip();
        Rectangle2D view = new Rectangle2D.Double(x0 - 24, top - 12, cw + 48, viewH + 12);
        u.g.clip(view);
        for (int i = 0; i < count; i++) {
            double tx = x0 + (i % cols) * (tw + gap), ty = top + (i / cols) * (th + gap) - m.scroll;
            if (ty + th < top - 12 || ty > top + viewH) continue;
            if (i == m.tiles.size()) addTile(u, tx, ty, tw, th, view);
            else tile(u, m, i, m.tiles.get(i), tx, ty, tw, th, view);
        }
        if (m.tiles.isEmpty() && m.search != null && !m.search.text.isEmpty()) {
            u.text("No servers match “" + m.search.text + "”.", x0, top + th + 30, Fonts.inter(Fonts.REGULAR, 13.5f), c(MUTED));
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

    private static void tile(Ui u, Model m, int i, Tile t, double x, double y, double w, double h, Rectangle2D view) {
        String id = "tile:" + i;
        u.beginCard(id, x, y, w, h, 20);
        u.glass(x, y, w, h, 20);
        hitClipped(u, id, x, y, w, h, 20, view);
        float focus = u.f.focusProg.getOrDefault(id, 0f);
        boolean hovered = focus > 0.5f && m.dialog == null;

        double px = x + 18, py = y + 18;
        // Icon
        if (t.icon != null) {
            Shape old = u.g.getClip();
            u.g.clip(new RoundRectangle2D.Double(px, py, 50, 50, 24, 24));
            u.g.drawImage(t.icon, (int) Math.round(px), (int) Math.round(py), 50, 50, null);
            u.g.setClip(old);
            u.strokeRr(px, py, 50, 50, 12, c(0xffffff, 0.12f));
        } else if (t.lan) {
            u.rr(px, py, 50, 50, 12, Ui.lg(px, py, px + 50, py + 50, 0x34d399, 0x0ea5e9));
            u.drawIcon("lan", px + 13, py + 13, 24, c(0x04120e), 2.2f);
        } else {
            u.rr(px, py, 50, 50, 12, Ui.lg(px, py, px + 50, py + 50, t.gradient1, t.gradient2));
            Font lf = Fonts.display(22);
            u.textMid(t.letter, px + 25 - u.width(t.letter, lf) / 2, py + 25, lf, c(0x1a1200));
        }

        // Ping-Chip
        String pingText;
        int pc;
        switch (t.state) {
            case ONLINE -> {
                pingText = t.ping >= 0 ? t.ping + " ms" : "Online";
                pc = t.ping < 0 ? GOOD : t.ping < 80 ? GOOD : t.ping < 180 ? WARN : BAD;
            }
            case OFFLINE -> {
                pingText = "Offline";
                pc = BAD;
            }
            case INCOMPATIBLE -> {
                pingText = "Incompatible";
                pc = WARN;
            }
            default -> {
                pingText = "…";
                pc = MUTED;
            }
        }
        Font pf = Fonts.inter(Fonts.SEMIBOLD, 11.5f);
        double chipW = u.width(pingText, pf) + 34;
        double chipX = x + w - 18 - chipW;
        u.rr(chipX, py + 2, chipW, 24, 12, c(pc, 0.12f));
        bars(u, chipX + 9, py + 8, t, pc);
        u.textMid(pingText, chipX + 25, py + 14, pf, c(pc));

        // Runder Refresh-Knopf neben dem Ping (beim Drüberfahren; dreht sich, solange gepingt wird)
        double leftOfChip = chipX;
        if (!t.lan && (hovered || t.state == PINGING || ("refresh:" + i).equals(u.f.hover))) {
            String rid = "refresh:" + i;
            float rp = u.hp(rid);
            double rs = 24, rx = chipX - 6 - rs, ry = py + 2;
            u.g.setPaint(c(0xffffff, 0.06f + 0.10f * rp));
            u.g.fill(new java.awt.geom.Ellipse2D.Double(rx, ry, rs, rs));
            u.g.setStroke(new java.awt.BasicStroke(1f));
            u.g.setPaint(c(0xffffff, 0.12f + 0.2f * rp));
            u.g.draw(new java.awt.geom.Ellipse2D.Double(rx + 0.5, ry + 0.5, rs - 1, rs - 1));
            java.awt.geom.AffineTransform old = u.g.getTransform();
            if (t.state == PINGING) u.g.rotate((System.currentTimeMillis() % 1000) / 1000.0 * Math.PI * 2, rx + rs / 2, ry + rs / 2);
            u.drawIcon("refresh", rx + 5, ry + 5, 14, c(rp > 0 ? TEXT_BRIGHT : SOFT), 2f);
            u.g.setTransform(old);
            hitClipped(u, rid, rx, ry, rs, rs, rs / 2, view);
            leftOfChip = rx;
        }

        // Name + Adresse
        double nx = px + 64, nw = leftOfChip - 10 - nx;
        Font nf = Fonts.inter(Fonts.BOLD, 16);
        String name = u.fit(t.name, nf, nw - (t.favorite ? 20 : 0));
        double nameW = u.text(name, nx, py + 4, nf, c(TEXT_BRIGHT));
        if (t.favorite) u.drawIcon("star", nx + nameW + 6, py + 6, 14, c(0xfacc15), 2f);
        u.text(u.fit(t.lan ? "LAN · " + t.address : t.address, Fonts.inter(Fonts.REGULAR, 12), nw), nx, py + 27, Fonts.inter(Fonts.REGULAR, 12), c(MUTED));

        // MOTD (2 Zeilen)
        double my = y + 84;
        Font mf = Fonts.inter(Fonts.REGULAR, 12.5f), mfb = Fonts.inter(Fonts.BOLD, 12.5f);
        if (t.state == OFFLINE && t.motd.isEmpty()) {
            u.text("Can't reach this server right now.", px, my, mf, c(MUTED));
        } else {
            for (int li = 0; li < Math.min(2, t.motd.size()); li++) runs(u, t.motd.get(li), px, my + li * 18, w - 36, mf, mfb);
        }

        // Spieler + Version
        double ry = y + 130;
        Font rf = Fonts.inter(Fonts.REGULAR, 12);
        String players = t.online >= 0 ? Fmt.num(t.online) + (t.max > 0 ? " / " + Fmt.num(t.max) : "") + " online" : t.state == PINGING ? "Pinging…" : "—";
        u.text(players, px, ry, rf, c(SOFT));
        u.textRight(u.fit(t.version, rf, w * 0.45), x + w - 18, ry, rf, c(t.state == INCOMPATIBLE ? WARN : MUTED));
        double barW = w - 36;
        u.rr(px, ry + 22, barW, 5, 2.5, c(0xffffff, 0.08f));
        if (t.online > 0 && t.max > 0) {
            double fw = Math.max(5, barW * Math.min(1.0, t.online / (double) t.max));
            Theme.Accent a = Theme.accent();
            u.rr(px, ry + 22, fw, 5, 2.5, Ui.lg(px, 0, px + fw, 0, a.c1(), a.c2()));
        }

        // Unten: Aktionen beim Hover, sonst Zeit
        double by = y + h - 18 - 38;
        if (hovered) {
            double jw = w - 36 - 2 * (38 + 8);
            u.button("join:" + i, px, by, jw, 38, "Join server", Ui.Style.PRIMARY, null);
            u.button("edit:" + i, px + jw + 8, by, 38, 38, "", Ui.Style.SECONDARY, t.lan ? "plus" : "edit");
            u.button("more:" + i, px + jw + 8 + 46, by, 38, 38, "", Ui.Style.SECONDARY, null);
            dots(u, px + jw + 8 + 46 + 19, by + 19);
        } else {
            u.g.setPaint(c(0xffffff, 0.07f));
            u.g.fill(new Rectangle2D.Double(px, by + 4, w - 36, 1));
            Font bf = Fonts.inter(Fonts.REGULAR, 12), bb = Fonts.inter(Fonts.BOLD, 12);
            double lx = px + u.text("Your time ", px, by + 20, bf, c(MUTED));
            u.text(t.yourTime == null ? "—" : t.yourTime, lx, by + 20, bb, c(TEXT));
            String lp = t.lastPlayed == null ? "never" : t.lastPlayed;
            double lpW = u.width(lp, bb);
            u.text(lp, x + w - 18 - lpW, by + 20, bb, c(TEXT));
            u.textRight("Last played ", x + w - 18 - lpW, by + 20, bf, c(MUTED));
        }
        u.endCard();
    }

    private static void runs(Ui u, List<Run> line, double x, double y, double maxW, Font f, Font fb) {
        double cx = x;
        for (Run r : line) {
            Font fnt = r.bold() ? fb : f;
            String s = r.text();
            double w = u.width(s, fnt);
            if (cx + w > x + maxW) {
                u.text(u.fit(s, fnt, x + maxW - cx), cx, y, fnt, c(r.color()));
                return;
            }
            cx += u.text(s, cx, y, fnt, c(r.color()));
        }
    }

    private static void bars(Ui u, double x, double y, Tile t, int color) {
        int level = switch (t.state) {
            case ONLINE -> t.ping < 0 ? 4 : t.ping < 80 ? 4 : t.ping < 150 ? 3 : t.ping < 300 ? 2 : 1;
            case PINGING -> (int) ((System.currentTimeMillis() / 200) % 4) + 1;
            default -> 0;
        };
        for (int b = 0; b < 4; b++) {
            double bh = 3 + b * 2.5;
            u.rr(x + b * 3.4, y + 10 - bh, 2.2, bh, 1, c(color, b < level ? 1f : 0.25f));
        }
    }

    private static void dots(Ui u, double cx, double cy) {
        for (int d = -1; d <= 1; d++) {
            u.g.setPaint(c(TEXT));
            u.g.fill(new java.awt.geom.Ellipse2D.Double(cx + d * 6 - 1.8, cy - 1.8, 3.6, 3.6));
        }
    }

    private static void addTile(Ui u, double x, double y, double w, double h, Rectangle2D view) {
        float p = u.hp("add-tile");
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
        u.text("Add server", cx - u.width("Add server", f) / 2, cy + 34, f, c(p > 0 ? TEXT_BRIGHT : SOFT));
        hitClipped(u, "add-tile", x, y, w, h, 20, view);
    }

    // =====================================================================================
    // Kontextmenü
    // =====================================================================================

    /** Position des „…“-Buttons der Kachel (gesetzt vom Screen beim Öffnen). */
    public static double menuX, menuY;

    private static void contextMenu(Ui u, Model m) {
        Tile t = m.tiles.get(m.menuFor);
        u.hit("menu:close", 0, 0, u.f.vw, u.f.vh, 0);
        String[][] items = t.lan
                ? new String[][]{{"menu:copy", "copy", "Copy address"}}
                : new String[][]{
                {"menu:fav", "star", t.favorite ? "Remove from favorites" : "Add to favorites"},
                {"menu:copy", "copy", "Copy address"},
                {"menu:refresh", "refresh", "Refresh"},
                {"menu:left", "arrow-left", "Move earlier"},
                {"menu:right", "arrow-right", "Move later"},
                {"-", null, null},
                {"menu:delete", "trash", "Delete server"}};
        double w = 220, ih = 36, h = 12;
        for (String[] it : items) h += it[0].equals("-") ? 9 : ih;
        double x = Math.min(u.f.vw - w - 12, menuX), y = menuY;
        if (y + h > u.f.vh - 12) y = u.f.vh - 12 - h;
        u.shadow(x, y + 6, w, h, 14, 0.5f, 0x000000);
        u.rr(x, y, w, h, 14, c(0x151b24));
        u.strokeRr(x, y, w, h, 14, c(0xffffff, 0.12f));
        double iy = y + 6;
        Font f = Fonts.inter(Fonts.MEDIUM, 13);
        for (String[] it : items) {
            if (it[0].equals("-")) {
                u.g.setPaint(c(0xffffff, 0.08f));
                u.g.fill(new Rectangle2D.Double(x + 10, iy + 4, w - 20, 1));
                iy += 9;
                continue;
            }
            float p = u.hp(it[0]);
            boolean danger = it[0].equals("menu:delete");
            if (p > 0) u.rr(x + 6, iy, w - 12, ih, 9, c(danger ? BAD : 0xffffff, (danger ? 0.12f : 0.07f) * p));
            int fg = danger ? 0xfca5a5 : TEXT;
            u.drawIcon(it[1], x + 16, iy + 9, 18, c(danger ? 0xfca5a5 : SOFT), 1.9f);
            u.textMid(it[2], x + 44, iy + ih / 2, f, c(fg));
            u.hit(it[0], x + 6, iy, w - 12, ih, 9);
            iy += ih;
        }
    }

    // =====================================================================================
    // Dialoge
    // =====================================================================================

    private static void dialog(Ui u, Model m) {
        Dialog d = m.dialog;
        double vw = u.f.vw, vh = u.f.vh;
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.62f));
        u.hit("dlg:backdrop", 0, 0, vw, vh, 0);
        switch (d.type) {
            case Dialog.ADD, Dialog.EDIT -> serverDialog(u, d, vw, vh);
            case Dialog.DIRECT -> directDialog(u, d, vw, vh);
            default -> confirmDialog(u, d, vw, vh);
        }
    }

    private static void panel(Ui u, double x, double y, double w, double h) {
        u.shadow(x, y + 16, w, h, 24, 0.55f, 0x000000);
        u.rr(x, y, w, h, 22, c(Theme.DIALOG, 0.97f));
        u.strokeRr(x, y, w, h, 22, c(0xffffff, 0.10f));
        u.hit("dlg:panel", x, y, w, h, 22);
    }

    private static void closeButton(Ui u, double x, double y) {
        float p = u.hp("dlg:cancel-x");
        u.rr(x, y, 36, 36, 10, c(0xffffff, 0.04f + 0.06f * p));
        u.drawIcon("close", x + 9, y + 9, 18, c(SOFT), 2f);
        u.hit("dlg:cancel-x", x, y, 36, 36, 10);
    }

    private static void footer(Ui u, double x, double y, double w, String tip, String primary, Ui.Style style) {
        u.g.setPaint(c(0xffffff, 0.07f));
        u.g.fill(new Rectangle2D.Double(x, y, w, 1));
        if (tip != null) u.textMid(tip, x + 28, y + 40, Fonts.inter(Fonts.REGULAR, 12), c(DIM));
        double pw = Math.max(130, u.width(primary, Fonts.inter(Fonts.BOLD, 14)) + 44);
        u.button("dlg:ok", x + w - 28 - pw, y + 18, pw, 44, primary, style, null);
        u.button("dlg:cancel", x + w - 28 - pw - 10 - 110, y + 18, 110, 44, "Cancel", Ui.Style.SECONDARY, null);
    }

    private static void fieldLabel(Ui u, String t, double x, double y) {
        u.text(t, x, y, Fonts.inter(Fonts.SEMIBOLD, 12.5f), c(SOFT));
    }

    private static void serverDialog(Ui u, Dialog d, double vw, double vh) {
        double w = 800, h = 470, x = (vw - w) / 2, y = (vh - h) / 2;
        panel(u, x, y, w, h);
        boolean edit = d.type == Dialog.EDIT;
        u.text(edit ? "Edit server" : "Add server", x + 28, y + 26, Fonts.display(26), c(TEXT_BRIGHT));
        u.text(edit ? "Changes are saved to your server list." : "Saved servers appear as tiles in your Multiplayer list.",
                x + 28, y + 64, Fonts.inter(Fonts.REGULAR, 13), c(MUTED));
        closeButton(u, x + w - 28 - 36, y + 24);

        double lx = x + 28, lw = w - 28 - 300 - 28 - 28, fy = y + 104;
        Font ff = Fonts.inter(Fonts.MEDIUM, 14.5f);
        fieldLabel(u, "Server name", lx, fy);
        u.textField("f:name", lx, fy + 22, lw, 46, d.name, ff, null, 0);
        fy += 86;
        fieldLabel(u, "Server address", lx, fy);
        u.textField("f:address", lx, fy + 22, lw, 46, d.address, ff, null, 0);
        u.text("We ping the server while you type – the preview updates live.", lx, fy + 76, Fonts.inter(Fonts.REGULAR, 12), c(DIM));
        fy += 112;
        fieldLabel(u, "Server resource packs", lx, fy);
        String[] packs = {"Prompt", "Enabled", "Disabled"};
        double sx = lx;
        Font pf = Fonts.inter(Fonts.SEMIBOLD, 13);
        for (int i = 0; i < 3; i++) {
            String id = "dlg:pack:" + i;
            boolean on = d.pack == i;
            float p = u.hp(id);
            double bw = u.width(packs[i], pf) + 32;
            Theme.Accent a = Theme.accent();
            if (on) {
                u.rr(sx, fy + 22, bw, 36, 10, Ui.lg(sx, 0, sx + bw, 0, Ui.alpha(a.c1(), 0.28f), Ui.alpha(a.c2(), 0.26f)));
                u.strokeRr(sx, fy + 22, bw, 36, 10, c(lighten(a.c1()), 0.5f));
            } else {
                u.rr(sx, fy + 22, bw, 36, 10, c(0xffffff, 0.04f + 0.04f * p));
                u.strokeRr(sx, fy + 22, bw, 36, 10, c(0xffffff, 0.09f));
            }
            u.textMid(packs[i], sx + 16, fy + 40, pf, c(on ? TEXT_BRIGHT : SOFT));
            u.hit(id, sx, fy + 22, bw, 36, 10);
            sx += bw + 8;
        }

        // Live-Vorschau
        double rx = x + w - 28 - 300, ry = y + 104;
        fieldLabel(u, "Live preview", rx, ry);
        previewCard(u, d.preview, rx, ry + 22, 300, 178);
        Font stf = Fonts.inter(Fonts.MEDIUM, 12.5f);
        u.rr(rx + 2, ry + 22 + 178 + 20, 8, 8, 4, c(d.statusColor));
        u.text(u.fit(d.status, stf, 280), rx + 18, ry + 22 + 178 + 15, stf, c(d.statusColor));

        footer(u, x, y + h - 80, w, "Tip: paste an address with Ctrl+V", edit ? "Save" : "Add server", Ui.Style.PRIMARY);
    }

    private static void previewCard(Ui u, Tile t, double x, double y, double w, double h) {
        Theme.Accent a = Theme.accent();
        u.rr(x, y, w, h, 18, Ui.lg(x, y, x + w * 0.6, y + h, Ui.alpha(a.c1(), 0.10f), Ui.alpha(0x121822, 0.95f)));
        u.strokeRr(x, y, w, h, 18, c(0xffffff, 0.09f));
        double px = x + 16, py = y + 16;
        if (t == null) return;
        if (t.icon != null) {
            Shape old = u.g.getClip();
            u.g.clip(new RoundRectangle2D.Double(px, py, 50, 50, 24, 24));
            u.g.drawImage(t.icon, (int) Math.round(px), (int) Math.round(py), 50, 50, null);
            u.g.setClip(old);
        } else {
            u.rr(px, py, 50, 50, 12, Ui.lg(px, py, px + 50, py + 50, t.gradient1, t.gradient2));
            Font lf = Fonts.display(22);
            u.textMid(t.letter, px + 25 - u.width(t.letter, lf) / 2, py + 25, lf, c(0x1a1200));
        }
        u.text(u.fit(t.name.isEmpty() ? "Minecraft Server" : t.name, Fonts.inter(Fonts.BOLD, 16), w - 100), px + 64, py + 6, Fonts.inter(Fonts.BOLD, 16), c(TEXT_BRIGHT));
        u.text(u.fit(t.address.isEmpty() ? "No address yet" : t.address, Fonts.inter(Fonts.REGULAR, 12), w - 100), px + 64, py + 28, Fonts.inter(Fonts.REGULAR, 12), c(MUTED));
        Font mf = Fonts.inter(Fonts.REGULAR, 12.5f), mfb = Fonts.inter(Fonts.BOLD, 12.5f);
        for (int li = 0; li < Math.min(2, t.motd.size()); li++) runs(u, t.motd.get(li), px, py + 70 + li * 18, w - 32, mf, mfb);
        Font rf = Fonts.inter(Fonts.REGULAR, 12);
        String players = t.online >= 0 ? Fmt.num(t.online) + (t.max > 0 ? " / " + Fmt.num(t.max) : "") + " online" : "";
        u.text(players, px, y + h - 30, rf, c(SOFT));
        u.textRight(u.fit(t.version, rf, w * 0.45), x + w - 16, y + h - 30, rf, c(t.state == INCOMPATIBLE ? WARN : MUTED));
    }

    private static void directDialog(Ui u, Dialog d, double vw, double vh) {
        int recent = Math.min(3, d.recent.size());
        double w = 540, h = 316 + (recent > 0 ? 30 + recent * 48 : 0), x = (vw - w) / 2, y = (vh - h) / 2;
        panel(u, x, y, w, h);
        Theme.Accent a = Theme.accent();
        u.rr(x + 28, y + 26, 44, 44, 13, Ui.lg(x + 28, y + 26, x + 72, y + 70, Ui.alpha(a.c1(), 0.3f), Ui.alpha(a.c3(), 0.35f)));
        u.drawIcon("plug", x + 39, y + 37, 22, c(TEXT_BRIGHT), 2f);
        u.text("Direct connect", x + 86, y + 24, Fonts.display(24), c(TEXT_BRIGHT));
        u.text("Join a server once without saving it.", x + 86, y + 56, Fonts.inter(Fonts.REGULAR, 13), c(MUTED));
        closeButton(u, x + w - 28 - 36, y + 26);

        double fy = y + 100;
        fieldLabel(u, "Server address", x + 28, fy);
        u.textField("f:direct", x + 28, fy + 22, w - 56, 48, d.address, Fonts.inter(Fonts.MEDIUM, 15), d.trailing, d.statusColor);
        fy += 22 + 48 + 18;
        if (recent > 0) {
            u.text("RECENT", x + 28, fy, Fonts.inter(Fonts.BOLD, 11.5f), c(DIM));
            fy += 24;
            for (int i = 0; i < recent; i++) {
                String id = "dlg:recent:" + i;
                float p = u.hp(id);
                u.rr(x + 28, fy, w - 56, 44, 11, c(0xffffff, 0.03f + 0.05f * p));
                u.drawIcon("clock", x + 42, fy + 13, 18, c(MUTED), 1.8f);
                u.textMid(u.fit(d.recent.get(i)[0], Fonts.inter(Fonts.MEDIUM, 13.5f), w - 200), x + 72, fy + 22, Fonts.inter(Fonts.MEDIUM, 13.5f), c(TEXT));
                Font df = Fonts.inter(Fonts.REGULAR, 12);
                u.textMid(d.recent.get(i)[1], x + w - 42 - u.width(d.recent.get(i)[1], df), fy + 22, df, c(DIM));
                u.hit(id, x + 28, fy, w - 56, 44, 11);
                fy += 48;
            }
            fy += 6;
        }
        u.toggle("dlg:save", x + 28, fy + 2, d.saveAfter);
        u.textMid("Save to my server list after joining", x + 80, fy + 14, Fonts.inter(Fonts.MEDIUM, 13.5f), c(SOFT));
        u.hit("dlg:save", x + 28, fy - 4, 320, 36, 8);

        footer(u, x, y + h - 80, w, null, "Connect", Ui.Style.PRIMARY);
    }

    private static void confirmDialog(Ui u, Dialog d, double vw, double vh) {
        double w = 520, h = 230, x = (vw - w) / 2, y = (vh - h) / 2;
        panel(u, x, y, w, h);
        u.rr(x + 28, y + 28, 44, 44, 13, c(BAD, 0.14f));
        u.drawIcon("trash", x + 39, y + 39, 22, c(0xfca5a5), 2f);
        u.text(u.fit(d.title, Fonts.display(22), w - 130), x + 86, y + 28, Fonts.display(22), c(TEXT_BRIGHT));
        u.text(d.text, x + 86, y + 60, Fonts.inter(Fonts.REGULAR, 13), c(MUTED));
        footer(u, x, y + h - 80, w, null, "Delete", Ui.Style.DANGER);
    }
}
