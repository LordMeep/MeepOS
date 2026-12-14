package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.screen.MeepGameRulesScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundGameRuleValuesPacket;

/** Game-Rule-Werte vom Server auch an den Meep-Screen weitergeben (Vanilla prüft nur auf seinen eigenen Screen). */
@Mixin(ClientPacketListener.class)
public abstract class GameRuleValuesMixin {

    @Inject(method = "handleGameRuleValues", at = @At("TAIL"))
    private void meep$values(ClientboundGameRuleValuesPacket packet, CallbackInfo ci) {
        if (Minecraft.getInstance().gui.screen() instanceof MeepGameRulesScreen s) s.receiveValues(packet.values());
    }
}
