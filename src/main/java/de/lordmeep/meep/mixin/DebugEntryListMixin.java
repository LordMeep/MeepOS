package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import de.lordmeep.meep.data.MeepConfig;
import net.minecraft.client.gui.components.debug.DebugScreenEntryList;

/**
 * F3 ein/aus, solange unser F3 aktiv ist: direkt umschalten. BetterF3 würde beim Schließen auf seine eigene Animation
 * warten, die nie läuft, weil wir seine Anzeige ersetzen – dann ließe sich F3 nicht mehr schließen.
 */
@Mixin(value = DebugScreenEntryList.class, priority = 500)
public abstract class DebugEntryListMixin {
    @Shadow private boolean isOverlayVisible;

    @Shadow
    public abstract void rebuildCurrentList();

    @Unique
    private static final boolean meep$otherF3 = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("betterf3");

    @Inject(method = "setOverlayVisible", at = @At("HEAD"), cancellable = true)
    private void meep$plainToggle(boolean visible, CallbackInfo ci) {
        if (!meep$otherF3 || !MeepConfig.modernDebug) return;
        isOverlayVisible = visible;
        rebuildCurrentList();
        ci.cancel();
    }
}
