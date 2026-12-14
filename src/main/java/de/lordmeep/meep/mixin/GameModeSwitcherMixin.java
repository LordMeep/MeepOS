package de.lordmeep.meep.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.chat.ModernGameModeSwitcher;
import de.lordmeep.meep.data.MeepConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.debug.GameModeSwitcherScreen;

/** Kleiner, runder Spielmodus-Wechsler – die Logik (Tasten, Maus, Befehl) bleibt Vanilla. */
@Mixin(GameModeSwitcherScreen.class)
public abstract class GameModeSwitcherMixin {
    @Shadow @Final private List<GameModeSwitcherScreen.GameModeSlot> slots;

    /** Vanilla-Hintergrund (das große Fenster) nicht zeichnen */
    @Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
    private void meep$noBackground(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        if (MeepConfig.modernGameModeSwitcher) ci.cancel();
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void meep$small(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        if (!MeepConfig.modernGameModeSwitcher) return;
        try {
            if (ModernGameModeSwitcher.render((Screen) (Object) this, g, slots)) ci.cancel();
        } catch (Throwable t) {
            System.err.println("[Meep] Spielmodus-Wechsler: " + t);
        }
    }
}
