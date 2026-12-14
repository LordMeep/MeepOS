package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.BAD;
import static de.lordmeep.meep.ui.Theme.GOOD;
import static de.lordmeep.meep.ui.Theme.MUTED;
import static de.lordmeep.meep.ui.Theme.TEXT_BRIGHT;
import static de.lordmeep.meep.ui.Ui.c;

import java.awt.BasicStroke;
import java.awt.geom.Arc2D;

/** Kleiner Kasten oben rechts, während Ressourcen im Hintergrund neu geladen werden. Reines Java. */
public final class ReloadToastView {

    public static final double W = 300, H = 76;
    public static final int LOADING = 0, DONE = 1, FAILED = 2;

    private ReloadToastView() {
    }

    public static void draw(Ui u, int state, float progress, long time) {
        Theme.Accent a = Theme.accent();
        u.shadow(0, 4, W, H, 16, 0.45f, 0x000000);
        u.rr(0, 0, W, H, 16, c(0x0d1117, 0.94f));
        u.strokeRr(0, 0, W, H, 16, c(0xffffff, 0.10f));

        double ix = 16, iy = 16, is = 44;
        if (state == LOADING) {
            u.g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            u.g.setPaint(c(0xffffff, 0.08f));
            u.g.draw(new Arc2D.Double(ix + 1.5, iy + 1.5, is - 3, is - 3, 0, 360, Arc2D.OPEN));
            u.g.setPaint(Ui.lg(ix, iy, ix + is, iy + is, a.c1(), a.c2(), a.c3()));
            double ang = (time / 3.0) % 360;
            u.g.draw(new Arc2D.Double(ix + 1.5, iy + 1.5, is - 3, is - 3, -ang, 100, Arc2D.OPEN));
            u.g.setStroke(new BasicStroke(1f));
            u.logoTile(ix + 9, iy + 9, 26);
        } else {
            int col = state == DONE ? GOOD : BAD;
            u.rr(ix, iy, is, is, 13, c(col, 0.16f));
            u.drawIcon(state == DONE ? "check" : "alert", ix + 11, iy + 11, 22, c(col), 2.4f);
        }

        String title = state == LOADING ? "Reloading resources" : state == DONE ? "Resources reloaded" : "Reload failed";
        String sub = state == LOADING ? "Applying packs · " + Math.round(progress * 100) + "%"
                : state == DONE ? "Keep playing – all set" : "Switched back to working packs";
        u.text(title, 74, 18, Fonts.inter(Fonts.BOLD, 14), c(TEXT_BRIGHT));
        u.text(sub, 74, 40, Fonts.inter(Fonts.REGULAR, 12), c(MUTED));

        if (state == LOADING) {
            double bx = 74, bw = W - 74 - 18, by = H - 14;
            u.rr(bx, by, bw, 4, 2, c(0xffffff, 0.08f));
            double fw = Math.max(6, bw * Math.max(0, Math.min(1, progress)));
            u.rr(bx, by, fw, 4, 2, Ui.lg(bx, 0, bx + fw, 0, a.c1(), a.c2(), a.c3()));
        }
    }
}
