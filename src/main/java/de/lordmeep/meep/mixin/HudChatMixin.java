package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import de.lordmeep.meep.data.MeepConfig;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.ChatComponent;

/** Lange Chat-History: Chat bleibt beim Wechsel von Server/Welt erhalten. */
@Mixin(Hud.class)
public abstract class HudChatMixin {
    @WrapOperation(method = "onDisconnected", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ChatComponent;clearMessages(Z)V"), require = 0)
    private void meep$keep(ChatComponent chat, boolean all, Operation<Void> op) {
        if (!MeepConfig.chatLongHistory) op.call(chat, all);
    }
}
