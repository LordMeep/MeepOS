package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.world.level.WorldDataConfiguration;

@Mixin(CreateWorldScreen.class)
public interface CreateWorldScreenInvoker {

    @Invoker("onCreate")
    void meep$create();

    @Invoker("openExperimentsScreen")
    void meep$openExperiments(WorldDataConfiguration config);

    @Invoker("openDataPackSelectionScreen")
    void meep$openDataPacks(WorldDataConfiguration config);
}
