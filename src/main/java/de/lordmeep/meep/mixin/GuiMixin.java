package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.MeepOS;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;

/** Fängt jedes setScreen ab und tauscht Titel- und Pausemenü gegen die Meep-Versionen. */
@Mixin(Gui.class)
public abstract class GuiMixin {

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen meep$replaceScreen(Screen screen) {
        return MeepOS.replace(screen);
    }

    /** Ressourcen-Neuladen im Spiel: kein Vollbild-Ladescreen, stattdessen läuft es im Hintergrund (MeepReload). */
    @Inject(method = "setOverlay", at = @At("HEAD"), cancellable = true)
    private void meep$backgroundReload(Overlay overlay, CallbackInfo ci) {
        if (overlay instanceof LoadingOverlay lo && de.lordmeep.meep.screen.MeepReload.intercept((LoadingOverlayAccessor) lo)) ci.cancel();
    }
}
