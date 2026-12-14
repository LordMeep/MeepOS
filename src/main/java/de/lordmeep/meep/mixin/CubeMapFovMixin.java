package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import de.lordmeep.meep.screen.MeepSplash;
import net.minecraft.client.renderer.CubeMap;

/** Zoom der Panorama-Kamera für den Startbildschirm. */
@Mixin(CubeMap.class)
public abstract class CubeMapFovMixin {

    @ModifyConstant(method = "render", constant = @Constant(floatValue = 85.0f))
    private float meep$fov(float fov) {
        return MeepSplash.fov();
    }
}
