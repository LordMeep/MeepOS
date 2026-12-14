package de.lordmeep.meep.mixin;

import java.net.URI;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.ConfirmLinkScreen;

@Mixin(ConfirmLinkScreen.class)
public interface ConfirmLinkScreenAccessor {
    @Accessor("url")
    URI meep$url();

    @Accessor("showWarning")
    boolean meep$showWarning();
}
