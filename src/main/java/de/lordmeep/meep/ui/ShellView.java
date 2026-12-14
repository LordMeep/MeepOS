package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.MUTED;
import static de.lordmeep.meep.ui.Theme.TEXT;
import static de.lordmeep.meep.ui.Ui.c;

/**
 * Seitenleiste der Unterseiten (Multiplayer, Singleplayer, Welt erstellen) – genau wie im Hauptmenü: mit
 * „Compact sidebar“ eine schmale Icon-Leiste, die beim Drüberfahren auf volle Breite aufklappt und dabei über dem
 * Inhalt liegt (der Inhalt bleibt stehen, nichts ordnet sich neu).
 * Aktionen: logo, nav:home, nav:singleplayer, nav:multiplayer, nav:wrapped, nav:notes, nav:mods, nav:settings.
 */
public final class ShellView {

    public static final double RAIL = 72, FULL = 320;
    /** Aufgeklappt: 0 = Icon-Leiste … 1 = volle Breite (setzt der Screen). */
    public static float P = 1f;
    /** Aktuell gezeichnete Breite (inklusive weichem Übergang vom vorherigen Screen). */
    public static double WIDTH = FULL;

    private static String pActive, pAccount;
    private static boolean pWrapped, pending;

    private ShellView() {
    }

    /** Wo der Inhalt rechts der Leiste beginnt: bei kompakter Leiste neben der Icon-Leiste. */
    public static double contentLeft() {
        return de.lordmeep.meep.data.MeepConfig.compactSidebar ? RAIL : FULL;
    }

    /** Breite für einen Fortschritt p (0 … 1). */
    public static double width(float p) {
        return RAIL + (FULL - RAIL) * p;
    }

    /**
     * Am Anfang des Screens aufrufen. Liegt die Leiste beim Aufklappen über dem Inhalt, wird hier nur die schmale
     * Icon-Leiste als Fläche gezeichnet; die ganze Leiste kommt mit {@link #overlay(Ui)} über den Inhalt.
     */
    public static void sidebar(Ui u, String active, String account, boolean wrapped) {
        if (!de.lordmeep.meep.data.MeepConfig.compactSidebar || WIDTH <= contentLeft() + 0.5) {
            draw(u, active, account, wrapped);
            pending = false;
            return;
        }
        // Platzhalter in Rail-Breite, damit unter dem Inhalt nichts aufblitzt
        u.rr(-20, 0, RAIL + 20, u.f.vh, 0, c(0x0a0d13, 0.84f));
        pActive = active;
        pAccount = account;
        pWrapped = wrapped;
        pending = true;
    }

    /** Vor Menüs/Dialogen aufrufen: zeichnet die aufgeklappte Leiste über dem Inhalt (falls nötig). */
    public static void overlay(Ui u) {
        if (!pending) return;
        pending = false;
        double w = WIDTH, vh = u.f.vh;
        // weicher Schatten nach rechts, damit die Leiste über dem Inhalt schwebt
        float sp = (float) Math.min(1, (w - RAIL) / (FULL - RAIL));
        u.g.setPaint(new java.awt.GradientPaint((float) w, 0, c(0x000000, 0.35f * sp), (float) (w + 48), 0, c(0x000000, 0f)));
        u.g.fill(new java.awt.geom.Rectangle2D.Double(w, 0, 48, vh));
        draw(u, pActive, pAccount, pWrapped);
    }

    private static void draw(Ui u, String active, String account, boolean wrapped) {
        double vh = u.f.vh, w = WIDTH;
        float p = (float) Math.max(0, Math.min(1, (w - RAIL) / (FULL - RAIL)));
        u.rr(-20, 0, w + 20, vh, 0, c(0x0a0d13, de.lordmeep.meep.data.MeepConfig.compactSidebar && w > RAIL + 1 ? 0.96f : 0.84f));
        u.g.setPaint(c(0xffffff, 0.07f));
        u.g.fillRect((int) Math.round(w) - 1, 0, 1, (int) vh);
        java.awt.Shape oldClip = u.g.getClip();
        u.g.clip(new java.awt.geom.Rectangle2D.Double(0, 0, w, vh));
        try {
            double lx = (RAIL / 2 - 23) + (28 - (RAIL / 2 - 23)) * p;
            TitleView.logo(u, lx, 36, FULL - 56, "CALM BY DESIGN", p);

            double ix0 = RAIL / 2 - 26, ix = ix0 + (28 - ix0) * p, iw = w - 2 * ix; // eingeklappt: Icon genau in der Mitte
            String[][] items = {
                    {"nav:home", "home", "Home"},
                    {"nav:singleplayer", "person", "Singleplayer"},
                    {"nav:multiplayer", "people", "Multiplayer"},
                    {"nav:wrapped", "chart", "Wrapped"},
                    {"nav:notes", "notes", "Meep Notes"},
                    {"nav:mods", "grid", "Mods"},
                    {"nav:settings", "gear", "Settings"},
            };
            Ui.labelAlpha = p;
            try {
                double y = 148;
                for (String[] it : items) {
                    if (it[0].equals("nav:wrapped") && !wrapped) continue;
                    u.navItem(it[0], ix, y, iw, 50, it[1], it[2], it[0].equals("nav:" + active), null, false);
                    y += 54;
                }
            } finally {
                Ui.labelAlpha = 1f;
            }

            // Account unten
            double ay = vh - 28 - 58;
            u.rr(ix, ay, iw, 58, 14, c(0xffffff, 0.04f));
            u.strokeRr(ix, ay, iw, 58, 14, c(0xffffff, 0.08f));
            u.avatar(ix + 8 + 4 * p, ay + 11, 36, account, 0xf59e0b, 0xef4444);
            if (p > 0.01f) u.withAlpha(p, () -> {
                u.text(u.fit(account, Fonts.inter(Fonts.SEMIBOLD, 14), FULL - 150), 88, ay + 12, Fonts.inter(Fonts.SEMIBOLD, 14), c(TEXT));
                u.text("Esc to go back", 88, ay + 31, Fonts.inter(Fonts.REGULAR, 11.5f), c(MUTED));
            });
        } finally {
            u.g.setClip(oldClip);
        }
    }

    /** Klickflächen der Leiste über dem Inhalt (für die Hover-Erkennung im Screen). */
    public static boolean inside(double vx) {
        return vx >= 0 && vx < WIDTH;
    }

}
