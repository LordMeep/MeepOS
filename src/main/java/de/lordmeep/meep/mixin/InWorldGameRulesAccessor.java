package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.InWorldGameRulesScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;

@Mixin(InWorldGameRulesScreen.class)
public interface InWorldGameRulesAccessor {
    @Accessor("lastScreen")
    Screen meep$lastScreen();

    @Accessor("connection")
    ClientPacketListener meep$connection();
}
