package de.lordmeep.meep.mixin;

import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.CreateBuffetWorldScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.world.level.biome.Biome;

@Mixin(CreateBuffetWorldScreen.class)
public interface CreateBuffetWorldAccessor {

    @Accessor("parent")
    Screen meep$parent();

    @Accessor("applySettings")
    Consumer<Holder<Biome>> meep$apply();

    @Accessor("biomes")
    Registry<Biome> meep$biomes();

    @Accessor("biome")
    Holder<Biome> meep$biome();
}
