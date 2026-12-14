package de.lordmeep.meep.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.chat.ModernTab;
import de.lordmeep.meep.data.MeepConfig;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;

/** Moderne Tabliste: zeichnet statt Vanilla, mit genau den Daten des Servers. */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabOverlayMixin {
    @Shadow private Component header;
    @Shadow private Component footer;

    @Shadow
    private List<PlayerInfo> getPlayerInfos() {
        throw new AssertionError();
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void meep$modernTab(GuiGraphicsExtractor g, int width, Scoreboard sb, Objective obj, CallbackInfo ci) {
        if (!MeepConfig.modernTab) return;
        try {
            ModernTab.render((PlayerTabOverlay) (Object) this, g, width, sb, obj, header, footer, getPlayerInfos());
            ci.cancel();
        } catch (Throwable t) {
            // nie das Spiel abstürzen lassen: dann eben die normale Tabliste
            System.err.println("[Meep] Tabliste: " + t);
        }
    }

    @Inject(method = "setVisible", at = @At("HEAD"))
    private void meep$visible(boolean v, CallbackInfo ci) {
        ModernTab.visible(v);
    }
}
