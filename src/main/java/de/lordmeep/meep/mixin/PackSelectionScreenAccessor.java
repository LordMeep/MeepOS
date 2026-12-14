package de.lordmeep.meep.mixin;

import java.nio.file.Path;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;

@Mixin(PackSelectionScreen.class)
public interface PackSelectionScreenAccessor {

    @Accessor("model")
    PackSelectionModel meep$model();

    @Accessor("packDir")
    Path meep$packDir();
}
