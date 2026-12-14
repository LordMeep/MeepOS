package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.data.MeepData;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;

/** Zählt gecraftete Items für die Session-Kacheln im Pausemenü. */
@Mixin(ResultSlot.class)
public abstract class ResultSlotMixin {

    @Shadow @Final private Player player;
    @Shadow private int removeCount;

    @Inject(method = "checkTakeAchievements", at = @At("HEAD"))
    private void meep$countCrafted(ItemStack stack, CallbackInfo ci) {
        if (removeCount > 0 && player != null && player.level().isClientSide()) MeepData.count(MeepData.CRAFTED, removeCount);
    }
}
