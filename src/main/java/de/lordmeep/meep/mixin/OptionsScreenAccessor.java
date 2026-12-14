package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;

@Mixin(OptionsScreen.class)
public interface OptionsScreenAccessor {
    @Accessor("lastScreen")
    Screen meep$lastScreen();
}
