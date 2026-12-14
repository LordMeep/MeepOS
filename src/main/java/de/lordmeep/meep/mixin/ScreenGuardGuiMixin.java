package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import de.lordmeep.meep.screen.ScreenGuard;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Absturzsicherung: Öffnen und Zeichnen von Meep-Screens (siehe {@link ScreenGuard}). */
@Mixin(Gui.class)
public abstract class ScreenGuardGuiMixin {

    @WrapOperation(method = "setScreen", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;init(II)V"), require = 0)
    private void meep$guardInit(Screen s, int w, int h, Operation<Void> op) {
        ScreenGuard.run(s, "Öffnen", () -> op.call(s, w, h));
    }

    @WrapOperation(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;extractRenderStateWithTooltipAndSubtitles(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IIF)V"), require = 0)
    private void meep$guardRender(Screen s, GuiGraphicsExtractor g, int mx, int my, float delta, Operation<Void> op) {
        ScreenGuard.run(s, "Zeichnen", () -> op.call(s, g, mx, my, delta));
    }
}
