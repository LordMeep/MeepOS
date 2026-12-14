package de.lordmeep.meep.screen;

import com.mojang.blaze3d.platform.NativeImage;

/** Schnelles Hochladen eines Java2D-Bilds (ARGB) in ein NativeImage. */
final class Pixels {

    private Pixels() {
    }

    static void upload(NativeImage pixels, int[] argb, int w, int h) {
        int n = w * h;
        if (pixels.format() != NativeImage.Format.RGBA || pixels.getWidth() != w || pixels.getHeight() != h || argb.length < n) {
            int i = 0;
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) pixels.setPixel(x, y, argb[i++]);
            return;
        }
        long base = pixels.getPointer();
        int chunks = n >= 1 << 18 ? Math.max(1, Math.min(8, Runtime.getRuntime().availableProcessors())) : 1;
        if (chunks == 1) {
            swizzle(argb, 0, n, base);
            return;
        }
        int per = (n + chunks - 1) / chunks;
        java.util.stream.IntStream.range(0, chunks).parallel().forEach(c -> {
            int from = c * per, to = Math.min(n, from + per);
            if (from < to) swizzle(argb, from, to, base);
        });
    }

    /** ARGB → ABGR direkt in den nativen Speicher. */
    private static void swizzle(int[] argb, int from, int to, long base) {
        for (int i = from; i < to; i++) {
            int p = argb[i];
            org.lwjgl.system.MemoryUtil.memPutInt(base + ((long) i << 2), (p & 0xff00ff00) | ((p >>> 16) & 0xff) | ((p & 0xff) << 16));
        }
    }

    /**
     * Nur einen Ausschnitt hochladen: in ein kleines Zwischenbild umsortieren und an die richtige Stelle der
     * Textur schreiben. Spart bei Hover und Klickwellen den Großteil der Arbeit. false = ging nicht (dann alles hochladen).
     */
    static boolean uploadRegion(net.minecraft.client.renderer.texture.DynamicTexture tex, int[] argb, int texW, java.awt.Rectangle r) {
        if (broken) return false;
        NativeImage band = null;
        try {
            var gpu = tex.getTexture();
            if (gpu == null) return false;
            band = new NativeImage(NativeImage.Format.RGBA, r.width, r.height, false);
            long base = band.getPointer();
            for (int y = 0; y < r.height; y++) {
                int src = (r.y + y) * texW + r.x;
                long row = base + ((long) y * r.width << 2);
                for (int x = 0; x < r.width; x++) {
                    int p = argb[src + x];
                    org.lwjgl.system.MemoryUtil.memPutInt(row + ((long) x << 2), (p & 0xff00ff00) | ((p >>> 16) & 0xff) | ((p & 0xff) << 16));
                }
            }
            com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().writeToTexture(gpu, band, 0, 0, r.x, r.y);
            return true;
        } catch (Throwable t) {
            broken = true; // z. B. andere Grafik-Schnittstelle: ab jetzt wie bisher alles hochladen
            System.err.println("[Meep] Teil-Upload nicht möglich, lade komplett hoch: " + t);
            return false;
        } finally {
            if (band != null) band.close();
        }
    }

    private static boolean broken;
}
