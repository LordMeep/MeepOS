package de.lordmeep.meep.mixin;

import java.util.concurrent.CompletableFuture;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import de.lordmeep.meep.screen.MeepReload;
import net.minecraft.client.GameLoadCookie;
import net.minecraft.client.Minecraft;

/** Während Meep im Hintergrund nachlädt: weitere Reload-Anfragen hinten anstellen statt parallel zu starten. */
@Mixin(Minecraft.class)
public abstract class ReloadMixin {

    @Inject(method = "reloadResourcePacks(ZLnet/minecraft/client/GameLoadCookie;)Ljava/util/concurrent/CompletableFuture;",
            at = @At("HEAD"), cancellable = true)
    private void meep$queueReload(boolean recovery, GameLoadCookie cookie, CallbackInfoReturnable<CompletableFuture<Void>> cir) {
        if (!recovery && MeepReload.isActive()) cir.setReturnValue(MeepReload.queue());
    }
}
