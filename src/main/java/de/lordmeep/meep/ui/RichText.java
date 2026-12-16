package de.lordmeep.meep.ui;

import java.awt.Font;
import java.awt.geom.AffineTransform;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Formatierter Notiztext – für Nachrichten und (live) für das Eingabefeld, ähnlich wie Discord.
 * <ul>
 * <li>{@code :cobblestone 3000} Item/Mob mit Anzahl, {@code @Spieler}, {@code [[chat-pfad]]} Chat-Verweis,
 * {@code [pos 120 64 -300 nether]} Koordinaten (Dimension optional)</li>
 * <li>{@code - }/{@code * } Stichpunkt, {@code 1. } Nummer, {@code [ ] }/{@code [x] } Checkbox, {@code -# } Fußnote</li>
 * <li>{@code **fett**}, {@code *kursiv*}</li>
 * </ul>
 * Jeder Abschnitt kennt seinen Bereich im Rohtext, damit der Cursor im Eingabefeld darauf abgebildet werden kann.
 * Steht der Cursor in einem Platzhalter oder einer Markierung, wird dieser Teil roh gezeigt (zum Bearbeiten).
 */
public final class RichText {

    public static final Pattern TOKEN = Pattern.compile(
            "(?<![\\w:/]):([a-z0-9_.\\-]+(?::[a-z0-9_./\\-]+)?)(?:\\s*[x×*](\\d{1,7})(?![\\w])|[ \\t]+(\\d{1,7})(?![\\w.:,]))?"
                    + "|(?<![\\w@])@([A-Za-z0-9_]{3,16})"
                    + "|\\[\\[([^\\]\\n]{1,120})\\]\\]"
                    + "|\\[pos[ :]+(-?\\d{1,8})[ ,]+(-?\\d{1,5})[ ,]+(-?\\d{1,8})(?:[ ,]+(overworld|nether|end))?\\]");
    private static final Pattern BOLD = Pattern.compile("\\*\\*(?=\\S)(.+?)(?<=\\S)\\*\\*");
    private static final Pattern ITALIC = Pattern.compile("(?<![*\\w])\\*(?=[^\\s*])(.+?)(?<=[^\\s*])\\*(?![*\\w])");
    private static final Pattern CHECK = Pattern.compile("^\\[( |x|X)?\\]\\s");
    /** Checkbox irgendwo im Text (auch am Zeilenende oder allein in einer Tabellenzelle). */
    public static final Pattern CHECK_ANY = Pattern.compile("(?<!\\S)\\[( |x|X)?\\](?!\\S)");
    private static final Pattern BULLET = Pattern.compile("^[-*•]\\s");
    private static final Pattern NUMBER = Pattern.compile("^(\\d{1,3})[.)]\\s");
    private static final Pattern SUBTEXT = Pattern.compile("^-#\\s");

    /** Platzhalter auflösen: Item/Mob → {Icon-Item oder null, Name}; Chat-Verweis → {null, Name, Ort}. null = unbekannt. */
    public interface Resolver {
        String[] resolve(String token);

        default String[] link(String key) {
            return null;
        }
    }

    // Arten
    public static final int TEXT = 0, ITEM = 1, MENTION = 2, LINK = 3, BULLET_K = 4, NUMBER_K = 5, CHECK_K = 6, MARK = 7, INDENT = 8, POS = 9;
    // Stile
    public static final int S_BOLD = 1, S_ITALIC = 2, S_SMALL = 4, S_DONE = 8;

    public static final class Seg {
        public int kind, style, s, e;
        public String text, icon, name, count, sub;
        public double x, w;
        public boolean checked;
        /** Nummer der Checkbox im ganzen Text (zum Abhaken per Klick) */
        public int ord = -1;
    }

    public static final class Line {
        public final List<Seg> segs = new ArrayList<>();
        public int s, e, src;   // Rohtext-Bereich, Zeile im Original
        public double y, h, indent;
        public boolean small;
    }

    public static final double LINE_H = 22, SMALL_H = 18, CHIP_H = 20;

    private static final Font BASE = Fonts.inter(Fonts.REGULAR, 14);

    public static Font font(int style, Font base) {
        Font f = base;
        if ((style & S_SMALL) != 0) f = Fonts.inter((style & S_BOLD) != 0 ? Fonts.SEMIBOLD : Fonts.REGULAR, 11.5f);
        else if ((style & S_BOLD) != 0) f = Fonts.inter(Fonts.BOLD, base.getSize2D());
        if ((style & S_ITALIC) != 0) f = f.deriveFont(AffineTransform.getShearInstance(-0.2, 0));
        return f;
    }

    public static Font chipFont() {
        return Fonts.inter(Fonts.SEMIBOLD, 12.5f);
    }

    public static Font chipSmall() {
        return Fonts.inter(Fonts.MEDIUM, 11.5f);
    }

    private static final Map<String, List<Line>> CACHE = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<Line>> e) {
            return size() > 500;
        }
    };

    /** Nachrichten: alles formatiert (zwischengespeichert). */
    public static List<Line> layout(Ui u, String text, Font base, double maxW, Resolver r) {
        String key = text + "|" + Math.round(maxW) + "|" + base.getSize2D() + base.getFontName();
        List<Line> c = CACHE.get(key);
        if (c == null) {
            c = layout(u, text, base, maxW, r, -1);
            CACHE.put(key, c);
        }
        return c;
    }

    public static double height(List<Line> lines) {
        if (lines.isEmpty()) return 0;
        Line l = lines.get(lines.size() - 1);
        return l.y + l.h;
    }

    /** caret &lt; 0: alles formatiert; sonst wird der Teil unter dem Cursor roh gezeigt. */
    public static List<Line> layout(Ui u, String text, Font base, double maxW, Resolver r, int caret) {
        List<Line> out = new ArrayList<>();
        int off = 0;
        String[] hard = text.split("\n", -1);
        double y = 0;
        int[] checks = {0};
        for (int li = 0; li < hard.length; li++) {
            String raw = hard[li];
            int ls = off;
            off += raw.length() + 1;
            List<Seg> segs = new ArrayList<>();
            int pos = 0, style0 = 0;
            double indent = 0;
            // Einrückung
            int lead = 0;
            while (lead < raw.length() && raw.charAt(lead) == ' ') lead++;
            if (lead > 0) {
                Seg s = new Seg();
                s.kind = INDENT;
                s.s = ls;
                s.e = ls + lead;
                s.w = Math.min(3, lead / 2) * 18 + (lead % 2) * 4;
                segs.add(s);
                indent += s.w;
                pos = lead;
            }
            String content = raw.substring(pos);
            Matcher m;
            boolean caretOnLine = caret >= ls && caret <= ls + raw.length();
            if ((m = SUBTEXT.matcher(content)).find()) {
                style0 |= S_SMALL;
                Seg s = new Seg();
                s.kind = MARK;
                s.s = ls + pos;
                s.e = ls + pos + m.end();
                s.text = content.substring(0, m.end());
                if (caretOnLine && caret >= 0) s.w = u.width(s.text, font(S_SMALL, base));
                s.style = S_SMALL;
                segs.add(s);
                indent += s.w;
                pos += m.end();
                content = raw.substring(pos);
            }
            if ((m = CHECK.matcher(content)).find()) {
                Seg s = new Seg();
                s.kind = CHECK_K;
                s.s = ls + pos;
                s.e = ls + pos + m.end();
                s.checked = m.group(1) != null && !m.group(1).equals(" ");
                s.ord = checks[0]++;
                s.w = 26;
                segs.add(s);
                indent += s.w;
                if (s.checked) style0 |= S_DONE;
                pos += m.end();
            } else if ((m = BULLET.matcher(content)).find()) {
                Seg s = new Seg();
                s.kind = BULLET_K;
                s.s = ls + pos;
                s.e = ls + pos + m.end();
                s.w = 18;
                segs.add(s);
                indent += s.w;
                pos += m.end();
            } else if ((m = NUMBER.matcher(content)).find()) {
                Seg s = new Seg();
                s.kind = NUMBER_K;
                s.s = ls + pos;
                s.e = ls + pos + m.end();
                s.text = m.group(1) + ".";
                s.w = Math.max(22, u.width(s.text, base) + 8);
                segs.add(s);
                indent += s.w;
                pos += m.end();
            }
            inline(u, raw, pos, ls, base, r, caret, style0, segs, checks);
            // Umbrechen
            boolean small = (style0 & S_SMALL) != 0;
            double lh = small ? SMALL_H : LINE_H;
            Line line = new Line();
            line.s = ls;
            line.src = li;
            line.small = small;
            line.indent = 0;
            line.y = y;
            line.h = lh;
            out.add(line);
            double x = 0;
            boolean prefixDone = false;
            for (Seg s : segs) {
                boolean prefix = s.kind == INDENT || s.kind == CHECK_K || s.kind == BULLET_K || s.kind == NUMBER_K || (s.kind == MARK && !prefixDone && s.s == line.s + lead);
                if (!prefix) prefixDone = true;
                boolean space = s.kind == TEXT && s.text.isBlank();
                if (!prefix && !space && x + s.w > maxW && x > indent + 0.5) {
                    line.e = s.s;
                    y += lh;
                    Line cont = new Line();
                    cont.s = s.s;
                    cont.src = li;
                    cont.small = small;
                    cont.indent = indent;
                    cont.y = y;
                    cont.h = lh;
                    out.add(cont);
                    line = cont;
                    x = indent;
                }
                // überlange Wörter zeichenweise umbrechen
                if (s.kind == TEXT && !space && s.w > maxW - indent && maxW - indent > 30) {
                    Font f = font(s.style, base);
                    String t = s.text;
                    int start = s.s;
                    while (!t.isEmpty()) {
                        int cut = t.length();
                        while (cut > 1 && u.width(t.substring(0, cut), f) > maxW - x) cut--;
                        Seg part = new Seg();
                        part.kind = TEXT;
                        part.style = s.style;
                        part.text = t.substring(0, cut);
                        part.s = start;
                        part.e = start + cut;
                        part.w = u.width(part.text, f);
                        part.x = x;
                        line.segs.add(part);
                        x += part.w;
                        start += cut;
                        t = t.substring(cut);
                        if (!t.isEmpty()) {
                            line.e = start;
                            y += lh;
                            Line cont = new Line();
                            cont.s = start;
                            cont.src = li;
                            cont.small = small;
                            cont.indent = indent;
                            cont.y = y;
                            cont.h = lh;
                            out.add(cont);
                            line = cont;
                            x = indent;
                        }
                    }
                    continue;
                }
                s.x = x;
                line.segs.add(s);
                x += s.w;
            }
            line.e = ls + raw.length();
            y += lh;
        }
        return out;
    }

    /** Zeileninhalt ab pos in Abschnitte zerlegen (Chips, fett/kursiv, Wörter, Leerzeichen). */
    private static void inline(Ui u, String raw, int pos, int ls, Font base, Resolver r, int caret, int style0, List<Seg> segs, int[] checks) {
        String c = raw.substring(pos);
        int n = c.length();
        int[] style = new int[n];
        boolean[] marker = new boolean[n];
        int[] spanOf = new int[n]; // für Marker: Ende des Bereichs (zum Prüfen, ob der Cursor drin ist)
        int[] spanStart = new int[n];
        java.util.Arrays.fill(style, style0);
        Matcher m = BOLD.matcher(c);
        while (m.find()) {
            for (int i = m.start(); i < m.end(); i++) style[i] |= S_BOLD;
            for (int i : new int[]{m.start(), m.start() + 1, m.end() - 2, m.end() - 1}) {
                marker[i] = true;
                spanStart[i] = m.start();
                spanOf[i] = m.end();
            }
        }
        m = ITALIC.matcher(c);
        while (m.find()) {
            if (marker[m.start()] || marker[m.end() - 1]) continue;
            for (int i = m.start(); i < m.end(); i++) style[i] |= S_ITALIC;
            for (int i : new int[]{m.start(), m.end() - 1}) {
                marker[i] = true;
                spanStart[i] = m.start();
                spanOf[i] = m.end();
            }
        }
        // Chips
        List<int[]> chips = new ArrayList<>(); // {start, end}
        List<Seg> chipSegs = new ArrayList<>();
        m = TOKEN.matcher(c);
        while (m.find()) {
            boolean clash = false;
            for (int i = m.start(); i < m.end(); i++) if (marker[i]) clash = true;
            if (clash) continue;
            int as = ls + pos + m.start(), ae = ls + pos + m.end();
            if (caret >= 0 && caret > as && caret <= ae) continue; // wird gerade bearbeitet → roh zeigen
            Seg s = chip(u, m, r);
            if (s == null) continue;
            s.s = as;
            s.e = ae;
            s.style = style[m.start()] & (S_DONE | S_SMALL);
            chips.add(new int[]{m.start(), m.end()});
            chipSegs.add(s);
        }
        // Checkboxen mitten im Text
        m = CHECK_ANY.matcher(c);
        while (m.find()) {
            boolean clash = false;
            for (int i = m.start(); i < m.end(); i++) if (marker[i]) clash = true;
            for (int[] ch : chips) if (m.start() < ch[1] && m.end() > ch[0]) clash = true;
            if (clash) continue;
            int as = ls + pos + m.start(), ae = ls + pos + m.end();
            Seg s = new Seg();
            s.kind = CHECK_K;
            s.s = as;
            s.e = ae;
            s.checked = m.group(1) != null && !m.group(1).equals(" ");
            s.w = 22;
            s.style = style[m.start()] & S_SMALL;
            int at = 0;
            while (at < chips.size() && chips.get(at)[0] < m.start()) at++;
            chips.add(at, new int[]{m.start(), m.end()});
            chipSegs.add(at, s);
        }
        // Nummern der Checkboxen in Textreihenfolge
        for (Seg s : chipSegs) if (s.kind == CHECK_K) s.ord = checks[0]++;
        int i = 0, ci = 0;
        while (i < n) {
            if (ci < chips.size() && chips.get(ci)[0] == i) {
                segs.add(chipSegs.get(ci));
                i = chips.get(ci)[1];
                ci++;
                continue;
            }
            int limit = ci < chips.size() ? chips.get(ci)[0] : n;
            if (marker[i]) {
                Seg s = new Seg();
                s.kind = MARK;
                s.s = ls + pos + i;
                s.e = s.s + 1;
                s.text = c.substring(i, i + 1);
                s.style = style0;
                int as = ls + pos + spanStart[i], ae = ls + pos + spanOf[i];
                boolean editing = caret >= 0 && caret >= as && caret <= ae;
                s.w = editing ? u.width(s.text, font(style0, base)) : 0;
                segs.add(s);
                i++;
                continue;
            }
            boolean sp = c.charAt(i) == ' ';
            int j = i + 1;
            while (j < limit && !marker[j] && (c.charAt(j) == ' ') == sp && style[j] == style[i]) j++;
            Seg s = new Seg();
            s.kind = TEXT;
            s.style = style[i];
            s.text = c.substring(i, j);
            s.s = ls + pos + i;
            s.e = ls + pos + j;
            s.w = u.width(s.text, font(s.style, base));
            segs.add(s);
            i = j;
        }
    }

    private static Seg chip(Ui u, Matcher tm, Resolver r) {
        Seg c = new Seg();
        if (tm.group(1) != null) {
            String[] res = r == null ? null : r.resolve(tm.group(1));
            if (res == null) return null;
            c.kind = ITEM;
            c.icon = res[0];
            c.name = res[1];
            c.count = tm.group(2) != null ? tm.group(2) : tm.group(3);
            c.text = c.count != null ? "×" + group(c.count) : c.name;
            double w = 6 + 16 + 5 + u.width(c.text, chipFont()) + 8;
            if (c.count != null) w += u.width(c.name, chipSmall()) + 5;
            c.w = w;
        } else if (tm.group(4) != null) {
            c.kind = MENTION;
            c.text = "@" + tm.group(4);
            c.w = u.width(c.text, chipFont()) + 14;
        } else if (tm.group(6) != null) {
            c.kind = POS;
            c.name = tm.group(6) + " " + tm.group(7) + " " + tm.group(8); // zum Kopieren
            c.text = tm.group(6) + " · " + tm.group(7) + " · " + tm.group(8);
            String d = tm.group(9);
            c.sub = d == null ? null : switch (d) {
                case "nether" -> "Nether";
                case "end" -> "The End";
                default -> "Overworld";
            };
            c.icon = d == null ? "overworld" : d;
            c.w = 8 + 12 + 5 + u.width(c.text, chipFont()) + 9 + (c.sub != null ? u.width(c.sub, chipSmall()) + 6 : 0);
        } else {
            c.kind = LINK;
            String key = tm.group(5).strip();
            String[] res = r == null ? null : r.link(key);
            c.name = key;
            c.text = res != null ? res[1] : key.contains("/") ? key.substring(key.lastIndexOf('/') + 1).replaceAll("\\.json$", "") : key;
            c.sub = res != null && res.length > 2 ? res[2] : null;
            c.w = 8 + 12 + 5 + u.width(c.text, chipFont()) + 9 + (c.sub != null ? u.width(c.sub, chipSmall()) + 6 : 0);
        }
        return c;
    }

    // ------------------------------------------------------------------ Cursor ↔ Position

    /** Zeile, in der der Cursor steht. */
    public static int lineOf(List<Line> lines, int idx) {
        for (int i = 0; i < lines.size(); i++) {
            Line l = lines.get(i);
            boolean lastOfHard = i == lines.size() - 1 || lines.get(i + 1).src != l.src;
            if (idx >= l.s && (idx < l.e || (lastOfHard && idx <= l.e))) return i;
        }
        return lines.isEmpty() ? 0 : lines.size() - 1;
    }

    /** x des Cursors in seiner Zeile. */
    public static double caretX(Ui u, List<Line> lines, int idx, Font base) {
        if (lines.isEmpty()) return 0;
        Line l = lines.get(lineOf(lines, idx));
        double x = l.indent;
        for (Seg s : l.segs) {
            if (idx <= s.s) return s.x;
            if (idx < s.e) {
                if (s.kind == TEXT) return s.x + u.width(s.text.substring(0, Math.min(s.text.length(), idx - s.s)), font(s.style, base));
                return s.x + s.w;
            }
            x = s.x + s.w;
        }
        return x;
    }

    /** Index im Rohtext an Stelle x in Zeile li. */
    public static int indexAt(Ui u, List<Line> lines, int li, double x, Font base) {
        if (lines.isEmpty()) return 0;
        li = Math.max(0, Math.min(lines.size() - 1, li));
        Line l = lines.get(li);
        int best = l.s;
        double bestD = Double.MAX_VALUE;
        for (Seg s : l.segs) {
            if (s.kind == TEXT) {
                Font f = font(s.style, base);
                for (int k = 0; k <= s.text.length(); k++) {
                    double cx = s.x + u.width(s.text.substring(0, k), f);
                    double d = Math.abs(cx - x);
                    if (d < bestD) {
                        bestD = d;
                        best = s.s + k;
                    }
                }
            } else {
                double d0 = Math.abs(s.x - x), d1 = Math.abs(s.x + s.w - x);
                if (d0 < bestD) {
                    bestD = d0;
                    best = s.s;
                }
                if (d1 < bestD) {
                    bestD = d1;
                    best = s.e;
                }
            }
        }
        if (l.segs.isEmpty()) best = l.s;
        return Math.min(best, l.e);
    }

    /** Zeile unter y. */
    public static int lineAtY(List<Line> lines, double y) {
        for (int i = 0; i < lines.size(); i++) if (y < lines.get(i).y + lines.get(i).h) return i;
        return Math.max(0, lines.size() - 1);
    }

    // ------------------------------------------------------------------ Hilfen

    /** 3000 → 3,000 */
    public static String group(String n) {
        try {
            return String.format(java.util.Locale.ROOT, "%,d", Long.parseLong(n));
        } catch (Exception e) {
            return n;
        }
    }

    /** Lesbare Fassung (für Pins, Suche, Ziehen): Platzhalter werden zu „×3,000 Cobblestone“, Markierungen fallen weg. */
    public static String plain(String body, Resolver r) {
        Matcher tm = TOKEN.matcher(body);
        StringBuilder sb = new StringBuilder();
        while (tm.find()) {
            String rep = tm.group();
            if (tm.group(1) != null) {
                String[] res = r == null ? null : r.resolve(tm.group(1));
                if (res != null) {
                    String cnt = tm.group(2) != null ? tm.group(2) : tm.group(3);
                    rep = cnt != null ? "×" + group(cnt) + " " + res[1] : res[1];
                }
            } else if (tm.group(5) != null) {
                String[] res = r == null ? null : r.link(tm.group(5).strip());
                rep = "→ " + (res != null ? res[1] : tm.group(5));
            }
            tm.appendReplacement(sb, Matcher.quoteReplacement(rep));
        }
        tm.appendTail(sb);
        String s = sb.toString();
        s = BOLD.matcher(s).replaceAll("$1");
        s = ITALIC.matcher(s).replaceAll("$1");
        s = s.replaceAll("(?m)^\\s*-#\\s", "").replaceAll("(?m)^\\s*\\[( |x|X)?\\]\\s", "☐ ");
        return s.replaceAll("\\n", " · ");
    }

    /** Fortsetzung eines Stichpunkts/einer Liste für die nächste Zeile ("- ", "[ ] ", "3. "); "" = keine Liste. */
    public static String continuePrefix(String line) {
        int lead = 0;
        while (lead < line.length() && line.charAt(lead) == ' ') lead++;
        String c = line.substring(lead), ind = " ".repeat(lead);
        Matcher m;
        if ((m = CHECK.matcher(c)).find()) return ind + "[ ] ";
        if ((m = BULLET.matcher(c)).find()) return ind + c.charAt(0) + " ";
        if ((m = NUMBER.matcher(c)).find()) return ind + (Integer.parseInt(m.group(1)) + 1) + ". ";
        if ((m = SUBTEXT.matcher(c)).find()) return ind + "-# ";
        return "";
    }

    /** Länge des Listen-Präfixes einer Zeile (0 = keins). */
    public static int prefixLength(String line) {
        int lead = 0;
        while (lead < line.length() && line.charAt(lead) == ' ') lead++;
        String c = line.substring(lead);
        Matcher m;
        if ((m = CHECK.matcher(c)).find() || (m = BULLET.matcher(c)).find() || (m = NUMBER.matcher(c)).find() || (m = SUBTEXT.matcher(c)).find()) return lead + m.end();
        return 0;
    }
}
