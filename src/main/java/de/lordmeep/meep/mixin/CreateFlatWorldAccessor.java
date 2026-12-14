package de.lordmeep.meep.mixin;

import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.CreateFlatWorldScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;

@Mixin(CreateFlatWorldScreen.class)
public interface CreateFlatWorldAccessor {

    @Accessor("parent")
    CreateWorldScreen meep$parent();

    @Accessor("applySettings")
    Consumer<FlatLevelGeneratorSettings> meep$apply();
}
