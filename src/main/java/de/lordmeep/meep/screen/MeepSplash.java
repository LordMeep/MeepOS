package de.lordmeep.meep.screen;

import de.lordmeep.meep.data.MeepConfig;
import de.lordmeep.meep.ui.Theme;

/**
 * Startbildschirm („Press any key to start“): Panorama ohne Blur und leicht hineingezoomt. Nach einem Tastendruck
 * zoomt die Kamera heraus, der Blur blendet ein und das Hauptmenü erscheint.
 */
public final class MeepSplash {

    public enum Phase { NONE, SPLASH, TRANSITION }

    private static Phase phase = Phase.NONE;
    private static boolean shown;
    private static long start;

    public static final float SPLASH_FOV = 58f, NORMAL_FOV = 85f;

    private MeepSplash() {
    }

    /** Beim ersten Hauptmenü nach Spielstart aufrufen. */
    public static void maybeBegin() {
        if (shown || !MeepConfig.startSplash) return;
        shown = true;
        phase = Phase.SPLASH;
    }

    /** In einer Welt oder auf einem Server gewesen (z. B. per Quick Play direkt verbunden): danach kein Startbild mehr. */
    public static void skip() {
        shown = true;
        phase = Phase.NONE;
    }

    public static Phase phase() {
        tick();
        return phase;
    }

    public static boolean waiting() {
        return phase == Phase.SPLASH;
    }

    public static void go() {
        if (phase != Phase.SPLASH) return;
        phase = Phase.TRANSITION;
        start = System.currentTimeMillis();
        UiSounds.start();
    }

    private static long duration() {
        return Theme.reducedMotion ? 300 : 1100;
    }

    /** Fortschritt des Übergangs 0..1 (1 = fertig / kein Splash). */
    public static float progress() {
        tick();
        return switch (phase) {
            case SPLASH -> 0f;
            case TRANSITION -> Math.min(1f, (System.currentTimeMillis() - start) / (float) duration());
            default -> 1f;
        };
    }

    private static void tick() {
        if (phase == Phase.TRANSITION && System.currentTimeMillis() - start >= duration()) phase = Phase.NONE;
    }

    private static float ease(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
    }

    private static float range(float t, float a, float b) {
        return Math.max(0f, Math.min(1f, (t - a) / (b - a)));
    }

    /** Sichtfeld der Panorama-Kamera. */
    public static float fov() {
        if (phase == Phase.NONE) return NORMAL_FOV;
        float t = ease(progress());
        return SPLASH_FOV + (NORMAL_FOV - SPLASH_FOV) * t;
    }

    /** Anteil des normalen Menü-Blurs (0 = scharf). */
    public static float blur() {
        if (phase == Phase.NONE) return 1f;
        return ease(range(progress(), 0.25f, 1f));
    }

    /** Deckkraft des Meep-Menüs. */
    public static float menuAlpha() {
        if (phase == Phase.NONE) return 1f;
        return ease(range(progress(), 0.3f, 1f));
    }

    /** Deckkraft von Minecraft-Logo und „Press any key“. */
    public static float splashAlpha() {
        if (phase == Phase.NONE) return 0f;
        return 1f - ease(range(progress(), 0f, 0.3f));
    }
}
