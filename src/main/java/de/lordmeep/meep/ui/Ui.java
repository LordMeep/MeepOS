package de.lordmeep.meep.ui;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Composite;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.LinearGradientPaint;
import java.awt.Paint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

import static de.lordmeep.meep.ui.Theme.MUTED;
import static de.lordmeep.meep.ui.Theme.SOFT;
import static de.lordmeep.meep.ui.Theme.TEXT;
import static de.lordmeep.meep.ui.Theme.TEXT_BRIGHT;

/**
 * Der Meep-UI-Baukasten: Zeichen-Grundfunktionen plus fertige Bausteine (Buttons, Navigation, Schalter, Karten …)
 * im Stil der Mockups. Koordinaten sind virtuelle Pixel (Höhe 720). Hover-, Fokus- und Klick-Zustände kommen aus {@link Frame}.
 */
public final class Ui {

    public enum Style { PRIMARY, SECONDARY, GHOST, DANGER }

    public final Graphics2D g;
    public final Frame f;

    /** Transformation beim Erzeugen (virtuelle Einheiten → Pixel); Klickflächen werden relativ dazu abgelegt. */
    private final AffineTransform base;

    public Ui(Graphics2D g, Frame f) {
        this.g = g;
        this.f = f;
        this.base = g.getTransform();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    }

    // =====================================================================================
    // Zustand
    // =====================================================================================

    /** Geglätteter Hover-Wert 0..1 eines Elements. */
    public float hp(String id) {
        return easeOut(f.hoverProg.getOrDefault(id, 0f));
    }

    /** Beim Hovern von {@code id} ändert sich auch dieser Bereich (Tooltip o. Ä.) – immer melden, auch wenn gerade unsichtbar. */
    public void hoverExtent(String id, double x, double y, double w, double h) {
        java.awt.geom.Rectangle2D r = new Rectangle2D.Double(x, y, w, h), old = f.hoverExtents.get(id);
        f.hoverExtents.put(id, old == null ? r : old.createUnion(r));
    }

    public void hit(String id, double x, double y, double w, double h, double radius) {
        Rectangle2D r = new Rectangle2D.Double(x, y, w, h);
        AffineTransform t = g.getTransform();
        if (!t.equals(base)) {
            // z. B. in einer hervorgehobenen (leicht vergrößerten) Karte: Klickfläche dorthin, wo das Element wirklich ist –
            // sonst sitzen Klickwelle und Hover-Fläche ein Stück daneben
            try {
                AffineTransform rel = base.createInverse();
                rel.concatenate(t);
                r = rel.createTransformedShape(r).getBounds2D();
                radius *= Math.sqrt(Math.abs(rel.getDeterminant()));
            } catch (java.awt.geom.NoninvertibleTransformException ignored) {
            }
        }
        f.hits.add(new Frame.Hit(r, id, radius));
    }

    // =====================================================================================
    // Bausteine
    // =====================================================================================

    public void button(String id, double x, double y, double w, double h, String label, Style style, String icon) {
        float p = hp(id);
        Theme.Accent a = Theme.accent();
        double r = Math.min(13, h * 0.3);
        Font font = Fonts.inter(style == Style.PRIMARY ? Fonts.BOLD : Fonts.SEMIBOLD, (float) Math.min(15, h * 0.32));
        int fg;
        switch (style) {
            case PRIMARY -> {
                if (p > 0) shadow(x, y + 2, w, h, r, 0.35f * p, a.c1());
                rr(x, y, w, h, r, lg(x, y, x + w, y + h, mix(a.c1(), lighten(a.c1()), p), mix(a.c2(), lighten(a.c2()), p)));
                fg = a.onAccent();
            }
            case DANGER -> {
                rr(x, y, w, h, r, c(0xf85149, 0.10f + 0.08f * p));
                strokeRr(x, y, w, h, r, c(0xf85149, 0.30f + 0.2f * p));
                fg = 0xff7b72;
            }
            case GHOST -> {
                if (p > 0) rr(x, y, w, h, r, c(0xffffff, 0.06f * p));
                fg = mix(SOFT, TEXT_BRIGHT, p);
            }
            default -> {
                rr(x, y, w, h, r, c(0xffffff, 0.05f + 0.05f * p));
                strokeRr(x, y, w, h, r, c(0xffffff, 0.10f + 0.06f * p));
                fg = mix(TEXT, TEXT_BRIGHT, p);
            }
        }
        double iconSize = icon == null ? 0 : Math.min(18, h * 0.42);
        double gap = label.isEmpty() ? 0 : 8;
        float la = icon == null ? 1f : labelAlpha; // eingeklappte Seitenleiste: nur das Icon, mittig
        double tw = (width(label, font) + (icon == null ? 0 : gap)) * la + (icon == null ? 0 : iconSize);
        double tx = x + (w - tw) / 2;
        if (icon != null) {
            if (icon.equals("play")) Icons.play(g, tx, y + (h - iconSize) / 2, iconSize, c(fg));
            else drawIcon(icon, tx, y + (h - iconSize) / 2, iconSize, c(fg), 2.2f);
            tx += iconSize + gap;
        }
        if (!label.isEmpty() && la > 0.01f) textMid(label, tx, y + h / 2, font, c(fg, la));
        hit(id, x, y, w, h, r);
    }

    /** Eintrag der Seitenleiste. */
    /** Deckkraft der Beschriftung in navItem/navTinted (eingeklappte Seitenleiste: 0). */
    public static float labelAlpha = 1f;

    public void navItem(String id, double x, double y, double w, double h, String icon, String label,
                        boolean active, String badge, boolean badgeAccent) {
        float p = hp(id);
        Theme.Accent a = Theme.accent();
        double shift = active ? 0 : 3 * p;
        if (active) {
            shadow(x, y + 4, w, h, 12, 0.12f, a.c1());
            rr(x, y, w, h, 12, lg(x, y, x + w, y + h, alpha(a.c1(), 0.22f), alpha(a.c2(), 0.20f)));
            strokeRr(x, y, w, h, 12, c(lighten(a.c1()), 0.38f));
        } else if (p > 0) {
            rr(x, y, w, h, 12, c(0xffffff, 0.05f * p));
        }
        int fg = active ? TEXT_BRIGHT : mix(SOFT, TEXT_BRIGHT, p);
        int iconColor = active ? lighten(a.c1()) : fg;
        double cx = x + 16 + shift;
        if (icon != null) {
            drawIcon(icon, cx, y + (h - 20) / 2, 20, c(iconColor), 1.8f);
            cx += 34;
        }
        if (labelAlpha > 0.01f) textMid(label, cx, y + h / 2, Fonts.inter(Fonts.SEMIBOLD, 15), c(fg, labelAlpha));
        if (badge != null && labelAlpha > 0.6f) {
            Font bf = Fonts.inter(badgeAccent ? Fonts.BOLD : Fonts.REGULAR, badgeAccent ? 10.5f : 12f);
            double bw = width(badge, bf) + (badgeAccent ? 16 : 0);
            double bx = x + w - 14 - bw;
            if (badgeAccent) {
                rr(bx, y + h / 2 - 10, bw, 20, 10, lg(bx, 0, bx + bw, 0, lighten(a.c1()), lighten(a.c3())));
                textMid(badge, bx + 8, y + h / 2, bf, c(0x0b0f17));
            } else {
                textMid(badge, bx, y + h / 2, bf, c(Theme.DIM));
            }
        } else if (active) {
            drawIcon("chevron-right", x + w - 30, y + (h - 16) / 2, 16, c(lighten(a.c1())), 2.4f);
        }
        hit(id, x, y, w, h, 12);
    }

    /** Eintrag der Seitenleiste mit dauerhaft getöntem Hintergrund (z. B. Quit in Pastellrot). */
    public void navTinted(String id, double x, double y, double w, double h, String icon, String label, int tint) {
        float p = hp(id);
        double shift = 3 * p;
        int pastel = mix(tint, 0xffffff, 0.35f);
        rr(x, y, w, h, 12, c(pastel, 0.20f + 0.10f * p));
        strokeRr(x, y, w, h, 12, c(pastel, 0.30f + 0.25f * p));
        int fg = mix(mix(tint, 0xffffff, 0.7f), 0xffffff, p * 0.6f);
        double cx = x + 16 + shift;
        if (icon != null) {
            drawIcon(icon, cx, y + (h - 20) / 2, 20, c(fg), 1.8f);
            cx += 34;
        }
        if (labelAlpha > 0.01f) textMid(label, cx, y + h / 2, Fonts.inter(Fonts.SEMIBOLD, 15), c(fg, labelAlpha));
        hit(id, x, y, w, h, 12);
    }

    /** Einzeiliges Textfeld im Meep-Stil. {@code trailing} (optional) steht rechts im Feld, z. B. ein Ping. */
    public void textField(String id, double x, double y, double w, double h, TextField tf, Font font, String trailing, int trailingColor) {
        textField(id, x, y, w, h, tf, font, trailing, trailingColor, 16);
    }

    public void textField(String id, double x, double y, double w, double h, TextField tf, Font font, String trailing, int trailingColor, double padLeft) {
        float p = hp(id);
        Theme.Accent a = Theme.accent();
        double r = 12;
        if (tf.focused) strokeRr(x - 3, y - 3, w + 6, h + 6, r + 3, c(a.c1(), 0.16f));
        rr(x, y, w, h, r, c(0xffffff, tf.focused ? 0.075f : 0.05f + 0.02f * p));
        strokeRr(x, y, w, h, r, tf.focused ? c(lighten(a.c1()), 0.7f) : c(0xffffff, 0.10f + 0.08f * p));

        double tw = 0;
        Font tfnt = Fonts.inter(Fonts.MEDIUM, 12);
        if (trailing != null && !trailing.isEmpty()) {
            tw = width(trailing, tfnt) + 12;
            textMid(trailing, x + w - 14 - tw + 12, y + h / 2, tfnt, c(trailingColor));
        }
        double ix = x + padLeft, iw = w - padLeft - 16 - tw;
        double caretPx = width(tf.text.substring(0, Math.min(tf.caret, tf.text.length())), font);
        if (caretPx - tf.scroll > iw - 4) tf.scroll = caretPx - iw + 4;
        if (caretPx - tf.scroll < 0) tf.scroll = Math.max(0, caretPx - 8);
        if (width(tf.text, font) < iw) tf.scroll = 0;
        tf.drawX = ix;
        tf.drawFont = font;

        Shape oldClip = g.getClip();
        g.clip(new Rectangle2D.Double(ix - 2, y, iw + 4, h));
        double tx = ix - tf.scroll;
        if (tf.focused && tf.hasSelection()) {
            double s0 = width(tf.text.substring(0, tf.selStart()), font), s1 = width(tf.text.substring(0, tf.selEnd()), font);
            rr(tx + s0, y + h * 0.22, s1 - s0, h * 0.56, 4, c(a.c1(), 0.35f));
        }
        if (tf.text.isEmpty()) textMid(tf.placeholder, ix, y + h / 2, font, c(Theme.DIM));
        else textMid(tf.text, tx, y + h / 2, font, c(TEXT_BRIGHT));
        if (tf.focused && tf.caretVisible(f.now == 0 ? System.currentTimeMillis() : f.now)) {
            rr(tx + caretPx, y + h * 0.26, 2, h * 0.48, 1, c(lighten(a.c1())));
        }
        g.setClip(oldClip);
        hit(id, x, y, w, h, r);
    }

    /** Zeilen eines mehrzeiligen Felds: Zeilenanfänge (harte Umbrüche + Wortumbruch). */
    public int[] wrapStarts(String text, Font font, double maxW) {
        List<Integer> starts = new ArrayList<>();
        starts.add(0);
        int lineStart = 0, lastSpace = -1;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\n') {
                starts.add(i + 1);
                lineStart = i + 1;
                lastSpace = -1;
                continue;
            }
            if (ch == ' ') lastSpace = i;
            if (width(text.substring(lineStart, i + 1), font) > maxW && i > lineStart) {
                int br = lastSpace > lineStart ? lastSpace + 1 : i;
                starts.add(br);
                lineStart = br;
                lastSpace = -1;
            }
        }
        int[] out = new int[starts.size()];
        for (int i = 0; i < out.length; i++) out[i] = starts.get(i);
        return out;
    }

    /** Höhe, die ein mehrzeiliges Feld für seinen Text braucht (ohne Rand). */
    public int textAreaLines(TextField tf, Font font, double innerW) {
        return wrapStarts(tf.text, font, innerW).length;
    }

    /** Mehrzeiliges Textfeld. h = sichtbare Höhe; bei mehr Zeilen wird innen gescrollt (Cursor bleibt sichtbar). */
    public void textArea(String id, double x, double y, double w, double h, TextField tf, Font font, double padLeft, double lineH) {
        float p = hp(id);
        Theme.Accent a = Theme.accent();
        double r = 12;
        if (tf.focused) strokeRr(x - 3, y - 3, w + 6, h + 6, r + 3, c(a.c1(), 0.16f));
        rr(x, y, w, h, r, c(0xffffff, tf.focused ? 0.075f : 0.05f + 0.02f * p));
        strokeRr(x, y, w, h, r, tf.focused ? c(lighten(a.c1()), 0.7f) : c(0xffffff, 0.10f + 0.08f * p));
        double ix = x + padLeft, iw = w - padLeft - 14;
        int[] starts = wrapStarts(tf.text, font, iw);
        double padTop = (Math.min(h, 40) - lineH) / 2;
        double innerH = h - padTop * 2;
        int cl = 0;
        for (int i = 0; i < starts.length; i++) if (starts[i] <= tf.caret) cl = i;
        double caretTop = cl * lineH;
        if (caretTop - tf.vscroll > innerH - lineH) tf.vscroll = caretTop - innerH + lineH;
        if (caretTop - tf.vscroll < 0) tf.vscroll = caretTop;
        tf.vscroll = Math.max(0, Math.min(Math.max(0, starts.length * lineH - innerH), tf.vscroll));
        tf.drawX = ix;
        tf.drawY = y + padTop;
        tf.drawFont = font;
        tf.lineStarts = starts;
        tf.lineH = lineH;
        tf.scroll = 0;
        Shape oldClip = g.getClip();
        g.clip(new Rectangle2D.Double(ix - 2, y + 2, iw + 4, h - 4));
        if (tf.text.isEmpty()) textMid(tf.placeholder, ix, y + padTop + lineH / 2, font, c(Theme.DIM));
        for (int i = 0; i < starts.length; i++) {
            int s0 = starts[i], e0 = i + 1 < starts.length ? starts[i + 1] : tf.text.length();
            String line = tf.text.substring(s0, e0).replace("\n", "");
            double ly = y + padTop + i * lineH - tf.vscroll;
            if (ly + lineH < y || ly > y + h) continue;
            if (tf.focused && tf.hasSelection()) {
                int a0 = Math.max(tf.selStart(), s0), a1 = Math.min(tf.selEnd(), s0 + line.length());
                if (a1 > a0) {
                    double sx0 = width(tf.text.substring(s0, a0), font), sx1 = width(tf.text.substring(s0, a1), font);
                    rr(ix + sx0, ly + 2, sx1 - sx0, lineH - 4, 4, c(a.c1(), 0.35f));
                }
            }
            textMid(line, ix, ly + lineH / 2, font, c(TEXT_BRIGHT));
        }
        if (tf.focused && tf.caretVisible(f.now == 0 ? System.currentTimeMillis() : f.now)) {
            int s0 = starts[cl];
            double cx = width(tf.text.substring(s0, Math.min(tf.caret, tf.text.length())), font);
            double ly = y + padTop + cl * lineH - tf.vscroll;
            rr(ix + cx, ly + lineH * 0.18, 2, lineH * 0.64, 1, c(lighten(a.c1())));
        }
        g.setClip(oldClip);
        hit(id, x, y, w, h, r);
    }

    private static Ui measurer;

    /** Ui ohne Zeichenfläche – nur zum Messen von Textbreiten (z. B. für Mausklicks in Textfelder). */
    public static Ui measurer() {
        if (measurer == null) {
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            measurer = new Ui(img.createGraphics(), new Frame());
        }
        return measurer;
    }

    public void toggle(String id, double x, double y, boolean on) {
        float p = hp(id);
        Theme.Accent a = Theme.accent();
        double w = 42, h = 24;
        if (on) rr(x, y, w, h, h / 2, lg(x, y, x + w, y + h, a.c1(), a.c2()));
        else rr(x, y, w, h, h / 2, c(0xffffff, 0.12f + 0.05f * p));
        double kx = on ? x + w - 21 : x + 3;
        g.setPaint(c(TEXT_BRIGHT));
        g.fill(new Ellipse2D.Double(kx, y + 3, 18, 18));
        hit(id, x, y, w, h, h / 2);
    }

    public void swatch(String id, double x, double y, double size, Theme.Accent accent, boolean selected) {
        float p = hp(id);
        double grow = 2 * p;
        if (selected) {
            g.setPaint(c(lighten(accent.c1()), 0.35f));
            g.fill(new Ellipse2D.Double(x - 5, y - 5, size + 10, size + 10));
        }
        g.setPaint(lg(x, y, x + size, y + size, accent.c1(), accent.c2(), accent.c3()));
        g.fill(new Ellipse2D.Double(x - grow, y - grow, size + grow * 2, size + grow * 2));
        if (selected) {
            g.setStroke(new BasicStroke(2f));
            g.setPaint(c(TEXT_BRIGHT));
            g.draw(new Ellipse2D.Double(x - 1, y - 1, size + 2, size + 2));
        }
        hit(id, x - 4, y - 4, size + 8, size + 8, size / 2 + 4);
    }

    public void avatar(double x, double y, double size, String name, int c1, int c2) {
        // Skin-Kopf, sobald geladen – bis dahin der Anfangsbuchstabe
        java.awt.image.BufferedImage face = de.lordmeep.meep.data.HeadCache.get(null, name);
        if (face != null) {
            rr(x, y, size, size, size * 0.28, c(0x0d1117));
            de.lordmeep.meep.data.HeadCache.draw(g, face, x, y, size, size * 0.28);
            return;
        }
        rr(x, y, size, size, size * 0.28, lg(x, y, x + size, y + size, c1, c2));
        if (name != null && !name.isEmpty()) {
            Font fnt = Fonts.inter(Fonts.BOLD, (float) (size * 0.44));
            String l = name.substring(0, 1).toUpperCase();
            textMid(l, x + size / 2 - width(l, fnt) / 2, y + size / 2, fnt, c(0xffffff));
        }
    }

    /** Logo-Kachel mit Würfel. */
    public void logoTile(double x, double y, double size) {
        Theme.Accent a = Theme.accent();
        shadow(x, y + 6, size, size, size * 0.28, 0.35f, a.c2());
        rr(x, y, size, size, size * 0.28, lg(x, y, x + size, y + size, a.c1(), a.c2(), a.c3()));
        Icons.meepOS(g, x, y, size);
    }

    /** Schriftzug „MeepOS“ („OS“ in der Akzentfarbe). Gibt die Breite zurück. */
    public double wordmark(double x, double y, Font f) {
        double w = text("Meep", x, y, f, c(TEXT_BRIGHT));
        return w + text("OS", x + w + 1, y, f, c(lighten(Theme.accent().c1())));
    }

    /** Halbtransparentes Glas-Panel (Karten über dem Hintergrund). */
    public void glass(double x, double y, double w, double h, double r) {
        rr(x, y, w, h, r, c(0x0d1117, 0.80f));
        strokeRr(x, y, w, h, r, c(0xffffff, 0.09f));
    }

    public void label(String t, double x, double y) {
        label(t, x, y, c(MUTED));
    }

    public void label(String t, double x, double y, java.awt.Paint paint) {
        Font fnt = Fonts.inter(Fonts.SEMIBOLD, 12);
        g.setFont(fnt);
        g.setPaint(paint);
        FontMetrics fm = g.getFontMetrics();
        double cx = x;
        for (char ch : t.toCharArray()) {
            String s = String.valueOf(ch);
            g.drawString(s, (float) cx, (float) (y + fm.getAscent() * 0.78));
            cx += fm.getStringBounds(s, g).getWidth() + 1.0;
        }
    }

    // ---------- Karten mit Hover-Fokus ----------

    private record Focus(double x, double y, double w, double h, double r, float e, AffineTransform saved, int card) {}

    private final ArrayDeque<Focus> focusStack = new ArrayDeque<>();

    /** Karte beginnen: unter der Maus wächst sie leicht, bekommt Schatten und Akzentrand; andere dimmen. */
    public void beginCard(String id, double x, double y, double w, double h, double r) {
        f.cards.add(new Frame.Hit(new Rectangle2D.Double(x, y, w, h), id, r));
        f.cardHitsEnd.add(Integer.MAX_VALUE);
        float e = easeOut(f.focusProg.getOrDefault(id, 0f));
        AffineTransform saved = g.getTransform();
        if (e > 0.001f) {
            // „Reduced motion“: kein Vergrößern, Leuchtrand und Abdunkeln bleiben
            double sc = Theme.reducedMotion ? 1 : 1 + Math.min(0.035, 12.0 / Math.max(w, h)) * e;
            double cx = x + w / 2, cy = y + h / 2;
            g.translate(cx, cy);
            g.scale(sc, sc);
            g.translate(-cx, -cy);
            shadow(x, y + 8 * e, w, h, r, 0.30f * e, 0x000000);
        }
        focusStack.push(new Focus(x, y, w, h, r, e, saved, f.cards.size() - 1));
    }

    public void endCard() {
        Focus fo = focusStack.pop();
        if (fo.card() >= 0 && fo.card() < f.cardHitsEnd.size()) f.cardHitsEnd.set(fo.card(), f.hits.size());
        Theme.Accent a = Theme.accent();
        if (fo.e() > 0.001f) {
            rr(fo.x(), fo.y(), fo.w(), fo.h(), fo.r(), lg(0, fo.y(), 0, fo.y() + fo.h() * 0.6, alpha(0xffffff, 0.04f * fo.e()), alpha(0xffffff, 0f)));
            g.setStroke(new BasicStroke(1.5f));
            g.setPaint(lg(fo.x(), fo.y(), fo.x() + fo.w(), fo.y() + fo.h(), alpha(lighten(a.c1()), 0.6f * fo.e()), alpha(a.c3(), 0.25f * fo.e())));
            g.draw(new RoundRectangle2D.Double(fo.x() + 0.75, fo.y() + 0.75, fo.w() - 1.5, fo.h() - 1.5, fo.r() * 2, fo.r() * 2));
        }
        float dim = Math.max(0f, easeOut(f.focusMax) - fo.e());
        if (dim > 0.001f) rr(fo.x(), fo.y(), fo.w(), fo.h(), fo.r(), c(0x05070b, 0.30f * dim));
        g.setTransform(fo.saved());
    }

    // ---------- Klickwellen ----------

    public void drawRipples() {
        if (!Theme.ripples || f.ripples.isEmpty()) return;
        Shape keep = g.getClip();
        for (Frame.Ripple r : f.ripples) {
            float p = (f.now - r.start()) / (float) Frame.RIPPLE_MS;
            if (p < 0f || p >= 1f) continue;
            g.setClip(keep);
            if (r.clip() == null) {
                waterDrop(r, p);
                continue;
            }
            // Das Element dort, wo es jetzt ist (gescrollt, gewachsen, geschrumpft) – die Welle wandert mit
            Frame.Hit now = current(r.clip());
            if (now == null) continue;
            Rectangle2D o = r.clip().rect(), cr = now.rect();
            double fx = o.getWidth() > 0 ? (r.x() - o.getMinX()) / o.getWidth() : 0.5, fy = o.getHeight() > 0 ? (r.y() - o.getMinY()) / o.getHeight() : 0.5;
            double px = cr.getMinX() + fx * cr.getWidth(), py = cr.getMinY() + fy * cr.getHeight();
            r = new Frame.Ripple(px, py, r.start(), now);
            java.awt.geom.Area area = new java.awt.geom.Area(new RoundRectangle2D.Double(cr.getX(), cr.getY(), cr.getWidth(), cr.getHeight(), now.radius() * 2, now.radius() * 2));
            // Liegt jetzt etwas anderes über der Stelle (Dialog, Menü …), ist die Welle vorbei – Knöpfe im Element selbst zählen nicht
            Frame.Hit top = f.hitAt(r.x(), r.y());
            if (top != null && top != now && !cr.contains(top.rect())) continue;
            for (Object[] oc : f.occluders) {
                Rectangle2D orr = (Rectangle2D) oc[0];
                if (orr.intersects(cr) && !cr.contains(orr)) area.subtract(new java.awt.geom.Area(orr));
            }
            if (area.isEmpty()) continue;
            g.clip(area);
            double dx = Math.max(r.x() - cr.getMinX(), cr.getMaxX() - r.x());
            double dy = Math.max(r.y() - cr.getMinY(), cr.getMaxY() - r.y());
            double rad = (Math.sqrt(dx * dx + dy * dy) + 4) * easeOut(Math.min(1f, p * 1.25f));
            float al = 0.26f * (1f - p) * (1f - p);
            g.setPaint(c(0xffffff, 0.07f * (1f - p)));
            g.fill(cr);
            g.setPaint(new RadialGradientPaint(new Point2D.Double(r.x(), r.y()), (float) Math.max(1, rad), new float[]{0f, 0.85f, 1f},
                    new Color[]{c(0xffffff, al * 0.55f), c(0xffffff, al), c(0xffffff, 0f)}));
            g.fill(new Ellipse2D.Double(r.x() - rad, r.y() - rad, rad * 2, rad * 2));
        }
        g.setClip(keep);
    }

    /** Aktuelle Klickfläche mit derselben id (die zuletzt gezeichnete, wie beim Klicken); null wenn weg. */
    private Frame.Hit current(Frame.Hit was) {
        for (int i = f.hits.size() - 1; i >= 0; i--) if (f.hits.get(i).id().equals(was.id())) return f.hits.get(i);
        return null;
    }

    private void waterDrop(Frame.Ripple r, float p) {
        for (int ring = 0; ring < 2; ring++) {
            float q = (p - ring * 0.18f) / (1f - ring * 0.18f);
            if (q <= 0f || q >= 1f) continue;
            double rad = 4 + 46 * easeOut(q) * (ring == 0 ? 1.0 : 0.7);
            g.setStroke(new BasicStroke((float) (2.2 * (1 - q) + 0.6)));
            g.setPaint(c(0xffffff, (ring == 0 ? 0.30f : 0.18f) * (1f - q) * (1f - q)));
            g.draw(new Ellipse2D.Double(r.x() - rad, r.y() - rad, rad * 2, rad * 2));
        }
        if (p < 0.35f) {
            float d = 1f - p / 0.35f;
            double dr = 3 + 3 * d;
            g.setPaint(c(0xffffff, 0.22f * d));
            g.fill(new Ellipse2D.Double(r.x() - dr, r.y() - dr, dr * 2, dr * 2));
        }
    }

    // =====================================================================================
    // Grundfunktionen
    // =====================================================================================

    public void drawIcon(String name, double x, double y, double size, Paint paint, float width) {
        Icons.stroke(g, name, x, y, size, paint, width);
    }

    public void rr(double x, double y, double w, double h, double r, Paint p) {
        g.setPaint(p);
        g.fill(new RoundRectangle2D.Double(x, y, w, h, r * 2, r * 2));
    }

    public void strokeRr(double x, double y, double w, double h, double r, Paint p) {
        g.setPaint(p);
        g.setStroke(new BasicStroke(1f));
        g.draw(new RoundRectangle2D.Double(x + 0.5, y + 0.5, w - 1, h - 1, r * 2, r * 2));
    }

    /** Weicher Schatten aus mehreren Lagen. */
    /** Scroll-Wert einer Leiste, die gerade mit der Maus gezogen wird (sonst unverändert). */
    public double scrollFor(String id, double scroll) {
        Double v = f.barSet.remove(id);
        return v != null ? v : scroll;
    }

    /**
     * Scrollleiste am rechten Rand (x = linke Kante der schmalen Leiste). Beim Drüberfahren breiter; ziehen oder in die
     * Spur klicken scrollt. inverted: scroll 0 = unten (Konsole).
     */
    public void scrollbar(String id, double x, double top, double viewH, double contentH, double scroll, double max, double baseW, boolean inverted) {
        if (max <= 0) return;
        String hid = "scrollbar:" + id;
        double barH = Math.max(36, viewH * viewH / contentH);
        double t = Math.max(0, Math.min(1, scroll / max));
        if (inverted) t = 1 - t;
        boolean drag = hid.equals(f.barDrag);
        float p = drag ? 1f : hp(hid);
        double w = baseW + (9 - baseW) * p;
        double bx = x + baseW - w; // rechte Kante bleibt stehen
        double barY = top + (viewH - barH) * t;
        if (p > 0) rr(bx, top, w, viewH, w / 2, c(0xffffff, 0.05f * p));
        rr(bx, barY, w, barH, w / 2, c(0xffffff, drag ? 0.5f : 0.18f + 0.17f * p));
        hit(hid, x + baseW - 16, top, 20, viewH, 4);
        f.bars.put(hid, new double[]{top, viewH, barH, max, scroll, inverted ? 1 : 0});
    }

    public void shadow(double x, double y, double w, double h, double r, float strength, int color) {
        for (int i = 5; i >= 1; i--) {
            double s = i * 3;
            rr(x - s, y - s + 2, w + s * 2, h + s * 2, r + s, c(color, strength * 0.09f));
        }
    }

    private static final java.util.Map<Font, Font> FALLBACK = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * Inter kennt z. B. kein Kyrillisch, Griechisch oder CJK. Kann die Schrift den Text nicht darstellen, wird die
     * System-Schrift (logische „SansSerif“, die Windows mit passenden Schriften ergänzt) in gleicher Größe benutzt.
     */
    public static Font forText(Font fnt, String str) {
        if (str == null || str.isEmpty() || fnt.canDisplayUpTo(str) == -1) return fnt;
        Font fb = FALLBACK.computeIfAbsent(fnt, f -> {
            int style = f.isBold() || f.getFontName().toLowerCase(java.util.Locale.ROOT).matches(".*(bold|semi|demi).*") ? Font.BOLD : Font.PLAIN;
            return new Font(Font.SANS_SERIF, style, 12).deriveFont(f.getSize2D());
        });
        int bad = fb.canDisplayUpTo(str);
        if (bad == -1) return fb;
        // Auch die Systemschrift kann es nicht (z. B. Tibetisch, Georgisch, Runen): eine installierte Schrift suchen, die es kann
        Character.UnicodeScript script = Character.UnicodeScript.of(str.codePointAt(bad));
        String family = SCRIPT_FONT.computeIfAbsent(script, sc -> {
            String sample = new String(Character.toChars(str.codePointAt(bad)));
            try {
                for (Font f : java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getAllFonts())
                    if (f.canDisplayUpTo(sample) == -1) return f.getFamily();
            } catch (Throwable ignored) {
            }
            return "";
        });
        if (family.isEmpty()) return fb;
        return new Font(family, fb.getStyle(), 12).deriveFont(fb.getSize2D());
    }

    private static final java.util.Map<Character.UnicodeScript, String> SCRIPT_FONT = new java.util.concurrent.ConcurrentHashMap<>();

    /** Text mit Oberkante bei y; liefert die Breite. */
    public double text(String str, double x, double y, Font fnt, Paint p) {
        Font base = fnt;
        fnt = forText(fnt, str);
        if (fnt != base) {
            // gleiche Grundlinie wie die eigentliche Schrift
            FontMetrics bm = g.getFontMetrics(base);
            g.setFont(fnt);
            g.setPaint(p);
            g.drawString(str, (float) x, (float) (y + bm.getAscent() - bm.getDescent() * 0.35));
            return g.getFontMetrics(fnt).getStringBounds(str, g).getWidth();
        }
        g.setFont(fnt);
        g.setPaint(p);
        FontMetrics fm = g.getFontMetrics();
        g.drawString(str, (float) x, (float) (y + fm.getAscent() - fm.getDescent() * 0.35));
        return fm.getStringBounds(str, g).getWidth();
    }

    /** Text vertikal zentriert auf cy (an der Versalhöhe). */
    public double textMid(String str, double x, double cy, Font fnt, Paint p) {
        double capH = fnt.createGlyphVector(g.getFontRenderContext(), "H").getVisualBounds().getHeight();
        fnt = forText(fnt, str);
        g.setFont(fnt);
        g.setPaint(p);
        FontMetrics fm = g.getFontMetrics();
        g.drawString(str, (float) x, (float) (cy + capH / 2));
        return fm.getStringBounds(str, g).getWidth();
    }

    public double textRight(String str, double right, double y, Font fnt, Paint p) {
        double w = width(str, fnt);
        text(str, right - w, y, fnt, p);
        return w;
    }

    public double width(String str, Font fnt) {
        fnt = forText(fnt, str);
        return g.getFontMetrics(fnt).getStringBounds(str, g).getWidth();
    }

    public String fit(String str, Font fnt, double max) {
        if (width(str, fnt) <= max) return str;
        String t = str;
        while (t.length() > 1 && width(t + "…", fnt) > max) t = t.substring(0, t.length() - 1);
        return t + "…";
    }

    public void withAlpha(float alpha, Runnable r) {
        Composite keep = g.getComposite();
        float base = keep instanceof AlphaComposite ac && ac.getRule() == AlphaComposite.SRC_OVER ? ac.getAlpha() : 1f; // verschachtelt: multiplizieren
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, Math.max(0f, Math.min(1f, alpha * base))));
        r.run();
        g.setComposite(keep);
    }

    // ---------- Farben ----------

    public static Color c(int rgb) {
        return Palette.color(rgb & 0xffffff, 255);
    }

    public static Color c(int rgb, float alpha) {
        return Palette.color(rgb & 0xffffff, Math.round(Math.max(0, Math.min(1, alpha)) * 255));
    }

    public static int alpha(int rgb, float alpha) {
        return (Math.max(1, Math.round(Math.max(0f, Math.min(1f, alpha)) * 255)) << 24) | (rgb & 0xffffff);
    }

    public static int lighten(int rgb) {
        int r = (rgb >> 16) & 0xff, gr = (rgb >> 8) & 0xff, b = rgb & 0xff;
        return ((r + (255 - r) / 4) << 16) | ((gr + (255 - gr) / 4) << 8) | (b + (255 - b) / 4);
    }

    public static int mix(int c0, int c1, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = Math.round(((c0 >> 16) & 0xff) + (((c1 >> 16) & 0xff) - ((c0 >> 16) & 0xff)) * t);
        int gr = Math.round(((c0 >> 8) & 0xff) + (((c1 >> 8) & 0xff) - ((c0 >> 8) & 0xff)) * t);
        int b = Math.round((c0 & 0xff) + ((c1 & 0xff) - (c0 & 0xff)) * t);
        return (r << 16) | (gr << 8) | b;
    }

    /** Linearer Verlauf; Farben ohne Alpha-Byte gelten als deckend. */
    public static Paint lg(double x1, double y1, double x2, double y2, int... colors) {
        if (x1 == x2 && y1 == y2) x2 += 1;
        if (colors.length == 1) return new Color(Palette.argb((colors[0] >>> 24) == 0 ? colors[0] | 0xff000000 : colors[0]), true);
        Color[] cs = new Color[colors.length];
        float[] fr = new float[colors.length];
        for (int i = 0; i < colors.length; i++) {
            cs[i] = new Color(Palette.argb((colors[i] >>> 24) == 0 ? colors[i] | 0xff000000 : colors[i]), true);
            fr[i] = i / (float) (colors.length - 1);
        }
        return new LinearGradientPaint(new Point2D.Double(x1, y1), new Point2D.Double(x2, y2), fr, cs);
    }

    public static float easeOut(float t) {
        t = Math.max(0, Math.min(1, t));
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    public static float easeInOut(float t) {
        t = Math.max(0, Math.min(1, t));
        return t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
    }
}
