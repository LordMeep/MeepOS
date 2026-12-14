package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.SafetyScreen;

@Mixin(SafetyScreen.class)
public interface SafetyScreenAccessor {
    @Accessor("previous")
    Screen meep$previous();
}
