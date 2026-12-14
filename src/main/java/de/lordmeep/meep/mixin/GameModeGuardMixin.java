package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import de.lordmeep.meep.data.DurabilityGuard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/** Haltbarkeits-Schutz: geschützte Werkzeuge an der Grenze nicht mehr benutzen. */
@Mixin(MultiPlayerGameMode.class)
public abstract class GameModeGuardMixin {

    @Inject(method = "startDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void meep$start(BlockPos pos, Direction dir, CallbackInfoReturnable<Boolean> cir) {
        if (DurabilityGuard.blockFor(Minecraft.getInstance())) cir.setReturnValue(false);
    }

    @Inject(method = "continueDestroyBlock", at = @At("HEAD"), cancellable = true)
    private void meep$continue(BlockPos pos, Direction dir, CallbackInfoReturnable<Boolean> cir) {
        if (DurabilityGuard.blockFor(Minecraft.getInstance())) cir.setReturnValue(false);
    }

    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void meep$attack(Player player, Entity target, CallbackInfo ci) {
        if (DurabilityGuard.block(player.getMainHandItem())) ci.cancel();
    }

    @Inject(method = "useItem", at = @At("HEAD"), cancellable = true)
    private void meep$use(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> cir) {
        if (DurabilityGuard.block(player.getItemInHand(hand))) cir.setReturnValue(InteractionResult.FAIL);
    }
}
