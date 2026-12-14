package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import de.lordmeep.meep.chat.ModernChat;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.input.MouseButtonEvent;

@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {

    @Shadow protected EditBox input;

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void meep$panel(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        ModernChat.screenInput = input;
        ModernChat.screenBegin((ChatScreen) (Object) this, g, mx, my);
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V", ordinal = 0), require = 0)
    private void meep$input(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color, Operation<Void> op) {
        if (!ModernChat.inputBackground((ChatScreen) (Object) this, g, input)) op.call(g, x0, y0, x1, y1, color);
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void meep$overlay(GuiGraphicsExtractor g, int mx, int my, float pt, CallbackInfo ci) {
        ModernChat.screenEnd((ChatScreen) (Object) this, g, mx, my);
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void meep$click(MouseButtonEvent e, boolean dbl, CallbackInfoReturnable<Boolean> cir) {
        if (ModernChat.click((ChatScreen) (Object) this, e.x(), e.y(), e.button())) cir.setReturnValue(true);
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private void meep$key(net.minecraft.client.input.KeyEvent e, CallbackInfoReturnable<Boolean> cir) {
        if (ModernChat.key((ChatScreen) (Object) this, input, e)) cir.setReturnValue(true);
    }

    @Inject(method = "removed", at = @At("HEAD"))
    private void meep$removed(CallbackInfo ci) {
        ModernChat.closeMenu();
        ModernChat.chatClosed(input);
    }
}
