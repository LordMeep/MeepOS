package de.lordmeep.meep.ui;

import java.awt.Color;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Farbschemata und Deckkraft für alle Meep-Oberflächen. Jede Farbe läuft über {@link Ui#c} bzw. {@link Ui#lg} durch
 * {@link #map}: neutrale Grautöne (Flächen, Text) werden je nach Schema getönt, abgedunkelt oder – bei hellen Schemata –
 * umgekehrt; kräftige Farben (Akzent, Warnungen) bleiben, werden auf hellem Grund nur dunkler, damit sie lesbar sind.
 */
public final class Palette {

    private Palette() {
    }

    /** hue in Grad; sat = Tönung der Flächen; depth = Helligkeit dunkler Flächen (1 = unverändert). */
    public record Mode(String name, boolean light, float hue, float sat, float depth, int swatch, int swatchText) {}

    public static final Mode[] MODES = {
            new Mode("Dark", false, 215, 0f, 1f, 0x121822, 0xe6edf3),
            new Mode("Midnight", false, 232, 0.30f, 0.55f, 0x05060c, 0xc7d2fe),
            new Mode("Ocean", false, 210, 0.55f, 1.05f, 0x0b1a2e, 0x93c5fd),
            new Mode("Teal", false, 180, 0.50f, 1.05f, 0x07201f, 0x5eead4),
            new Mode("Forest", false, 140, 0.35f, 1f, 0x0c1a12, 0x86efac),
            new Mode("Plum", false, 285, 0.32f, 1.05f, 0x1a0f22, 0xe9d5ff),
            new Mode("Light", true, 215, 0.14f, 1f, 0xeef1f5, 0x1f2937),
            new Mode("Beige", true, 36, 0.62f, 0.95f, 0xeadcc2, 0x4a3b28),
            // später hinzugekommen (Reihenfolge bleibt, die Config speichert den Index)
            new Mode("Black", false, 220, 0f, 0.3f, 0x000000, 0xe5e7eb),
            new Mode("Slate", false, 220, 0.14f, 1.18f, 0x1e2430, 0xcbd5e1),
            new Mode("Crimson", false, 350, 0.38f, 1f, 0x1f0b10, 0xfda4af),
            new Mode("Ember", false, 26, 0.42f, 1f, 0x1f140a, 0xfdba74),
            new Mode("Lavender", true, 265, 0.42f, 0.97f, 0xe7e1f6, 0x3b2a5e),
            new Mode("Sage", true, 150, 0.30f, 0.96f, 0xdcebe2, 0x1f3a2b),
    };

    private static int[] order;

    /** Reihenfolge für die Auswahl: nach Helligkeit der Fläche, dunkel zuerst. */
    public static int[] order() {
        if (order == null) {
            Integer[] idx = new Integer[MODES.length];
            for (int i = 0; i < idx.length; i++) idx[i] = i;
            java.util.Arrays.sort(idx, java.util.Comparator.comparingDouble(i -> luma(MODES[i].swatch)));
            order = new int[idx.length];
            for (int i = 0; i < idx.length; i++) order[i] = idx[i];
        }
        return order;
    }

    private static double luma(int rgb) {
        return 0.2126 * ((rgb >> 16) & 0xff) + 0.7152 * ((rgb >> 8) & 0xff) + 0.0722 * (rgb & 0xff);
    }

    /** Gewähltes Schema; Deckkraft der durchsichtigen Flächen 0–100 (50 = Standard). */
    public static int mode = 0, opacity = 50;

    private static final ThreadLocal<int[]> RAW = ThreadLocal.withInitial(() -> new int[1]);
    private static final ConcurrentHashMap<Long, Color> CACHE = new ConcurrentHashMap<>();
    private static long cacheState = -1;

    public static Mode current() {
        return MODES[Math.max(0, Math.min(MODES.length - 1, mode))];
    }

    public static boolean light() {
        return current().light;
    }

    /** Ohne Umfärben zeichnen (Text und Verläufe auf Fotos, eingebrannte Stempel). */
    public static void raw(Runnable r) {
        int[] d = RAW.get();
        d[0]++;
        try {
            r.run();
        } finally {
            d[0]--;
        }
    }

    private static boolean identity() {
        return mode == 0 && opacity == 50;
    }

    public static Color color(int rgb, int a) {
        if (identity() || RAW.get()[0] > 0) return new Color((rgb >> 16) & 0xff, (rgb >> 8) & 0xff, rgb & 0xff, a);
        long state = mode * 1000L + opacity;
        if (state != cacheState) {
            CACHE.clear();
            cacheState = state;
        }
        long key = ((long) (rgb & 0xffffff) << 8) | (a & 0xff);
        Color c = CACHE.get(key);
        if (c == null) {
            int m = map(rgb & 0xffffff, a, true);
            c = new Color(m, true);
            if (CACHE.size() < 20000) CACHE.put(key, c);
        }
        return c;
    }

    /** ARGB-Wert (Alpha in den oberen Bits) umfärben – für Verläufe. */
    public static int argb(int argb) {
        if (identity() || RAW.get()[0] > 0) return argb;
        return map(argb & 0xffffff, argb >>> 24, false); // Verläufe (Akzent-Knöpfe) behalten ihre Leuchtkraft
    }

    /** Liefert ARGB. */
    static int map(int rgb, int a, boolean darkenColors) {
        int r = (rgb >> 16) & 0xff, g = (rgb >> 8) & 0xff, b = rgb & 0xff;
        int max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float l = (max + min) / 510f;
        boolean neutral = max - min <= 48;
        Mode md = current();
        float alpha = a / 255f;
        // Deckkraft: nur dunkle, halbdurchsichtige Flächen (keine Schatten, keinen Text)
        if (opacity != 50 && neutral && rgb != 0 && l < 0.25f && alpha >= 0.4f && alpha < 0.995f) { // Abdunkeln (Fokus, Dialoge) bleibt
            float t = (opacity - 50) / 50f;
            alpha = t > 0 ? alpha + (1 - alpha) * t : alpha * (1 + t * 0.85f);
        }
        // Helle Schemata: durchsichtige Flächen etwas dichter, sonst wird Text über hellen Welten schwer lesbar
        if (md.light && neutral && l < 0.25f && alpha >= 0.4f && alpha < 0.995f && rgb != 0) alpha = alpha + (1 - alpha) * 0.35f;
        int outRgb = rgb;
        if (neutral) {
            if (md.light) {
                if (rgb == 0) {
                    alpha *= 0.55f; // Schatten bleiben dunkel, nur zarter
                } else {
                    float nl = Math.max(0.06f, Math.min(0.985f, 0.985f - 0.93f * l));
                    if (nl > 0.5f) nl = 0.5f + (nl - 0.5f) * (md.depth - 0.5f) / 0.5f; // Beige: Flächen etwas satter
                    float s = nl > 0.7f ? md.sat : md.sat * 0.35f;
                    outRgb = hsl(md.hue, s, nl);
                }
            } else if (md.sat > 0 || md.depth != 1f) {
                if (rgb != 0 && rgb != 0xffffff) {
                    float nl = l < 0.4f ? Math.min(1f, l * md.depth) : l;
                    float s = l < 0.4f ? md.sat * (1 - l / 0.4f * 0.35f) : md.sat * 0.18f;
                    outRgb = hsl(md.hue, s, nl);
                }
            }
        } else if (md.light && darkenColors && l > 0.6f) {
            // kräftige, helle Farben (Text, Ränder) auf hellem Grund abdunkeln
            float[] hs = toHsl(r, g, b);
            outRgb = hsl(hs[0], Math.min(1f, hs[1] * 1.05f), 0.42f - (l - 0.6f) * 0.25f);
        }
        int ai = Math.round(Math.max(0, Math.min(1, alpha)) * 255);
        return (ai << 24) | (outRgb & 0xffffff);
    }

    private static float[] toHsl(int r, int g, int b) {
        float rf = r / 255f, gf = g / 255f, bf = b / 255f;
        float max = Math.max(rf, Math.max(gf, bf)), min = Math.min(rf, Math.min(gf, bf));
        float l = (max + min) / 2, h = 0, s = 0;
        if (max != min) {
            float d = max - min;
            s = l > 0.5f ? d / (2 - max - min) : d / (max + min);
            if (max == rf) h = (gf - bf) / d + (gf < bf ? 6 : 0);
            else if (max == gf) h = (bf - rf) / d + 2;
            else h = (rf - gf) / d + 4;
            h *= 60;
        }
        return new float[]{h, s, l};
    }

    private static int hsl(float h, float s, float l) {
        float c = (1 - Math.abs(2 * l - 1)) * s;
        float hp = (h % 360 + 360) % 360 / 60f;
        float x = c * (1 - Math.abs(hp % 2 - 1));
        float r1, g1, b1;
        if (hp < 1) { r1 = c; g1 = x; b1 = 0; }
        else if (hp < 2) { r1 = x; g1 = c; b1 = 0; }
        else if (hp < 3) { r1 = 0; g1 = c; b1 = x; }
        else if (hp < 4) { r1 = 0; g1 = x; b1 = c; }
        else if (hp < 5) { r1 = x; g1 = 0; b1 = c; }
        else { r1 = c; g1 = 0; b1 = x; }
        float m = l - c / 2;
        int r = Math.round((r1 + m) * 255), g = Math.round((g1 + m) * 255), b = Math.round((b1 + m) * 255);
        return (Math.max(0, Math.min(255, r)) << 16) | (Math.max(0, Math.min(255, g)) << 8) | Math.max(0, Math.min(255, b));
    }
}
