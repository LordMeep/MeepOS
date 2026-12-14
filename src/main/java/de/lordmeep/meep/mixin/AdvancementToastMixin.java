package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.screen.ToastPainter;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.AdvancementToast;
import net.minecraft.world.item.ItemStack;

/** Erfolge im Meep-Stil. */
@Mixin(AdvancementToast.class)
public abstract class AdvancementToastMixin {

    @Shadow @Final private AdvancementHolder advancement;
    @Shadow @Final private ItemStack iconItem;

    public int width() {
        return ToastPainter.enabled() ? 210 : 160;
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void meep$draw(GuiGraphicsExtractor g, Font font, long time, CallbackInfo ci) {
        if (!ToastPainter.enabled()) return;
        var display = advancement.value().display().orElse(null);
        if (display == null) return;
        ToastPainter.Content ct = new ToastPainter.Content();
        AdvancementType type = display.type();
        ct.kicker = switch (type) {
            case CHALLENGE -> "Challenge complete!";
            case GOAL -> "Goal reached";
            default -> "Advancement made";
        };
        if (type == AdvancementType.CHALLENGE) ct.kickerColor = 0xd8b4fe;
        ct.title = display.title().getString();
        ct.item = iconItem;
        ToastPainter.paint(g, this, width(), 32, ct);
        ci.cancel();
    }
}
