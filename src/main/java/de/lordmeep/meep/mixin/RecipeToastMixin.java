package de.lordmeep.meep.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.screen.ToastPainter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.RecipeToast;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.world.item.ItemStack;

/** „Neue Rezepte“ im Meep-Stil (wechselt wie Vanilla durch die freigeschalteten Items). */
@Mixin(RecipeToast.class)
public abstract class RecipeToastMixin {

    @Shadow @Final private List<?> recipeItems;

    public int width() {
        return ToastPainter.enabled() ? 210 : 160;
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void meep$draw(GuiGraphicsExtractor g, Font font, long time, CallbackInfo ci) {
        if (!ToastPainter.enabled() || recipeItems.isEmpty()) return;
        int n = recipeItems.size();
        // wie Vanilla: alle paar Sekunden das nächste Item zeigen
        int idx = (int) ((time / Math.max(1L, (long) (5000.0 / n))) % n);
        ItemStack item = ItemStack.EMPTY;
        try {
            Object entry = recipeItems.get(idx);
            item = (ItemStack) entry.getClass().getMethod("unlockedItem").invoke(entry);
        } catch (Throwable ignored) {
        }
        ToastPainter.Content ct = new ToastPainter.Content();
        ct.kicker = n == 1 ? "New recipe unlocked" : n + " new recipes unlocked";
        ct.title = item.isEmpty() ? "Check your recipe book" : item.getHoverName().getString();
        ct.item = item;
        ToastPainter.paint(g, this, width(), Toast.SLOT_HEIGHT, ct);
        ci.cancel();
    }
}
