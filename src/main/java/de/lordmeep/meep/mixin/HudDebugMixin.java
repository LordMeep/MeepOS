package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.chat.DebugAccess;
import de.lordmeep.meep.chat.ModernDebug;
import de.lordmeep.meep.data.MeepConfig;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;

/**
 * F3-Karten als Teil des HUD zeichnen: damit liegen Pausemenü, andere Menüs, Toasts und Screenshot-Meldungen darüber
 * (Vanilla zeichnet F3 erst ganz am Schluss, über allem).
 */
@Mixin(Hud.class)
public abstract class HudDebugMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void meep$debugCards(GuiGraphicsExtractor g, DeltaTracker dt, CallbackInfo ci) {
        if (!MeepConfig.modernDebug) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            if (!mc.isGameLoadFinished() || mc.debugEntries.getCurrentlyEnabled().isEmpty() && !ModernDebug.animating()) return;
            var screen = mc.gui.screen();
            if (mc.gui.hud.isHidden() && screen == null) return; // F1
            if (screen instanceof net.minecraft.client.gui.screens.debug.DebugOptionsScreen
                    || screen instanceof de.lordmeep.meep.screen.MeepDebugOptionsScreen
                    || screen instanceof de.lordmeep.meep.screen.MeepHudEditorScreen) return;
            DebugAccess a = (DebugAccess) mc.gui.hud.getDebugOverlay();
            g.nextStratum();
            ModernDebug.render(g, a.meep$level(), a.meep$clientChunk(), a.meep$serverChunk());
        } catch (Throwable t) {
            System.err.println("[Meep] F3: " + t);
        }
    }
}
