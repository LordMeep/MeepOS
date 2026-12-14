package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;

/** Kopf der „Progress“-Seite: Zurück, Pfad, Titel und der Umschalter Advancements | Statistics. Aktionen: back, back:crumb, prog:adv, prog:stats. */
public final class ProgressTabs {

    private ProgressTabs() {
    }

    public static void header(Ui u, double x, boolean advancements) {
        Theme.Accent a = Theme.accent();
        float bp = u.hp("back");
        u.rr(x, 28, 40, 40, 20, c(0xffffff, 0.06f + 0.06f * bp));
        u.strokeRr(x, 28, 40, 40, 20, c(0xffffff, 0.10f));
        u.drawIcon("arrow-left", x + 10, 38, 20, c(TEXT), 2f);
        u.hit("back", x, 28, 40, 40, 20);
        Font bf = Fonts.inter(Fonts.MEDIUM, 12.5f);
        double tx = x + 56;
        float cp = u.hp("back:crumb");
        double bw = u.text("Game paused", tx, 26, bf, c(Ui.mix(0x7dd3fc, 0xbae6fd, cp)));
        u.hit("back:crumb", tx - 4, 22, bw + 8, 22, 6);
        double bx = tx + bw + u.text("  /  ", tx + bw, 26, bf, c(DIM));
        u.text("Progress", bx, 26, bf, c(SOFT));
        Font df = Fonts.display(28);
        u.text("Progress", tx, 42, df, c(TEXT_BRIGHT));

        // Umschalter direkt neben dem Titel
        String[][] segs = {{"prog:adv", "Advancements", "trophy"}, {"prog:stats", "Statistics", "pulse"}};
        Font tf = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
        double total = 8;
        for (String[] s : segs) total += u.width(s[1], tf) + 58 + 4;
        double sx = Math.max(tx + u.width("Progress", df), bx + u.width("Progress", bf)) + 28;
        u.rr(sx, 27, total, 42, 13, c(0xffffff, 0.04f));
        u.strokeRr(sx, 27, total, 42, 13, c(0xffffff, 0.08f));
        double px = sx + 4;
        for (String[] s : segs) {
            double w = u.width(s[1], tf) + 58;
            boolean on = s[0].equals("prog:adv") == advancements;
            float hp = u.hp(s[0]);
            if (on) {
                u.rr(px, 31, w, 34, 10, Ui.lg(px, 31, px + w, 31, Ui.alpha(a.c1(), 0.22f), Ui.alpha(a.c2(), 0.18f)));
                u.strokeRr(px, 31, w, 34, 10, c(lighten(a.c1()), 0.45f));
            } else if (hp > 0) u.rr(px, 31, w, 34, 10, c(0xffffff, 0.05f * hp));
            int col = on ? TEXT_BRIGHT : Ui.mix(MUTED, TEXT, hp);
            u.drawIcon(s[2], px + 14, 40, 16, c(col), 2f);
            u.textMid(s[1], px + 38, 48, tf, c(col));
            if (!on) u.hit(s[0], px, 31, w, 34, 10);
            px += w + 4;
        }
    }
}
