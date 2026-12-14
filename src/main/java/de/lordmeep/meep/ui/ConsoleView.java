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

import de.lordmeep.meep.console.ConsoleEngine;
import de.lordmeep.meep.console.ConsoleEngine.Kind;
import de.lordmeep.meep.console.ConsoleEngine.Line;
import de.lordmeep.meep.console.ConsoleEngine.Suggestion;

/**
 * Konsolenfenster im Stil eines Python-Terminals: Titelleiste (ziehen), Verlauf mit Eingabezeile, Vorschläge,
 * Fußzeile mit Tastenhinweisen, Griff zum Größe-Ändern.
 * Aktionen: c:title, c:resize, c:close, c:clear, c:min, c:line:&lt;i&gt;, c:sug:&lt;i&gt;, c:input, c:body.
 */
public final class ConsoleView {

    public static final double TITLE_H = 40, FOOT_H = 40, LINE_H = 21, PAD = 16;
    public static final double MIN_W = 380, MIN_H = 200;

    private ConsoleView() {
    }

    public static final class Model {
        public double x, y, w, h;
        public boolean collapsed;
        public String subtitle = "";
        public List<Line> lines = new ArrayList<>();
        public TextField input;
        public List<Suggestion> suggestions = new ArrayList<>();
        public int selected;
        /** Abstand vom unteren Ende (virtuelle Pixel). */
        public double scroll, maxScroll;
        public String footer = "";
        /** Mitten in einem Block: Prompt „...“ statt „>>>“. */
        public boolean more;
        /** Laufende Skripte (Anzeige in der Fußzeile). */
        public int running;
        public boolean footerGood;
    }

    static final int C_KW = 0xf472b6;
    static final int C_PROMPT = 0x67e8f9, C_NUM = 0xfbbf24, C_STR = 0x86efac, C_FN = 0xc4b5fd, C_RES = 0xa5f3fc, C_ERR = 0xff7b72;

    private record Seg(String text, int color, boolean bold) {}

    private record VRow(List<Seg> segs, int lineIndex) {}

    /** Höhe der eingeklappten Konsole (Titel + eine Eingabezeile). */
    public static double collapsedHeight() {
        return TITLE_H + LINE_H + 22;
    }

    public static void draw(Ui u, Model m) {
        Theme.Accent a = Theme.accent();
        double x = m.x, y = m.y, w = m.w, h = m.collapsed ? TITLE_H + LINE_H + 22 : m.h;
        u.shadow(x, y + 10, w, h, 16, 0.5f, 0x000000);
        u.rr(x, y, w, h, 16, c(0x090c12, 0.92f));
        u.strokeRr(x, y, w, h, 16, c(0xffffff, 0.10f));

        // Titelleiste
        u.hit("passive:c:title", x, y, w, TITLE_H, 16);
        u.rr(x + 14, y + 8, 24, 24, 7, Ui.lg(x + 14, y + 8, x + 38, y + 32, a.c1(), a.c2()));
        u.drawIcon("console", x + 19, y + 13, 14, c(a.onAccent()), 2.6f);
        double tw = u.text("Meep Console", x + 48, y + 12, Fonts.inter(Fonts.SEMIBOLD, 13), c(TEXT_BRIGHT));
        double bx = x + w - 10 - 28;
        titleButton(u, "c:close", bx, y + 6, "close", true);
        titleButton(u, "c:min", bx -= 32, y + 6, m.collapsed ? "chevron-down" : "minus", false);
        titleButton(u, "c:clear", bx -= 32, y + 6, "trash", false);
        bx -= 10;
        u.rr(bx, y + 10, 1, 20, 0, c(0xffffff, 0.08f));
        // Guide / Variables / Macros: öffnen die Konsolen-Seiten (Settings › Console)
        String[][] hub = {{"macros", "macros", "Macros"}, {"vars", "braces", "Variables"}, {"guide", "book", "Guide"}};
        Font hf = Fonts.inter(Fonts.SEMIBOLD, 12);
        boolean labels = w >= 600;
        for (String[] hb : hub) {
            double bw = labels ? 14 + 6 + u.width(hb[2], hf) + 18 : 28;
            bx -= 6 + bw;
            hubButton(u, "c:hub:" + hb[0], bx, y + 6, bw, hb[1], labels ? hb[2] : null, hf);
        }
        if (!m.subtitle.isEmpty() && bx - (x + 48 + tw + 8) > 40)
            u.text(u.fit("· " + m.subtitle, Fonts.inter(Fonts.REGULAR, 11.5f), bx - 10 - (x + 48 + tw + 8)), x + 48 + tw + 8, y + 13.5, Fonts.inter(Fonts.REGULAR, 11.5f), c(DIM));
        u.rr(x, y + TITLE_H, w, 1, 0, c(0xffffff, 0.07f));
        if (!m.collapsed) u.hit("passive:c:body", x, y + TITLE_H, w, h - TITLE_H - FOOT_H, 0);

        Font f = Fonts.mono(false, 13);
        double cw = u.width("M", f);
        double tx = x + PAD;
        int cols = Math.max(10, (int) ((w - PAD * 2 - 10) / cw));

        // Verlauf in Bildschirmzeilen umbrechen
        List<VRow> rows = new ArrayList<>();
        if (!m.collapsed) for (int i = 0; i < m.lines.size(); i++) wrap(rows, m.lines.get(i), i, cols);
        String prompt = m.more ? "... " : ">>> ";
        // Eingabe: ebenfalls umbrechen (mehrzeilig, wenn lang)
        String in = m.input.text;
        int inCols = cols - prompt.length();
        int inRows = Math.max(1, (in.length() + inCols) / inCols);

        double areaTop = y + TITLE_H + 10, areaBottom = m.collapsed ? y + h - 8 : y + h - FOOT_H - 6;
        double areaH = areaBottom - areaTop;
        double contentH = (rows.size() + inRows) * LINE_H;
        m.maxScroll = Math.max(0, contentH - areaH);
        m.scroll = Math.max(0, Math.min(m.maxScroll, u.scrollFor("console", m.scroll)));
        double startY = contentH <= areaH ? areaTop : areaBottom - contentH + m.scroll;

        Shape old = u.g.getClip();
        Rectangle2D area = new Rectangle2D.Double(x + 4, areaTop - 4, w - 8, areaH + 8);
        u.g.clip(area);
        double ly = startY;
        int lastLine = -1;
        for (VRow r : rows) {
            if (ly + LINE_H > areaTop - LINE_H && ly < areaBottom + LINE_H) {
                Line src = m.lines.get(r.lineIndex());
                boolean copyable = src.copy() != null || src.kind() == Kind.RESULT || src.kind() == Kind.INPUT;
                String id = "c:line:" + r.lineIndex();
                if (copyable && r.lineIndex() != lastLine) {
                    // ganze (umbrochene) Zeile als eine Fläche
                    int n = 0;
                    for (VRow q : rows) if (q.lineIndex() == r.lineIndex()) n++;
                    float p = u.hp(id);
                    if (p > 0) u.rr(x + 8, ly - 1, w - 16, n * LINE_H + 1, 6, c(0xffffff, 0.04f * p));
                    hitClip(u, id, x + 8, ly - 1, w - 16, n * LINE_H + 1, 6, area);
                }
                double sx = tx;
                for (Seg s : r.segs()) {
                    Font sf = s.bold() ? Fonts.mono(true, 13) : f;
                    u.text(s.text(), sx, ly + 2, sf, c(s.color()));
                    sx += s.text().length() * cw;
                }
            }
            lastLine = r.lineIndex();
            ly += LINE_H;
        }
        // Eingabezeile
        double inY = ly;
        u.text(prompt, tx, inY + 2, f, c(C_PROMPT));
        List<Seg> hl = highlight(in);
        // Text zeichenweise auf Zeilen verteilen
        int col = 0, row = 0;
        for (Seg s : hl) {
            String t = s.text();
            int i = 0;
            while (i < t.length()) {
                int take = Math.min(t.length() - i, inCols - col);
                String part = t.substring(i, i + take);
                u.text(part, tx + (prompt.length() + col) * cw, inY + 2 + row * LINE_H, s.bold() ? Fonts.mono(true, 13) : f, c(s.color()));
                col += take;
                i += take;
                if (col >= inCols) {
                    col = 0;
                    row++;
                }
            }
        }
        // Auswahl + Cursor
        TextField tf = m.input;
        tf.drawX = tx + prompt.length() * cw;
        tf.drawFont = f;
        tf.scroll = 0;
        if (tf.hasSelection()) {
            for (int i = tf.selStart(); i < tf.selEnd(); i++) {
                int r2 = i / inCols, c2 = i % inCols;
                u.rr(tf.drawX + c2 * cw, inY + 1 + r2 * LINE_H, cw, LINE_H - 2, 2, c(a.c1(), 0.35f));
            }
        }
        // Geister-Vervollständigung (erster Vorschlag, wenn er das aktuelle Wort fortsetzt)
        if (!m.suggestions.isEmpty() && tf.caret == in.length()) {
            Suggestion sg = m.suggestions.get(Math.max(0, Math.min(m.selected, m.suggestions.size() - 1)));
            String typed = in.substring(Math.min(sg.from(), in.length()));
            if (sg.insert().toLowerCase(Locale.ROOT).startsWith(typed.toLowerCase(Locale.ROOT)) && sg.insert().length() > typed.length()) {
                String ghost = sg.insert().substring(typed.length());
                int gc = in.length() % inCols, gr = in.length() / inCols;
                if (gc + ghost.length() <= inCols) u.text(ghost, tf.drawX + gc * cw, inY + 2 + gr * LINE_H, f, c(DIM));
            }
        }
        if (tf.focused && tf.caretVisible(u.f.now == 0 ? System.currentTimeMillis() : u.f.now)) {
            int cr = tf.caret / inCols, cc = tf.caret % inCols;
            u.rr(tf.drawX + cc * cw, inY + 2 + cr * LINE_H, cw, 16, 1.5, c(C_PROMPT));
            if (tf.caret < in.length()) u.text(in.substring(tf.caret, tf.caret + 1), tf.drawX + cc * cw, inY + 2 + cr * LINE_H, f, c(0x05121a));
        }
        hitClip(u, "c:input", x + 4, inY - 2, w - 8, inRows * LINE_H + 4, 6, area);
        u.g.setClip(old);

        if (m.maxScroll > 0 && !m.collapsed) {
            u.scrollbar("console", x + w - 7, areaTop, areaH, contentH, m.scroll, m.maxScroll, 3, true);
        }

        // Fußzeile
        if (!m.collapsed) {
            double fy = y + h - FOOT_H;
            u.rr(x, fy, w, 1, 0, c(0xffffff, 0.07f));
            Font ff = Fonts.inter(Fonts.MEDIUM, 11.5f);
            double hw = 0;
            if (w > 760) hw = SettingsListView.keyHints(u, x + w - 16, fy + FOOT_H / 2, new String[][]{{"↑"}, {"Tab"}, {"Ctrl", "Space"}, {"Ctrl", "K"}}, new String[]{"History", "Complete", "Suggest", "Close"});
            else if (w > 520) hw = SettingsListView.keyHints(u, x + w - 16, fy + FOOT_H / 2, new String[][]{{"Tab"}, {"Ctrl", "Space"}, {"Ctrl", "K"}}, new String[]{"Complete", "Suggest", "Close"});
            if (m.running > 0 && !m.footerGood) {
                String t = (m.running == 1 ? "1 script running" : m.running + " scripts running") + " · Ctrl+C stops";
                u.drawIcon("play", x + 16, fy + 13, 14, c(C_NUM), 2f);
                u.text(u.fit(t, ff, w - 36 - 16 - hw - 20), x + 36, fy + 12, ff, c(C_NUM));
            } else if (!m.footer.isEmpty()) {
                u.drawIcon(m.footerGood ? "check" : "cursor", x + 16, fy + 13, 14, c(m.footerGood ? C_RES : GOOD), 2f);
                u.text(u.fit(m.footer, ff, w - 36 - 16 - hw - 20), x + 36, fy + 12, ff, c(m.footerGood ? C_RES : MUTED));
            }
            // Griff
            u.g.setStroke(new java.awt.BasicStroke(1.5f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
            u.g.setPaint(c(0xffffff, 0.3f + 0.3f * u.hp("passive:c:resize")));
            u.g.draw(new java.awt.geom.Line2D.Double(x + w - 6, y + h - 13, x + w - 13, y + h - 6));
            u.g.draw(new java.awt.geom.Line2D.Double(x + w - 6, y + h - 9, x + w - 9, y + h - 6));
            u.hit("passive:c:resize", x + w - 18, y + h - 18, 18, 18, 4);
        }

        // Vorschläge unter (oder über) der Eingabe
        if (!m.suggestions.isEmpty() && tf.focused) {
            int cr = tf.caret / inCols;
            Suggestion first = m.suggestions.get(0);
            int anchorCol = Math.min(first.from(), in.length()) % inCols;
            double px = Math.min(tf.drawX + anchorCol * cw - 14, x + w - 440);
            px = Math.max(x + 8, px);
            double pw = Math.min(460, w - 16);
            int n = m.suggestions.size(), vis = Math.min(8, n);
            int top = n <= vis ? 0 : Math.max(0, Math.min(n - vis, m.selected - vis / 2));
            double ph = vis * 32 + 10;
            double py = inY + (cr + 1) * LINE_H + 4;
            if (py + ph > u.f.vh - 8) py = inY + cr * LINE_H - ph - 4;
            u.shadow(px, py + 6, pw, ph, 12, 0.5f, 0x000000);
            u.rr(px, py, pw, ph, 12, c(0x121822, 0.98f));
            u.strokeRr(px, py, pw, ph, 12, c(0xffffff, 0.12f));
            for (int i = top; i < top + vis; i++) {
                Suggestion s = m.suggestions.get(i);
                double ry = py + 5 + (i - top) * 32;
                String id = "c:sug:" + i;
                boolean sel = i == m.selected;
                float p = u.hp(id);
                if (sel) u.rr(px + 5, ry, pw - 10, 32, 8, Ui.lg(px, ry, px + pw, ry, Ui.alpha(a.c1(), 0.18f), Ui.alpha(a.c2(), 0.16f)));
                else if (p > 0) u.rr(px + 5, ry, pw - 10, 32, 8, c(0xffffff, 0.05f * p));
                u.drawIcon(s.icon() == null ? "chevron-right" : s.icon(), px + 15, ry + 9, 14, c(sel ? lighten(a.c1()) : MUTED), 2f);
                Font lf = Fonts.mono(true, 12.5f), af = Fonts.mono(false, 12.5f);
                double lw = u.text(s.label(), px + 38, ry + 8, lf, c(sel ? TEXT_BRIGHT : SOFT));
                if (s.args() != null && !s.args().isEmpty()) lw += u.text(" " + s.args(), px + 38 + lw, ry + 8, af, c(MUTED));
                Font df = Fonts.inter(Fonts.REGULAR, 11.5f);
                double right = px + pw - 16 - (sel ? 40 : 0) - (n > vis ? 6 : 0);
                String d = u.fit(s.desc() == null ? "" : s.desc(), df, Math.max(0, right - (px + 38 + lw) - 12));
                u.textRight(d, right, ry + 9, df, c(MUTED));
                if (sel) keycap(u, "Tab", px + pw - 48 - (n > vis ? 6 : 0), ry + 7);
                u.hit(id, px + 5, ry, pw - 10, 32, 8);
            }
            if (n > vis) {
                double th = ph - 12, bh = Math.max(20, th * vis / n);
                u.rr(px + pw - 7, py + 6 + (th - bh) * top / (n - vis), 3, bh, 1.5, c(0xffffff, 0.22f));
            }
        }
    }

    private static void keycap(Ui u, String k, double x, double y) {
        Font kf = Fonts.inter(Fonts.SEMIBOLD, 10.5f);
        double kw = Math.max(24, u.width(k, kf) + 12);
        u.rr(x, y, kw, 18, 5, c(0xffffff, 0.06f));
        u.strokeRr(x, y, kw, 18, 5, c(0xffffff, 0.16f));
        u.textMid(k, x + kw / 2 - u.width(k, kf) / 2, y + 9, kf, c(SOFT));
    }

    private static void hubButton(Ui u, String id, double x, double y, double w, String icon, String label, Font f) {
        float p = u.hp(id);
        u.rr(x, y, w, 28, 8, c(0xffffff, 0.04f + 0.06f * p));
        u.strokeRr(x, y, w, 28, 8, c(0xffffff, 0.08f + 0.06f * p));
        u.drawIcon(icon, label == null ? x + 7 : x + 9, y + 7, 14, c(p > 0 ? lighten(Theme.accent().c1()) : MUTED), 2f);
        if (label != null) u.textMid(label, x + 9 + 14 + 6, y + 14, f, c(p > 0 ? TEXT_BRIGHT : SOFT));
        u.hit(id, x, y, w, 28, 8);
    }

    private static void titleButton(Ui u, String id, double x, double y, String icon, boolean filled) {
        float p = u.hp(id);
        if (filled || p > 0) u.rr(x, y, 28, 28, 8, c(id.equals("c:close") && p > 0 ? 0xf85149 : 0xffffff, filled ? 0.06f + 0.08f * p : 0.07f * p));
        u.drawIcon(icon, x + 6.5, y + 6.5, 15, c(p > 0 ? TEXT_BRIGHT : filled ? SOFT : MUTED), 2.1f);
        u.hit(id, x, y, 28, 28, 8);
    }

    private static void hitClip(Ui u, String id, double x, double y, double w, double h, double r, Rectangle2D view) {
        Rectangle2D rect = new Rectangle2D.Double(x, y, w, h).createIntersection(view);
        if (rect.getWidth() > 0 && rect.getHeight() > 0) u.hit(id, rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight(), r);
    }

    // ------------------------------------------------------------------ Zeilen

    private static void wrap(List<VRow> out, Line l, int idx, int cols) {
        List<Seg> segs = new ArrayList<>();
        switch (l.kind()) {
            case INPUT, MORE -> {
                segs.add(new Seg(l.kind() == Kind.MORE ? "... " : ">>> ", C_PROMPT, false));
                segs.addAll(highlight(l.text()));
            }
            case TEXT -> segs.add(new Seg(l.text(), l.color() != 0 ? l.color() : TEXT_BRIGHT, false));
            case RESULT -> segs.add(new Seg(l.text(), C_RES, false));
            case ERROR -> segs.add(new Seg(l.text(), C_ERR, false));
            case INFO -> segs.add(new Seg(l.text(), DIM, false));
            case HEAD -> segs.add(new Seg(l.text(), DIM, true));
            case ROW -> segs.add(new Seg(l.text(), TEXT_BRIGHT, false));
            case BLANK -> segs.add(new Seg("", TEXT, false));
        }
        if (l.note() != null) segs.add(new Seg((l.kind() == Kind.ROW ? "" : "  ") + l.note(), l.kind() == Kind.ROW ? MUTED : DIM, false));
        // auf Spaltenbreite verteilen (an Leerzeichen, wenn möglich)
        List<Seg> row = new ArrayList<>();
        int col = 0;
        for (Seg s : segs) {
            String t = s.text();
            while (!t.isEmpty()) {
                int room = cols - col;
                if (t.length() <= room) {
                    row.add(new Seg(t, s.color(), s.bold()));
                    col += t.length();
                    t = "";
                } else {
                    int cut = t.lastIndexOf(' ', room);
                    if (cut <= 0 || cut < room / 2) cut = room;
                    if (room <= 0) cut = 0;
                    if (cut > 0) row.add(new Seg(t.substring(0, cut), s.color(), s.bold()));
                    out.add(new VRow(row, idx));
                    row = new ArrayList<>();
                    col = 4; // Einzug für Fortsetzungen
                    row.add(new Seg("    ", s.color(), false));
                    t = t.substring(cut).stripLeading();
                }
            }
        }
        out.add(new VRow(row, idx));
    }

    /** Einfache Syntaxfarben für Eingaben. */
    static List<Seg> highlight(String s) {
        List<Seg> out = new ArrayList<>();
        int i = 0;
        boolean first = true;
        while (i < s.length()) {
            char ch = s.charAt(i);
            int j = i;
            if (ch == '"') {
                j = s.indexOf('"', i + 1);
                j = j < 0 ? s.length() : j + 1;
                out.add(new Seg(s.substring(i, j), C_STR, false));
            } else if (Character.isDigit(ch) || (ch == '.' && i + 1 < s.length() && Character.isDigit(s.charAt(i + 1)))) {
                while (j < s.length() && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '.' || s.charAt(j) == ':')) j++;
                out.add(new Seg(s.substring(i, j), C_NUM, false));
                first = false;
            } else if (Character.isLetter(ch) || ch == '_') {
                while (j < s.length() && (Character.isLetterOrDigit(s.charAt(j)) || s.charAt(j) == '_')) j++;
                String w = s.substring(i, j);
                int k = j;
                while (k < s.length() && s.charAt(k) == ' ') k++;
                boolean call = k < s.length() && s.charAt(k) == '(';
                boolean cmd = first && isCommand(w);
                boolean kw = ConsoleEngine.KEYWORDS.contains(w);
                out.add(new Seg(w, kw ? C_KW : call ? C_FN : cmd ? TEXT_BRIGHT : TEXT, cmd || kw));
                first = false;
            } else {
                while (j < s.length() && !Character.isLetterOrDigit(s.charAt(j)) && s.charAt(j) != '"' && s.charAt(j) != '_') j++;
                if (j == i) j++;
                out.add(new Seg(s.substring(i, j), SOFT, false));
            }
            i = j;
        }
        return out;
    }

    private static boolean isCommand(String w) {
        String l = w.toLowerCase(Locale.ROOT);
        for (ConsoleEngine.Command c : ConsoleEngine.COMMANDS) if (c.name().split(" ")[0].equals(l)) return true;
        return false;
    }
}
