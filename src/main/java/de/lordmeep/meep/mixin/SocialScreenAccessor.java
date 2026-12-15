package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen;

@Mixin(SocialInteractionsScreen.class)
public interface SocialScreenAccessor {
    @Accessor("lastScreen")
    Screen meep$lastScreen();
}
