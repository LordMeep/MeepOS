package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;

@Mixin(AccessibilityOnboardingScreen.class)
public interface OnboardingScreenAccessor {
    @Accessor("onClose")
    Runnable meep$onClose();
}
