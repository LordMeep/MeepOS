package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.screen.MeepLoading;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;

/** Kurze Meldungs-Screens („Saving world“, „Preparing world …“) im Meep-Stil. */
@Mixin(Screen.class)
public abstract class ScreenMessageMixin {

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void meep$message(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        Object self = this;
        if (self.getClass() == GenericMessageScreen.class && MeepLoading.enabled()) {
            Screen s = (Screen) self;
            MeepLoading.renderMessage(s, g, mouseX, mouseY, s.getTitle().getString());
            ci.cancel();
        } else if (self.getClass() == net.minecraft.client.gui.screens.multiplayer.ServerReconfigScreen.class && MeepLoading.enabled()) {
            MeepLoading.renderReconfig((Screen) self, g, mouseX, mouseY);
            ci.cancel();
        }
    }
}
