package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.screen.MeepConnect;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.network.chat.Component;

/** Zeichnet „Connecting…“ im Meep-Stil; die Verbindungslogik und der Abbrechen-Button bleiben Vanilla. */
@Mixin(ConnectScreen.class)
public abstract class ConnectScreenMixin {

    @Shadow private Component status;

    @Inject(method = "init", at = @At("TAIL"))
    private void meep$layout(CallbackInfo ci) {
        MeepConnect.layout((ConnectScreen) (Object) this);
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void meep$render(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (MeepConnect.render((ConnectScreen) (Object) this, g, mouseX, mouseY, delta, status)) ci.cancel();
    }
}
