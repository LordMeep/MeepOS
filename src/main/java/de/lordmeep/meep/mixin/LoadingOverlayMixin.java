package de.lordmeep.meep.mixin;

import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;

import de.lordmeep.meep.screen.MeepLoading;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.resources.Identifier;

/**
 * Ressourcen im Vordergrund neu laden (Hintergrund-Laden aus, Server-Packs …): statt des roten Mojang-Bildschirms
 * ein ruhiger Meep-Ladebildschirm. Die Logik (Fortschritt, Fertigstellen, Ausblenden) bleibt Vanilla – nur das
 * Zeichnen wird ersetzt. Der allererste Ladevorgang beim Spielstart bleibt Vanilla.
 */
@Mixin(LoadingOverlay.class)
public abstract class LoadingOverlayMixin {

    @Shadow @Final private boolean fadeIn;
    @Shadow private float currentProgress;
    @Shadow private long fadeOutStart;
    @Shadow private long fadeInStart;

    private boolean meep$active() {
        return fadeIn && MeepLoading.enabled();
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), require = 0)
    private void meep$fill(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color, Operation<Void> op) {
        if (!meep$active()) op.call(g, x0, y0, x1, y1, color);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blit(Lcom/mojang/renderpearl/api/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIFFIIIIIII)V"), require = 0)
    private void meep$logo(GuiGraphicsExtractor g, RenderPipeline p, Identifier id, int x, int y, float u, float v, int w, int h, int uw, int vh, int tw, int th,
                           int color, Operation<Void> op) {
        if (!meep$active()) op.call(g, p, id, x, y, u, v, w, h, uw, vh, tw, th, color);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/ARGB;setVector4fFromARGB32(Lorg/joml/Vector4f;I)Lorg/joml/Vector4f;"), require = 0)
    private Vector4f meep$clear(Vector4f vec, int color, Operation<Vector4f> op) {
        return op.call(vec, meep$active() ? 0xff07090d : color);
    }

    @Inject(method = "extractProgressBar", at = @At("HEAD"), cancellable = true, require = 0)
    private void meep$bar(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, float alpha, CallbackInfo ci) {
        if (meep$active()) ci.cancel();
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void meep$draw(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        if (!meep$active()) return;
        long now = net.minecraft.util.Util.getMillis();
        float fo = fadeOutStart > -1 ? (now - fadeOutStart) / 1000f : -1f;
        float fi = fadeInStart > -1 ? (now - fadeInStart) / 500f : 0f;
        float a = fo >= 1f ? 1f - Math.min(1f, fo - 1f) : Math.max(0f, Math.min(1f, fi));
        if (a <= 0.001f) return;
        MeepLoading.renderPackReload(g, mx, my, currentProgress, fo >= 0f, a);
    }
}
