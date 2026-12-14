package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.screen.MeepLoading;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;

/** „Loading world“ im Meep-Stil (Portale bleiben Vanilla). */
@Mixin(LevelLoadingScreen.class)
public abstract class LevelLoadingScreenMixin {

    @Shadow private LevelLoadTracker loadTracker;
    @Shadow private float smoothedProgress;
    @Shadow private LevelLoadingScreen.Reason reason;

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void meep$render(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!MeepLoading.enabled() || reason != LevelLoadingScreen.Reason.OTHER) return;
        MeepLoading.renderLevel((LevelLoadingScreen) (Object) this, g, mouseX, mouseY, smoothedProgress,
                loadTracker != null && loadTracker.hasProgress());
        ci.cancel();
    }
}
