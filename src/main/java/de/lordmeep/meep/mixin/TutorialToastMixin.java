package de.lordmeep.meep.mixin;

import java.util.ArrayList;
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
import net.minecraft.client.gui.components.toasts.TutorialToast;
import net.minecraft.util.FormattedCharSequence;

/** Tutorial-Hinweise (z. B. „Move with WASD“) im Meep-Stil. */
@Mixin(TutorialToast.class)
public abstract class TutorialToastMixin {

    @Shadow @Final private TutorialToast.Icons icon;
    @Shadow @Final private List<FormattedCharSequence> lines;
    @Shadow private float smoothedProgress;
    @Shadow @Final private boolean progressable;

    public int width() {
        return ToastPainter.enabled() ? 210 : 160;
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void meep$draw(GuiGraphicsExtractor g, Font font, long time, CallbackInfo ci) {
        if (!ToastPainter.enabled()) return;
        ToastPainter.Content ct = new ToastPainter.Content();
        ct.icon = switch (icon.name()) {
            case "MOVEMENT_KEYS" -> "keyboard";
            case "MOUSE" -> "mouse";
            case "TREE" -> "tree";
            case "RECIPE_BOOK" -> "book";
            case "WOODEN_PLANKS" -> "box";
            case "SOCIAL_INTERACTIONS" -> "people";
            case "RIGHT_CLICK" -> "cursor";
            default -> "info";
        };
        List<String> ls = new ArrayList<>();
        for (FormattedCharSequence l : lines) ls.add(ToastPainter.text(l));
        if (!ls.isEmpty()) ct.title = ls.remove(0);
        ct.lines = ls;
        ct.progress = progressable ? smoothedProgress : -1f;
        ToastPainter.paint(g, this, width(), ((TutorialToast) (Object) this).height(), ct);
        ci.cancel();
    }
}
