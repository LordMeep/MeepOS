package de.lordmeep.meep.mixin;

import de.lordmeep.meep.screen.SharpItem;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.item.TrackingItemStackRenderState;
import net.minecraft.client.renderer.state.gui.GuiItemRenderState;

/** Vergrößerte Icons: eigenes Bild, so groß wie das Icon, um die Mitte des 16er-Felds. */
@Mixin(GuiItemRenderState.class)
public abstract class SharpItemBoundsMixin {

    @Shadow @Final private TrackingItemStackRenderState itemStackRenderState;
    @Shadow @Final private int x;
    @Shadow @Final private int y;

    @Inject(method = "calculateOversizedItemBounds", at = @At("HEAD"), cancellable = true)
    private void meep$sharpBounds(CallbackInfoReturnable<ScreenRectangle> cir) {
        float s = ((SharpItem) itemStackRenderState).meep$scale();
        if (s <= 0) return;
        int w = Math.round(16 * s);
        cir.setReturnValue(new ScreenRectangle(x + 8 - w / 2, y + 8 - w / 2, w, w));
    }
}
