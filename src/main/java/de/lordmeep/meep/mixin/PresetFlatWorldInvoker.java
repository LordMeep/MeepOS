package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.gui.screens.PresetFlatWorldScreen;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;

@Mixin(PresetFlatWorldScreen.class)
public interface PresetFlatWorldInvoker {

    @Invoker("save")
    static String meep$save(FlatLevelGeneratorSettings settings) {
        throw new AssertionError();
    }
}
