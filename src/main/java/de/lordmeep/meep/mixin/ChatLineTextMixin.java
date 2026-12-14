package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import de.lordmeep.meep.chat.ModernChat;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.util.FormattedCharSequence;

/** Text einer Chatzeile: Trennlinien im offenen Chat gedimmt, danach ggf. das „×N“-Badge. */
@Mixin(targets = "net.minecraft.client.gui.components.ChatComponent$1")
public abstract class ChatLineTextMixin {

    @Inject(method = "accept", at = @At("HEAD"), require = 0)
    private void meep$line(GuiMessage.Line line, int i, float alpha, CallbackInfo ci) {
        ModernChat.textLine = line;
    }

    @WrapOperation(method = "accept", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;handleMessage(IFLnet/minecraft/util/FormattedCharSequence;)Z"), require = 0)
    private boolean meep$text(ChatComponent.ChatGraphicsAccess access, int y, float a, FormattedCharSequence text, Operation<Boolean> op) {
        GuiMessage.Line line = ModernChat.textLine;
        boolean r = op.call(access, y, ModernChat.textAlpha(line, a), text);
        ModernChat.afterText(line, y, a);
        return r;
    }
}
