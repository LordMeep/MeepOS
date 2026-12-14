package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.DIM;
import static de.lordmeep.meep.ui.Theme.GOOD;
import static de.lordmeep.meep.ui.Theme.MUTED;
import static de.lordmeep.meep.ui.Theme.SOFT;
import static de.lordmeep.meep.ui.Theme.TEXT_BRIGHT;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.BasicStroke;
import java.awt.Font;
import java.awt.Shape;
import java.awt.geom.Arc2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;

/** „Connecting to …“ – Server-Icon mit Ring, Fortschritt in Schritten, Abbrechen, Tipp unten. Reines Java. */
public final class ConnectView {

    public static final String[] STEPS = {"Connecting", "Logging in", "Configuring", "Joining world"};

    public static final class Model {
        public String name = "Server", address = "", letter = "S", detail = "";
        public BufferedImage icon;
        public int gradient1 = 0xfde047, gradient2 = 0xf59e0b;
        public int step;
        public float progress; // 0..1, geglättet
        public long time;      // ms seit Start (Animation)
        public String tip = "";
        public boolean lan;
        public String heading = "CONNECTING TO";
        public boolean steps = true, cancel = true, bar = true, logo;
        public String cancelLabel = "Cancel";
        public String status = "";
    }

    /** Lage des Abbrechen-Buttons (virtuelle Pixel) – der Vanilla-Button wird genau dorthin gelegt. */
    public static double[] cancelRect(double vw) {
        double w = 150, h = 42;
        return new double[]{(vw - w) / 2, 80 + 132 + 28 + 20 + 50 + 26 + 32 + 6 + 36 + 28, w, h};
    }

    private ConnectView() {
    }

    public static void draw(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.55f));
        Theme.Accent a = Theme.accent();
        double cw = 560, x = (vw - cw) / 2, cx = vw / 2, y = 80;

        // Icon mit rotierendem Ring
        double ring = 132, icon = 84;
        double rx = cx - ring / 2, ry = y;
        u.g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        u.g.setPaint(c(0xffffff, 0.08f));
        u.g.draw(new Arc2D.Double(rx + 4, ry + 4, ring - 8, ring - 8, 0, 360, Arc2D.OPEN));
        double ang = (m.time / 4.0) % 360;
        u.g.setPaint(Ui.lg(rx, ry, rx + ring, ry + ring, a.c1(), a.c2(), a.c3()));
        u.g.draw(new Arc2D.Double(rx + 4, ry + 4, ring - 8, ring - 8, -ang, 110, Arc2D.OPEN));
        u.g.setPaint(c(lighten(a.c1()), 0.35f));
        u.g.draw(new Arc2D.Double(rx + 16, ry + 16, ring - 32, ring - 32, ang * 1.4 + 180, 60, Arc2D.OPEN));
        u.g.setStroke(new BasicStroke(1f));
        double ix = cx - icon / 2, iy = ry + (ring - icon) / 2;
        u.shadow(ix, iy + 8, icon, icon, 22, 0.4f, 0x000000);
        if (m.logo) {
            u.logoTile(ix, iy, icon);
        } else if (m.icon != null) {
            Shape old = u.g.getClip();
            u.g.clip(new RoundRectangle2D.Double(ix, iy, icon, icon, 40, 40));
            u.g.drawImage(m.icon, (int) Math.round(ix), (int) Math.round(iy), (int) icon, (int) icon, null);
            u.g.setClip(old);
        } else if (m.lan) {
            u.rr(ix, iy, icon, icon, 20, Ui.lg(ix, iy, ix + icon, iy + icon, 0x34d399, 0x0ea5e9));
            u.drawIcon("lan", ix + 22, iy + 22, 40, c(0x04120e), 2.2f);
        } else {
            u.rr(ix, iy, icon, icon, 20, Ui.lg(ix, iy, ix + icon, iy + icon, m.gradient1, m.gradient2));
            Font lf = Fonts.display(36);
            u.textMid(m.letter, cx - u.width(m.letter, lf) / 2, iy + icon / 2, lf, c(0x1a1200));
        }

        double ty = ry + ring + 28;
        Font lab = Fonts.inter(Fonts.BOLD, 12.5f);
        center(u, m.heading, cx, ty, lab, c(MUTED));
        Font nf = Fonts.display(38);
        String name = u.fit(m.name, nf, cw);
        center(u, name, cx, ty + 20, nf, c(TEXT_BRIGHT));
        center(u, u.fit(m.address, Fonts.inter(Fonts.REGULAR, 13.5f), cw), cx, ty + 70, Fonts.inter(Fonts.REGULAR, 13.5f), c(MUTED));

        // Fortschritt
        double by = ty + 70 + 26 + 32;
        if (m.bar) {
        u.rr(x, by, cw, 6, 3, c(0xffffff, 0.08f));
        double fw = Math.max(12, cw * Math.max(0, Math.min(1, m.progress)));
        u.rr(x, by, fw, 6, 3, Ui.lg(x, 0, x + fw, 0, a.c1(), a.c2(), a.c3()));
        // Glanz, der über den Balken läuft
        double sweep = ((m.time / 1400.0) % 1.0) * (fw + 120) - 60;
        if (sweep > 0 && sweep < fw) u.rr(x + sweep - 20, by, 40, 6, 3, c(0xffffff, 0.35f));
        } else {
            by -= 24;
        }

        double sy = by + 22;
        Font sf = Fonts.inter(Fonts.MEDIUM, 12.5f);
        if (!m.steps) {
            center(u, m.status, cx, sy, sf, c(SOFT));
        } else {
        double segW = cw / STEPS.length;
        for (int i = 0; i < STEPS.length; i++) {
            double sx = x + i * segW;
            String label = i == m.step && !m.detail.isEmpty() ? m.detail : STEPS[i];
            label = u.fit(label, sf, segW - 26);
            int col = i < m.step ? GOOD : i == m.step ? TEXT_BRIGHT : DIM;
            double lw = u.width(label, sf) + 18;
            double lx = sx + (segW - lw) / 2;
            if (i < m.step) u.drawIcon("check", lx, sy, 13, c(GOOD), 2.4f);
            else if (i == m.step) {
                float pulse = (float) (0.55 + 0.45 * Math.sin(m.time / 180.0));
                u.rr(lx + 2, sy + 3, 8, 8, 4, c(lighten(a.c1()), pulse));
            } else u.rr(lx + 3, sy + 4, 6, 6, 3, c(0xffffff, 0.18f));
            u.text(label, lx + 18, sy, sf, c(col));
        }
        }

        if (m.cancel) {
            double[] cr = cancelRect(vw);
            u.button("cancel", cr[0], cr[1], cr[2], cr[3], m.cancelLabel, Ui.Style.SECONDARY, null);
        }

        // Tipp unten
        if (!m.tip.isEmpty()) {
            double tw = cw, th = 64, tx = x, tyy = vh - 40 - th;
            u.glass(tx, tyy, tw, th, 16);
            u.rr(tx + 14, tyy + 12, 40, 40, 12, Ui.lg(tx + 14, tyy + 12, tx + 54, tyy + 52, Ui.alpha(a.c1(), 0.3f), Ui.alpha(a.c3(), 0.35f)));
            u.drawIcon("info", tx + 24, tyy + 22, 20, c(TEXT_BRIGHT), 2f);
            u.text("DID YOU KNOW?", tx + 68, tyy + 14, Fonts.inter(Fonts.BOLD, 11), c(MUTED));
            u.text(u.fit(m.tip, Fonts.inter(Fonts.MEDIUM, 14), tw - 90), tx + 68, tyy + 32, Fonts.inter(Fonts.MEDIUM, 14), c(SOFT));
        }
    }

    private static void center(Ui u, String s, double cx, double y, Font f, java.awt.Paint p) {
        u.text(s, cx - u.width(s, f) / 2, y, f, p);
    }
}
