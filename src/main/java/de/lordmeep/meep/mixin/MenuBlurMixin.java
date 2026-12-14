package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import de.lordmeep.meep.screen.MeepSplash;
import net.minecraft.client.Options;

/** Menü-Blur beim Startbildschirm aus, beim Übergang langsam einblenden. */
@Mixin(Options.class)
public abstract class MenuBlurMixin {

    @Inject(method = "getMenuBackgroundBlurriness", at = @At("RETURN"), cancellable = true)
    private void meep$blur(CallbackInfoReturnable<Integer> cir) {
        float s = MeepSplash.blur();
        if (s < 1f) cir.setReturnValue(Math.round(cir.getReturnValueI() * s));
    }
}
