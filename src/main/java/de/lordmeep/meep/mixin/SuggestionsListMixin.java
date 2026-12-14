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
import com.mojang.brigadier.suggestion.Suggestion;

import de.lordmeep.meep.chat.ModernChat;
import de.lordmeep.meep.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.Rect2i;

/** Befehlsvorschläge im Chat als Meep-Karte. Vorschlagstext bleibt in Minecraft-Schrift und -Farben. */
@Mixin(targets = "net.minecraft.client.gui.components.CommandSuggestions$SuggestionsList")
public abstract class SuggestionsListMixin {

    @Shadow @Final private Rect2i rect;
    @Shadow @Final private List<Suggestion> suggestionList;
    @Shadow private int offset;
    @Shadow private int current;

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void meep$card(GuiGraphicsExtractor g, int mx, int my, CallbackInfo ci) {
        if (!ModernChat.isChat(Minecraft.getInstance().gui.screen())) return;
        int x0 = rect.getX() - 3, y0 = rect.getY() - 3, x1 = rect.getX() + rect.getWidth() + 3, y1 = rect.getY() + rect.getHeight() + 3;
        ModernChat.round(g, ModernChat.ROUND, x0, y0, x1, y1, ModernChat.card(0.96f));
        ModernChat.round(g, ModernChat.RING, x0, y0, x1, y1, 0x24ffffff);
        int row = current - offset;
        int rows = rect.getHeight() / 12;
        if (row >= 0 && row < rows) {
            int c1 = Theme.accent().c1();
            ModernChat.round(g, ModernChat.ROUND, rect.getX() - 1, rect.getY() + row * 12, rect.getX() + rect.getWidth() + 1,
                    rect.getY() + row * 12 + 12, (0x2e << 24) | (c1 & 0xffffff));
        }
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"), require = 0)
    private void meep$fill(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int color, Operation<Void> op) {
        if (!ModernChat.isChat(Minecraft.getInstance().gui.screen())) {
            op.call(g, x0, y0, x1, y1, color);
            return;
        }
        // Punktlinien (mehr Einträge oben/unten) leiser, Zeilenhintergründe weg
        if (color == -1) op.call(g, x0, y0, x1, y1, 0x55ffffff);
    }
}
