package de.lordmeep.meep.screen;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;

import de.lordmeep.meep.ui.Fonts;
import de.lordmeep.meep.ui.Theme;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Kleine, ruhige Meldung oben in der Mitte (ersetzt z. B. den Vanilla-Narrator-Toast). */
public final class MeepToast {

    private static final OverlayCanvas CANVAS = new OverlayCanvas("toast");
    private static final long SHOW_MS = 2600, FADE_MS = 220;

    private static String icon, title, sub;
    private static long shownAt, showMs = SHOW_MS;
    /** Wichtige Meldung (z. B. Termin) – eine kurze Meldung darf sie nicht verdrängen, sie kommt danach */
    private static boolean important;
    private static String[] pending;

    private MeepToast() {
    }

    public static void show(String icon, String title, String sub) {
        if (important && title != null && System.currentTimeMillis() - shownAt < showMs) {
            pending = new String[]{icon, title, sub};
            return;
        }
        set(icon, title, sub, SHOW_MS, false);
    }

    /** Länger sichtbare, wichtige Meldung (Terminerinnerung) */
    public static void showLong(String icon, String title, String sub, long ms) {
        set(icon, title, sub, ms, true);
    }

    private static void set(String icon, String title, String sub, long ms, boolean imp) {
        showMs = ms;
        important = imp;
        MeepToast.icon = icon;
        MeepToast.title = title;
        MeepToast.sub = sub == null || sub.isBlank() ? null : sub;
        shownAt = System.currentTimeMillis();
    }

    public static void render(GuiGraphicsExtractor g) {
        if (title == null) return;
        Minecraft mc = Minecraft.getInstance();
        long t = System.currentTimeMillis() - shownAt;
        if (t > showMs + FADE_MS) {
            title = null;
            important = false;
            if (pending != null) {
                String[] p = pending;
                pending = null;
                set(p[0], p[1], p[2], SHOW_MS, false);
            }
            return;
        }
        float in = Math.min(1f, t / (float) FADE_MS), out = Math.min(1f, Math.max(0f, (showMs + FADE_MS - t) / (float) FADE_MS));
        float a = Math.min(in, out);
        a = 1 - (1 - a) * (1 - a);
        String key = icon + "|" + title + "|" + sub + "|" + Theme.accentIndex;
        CANVAS.render(mc, g, g.guiWidth(), g.guiHeight(), -1, -1, MeepToast::draw, key, (Math.round(a * 255) << 24) | 0xffffff);
    }

    private static void draw(Ui u) {
        Theme.Accent a = Theme.accent();
        Font tf = Fonts.inter(Fonts.SEMIBOLD, 14), sf = Fonts.inter(Fonts.REGULAR, 12.5f);
        double tw = u.width(title, tf), sw = sub == null ? 0 : u.width(sub, sf);
        double h = sub == null ? 44 : 54;
        double w = 22 + 30 + 12 + Math.max(tw, sw) + 24;
        double x = u.f.vw / 2 - w / 2, y = 18;
        u.shadow(x, y + 6, w, h, h / 2, 0.45f, 0x000000);
        u.rr(x, y, w, h, h / 2, c(0x0c1017, 0.92f));
        u.strokeRr(x, y, w, h, h / 2, c(0xffffff, 0.10f));
        double cx = x + 14, cy = y + h / 2 - 15;
        u.rr(cx, cy, 30, 30, 15, Ui.lg(cx, cy, cx + 30, cy + 30, a.c1(), a.c2()));
        u.drawIcon(icon, cx + 7, cy + 7, 16, c(a.onAccent()), 2f);
        double tx = cx + 30 + 12;
        if (sub == null) u.textMid(title, tx, y + h / 2, tf, c(TEXT_BRIGHT));
        else {
            u.text(title, tx, y + 9, tf, c(TEXT_BRIGHT));
            u.text(sub, tx, y + 29, sf, c(MUTED));
        }
    }
}
