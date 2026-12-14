package de.lordmeep.meep.screen;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.GradientPaint;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;

import de.lordmeep.meep.data.Shots;
import de.lordmeep.meep.ui.Fonts;
import de.lordmeep.meep.ui.Frame;
import de.lordmeep.meep.ui.Theme;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * Nach F2 oben rechts: kleines Fenster mit dem Screenshot, Zeit und Ort. Bei freier Maus (Menü offen) mit Knöpfen
 * Copy und „Open in Meep Notes“; ingame öffnet N genau diesen Screenshot.
 */
public final class ShotToast {

    private static final OverlayCanvas CANVAS = new OverlayCanvas("shottoast");
    public static final double W = 300, IMG_H = W * 9 / 16, H = IMG_H + 48;
    private static final long SHOW_MS = 7000, ANIM_MS = 260;

    private static Shots.Shot shot;
    private static long shownAt, hoverUntil;
    private static boolean interactive, closing;
    private static String status;

    private ShotToast() {
    }

    public static void show(Path file) {
        shot = Shots.load(file);
        shownAt = System.currentTimeMillis();
        hoverUntil = 0;
        closing = false;
        status = null;
        Shots.thumb(shot, null);
    }

    private static long end() {
        return Math.max(shownAt + SHOW_MS, hoverUntil);
    }

    public static boolean active() {
        return shot != null && System.currentTimeMillis() < end();
    }

    public static String activeName() {
        return active() ? shot.name : null;
    }

    /** Platz, den Timer darunter frei lassen. */
    public static double reserved() {
        return active() ? H + 10 : 0;
    }

    private static double[] rect(double vw) {
        return new double[]{vw - 20 - W, 20, W, H};
    }

    public static void render(GuiGraphicsExtractor g, Screen screen, int mouseX, int mouseY) {
        if (!active()) {
            if (shot != null && System.currentTimeMillis() > end() + 500) shot = null;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        interactive = screen != null;
        int guiW = g.guiWidth(), guiH = g.guiHeight();
        double vw = CANVAS.virtualWidth(mc);
        double mvx = interactive ? mouseX * (vw / guiW) : -1, mvy = interactive ? mouseY * (720.0 / guiH) : -1;
        double[] r = rect(vw);
        long now = System.currentTimeMillis();
        boolean over = interactive && mvx >= r[0] && mvx <= r[0] + r[2] && mvy >= r[1] && mvy <= r[1] + r[3];
        if (over && !closing) hoverUntil = now + 1500; // bleibt, solange die Maus drüber ist
        float in = Math.min(1f, (now - shownAt) / (float) ANIM_MS);
        float out = Math.min(1f, Math.max(0f, (end() - now) / (float) ANIM_MS));
        float a = Math.min(in, out);
        Frame.Hit hov = interactive ? CANVAS.frame.hitAt(mvx, mvy) : null;
        BufferedImage thumb = Shots.thumb(shot, null);
        String key = (interactive ? "i" : "h") + (over ? "o" : "") + (hov == null ? "" : hov.id()) + "|" + Math.round(a * 30) + "|" + (thumb != null) + "|" + status + "|"
                + Theme.accentIndex + "|" + shot.name;
        float alpha = a;
        boolean overF = over;
        CANVAS.render(mc, g, guiW, guiH, mvx, mvy, u -> draw(u, r, alpha, overF, thumb), key, 0xffffffff);
    }

    private static void draw(Ui u, double[] r, float a, boolean over, BufferedImage thumb) {
        Theme.Accent acc = Theme.accent();
        double ease = 1 - Math.pow(1 - a, 3);
        double x = r[0] + (1 - ease) * 40, y = r[1], w = r[2], h = r[3];
        u.withAlpha(a, () -> {
            u.shadow(x, y + 6, w, h, 16, 0.45f, 0x000000);
            u.rr(x, y, w, h, 16, c(0x0c1017, 0.92f));
            u.strokeRr(x, y, w, h, 16, over ? c(lighten(acc.c1()), 0.5f) : c(0xffffff, 0.10f));
            // Bild
            java.awt.Shape old = u.g.getClip();
            u.g.clip(new RoundRectangle2D.Double(x + 6, y + 6, w - 12, IMG_H - 6, 22, 22));
            if (thumb != null) {
                double s = Math.max((w - 12) / thumb.getWidth(), (IMG_H - 6) / thumb.getHeight());
                java.awt.geom.AffineTransform t = new java.awt.geom.AffineTransform();
                t.translate(x + 6 + (w - 12 - thumb.getWidth() * s) / 2, y + 6 + (IMG_H - 6 - thumb.getHeight() * s) / 2);
                t.scale(s, s);
                u.g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                u.g.drawImage(thumb, t, null);
            } else {
                u.rr(x + 6, y + 6, w - 12, IMG_H - 6, 0, c(0x161c27));
            }
            if (over) {
                u.g.setPaint(new GradientPaint((float) x, (float) y, new java.awt.Color(0, 0, 0, 120), (float) x, (float) (y + IMG_H), new java.awt.Color(0, 0, 0, 160)));
                u.g.fill(new Rectangle2D.Double(x + 6, y + 6, w - 12, IMG_H - 6));
            }
            u.g.setClip(old);
            if (over) {
                double bw = (w - 12 - 30) / 2, by = y + 6 + (IMG_H - 6) / 2 - 19;
                u.button("toast:copy", x + 16, by, bw, 38, "Copy", Ui.Style.SECONDARY, "copy");
                u.button("toast:open", x + 16 + bw + 10, by, bw, 38, "Meep Notes", Ui.Style.PRIMARY, "notes");
                // Schließen
                String cid = "toast:close";
                float cp = u.hp(cid);
                double cx = x + w - 6 - 34, cy = y + 12;
                u.rr(cx, cy, 26, 26, 13, c(0x000000, 0.45f + 0.3f * cp));
                u.strokeRr(cx, cy, 26, 26, 13, c(0xffffff, 0.15f + 0.25f * cp));
                u.drawIcon("close", cx + 7, cy + 7, 12, c(0xffffff, 0.75f + 0.25f * cp), 2.2f);
                u.hit(cid, cx, cy, 26, 26, 13);
            }
            // Fuß
            double fy = y + IMG_H + 8;
            u.drawIcon("check", x + 14, fy + 3, 14, c(lighten(acc.c1())), 2.2f);
            String head = status != null ? status : "Screenshot saved";
            u.text(head, x + 34, fy, Fonts.inter(Fonts.SEMIBOLD, 13), c(TEXT_BRIGHT));
            String place = shot.place.isBlank() ? "" : " · " + shot.place;
            String sub = Shots.time(shot.taken) + place + (shot.hasPos() ? " · " + shot.x + " / " + shot.y + " / " + shot.z : "");
            u.text(u.fit(sub, Fonts.inter(Fonts.REGULAR, 11.5f), w - 48), x + 34, fy + 18, Fonts.inter(Fonts.REGULAR, 11.5f), c(MUTED));
            if (!interactive) {
                java.awt.Font kf = Fonts.inter(Fonts.SEMIBOLD, 10.5f);
                u.strokeRr(x + w - 36, fy + 1, 22, 18, 5, c(0xffffff, 0.16f));
                u.textMid("N", x + w - 25 - u.width("N", kf) / 2, fy + 10, kf, c(SOFT));
            }
        });
    }

    /** Sofort ausblenden (kurze Animation). */
    public static void dismiss() {
        if (!active()) return;
        closing = true;
        hoverUntil = 0;
        shownAt = System.currentTimeMillis() + ANIM_MS - SHOW_MS;
    }

    // ------------------------------------------------------------------ Maus

    /** true = Klick gehört zum Popup. */
    public static boolean click(Screen s, MouseButtonEvent e) {
        if (!active() || e.button() != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) return false;
        Minecraft mc = Minecraft.getInstance();
        double vw = CANVAS.virtualWidth(mc);
        double x = e.x() * (vw / s.width), y = e.y() * (720.0 / s.height);
        double[] r = rect(vw);
        if (x < r[0] || x > r[0] + r[2] || y < r[1] || y > r[1] + r[3]) return false;
        Frame.Hit hit = CANVAS.frame.hitAt(x, y);
        String id = hit == null ? "" : hit.id();
        if (id.equals("toast:close")) {
            dismiss();
        } else if (id.equals("toast:copy")) {
            Shots.Shot sh = shot;
            status = "Copying…";
            Thread t = new Thread(() -> {
                String err = de.lordmeep.meep.data.ImageClipboard.copy(sh.file);
                status = err == null ? "Image copied" : "Couldn't copy";
                hoverUntil = System.currentTimeMillis() + 2500;
            }, "Meep copy image");
            t.setDaemon(true);
            t.start();
        } else {
            // Klick aufs Bild oder „Meep Notes“: genau diesen Screenshot öffnen
            String name = shot.name;
            shot = null;
            mc.gui.setScreen(new MeepNotesScreen(s, name));
        }
        return true;
    }
}
