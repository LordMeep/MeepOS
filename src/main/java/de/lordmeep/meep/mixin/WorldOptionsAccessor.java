package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.WorldOptionsScreen;

@Mixin(WorldOptionsScreen.class)
public interface WorldOptionsAccessor {
    @Accessor("lastScreen")
    Screen meep$lastScreen();

    @Accessor("portValid")
    boolean meep$portValid();
}
