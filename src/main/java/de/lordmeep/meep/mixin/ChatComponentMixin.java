package de.lordmeep.meep.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import de.lordmeep.meep.chat.ModernChat;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;

/**
 * Modernes Chatfenster. Vanilla zeichnet die Nachrichten weiterhin selbst; wir geben ihm nur eine aufbereitete
 * Zeilenliste (gruppiert, Trennlinien weg im geschlossenen Chat) und ersetzen die Hintergründe.
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V",
            at = @At("HEAD"))
    private void meep$begin(GuiGraphicsExtractor g, Font font, int ticks, int mx, int my, ChatComponent.DisplayMode mode, boolean ins, CallbackInfo ci) {
        ModernChat.begin((ChatComponent) (Object) this, g, mode.foreground, ticks, g.guiHeight());
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V",
            at = @At("RETURN"))
    private void meep$end(GuiGraphicsExtractor g, Font font, int ticks, int mx, int my, ChatComponent.DisplayMode mode, boolean ins, CallbackInfo ci) {
        ModernChat.end();
    }

    @Inject(method = "captureClickableText", at = @At("HEAD"))
    private void meep$beginClick(ActiveTextCollector c, int guiH, int ticks, ChatComponent.DisplayMode mode, CallbackInfo ci) {
        ModernChat.beginLayout((ChatComponent) (Object) this, mode.foreground, ticks, guiH);
    }

    @Inject(method = "captureClickableText", at = @At("RETURN"))
    private void meep$endClick(ActiveTextCollector c, int guiH, int ticks, ChatComponent.DisplayMode mode, CallbackInfo ci) {
        ModernChat.endLayout();
    }

    /** Vanilla bekommt beim Durchlaufen der Zeilen unsere aufbereitete Liste. */
    @Redirect(method = "forEachLine", at = @At(value = "FIELD",
            target = "Lnet/minecraft/client/gui/components/ChatComponent;trimmedMessages:Ljava/util/List;"), require = 0)
    private List<GuiMessage.Line> meep$view(ChatComponent self) {
        return ModernChat.view(((ChatComponentAccessor) self).meep$lines());
    }

    /** Eine gemeinsame Fläche hinter dem geschlossenen Chat. */
    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;forEachLine(Lnet/minecraft/client/gui/components/ChatComponent$AlphaCalculator;Lnet/minecraft/client/gui/components/ChatComponent$LineConsumer;)I",
                    ordinal = 0), require = 0)
    private void meep$surface(ChatComponent.ChatGraphicsAccess access, int guiH, int ticks, ChatComponent.DisplayMode mode, CallbackInfo ci) {
        ModernChat.surface(guiH);
    }

    /** Merkt sich die Zeile, deren Hintergrund gleich gezeichnet wird. */
    @Inject(method = "lambda$extractRenderState$1", at = @At("HEAD"), require = 0)
    private static void meep$line(int chatBottom, int entryHeight, ChatComponent.ChatGraphicsAccess access, int width, float bg,
                                  GuiMessage.Line line, int i, float alpha, CallbackInfo ci) {
        ModernChat.currentLine = line;
    }

    @WrapOperation(method = "lambda$extractRenderState$1", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;fill(IIIII)V"), require = 0)
    private static void meep$lineBg(ChatComponent.ChatGraphicsAccess access, int x0, int y0, int x1, int y1, int color, Operation<Void> op) {
        if (!ModernChat.lineBackground(ModernChat.currentLine, x0, y0, x1, y1, color)) op.call(access, x0, y0, x1, y1, color);
    }

    @WrapOperation(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;fill(IIIII)V", ordinal = 2), require = 0)
    private void meep$bar(ChatComponent.ChatGraphicsAccess access, int x0, int y0, int x1, int y1, int color, Operation<Void> op) {
        op.call(access, x0, y0, x1, y1, ModernChat.scrollbarColor(color));
    }

    @WrapOperation(method = "extractRenderState(Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;IILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent$ChatGraphicsAccess;fill(IIIII)V", ordinal = 3), require = 0)
    private void meep$barEdge(ChatComponent.ChatGraphicsAccess access, int x0, int y0, int x1, int y1, int color, Operation<Void> op) {
        if (!ModernChat.active()) op.call(access, x0, y0, x1, y1, color);
    }

    @Inject(method = "logChatMessage", at = @At("HEAD"))
    private void meep$logged(GuiMessage msg, CallbackInfo ci) {
        ModernChat.onMessage((ChatComponent) (Object) this, msg);
    }

    /** Lange Chat-History (statt 100 Zeilen). */
    @ModifyConstant(method = {"addMessageToDisplayQueue", "addMessageToQueue"}, constant = @Constant(intValue = 100), require = 0)
    private int meep$history(int vanilla) {
        return ModernChat.historyLimit(vanilla);
    }
}
