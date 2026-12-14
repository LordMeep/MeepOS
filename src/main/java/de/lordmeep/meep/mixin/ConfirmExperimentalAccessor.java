package de.lordmeep.meep.mixin;

import java.util.Collection;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.screens.worldselection.ConfirmExperimentalFeaturesScreen;
import net.minecraft.server.packs.repository.Pack;

@Mixin(ConfirmExperimentalFeaturesScreen.class)
public interface ConfirmExperimentalAccessor {
    @Accessor("callback")
    BooleanConsumer meep$callback();

    @Accessor("enabledPacks")
    Collection<Pack> meep$packs();
}
