package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.screen.Vibes;

import net.minecraft.client.sounds.MusicManager;

/** Solange im Hauptmenü ein Vibe läuft, startet Minecraft keine Menümusik. */
@Mixin(MusicManager.class)
public abstract class MusicManagerMixin {

    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void meep$quietWithVibe(CallbackInfo ci) {
        if (Vibes.audible()) ci.cancel();
    }
}
