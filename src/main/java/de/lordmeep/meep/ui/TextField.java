package de.lordmeep.meep.ui;

import java.awt.Font;

/**
 * Zustand eines einzeiligen Textfelds (reines Java): Text, Cursor, Auswahl. Gezeichnet wird es mit
 * {@link Ui#textField}; Tastatur und Maus leitet der Screen weiter.
 */
public final class TextField {

    public String text = "";
    public int caret, anchor;
    public int maxLength = 256;
    public String placeholder = "";
    public boolean focused;
    public long blinkStart;

    /** Mehrzeilig (Shift+Enter fügt einen Umbruch ein, gezeichnet mit {@link Ui#textArea}). */
    public boolean multiline;
    /** Mehrzeilig: Enter macht (wie Shift+Enter) eine neue Zeile statt abzuschicken. */
    public boolean enterNewline;

    /** Abbildung Maus ↔ Cursor für formatierte Felder (gesetzt beim Zeichnen). */
    public interface Mapper {
        int indexAt(double vx, double vy);

        /** Cursor eine Zeile hoch (-1) / runter (1); -1 = geht nicht. */
        int vertical(int caret, int dir);
    }

    public Mapper mapper;

    /** Shift+Enter: neue Zeile – Stichpunkte, Nummern und Checkboxen werden fortgesetzt; leerer Punkt beendet die Liste. */
    public void newline() {
        int ls = text.lastIndexOf('\n', Math.max(0, caret - 1)) + 1;
        if (caret == 0) ls = 0;
        int le = text.indexOf('\n', caret);
        if (le < 0) le = text.length();
        String line = text.substring(ls, le);
        int pl = RichText.prefixLength(line);
        if (pl > 0 && line.substring(pl).isBlank() && caret >= ls + pl && !hasSelection()) {
            text = text.substring(0, ls) + text.substring(ls + pl);
            caret = anchor = ls;
            touch();
            return;
        }
        insert("\n" + RichText.continuePrefix(line));
    }

    // Vom letzten Zeichnen (für Mausklicks)
    double drawX, scroll;
    Font drawFont;
    // mehrzeilig: Zeilenanfänge (Index im Text) und Lage
    int[] lineStarts;
    double drawY, lineH, vscroll;

    public TextField() {
    }

    public TextField(String text, String placeholder, int maxLength) {
        this.maxLength = maxLength;
        this.placeholder = placeholder;
        setText(text);
    }

    public void setText(String t) {
        text = t == null ? "" : t.length() > maxLength ? t.substring(0, maxLength) : t;
        caret = anchor = text.length();
        touch();
    }

    public String value() {
        return text;
    }

    public boolean hasSelection() {
        return caret != anchor;
    }

    public int selStart() {
        return Math.min(caret, anchor);
    }

    public int selEnd() {
        return Math.max(caret, anchor);
    }

    public String selected() {
        return text.substring(selStart(), selEnd());
    }

    public void touch() {
        blinkStart = System.currentTimeMillis();
    }

    public boolean caretVisible(long now) {
        return ((now - blinkStart) / 530) % 2 == 0;
    }

    // ---------- Bearbeiten ----------

    public void insert(String s) {
        StringBuilder clean = new StringBuilder();
        s.codePoints().forEach(cp -> {
            if (cp == '\n' && multiline) clean.append('\n');
            else if (cp == '\r' && multiline) {
            } else if (cp == '\n' || cp == '\r' || cp == '\t') clean.append(' ');
            else if (cp >= 32 && cp != 127) clean.appendCodePoint(cp);
        });
        String ins = clean.toString();
        String before = text.substring(0, selStart()), after = text.substring(selEnd());
        int room = maxLength - before.length() - after.length();
        if (room <= 0) {
            touch();
            return;
        }
        if (ins.length() > room) ins = ins.substring(0, room);
        text = before + ins + after;
        caret = anchor = before.length() + ins.length();
        touch();
    }

    public void backspace(boolean word) {
        if (hasSelection()) {
            insert("");
            return;
        }
        if (caret == 0) return;
        int to = word ? wordLeft(caret) : caret - 1;
        text = text.substring(0, to) + text.substring(caret);
        caret = anchor = to;
        touch();
    }

    public void delete(boolean word) {
        if (hasSelection()) {
            insert("");
            return;
        }
        if (caret >= text.length()) return;
        int to = word ? wordRight(caret) : caret + 1;
        text = text.substring(0, caret) + text.substring(to);
        touch();
    }

    public void left(boolean word, boolean shift) {
        if (hasSelection() && !shift) {
            caret = anchor = selStart();
        } else {
            caret = word ? wordLeft(caret) : Math.max(0, caret - 1);
            if (!shift) anchor = caret;
        }
        touch();
    }

    public void right(boolean word, boolean shift) {
        if (hasSelection() && !shift) {
            caret = anchor = selEnd();
        } else {
            caret = word ? wordRight(caret) : Math.min(text.length(), caret + 1);
            if (!shift) anchor = caret;
        }
        touch();
    }

    public void home(boolean shift) {
        caret = 0;
        if (!shift) anchor = 0;
        touch();
    }

    public void end(boolean shift) {
        caret = text.length();
        if (!shift) anchor = caret;
        touch();
    }

    public void selectAll() {
        anchor = 0;
        caret = text.length();
        touch();
    }

    /** Doppelklick: Wort unter dem Cursor auswählen. */
    public void selectWord() {
        anchor = wordLeft(Math.min(text.length(), caret + 1));
        caret = wordRight(anchor);
        touch();
    }

    private static boolean gap(char ch) {
        return Character.isWhitespace(ch);
    }

    private int wordLeft(int from) {
        int i = from;
        while (i > 0 && gap(text.charAt(i - 1))) i--;
        while (i > 0 && !gap(text.charAt(i - 1))) i--;
        return i;
    }

    private int wordRight(int from) {
        int i = from, n = text.length();
        while (i < n && !gap(text.charAt(i))) i++;
        while (i < n && gap(text.charAt(i))) i++;
        return i;
    }

    // ---------- Maus ----------

    /** Cursor an die Stelle unter vx (virtuelle Pixel) setzen. */
    public void clickAt(Ui u, double vx, boolean shift) {
        caret = indexAt(u, vx);
        if (!shift) anchor = caret;
        touch();
    }

    public void clickAt(Ui u, double vx, double vy, boolean shift) {
        caret = mapper != null ? mapper.indexAt(vx, vy) : multiline && lineStarts != null ? indexAt(u, vx, vy) : indexAt(u, vx);
        if (!shift) anchor = caret;
        touch();
    }

    public void dragTo(Ui u, double vx) {
        caret = indexAt(u, vx);
        touch();
    }

    public void dragTo(Ui u, double vx, double vy) {
        caret = mapper != null ? mapper.indexAt(vx, vy) : multiline && lineStarts != null ? indexAt(u, vx, vy) : indexAt(u, vx);
        touch();
    }

    int lineOf(int idx) {
        if (lineStarts == null) return 0;
        int l = 0;
        for (int i = 0; i < lineStarts.length; i++) if (lineStarts[i] <= idx) l = i;
        return l;
    }

    int lineEnd(int line) {
        if (line + 1 < lineStarts.length) {
            int e = lineStarts[line + 1];
            if (e > 0 && e <= text.length() && (text.charAt(e - 1) == '\n' || text.charAt(e - 1) == ' ')) e--;
            return e;
        }
        return text.length();
    }

    int indexInLine(Ui u, int line, double local) {
        int s = lineStarts[line], e = lineEnd(line);
        if (local <= 0) return s;
        double prev = 0;
        for (int i = s + 1; i <= e; i++) {
            double w = u.width(text.substring(s, i), drawFont);
            if (local < (prev + w) / 2) return i - 1;
            prev = w;
        }
        return e;
    }

    int indexAt(Ui u, double vx, double vy) {
        if (drawFont == null || lineStarts == null) return text.length();
        int line = (int) Math.floor((vy - drawY + vscroll) / lineH);
        line = Math.max(0, Math.min(lineStarts.length - 1, line));
        return indexInLine(u, line, vx - drawX);
    }

    /** Cursor eine Zeile hoch/runter; false = geht nicht (erste/letzte Zeile). */
    public boolean lineMove(Ui u, int dir, boolean shift) {
        if (mapper != null) {
            int n = mapper.vertical(caret, dir);
            if (n < 0) return false;
            caret = n;
            if (!shift) anchor = caret;
            touch();
            return true;
        }
        if (lineStarts == null || drawFont == null) return false;
        int line = lineOf(caret), to = line + dir;
        if (to < 0 || to >= lineStarts.length) return false;
        double x = u.width(text.substring(lineStarts[line], Math.min(caret, text.length())), drawFont);
        caret = indexInLine(u, to, x);
        if (!shift) anchor = caret;
        touch();
        return true;
    }

    int indexAt(Ui u, double vx) {
        if (drawFont == null) return text.length();
        double local = vx - drawX + scroll;
        if (local <= 0) return 0;
        double prev = 0;
        for (int i = 1; i <= text.length(); i++) {
            double w = u.width(text.substring(0, i), drawFont);
            if (local < (prev + w) / 2) return i - 1;
            prev = w;
        }
        return text.length();
    }
}
