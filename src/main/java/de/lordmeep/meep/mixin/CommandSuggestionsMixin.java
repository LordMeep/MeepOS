package de.lordmeep.meep.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import de.lordmeep.meep.chat.ModernChat;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.FormattedCharSequence;

/** Befehlshilfe (Syntax/Fehler über dem Eingabefeld) als eine runde Karte statt schwarzer Balken. */
@Mixin(CommandSuggestions.class)
public abstract class CommandSuggestionsMixin {

    @Shadow @Final private Screen screen;
    @Shadow @Final private List<FormattedCharSequence> commandUsage;
    @Shadow private int commandUsagePosition;
    @Shadow private int commandUsageWidth;
    @Shadow @Final private boolean anchorToBottom;

    @Inject(method = "extractUsage", at = @At("HEAD"))
    private void meep$usageCard(GuiGraphicsExtractor g, CallbackInfo ci) {
        if (!ModernChat.isChat(screen) || commandUsage.isEmpty()) return;
        int n = commandUsage.size();
        int top, bottom;
        if (anchorToBottom) {
            top = screen.height - 27 - 12 * (n - 1);
            bottom = screen.height - 27 + 12;
        } else {
            top = 72;
            bottom = 72 + 12 * n;
        }
        int x0 = commandUsagePosition - 4, x1 = commandUsagePosition + commandUsageWidth + 4;
        ModernChat.round(g, ModernChat.ROUND, x0, top - 1, x1, bottom, ModernChat.card(0.94f));
        ModernChat.round(g, ModernChat.RING, x0, top - 1, x1, bottom, 0x24ffffff);
    }

    @WrapOperation(method = "extractUsage", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), require = 0)
    private void meep$usageFill(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color, Operation<Void> op) {
        if (!ModernChat.isChat(screen)) op.call(g, x0, y0, x1, y1, color);
    }
}
