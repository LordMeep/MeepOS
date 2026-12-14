package de.lordmeep.meep.mixin;

import de.lordmeep.meep.screen.SharpItem;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.state.gui.pip.OversizedItemRenderState;

/** …und das Item darin in genau dieser Größe rendern (statt 16 Einheiten pro Block). */
@Mixin(OversizedItemRenderState.class)
public abstract class SharpItemScaleMixin {

    @Inject(method = "scale", at = @At("HEAD"), cancellable = true)
    private void meep$sharpScale(CallbackInfoReturnable<Float> cir) {
        float s = ((SharpItem) ((OversizedItemRenderState) (Object) this).guiItemRenderState().itemStackRenderState()).meep$scale();
        if (s > 0) cir.setReturnValue(16f * s);
    }
}
