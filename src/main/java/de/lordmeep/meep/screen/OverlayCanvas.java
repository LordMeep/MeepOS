package de.lordmeep.meep.screen;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.function.Consumer;

import com.mojang.blaze3d.platform.NativeImage;

import de.lordmeep.meep.ui.Frame;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Kleine Java2D-Zeichenfläche für Vanilla-Screens, deren Logik wir behalten (z. B. „Connecting…“):
 * zeichnet mit {@link Ui} in Fensterauflösung und blendet das Ergebnis über den Screen.
 */
public final class OverlayCanvas {

    private static final long FRAME_MS = 33;

    private final Identifier id;
    public final Frame frame = new Frame();
    private DynamicTexture texture;
    private BufferedImage image;
    private int texW, texH;
    private long lastRender;
    /** Bereich (Pixel), in dem zuletzt etwas zu sehen war – außerhalb ist das Bild garantiert leer. */
    private java.awt.Rectangle lastBox;
    private boolean fresh = true;
    /** Optional: fester Bereich (Pixel), in dem gezeichnet wird – spart das Absuchen des ganzen Bildes (kleine, schnelle Ebenen). */
    public java.awt.Rectangle fixedBox;

    public void release(Minecraft mc) {
        if (texture != null) {
            mc.getTextureManager().release(id);
            texture = null;
        }
        image = null;
        lastKey = null;
        lastBox = null;
        fresh = true;
    }

    public OverlayCanvas(String name) {
        this.id = Identifier.fromNamespaceAndPath("meepos", "overlay_" + name);
    }

    /** Virtuelle Breite (Höhe ist immer 720). */
    public double virtualWidth(Minecraft mc) {
        int w = Math.max(1, mc.getWindow().getWidth()), h = Math.max(1, mc.getWindow().getHeight());
        return w / (h / 720.0);
    }

    public void render(Minecraft mc, GuiGraphicsExtractor g, int guiW, int guiH, double mouseVX, double mouseVY, Consumer<Ui> draw) {
        render(mc, g, guiW, guiH, mouseVX, mouseVY, draw, null, 0xffffffff);
    }

    private String lastKey;

    /**
     * Mit Schlüssel: nur neu zeichnen, wenn sich der Schlüssel (oder die Fenstergröße) ändert – für statische Inhalte,
     * die nur per Farbe/Deckkraft animiert werden.
     */
    public void render(Minecraft mc, GuiGraphicsExtractor g, int guiW, int guiH, double mouseVX, double mouseVY, Consumer<Ui> draw,
                       String key, int color) {
        long now = System.currentTimeMillis();
        int w = Math.max(1, mc.getWindow().getWidth()), h = Math.max(1, mc.getWindow().getHeight());
        boolean resized = w != texW || h != texH;
        boolean due = key == null ? now - lastRender >= FRAME_MS : !key.equals(lastKey);
        if (resized || texture == null || due) {
            lastKey = key;
            lastRender = now;
            texW = w;
            texH = h;
            double px = h / 720.0;
            frame.vw = w / px;
            frame.vh = 720;
            frame.now = now;
            Frame.Hit hit = frame.hitAt(mouseVX, mouseVY);
            frame.hover = hit == null ? null : hit.id();
            frame.animate(33, 140f);
            if (image == null || image.getWidth() != w || image.getHeight() != h) {
                image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                fresh = true;
            }
            boolean newTexture = texture == null || texture.getPixels() == null || texture.getPixels().getWidth() != w || texture.getPixels().getHeight() != h;
            boolean fullBefore = lastBox != null && lastBox.width == w && lastBox.height == h; // Vollbild-Overlay (Laden, Verbinden)
            boolean whole = fresh || newTexture || fullBefore;
            Graphics2D g2 = image.createGraphics();
            g2.setComposite(AlphaComposite.Clear);
            if (whole) g2.fillRect(0, 0, w, h);
            else if (lastBox != null) g2.fillRect(lastBox.x, lastBox.y, lastBox.width, lastBox.height); // nur dort war etwas
            g2.setComposite(AlphaComposite.SrcOver);
            g2.scale(px, px);
            frame.hits.clear();
            frame.cards.clear();
            frame.cardHitsEnd.clear();
            try {
                draw.accept(new Ui(g2, frame));
            } catch (Throwable t) {
                System.err.println("[Meep] Fehler beim Zeichnen: " + t);
            }
            g2.dispose();
            if (texture == null || texture.getPixels() == null || texture.getPixels().getWidth() != w || texture.getPixels().getHeight() != h) {
                if (texture != null) mc.getTextureManager().release(id);
                texture = new DynamicTexture(id::toString, w, h, false);
                mc.getTextureManager().register(id, texture);
            }
            int[] src = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
            java.awt.Rectangle box = fixedBox != null && !whole ? fixedBox.intersection(new java.awt.Rectangle(0, 0, w, h)) : fullBefore ? lastBox : bounds(src, w, h);
            java.awt.Rectangle region = box == null ? lastBox : lastBox == null ? box : box.union(lastBox);
            if (whole || region != null && !Pixels.uploadRegion(texture, src, w, region)) {
                // erstes Mal (oder Teil-Upload nicht möglich): alles
                NativeImage pixels = texture.getPixels();
                Pixels.upload(pixels, src, w, h);
                texture.upload();
            }
            lastBox = box;
            fresh = false;
        }
        g.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0f, 0f, guiW, guiH, texW, texH, texW, texH, color);
    }

    /** Kleinstes Rechteck um alle sichtbaren Pixel (null = leer). Overlays sind klein – der Rest bleibt unberührt. */
    private static java.awt.Rectangle bounds(int[] px, int w, int h) {
        int minX = w, minY = -1, maxX = -1, maxY = -1;
        for (int y = 0; y < h; y++) {
            int row = y * w, first = -1, last = -1;
            for (int x = 0; x < w; x++) if (px[row + x] != 0) {
                first = x;
                break;
            }
            if (first < 0) continue;
            for (int x = w - 1; x >= first; x--) if (px[row + x] != 0) {
                last = x;
                break;
            }
            if (minY < 0) minY = y;
            maxY = y;
            minX = Math.min(minX, first);
            maxX = Math.max(maxX, last);
        }
        return minY < 0 ? null : new java.awt.Rectangle(minX, minY, maxX - minX + 1, maxY - minY + 1);
    }
}
