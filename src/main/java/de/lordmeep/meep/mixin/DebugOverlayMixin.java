package de.lordmeep.meep.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.data.MeepConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Moderner F3-Screen. Läuft vor anderen F3-Mods (Priorität 500): zeichnet die Karten und blendet den Vanilla-Text aus.
 * Die Diagramme (Alt+F3 usw.) zeichnet weiter Vanilla. Ist z. B. BetterF3 installiert, wird dessen Anzeige übersprungen,
 * solange unsere eingeschaltet ist.
 */
@Mixin(value = DebugScreenOverlay.class, priority = 500)
public abstract class DebugOverlayMixin implements de.lordmeep.meep.chat.DebugAccess {
    @Shadow @Final private Minecraft minecraft;

    @Shadow
    private Level getLevel() {
        throw new AssertionError();
    }

    @Shadow
    private LevelChunk getClientChunk() {
        throw new AssertionError();
    }

    @Shadow
    private LevelChunk getServerChunk() {
        throw new AssertionError();
    }

    @Override
    public Level meep$level() {
        return getLevel();
    }

    @Override
    public LevelChunk meep$clientChunk() {
        return getClientChunk();
    }

    @Override
    public LevelChunk meep$serverChunk() {
        return getServerChunk();
    }

    @Unique
    private boolean meep$active;

    @Unique
    private static final boolean meep$otherF3 = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("betterf3");

    /**
     * Unsere Karten zeichnet {@link HudDebugMixin} schon mit dem HUD (also unter Menüs, Toasts usw.). Hier nur noch
     * den Vanilla-Text (bzw. eine andere F3-Mod) ausblenden; Diagramme bleiben.
     */
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void meep$cards(GuiGraphicsExtractor g, CallbackInfo ci) {
        meep$active = false;
        if (!MeepConfig.modernDebug) return;
        Minecraft mc = minecraft;
        if (!mc.isGameLoadFinished() || mc.debugEntries.getCurrentlyEnabled().isEmpty()) return;
        meep$active = true;
        if (meep$otherF3) ci.cancel();
    }

    @Inject(method = "extractLines", at = @At("HEAD"), cancellable = true)
    private void meep$noText(GuiGraphicsExtractor g, List<String> lines, boolean left, int x, CallbackInfo ci) {
        if (meep$active) ci.cancel();
    }
}
