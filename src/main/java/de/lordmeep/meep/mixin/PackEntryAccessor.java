package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.server.packs.repository.Pack;

@Mixin(PackSelectionModel.EntryBase.class)
public interface PackEntryAccessor {
    @Accessor("pack")
    Pack meep$pack();
}
