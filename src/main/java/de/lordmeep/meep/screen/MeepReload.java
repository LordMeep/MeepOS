package de.lordmeep.meep.screen;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import com.mojang.blaze3d.platform.NativeImage;

import de.lordmeep.meep.data.MeepConfig;
import de.lordmeep.meep.mixin.LoadingOverlayAccessor;
import de.lordmeep.meep.ui.Frame;
import de.lordmeep.meep.ui.ReloadToastView;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ReloadInstance;

/**
 * Ressourcen-Neuladen ohne Vollbild-Ladescreen: Minecraft lädt im Hintergrund weiter, man kann spielen
 * (es ruckelt kurz beim Anwenden), oben rechts zeigt ein kleiner Kasten den Fortschritt.
 * Der erste Ladevorgang beim Spielstart bleibt Vanilla.
 */
public final class MeepReload {

    private static final long SHOW_DONE_MS = 2200, SLIDE_MS = 260, FRAME_MS = 50;
    private static final Identifier TEX = Identifier.fromNamespaceAndPath("meepos", "reload_toast");

    private static ReloadInstance reload;
    private static Consumer<Optional<Throwable>> onFinish;
    private static long start, doneAt = -1, lastRender;
    private static boolean failed;
    private static float progress;
    private static CompletableFuture<Void> pending;

    private static DynamicTexture texture;
    private static BufferedImage image;
    private static int texW, texH;
    private static String lastKey = "";

    private MeepReload() {
    }

    /** Aufruf aus Gui.setOverlay: true = übernommen (kein Ladescreen). */
    public static boolean intercept(LoadingOverlayAccessor lo) {
        if (!MeepConfig.backgroundReload || !lo.meep$fadeIn()) return false; // Spielstart: Vanilla
        reload = lo.meep$reload();
        onFinish = lo.meep$onFinish();
        start = System.currentTimeMillis();
        doneAt = -1;
        failed = false;
        progress = 0;
        return true;
    }

    public static boolean isActive() {
        return reload != null && doneAt < 0;
    }

    /** Weitere Reload-Anfrage, während einer läuft: danach ausführen. */
    public static CompletableFuture<Void> queue() {
        if (pending == null) pending = new CompletableFuture<>();
        return pending;
    }

    public static void tick(Minecraft mc) {
        if (reload == null) return;
        long now = System.currentTimeMillis();
        if (doneAt < 0 && reload.isDone()) {
            try {
                reload.checkExceptions();
                onFinish.accept(Optional.empty());
            } catch (Throwable t) {
                failed = true;
                onFinish.accept(Optional.of(t));
            }
            doneAt = now;
            progress = 1f;
            Screen s = mc.gui.screen();
            if (s != null) s.init(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
            if (pending != null) {
                CompletableFuture<Void> p = pending;
                pending = null;
                mc.reloadResourcePacks().thenRun(() -> p.complete(null));
            }
        }
        if (doneAt >= 0 && pending == null && now - doneAt > SHOW_DONE_MS + SLIDE_MS) reload = null;
    }

    /** Zeichnet den Kasten (aus HUD bzw. nach dem Screen aufgerufen). */
    public static void render(GuiGraphicsExtractor g) {
        if (reload == null) return;
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (doneAt < 0) {
            float target = Math.max(progress, reload.getActualProgress());
            progress += (target - progress) * 0.15f;
        }
        int state = doneAt < 0 ? ReloadToastView.LOADING : failed ? ReloadToastView.FAILED : ReloadToastView.DONE;

        // Ein-/Ausblenden
        float in = Math.min(1f, (now - start) / (float) SLIDE_MS);
        float out = doneAt < 0 ? 1f : 1f - Math.max(0f, Math.min(1f, (now - doneAt - SHOW_DONE_MS) / (float) SLIDE_MS));
        float vis = Math.min(ease(in), ease(out));
        if (vis <= 0.001f) return;

        int winH = Math.max(1, mc.getWindow().getHeight());
        double px = winH / 720.0;
        int w = (int) Math.ceil((ReloadToastView.W + 24) * px), h = (int) Math.ceil((ReloadToastView.H + 24) * px);
        String key = state + "|" + Math.round(progress * 100) + "|" + (state == ReloadToastView.LOADING ? (now / FRAME_MS) : 0) + "|" + w;
        if (texture == null || !key.equals(lastKey) && now - lastRender >= FRAME_MS || w != texW || h != texH) {
            lastKey = key;
            lastRender = now;
            redraw(mc, w, h, px, state, now - start);
        }
        double guiPerPx = (double) g.guiWidth() / Math.max(1, mc.getWindow().getWidth());
        int gw = (int) Math.round(w * guiPerPx), gh = (int) Math.round(h * guiPerPx);
        int margin = (int) Math.round(4 * px * guiPerPx);
        int x = g.guiWidth() - gw - margin + (int) Math.round((1 - vis) * 40 * px * guiPerPx);
        int y = margin;
        int alpha = Math.round(vis * 255);
        g.blit(RenderPipelines.GUI_TEXTURED, TEX, x, y, 0f, 0f, gw, gh, texW, texH, texW, texH, (alpha << 24) | 0xffffff);
    }

    private static float ease(float t) {
        t = Math.max(0, Math.min(1, t));
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    private static void redraw(Minecraft mc, int w, int h, double px, int state, long time) {
        texW = w;
        texH = h;
        if (image == null || image.getWidth() != w || image.getHeight() != h) image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = image.createGraphics();
        g2.setComposite(AlphaComposite.Clear);
        g2.fillRect(0, 0, w, h);
        g2.setComposite(AlphaComposite.SrcOver);
        g2.scale(px, px);
        g2.translate(12, 12);
        try {
            ReloadToastView.draw(new Ui(g2, new Frame()), state, progress, time);
        } catch (Throwable t) {
            System.err.println("[Meep] Reload-Kasten: " + t);
        }
        g2.dispose();
        if (texture == null || texture.getPixels() == null || texture.getPixels().getWidth() != w || texture.getPixels().getHeight() != h) {
            if (texture != null) mc.getTextureManager().release(TEX);
            texture = new DynamicTexture(TEX::toString, w, h, false);
            mc.getTextureManager().register(TEX, texture);
        }
        int[] src = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        NativeImage pixels = texture.getPixels();
        Pixels.upload(pixels, src, w, h);
        texture.upload();
    }
}
