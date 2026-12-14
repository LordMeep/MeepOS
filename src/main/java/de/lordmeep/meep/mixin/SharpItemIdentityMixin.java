package de.lordmeep.meep.mixin;

import de.lordmeep.meep.screen.SharpItem;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.item.TrackingItemStackRenderState;

/** Dasselbe Item in zwei Größen braucht zwei eigene Bilder – sonst überschreibt das eine das andere. */
@Mixin(TrackingItemStackRenderState.class)
public abstract class SharpItemIdentityMixin {

    @Inject(method = "getModelIdentity", at = @At("RETURN"), cancellable = true)
    private void meep$sizedIdentity(CallbackInfoReturnable<Object> cir) {
        float s = ((SharpItem) this).meep$scale();
        if (s > 0) cir.setReturnValue(java.util.List.of(cir.getReturnValue(), s));
    }
}
