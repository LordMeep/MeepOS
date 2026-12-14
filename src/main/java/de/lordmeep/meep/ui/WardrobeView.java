package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

/** Kleiderschrank: links die 3D-Vorschau (zeichnet der Screen darüber), rechts Skins und Capes. */
public final class WardrobeView {
    private WardrobeView() {}

    public static final class Item {
        public String name, badge;
        public BufferedImage image;
        public boolean slim, selected, wearing, favorite, main, saved;
    }

    public static final class Model {
        public String tab = "skins";
        public String subtitle = "";
        public List<Item> skins = new ArrayList<>();
        public List<Item> capes = new ArrayList<>();
        public String selName = "", selSub = "";
        public boolean selSlim, selIsSkin = true, selWearing, selCurrent, busy, canApply = true;
        public String applyLabel = "Wear this skin";
        public TextField player, search, rename;
        public boolean renaming, selSaved, selMain;
        public String note;
        public double scroll, maxScroll;
        /** Einblenden beim Öffnen (0..1), während die Figur aus dem Hauptmenü herüberfliegt. */
        public float intro = 1f;
    }

    public static final double LEFT_W = 330;

    /** Rechteck für die 3D-Figur (virtuelle Koordinaten). */
    public static double[] previewBox(double vw, double vh) {
        double w = Math.min(AdvancedView.MAX_W, vw - 96), x = (vw - w) / 2;
        double top = 96, cardH = vh - top - 36;
        double boxH = Math.max(160, cardH - 268);
        double boxW = boxH * 0.62;
        return new double[]{x + LEFT_W / 2 - boxW / 2, top + 24, boxW, boxH};
    }

    public static void draw(Ui u, Model m) {
        double[] p = AdvancedView.page(u, "Main menu", "Wardrobe", m.subtitle);
        if (m.intro >= 1f) body(u, m, p);
        else {
            // leicht von rechts hereingleiten und aufblenden
            float e = m.intro;
            java.awt.geom.AffineTransform at = u.g.getTransform();
            u.g.translate(28 * (1 - e) * (1 - e), 0);
            u.withAlpha(e, () -> body(u, m, p));
            u.g.setTransform(at);
        }
    }

    private static void body(Ui u, Model m, double[] p) {
        double x = p[0], w = p[1], top = p[2];
        double vh = u.f.vh;
        Theme.Accent a = Theme.accent();

        // ---------- links: Vorschau
        double cardH = vh - top - 36;
        u.rr(x, top, LEFT_W, cardH, 18, c(0x0d1117, 0.72f));
        u.strokeRr(x, top, LEFT_W, cardH, 18, c(0xffffff, 0.08f));
        double[] box = previewBox(u.f.vw, vh);
        // Bodenschatten unter der Figur
        u.g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Double(x + LEFT_W / 2, box[1] + box[3] - 4), (float) (box[2] * 0.6),
                new float[]{0f, 1f}, new java.awt.Color[]{c(0x000000, 0.35f), c(0x000000, 0f)}));
        u.g.fill(new java.awt.geom.Ellipse2D.Double(x + LEFT_W / 2 - box[2] * 0.6, box[1] + box[3] - 16, box[2] * 1.2, 24));
        u.hit("figure", box[0], box[1], box[2], box[3], 12);
        u.textMid("Drag to turn around", x + LEFT_W / 2 - u.width("Drag to turn around", Fonts.inter(Fonts.MEDIUM, 11.5f)) / 2,
                box[1] + box[3] + 14, Fonts.inter(Fonts.MEDIUM, 11.5f), c(DIM));

        double iy = box[1] + box[3] + 36;
        Font nf = Fonts.inter(Fonts.SEMIBOLD, 17);
        if (m.selIsSkin && m.selSaved && m.renaming && m.rename != null) {
            u.textField("f:rename", x + 14, iy - 9, LEFT_W - 28, 36, m.rename, nf, null, 0, 10);
        } else if (m.selIsSkin && m.selSaved) {
            String nm = u.fit(m.selName, nf, LEFT_W - 76);
            u.text(nm, x + 20, iy, nf, c(TEXT_BRIGHT));
            double px = x + 20 + u.width(nm, nf) + 8;
            float rp = u.hp("rename");
            u.rr(px, iy - 5, 28, 28, 8, c(0xffffff, 0.03f + 0.07f * rp));
            u.drawIcon("pencil", px + 6, iy + 1, 16, c(rp > 0 ? TEXT_BRIGHT : MUTED), 2f);
            u.hit("rename", px, iy - 5, 28, 28, 8);
        } else u.text(u.fit(m.selName, nf, LEFT_W - 40), x + 20, iy, nf, c(TEXT_BRIGHT));
        u.text(u.fit(m.selSub, Fonts.inter(Fonts.REGULAR, 12.5f), LEFT_W - 40), x + 20, iy + 24, Fonts.inter(Fonts.REGULAR, 12.5f), c(MUTED));
        double by = iy + 52;
        if (m.selIsSkin) {
            // Classic / Slim
            double sw = (LEFT_W - 40) / 2;
            for (int i = 0; i < 2; i++) {
                boolean on = (i == 1) == m.selSlim;
                String id = i == 0 ? "model:classic" : "model:slim";
                float hp = u.hp(id);
                double sx = x + 20 + i * sw;
                u.rr(sx + (i == 0 ? 0 : 3), by, sw - 3, 32, 10, c(on ? a.c1() : 0xffffff, on ? 0.18f : 0.04f + 0.05f * hp));
                if (on) u.strokeRr(sx + (i == 0 ? 0 : 3), by, sw - 3, 32, 10, c(lighten(a.c1()), 0.55f));
                String lab = i == 0 ? "Classic arms" : "Slim arms";
                Font lf = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
                u.textMid(lab, sx + (sw - u.width(lab, lf)) / 2, by + 16, lf, c(on ? TEXT_BRIGHT : SOFT));
                u.hit(id, sx, by, sw, 32, 10);
            }
            by += 44;
        }
        if (m.selWearing) {
            u.rr(x + 20, by, LEFT_W - 40, 44, 12, c(0xffffff, 0.05f));
            u.drawIcon("check", x + 34, by + 12, 18, c(lighten(a.c1())), 2.2f);
            u.text(m.selIsSkin ? "You're wearing this skin" : "You're wearing this cape", x + 60, by + 13, Fonts.inter(Fonts.SEMIBOLD, 13.5f), c(SOFT));
        } else if (m.canApply) {
            final double fby = by;
            if (m.busy) u.withAlpha(0.5f, () -> u.button("noop", x + 20, fby, LEFT_W - 40, 44, "Saving…", Ui.Style.PRIMARY, "refresh"));
            else u.button("apply", x + 20, by, LEFT_W - 40, 44, m.applyLabel, Ui.Style.PRIMARY, m.selIsSkin ? "hanger" : "check");
        }
        if (m.selIsSkin && m.selSaved) {
            double my = by + 52;
            if (m.selMain) {
                u.drawIcon("home", x + 24, my + 9, 17, c(lighten(a.c1())), 2f);
                u.textMid("Main skin · can't be deleted", x + 50, my + 18, Fonts.inter(Fonts.MEDIUM, 12.5f), c(MUTED));
            } else {
                u.button("setmain", x + 20, my, LEFT_W - 40, 36, "Set as main skin", Ui.Style.SECONDARY, "home");
            }
        }

        // ---------- rechts: Reiter
        double rx = x + LEFT_W + 24, rw = w - LEFT_W - 24;
        String[][] tabs = {{"skins", "Skins", "person"}, {"capes", "Capes", "hanger"}};
        double tx = rx;
        for (String[] t : tabs) {
            boolean on = t[0].equals(m.tab);
            String id = "tab:" + t[0];
            float hp = u.hp(id);
            Font tf = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
            double tw = u.width(t[1], tf) + 52;
            u.rr(tx, top, tw, 38, 19, c(on ? a.c1() : 0xffffff, on ? 0.18f : 0.04f + 0.05f * hp));
            if (on) u.strokeRr(tx, top, tw, 38, 19, c(lighten(a.c1()), 0.5f));
            u.drawIcon(t[2], tx + 14, top + 10, 18, c(on ? lighten(a.c1()) : MUTED), 2f);
            u.textMid(t[1], tx + 38, top + 19, tf, c(on ? TEXT_BRIGHT : SOFT));
            u.hit(id, tx, top, tw, 38, 19);
            tx += tw + 8;
        }

        double gy = top + 54;
        if (m.tab.equals("skins") && m.search != null) {
            double sw = Math.min(260, rw - 260);
            if (sw > 120) {
                u.textField("f:search", rx + rw - sw, top, sw, 38, m.search, Fonts.inter(Fonts.MEDIUM, 13f), null, 0, 34);
                u.drawIcon("search", rx + rw - sw + 12, top + 11, 16, c(MUTED), 2f);
            }
        }
        if (m.tab.equals("skins")) {
            // Werkzeugleiste
            double fw = Math.min(300, rw - 330);
            u.textField("f:player", rx, gy, fw, 40, m.player, Fonts.inter(Fonts.MEDIUM, 13.5f), null, 0, 36);
            u.drawIcon("search", rx + 12, gy + 12, 16, c(MUTED), 2f);
            u.button("addplayer", rx + fw + 8, gy, 118, 40, "Add skin", Ui.Style.SECONDARY, "plus");
            u.button("choose", rx + fw + 134, gy, 136, 40, "Choose file", Ui.Style.SECONDARY, "image");
            float fp = u.hp("folder");
            double fx = rx + fw + 278;
            u.rr(fx, gy, 40, 40, 12, c(0xffffff, 0.04f + 0.06f * fp));
            u.strokeRr(fx, gy, 40, 40, 12, c(0xffffff, 0.10f));
            u.drawIcon("folder", fx + 11, gy + 11, 18, c(fp > 0 ? TEXT_BRIGHT : SOFT), 2f);
            u.hit("folder", fx, gy, 40, 40, 12);
            u.text("Type a player name, choose PNG files, drop them onto this window – or put them into the folder.", rx, gy + 48,
                    Fonts.inter(Fonts.REGULAR, 12), c(DIM));
            gy += 72;
        }
        List<Item> items = m.tab.equals("skins") ? m.skins : m.capes;
        String prefix = m.tab.equals("skins") ? "skin:" : "cape:";
        double viewH = vh - gy - 36;
        double cw = 118, ch = m.tab.equals("skins") ? 178 : 168, gap = 14;
        int cols = Math.max(1, (int) ((rw + gap) / (cw + gap)));
        int rows = (items.size() + cols - 1) / cols;
        double contentH = rows * (ch + gap);
        m.maxScroll = Math.max(0, contentH - viewH);
        m.scroll = Math.max(0, Math.min(m.maxScroll, m.scroll));
        Rectangle2D view = new Rectangle2D.Double(rx - 4, gy, rw + 8, viewH);
        u.hit("passive:grid", rx, gy, rw, viewH, 0);
        if (items.isEmpty() && m.note != null) {
            u.text(m.note, rx, gy + 10, Fonts.inter(Fonts.MEDIUM, 13.5f), c(MUTED));
        }
        Shape keep = u.g.getClip();
        u.g.clip(view);
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            double cx = rx + (i % cols) * (cw + gap), cy = gy + (i / cols) * (ch + gap) - m.scroll;
            if (cy + ch < gy || cy > gy + viewH) continue;
            String id = prefix + i;
            float hp = u.hp(id);
            u.rr(cx, cy, cw, ch, 14, c(it.selected ? a.c1() : 0xffffff, it.selected ? 0.16f : 0.035f + 0.05f * hp));
            u.strokeRr(cx, cy, cw, ch, 14, c(it.selected ? lighten(a.c1()) : 0xffffff, it.selected ? 0.6f : 0.08f + 0.08f * hp));
            double ih = ch - 50;
            if (it.image != null) {
                if (m.tab.equals("skins")) drawSkinFront(u, it.image, it.slim, cx + cw / 2, cy + 12, ih - 8);
                else drawCapeFront(u, it.image, cx + cw / 2, cy + 14, ih - 12);
            } else if (it.badge == null || !it.badge.equals("none")) {
                u.drawIcon("hanger", cx + cw / 2 - 16, cy + ih / 2 - 10, 32, c(DIM), 1.6f);
            } else {
                u.drawIcon("ban", cx + cw / 2 - 16, cy + ih / 2 - 10, 32, c(DIM), 1.6f);
            }
            Font lf = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
            String n = u.fit(it.name, lf, cw - 16);
            u.text(n, cx + (cw - u.width(n, lf)) / 2, cy + ch - 38, lf, c(TEXT_BRIGHT));
            String sub = it.wearing ? "Wearing" : it.badge != null && !it.badge.equals("none") ? it.badge : "";
            if (!sub.isEmpty()) {
                Font sf = Fonts.inter(Fonts.MEDIUM, 11);
                u.text(sub, cx + (cw - u.width(sub, sf)) / 2, cy + ch - 20, sf, c(it.wearing ? lighten(a.c1()) : MUTED));
            }
            AdvancedView.hitClipped(u, id, cx, cy, cw, ch, 14, view);
            if (m.tab.equals("skins") && it.saved) {
                // Favorit-Stern oben links: bei Favoriten immer, sonst beim Hovern
                float sp = u.hp("fav:" + i);
                float sv = it.favorite ? 1f : Math.max(Math.max(hp, sp), u.hp("del:" + i));
                if (sv > 0.05f) {
                    u.withAlpha(sv, () -> {
                        u.rr(cx + 6, cy + 6, 26, 26, 8, c(0x000000, 0.35f + 0.25f * sp));
                        u.drawIcon("star", cx + 11, cy + 11, 16, c(it.favorite ? 0xfacc15 : sp > 0 ? TEXT_BRIGHT : SOFT), 2f);
                    });
                }
                AdvancedView.hitClipped(u, "fav:" + i, cx + 6, cy + 6, 26, 26, 8, view);
            }
            if (m.tab.equals("skins") && it.saved && !it.main) {
                // Hover der Karte ODER des Mülleimers hält ihn sichtbar (sonst flackert er)
                float dp = u.hp("del:" + i);
                float vis = Math.max(Math.max(hp, dp), u.hp("fav:" + i));
                if (vis > 0.05f) {
                    u.withAlpha(vis, () -> {
                        u.rr(cx + cw - 32, cy + 6, 26, 26, 8, c(0x000000, 0.35f + 0.25f * dp));
                        u.drawIcon("trash", cx + cw - 27, cy + 11, 16, c(dp > 0 ? 0xff7b72 : SOFT), 2f);
                    });
                }
                AdvancedView.hitClipped(u, "del:" + i, cx + cw - 32, cy + 6, 26, 26, 8, view);
            }
        }
        u.g.setClip(keep);
        if (m.maxScroll > 0) AdvancedView.scrollbar(u, "scrollbar:grid", rx + rw + 6, gy, viewH, contentH, m.scroll, m.maxScroll);
    }

    /** Skin von vorne, flach (Kopf, Körper, Arme, Beine mit zweiter Ebene). */
    public static void drawSkinFront(Ui u, BufferedImage s, boolean slim, double cx, double y, double h) {
        double px = h / 32.0;
        double x0 = cx - 8 * px;
        boolean legacy = s.getHeight() == 32;
        int aw = slim ? 3 : 4;
        Object hint = u.g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        u.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        // Kopf
        part(u, s, 8, 8, 8, 8, x0 + 4 * px, y, px, false);
        // Körper
        part(u, s, 20, 20, 8, 12, x0 + 4 * px, y + 8 * px, px, false);
        // rechter Arm (Bildschirm links)
        part(u, s, 44, 20, aw, 12, x0 + (4 - aw) * px, y + 8 * px, px, false);
        // linker Arm
        if (legacy) part(u, s, 44, 20, aw, 12, x0 + 12 * px, y + 8 * px, px, true);
        else part(u, s, 36, 52, aw, 12, x0 + 12 * px, y + 8 * px, px, false);
        // Beine
        part(u, s, 4, 20, 4, 12, x0 + 4 * px, y + 20 * px, px, false);
        if (legacy) part(u, s, 4, 20, 4, 12, x0 + 8 * px, y + 20 * px, px, true);
        else part(u, s, 20, 52, 4, 12, x0 + 8 * px, y + 20 * px, px, false);
        // zweite Ebene
        double o = px * 0.5;
        part(u, s, 40, 8, 8, 8, x0 + 4 * px - o, y - o, px * 9 / 8, false);
        if (!legacy) {
            part(u, s, 20, 36, 8, 12, x0 + 4 * px, y + 8 * px, px, false);
            part(u, s, 44, 36, aw, 12, x0 + (4 - aw) * px, y + 8 * px, px, false);
            part(u, s, 52, 52, aw, 12, x0 + 12 * px, y + 8 * px, px, false);
            part(u, s, 4, 36, 4, 12, x0 + 4 * px, y + 20 * px, px, false);
            part(u, s, 4, 52, 4, 12, x0 + 8 * px, y + 20 * px, px, false);
        }
        u.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, hint == null ? RenderingHints.VALUE_INTERPOLATION_BILINEAR : hint);
    }

    private static void part(Ui u, BufferedImage s, int sx, int sy, int w, int h, double x, double y, double px, boolean mirror) {
        if (sx + w > s.getWidth() || sy + h > s.getHeight()) return;
        int dx0 = (int) Math.round(x), dy0 = (int) Math.round(y), dx1 = (int) Math.round(x + w * px), dy1 = (int) Math.round(y + h * px);
        if (mirror) u.g.drawImage(s, dx0, dy0, dx1, dy1, sx + w, sy, sx, sy + h, null);
        else u.g.drawImage(s, dx0, dy0, dx1, dy1, sx, sy, sx + w, sy + h, null);
    }

    /** Cape-Rückseite (so, wie andere es sehen). */
    public static void drawCapeFront(Ui u, BufferedImage s, double cx, double y, double h) {
        double scale = s.getWidth() / 64.0; // HD-Capes
        int sx = (int) Math.round(1 * scale), sy = (int) Math.round(1 * scale), sw = (int) Math.round(10 * scale), sh = (int) Math.round(16 * scale);
        double px = h / 16.0;
        double w = 10 * px;
        Object hint = u.g.getRenderingHint(RenderingHints.KEY_INTERPOLATION);
        u.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        int dx0 = (int) Math.round(cx - w / 2), dy0 = (int) Math.round(y);
        u.g.drawImage(s, dx0, dy0, (int) Math.round(dx0 + w), (int) Math.round(dy0 + h), sx, sy, sx + sw, sy + sh, null);
        u.g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, hint == null ? RenderingHints.VALUE_INTERPOLATION_BILINEAR : hint);
    }
}
