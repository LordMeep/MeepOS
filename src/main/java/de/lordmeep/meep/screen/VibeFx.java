package de.lordmeep.meep.screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import de.lordmeep.meep.data.MeepConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Hintergrund-Partikel der Vibes: zwischen Panorama und Meep-Oberfläche, direkt mit Minecrafts GUI-Rechtecken in echten
 * Bildschirmpixeln gezeichnet (kein Java2D, kostet praktisch nichts).
 */
public final class VibeFx {

    private static final Random R = new Random();
    private static final List<P> PS = new ArrayList<>();
    private static String kind = "";
    private static long last;
    private static int sw, sh;

    /** Ein Teilchen; Bedeutung der Felder je nach Art. */
    private static final class P {
        float x, y, vx, vy, size, a, phase, rot, vr, life, max;
        int color;
    }

    private VibeFx() {
    }

    public static void render(GuiGraphicsExtractor g) {
        if (!Vibes.effectsVisible()) {
            if (!PS.isEmpty()) PS.clear();
            kind = "";
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        int w = mc.getWindow().getWidth(), h = mc.getWindow().getHeight();
        if (w <= 0 || h <= 0) return;
        long now = System.nanoTime();
        float dt = last == 0 ? 0.016f : Math.min(0.05f, (now - last) / 1e9f);
        last = now;
        String k = MeepConfig.vibe;
        if (!k.equals(kind) || w != sw || h != sh) {
            kind = k;
            sw = w;
            sh = h;
            PS.clear();
            seed(w, h);
        }
        ga = Math.max(0f, Math.min(1f, MeepSplash.menuAlpha()));
        if (ga <= 0.01f) return;
        float s = h / 1080f; // Größen an die Auflösung anpassen
        double gs = mc.getWindow().getGuiScale();
        var pose = g.pose();
        pose.pushMatrix();
        pose.scale((float) (1 / gs), (float) (1 / gs));
        try {
            switch (kind) {
                case "rain" -> rain(g, w, h, dt, s);
                case "fire" -> fire(g, w, h, dt, s);
                case "forest" -> leaves(g, w, h, dt, s);
                case "ocean" -> ocean(g, w, h, dt, s);
                case "night" -> night(g, w, h, dt, s);
                case "snow" -> snow(g, w, h, dt, s);
                case "classical" -> dust(g, w, h, dt, s);
                case "lofi" -> bokeh(g, w, h, dt, s);
                default -> {
                }
            }
        } finally {
            pose.popMatrix();
        }
    }

    private static float ga = 1f; // blendet mit dem Hauptmenü ein (nach „Press any key“)

    private static int argb(float a, int rgb) {
        return (Math.max(0, Math.min(255, Math.round(a * ga * 255))) << 24) | (rgb & 0xffffff);
    }

    /** Fester ARGB-Wert mit Gesamt-Deckkraft. */
    private static int fade(int argb) {
        return argb((argb >>> 24) / 255f, argb);
    }

    private static void rect(GuiGraphicsExtractor g, float x, float y, float w, float h, float rot, int color) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        if (rot != 0) pose.rotate(rot);
        int iw = Math.max(1, Math.round(w)), ih = Math.max(1, Math.round(h));
        g.fill(-iw / 2, -ih / 2, iw - iw / 2, ih - ih / 2, color);
        pose.popMatrix();
    }

    /** Weicher Punkt: Kern + zwei Schein-Ringe. */
    private static void glow(GuiGraphicsExtractor g, float x, float y, float r, float a, int rgb) {
        rect(g, x, y, r * 5, r * 5, 0, argb(a * 0.06f, rgb));
        rect(g, x, y, r * 3, r * 3, 0, argb(a * 0.14f, rgb));
        rect(g, x, y, r * 1.6f, r * 1.6f, 0, argb(a * 0.9f, rgb));
    }

    // ------------------------------------------------------------------ Start

    private static void seed(int w, int h) {
        int n = switch (kind) {
            case "rain" -> 240;
            case "fire" -> 70;
            case "forest" -> 34;
            case "ocean" -> 46;
            case "night" -> 110;
            case "snow" -> 190;
            case "classical" -> 60;
            case "lofi" -> 18;
            default -> 0;
        };
        for (int i = 0; i < n; i++) {
            P p = new P();
            spawn(p, w, h, true);
            if (kind.equals("night") && i < 80) { // Sterne
                p.max = -1;
                p.x = R.nextFloat() * w;
                p.y = R.nextFloat() * h * 0.55f;
                p.size = 1 + R.nextFloat() * 1.6f;
                p.phase = R.nextFloat() * 6.28f;
                p.a = 0.25f + R.nextFloat() * 0.5f;
            }
            PS.add(p);
        }
    }

    private static void spawn(P p, int w, int h, boolean anywhere) {
        float s = h / 1080f;
        switch (kind) {
            case "rain" -> {
                float depth = 0.4f + R.nextFloat() * 0.6f;
                p.vy = (1300 + R.nextFloat() * 500) * depth * s;
                p.vx = p.vy * 0.16f;
                p.size = (18 + R.nextFloat() * 22) * depth * s;
                p.a = 0.10f + 0.22f * depth;
                p.x = R.nextFloat() * (w + h * 0.2f) - h * 0.2f;
                p.y = anywhere ? R.nextFloat() * h : -p.size - R.nextFloat() * h * 0.3f;
                p.max = h * (0.55f + R.nextFloat() * 0.5f); // Aufprallhöhe
                p.life = 0;
            }
            case "fire" -> {
                p.x = R.nextFloat() * w;
                p.y = anywhere ? h - R.nextFloat() * h * 0.7f : h + 10;
                p.vy = -(40 + R.nextFloat() * 90) * s;
                p.vx = (R.nextFloat() - 0.5f) * 30 * s;
                p.size = (1.5f + R.nextFloat() * 2.5f) * s;
                p.phase = R.nextFloat() * 6.28f;
                p.max = 3 + R.nextFloat() * 5;
                p.life = anywhere ? R.nextFloat() * p.max : 0;
                int[] cs = {0xffb347, 0xff8c2a, 0xffd27a, 0xff6a1a};
                p.color = cs[R.nextInt(cs.length)];
            }
            case "forest" -> {
                p.x = R.nextFloat() * w;
                p.y = anywhere ? R.nextFloat() * h : -20;
                p.vy = (35 + R.nextFloat() * 45) * s;
                p.vx = (10 + R.nextFloat() * 25) * s;
                p.size = (5 + R.nextFloat() * 5) * s;
                p.phase = R.nextFloat() * 6.28f;
                p.rot = R.nextFloat() * 6.28f;
                p.vr = (R.nextFloat() - 0.5f) * 3;
                int[] cs = {0x7cc36e, 0x9bd17c, 0xd9b44a, 0xe08a3c, 0x5fa85a};
                p.color = cs[R.nextInt(cs.length)];
                p.a = 0.45f + R.nextFloat() * 0.3f;
            }
            case "ocean" -> {
                p.x = R.nextFloat() * w;
                p.y = anywhere ? R.nextFloat() * h : h + 10;
                p.vy = -(18 + R.nextFloat() * 30) * s;
                p.size = (2 + R.nextFloat() * 3.5f) * s;
                p.phase = R.nextFloat() * 6.28f;
                p.a = 0.18f + R.nextFloat() * 0.2f;
            }
            case "night" -> { // Glühwürmchen
                p.x = R.nextFloat() * w;
                p.y = h * (0.35f + R.nextFloat() * 0.6f);
                p.vx = (R.nextFloat() - 0.5f) * 30 * s;
                p.vy = (R.nextFloat() - 0.5f) * 20 * s;
                p.size = (1.6f + R.nextFloat() * 1.2f) * s;
                p.phase = R.nextFloat() * 6.28f;
                p.max = 1;
            }
            case "snow" -> {
                float depth = 0.35f + R.nextFloat() * 0.65f;
                p.x = R.nextFloat() * w;
                p.y = anywhere ? R.nextFloat() * h : -10;
                p.vy = (30 + R.nextFloat() * 50) * depth * s * 1.6f;
                p.size = (2 + 4 * depth) * s;
                p.phase = R.nextFloat() * 6.28f;
                p.a = 0.35f + 0.5f * depth;
            }
            case "lofi" -> { // Bokeh: große, unscharfe Lichter, die langsam aufsteigen
                float depth = 0.3f + R.nextFloat() * 0.7f;
                p.size = (50 + R.nextFloat() * 110) * s * (0.6f + 0.6f * depth);
                p.x = R.nextFloat() * w;
                p.y = anywhere ? R.nextFloat() * h : h + p.size;
                p.vy = -(5 + R.nextFloat() * 10) * s * (0.5f + depth);
                p.vx = (R.nextFloat() - 0.5f) * 6 * s;
                p.phase = R.nextFloat() * 6.28f;
                p.a = 0.06f + 0.10f * depth;
                int[] cs = {0xc4b5fd, 0xfdba8c, 0xf9a8d4, 0xa5b4fc, 0xfcd34d, 0xd8b4fe};
                p.color = cs[R.nextInt(cs.length)];
            }
            case "classical" -> {
                p.x = R.nextFloat() * w;
                p.y = anywhere ? R.nextFloat() * h : h + 10;
                p.vy = -(6 + R.nextFloat() * 14) * s;
                p.vx = (4 + R.nextFloat() * 10) * s;
                p.size = (1.2f + R.nextFloat() * 1.8f) * s;
                p.phase = R.nextFloat() * 6.28f;
                p.a = 0.3f + R.nextFloat() * 0.4f;
            }
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ Arten

    private static void rain(GuiGraphicsExtractor g, int w, int h, float dt, float s) {
        float rot = (float) -Math.atan2(0.16, 1);
        for (P p : PS) {
            if (p.life > 0) { // Spritzer
                p.life -= dt;
                float k = 1 - p.life / 0.25f;
                int c = argb(p.a * 0.9f * (1 - k), 0xc8dcff);
                float r = (3 + 9 * k) * s;
                rect(g, p.x - r, p.y, 2 * s, 2 * s, 0, c);
                rect(g, p.x + r, p.y, 2 * s, 2 * s, 0, c);
                rect(g, p.x, p.y - r * 0.4f, 2 * s, 2 * s, 0, c);
                if (p.life <= 0) spawn(p, w, h, false);
                continue;
            }
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            rect(g, p.x, p.y, Math.max(1, 1.6f * s), p.size, rot, argb(p.a, 0xb9cff5));
            if (p.y > p.max) {
                if (R.nextFloat() < 0.35f) p.life = 0.25f;
                else spawn(p, w, h, false);
            }
        }
    }

    private static void fire(GuiGraphicsExtractor g, int w, int h, float dt, float s) {
        // warmes Glühen von unten
        g.fillGradient(0, (int) (h * 0.55f), w, h, fade(0x00ff7a1a), fade(0x2eff6a00));
        for (P p : PS) {
            p.life += dt;
            p.phase += dt * 2.2f;
            p.x += (p.vx + (float) Math.sin(p.phase) * 18 * s) * dt;
            p.y += p.vy * dt;
            float t = p.life / p.max;
            float a = (t < 0.15f ? t / 0.15f : 1 - (t - 0.15f) / 0.85f) * (0.75f + 0.25f * (float) Math.sin(p.phase * 3.1f));
            glow(g, p.x, p.y, p.size, Math.max(0, a), p.color);
            if (t >= 1 || p.y < -20) spawn(p, w, h, false);
        }
    }

    private static void leaves(GuiGraphicsExtractor g, int w, int h, float dt, float s) {
        for (P p : PS) {
            p.phase += dt * 1.3f;
            p.x += (p.vx + (float) Math.sin(p.phase) * 40 * s) * dt;
            p.y += p.vy * dt;
            p.rot += p.vr * dt;
            float flip = (float) Math.abs(Math.cos(p.phase * 1.7f)); // Blatt dreht sich: wird schmaler
            rect(g, p.x, p.y, p.size * 1.5f, Math.max(1, p.size * flip), p.rot, argb(p.a, p.color));
            if (p.y > h + 20 || p.x > w + 40) spawn(p, w, h, false);
        }
    }

    private static void ocean(GuiGraphicsExtractor g, int w, int h, float dt, float s) {
        g.fillGradient(0, (int) (h * 0.6f), w, h, fade(0x0019a7c9), fade(0x221589b5));
        for (P p : PS) {
            p.phase += dt * 1.6f;
            p.x += (float) Math.sin(p.phase) * 12 * s * dt;
            p.y += p.vy * dt;
            int c = argb(p.a, 0xbfeaff);
            float r = p.size;
            // kleiner Ring aus vier Strichen
            rect(g, p.x, p.y - r, r * 1.2f, Math.max(1, 1.2f * s), 0, c);
            rect(g, p.x, p.y + r, r * 1.2f, Math.max(1, 1.2f * s), 0, c);
            rect(g, p.x - r, p.y, Math.max(1, 1.2f * s), r * 1.2f, 0, c);
            rect(g, p.x + r, p.y, Math.max(1, 1.2f * s), r * 1.2f, 0, c);
            if (p.y < -20) spawn(p, w, h, false);
        }
    }

    private static void night(GuiGraphicsExtractor g, int w, int h, float dt, float s) {
        for (P p : PS) {
            p.phase += dt;
            if (p.max < 0) { // Stern
                float tw = 0.55f + 0.45f * (float) Math.sin(p.phase * 1.3f);
                rect(g, p.x, p.y, p.size * s, p.size * s, 0, argb(p.a * tw, 0xe8ecff));
                continue;
            }
            // Glühwürmchen: wandern sanft, pulsieren
            p.vx += (R.nextFloat() - 0.5f) * 40 * s * dt;
            p.vy += (R.nextFloat() - 0.5f) * 30 * s * dt;
            p.vx = Math.max(-35 * s, Math.min(35 * s, p.vx));
            p.vy = Math.max(-25 * s, Math.min(25 * s, p.vy));
            p.x += p.vx * dt;
            p.y += p.vy * dt;
            if (p.x < -20) p.x = w + 10;
            if (p.x > w + 20) p.x = -10;
            if (p.y < h * 0.3f) p.vy = Math.abs(p.vy);
            if (p.y > h) p.vy = -Math.abs(p.vy);
            float pulse = (float) Math.pow(0.5 + 0.5 * Math.sin(p.phase * 1.4f), 3);
            glow(g, p.x, p.y, p.size, 0.15f + 0.85f * pulse, 0xd7f56a);
        }
    }

    private static void snow(GuiGraphicsExtractor g, int w, int h, float dt, float s) {
        for (P p : PS) {
            p.phase += dt * 0.9f;
            p.x += ((float) Math.sin(p.phase) * 22 * s + 8 * s) * dt;
            p.y += p.vy * dt;
            rect(g, p.x, p.y, p.size, p.size, 0, argb(p.a, 0xffffff));
            if (p.y > h + 10) spawn(p, w, h, false);
            if (p.x > w + 10) p.x = -10;
        }
    }

    // ------------------------------------------------------------------ Lo-fi: Bokeh

    private static final net.minecraft.resources.Identifier BOKEH = net.minecraft.resources.Identifier.fromNamespaceAndPath("meepos", "vibe_bokeh");
    private static final int BOKEH_PX = 256;
    private static boolean texturesReady;

    /** Weiche Scheibe (Rand etwas heller, wie Bokeh einer Kamera) – einmalig erzeugt. */
    private static void ensureTextures() {
        if (texturesReady) return;
        texturesReady = true;
        var tm = Minecraft.getInstance().getTextureManager();
        var disc = new net.minecraft.client.renderer.texture.DynamicTexture(BOKEH::toString, BOKEH_PX, BOKEH_PX, false);
        float c = (BOKEH_PX - 1) / 2f;
        for (int y = 0; y < BOKEH_PX; y++)
            for (int x = 0; x < BOKEH_PX; x++) {
                float d = (float) Math.hypot(x - c, y - c) / c; // 0 Mitte … 1 Rand
                float edge = smooth(1.0f, 0.88f, d);
                float rim = 0.78f + 0.22f * smooth(0.55f, 0.92f, d);
                int a = Math.round(255 * edge * rim);
                disc.getPixels().setPixel(x, y, (a << 24) | 0xffffff);
            }
        disc.upload();
        tm.register(BOKEH, disc);
    }

    private static float smooth(float e0, float e1, float x) {
        float t = Math.max(0f, Math.min(1f, (x - e0) / (e1 - e0)));
        return t * t * (3 - 2 * t);
    }

    private static void bokeh(GuiGraphicsExtractor g, int w, int h, float dt, float s) {
        ensureTextures();
        // warmes, violettes Leuchten von unten – wie Stadtlicht durch ein Fenster
        g.fillGradient(0, (int) (h * 0.5f), w, h, fade(0x00a78bfa), fade(0x1ca78bfa));
        for (P p : PS) {
            p.phase += dt * 0.35f;
            p.x += (p.vx + (float) Math.sin(p.phase) * 5 * s) * dt;
            p.y += p.vy * dt;
            float breathe = 0.7f + 0.3f * (float) Math.sin(p.phase * 1.7f);
            int d = Math.max(4, Math.round(p.size));
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, BOKEH, Math.round(p.x - d / 2f), Math.round(p.y - d / 2f), 0f, 0f, d, d,
                    BOKEH_PX, BOKEH_PX, BOKEH_PX, BOKEH_PX, argb(p.a * breathe, p.color));
            if (p.y < -p.size || p.x < -p.size * 2 || p.x > w + p.size * 2) spawn(p, w, h, false);
        }
    }

    private static void dust(GuiGraphicsExtractor g, int w, int h, float dt, float s) {
        g.fillGradient(0, 0, w, (int) (h * 0.5f), fade(0x14ffe2a8), fade(0x00ffe2a8)); // warmes Licht von oben
        for (P p : PS) {
            p.phase += dt * 0.8f;
            p.x += (p.vx + (float) Math.sin(p.phase) * 6 * s) * dt;
            p.y += p.vy * dt;
            float tw = 0.5f + 0.5f * (float) Math.sin(p.phase * 2.3f);
            glow(g, p.x, p.y, p.size, p.a * tw, 0xffe6a8);
            if (p.y < -10 || p.x > w + 10) spawn(p, w, h, false);
        }
    }
}
