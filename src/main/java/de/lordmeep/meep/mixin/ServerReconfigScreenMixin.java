package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.screen.MeepLoading;
import net.minecraft.client.gui.screens.multiplayer.ServerReconfigScreen;

/** Legt den Vanilla-„Disconnect“-Knopf unter den Meep-Knopf (gezeichnet in ScreenMessageMixin). */
@Mixin(ServerReconfigScreen.class)
public abstract class ServerReconfigScreenMixin {

    @Inject(method = "repositionElements", at = @At("TAIL"))
    private void meep$layout(CallbackInfo ci) {
        MeepLoading.layoutReconfig((ServerReconfigScreen) (Object) this);
    }
}
