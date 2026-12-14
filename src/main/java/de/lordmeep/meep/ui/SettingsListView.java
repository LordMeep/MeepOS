package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Settings im Listen-Stil: Tabs links (mit Suche), Einstellungszeilen rechts, Infozeile unten.
 * Aktionen: back, tab:&lt;id&gt;, resettab, banner, row:&lt;id&gt; (Schalter/Link/Auswahl), prev:&lt;id&gt;, next:&lt;id&gt;,
 * sl:&lt;id&gt; (Slider, Ziehen), reset:&lt;id&gt;, btn:&lt;id&gt;:&lt;i&gt;.
 */
public final class SettingsListView {

    public static final double SIDEBAR = 280, INFO_H = 58, ROW_H = 46;

    private static int swatchCount(Row r) {
        return r.id.equals("meep.theme") ? Palette.MODES.length : r.id.equals("meep.vibe") ? VIBES.length : Theme.ACCENTS.length;
    }

    /** Abstand der Farbfelder: normal 38, bei vielen Feldern in schmalen Fenstern enger (Platz für die Beschriftung). */
    private static double swatchStep(Row r, double w) {
        return Math.max(26, Math.min(38, (w - 230) / swatchCount(r)));
    }

    private SettingsListView() {
    }

    // ------------------------------------------------------------------ Model

    public static final class Tab {
        public String id, icon, label, meta = "", group;
        public boolean external;

        public Tab(String group, String id, String icon, String label) {
            this.group = group;
            this.id = id;
            this.icon = icon;
            this.label = label;
        }
    }

    public enum Kind { TOGGLE, SLIDER, CYCLE, LINK, RADIO, VALUE, BUTTONS, TEXT, KEY, SWATCHES, ADD }

    public static final class Row {
        public String id, label, sub, value = "", tab, tabIcon, linkMeta;
        public Kind kind = Kind.VALUE;
        public double frac;
        public boolean on, changed, enabled = true, external;
        /** Lautstärke-Sperre: Schloss anzeigen / gesperrt / bewegt sich gerade mit (Strg). */
        public boolean lockable, locked, linked;
        /** KEY: Taste doppelt belegt / wartet gerade auf eine Taste. */
        public boolean conflict, listening;
        /** KEY bei Konflikt: Sprung-Knopf zur nächsten Aktion mit derselben Taste. */
        public boolean jump;
        /** Kurzes Aufleuchten nach einem Sprung (0..1). */
        public float flash;
        /** SWATCHES: gewählte Akzentfarbe. */
        public int selected;
        public String[] buttons;
        /** Mülleimer-Knopf vor dem Regler (Aktion „rowdel:id“). */
        public boolean deletable;
        /** ADD: Eingabefelder (Text, Zahl mit Einheit) und Knopf „btn:id:0“. */
        public TextField field, field2;
        public String fieldId, field2Id, unit, addLabel;
        /** TEXT: umbrochene Zeilen (beim Zeichnen berechnet). */
        public List<String> lines;
        public boolean dim;

        double height() {
            return kind == Kind.TEXT && lines != null ? Math.max(ROW_H, 20 + lines.size() * 19) : ROW_H;
        }
    }

    public static final class Section {
        public String title, hint;
        public boolean hintActive;
        public List<Row> rows = new ArrayList<>();

        public Section(String title) {
            this.title = title;
        }
    }

    public static final class Banner {
        public String icon, title, sub;
        public boolean warning;
    }

    public static final class AboutCard {
        public String title, version, sub, account, accountSub;
    }

    /** Filterleiste über der Liste (Key binds): links der Filter, rechts Suchfeld / Tastenfang / Kategorie-Auswahl. */
    public static final class KeyFilter {
        public enum Input { TEXT, KEY, CATEGORY, NONE }

        public String modeLabel, modeIcon;
        public String[][] modes; // {id, label, icon, hint}
        public Input input = Input.TEXT;
        public TextField field;
        public boolean capturing;
        public String captured; // Tastenname oder null
        public String category; // gewählte Kategorie (Label) oder null
        public List<String> categories = new ArrayList<>();
        public boolean menuOpen, catOpen;
        public String note = "";
    }

    public static final class Model {
        public List<Tab> tabs = new ArrayList<>();
        public String active;
        public TextField search;
        public String query = "";
        public String title = "", subtitle = "";
        public boolean resetTab;
        public Banner banner, notice;
        public AboutCard about;
        public List<Section> sections = new ArrayList<>();
        public String infoTitle = "", infoText = "", infoImpact;
        public int infoImpactColor;
        public String empty;
        public double scroll, maxScroll;
        public KeyFilter keyFilter;
        /** Einfache Suchleiste über der Liste (z. B. Sprachen); id ist die Feld-Id. */
        public TextField filterField;
        public String filterId;
        /** Zeile, zu der einmalig gescrollt werden soll (mittig). */
        public String scrollTo;
    }

    /** Slider-Spur je Zeile (virtuelle Koordinaten x, Breite) – fürs Ziehen. */
    public static final Map<String, double[]> SLIDERS = new HashMap<>();

    // ------------------------------------------------------------------ Zeichnen

    public static void draw(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.8f));
        sidebar(u, m);
        SLIDERS.clear();

        double x = SIDEBAR + 36, w = Math.min(920, vw - SIDEBAR - 72), top = 30;
        // Kopf
        Font tf = Fonts.display(28);
        u.text(m.title, x, top, tf, c(TEXT_BRIGHT));
        u.text(m.subtitle, x, top + 40, Fonts.inter(Fonts.REGULAR, 13), c(MUTED));
        if (m.resetTab) {
            double bw = 112;
            u.button("resettab", x + w - bw, top + 8, bw, 34, "Reset tab", Ui.Style.SECONDARY, "refresh");
        }
        double y = top + 72;

        double filterY = y;
        if (m.keyFilter != null || m.filterField != null) y += 54;
        Font textFont = Fonts.inter(Fonts.REGULAR, 13);
        for (Section s : m.sections) for (Row r : s.rows) {
            if (r.kind == Kind.TEXT) r.lines = DisconnectedView.wrap(u, r.label, textFont, w - 8 - 48, 30);
        }
        double viewTop = y, viewH = vh - INFO_H - viewTop - 10;
        Rectangle2D view = new Rectangle2D.Double(x - 12, viewTop, w + 24, viewH);
        double contentH = contentHeight(m);
        m.maxScroll = Math.max(0, contentH - viewH);
        if (m.scrollTo != null) {
            double off = rowOffset(m, m.scrollTo);
            if (off >= 0) m.scroll = off - viewH / 2 + ROW_H / 2;
        }
        m.scroll = Math.max(0, Math.min(m.maxScroll, u.scrollFor("list", m.scroll)));

        Shape old = u.g.getClip();
        u.g.clip(view);
        double cy = viewTop - m.scroll;
        if (m.about != null) cy = about(u, m.about, x, cy, w);
        if (m.notice != null) cy = banner(u, null, m.notice, x, cy, w, view);
        if (m.banner != null) cy = banner(u, "banner", m.banner, x, cy, w, view);
        for (Section s : m.sections) {
            if (s.title != null) {
                u.text(s.title.toUpperCase(Locale.ROOT), x + 12, cy + 4, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
                if (s.hint != null) {
                    Font hf = Fonts.inter(Fonts.MEDIUM, 11.5f);
                    double hw = u.width(s.hint, hf);
                    int hc = s.hintActive ? lighten(Theme.accent().c1()) : MUTED;
                    if (s.hintActive) u.rr(x + w - 12 - hw - 10, cy - 2, hw + 20, 20, 10, c(Theme.accent().c1(), 0.16f));
                    u.text(s.hint, x + w - 12 - hw, cy + 1, hf, c(hc));
                }
                cy += 22;
            }
            double gh = 8;
            for (Row r : s.rows) gh += r.height();
            u.rr(x, cy, w, gh, 14, c(0x121822, 0.82f));
            u.strokeRr(x, cy, w, gh, 14, c(0xffffff, 0.07f));
            double ry = cy + 4;
            for (int i = 0; i < s.rows.size(); i++) {
                Row r = s.rows.get(i);
                double rh = r.height();
                boolean visible = ry + rh > viewTop && ry < viewTop + viewH;
                boolean full = ry >= viewTop - 1 && ry + rh <= viewTop + viewH + 1;
                if (visible) {
                    if (r.kind == Kind.TEXT) textRow(u, r, x + 4, ry, w - 8, i == s.rows.size() - 1, textFont);
                    else row(u, m, r, x + 4, ry, w - 8, i == s.rows.size() - 1, view, full);
                }
                ry += rh;
            }
            cy += gh + 14;
        }
        if (m.sections.isEmpty() && m.empty != null) {
            u.text(m.empty, x + 4, cy + 8, Fonts.inter(Fonts.REGULAR, 13.5f), c(MUTED));
        }
        u.g.setClip(old);
        if (m.maxScroll > 0) {
            u.scrollbar("list", x + w + 14, viewTop, viewH, contentH, m.scroll, m.maxScroll, 4, false);
        }
        if (m.keyFilter != null) keyFilter(u, m.keyFilter, x, filterY, w);
        else if (m.filterField != null) {
            u.textField(m.filterId, x, filterY, w, 40, m.filterField, Fonts.inter(Fonts.MEDIUM, 13.5f), null, 0, 36);
            u.drawIcon("search", x + 13, filterY + 12, 16, c(MUTED), 2f);
        }
        info(u, m);
    }

    // ------------------------------------------------------------------ Filterleiste

    private static void keyFilter(Ui u, KeyFilter f, double x, double y, double w) {
        Theme.Accent a = Theme.accent();
        double h = 40, fw = 190;
        // Filter-Knopf links
        float fp = u.hp("kf:menu");
        u.rr(x, y, fw, h, 12, c(0xffffff, f.menuOpen ? 0.10f : 0.05f + 0.05f * fp));
        u.strokeRr(x, y, fw, h, 12, c(f.menuOpen ? lighten(a.c1()) : 0xffffff, f.menuOpen ? 0.5f : 0.10f));
        u.text("Filter", x + 14, y + 6, Fonts.inter(Fonts.BOLD, 9.5f), c(DIM));
        u.drawIcon(f.modeIcon, x + 14, y + 20, 14, c(lighten(a.c1())), 2f);
        u.text(f.modeLabel, x + 34, y + 18, Fonts.inter(Fonts.SEMIBOLD, 13), c(TEXT_BRIGHT));
        u.drawIcon(f.menuOpen ? "chevron-up" : "chevron-down", x + fw - 28, y + 11, 18, c(MUTED), 2f);
        u.hit("kf:menu", x, y, fw, h, 12);

        double ix = x + fw + 10, iw = w - fw - 10;
        switch (f.input) {
            case TEXT -> {
                u.textField("f:keysearch", ix, y, iw, h, f.field, Fonts.inter(Fonts.MEDIUM, 13.5f), null, 0, 36);
                u.drawIcon("search", ix + 13, y + 12, 16, c(MUTED), 2f);
            }
            case KEY -> {
                float p = u.hp("kf:capture");
                boolean on = f.capturing;
                u.rr(ix, y, iw, h, 12, c(on ? a.c1() : 0xffffff, on ? 0.12f : 0.04f + 0.04f * p));
                u.strokeRr(ix, y, iw, h, 12, c(on ? lighten(a.c1()) : 0xffffff, on ? 0.6f : 0.10f));
                u.drawIcon("keyboard", ix + 13, y + 12, 16, c(on ? lighten(a.c1()) : MUTED), 2f);
                Font tf = Fonts.inter(Fonts.MEDIUM, 13.5f);
                if (on) {
                    u.text("Press any key or mouse button…", ix + 38, y + 11, tf, c(lighten(a.c1())));
                } else if (f.captured != null) {
                    Font kf = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
                    double kw = Math.max(34, u.width(f.captured, kf) + 20);
                    u.rr(ix + 38, y + 8, kw, 24, 7, c(0xffffff, 0.08f));
                    u.strokeRr(ix + 38, y + 8, kw, 24, 7, c(0xffffff, 0.18f));
                    u.textMid(f.captured, ix + 38 + kw / 2 - u.width(f.captured, kf) / 2, y + 20, kf, c(TEXT_BRIGHT));
                    u.text("Click to pick another key", ix + 38 + kw + 12, y + 11, tf, c(MUTED));
                    float cp = u.hp("kf:clearkey");
                    u.drawIcon("close", ix + iw - 30, y + 12, 16, c(cp > 0 ? TEXT : MUTED), 2.2f);
                } else {
                    u.text("Click here, then press a key to find what it's bound to", ix + 38, y + 11, tf, c(MUTED));
                }
                u.hit("kf:capture", ix, y, iw - (f.captured != null && !on ? 40 : 0), h, 12);
                if (f.captured != null && !on) u.hit("kf:clearkey", ix + iw - 40, y, 40, h, 12);
            }
            case CATEGORY -> {
                float p = u.hp("kf:cat");
                u.rr(ix, y, iw, h, 12, c(0xffffff, f.catOpen ? 0.10f : 0.04f + 0.04f * p));
                u.strokeRr(ix, y, iw, h, 12, c(f.catOpen ? lighten(a.c1()) : 0xffffff, f.catOpen ? 0.5f : 0.10f));
                u.drawIcon("layers", ix + 13, y + 12, 16, c(MUTED), 2f);
                u.text(f.category == null ? "All categories" : f.category, ix + 38, y + 11, Fonts.inter(Fonts.MEDIUM, 13.5f),
                        c(f.category == null ? MUTED : TEXT_BRIGHT));
                u.drawIcon(f.catOpen ? "chevron-up" : "chevron-down", ix + iw - 30, y + 11, 18, c(MUTED), 2f);
                u.hit("kf:cat", ix, y, iw, h, 12);
            }
            case NONE -> {
                u.rr(ix, y, iw, h, 12, c(0xffffff, 0.025f));
                u.strokeRr(ix, y, iw, h, 12, c(0xffffff, 0.06f));
                u.text(f.note, ix + 16, y + 11, Fonts.inter(Fonts.MEDIUM, 13.5f), c(MUTED));
            }
        }

        // Aufklappmenüs zuletzt (liegen über der Liste)
        if (f.menuOpen) {
            double my = y + h + 6, rowH = 44, mh = f.modes.length * rowH + 8;
            u.rr(0, 0, u.f.vw, u.f.vh, 0, c(0x000000, 0.001f));
            u.hit("kf:close", 0, 0, u.f.vw, u.f.vh, 0);
            u.shadow(x, my + 8, 320, mh, 14, 0.5f, 0x000000);
            u.rr(x, my, 320, mh, 14, c(Theme.DIALOG, 0.98f));
            u.strokeRr(x, my, 320, mh, 14, c(0xffffff, 0.10f));
            u.hit("kf:panel", x, my, 320, mh, 14);
            for (int i = 0; i < f.modes.length; i++) {
                String[] md = f.modes[i];
                String id = "kf:mode:" + md[0];
                double ry = my + 4 + i * rowH;
                float p = u.hp(id);
                boolean sel = md[1].equals(f.modeLabel);
                if (sel || p > 0) u.rr(x + 4, ry, 312, rowH, 10, c(sel ? a.c1() : 0xffffff, sel ? 0.14f : 0.06f * p));
                u.drawIcon(md[2], x + 16, ry + 13, 17, c(sel ? lighten(a.c1()) : SOFT), 2f);
                u.text(md[1], x + 44, ry + 6, Fonts.inter(Fonts.SEMIBOLD, 13.5f), c(TEXT_BRIGHT));
                u.text(md[3], x + 44, ry + 24, Fonts.inter(Fonts.REGULAR, 11.5f), c(MUTED));
                u.hit(id, x + 4, ry, 312, rowH, 10);
            }
        }
        if (f.catOpen) {
            double my = y + h + 6, rowH = 34;
            int n = f.categories.size() + 1;
            double mh = Math.min(u.f.vh - my - 70, n * rowH + 8);
            u.rr(0, 0, u.f.vw, u.f.vh, 0, c(0x000000, 0.001f));
            u.hit("kf:close", 0, 0, u.f.vw, u.f.vh, 0);
            u.shadow(ix, my + 8, iw, mh, 14, 0.5f, 0x000000);
            u.rr(ix, my, iw, mh, 14, c(Theme.DIALOG, 0.98f));
            u.strokeRr(ix, my, iw, mh, 14, c(0xffffff, 0.10f));
            u.hit("kf:panel", ix, my, iw, mh, 14);
            Shape old = u.g.getClip();
            u.g.clip(new Rectangle2D.Double(ix, my, iw, mh));
            for (int i = 0; i < n; i++) {
                double ry = my + 4 + i * rowH;
                if (ry + rowH > my + mh) break;
                String label = i == 0 ? "All categories" : f.categories.get(i - 1);
                String id = "kf:catsel:" + (i - 1);
                float p = u.hp(id);
                boolean sel = i == 0 ? f.category == null : label.equals(f.category);
                if (sel || p > 0) u.rr(ix + 4, ry, iw - 8, rowH, 9, c(sel ? a.c1() : 0xffffff, sel ? 0.14f : 0.06f * p));
                u.text(label, ix + 16, ry + 8, Fonts.inter(i == 0 ? Fonts.MEDIUM : Fonts.SEMIBOLD, 13), c(sel ? TEXT_BRIGHT : SOFT));
                u.hit(id, ix + 4, ry, iw - 8, rowH, 9);
            }
            u.g.setClip(old);
        }
    }

    /** Y-Versatz einer Zeile im Inhalt (wie beim Zeichnen), -1 wenn nicht vorhanden. */
    private static double rowOffset(Model m, String id) {
        double h = 0;
        if (m.about != null) h += 104;
        if (m.notice != null) h += 76;
        if (m.banner != null) h += 76;
        for (Section s : m.sections) {
            h += (s.title != null ? 22 : 0);
            double ry = h + 4;
            double gh = 8;
            for (Row r : s.rows) {
                if (r.id != null && r.id.equals(id)) return ry;
                ry += r.height();
                gh += r.height();
            }
            h += gh + 14;
        }
        return -1;
    }

    private static double contentHeight(Model m) {
        double h = 0;
        if (m.about != null) h += 104;
        if (m.notice != null) h += 76;
        if (m.banner != null) h += 76;
        for (Section s : m.sections) {
            h += (s.title != null ? 22 : 0) + 8 + 14;
            for (Row r : s.rows) h += r.height();
        }
        return h + 10;
    }

    public static void sidebar(Ui u, Model m) {
        double vh = u.f.vh;
        u.rr(0, 0, SIDEBAR, vh, 0, c(0x0a0d13, 0.9f));
        u.rr(SIDEBAR - 1, 0, 1, vh, 0, c(0xffffff, 0.07f));
        // Kopf
        float bp = u.hp("back");
        u.rr(24, 28, 38, 38, 19, c(0xffffff, 0.05f + 0.06f * bp));
        u.strokeRr(24, 28, 38, 38, 19, c(0xffffff, 0.10f));
        u.drawIcon("arrow-left", 33, 37, 20, c(TEXT), 2f);
        u.hit("back", 24, 28, 38, 38, 19);
        u.text("Settings", 74, 38, Fonts.display(24), c(TEXT_BRIGHT));
        // Suche
        double sy = 88;
        u.textField("f:search", 18, sy, SIDEBAR - 36, 40, m.search, Fonts.inter(Fonts.MEDIUM, 13.5f), null, 0, 34);
        u.drawIcon("search", 30, sy + 12, 16, c(MUTED), 2f);
        if (m.search.text.isEmpty()) {
            Font kf = Fonts.inter(Fonts.SEMIBOLD, 10.5f);
            double kw = u.width("Ctrl F", kf) + 12, kx = SIDEBAR - 18 - 10 - kw;
            u.strokeRr(kx, sy + 11, kw, 18, 6, c(0xffffff, 0.12f));
            u.textMid("Ctrl F", kx + 6, sy + 20, kf, c(MUTED));
        }
        // Tabs
        double ty = sy + 40 + 10;
        String group = null;
        Theme.Accent a = Theme.accent();
        boolean searching = !m.query.isEmpty();
        for (Tab t : m.tabs) {
            if (!t.group.equals(group)) {
                group = t.group;
                ty += 12;
                u.text(group, 28, ty, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
                ty += 20;
            }
            String id = "tab:" + t.id;
            boolean on = !searching && t.id.equals(m.active);
            float p = u.hp(id);
            if (on) {
                u.rr(18, ty, SIDEBAR - 36, 36, 10, Ui.lg(18, ty, SIDEBAR - 18, ty + 36, Ui.alpha(a.c1(), 0.20f), Ui.alpha(a.c2(), 0.18f)));
                u.strokeRr(18, ty, SIDEBAR - 36, 36, 10, c(lighten(a.c1()), 0.35f));
            } else if (p > 0) {
                u.rr(18, ty, SIDEBAR - 36, 36, 10, c(0xffffff, 0.05f * p));
            }
            u.drawIcon(t.icon, 30, ty + 9.5, 17, c(on ? lighten(a.c1()) : MUTED), 2f);
            u.text(t.label, 58, ty + 9, Fonts.inter(Fonts.SEMIBOLD, 13.5f), c(on ? TEXT_BRIGHT : SOFT));
            double mx = SIDEBAR - 30;
            if (t.external) {
                u.drawIcon("external", mx - 13, ty + 11.5, 13, c(DIM), 2f);
                mx -= 19;
            }
            if (t.meta != null && !t.meta.isEmpty()) u.textRight(t.meta, mx, ty + 10, Fonts.inter(Fonts.MEDIUM, 11.5f), c(DIM));
            u.hit(id, 18, ty, SIDEBAR - 36, 36, 10);
            ty += 38;
        }
    }

    private static double about(Ui u, AboutCard ac, double x, double y, double w) {
        double h = 88, aw = 300, gap = 16, lw = w - aw - gap;
        u.rr(x, y, lw, h, 16, c(0x121822, 0.82f));
        u.strokeRr(x, y, lw, h, 16, c(0xffffff, 0.07f));
        u.logoTile(x + 18, y + 18, 52);
        double tw = u.text(ac.title, x + 86, y + 20, Fonts.display(20), c(TEXT_BRIGHT));
        u.text(ac.version, x + 86 + tw + 8, y + 26, Fonts.inter(Fonts.MEDIUM, 13), c(MUTED));
        u.text(u.fit(ac.sub, Fonts.inter(Fonts.REGULAR, 12.5f), lw - 104), x + 86, y + 50, Fonts.inter(Fonts.REGULAR, 12.5f), c(MUTED));
        double ax = x + lw + gap;
        u.rr(ax, y, aw, h, 16, c(0x121822, 0.82f));
        u.strokeRr(ax, y, aw, h, 16, c(0xffffff, 0.07f));
        u.text("SIGNED IN AS", ax + 18, y + 16, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
        u.rr(ax + 18, y + 40, 32, 32, 9, Ui.lg(ax + 18, y + 40, ax + 50, y + 72, 0xfb923c, 0xea580c));
        String l = ac.account.isEmpty() ? "?" : ac.account.substring(0, 1).toUpperCase(Locale.ROOT);
        Font lf = Fonts.inter(Fonts.BOLD, 14);
        u.textMid(l, ax + 34 - u.width(l, lf) / 2, y + 56, lf, c(0xffffff));
        u.text(ac.account, ax + 60, y + 40, Fonts.inter(Fonts.SEMIBOLD, 14), c(TEXT_BRIGHT));
        u.text(ac.accountSub, ax + 60, y + 58, Fonts.inter(Fonts.REGULAR, 11.5f), c(MUTED));
        return y + h + 16;
    }

    private static double banner(Ui u, String id, Banner b, double x, double y, double w, Rectangle2D view) {
        double h = 62;
        Theme.Accent a = Theme.accent();
        float p = id != null ? u.hp(id) : 0;
        int col = b.warning ? WARN : lighten(a.c1());
        if (b.warning) {
            u.rr(x, y, w, h, 14, c(WARN, 0.08f));
            u.strokeRr(x, y, w, h, 14, c(WARN, 0.3f));
        } else {
            u.rr(x, y, w, h, 14, Ui.lg(x, y, x + w, y, Ui.alpha(a.c1(), 0.12f + 0.05f * p), Ui.alpha(a.c2(), 0.12f + 0.05f * p)));
            u.strokeRr(x, y, w, h, 14, c(lighten(a.c1()), 0.3f));
        }
        u.rr(x + 14, y + 13, 36, 36, 10, c(0xffffff, 0.08f));
        u.drawIcon(b.icon, x + 23, y + 22, 18, c(col), 2f);
        u.text(b.title, x + 64, y + 13, Fonts.inter(Fonts.SEMIBOLD, 14), c(TEXT_BRIGHT));
        u.text(u.fit(b.sub, Fonts.inter(Fonts.REGULAR, 12), w - 120), x + 64, y + 34, Fonts.inter(Fonts.REGULAR, 12), c(MUTED));
        if (id != null) {
            u.drawIcon("chevron-right", x + w - 36, y + 21, 20, c(p > 0 ? TEXT : MUTED), 2f);
            hit(u, id, x, y, w, h, 14, view);
        }
        return y + h + 14;
    }

    private static void hit(Ui u, String id, double x, double y, double w, double h, double r, Rectangle2D view) {
        Rectangle2D rect = new Rectangle2D.Double(x, y, w, h).createIntersection(view);
        if (rect.getWidth() > 0 && rect.getHeight() > 0) u.hit(id, rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight(), r);
    }

    private static void row(Ui u, Model m, Row r, double x, double y, double w, boolean last, Rectangle2D view, boolean full) {
        String rid = "row:" + r.id;
        boolean hov = rid.equals(u.f.hover) || ("sl:" + r.id).equals(u.f.hover) || ("prev:" + r.id).equals(u.f.hover)
                || ("next:" + r.id).equals(u.f.hover) || ("reset:" + r.id).equals(u.f.hover) || ("key:" + r.id).equals(u.f.hover) || ("unbind:" + r.id).equals(u.f.hover);
        hov |= ("jump:" + r.id).equals(u.f.hover);
        if (hov) u.rr(x, y, w, ROW_H, 10, c(0xffffff, 0.06f));
        else if (!last) u.rr(x + 12, y + ROW_H - 1, w - 24, 1, 0, c(0xffffff, 0.05f));
        Theme.Accent a = Theme.accent();
        if (r.flash > 0) {
            u.rr(x, y, w, ROW_H, 10, c(a.c1(), 0.22f * r.flash));
            u.strokeRr(x, y, w, ROW_H, 10, c(lighten(a.c1()), 0.6f * r.flash));
        }
        double cx = x + 12;
        if (r.changed) u.rr(cx, y + ROW_H / 2 - 3.5, 7, 7, 3.5, c(lighten(a.c1())));
        cx += 19;
        if (r.tab != null) {
            if (r.tabIcon != null) u.drawIcon(r.tabIcon, cx, y + ROW_H / 2 - 7, 14, c(MUTED), 2f);
            u.text(u.fit(r.tab, Fonts.inter(Fonts.SEMIBOLD, 11.5f), 100), cx + 20, y + ROW_H / 2 - 8, Fonts.inter(Fonts.SEMIBOLD, 11.5f), c(MUTED));
            cx += 136;
        }
        if (r.kind == Kind.ADD) {
            // Neue Zeile anlegen: Textfeld, Zahl, Knopf
            u.drawIcon("plus", cx, y + ROW_H / 2 - 8, 16, c(lighten(a.c1())), 2.2f);
            double bw = 104, nw = 118, fx = cx + 28, fy = y + 6, fh = ROW_H - 12;
            double tw = x + w - 14 - bw - 10 - nw - 10 - fx;
            Font ff = Fonts.inter(Fonts.MEDIUM, 13.5f);
            if (full) {
                u.textField(r.fieldId, fx, fy, tw, fh, r.field, ff, null, 0, 12);
                u.textField(r.field2Id, fx + tw + 10, fy, nw, fh, r.field2, ff, r.unit, MUTED, 12);
                u.button("btn:" + r.id + ":0", x + w - 14 - bw, fy, bw, fh, r.addLabel == null ? "Add" : r.addLabel, Ui.Style.PRIMARY, null);
            }
            if (r.sub != null && !r.sub.isEmpty() && !full) u.text(r.sub, fx, y + ROW_H / 2 - 7, Fonts.inter(Fonts.REGULAR, 11.5f), c(MUTED));
            return;
        }
        double ctrlW = switch (r.kind) {
            case KEY -> 160;
            case SWATCHES -> swatchCount(r) * swatchStep(r, w);
            case SLIDER, CYCLE -> 300;
            case TOGGLE -> 42;
            case BUTTONS -> w - 40;
            default -> 200;
        };
        Font lf = Fonts.inter(Fonts.MEDIUM, 14);
        int lc = r.enabled ? TEXT : DIM;
        double labelMax = x + w - 14 - ctrlW - 50 - (r.jump && r.kind == Kind.KEY ? 36 : 0) - cx;
        if (r.kind != Kind.BUTTONS) {
            String label = u.fit(r.label, lf, Math.max(60, labelMax));
            double lw = labelWithQuery(u, label, m.query, cx, y + ROW_H / 2 - 9, lf, lc);
            if (r.sub != null && !r.sub.isEmpty()) {
                Font sf = Fonts.inter(Fonts.REGULAR, 11.5f);
                u.text(u.fit(r.sub, sf, Math.max(0, labelMax - lw - 10)), cx + lw + 10, y + ROW_H / 2 - 7, sf,
                        c(r.conflict ? 0xfca5a5 : r.enabled ? MUTED : DIM));
            }
        }
        double right = x + w - 14;
        double lockW = 0, delX = -1;
        if (r.deletable && full) {
            String id = "rowdel:" + r.id;
            float p = u.hp(id);
            double bx = right - ctrlW - 12 - 28;
            u.rr(bx, y + 9, 28, 28, 8, c(p > 0 ? BAD : 0xffffff, 0.03f + 0.10f * p));
            u.strokeRr(bx, y + 9, 28, 28, 8, c(p > 0 ? BAD : 0xffffff, 0.10f + 0.2f * p));
            u.drawIcon("trash", bx + 7, y + 16, 14, c(p > 0 ? BAD : DIM), 2f);
            delX = bx;
            lockW = 36;
        }
        if (r.lockable && full) {
            String id = "lock:" + r.id;
            float p = u.hp(id);
            double bx = right - ctrlW - 12 - 28;
            int lc2 = r.locked ? WARN : 0xffffff;
            u.rr(bx, y + 9, 28, 28, 8, c(lc2, r.locked ? 0.14f : 0.03f + 0.06f * p));
            u.strokeRr(bx, y + 9, 28, 28, 8, c(lc2, r.locked ? 0.45f : 0.10f));
            u.drawIcon(r.locked ? "lock" : "unlock", bx + 7, y + 16, 14, c(r.locked ? WARN : p > 0 ? TEXT : DIM), 2f);
            hit(u, id, bx, y + 9, 28, 28, 8, view);
            lockW = 36;
        }
        // Sprung zur nächsten Aktion mit derselben Taste
        if (r.kind == Kind.KEY && r.jump && full && !r.listening) {
            String id = "jump:" + r.id;
            float p = u.hp(id);
            double bx = right - ctrlW - 8 - 28;
            u.rr(bx, y + 9, 28, 28, 8, c(BAD, 0.08f + 0.10f * p));
            u.strokeRr(bx, y + 9, 28, 28, 8, c(BAD, 0.30f + 0.25f * p));
            u.drawIcon("jump", bx + 7, y + 16, 14, c(p > 0 ? 0xfecaca : 0xfca5a5), 2f);
            hit(u, id, bx, y + 9, 28, 28, 8, view);
            lockW = 32;
        }
        // Reset-Knopf
        if (r.changed && r.enabled && full && r.kind != Kind.LINK && r.kind != Kind.RADIO) {
            String id = "reset:" + r.id;
            float p = u.hp(id);
            double bx = right - ctrlW - 12 - 28 - lockW;
            u.rr(bx, y + 9, 28, 28, 8, c(0xffffff, 0.04f + 0.06f * p));
            u.strokeRr(bx, y + 9, 28, 28, 8, c(0xffffff, 0.10f));
            u.drawIcon("refresh", bx + 7, y + 16, 14, c(p > 0 ? TEXT : MUTED), 2f);
            hit(u, id, bx, y + 9, 28, 28, 8, view);
        }
        switch (r.kind) {
            case TOGGLE -> {
                if (full) {
                    u.toggle(rid, right - 42, y + 11, r.on);
                    if (!r.enabled) u.rr(right - 42, y + 11, 42, 24, 12, c(0x0b0f17, 0.5f));
                }
            }
            case SLIDER -> {
                double sx = right - 300, sw = 300 - 78;
                SLIDERS.put(r.id, new double[]{sx, sw});
                double ty = y + ROW_H / 2;
                double t = Math.max(0, Math.min(1, r.frac));
                u.rr(sx, ty - 3, sw, 6, 3, c(0xffffff, 0.09f));
                if (r.linked) u.rr(sx - 4, ty - 7, sw + 8, 14, 7, c(a.c1(), 0.18f));
                if (r.enabled) u.rr(sx, ty - 3, sw * t, 6, 3, Ui.lg(sx, 0, sx + sw, 0, a.c1(), a.c2()));
                else u.rr(sx, ty - 3, sw * t, 6, 3, c(0xffffff, 0.18f));
                float p = u.hp("sl:" + r.id);
                double kr = 8 + 1.5 * p;
                u.rr(sx + sw * t - kr, ty - kr, kr * 2, kr * 2, kr, c(r.enabled ? TEXT_BRIGHT : MUTED));
                Font vf = Fonts.inter(Fonts.SEMIBOLD, 13);
                u.textRight(u.fit(r.value, vf, 70), right, ty - 9, vf, c(r.enabled ? TEXT_BRIGHT : DIM));
                if (r.enabled) hit(u, "sl:" + r.id, sx - 10, y + 4, sw + 20, ROW_H - 8, 8, view);
            }
            case CYCLE -> {
                double bx = right - 300, bw = 300, by = y + 7, bh = 32;
                u.rr(bx, by, bw, bh, 9, c(0xffffff, 0.04f));
                u.strokeRr(bx, by, bw, bh, 9, c(0xffffff, 0.08f));
                Font vf = Fonts.inter(Fonts.SEMIBOLD, 13);
                String v = u.fit(r.value, vf, bw - 80);
                u.textMid(v, bx + bw / 2 - u.width(v, vf) / 2, by + bh / 2, vf, c(r.enabled ? TEXT_BRIGHT : DIM));
                float pp = r.enabled ? u.hp("prev:" + r.id) : 0, np = r.enabled ? u.hp("next:" + r.id) : 0;
                u.drawIcon("chevron-left", bx + 8, by + 7, 18, c(r.enabled ? Ui.mix(MUTED, TEXT_BRIGHT, pp) : DIM), 2.2f);
                u.drawIcon("chevron-right", bx + bw - 26, by + 7, 18, c(r.enabled ? Ui.mix(MUTED, TEXT_BRIGHT, np) : DIM), 2.2f);
                if (r.enabled) {
                    hit(u, "prev:" + r.id, bx, by, 40, bh, 9, view);
                    hit(u, "next:" + r.id, bx + 40, by, bw - 40, bh, 9, view);
                }
            }
            case LINK -> {
                double ix = right - 20;
                u.drawIcon(r.external ? "external" : "chevron-right", ix, y + ROW_H / 2 - 9, r.external ? 16 : 18, c(hov ? TEXT : MUTED), 2f);
                if (r.linkMeta != null) u.textRight(r.linkMeta, ix - 10, y + ROW_H / 2 - 8, Fonts.inter(Fonts.MEDIUM, 12.5f), c(MUTED));
            }
            case RADIO -> {
                double rx = right - 20, ry = y + ROW_H / 2 - 9;
                u.strokeRr(rx, ry, 18, 18, 9, c(r.on ? lighten(a.c1()) : 0xffffff, r.on ? 0.9f : 0.25f));
                if (r.on) u.rr(rx + 4.5, ry + 4.5, 9, 9, 4.5, c(lighten(a.c1())));
            }
            case VALUE -> u.textRight(r.value, right, y + ROW_H / 2 - 8, Fonts.inter(Fonts.SEMIBOLD, 13), c(r.enabled ? SOFT : DIM));
            case SWATCHES -> {
                double st = swatchStep(r, w), ss = st - 6, sy0 = y + (ROW_H - ss) / 2;
                if (r.id.equals("meep.vibe")) {
                    double vx0 = right - VIBES.length * st + 6;
                    for (int i = 0; i < VIBES.length; i++) if (full) vibeSwatch(u, "vibe:" + i, vx0 + i * st, sy0, ss, VIBES[i], i == r.selected);
                    break;
                }
                if (r.id.equals("meep.theme")) {
                    // nach Helligkeit: links dunkel, rechts hell (ids bleiben die Indizes aus der Config)
                    int[] order = Palette.order();
                    double tx0 = right - order.length * st + 6;
                    for (int k = 0; k < order.length; k++) {
                        int i = order[k];
                        if (full) themeSwatch(u, "theme:" + i, tx0 + k * st, sy0, ss, Palette.MODES[i], i == r.selected);
                    }
                    break;
                }
                double sx = right - Theme.ACCENTS.length * st + 6;
                for (int i = 0; i < Theme.ACCENTS.length; i++) {
                    if (full) u.swatch("accent:" + i, sx + i * st, sy0, ss, Theme.ACCENTS[i], i == r.selected);
                }
            }
            case KEY -> {
                double kx = right - 160, ky = y + 7, kh = 32;
                String kid = "key:" + r.id;
                float p = u.hp(kid);
                Font kf = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
                if (r.listening) {
                    u.rr(kx, ky, 160, kh, 9, c(a.c1(), 0.14f));
                    u.strokeRr(kx, ky, 160, kh, 9, c(lighten(a.c1()), 0.7f));
                    String t = "Press a key…";
                    u.textMid(t, kx + 12, ky + kh / 2, kf, c(lighten(a.c1())));
                }
                hit(u, kid, kx, ky, 160, kh, 9, view);
                if (r.listening && full) {
                    // „None“: Taste entfernen (auch per Backspace)
                    String nid = "unbind:" + r.id;
                    float np = u.hp(nid);
                    Font nf = Fonts.inter(Fonts.SEMIBOLD, 11.5f);
                    double nw = u.width("None", nf) + 18, nx = kx + 160 - 5 - nw;
                    u.rr(nx, ky + 5, nw, kh - 10, 7, c(0xffffff, 0.08f + 0.12f * np));
                    u.textMid("None", nx + 9, ky + kh / 2, nf, c(np > 0 ? TEXT_BRIGHT : SOFT));
                    hit(u, nid, nx, ky + 5, nw, kh - 10, 7, view);
                }
                if (!r.listening) {
                    boolean unbound = r.value == null || r.value.isEmpty();
                    int col = r.conflict ? BAD : 0xffffff;
                    u.rr(kx, ky, 160, kh, 9, c(col, r.conflict ? 0.12f : 0.05f + 0.05f * p));
                    u.strokeRr(kx, ky, 160, kh, 9, c(col, r.conflict ? 0.55f : 0.10f + 0.08f * p));
                    String t = unbound ? "Not bound" : u.fit(r.value, kf, 144);
                    u.textMid(t, kx + 80 - u.width(t, kf) / 2, ky + kh / 2, kf, c(r.conflict ? 0xfecaca : unbound ? DIM : TEXT_BRIGHT));
                    if (r.flash > 0) {
                        // Ziel eines Sprungs: Tasten-Chip leuchtet kurz auf
                        double g = 4 * r.flash;
                        u.rr(kx - g, ky - g, 160 + 2 * g, kh + 2 * g, 9 + g, c(0xffffff, 0.10f * r.flash));
                        u.rr(kx, ky, 160, kh, 9, c(0xffffff, 0.25f * r.flash));
                        u.strokeRr(kx, ky, 160, kh, 9, c(0xffffff, 0.9f * r.flash));
                    }
                    // Beim Drüberfahren: x zum Entfernen der Taste
                    String nid = "unbind:" + r.id;
                    float np = u.hp(nid);
                    if (!unbound && full && (p > 0 || np > 0)) {
                        float vis = Math.max(p, np);
                        double nx = kx + 160 - 4 - 24, ny = ky + 4;
                        u.withAlpha(vis, () -> {
                            u.rr(nx, ny, 24, 24, 7, c(np > 0 ? BAD : 0xffffff, np > 0 ? 0.22f : 0.08f));
                            u.drawIcon("close", nx + 6, ny + 6, 12, c(np > 0 ? 0xfecaca : MUTED), 2.2f);
                        });
                        hit(u, nid, nx, ny, 24, 24, 7, view);
                    }
                }
            }
            case BUTTONS -> {
                int n = r.buttons.length;
                double gap = 8, bw = (w - 16 - gap * (n - 1)) / n;
                for (int i = 0; i < n; i++) {
                    double bx = x + 8 + i * (bw + gap);
                    if (full) u.button("btn:" + r.id + ":" + i, bx, y + 5, bw, 36, r.buttons[i], Ui.Style.SECONDARY, null);
                }
            }
        }
        if ((r.kind == Kind.TOGGLE || r.kind == Kind.LINK || r.kind == Kind.RADIO || r.kind == Kind.VALUE) && r.enabled) {
            hit(u, rid, x, y, w, ROW_H, 10, view);
        }
        if (delX >= 0) hit(u, "rowdel:" + r.id, delX, y + 9, 28, 28, 8, view); // über der Zeile, sonst nicht klickbar
    }

    /** Vibes für die Auswahl: {Icon, Kreisfarbe, Iconfarbe}; wird vom Screen gesetzt. */
    public static String[][] VIBES = {};

    private static void vibeSwatch(Ui u, String id, double x, double y, double size, String[] v, boolean selected) {
        float p = u.hp(id);
        double grow = 2 * p;
        int bg = Integer.parseInt(v[1], 16), fg = Integer.parseInt(v[2], 16);
        if (selected) {
            u.g.setPaint(c(lighten(Theme.accent().c1()), 0.35f));
            u.g.fill(new java.awt.geom.Ellipse2D.Double(x - 5, y - 5, size + 10, size + 10));
        }
        Palette.raw(() -> {
            u.g.setPaint(c(bg));
            u.g.fill(new java.awt.geom.Ellipse2D.Double(x - grow, y - grow, size + grow * 2, size + grow * 2));
            u.g.setStroke(new java.awt.BasicStroke(1.2f));
            u.g.setPaint(c(0xffffff, 0.12f + 0.15f * p));
            u.g.draw(new java.awt.geom.Ellipse2D.Double(x - grow + 0.6, y - grow + 0.6, size + grow * 2 - 1.2, size + grow * 2 - 1.2));
            u.drawIcon(v[0], x + size / 2 - 8, y + size / 2 - 8, 16, c(fg), 2f);
        });
        if (selected) {
            u.g.setStroke(new java.awt.BasicStroke(2f));
            u.g.setPaint(c(TEXT_BRIGHT));
            u.g.draw(new java.awt.geom.Ellipse2D.Double(x - 1, y - 1, size + 2, size + 2));
        }
        u.hit(id, x - 4, y - 4, size + 8, size + 8, size / 2 + 4);
    }

    /** Runder Knopf für ein Farbschema: Grundfläche mit Akzent-Punkt, immer in seinen echten Farben. */
    private static void themeSwatch(Ui u, String id, double x, double y, double size, Palette.Mode md, boolean selected) {
        float p = u.hp(id);
        double grow = 2 * p;
        Palette.raw(() -> {
            if (selected) {
                u.g.setPaint(c(lighten(Theme.accent().c1()), 0.35f));
                u.g.fill(new java.awt.geom.Ellipse2D.Double(x - 5, y - 5, size + 10, size + 10));
            }
            u.g.setPaint(c(md.swatch()));
            u.g.fill(new java.awt.geom.Ellipse2D.Double(x - grow, y - grow, size + grow * 2, size + grow * 2));
            u.g.setStroke(new java.awt.BasicStroke(1.2f));
            u.g.setPaint(c(md.light() ? 0x000000 : 0xffffff, 0.18f));
            u.g.draw(new java.awt.geom.Ellipse2D.Double(x - grow + 0.6, y - grow + 0.6, size + grow * 2 - 1.2, size + grow * 2 - 1.2));
            u.g.setPaint(c(md.swatchText()));
            u.g.fill(new java.awt.geom.Ellipse2D.Double(x + size / 2 - 5, y + size / 2 - 5, 10, 10));
            if (selected) {
                u.g.setStroke(new java.awt.BasicStroke(2f));
                u.g.setPaint(c(0xf0f6fc));
                u.g.draw(new java.awt.geom.Ellipse2D.Double(x - 1, y - 1, size + 2, size + 2));
            }
        });
        u.hit(id, x - 4, y - 4, size + 8, size + 8, size / 2 + 4);
    }

    private static void textRow(Ui u, Row r, double x, double y, double w, boolean last, Font f) {
        double ty = y + 11;
        for (String l : r.lines) {
            u.text(l, x + 31, ty, f, c(r.dim ? MUTED : SOFT));
            ty += 19;
        }
        if (!last) u.rr(x + 12, y + r.height() - 1, w - 24, 1, 0, c(0xffffff, 0.05f));
    }

    /** Beschriftung mit hervorgehobenem Suchbegriff. Liefert die Breite. */
    private static double labelWithQuery(Ui u, String label, String q, double x, double y, Font f, int col) {
        int i = q.isEmpty() ? -1 : label.toLowerCase(Locale.ROOT).indexOf(q.toLowerCase(Locale.ROOT));
        if (i < 0) return u.text(label, x, y, f, c(col));
        String a = label.substring(0, i), b = label.substring(i, Math.min(label.length(), i + q.length())), d = label.substring(Math.min(label.length(), i + q.length()));
        double aw = u.text(a, x, y, f, c(col));
        double bw = u.width(b, f);
        u.rr(x + aw - 1, y - 1, bw + 2, 20, 4, c(0x67e8f9, 0.22f));
        u.text(b, x + aw, y, f, c(0xa5f3fc));
        double dw = u.text(d, x + aw + bw, y, f, c(col));
        return aw + bw + dw;
    }

    /** Tastenhinweise rechtsbündig bis right, vertikal zentriert auf cy: [Esc] Back   [Ctrl]+[F] Search. Liefert die Breite. */
    public static double keyHints(Ui u, double right, double cy, String[][] keys, String[] labels) {
        Font kf = Fonts.inter(Fonts.SEMIBOLD, 11), lf = Fonts.inter(Fonts.MEDIUM, 12);
        double total = 0;
        double[] widths = new double[keys.length];
        for (int i = 0; i < keys.length; i++) {
            double w = 0;
            for (int k = 0; k < keys[i].length; k++) {
                w += Math.max(24, u.width(keys[i][k], kf) + 14);
                if (k > 0) w += 14;
            }
            w += 8 + u.width(labels[i], lf);
            widths[i] = w;
            total += w + (i > 0 ? 22 : 0);
        }
        double x = right - total;
        for (int i = 0; i < keys.length; i++) {
            for (int k = 0; k < keys[i].length; k++) {
                if (k > 0) {
                    u.textMid("+", x + 3, cy, kf, c(DIM));
                    x += 14;
                }
                double kw = Math.max(24, u.width(keys[i][k], kf) + 14);
                u.rr(x, cy - 11, kw, 22, 6, c(0xffffff, 0.06f));
                u.strokeRr(x, cy - 11, kw, 22, 6, c(0xffffff, 0.16f));
                u.rr(x + 1, cy + 9, kw - 2, 1.5, 1, c(0xffffff, 0.10f));
                u.textMid(keys[i][k], x + kw / 2 - u.width(keys[i][k], kf) / 2, cy, kf, c(SOFT));
                x += kw;
            }
            x += 8;
            x += u.textMid(labels[i], x, cy, lf, c(MUTED));
            x += 22;
        }
        return total;
    }

    public static void info(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh, x = SIDEBAR + 36;
        Font tf = Fonts.inter(Fonts.REGULAR, 12.5f);
        // Breite für den Text: links vom Tastenhinweis
        double hintsW = 220;
        List<String> lines = DisconnectedView.wrap(u, m.infoText == null ? "" : m.infoText, tf, vw - 36 - hintsW - 30 - x, 4);
        double h = Math.max(INFO_H, 40 + lines.size() * 18);
        double y = vh - h;
        u.rr(SIDEBAR, y, vw - SIDEBAR, h, 0, c(0x0a0d13, 0.96f));
        u.rr(SIDEBAR, y, vw - SIDEBAR, 1, 0, c(0xffffff, 0.07f));
        keyHints(u, vw - 36, vh - INFO_H / 2, new String[][]{{"Esc"}, {"Ctrl", "F"}}, new String[]{"Back", "Search"});
        // Zeile 1: Name (+ Performance), darunter die Erklärung
        double tw = u.text(m.infoTitle, x, y + 9, Fonts.inter(Fonts.SEMIBOLD, 13), c(TEXT_BRIGHT));
        if (m.infoImpact != null) {
            Font cf = Fonts.inter(Fonts.BOLD, 10.5f);
            double tx = x + tw + 12, cw = u.width(m.infoImpact, cf) + 24;
            u.rr(tx, y + 8, cw, 19, 9.5, c(m.infoImpactColor, 0.14f));
            u.strokeRr(tx, y + 8, cw, 19, 9.5, c(m.infoImpactColor, 0.4f));
            u.rr(tx + 8, y + 14.5, 6, 6, 3, c(m.infoImpactColor));
            u.textMid(m.infoImpact, tx + 18, y + 17.5, cf, c(m.infoImpactColor));
        }
        double ly = y + 31;
        for (String l : lines) {
            u.text(l, x, ly, tf, c(MUTED));
            ly += 18;
        }
    }
}
