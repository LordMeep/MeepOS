package de.lordmeep.meep.mixin;

import de.lordmeep.meep.screen.SharpItem;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import de.lordmeep.meep.screen.MeepScreen;

import net.minecraft.client.renderer.item.ItemStackRenderState;

/**
 * Große Item-Icons scharf: Minecraft rendert Items in Menüs vor (16 × GUI-Skalierung Pixel) und skaliert das Bild dann
 * nur hoch – das wird pixelig. Zeichnet MeepOS ein vergrößertes Icon, merkt sich der Item-Zustand die Vergrößerung und
 * gilt als „übergroß“: dann rendert das Spiel ihn in ein eigenes Bild in genau der Größe, in der er zu sehen ist.
 */
@Mixin(ItemStackRenderState.class)
public abstract class ItemOversizeMixin implements SharpItem {

    @Unique
    private float meep$scale;

    @Override
    public float meep$scale() {
        return meep$scale;
    }

    @Inject(method = "isOversizedInGui", at = @At("HEAD"), cancellable = true)
    private void meep$sharpWhenScaled(CallbackInfoReturnable<Boolean> cir) {
        if (MeepScreen.sharpScale > 0) meep$scale = MeepScreen.sharpScale;
        if (meep$scale > 0) cir.setReturnValue(true);
    }
}
