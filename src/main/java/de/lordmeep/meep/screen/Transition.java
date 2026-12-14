package de.lordmeep.meep.screen;

/**
 * Nahtlose Übergänge zwischen Meep-Screens: Der alte Screen hinterlässt beim Schließen sein letztes Bild
 * (und die Breite seiner Seitenleiste), der neue blendet pixelgenau darüber. Gleiche Bereiche – etwa die
 * Seitenleiste – bleiben dadurch völlig ruhig, statt kurz zu verschwinden.
 */
public final class Transition {

    /** Wie lange der Übergang dauert. */
    static final long MS = 180;

    /** High quality: etwas länger und weicher. */
    static long ms() {
        return de.lordmeep.meep.data.MeepConfig.highQuality ? 240 : MS;
    }
    /** Wie lange ein hinterlassenes Bild abgeholt werden darf (sonst war es kein direkter Wechsel). */
    private static final long PICKUP_MS = 400;

    private static int[] pixels;
    private static int w, h;
    private static float alpha;
    private static double sidebar = Double.NaN;
    private static long at;

    private Transition() {
    }

    /** Vom alten Screen in removed(): letztes Bild merken. */
    static void leave(int[] lastFrame, int width, int height, float shownAlpha, double sidebarWidth, boolean instant) {
        if (lastFrame == null) {
            clear();
            return;
        }
        boolean noMotion = de.lordmeep.meep.ui.Theme.reducedMotion || de.lordmeep.meep.data.MeepConfig.lightweight;
        if (noMotion || instant) {
            // ohne Überblenden: nur merken, dass direkt gewechselt wurde (neuer Screen erscheint sofort, ohne Aufblitzen).
            // Schnelles Durchklicken: Überblendungen würden sich stapeln und alles wirkt doppelt/unscharf – also direkt wechseln.
            pixels = new int[0];
            w = width;
            h = height;
            alpha = shownAlpha;
            sidebar = noMotion ? Double.NaN : sidebarWidth;
            at = System.currentTimeMillis();
            return;
        }
        if (pixels == null || pixels.length != lastFrame.length) pixels = new int[lastFrame.length];
        System.arraycopy(lastFrame, 0, pixels, 0, lastFrame.length);
        w = width;
        h = height;
        alpha = shownAlpha;
        sidebar = sidebarWidth;
        at = System.currentTimeMillis();
    }

    /** Vom neuen Screen in init(): das Bild übernehmen, falls es gerade erst hinterlassen wurde. */
    static Taken take(int width, int height) {
        if (pixels == null) return null;
        Taken t = null;
        if (System.currentTimeMillis() - at <= PICKUP_MS && w == width && h == height)
            t = new Taken(pixels, alpha, sidebar);
        pixels = null; // Besitz geht an den neuen Screen über
        sidebar = Double.NaN;
        return t;
    }

    /** Liegengebliebenes Bild (z. B. Wechsel in eine Welt) wieder freigeben. */
    public static void tick() {
        if (pixels != null && System.currentTimeMillis() - at > PICKUP_MS) clear();
    }

    private static void clear() {
        pixels = null;
        sidebar = Double.NaN;
    }

    record Taken(int[] pixels, float alpha, double sidebar) {
    }

    /** Für das Überblenden: der neue Screen ist schnell klar da, damit kaum etwas doppelt zu sehen ist. */
    static float easeOut(float t) {
        t = Math.max(0f, Math.min(1f, t));
        float u = 1 - t;
        return 1 - u * u * u;
    }

    /** Weiche S-Kurve. */
    static float ease(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3 - 2 * t);
    }

    /**
     * Mischt zwei ARGB-Bilder (nicht vormultipliziert) in {@code out}: Deckkraft und Farbe werden korrekt
     * gewichtet, damit gleiche Pixel exakt gleich bleiben und nichts durchscheint.
     */
    static void blend(int[] from, float fromAlpha, int[] to, float t, int[] out) {
        blend(from, fromAlpha, to, t, out, 0);
    }

    /**
     * Wie oben; mit Breite w liefert es zusätzlich den Bereich, in dem sich die Bilder unterscheiden
     * ({minX, minY, maxX, maxY}, sonst null) – nur der muss jedes Bild neu auf die Grafikkarte.
     */
    static int[] blend(int[] from, float fromAlpha, int[] to, float t, int[] out, int w) {
        int n = Math.min(out.length, Math.min(from.length, to.length));
        int w1 = Math.round(Math.max(0f, Math.min(1f, t)) * 256), w0 = 256 - w1;
        int fa = Math.round(Math.max(0f, Math.min(1f, fromAlpha)) * 256);
        int chunks = n >= 1 << 18 ? Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors())) : 1;
        int rowsPer = w > 0 ? Math.max(1, (n / w + chunks - 1) / chunks) : 0;
        int per = w > 0 ? rowsPer * w : (n + chunks - 1) / chunks;
        int[][] boxes = new int[chunks][];
        java.util.stream.IntStream.range(0, chunks).parallel().forEach(c -> {
            int s = Math.min(n, c * per), e = Math.min(n, s + per);
            int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = -1, maxY = -1;
            for (int i = s; i < e; i++) {
                int p0 = from[i], p1 = to[i];
                if (p0 == p1 && fa == 256) {
                    out[i] = p1;
                    continue;
                }
                if (w > 0) {
                    int y = i / w, x = i - y * w;
                    if (x < minX) minX = x;
                    if (x > maxX) maxX = x;
                    if (y < minY) minY = y;
                    if (y > maxY) maxY = y;
                }
                int a0 = ((p0 >>> 24) * fa) >> 8, a1 = p1 >>> 24;
                int q0 = a0 * w0, q1 = a1 * w1; // vormultiplizierte Gewichte (bis 65280)
                int sum = q0 + q1;
                if (sum == 0) {
                    out[i] = 0;
                    continue;
                }
                int a = sum >> 8;
                int r = (((p0 >> 16) & 0xff) * q0 + ((p1 >> 16) & 0xff) * q1) / sum;
                int g = (((p0 >> 8) & 0xff) * q0 + ((p1 >> 8) & 0xff) * q1) / sum;
                int b = ((p0 & 0xff) * q0 + (p1 & 0xff) * q1) / sum;
                out[i] = (a << 24) | (r << 16) | (g << 8) | b;
            }
            if (maxX >= 0) boxes[c] = new int[]{minX, minY, maxX, maxY};
        });
        if (w <= 0) return null;
        int[] box = null;
        for (int[] b : boxes) {
            if (b == null) continue;
            if (box == null) box = b.clone();
            else {
                box[0] = Math.min(box[0], b[0]);
                box[1] = Math.min(box[1], b[1]);
                box[2] = Math.max(box[2], b[2]);
                box[3] = Math.max(box[3], b[3]);
            }
        }
        return box;
    }
}
