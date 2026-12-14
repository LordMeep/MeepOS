package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.Screen;

@Mixin(net.minecraft.client.gui.screens.CreditsAndAttributionScreen.class)
public interface CreditsScreenAccessor {
    @Accessor("lastScreen")
    Screen meep$lastScreen();
}
