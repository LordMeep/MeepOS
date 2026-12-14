package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.chat.ModernScoreboard;
import de.lordmeep.meep.data.MeepConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.scores.Objective;

/** Modernes Scoreboard an der rechten Seite. */
@Mixin(Hud.class)
public abstract class HudScoreboardMixin {
    @Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void meep$modernSidebar(GuiGraphicsExtractor g, Objective obj, CallbackInfo ci) {
        if (!MeepConfig.modernScoreboard) return;
        try {
            ModernScoreboard.render(g, obj);
            ci.cancel();
        } catch (Throwable t) {
            System.err.println("[Meep] Scoreboard: " + t);
        }
    }
}
