package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;

import java.awt.Font;

/** Elemente des Startbildschirms (das Minecraft-Logo zeichnet Vanilla). */
public final class SplashView {

    private SplashView() {
    }

    /** Meep-Logo oben links – genau dort, wo es im Hauptmenü sitzt. */
    public static void logo(Ui u) {
        double x = 28, y = 36;
        u.logoTile(x, y, 46);
        u.wordmark(x + 60, y + 2, Fonts.display(26));
        Font sf = Fonts.inter(Fonts.SEMIBOLD, 11);
        double sx = x + 61;
        for (char ch : "CALM BY DESIGN".toCharArray()) {
            String s = String.valueOf(ch);
            u.text(s, sx, y + 31, sf, c(MUTED));
            sx += u.width(s, sf) + 2;
        }
    }

    /** „PRESS ANY KEY TO START“ mittig auf Höhe y (virtuell). */
    public static void prompt(Ui u, double y) {
        Font f = Fonts.inter(Fonts.BOLD, 15);
        String t = "PRESS ANY KEY TO START";
        double spacing = 3.2, w = 0;
        for (char ch : t.toCharArray()) w += u.width(String.valueOf(ch), f) + spacing;
        w -= spacing;
        double x = (u.f.vw - w) / 2;
        // weicher Schatten für Lesbarkeit auf hellem Panorama
        u.rr(x - 26, y - 8, w + 52, 34, 17, c(0x000000, 0.28f));
        for (char ch : t.toCharArray()) {
            String s = String.valueOf(ch);
            u.text(s, x, y, f, c(0xffffff));
            x += u.width(s, f) + spacing;
        }
    }
}
