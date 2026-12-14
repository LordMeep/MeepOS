package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import de.lordmeep.meep.console.ConsoleEngine;

/**
 * Settings › Console: Guide (alles, was die Konsole kann), Variables (Werte direkt in der Liste ändern) und Macros
 * (aufklappen, Code ansehen und bearbeiten, starten, löschen). Links die normale Settings-Leiste mit „Console“ aktiv.
 * <p>
 * Aktionen: back, tab:&lt;settings-tab&gt;, ct:guide|vars|macros, f:search (Settings-Suche), f:hsearch,
 * g:sec:i, g:try:&lt;text&gt;, g:copy:&lt;text&gt;, v:filter:all|global|here, v:edit:i, v:copy:i, v:del:i, v:save, v:cancel,
 * v:new, v:newsave, v:newcancel, m:new, m:toggle:i, m:run:i, m:edit:i, m:del:i, m:save, m:cancel.
 */
public final class ConsoleHubView {

    public static final double SIDEBAR = SettingsListView.SIDEBAR;
    /** Oberkante des scrollbaren Bereichs (je Tab), für die Mausrad-Prüfung im Screen. */
    public static double viewTop = 162;

    private ConsoleHubView() {
    }

    public static final class Model {
        public SettingsListView.Model side;
        public String tab = "guide";
        public TextField search;
        public String query = "";
        public double scroll, maxScroll;
        // Guide
        public double[] sectionY = new double[0];
        // Variables
        public List<ConsoleEngine.VarRow> vars = new ArrayList<>();
        public String hereScope, hereName;
        public String filter = "all";
        public int editVar = -1;
        public TextField varField;
        public ConsoleEngine.Preview preview;
        public int confirmVar = -1;
        public boolean newVar;
        public TextField newName, newValue;
        public ConsoleEngine.Preview newPreview;
        public String newError;
        // Macros
        public List<String> macroNames = new ArrayList<>();
        public Map<String, List<String>> macroCode = new java.util.HashMap<>();
        public Map<String, String> macroState = new java.util.HashMap<>();
        public Set<String> expanded = new java.util.HashSet<>();
        /** Wird bearbeitet: Name des Makros, "" = neues Makro, null = keins. */
        public String editing;
        public TextField nameField, codeField;
        public String macroError, liveError;
        public int confirmMacro = -1;
    }

    private static final int C_KW = 0xc4b5fd, C_STR = 0x86efac, C_NUM = 0xfbbf24, C_COM = 0x6e7681, C_FN = 0x67e8f9, RED = 0xff7b72, GREEN = 0x86efac;
    private static final List<String> KW = List.of("if", "elif", "else", "for", "in", "while", "when", "and", "or", "not", "break", "continue", "pass",
            "True", "False", "None", "macro");

    public static void draw(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.8f));
        SettingsListView.sidebar(u, m.side);

        double x = SIDEBAR + 36, w = vw - SIDEBAR - 72, top = 30, bottom = vh - SettingsListView.INFO_H;
        u.text("Console", x, top, Fonts.display(28), c(TEXT_BRIGHT));
        String sub = switch (m.tab) {
            case "vars" -> "All saved variables and their values. Click a value to change it.";
            case "macros" -> "Saved scripts you start by name. Click one to see or edit its code.";
            default -> "Everything you can type into the console, with examples";
        };
        u.text(sub, x, top + 40, Fonts.inter(Fonts.REGULAR, 13), c(MUTED));

        // Reiter + Suche + Knopf
        double sy = 106;
        segments(u, m, x, sy);
        double right = x + w;
        if (!m.tab.equals("guide")) {
            boolean vars = m.tab.equals("vars");
            String bid = vars ? "v:new" : "m:new";
            u.button(bid, right - 150, sy + 2, 150, 36, vars ? "New variable" : "New macro", Ui.Style.PRIMARY, "plus");
            right -= 150 + 10;
        }
        double sw = m.tab.equals("guide") ? 300 : 220;
        m.search.placeholder = switch (m.tab) {
            case "vars" -> "Search variables";
            case "macros" -> "Search macros";
            default -> "Search commands, getters, functions";
        };
        u.textField("f:hsearch", right - sw, sy + 2, sw, 36, m.search, Fonts.inter(Fonts.MEDIUM, 13), null, 0, 34);
        u.drawIcon("search", right - sw + 12, sy + 12, 15, c(MUTED), 2f);

        double vt = sy + 40 + 16;
        if (m.tab.equals("vars")) {
            filters(u, m, x, vt);
            vt += 30 + 10;
        }
        viewTop = vt;
        double viewH = bottom - vt - 12;

        if (m.tab.equals("guide")) {
            toc(u, m, x, vt);
            double cx = x + 208, cw = w - 208;
            scrolled(u, m, cx, cw, vt, viewH, () -> guide(u, m, cx, 0, cw, null, false), (y0, view) -> guide(u, m, cx, y0, cw, view, true));
        } else if (m.tab.equals("vars")) {
            scrolled(u, m, x, w, vt, viewH, () -> vars(u, m, x, 0, w, null, false), (y0, view) -> vars(u, m, x, y0, w, view, true));
        } else {
            scrolled(u, m, x, w, vt, viewH, () -> macros(u, m, x, 0, w, null, false), (y0, view) -> macros(u, m, x, y0, w, view, true));
        }

        SettingsListView.info(u, m.side);
    }

    private interface Measure {
        double h();
    }

    private interface Paint {
        double paint(double y0, Rectangle2D view);
    }

    private static void scrolled(Ui u, Model m, double x, double w, double vt, double viewH, Measure measure, Paint paint) {
        double contentH = measure.h();
        m.maxScroll = Math.max(0, contentH - viewH);
        m.scroll = Math.max(0, Math.min(m.maxScroll, u.scrollFor("hub", m.scroll)));
        Rectangle2D view = new Rectangle2D.Double(x - 12, vt, w + 24, viewH);
        Shape old = u.g.getClip();
        u.g.clip(view);
        paint.paint(vt - m.scroll, view);
        u.g.setClip(old);
        u.scrollbar("hub", x + w + 14, vt, viewH, contentH, m.scroll, m.maxScroll, 4, false);
    }

    // ------------------------------------------------------------------ Reiter

    private static void segments(Ui u, Model m, double x, double y) {
        Theme.Accent a = Theme.accent();
        String[][] tabs = {{"guide", "book", "Guide", ""}, {"vars", "braces", "Variables", count(m.vars.size())},
                {"macros", "macros", "Macros", count(m.macroNames.size())}};
        Font lf = Fonts.inter(Fonts.SEMIBOLD, 13), cf = Fonts.inter(Fonts.SEMIBOLD, 11);
        double[] ws = new double[tabs.length];
        double total = 8;
        for (int i = 0; i < tabs.length; i++) {
            ws[i] = 14 + 15 + 8 + u.width(tabs[i][2], lf) + (tabs[i][3].isEmpty() ? 0 : 7 + u.width(tabs[i][3], cf)) + 14;
            total += ws[i] + (i > 0 ? 4 : 0);
        }
        u.rr(x, y, total, 40, 12, c(0xffffff, 0.04f));
        u.strokeRr(x, y, total, 40, 12, c(0xffffff, 0.08f));
        double tx = x + 4;
        for (int i = 0; i < tabs.length; i++) {
            String id = "ct:" + tabs[i][0];
            boolean on = tabs[i][0].equals(m.tab);
            float p = u.hp(id);
            if (on) {
                u.rr(tx, y + 4, ws[i], 32, 9, Ui.lg(tx, y, tx + ws[i], y + 32, Ui.alpha(a.c1(), 0.20f), Ui.alpha(a.c2(), 0.18f)));
                u.strokeRr(tx, y + 4, ws[i], 32, 9, c(lighten(a.c1()), 0.35f));
            } else if (p > 0) u.rr(tx, y + 4, ws[i], 32, 9, c(0xffffff, 0.05f * p));
            u.drawIcon(tabs[i][1], tx + 14, y + 12.5, 15, c(on ? lighten(a.c1()) : MUTED), 2f);
            double lx = tx + 14 + 15 + 8;
            lx += u.textMid(tabs[i][2], lx, y + 20, lf, c(on ? TEXT_BRIGHT : Ui.mix(MUTED, TEXT, p)));
            if (!tabs[i][3].isEmpty()) u.textMid(tabs[i][3], lx + 7, y + 20, cf, c(DIM));
            u.hit(id, tx, y + 4, ws[i], 32, 9);
            tx += ws[i] + 4;
        }
    }

    private static String count(int n) {
        return n == 0 ? "" : Integer.toString(n);
    }

    private static boolean matches(Model m, String... parts) {
        if (m.query.isEmpty()) return true;
        for (String p : parts) if (p != null && p.toLowerCase(Locale.ROOT).contains(m.query)) return true;
        return false;
    }

    private static void hitIn(Ui u, String id, double x, double y, double w, double h, double r, Rectangle2D view) {
        Rectangle2D rect = new Rectangle2D.Double(x, y, w, h).createIntersection(view);
        if (rect.getWidth() > 0 && rect.getHeight() > 0) u.hit(id, rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight(), r);
    }

    private static boolean visible(double y, double h, Rectangle2D view) {
        return view != null && y + h > view.getMinY() && y < view.getMaxY();
    }

    private static void card(Ui u, double x, double y, double w, double h) {
        u.rr(x, y, w, h, 14, c(0x121822, 0.82f));
        u.strokeRr(x, y, w, h, 14, c(0xffffff, 0.07f));
    }

    private static void caption(Ui u, String s, double x, double y) {
        u.text(s, x, y, Fonts.inter(Fonts.BOLD, 10.5f), c(DIM));
    }

    // ------------------------------------------------------------------ Guide

    private static void toc(Ui u, Model m, double x, double y) {
        caption(u, "ON THIS PAGE", x + 12, y + 4);
        double ty = y + 22;
        List<ConsoleGuide.Section> secs = ConsoleGuide.sections();
        int active = 0;
        for (int i = 0; i < m.sectionY.length; i++) if (m.sectionY[i] <= m.scroll + 12) active = i;
        for (int i = 0; i < secs.size(); i++) {
            String id = "g:sec:" + i;
            boolean on = m.query.isEmpty() && i == active;
            float p = u.hp(id);
            if (on || p > 0) u.rr(x, ty, 190, 32, 9, c(0xffffff, on ? 0.07f : 0.04f * p));
            u.textMid(secs.get(i).title(), x + 12, ty + 16, Fonts.inter(Fonts.SEMIBOLD, 13), c(on ? TEXT_BRIGHT : Ui.mix(MUTED, TEXT, p)));
            u.hit(id, x, ty, 190, 32, 9);
            ty += 34;
        }
        ty += 12;
        Font hf = Fonts.inter(Fonts.REGULAR, 12);
        List<String> hl = DisconnectedView.wrap(u, "Click Try to put an example into the console.", hf, 190 - 24, 3);
        double hh = 24 + hl.size() * 18;
        card(u, x, ty, 190, hh);
        for (int i = 0; i < hl.size(); i++) u.text(hl.get(i), x + 12, ty + 12 + i * 18, hf, c(MUTED));
    }

    private static double guide(Ui u, Model m, double x, double y, double w, Rectangle2D view, boolean paint) {
        double start = y;
        Font nf = Fonts.mono(true, 13.5f), af = Fonts.mono(false, 12.5f), df = Fonts.inter(Fonts.REGULAR, 12.5f), ef = Fonts.mono(false, 12.5f);
        List<ConsoleGuide.Section> secs = ConsoleGuide.sections();
        double[] secY = new double[secs.size()];
        boolean any = false;
        for (int si = 0; si < secs.size(); si++) {
            ConsoleGuide.Section s = secs.get(si);
            secY[si] = y - start;
            List<ConsoleGuide.Entry> es = new ArrayList<>();
            for (ConsoleGuide.Entry e : s.entries()) if (matches(m, e.name(), e.args(), e.desc(), e.example(), s.title())) es.add(e);
            if (es.isEmpty()) continue;
            any = true;
            // Kopf: Titel + Einleitung
            List<String> il = m.query.isEmpty() && s.intro() != null ? DisconnectedView.wrap(u, s.intro(), df, w - 36, 6) : List.of();
            double hh = 16 + 24 + (il.isEmpty() ? 0 : 5 + il.size() * 19) + 14;
            if (paint && visible(y, hh, view)) {
                card(u, x, y, w, hh);
                u.text(s.title(), x + 18, y + 16, Fonts.display(19), c(TEXT_BRIGHT));
                for (int i = 0; i < il.size(); i++) u.text(il.get(i), x + 18, y + 45 + i * 19, df, c(MUTED));
            }
            y += hh + 10;
            // Einträge
            double ew = w - 28, boxW = ew - 64 - 8 - 30 - 8;
            double[] hs = new double[es.size()];
            List<List<String>> descs = new ArrayList<>();
            double gh = 4;
            for (int i = 0; i < es.size(); i++) {
                ConsoleGuide.Entry e = es.get(i);
                List<String> dl = DisconnectedView.wrap(u, e.desc(), df, ew, 8);
                descs.add(dl);
                int exLines = e.example().isEmpty() ? 0 : e.example().split("\n").length;
                hs[i] = 12 + 20 + 4 + dl.size() * 19 + (exLines == 0 ? 0 : 8 + exLines * 20 + 12) + 12;
                gh += hs[i];
            }
            if (paint && visible(y, gh, view)) card(u, x, y, w, gh);
            double ry = y + 2;
            for (int i = 0; i < es.size(); i++) {
                ConsoleGuide.Entry e = es.get(i);
                double h = hs[i];
                if (paint && visible(ry, h, view)) {
                    if (i > 0) u.rr(x + 14, ry, w - 28, 1, 0, c(0xffffff, 0.05f));
                    double nw = u.text(e.name(), x + 14, ry + 12, nf, c(TEXT_BRIGHT));
                    if (!e.args().isEmpty()) u.text(u.fit(e.args(), af, ew - nw - 10), x + 14 + nw + 10, ry + 13, af, c(MUTED));
                    List<String> dl = descs.get(i);
                    for (int k = 0; k < dl.size(); k++) u.text(dl.get(k), x + 14, ry + 36 + k * 19, df, c(0xa8b3bf));
                    if (!e.example().isEmpty()) {
                        String[] el = e.example().split("\n");
                        double by = ry + 36 + dl.size() * 19 + 8, bh = el.length * 20 + 12;
                        u.rr(x + 14, by, boxW, bh, 8, c(0x000000, 0.3f));
                        u.strokeRr(x + 14, by, boxW, bh, 8, c(0xffffff, 0.06f));
                        for (int k = 0; k < el.length; k++) code(u, el[k], x + 24, by + 6 + k * 20, ef, boxW - 20);
                        double bx = x + 14 + boxW + 8;
                        String tid = "g:try:" + e.example();
                        float tp = u.hp(tid);
                        u.rr(bx, by, 64, 30, 9, c(0xffffff, 0.05f + 0.05f * tp));
                        u.strokeRr(bx, by, 64, 30, 9, c(tp > 0 ? lighten(Theme.accent().c1()) : 0xffffff, tp > 0 ? 0.4f : 0.1f));
                        Icons.play(u.g, bx + 12, by + 9, 12, c(lighten(Theme.accent().c1())));
                        u.textMid("Try", bx + 30, by + 15, Fonts.inter(Fonts.SEMIBOLD, 12), c(TEXT));
                        hitIn(u, tid, bx, by, 64, 30, 9, view);
                        String cid = "g:copy:" + e.example();
                        float cp = u.hp(cid);
                        u.rr(bx + 72, by, 30, 30, 9, c(0xffffff, 0.04f + 0.06f * cp));
                        u.strokeRr(bx + 72, by, 30, 30, 9, c(0xffffff, 0.09f));
                        u.drawIcon("copy", bx + 80, by + 8, 14, c(cp > 0 ? TEXT_BRIGHT : MUTED), 2f);
                        hitIn(u, cid, bx + 72, by, 30, 30, 9, view);
                    }
                }
                ry += h;
            }
            y += gh + 18;
        }
        m.sectionY = secY;
        if (!any) {
            if (paint) u.text("Nothing matches \"" + m.query + "\".", x + 4, y + 8, Fonts.inter(Fonts.REGULAR, 13.5f), c(MUTED));
            y += 40;
        }
        return y - start + 8;
    }

    /** Eine Zeile Code mit einfacher Färbung (Schlüsselwörter, Texte, Zahlen, Kommentare, Funktionen). */
    static void code(Ui u, String line, double x, double y, Font f, double maxW) {
        int i = 0, n = line.length();
        double cx = x;
        while (i < n && cx - x < maxW) {
            char ch = line.charAt(i);
            int j = i + 1, col = TEXT;
            if (ch == '#') {
                j = n;
                col = C_COM;
            } else if (ch == '"' || ch == '\'') {
                while (j < n && line.charAt(j) != ch) j++;
                j = Math.min(n, j + 1);
                col = C_STR;
            } else if (Character.isDigit(ch)) {
                while (j < n && (Character.isDigit(line.charAt(j)) || line.charAt(j) == '.')) j++;
                col = C_NUM;
            } else if (Character.isLetter(ch) || ch == '_') {
                while (j < n && (Character.isLetterOrDigit(line.charAt(j)) || line.charAt(j) == '_')) j++;
                String word = line.substring(i, j);
                col = KW.contains(word) ? C_KW : j < n && line.charAt(j) == '(' ? C_FN : TEXT;
            }
            String part = line.substring(i, j);
            u.text(part, cx, y, f, c(col));
            cx += u.width(part, f);
            i = j;
        }
    }

    // ------------------------------------------------------------------ Variables

    private static boolean inFilter(Model m, ConsoleEngine.VarRow r) {
        return switch (m.filter) {
            case "global" -> r.scopeKey() == null;
            case "here" -> r.scopeKey() != null && r.scopeKey().equals(m.hereScope);
            default -> true;
        };
    }

    private static void filters(Ui u, Model m, double x, double y) {
        int all = m.vars.size(), glob = 0, here = 0;
        for (ConsoleEngine.VarRow r : m.vars) {
            if (r.scopeKey() == null) glob++;
            else if (r.scopeKey().equals(m.hereScope)) here++;
        }
        List<String[]> fs = new ArrayList<>();
        fs.add(new String[]{"all", "All " + all});
        fs.add(new String[]{"global", "Global " + glob});
        if (m.hereScope != null) fs.add(new String[]{"here", "This world " + here});
        Font f = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
        double fx = x;
        for (String[] fl : fs) {
            String id = "v:filter:" + fl[0];
            boolean on = fl[0].equals(m.filter);
            float p = u.hp(id);
            double fw = u.width(fl[1], f) + 24;
            if (on) u.rr(fx, y, fw, 30, 8, c(0xffffff, 0.08f));
            else {
                u.rr(fx, y, fw, 30, 8, c(0xffffff, 0.03f * p));
                u.strokeRr(fx, y, fw, 30, 8, c(0xffffff, 0.08f));
            }
            u.textMid(fl[1], fx + 12, y + 15, f, c(on ? TEXT_BRIGHT : Ui.mix(MUTED, TEXT, p)));
            u.hit(id, fx, y, fw, 30, 8);
            fx += fw + 8;
        }
    }

    // Spalten: Name | Wert | Typ | Wo | Knöpfe
    private static double[] cols(double x, double w) {
        double name = 200, type = 96, where = 150, acts = 76, gap = 12, pad = 14;
        double nx = x + pad, vx = nx + name + gap;
        double ax = x + w - pad - acts, wx = ax - gap - where, tx = wx - gap - type;
        return new double[]{nx, vx, tx - gap - vx, tx, wx, ax};
    }

    private static double vars(Ui u, Model m, double x, double y, double w, Rectangle2D view, boolean paint) {
        double start = y;
        List<Integer> rows = new ArrayList<>();
        for (int i = 0; i < m.vars.size(); i++) {
            ConsoleEngine.VarRow r = m.vars.get(i);
            if (i == m.editVar || (inFilter(m, r) && matches(m, r.name(), r.value(), r.type(), r.scopeName()))) rows.add(i);
        }
        if (m.vars.isEmpty() && !m.newVar) {
            if (paint) {
                u.text("No variables yet.", x + 4, y + 8, Fonts.inter(Fonts.SEMIBOLD, 15), c(TEXT));
                u.text("Click New variable, or type  stacks = 27 * 64  in the console.  _home = here  only exists in this world.", x + 4, y + 34,
                        Fonts.inter(Fonts.REGULAR, 13), c(MUTED));
            }
            return 80;
        }
        double[] cl = cols(x, w);
        double head = 34, h = head + (m.newVar ? newRowH(m) : 0);
        for (int i : rows) h += rowH(m, i);
        if (rows.isEmpty() && !m.newVar) h += 52;
        if (paint) {
            card(u, x, y, w, h);
            Font hf = Fonts.inter(Fonts.BOLD, 10.5f);
            u.textMid("NAME", cl[0], y + 17, hf, c(DIM));
            u.textMid("VALUE", cl[1], y + 17, hf, c(DIM));
            u.textMid("TYPE", cl[3], y + 17, hf, c(DIM));
            u.textMid("WHERE", cl[4], y + 17, hf, c(DIM));
            u.rr(x, y + head - 1, w, 1, 0, c(0xffffff, 0.07f));
        }
        double ry = y + head;
        if (m.newVar) {
            if (paint) newRow(u, m, x, ry, w, cl, view);
            ry += newRowH(m);
        }
        if (rows.isEmpty() && !m.newVar && paint)
            u.textMid("No variable matches.", cl[0], ry + 26, Fonts.inter(Fonts.REGULAR, 13), c(MUTED));
        for (int i : rows) {
            double rh = rowH(m, i);
            if (paint && visible(ry, rh, view)) varRow(u, m, i, x, ry, w, rh, cl, view);
            ry += rh;
        }
        return ry - start + (rows.isEmpty() && !m.newVar ? 52 : 0) + 16;
    }

    private static double rowH(Model m, int i) {
        return i == m.editVar ? 34 + 16 + 26 : 44;
    }

    private static double newRowH(Model m) {
        return 34 + 16 + 26;
    }

    private static void scopeChip(Ui u, ConsoleEngine.VarRow r, double x, double cy, double maxW) {
        boolean glob = r.scopeKey() == null;
        String label = glob ? "Global" : r.scopeName() == null ? r.scopeKey() : r.scopeName();
        scopeChip(u, glob, label, x, cy, maxW);
    }

    private static void scopeChip(Ui u, boolean glob, String label, double x, double cy, double maxW) {
        int col = glob ? 0xc4b5fd : 0x67e8f9;
        Font f = Fonts.inter(Fonts.SEMIBOLD, 11.5f);
        label = u.fit(label, f, maxW - 36);
        double cw = u.width(label, f) + 34;
        u.rr(x, cy - 12, cw, 24, 7, c(col, 0.13f));
        u.drawIcon(glob ? "globe" : "pin", x + 8, cy - 6, 12, c(col), 2f);
        u.textMid(label, x + 25, cy, f, c(col));
    }

    private static void varRow(Ui u, Model m, int i, double x, double y, double w, double h, double[] cl, Rectangle2D view) {
        ConsoleEngine.VarRow r = m.vars.get(i);
        Theme.Accent a = Theme.accent();
        Font nf = Fonts.mono(true, 13), vf = Fonts.mono(false, 13), tf = Fonts.inter(Fonts.REGULAR, 12);
        u.rr(x + 1, y + h - 1, w - 2, 1, 0, c(0xffffff, 0.05f));
        boolean editing = i == m.editVar;
        String rowId = "v:edit:" + i;
        float hp = Math.max(u.hp(rowId), Math.max(u.hp("v:copy:" + i), u.hp("v:del:" + i)));
        if (editing) {
            u.rr(x + 1, y, w - 2, h - 1, 0, Ui.lg(x, y, x + w, y + h, Ui.alpha(a.c1(), 0.07f), Ui.alpha(a.c2(), 0.06f)));
            u.rr(x + 1, y, 3, h - 1, 0, c(lighten(a.c1())));
        } else if (hp > 0) u.rr(x + 1, y, w - 2, h - 1, 0, c(0xffffff, 0.035f * hp));
        double cy = editing ? y + 8 + 17 : y + h / 2;
        u.textMid(u.fit(r.name(), nf, cl[1] - cl[0] - 12), cl[0], cy, nf, c(TEXT_BRIGHT));
        u.textMid(u.fit(r.type(), tf, 96), cl[3], cy, tf, c(MUTED));
        scopeChip(u, r, cl[4], cy, 150);
        if (editing) {
            ConsoleEngine.Preview pv = m.preview;
            boolean bad = pv != null && !pv.ok();
            u.textField("f:var", cl[1], y + 8, cl[2], 34, m.varField, vf, null, 0, 10);
            if (bad) u.strokeRr(cl[1], y + 8, cl[2], 34, 12, c(0xf87171, 0.75f));
            double py = y + 8 + 34 + 6;
            Font pf = Fonts.inter(Fonts.REGULAR, 11.5f);
            if (pv != null) {
                int col = pv.ok() ? GREEN : 0xfca5a5;
                u.drawIcon(pv.ok() ? "check" : "close", cl[1], py + 1, 13, c(col), 2.4f);
                String t = pv.ok() ? "Valid: " + pv.text() : "Not valid yet: " + pv.text() + "  The old value stays.";
                u.text(u.fit(t, pf, cl[2] - 150), cl[1] + 19, py, pf, c(col));
            }
            u.textRight("Enter save · Esc cancel", cl[1] + cl[2], py, pf, c(DIM));
            iconBtn(u, "v:save", cl[5] + 76 - 64, y + 11, "check", true, view);
            iconBtn(u, "v:cancel", cl[5] + 76 - 30, y + 11, "close", false, view);
            return;
        }
        boolean confirm = m.confirmVar == i;
        if (confirm) u.textMid("Click the bin again to delete " + r.name(), cl[1], cy, Fonts.inter(Fonts.MEDIUM, 12.5f), c(RED));
        else {
            u.textMid(u.fit(r.value(), vf, cl[2] - 20), cl[1], cy, vf, c(SOFT));
            if (hp > 0.05f) u.drawIcon("edit", cl[1] + cl[2] - 16, cy - 7, 14, c(MUTED, hp), 2f);
        }
        hitIn(u, rowId, cl[1] - 6, y + 4, cl[2] + 12, h - 8, 8, view);
        if (hp > 0.02f || confirm) {
            float al = confirm ? 1f : hp;
            u.withAlpha(al, () -> {
                iconBtn(u, "v:copy:" + i, cl[5] + 76 - 62, y + h / 2 - 14, "copy", false, view);
                iconBtn(u, "v:del:" + i, cl[5] + 76 - 28, y + h / 2 - 14, "trash", confirm, view);
            });
        } else {
            // Knöpfe auch unsichtbar anklickbar halten, damit das Hovern sie einblendet
            hitIn(u, "v:copy:" + i, cl[5] + 76 - 62, y + h / 2 - 14, 28, 28, 8, view);
            hitIn(u, "v:del:" + i, cl[5] + 76 - 28, y + h / 2 - 14, 28, 28, 8, view);
        }
    }

    private static void iconBtn(Ui u, String id, double x, double y, String icon, boolean strong, Rectangle2D view) {
        float p = u.hp(id);
        boolean del = id.startsWith("v:del") || id.startsWith("m:del");
        boolean save = id.equals("v:save") || id.equals("v:newsave");
        int tint = del ? RED : lighten(Theme.accent().c1());
        if (strong) {
            u.rr(x, y, 28, 28, 8, c(tint, 0.18f + 0.08f * p));
            u.strokeRr(x, y, 28, 28, 8, c(tint, 0.45f));
        } else {
            u.rr(x, y, 28, 28, 8, c(0xffffff, 0.04f + 0.06f * p));
            u.strokeRr(x, y, 28, 28, 8, c(0xffffff, 0.09f));
        }
        int col = strong || save ? tint : del && p > 0 ? RED : p > 0 ? TEXT_BRIGHT : MUTED;
        u.drawIcon(icon, x + 7, y + 7, 14, c(col), icon.equals("check") ? 2.4f : 2f);
        hitIn(u, id, x, y, 28, 28, 8, view);
    }

    private static void newRow(Ui u, Model m, double x, double y, double w, double[] cl, Rectangle2D view) {
        Theme.Accent a = Theme.accent();
        double h = newRowH(m);
        u.rr(x + 1, y, w - 2, h - 1, 0, Ui.lg(x, y, x + w, y + h, Ui.alpha(a.c1(), 0.07f), Ui.alpha(a.c2(), 0.06f)));
        u.rr(x + 1, y, 3, h - 1, 0, c(lighten(a.c1())));
        u.rr(x + 1, y + h - 1, w - 2, 1, 0, c(0xffffff, 0.05f));
        u.textField("f:vnewname", cl[0] - 4, y + 8, cl[1] - cl[0] - 8, 34, m.newName, Fonts.mono(true, 13), null, 0, 10);
        boolean bad = m.newPreview != null && !m.newPreview.ok();
        u.textField("f:vnewvalue", cl[1], y + 8, cl[2], 34, m.newValue, Fonts.mono(false, 13), null, 0, 10);
        if (bad && !m.newValue.text.isBlank()) u.strokeRr(cl[1], y + 8, cl[2], 34, 12, c(0xf87171, 0.75f));
        double py = y + 8 + 34 + 6;
        Font pf = Fonts.inter(Fonts.REGULAR, 11.5f);
        String msg;
        int col;
        if (m.newError != null) {
            msg = m.newError;
            col = 0xfca5a5;
        } else if (m.newValue.text.isBlank()) {
            msg = "Name, then the value: anything you'd type in the console, e.g. 3 stacks, \"text\" or here.";
            col = DIM;
        } else if (m.newPreview != null) {
            msg = (m.newPreview.ok() ? "Valid: " : "Not valid yet: ") + m.newPreview.text();
            col = m.newPreview.ok() ? GREEN : 0xfca5a5;
        } else {
            msg = "";
            col = DIM;
        }
        u.text(u.fit(msg, pf, cl[5] - cl[0] - 10), cl[0], py, pf, c(col));
        String name = m.newName.text.strip();
        boolean local = name.startsWith("_");
        if (!name.isEmpty()) {
            u.textMid(m.newPreview != null && m.newPreview.ok() ? m.newPreview.text().replaceAll(".*\\((.*)\\)$", "$1") : "", cl[3], y + 25,
                    Fonts.inter(Fonts.REGULAR, 12), c(MUTED));
            scopeChip(u, !local, local ? (m.hereName == null ? "This world" : m.hereName) : "Global", cl[4], y + 25, 150);
        }
        iconBtn(u, "v:newsave", cl[5] + 76 - 64, y + 11, "check", true, view);
        iconBtn(u, "v:newcancel", cl[5] + 76 - 30, y + 11, "close", false, view);
    }

    // ------------------------------------------------------------------ Macros

    private static double macros(Ui u, Model m, double x, double y, double w, Rectangle2D view, boolean paint) {
        double start = y;
        List<Integer> rows = new ArrayList<>();
        for (int i = 0; i < m.macroNames.size(); i++) {
            String name = m.macroNames.get(i);
            if (name.equals(m.editing) || matches(m, name, String.join("\n", m.macroCode.getOrDefault(name, List.of())))) rows.add(i);
        }
        boolean creating = m.editing != null && m.editing.isEmpty();
        if (m.macroNames.isEmpty() && !creating) {
            if (paint) {
                u.text("No macros yet.", x + 4, y + 8, Fonts.inter(Fonts.SEMIBOLD, 15), c(TEXT));
                u.text("Click New macro, or type  macro name:  in the console with the lines indented below.", x + 4, y + 34,
                        Fonts.inter(Fonts.REGULAR, 13), c(MUTED));
            }
            return 80;
        }
        double h = (creating ? editorH(m) : 0);
        for (int i : rows) h += macroH(m, i);
        if (rows.isEmpty() && !creating) h += 52;
        if (paint) card(u, x, y, w, h);
        double ry = y;
        if (creating) {
            if (paint && visible(ry, editorH(m), view)) editor(u, m, -1, x, ry, w, view);
            ry += editorH(m);
        }
        if (rows.isEmpty() && !creating && paint) u.textMid("No macro matches \"" + m.query + "\".", x + 18, ry + 26, Fonts.inter(Fonts.REGULAR, 13), c(MUTED));
        for (int i : rows) {
            double mh = macroH(m, i);
            if (paint && visible(ry, mh, view)) {
                if (m.macroNames.get(i).equals(m.editing)) editor(u, m, i, x, ry, w, view);
                else macroRow(u, m, i, x, ry, w, mh, view);
            }
            ry += mh;
        }
        return ry - start + (rows.isEmpty() && !creating ? 52 : 0) + 16;
    }

    private static double macroH(Model m, int i) {
        String name = m.macroNames.get(i);
        if (name.equals(m.editing)) return editorH(m);
        if (!m.expanded.contains(name)) return 56;
        return 56 + m.macroCode.getOrDefault(name, List.of()).size() * 20 + 20 + 14;
    }

    private static int editorLines(Model m) {
        return Math.max(6, Math.min(18, m.codeField.text.split("\n", -1).length + 1));
    }

    private static double editorH(Model m) {
        return 56 + editorLines(m) * 20 + 20 + 8 + 26;
    }

    private static void macroIcon(Ui u, double x, double y, boolean open) {
        Theme.Accent a = Theme.accent();
        if (open) u.rr(x, y, 32, 32, 9, Ui.lg(x, y, x + 32, y + 32, Ui.alpha(a.c1(), 0.22f), Ui.alpha(a.c2(), 0.22f)));
        else u.rr(x, y, 32, 32, 9, c(0xffffff, 0.05f));
        u.drawIcon("macros", x + 8, y + 8, 16, c(open ? lighten(a.c1()) : 0xa5b4fc), 2f);
    }

    /** Rechts im Kopf: Zustand der Karte (falls bereitgelegt) und „Singleplayer only“. Gibt die linke Kante zurück. */
    private static double badges(Ui u, Model m, String name, List<String> code, double right, double cy) {
        Font bf = Fonts.inter(Fonts.SEMIBOLD, 11.5f);
        if (ConsoleEngine.usesActions(code)) {
            String t = "Singleplayer only";
            double bw = u.width(t, bf) + 18;
            right -= bw;
            u.rr(right, cy - 12, bw, 24, 7, c(0xfbbf24, 0.12f));
            u.textMid(t, right + 9, cy, bf, c(0xfcd34d));
            right -= 8;
        }
        String st = m.macroState.get(name);
        if (st != null) {
            Font sf = Fonts.inter(Fonts.BOLD, 10);
            String t = st.toUpperCase(Locale.ROOT);
            int col = st.equals("Running") ? 0xfbbf24 : st.equals("Failed") ? RED : st.equals("Done") ? GREEN : lighten(Theme.accent().c1());
            double bw = u.width(t, sf) + 16;
            right -= bw;
            u.rr(right, cy - 10, bw, 20, 6, c(col, 0.15f));
            u.textMid(t, right + 8, cy, sf, c(col));
            right -= 8;
        }
        return right;
    }

    private static void macroRow(Ui u, Model m, int i, double x, double y, double w, double h, Rectangle2D view) {
        String name = m.macroNames.get(i);
        List<String> code = m.macroCode.getOrDefault(name, List.of());
        boolean open = m.expanded.contains(name);
        String tid = "m:toggle:" + i;
        float p = u.hp(tid);
        if (open) u.rr(x + 1, y, w - 2, h - 1, 0, c(0xffffff, 0.02f));
        else if (p > 0) u.rr(x + 1, y, w - 2, 55, 0, c(0xffffff, 0.03f * p));
        u.rr(x + 1, y + h - 1, w - 2, 1, 0, c(0xffffff, 0.05f));
        hitIn(u, tid, x, y, w, 56, 0, view);
        double cy = y + 28;
        u.drawIcon(open ? "chevron-down" : "chevron-right", x + 14, cy - 8, 16, c(open ? TEXT : DIM), 2.2f);
        macroIcon(u, x + 40, cy - 16, open);
        // Knöpfe rechts
        double bx = x + w - 14;
        bx -= 82;
        u.button("m:run:" + i, bx, cy - 16, 82, 32, "Run", Ui.Style.SECONDARY, "play");
        if (open) {
            bx -= 8 + 82;
            u.button("m:edit:" + i, bx, cy - 16, 82, 32, "Edit", Ui.Style.SECONDARY, "edit");
        }
        double left = badges(u, m, name, code, bx - 12, cy);
        double tx = x + 84;
        Font nf = Fonts.mono(true, 13.5f), mf = Fonts.inter(Fonts.REGULAR, 11.5f);
        u.text(u.fit(name, nf, left - tx - 8), tx, cy - 16, nf, c(TEXT_BRIGHT));
        String meta = code.size() + (code.size() == 1 ? " line" : " lines");
        String firstLine = code.isEmpty() ? "" : code.get(0).strip();
        if (!open && !firstLine.isEmpty()) meta += "  ·  " + (firstLine.startsWith("#") ? firstLine.substring(1).strip() : firstLine);
        u.text(u.fit(meta, mf, left - tx - 8), tx, cy + 3, mf, c(MUTED));
        if (open) {
            double cyy = y + 56, bw = w - 58 - 14, ch = code.size() * 20 + 20;
            u.rr(x + 58, cyy, bw, ch, 12, c(0x000000, 0.38f));
            u.strokeRr(x + 58, cyy, bw, ch, 12, c(0xffffff, 0.07f));
            Font cf = Fonts.mono(false, 12.5f);
            u.rr(x + 58 + 40, cyy + 1, 1, ch - 2, 0, c(0xffffff, 0.06f));
            for (int k = 0; k < code.size(); k++) {
                double ly = cyy + 10 + k * 20;
                u.textRight(Integer.toString(k + 1), x + 58 + 30, ly, cf, c(0x484f58));
                code(u, code.get(k), x + 58 + 54, ly, cf, bw - 70);
            }
        }
    }

    /** Neues oder bearbeitetes Makro: Name + Code mit Zeilennummern + Live-Prüfung + Löschen/Abbrechen/Speichern. */
    private static void editor(Ui u, Model m, int i, double x, double y, double w, Rectangle2D view) {
        Theme.Accent a = Theme.accent();
        double h = editorH(m);
        u.rr(x + 1, y, w - 2, h - 1, 0, c(0xffffff, 0.025f));
        u.rr(x + 1, y + h - 1, w - 2, 1, 0, c(0xffffff, 0.05f));
        double cy = y + 28;
        u.drawIcon("chevron-down", x + 14, cy - 8, 16, c(TEXT), 2.2f);
        macroIcon(u, x + 40, cy - 16, true);
        double bx = x + w - 14 - 86;
        u.button("m:save", bx, cy - 16, 86, 32, "Save", Ui.Style.PRIMARY, "check");
        bx -= 8 + 92;
        u.button("m:cancel", bx, cy - 16, 92, 32, "Cancel", Ui.Style.SECONDARY, "close");
        if (i >= 0) {
            bx -= 8 + 92;
            boolean confirm = m.confirmMacro == i;
            u.button("m:del:" + i, bx, cy - 16, 92, 32, confirm ? "Sure?" : "Delete", Ui.Style.DANGER, "trash");
        }
        double nameW = Math.min(260, bx - 12 - (x + 84));
        u.textField("f:mname", x + 84, cy - 17, nameW, 34, m.nameField, Fonts.mono(true, 13.5f), null, 0, 10);
        // Code
        int lines = editorLines(m);
        double ey = y + 56, ew = w - 58 - 14, eh = lines * 20 + 20;
        boolean bad = m.macroError != null || m.liveError != null;
        u.rr(x + 58, ey, ew, eh, 12, c(0x000000, 0.38f));
        u.textArea("f:mcode", x + 58 + 40, ey, ew - 40, eh, m.codeField, Fonts.mono(false, 12.5f), 14, 20);
        u.strokeRr(x + 58, ey, ew, eh, 12, bad ? c(0xf87171, 0.6f) : c(lighten(a.c1()), m.codeField.focused ? 0.55f : 0.25f));
        int n = m.codeField.text.split("\n", -1).length;
        Font cf = Fonts.mono(false, 12.5f);
        for (int k = 0; k < Math.min(n, lines); k++) u.textRight(Integer.toString(k + 1), x + 58 + 30, ey + 15 + k * 20, cf, c(0x484f58));
        u.rr(x + 58 + 40, ey + 1, 1, eh - 2, 0, c(0xffffff, 0.06f));
        // Status
        double sy = ey + eh + 8;
        Font sf = Fonts.inter(Fonts.REGULAR, 11.5f);
        String err = m.macroError != null ? m.macroError : m.liveError;
        if (err != null) {
            u.drawIcon("alert", x + 58, sy, 13, c(0xfca5a5), 2.2f);
            u.text(u.fit(err, sf, ew - 260), x + 58 + 19, sy, sf, c(0xfca5a5));
        } else if (!m.codeField.text.isBlank()) {
            u.drawIcon("check", x + 58, sy, 13, c(GREEN), 2.4f);
            u.text("No errors", x + 58 + 19, sy, sf, c(GREEN));
        }
        u.textRight("Tab indent · Ctrl + S save · Esc cancel", x + 58 + ew, sy, sf, c(DIM));
    }
}
