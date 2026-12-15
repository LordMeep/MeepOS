package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/**
 * Meep Notes: links Bereiche (Notes | Screenshots) und Orte, rechts Galerie bzw. Einzelansicht mit Zeit- und Ortsstempel.
 * Aktionen: back, sec:&lt;notes|screenshots&gt;, filter:&lt;id&gt;, shot:&lt;i&gt;, fav:&lt;i&gt;, sort, folder, v:&lt;action&gt;.
 */
public final class NotesView {

    public static final double TILE_W = 236, GAP = 14, DAY_H = 40;
    /** Breite der Seitenleisten (ziehbar) und ob sie offen sind (einklappbar). */
    public static double sideW = 286, infoW = 330;
    public static boolean sideOpen = true, infoOpen = true;
    public static final double SIDE_MIN = 220, SIDE_MAX = 440, INFO_MIN = 260, INFO_MAX = 520;

    /** Tatsächliche Breite links / rechts (0 = eingeklappt). */
    public static double L() {
        return sideOpen ? sideW : 0;
    }

    public static double R() {
        return infoOpen ? infoW : 0;
    }

    private NotesView() {
    }

    // ------------------------------------------------------------------ Model

    public static final class Tile {
        public String time, place, dim, coords, biome, stampDate;
        public boolean favorite, server, known, selected;
        public BufferedImage thumb;
        public String key; // für den Kachel-Cache (Name + Zustand)
    }

    public static final class Day {
        public String title, count;
        public List<Tile> tiles = new ArrayList<>();
        public int firstIndex;
    }

    public static final class Filter {
        public String id, label, icon;
        public int count, dot;

        public Filter(String id, String label, String icon, int count, int dot) {
            this.id = id;
            this.label = label;
            this.icon = icon;
            this.count = count;
            this.dot = dot;
        }
    }

    public static final class Stamp {
        public String date, time, place, dim, coords;
        public boolean server;
    }

    public static final class Viewer {
        public String name, title, sub;
        public BufferedImage image;
        public int imgW, imgH;
        public double zoom; // 0 = einpassen
        public double panX, panY;
        public boolean favorite, showStamp, renaming, confirmDelete;
        public TextField rename;
        public Stamp stamp;
        /** Infozeilen: {Label, Wert, Aktion oder null}. */
        public List<String[]> info = new ArrayList<>();
        public String direction;
        public int index, total;
        /** Tatsächlich angezeigter Maßstab (für die Prozentanzeige). */
        public double shownScale;
    }

    public static final class Model {
        public String section = "screenshots", where = "", filter = "all", filterLabel = "All screenshots", empty;
        public boolean newestFirst = true, inWorld;
        public int notesCount, shotsCount, total;
        public List<Filter> library = new ArrayList<>(), places = new ArrayList<>();
        public List<Day> days = new ArrayList<>();
        public TextField search;
        public double scroll, maxScroll, sideScroll;
        public Viewer viewer;
        public NotebookView.Model book;
        public SketchView.Model sketch;
        public int sketchCount;
        public String status;
        public boolean statusGood;
        public Menu menu;
        public int selected; // markierte Screenshots
        public boolean confirmBulk;
    }

    // ------------------------------------------------------------------ Zeichnen

    public static void draw(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        if (m.section.equals("sketches") && m.sketch != null) {
            u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.82f));
            side(u, m);
            SketchView.draw(u, m.sketch);
        } else if (!m.section.equals("notes") && m.viewer == null) {
            // Galerie: alles außer den Kacheln (Hintergrund, Seitenleiste, Kopfzeile) einmal zeichnen und beim Scrollen nur kopieren
            chrome(u, m);
            galleryGrid(u, m);
        } else if (m.section.equals("notes") && m.book != null && m.book.pickOpen) {
            // Screenshot-Auswahl: alles dahinter einmal zeichnen und beim Scrollen nur kopieren
            pickUnderlay(u, m);
        } else {
            u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.82f));
            side(u, m);
            if (m.section.equals("notes")) {
                if (m.book != null) {
                    NotebookView.center(u, m.book);
                    NotebookView.right(u, m.book);
                } else notesPlaceholder(u, m);
            } else viewer(u, m, m.viewer);
        }
        edges(u, vh, (m.viewer != null && !m.section.equals("notes")) || (m.section.equals("notes") && m.book != null));
        if (m.book != null) {
            NotebookView.pickerLive(u, m.book);
            NotebookView.linkPicker(u, m.book);
            NotebookView.dialog(u, m.book);
        }
        if (m.menu != null) {
            u.f.occlude(0, 0, vw, vh); // Kontextmenü: keine Item-Icons darüber (vereinfachend)
            menu(u, m.menu);
        }
        if (m.book != null) NotebookView.dragGhost(u, m.book);
        if (m.status != null) {
            Font f = Fonts.inter(Fonts.MEDIUM, 12.5f);
            double w = u.width(m.status, f) + 44, x = L() + (vw - L()) / 2 - w / 2, y = vh - 54 - (m.selected > 0 && m.viewer == null ? 64 : 0);
            u.shadow(x, y + 4, w, 36, 18, 0.4f, 0x000000);
            u.rr(x, y, w, 36, 18, c(0x121822, 0.96f));
            u.strokeRr(x, y, w, 36, 18, c(m.statusGood ? 0x86efac : 0xff7b72, 0.45f));
            u.drawIcon(m.statusGood ? "check" : "alert", x + 14, y + 11, 14, c(m.statusGood ? 0x86efac : 0xff7b72), 2f);
            u.textMid(m.status, x + 34, y + 18, f, c(TEXT_BRIGHT));
        }
    }

    private static void side(Ui u, Model m) {
        double vh = u.f.vh;
        if (!sideOpen) return;
        double SIDE_W = sideW;
        Theme.Accent a = Theme.accent();
        u.rr(0, 0, SIDE_W, vh, 0, c(0x0a0d13, 0.92f));
        u.rr(SIDE_W - 1, 0, 1, vh, 0, c(0xffffff, 0.07f));
        // Kopf
        float bp = u.hp("back");
        u.rr(22, 28, 38, 38, 19, c(0xffffff, 0.05f + 0.06f * bp));
        u.strokeRr(22, 28, 38, 38, 19, c(0xffffff, 0.10f));
        u.drawIcon("arrow-left", 31, 37, 20, c(TEXT), 2f);
        u.hit("back", 22, 28, 38, 38, 19);
        u.text("Meep Notes", 72, 29, Fonts.display(21), c(TEXT_BRIGHT));
        u.text(u.fit(m.where, Fonts.inter(Fonts.REGULAR, 12), SIDE_W - 90), 72, 55, Fonts.inter(Fonts.REGULAR, 12), c(MUTED));
        // Bereiche
        double y = 94, iw = SIDE_W - 36;
        sideItem(u, "sec:notes", 18, y, iw, "notes", "Notes", m.notesCount < 0 ? "soon" : Integer.toString(m.notesCount), m.section.equals("notes"), 0);
        sideItem(u, "sec:screenshots", 18, y += 46, iw, "image", "Screenshots", Integer.toString(m.shotsCount), m.section.equals("screenshots"), 0);
        sideItem(u, "sec:sketches", 18, y += 46, iw, "sketch", "Sketches", Integer.toString(m.sketchCount), m.section.equals("sketches"), 0);
        y += 46 + 18;
        if (m.section.equals("sketches")) {
            keyHint(u, vh);
            return;
        }
        if (!m.section.equals("screenshots")) {
            if (m.book != null) NotebookView.explorer(u, m.book, y, iw);
            keyHint(u, vh);
            return;
        }
        u.rr(18, y - 9, iw, 1, 0, c(0xffffff, 0.06f));
        u.text("LIBRARY", 26, y, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
        y += 20;
        for (Filter f : m.library) {
            sideItem(u, "filter:" + f.id, 18, y, iw, f.icon, f.label, Integer.toString(f.count), f.id.equals(m.filter) && m.viewer == null, f.dot);
            y += 40;
        }
        if (!m.places.isEmpty()) {
            y += 12;
            u.text("PLACES", 26, y, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
            y += 20;
            double top = y, bottom = vh - 54;
            double contentH = m.places.size() * 40;
            m.sideScroll = Math.max(0, Math.min(Math.max(0, contentH - (bottom - top)), m.sideScroll));
            Shape old = u.g.getClip();
            Rectangle2D view = new Rectangle2D.Double(0, top - 2, SIDE_W, bottom - top + 2);
            u.g.clip(view);
            double py = top - m.sideScroll;
            for (Filter f : m.places) {
                if (py + 40 > top && py < bottom) sideItem(u, "filter:" + f.id, 18, py, iw, null, f.label, Integer.toString(f.count), f.id.equals(m.filter) && m.viewer == null, f.dot);
                py += 40;
            }
            u.g.setClip(old);
        }
        keyHint(u, vh);
    }

    static void keyHint(Ui u, double vh) {
        SettingsListView.keyHints(u, sideW - 22, vh - 28, new String[][]{{"N"}, {"Esc"}}, new String[]{"Open / close", "Back"});
    }

    private static void sideItem(Ui u, String id, double x, double y, double w, String icon, String label, String count, boolean on, int dot) {
        Theme.Accent a = Theme.accent();
        float p = u.hp(id);
        double h = id.startsWith("sec:") ? 40 : 36;
        if (on) {
            u.rr(x, y, w, h, 10, Ui.lg(x, y, x + w, y, Ui.alpha(a.c1(), 0.20f), Ui.alpha(a.c2(), 0.18f)));
            u.strokeRr(x, y, w, h, 10, c(lighten(a.c1()), 0.32f));
        } else if (p > 0) u.rr(x, y, w, h, 10, c(0xffffff, 0.05f * p));
        double tx = x + 14;
        if (icon != null) {
            u.drawIcon(icon, x + 12, y + h / 2 - 8, 16, c(on ? lighten(a.c1()) : MUTED), 2f);
            tx = x + 38;
        } else if (dot != 0) {
            u.g.setPaint(c(dot));
            u.g.fill(new java.awt.geom.Ellipse2D.Double(x + 15, y + h / 2 - 4, 8, 8));
            tx = x + 34;
        }
        Font f = Fonts.inter(id.startsWith("sec:") ? Fonts.SEMIBOLD : Fonts.MEDIUM, id.startsWith("sec:") ? 13.5f : 12.8f);
        Font cf = Fonts.inter(Fonts.MEDIUM, 11.5f);
        double cw = count == null ? 0 : u.width(count, cf);
        u.textMid(u.fit(label, f, w - (tx - x) - cw - 20), tx, y + h / 2, f, c(on ? TEXT_BRIGHT : SOFT));
        if (count != null) u.textRight(count, x + w - 12, y + h / 2 - 7, cf, c(on ? SOFT : DIM));
        u.hit(id, x, y, w, h, 10);
    }

    private static void notesPlaceholder(Ui u, Model m) {
        panelToggle(u, "toggle:left", L() + 24, 26, true);
        double x = L() + 60, w = u.f.vw - L() - 120, y = 140;
        Theme.Accent a = Theme.accent();
        u.rr(x, y, w, 220, 22, c(0x121822, 0.86f));
        u.strokeRr(x, y, w, 220, 22, c(0xffffff, 0.07f));
        u.rr(x + 32, y + 34, 56, 56, 16, Ui.lg(x, y, x + 88, y + 88, a.c1(), a.c2()));
        u.drawIcon("notes", x + 46, y + 48, 28, c(a.onAccent()), 2.2f);
        u.text("Notes are coming next", x + 112, y + 38, Fonts.display(24), c(TEXT_BRIGHT));
        u.text("Chat-style notes, folders, tags and sketches – for each world and server.", x + 112, y + 74, Fonts.inter(Fonts.REGULAR, 14), c(SOFT));
        u.text("Your screenshots are already here, with time and place.", x + 112, y + 98, Fonts.inter(Fonts.REGULAR, 14), c(MUTED));
        u.button("sec:screenshots", x + 112, y + 140, 200, 42, "Open screenshots", Ui.Style.PRIMARY, "image");
    }

    // ------------------------------------------------------------------ Galerie

    private static BufferedImage chromeImg;
    private static String chromeKey;
    private static List<Frame.Hit> chromeHits = new ArrayList<>();

    private static String chromeKey(Ui u, Model m) {
        StringBuilder k = new StringBuilder(256);
        java.awt.geom.AffineTransform at = u.g.getTransform();
        k.append(at.getScaleX()).append('|').append(u.f.vw).append('|').append(sideOpen).append(sideW).append('|')
                .append(Theme.accentIndex).append(Palette.mode).append(Palette.opacity).append('|')
                .append(m.where).append('|').append(m.filter).append('|').append(m.filterLabel).append('|').append(m.total).append('|')
                .append(m.shotsCount).append(m.notesCount).append('|').append(m.newestFirst).append('|').append(m.sideScroll).append('|');
        for (Filter f : m.library) k.append(f.id).append(f.count).append(',');
        for (Filter f : m.places) k.append(f.id).append(f.count).append(',');
        TextField t = m.search;
        k.append('|').append(t.text).append(t.focused).append(t.caret).append(t.anchor).append(t.focused && t.caretVisible(u.f.now));
        for (var e : u.f.hoverProg.entrySet()) {
            String id = e.getKey();
            if (id.startsWith("shot:") || id.startsWith("fav:") || id.startsWith("sel:") || id.startsWith("scrollbar:") || id.startsWith("menu:")) continue;
            float v = e.getValue();
            if (v > 0.001f) k.append(id).append('=').append(Math.round(v * 100)).append(';');
        }
        return k.toString();
    }

    private static void chrome(Ui u, Model m) {
        java.awt.geom.AffineTransform at = u.g.getTransform();
        int iw = (int) Math.ceil(u.f.vw * at.getScaleX()), ih = (int) Math.ceil(u.f.vh * at.getScaleY());
        String key = chromeKey(u, m);
        if (chromeImg == null || chromeImg.getWidth() != iw || chromeImg.getHeight() != ih || !key.equals(chromeKey)) {
            if (chromeImg == null || chromeImg.getWidth() != iw || chromeImg.getHeight() != ih)
                chromeImg = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g2 = chromeImg.createGraphics();
            g2.setComposite(java.awt.AlphaComposite.Clear);
            g2.fillRect(0, 0, iw, ih);
            g2.setComposite(java.awt.AlphaComposite.SrcOver);
            g2.setTransform(at);
            int before = u.f.hits.size();
            Ui cu = new Ui(g2, u.f);
            cu.rr(0, 0, u.f.vw, u.f.vh, 0, c(0x05070b, 0.82f));
            side(cu, m);
            galleryHeader(cu, m);
            g2.dispose();
            chromeHits = new ArrayList<>(u.f.hits.subList(before, u.f.hits.size()));
            chromeKey = key;
        } else {
            u.f.hits.addAll(chromeHits);
        }
        java.awt.Composite oc = u.g.getComposite();
        u.g.setTransform(new java.awt.geom.AffineTransform());
        u.g.setComposite(java.awt.AlphaComposite.Src);
        u.g.drawImage(chromeImg, 0, 0, null);
        u.g.setComposite(oc);
        u.g.setTransform(at);
    }

    private static BufferedImage underImg;
    private static String underKey;

    private static void pickUnderlay(Ui u, Model m) {
        java.awt.geom.AffineTransform at = u.g.getTransform();
        int iw = (int) Math.ceil(u.f.vw * at.getScaleX()), ih = (int) Math.ceil(u.f.vh * at.getScaleY());
        String key = m.book.underKey + "|" + at.getScaleX() + "|" + u.f.vw + "|" + sideOpen + infoOpen + sideW + infoW + Theme.accentIndex + Palette.mode + Palette.opacity;
        if (underImg == null || underImg.getWidth() != iw || underImg.getHeight() != ih || !key.equals(underKey)) {
            if (underImg == null || underImg.getWidth() != iw || underImg.getHeight() != ih) underImg = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g2 = underImg.createGraphics();
            g2.setComposite(java.awt.AlphaComposite.Clear);
            g2.fillRect(0, 0, iw, ih);
            g2.setComposite(java.awt.AlphaComposite.SrcOver);
            g2.setTransform(at);
            int hitsBefore = u.f.hits.size(), itemsBefore = u.f.items.size();
            Frame scratch = u.f;
            Ui cu = new Ui(g2, scratch);
            cu.rr(0, 0, u.f.vw, u.f.vh, 0, c(0x05070b, 0.82f));
            side(cu, m);
            NotebookView.center(cu, m.book);
            NotebookView.right(cu, m.book);
            edges(cu, u.f.vh, true);
            NotebookView.pickerStatic(cu, m.book);
            g2.dispose();
            // Klickflächen/Icons von dahinter verwerfen – das Fenster deckt alles ab
            while (u.f.hits.size() > hitsBefore) u.f.hits.remove(u.f.hits.size() - 1);
            while (u.f.items.size() > itemsBefore) u.f.items.remove(u.f.items.size() - 1);
            underKey = key;
        }
        java.awt.Composite oc = u.g.getComposite();
        u.g.setTransform(new java.awt.geom.AffineTransform());
        u.g.setComposite(java.awt.AlphaComposite.Src);
        u.g.drawImage(underImg, 0, 0, null);
        u.g.setComposite(oc);
        u.g.setTransform(at);
    }

    private static void galleryHeader(Ui u, Model m) {
        double vw = u.f.vw;
        double x = L() + 32, w = vw - L() - 64;
        panelToggle(u, "toggle:left", x, 26, true);
        x += 50;
        w -= 50;
        // Kopfzeile
        Font tf = Fonts.display(22);
        double tw = u.text(u.fit(m.filterLabel, tf, w - 560), x, 30, tf, c(TEXT_BRIGHT));
        u.text(m.total + (m.total == 1 ? " screenshot" : " screenshots"), x + tw + 12, 38, Fonts.inter(Fonts.MEDIUM, 12.5f), c(DIM));
        double rx = x + w;
        u.button("folder", rx -= 116, 26, 116, 38, "Folder", Ui.Style.SECONDARY, "folder");
        u.button("sort", rx -= 136, 26, 128, 38, m.newestFirst ? "Newest" : "Oldest", Ui.Style.SECONDARY, "chevron-updown");
        double sw = 250;
        rx -= sw + 8;
        u.textField("f:search", rx, 26, sw, 38, m.search, Fonts.inter(Fonts.MEDIUM, 13), null, 0, 34);
        u.drawIcon("search", rx + 12, 37, 16, c(MUTED), 2f);
        if (m.search.text.isEmpty()) u.text("Search place, biome, date…", rx + 34, 37, Fonts.inter(Fonts.REGULAR, 13), c(DIM));

    }

    private static void galleryGrid(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        double x = L() + 32 + 50, w = vw - L() - 64 - 50;
        double top = 84, bottom = vh - 12, viewH = bottom - top;
        int cols = Math.max(1, (int) ((w + GAP) / (TILE_W + GAP)));
        double tw2 = (w - (cols - 1) * GAP) / cols, th = tw2 * 9 / 16;
        // Höhe
        double contentH = 0;
        for (Day d : m.days) contentH += DAY_H + Math.ceil(d.tiles.size() / (double) cols) * (th + GAP) + 8;
        if (m.selected > 0) contentH += 64; // Platz für die Auswahlleiste
        m.maxScroll = Math.max(0, contentH - viewH);
        m.scroll = Math.max(0, Math.min(m.maxScroll, u.scrollFor("gallery", m.scroll)));
        Shape old = u.g.getClip();
        Rectangle2D view = new Rectangle2D.Double(L(), top, vw - L(), viewH);
        u.g.clip(view);
        double y = top - m.scroll;
        for (Day d : m.days) {
            if (y + DAY_H > top && y < bottom) {
                double dw = u.text(d.title, x, y + 10, Fonts.inter(Fonts.BOLD, 15), c(TEXT_BRIGHT));
                u.text(d.count, x + dw + 10, y + 12.5, Fonts.inter(Fonts.MEDIUM, 12), c(DIM));
            }
            y += DAY_H;
            for (int i = 0; i < d.tiles.size(); i++) {
                int col = i % cols;
                if (col == 0 && i > 0) y += th + GAP;
                double tx = x + col * (tw2 + GAP);
                if (y + th > top && y < bottom) tile(u, d.tiles.get(i), d.firstIndex + i, tx, y, tw2, th, view, m.selected > 0);
            }
            y += th + GAP + 8;
        }
        if (m.days.isEmpty() && m.empty != null) {
            u.text(m.empty, x, top + 20, Fonts.inter(Fonts.REGULAR, 14), c(MUTED));
        }
        u.g.setClip(old);
        if (m.maxScroll > 0) {
            u.scrollbar("gallery", vw - 10, top, viewH, contentH, m.scroll, m.maxScroll, 4, false);
        }
        if (m.selected > 0) selectionBar(u, m);
    }

    /** Leiste unten, solange Screenshots markiert sind. */
    private static void selectionBar(Ui u, Model m) {
        Font f = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
        String label = m.selected + (m.selected == 1 ? " selected" : " selected");
        String del = m.confirmBulk ? "Delete " + m.selected + "?" : "Delete";
        Font bf = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
        double wAll = 120, wFav = 124, wDel = u.width(del, bf) + 58, wClose = 36;
        double lw = u.width(label, f);
        double w = 20 + lw + 18 + wAll + 8 + wFav + 8 + wDel + 10 + wClose + 10;
        double x = L() + (u.f.vw - L()) / 2 - w / 2, y = u.f.vh - 70, h = 54;
        u.hit("passive:selbar", x, y, w, h, 18);
        u.shadow(x, y + 4, w, h, 18, 0.5f, 0x000000);
        u.rr(x, y, w, h, 18, c(0x121822, 0.97f));
        u.strokeRr(x, y, w, h, 18, c(lighten(Theme.accent().c1()), 0.35f));
        double cx = x + 20;
        u.textMid(label, cx, y + h / 2, f, c(TEXT_BRIGHT));
        cx += lw + 18;
        u.button("sel:all", cx, y + 8, wAll, 38, "Select all", Ui.Style.SECONDARY, null);
        cx += wAll + 8;
        u.button("sel:fav", cx, y + 8, wFav, 38, "Favorite", Ui.Style.SECONDARY, "star");
        cx += wFav + 8;
        u.button("sel:delete", cx, y + 8, wDel, 38, del, m.confirmBulk ? Ui.Style.DANGER : Ui.Style.SECONDARY, "trash");
        cx += wDel + 10;
        float p = u.hp("sel:clear");
        u.rr(cx, y + 9, wClose, 36, 10, c(0xffffff, 0.04f + 0.08f * p));
        u.drawIcon("close", cx + 10, y + 19, 16, c(p > 0 ? TEXT_BRIGHT : MUTED), 2.2f);
        u.hit("sel:clear", cx, y + 9, wClose, 36, 10);
    }

    private static final int PAD = 18;
    /** Fertig gezeichnete Kacheln in Bildschirmauflösung: beim Scrollen nur noch kopieren statt neu zeichnen. */
    private static final java.util.Map<String, BufferedImage> TILES = new java.util.LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<String, BufferedImage> e) {
            return size() > 160;
        }
    };

    private static void tile(Ui u, Tile t, int idx, double x, double y, double w, double h, Rectangle2D view, boolean selecting) {
        Theme.Accent a = Theme.accent();
        String id = "shot:" + idx, fid = "fav:" + idx;
        float p = Math.max(u.hp(id), u.hp(fid));
        float fp = u.hp(fid);
        if (p > 0 || !blitCached(u, t, x, y, w, h)) Palette.raw(() -> tileBody(u, t, x, y, w, h, p, fp, selecting));
        hit(u, id, x, y, w, h, 12, view);
        if (t.favorite || p > 0) hit(u, fid, x + w - 34, y + 8, 26, 26, 8, view);
        // Markierung
        if (t.selected) {
            u.rr(x, y, w, h, 12, c(a.c1(), 0.16f));
            u.g.setStroke(new java.awt.BasicStroke(3f));
            u.g.setPaint(c(lighten(a.c1())));
            u.g.draw(new RoundRectangle2D.Double(x + 1.5, y + 1.5, w - 3, h - 3, 21, 21));
        }
        if (t.selected || (selecting && p > 0)) {
            double cx = x + 10, cy = y + 10, s = 24;
            if (t.selected) {
                u.rr(cx, cy, s, s, s / 2, Ui.lg(cx, cy, cx + s, cy + s, a.c1(), a.c2()));
                u.drawIcon("check", cx + 5, cy + 5, 14, c(a.onAccent()), 2.6f);
            } else {
                u.rr(cx, cy, s, s, s / 2, c(0x000000, 0.35f));
                u.strokeRr(cx, cy, s, s, s / 2, c(0xffffff, 0.85f));
            }
        }
    }

    /** Nicht-gehoverte Kachel aus dem Cache kopieren; false = (noch) nicht möglich. */
    private static boolean blitCached(Ui u, Tile t, double x, double y, double w, double h) {
        if (t.key == null || t.thumb == null) return false;
        AffineTransform at = u.g.getTransform();
        if (at.getShearX() != 0 || at.getShearY() != 0) return false;
        double sc = at.getScaleX();
        String key = t.key + "|" + Math.round(w * sc) + "x" + Math.round(h * sc) + "|" + Theme.accentIndex;
        BufferedImage img = TILES.get(key);
        if (img == null) {
            int iw = (int) Math.ceil((w + 2 * PAD) * sc), ih = (int) Math.ceil((h + 2 * PAD) * sc);
            img = new BufferedImage(iw, ih, BufferedImage.TYPE_INT_ARGB_PRE);
            java.awt.Graphics2D g2 = img.createGraphics();
            g2.scale(sc, sc);
            g2.translate(PAD - x, PAD - y);
            Palette.raw(() -> tileBody(new Ui(g2, new Frame()), t, x, y, w, h, 0f, 0f, false));
            g2.dispose();
            TILES.put(key, img);
        }
        int dx = (int) Math.round(at.getTranslateX() + (x - PAD) * sc), dy = (int) Math.round(at.getTranslateY() + (y - PAD) * sc);
        u.g.setTransform(new AffineTransform());
        u.g.drawImage(img, dx, dy, null);
        u.g.setTransform(at);
        return true;
    }

    private static void tileBody(Ui u, Tile t, double x, double y, double w, double h, float p, float fp, boolean selecting) {
        double off = selecting ? 30 : 0;
        Theme.Accent a = Theme.accent();
        Shape old = u.g.getClip();
        u.shadow(x, y + 3, w, h, 12, 0.25f + 0.2f * p, 0x000000);
        u.g.clip(new RoundRectangle2D.Double(x, y, w, h, 24, 24));
        if (t.thumb != null) cover(u, t.thumb, x, y, w, h, 1 + 0.03 * p);
        else {
            u.rr(x, y, w, h, 0, c(0x161c27));
            u.drawIcon("image", x + w / 2 - 12, y + h / 2 - 12, 24, c(DIM), 1.8f);
        }
        u.g.setPaint(new GradientPaint((float) x, (float) (y + h * 0.45), new java.awt.Color(0, 0, 0, 0), (float) x, (float) (y + h), new java.awt.Color(0, 0, 0, 190)));
        u.g.fill(new Rectangle2D.Double(x, y + h * 0.45, w, h * 0.55));
        if (p > 0) {
            // Ortsstempel oben beim Drüberfahren
            u.g.setPaint(new GradientPaint((float) x, (float) y, new java.awt.Color(0, 0, 0, (int) (170 * p)), (float) x, (float) (y + 46), new java.awt.Color(0, 0, 0, 0)));
            u.g.fill(new Rectangle2D.Double(x, y, w, 46));
            if (t.coords != null && !t.coords.isEmpty()) {
                Font sf = Fonts.mono(false, 11);
                u.withAlpha(p, () -> {
                    u.drawIcon("pin", x + 10 + off, y + 9, 12, c(0xffffff, 0.9f), 2f);
                    u.text(u.fit(t.coords + (t.dim.isEmpty() ? "" : " · " + t.dim), sf, w - 60 - off), x + 26 + off, y + 8, sf, c(0xffffff, 0.92f));
                    if (t.biome != null && !t.biome.isEmpty())
                        u.text(u.fit(t.biome, Fonts.inter(Fonts.MEDIUM, 10.5f), w - 60 - off), x + 26 + off, y + 24, Fonts.inter(Fonts.MEDIUM, 10.5f), c(0xffffff, 0.7f));
                });
            }
        }
        u.g.setClip(old);
        u.strokeRr(x, y, w, h, 12, p > 0 ? c(lighten(a.c1()), 0.5f * p + 0.1f) : c(0xffffff, 0.08f));
        // Fußzeile
        Font tf = Fonts.inter(Fonts.BOLD, 13);
        double tw = u.text(t.time, x + 12, y + h - 24, tf, c(0xffffff));
        int dot = !t.known ? 0x8b949e : t.server ? 0xfbbf24 : 0x67e8f9;
        u.g.setPaint(c(dot));
        u.g.fill(new java.awt.geom.Ellipse2D.Double(x + 12 + tw + 9, y + h - 17.5, 6, 6));
        u.text(u.fit(t.place, Fonts.inter(Fonts.MEDIUM, 12), w - tw - 60), x + 12 + tw + 21, y + 22.5 + h - 46, Fonts.inter(Fonts.MEDIUM, 12), c(0xffffff, 0.85f));
        // Favorit
        if (t.favorite || p > 0) {
            double fx = x + w - 34, fy = y + 8;
            u.rr(fx, fy, 26, 26, 8, c(0x000000, 0.35f + 0.2f * fp));
            star(u, fx + 5, fy + 5, 16, t.favorite, fp);
        }
    }

    static void star(Ui u, double x, double y, double s, boolean filled, float hover) {
        java.awt.geom.Path2D.Double path = new java.awt.geom.Path2D.Double();
        for (int i = 0; i < 10; i++) {
            double ang = Math.PI / 2 + i * Math.PI / 5;
            double r = i % 2 == 0 ? s / 2 : s / 4.6;
            double px = x + s / 2 + Math.cos(ang) * r, py = y + s / 2 - Math.sin(ang) * r;
            if (i == 0) path.moveTo(px, py);
            else path.lineTo(px, py);
        }
        path.closePath();
        if (filled) {
            u.g.setPaint(c(0xfbbf24));
            u.g.fill(path);
        } else {
            u.g.setStroke(new java.awt.BasicStroke(1.6f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
            u.g.setPaint(c(Ui.mix(0xffffff, 0xfbbf24, hover), 0.9f));
            u.g.draw(path);
        }
    }

    /** Bild füllend (abgeschnitten) zeichnen. */
    private static void cover(Ui u, BufferedImage img, double x, double y, double w, double h, double extra) {
        double s = Math.max(w / img.getWidth(), h / img.getHeight()) * extra;
        double dw = img.getWidth() * s, dh = img.getHeight() * s;
        drawImage(u, img, x + (w - dw) / 2, y + (h - dh) / 2, s);
    }

    private static void drawImage(Ui u, BufferedImage img, double x, double y, double s) {
        Object hint = u.g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        u.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, s >= 2 ? RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR : RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        AffineTransform t = new AffineTransform();
        t.translate(x, y);
        t.scale(s, s);
        u.g.drawImage(img, t, null);
        if (hint != null) u.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, hint);
    }

    private static void hit(Ui u, String id, double x, double y, double w, double h, double r, Rectangle2D view) {
        Rectangle2D rect = new Rectangle2D.Double(x, y, w, h).createIntersection(view);
        if (rect.getWidth() > 0 && rect.getHeight() > 0) u.hit(id, rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight(), r);
    }

    // ------------------------------------------------------------------ Einzelansicht

    private static void viewer(Ui u, Model m, Viewer v) {
        double vw = u.f.vw, vh = u.f.vh;
        double ax = L(), aw = vw - L() - R(), top = 76, bottom = vh;
        // Bildfläche
        double ix = ax + 24, iy = top, iw = aw - 48, ih = bottom - top - 24;
        u.rr(ix, iy, iw, ih, 16, c(0x000000, 0.35f));
        Shape old = u.g.getClip();
        u.g.clip(new RoundRectangle2D.Double(ix, iy, iw, ih, 32, 32));
        u.hit("passive:v:image", ix, iy, iw, ih, 16);
        if (v.image != null) {
            double fit = Math.min(iw / v.imgW, ih / v.imgH);
            double s = v.zoom == 0 ? fit : v.zoom;
            v.shownScale = s;
            double dw = v.imgW * s, dh = v.imgH * s;
            // Verschieben begrenzen
            double maxX = Math.max(0, (dw - iw) / 2), maxY = Math.max(0, (dh - ih) / 2);
            v.panX = Math.max(-maxX, Math.min(maxX, v.panX));
            v.panY = Math.max(-maxY, Math.min(maxY, v.panY));
            double dx = ix + (iw - dw) / 2 + v.panX, dy = iy + (ih - dh) / 2 + v.panY;
            drawImage(u, v.image, dx, dy, s * v.imgW / v.image.getWidth());
            if (v.showStamp && v.stamp != null) {
                double vx0 = Math.max(dx, ix), vy1 = Math.min(dy + dh, iy + ih);
                double sc = Math.max(0.9, Math.min(1.4, Math.min(dw, iw) / 640));
                stamp(u, v.stamp, vx0 + 18 * sc, vy1 - 18 * sc, sc);
            }
        } else {
            u.text("Loading…", ix + iw / 2 - 30, iy + ih / 2 - 8, Fonts.inter(Fonts.MEDIUM, 14), c(MUTED));
        }
        u.g.setClip(old);
        // Kopf
        panelToggle(u, "toggle:left", ax + 24, 22, true);
        u.button("v:gallery", ax + 74, 22, 118, 38, "Gallery", Ui.Style.SECONDARY, "arrow-left");
        Font nf = Fonts.inter(Fonts.SEMIBOLD, 14);
        double nx = ax + 206;
        if (v.renaming) {
            u.textField("f:rename", nx, 22, Math.max(160, Math.min(360, aw - 520)), 38, v.rename, Fonts.inter(Fonts.MEDIUM, 13.5f), ".png", MUTED);
        } else {
            u.text(u.fit(v.title, nf, aw - 520), nx, 24, nf, c(TEXT_BRIGHT));
            u.text(u.fit(v.sub, Fonts.inter(Fonts.REGULAR, 12), aw - 520), nx, 44, Fonts.inter(Fonts.REGULAR, 12), c(MUTED));
        }
        // Zoom
        double zx = ax + aw - 24;
        panelToggle(u, "toggle:right", zx -= 38, 22, false);
        zx -= 12;
        u.button("v:fit", zx -= 64, 22, 64, 38, "Fit", v.zoom == 0 ? Ui.Style.PRIMARY : Ui.Style.SECONDARY, null);
        iconBtn(u, "v:zoomin", zx -= 46, 22, "zoom-in");
        Font pf = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
        String pct = Math.round(v.shownScale * 100) + "%";
        zx -= 56;
        u.textMid(pct, zx + 28 - u.width(pct, pf) / 2, 41, pf, c(SOFT));
        iconBtn(u, "v:zoomout", zx -= 42, 22, "zoom-out");

        // Pfeile
        if (v.index > 0) arrow(u, "v:prev", ix + 14, iy + ih / 2 - 22, "chevron-left");
        if (v.index < v.total - 1) arrow(u, "v:next", ix + iw - 58, iy + ih / 2 - 22, "chevron-right");

        if (infoOpen) info(u, m, v, vw - infoW, vh);
    }

    /** Knopf zum Ein-/Ausklappen einer Seitenleiste (Symbol: Fenster mit Randleiste). */
    static void panelToggle(Ui u, String id, double x, double y, boolean left) {
        Theme.Accent a = Theme.accent();
        float p = u.hp(id);
        boolean open = left ? sideOpen : infoOpen;
        u.rr(x, y, 38, 38, 10, c(0xffffff, 0.05f + 0.06f * p));
        u.strokeRr(x, y, 38, 38, 10, c(0xffffff, 0.10f));
        int col = p > 0 ? TEXT_BRIGHT : SOFT;
        u.g.setStroke(new java.awt.BasicStroke(1.8f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
        u.g.setPaint(c(col));
        u.g.draw(new RoundRectangle2D.Double(x + 10, y + 11, 18, 16, 5, 5));
        double bx = left ? x + 15.5 : x + 22.5;
        u.g.draw(new java.awt.geom.Line2D.Double(bx, y + 11, bx, y + 27));
        if (open) {
            // gefüllte Seite = offen
            u.g.setPaint(c(lighten(a.c1()), 0.8f));
            if (left) u.g.fill(new RoundRectangle2D.Double(x + 11, y + 12, 4.5, 14, 3, 3));
            else u.g.fill(new RoundRectangle2D.Double(x + 22.5, y + 12, 4.5, 14, 3, 3));
        }
        u.hit(id, x, y, 38, 38, 10);
    }

    /** Ziehbare Kanten der Seitenleisten. */
    private static void edges(Ui u, double vh, boolean viewer) {
        Theme.Accent a = Theme.accent();
        if (sideOpen) edge(u, "passive:edge:left", sideW, vh, a);
        if (viewer && infoOpen) edge(u, "passive:edge:right", u.f.vw - infoW, vh, a);
    }

    private static void edge(Ui u, String id, double x, double vh, Theme.Accent a) {
        float p = u.hp(id);
        if (p > 0) {
            u.rr(x - 1.5, 0, 3, vh, 1.5, c(lighten(a.c1()), 0.7f * p));
            u.rr(x - 3, vh / 2 - 24, 6, 48, 3, c(lighten(a.c1()), 0.9f * p));
        }
        u.hit(id, x - 5, 0, 10, vh, 0);
    }

    /** Rechtsklick-Menü. */
    public static final class Menu {
        public double x, y;
        public List<String[]> items = new ArrayList<>(); // {id, label, icon, key}
    }

    private static void menu(Ui u, Menu menu) {
        Theme.Accent a = Theme.accent();
        u.hit("menu:close", 0, 0, u.f.vw, u.f.vh, 0);
        Font f = Fonts.inter(Fonts.MEDIUM, 13);
        double w = 230, h = 8;
        // so breit, wie der längste Eintrag (mit Tastenkürzel) braucht
        for (String[] it : menu.items) {
            if (it[0].equals("-")) continue;
            double kw = it.length > 3 && it[3] != null ? u.width(it[3], Fonts.inter(Fonts.MEDIUM, 11)) + 16 : 0;
            w = Math.max(w, 40 + u.width(it[1], f) + 18 + kw);
        }
        w = Math.min(w, u.f.vw - 16);
        for (String[] it : menu.items) h += it[0].equals("-") ? 9 : 34;
        double x = Math.min(menu.x, u.f.vw - w - 8), y = Math.min(menu.y, u.f.vh - h - 8);
        u.shadow(x, y + 6, w, h, 12, 0.5f, 0x000000);
        u.rr(x, y, w, h, 12, c(0x121822, 0.98f));
        u.strokeRr(x, y, w, h, 12, c(0xffffff, 0.12f));
        u.hit("menu:panel", x, y, w, h, 12);
        double iy = y + 4;
        for (String[] it : menu.items) {
            if (it[0].equals("-")) {
                u.rr(x + 10, iy + 4, w - 20, 1, 0, c(0xffffff, 0.08f));
                iy += 9;
                continue;
            }
            String id = "menu:" + it[0];
            float p = u.hp(id);
            boolean danger = it[0].equals("v:delete");
            if (p > 0) u.rr(x + 4, iy, w - 8, 34, 8, danger ? c(0xf85149, 0.14f * p) : Ui.lg(x, iy, x + w, iy, Ui.alpha(a.c1(), 0.20f * p), Ui.alpha(a.c2(), 0.18f * p)));
            u.drawIcon(it[2], x + 14, iy + 9, 16, c(danger ? 0xff7b72 : p > 0 ? lighten(a.c1()) : MUTED), 2f);
            u.textMid(it[1], x + 40, iy + 17, f, c(danger ? 0xffb4ae : p > 0 ? TEXT_BRIGHT : TEXT));
            if (it.length > 3 && it[3] != null) u.textRight(it[3], x + w - 14, iy + 10, Fonts.inter(Fonts.MEDIUM, 11), c(DIM));
            u.hit(id, x + 4, iy, w - 8, 34, 8);
            iy += 34;
        }
    }

    private static void arrow(Ui u, String id, double x, double y, String icon) {
        float p = u.hp(id);
        u.g.setPaint(c(0x000000, 0.45f + 0.2f * p));
        u.g.fill(new java.awt.geom.Ellipse2D.Double(x, y, 44, 44));
        u.drawIcon(icon, x + 12, y + 12, 20, c(0xffffff, 0.8f + 0.2f * p), 2.2f);
        u.hit(id, x, y, 44, 44, 22);
    }

    private static void iconBtn(Ui u, String id, double x, double y, String icon) {
        float p = u.hp(id);
        u.rr(x, y, 38, 38, 10, c(0xffffff, 0.05f + 0.06f * p));
        u.strokeRr(x, y, 38, 38, 10, c(0xffffff, 0.10f));
        u.drawIcon(icon, x + 10, y + 10, 18, c(p > 0 ? TEXT_BRIGHT : SOFT), 2f);
        u.hit(id, x, y, 38, 38, 10);
    }

    private static void info(Ui u, Model m, Viewer v, double x, double vh) {
        Theme.Accent a = Theme.accent();
        double INFO_W = infoW;
        u.rr(x, 0, INFO_W, vh, 0, c(0x0a0d13, 0.94f));
        u.rr(x, 0, 1, vh, 0, c(0xffffff, 0.07f));
        double px = x + 22, w = INFO_W - 44, y = 28;
        u.text("INFO", px, y, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
        y += 22;
        Font lf = Fonts.inter(Fonts.MEDIUM, 11.5f), vf = Fonts.inter(Fonts.SEMIBOLD, 13);
        for (String[] row : v.info) {
            u.text(row[0], px, y, lf, c(DIM));
            if (row[2] != null) {
                String id = "v:" + row[2];
                float p = u.hp(id);
                double tw = u.text(u.fit(row[1], Fonts.mono(true, 12.5f), w - 24), px, y + 17, Fonts.mono(true, 12.5f), c(Ui.mix(lighten(a.c1()), 0xffffff, p * 0.4f)));
                u.drawIcon("copy", px + tw + 8, y + 18, 13, c(lighten(a.c1()), 0.6f + 0.4f * p), 2f);
                u.hit(id, px - 4, y + 12, tw + 30, 24, 6);
            } else {
                u.text(u.fit(row[1], vf, w), px, y + 17, vf, c(TEXT));
            }
            y += 44;
        }
        if (v.direction != null) {
            u.rr(px, y, w, 40, 10, Ui.lg(px, y, px + w, y, Ui.alpha(a.c1(), 0.14f), Ui.alpha(a.c2(), 0.12f)));
            u.drawIcon("pin", px + 12, y + 12, 16, c(lighten(a.c1())), 2f);
            u.textMid(u.fit(v.direction, Fonts.inter(Fonts.MEDIUM, 12.5f), w - 46), px + 36, y + 20, Fonts.inter(Fonts.MEDIUM, 12.5f), c(TEXT));
            y += 52;
        }
        y += 8;
        u.rr(px, y - 10, w, 1, 0, c(0xffffff, 0.06f));
        u.text("ACTIONS", px, y, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
        y += 20;
        y = action(u, "v:fav", px, y, w, "star", v.favorite ? "Remove from favorites" : "Add to favorites", null, v.favorite);
        y = action(u, "v:stamp", px, y, w, "calendar", v.showStamp ? "Hide time & place stamp" : "Show time & place stamp", null, v.showStamp);
        y = action(u, "v:savestamped", px, y, w, "download", "Save copy with stamp", null, false);
        y = action(u, "v:open", px, y, w, "external", "Open in image viewer", null, false);
        y = action(u, "v:folder", px, y, w, "folder", "Show in folder", null, false);
        y = action(u, "v:rename", px, y, w, "edit", v.renaming ? "Save name" : "Rename", "F2", false);
        action(u, "v:delete", px, y, w, "trash", v.confirmDelete ? "Click again to delete" : "Delete", "Del", v.confirmDelete);
    }

    private static double action(Ui u, String id, double x, double y, double w, String icon, String label, String key, boolean on) {
        float p = u.hp(id);
        boolean danger = id.equals("v:delete");
        int col = danger ? 0xff7b72 : on ? lighten(Theme.accent().c1()) : SOFT;
        if (p > 0 || (danger && on)) u.rr(x - 8, y, w + 16, 36, 9, c(danger ? 0xf85149 : 0xffffff, (danger && on ? 0.12f : 0) + 0.06f * p));
        if (icon.equals("star")) star(u, x + 1, y + 10, 16, on, p);
        else u.drawIcon(icon, x, y + 10, 16, c(col), 2f);
        u.textMid(label, x + 28, y + 18, Fonts.inter(Fonts.MEDIUM, 13), c(danger ? 0xffb4ae : on ? TEXT_BRIGHT : TEXT));
        if (key != null) {
            Font kf = Fonts.inter(Fonts.SEMIBOLD, 10.5f);
            double kw = Math.max(22, u.width(key, kf) + 12);
            u.strokeRr(x + w - kw, y + 9, kw, 18, 5, c(0xffffff, 0.14f));
            u.textMid(key, x + w - kw / 2 - u.width(key, kf) / 2, y + 18, kf, c(MUTED));
        }
        u.hit(id, x - 8, y, w + 16, 36, 9);
        return y + 38;
    }

    // ------------------------------------------------------------------ Stempel

    /** Zeit- und Ortsstempel, links unten verankert bei (x, bottom). Auch zum Einbrennen in eine Kopie. */
    public static void stamp(Ui u, Stamp s, double x, double bottom, double sc) {
        Palette.raw(() -> stampRaw(u, s, x, bottom, sc));
    }

    private static void stampRaw(Ui u, Stamp s, double x, double bottom, double sc) {
        Font f1 = Fonts.inter(Fonts.SEMIBOLD, (float) (15 * sc)), f2 = Fonts.inter(Fonts.MEDIUM, (float) (13 * sc));
        Font mono = Fonts.mono(false, (float) (12.5 * sc));
        String l1 = s.date + "  ·  " + s.time;
        String place = s.place == null || s.place.isEmpty() ? "Unknown place" : s.place;
        String l2b = (s.dim == null || s.dim.isEmpty() ? "" : "  ·  " + s.dim);
        double w1 = u.width(l1, f1), w2 = u.width(place, f2) + u.width(l2b, f2), w3 = s.coords == null || s.coords.isEmpty() ? 0 : u.width(s.coords, mono);
        double pad = 14 * sc, icon = 16 * sc, gap = 9 * sc, lh = 22 * sc;
        int lines = w3 > 0 ? 3 : 2;
        double w = pad * 2 + icon + gap + Math.max(w1, Math.max(w2, w3)), h = pad * 2 + lines * lh - 4 * sc;
        double y = bottom - h;
        u.rr(x, y, w, h, 12 * sc, c(0x0a0d13, 0.72f));
        u.strokeRr(x, y, w, h, 12 * sc, c(0xffffff, 0.14f));
        double tx = x + pad + icon + gap, ly = y + pad;
        u.drawIcon("calendar", x + pad, ly + 2 * sc, icon, c(0xffffff, 0.9f), (float) (2 * sc));
        u.text(l1, tx, ly, f1, c(0xffffff));
        ly += lh;
        int dot = s.server ? 0xfbbf24 : 0x67e8f9;
        u.drawIcon("pin", x + pad, ly + 2 * sc, icon, c(dot), (float) (2 * sc));
        double pw = u.text(place, tx, ly + sc, f2, c(0xffffff, 0.92f));
        u.text(l2b, tx + pw, ly + sc, f2, c(0xffffff, 0.65f));
        if (w3 > 0) {
            ly += lh;
            u.text(s.coords, tx, ly + sc, mono, c(0xffffff, 0.85f));
        }
    }
}
