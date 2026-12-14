package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;

@Mixin(net.minecraft.client.gui.screens.options.controls.ControlsScreen.class)
public interface ControlsOptionsInvoker {
    @Invoker("options")
    static OptionInstance<?>[] meep$options(Options options) {
        throw new AssertionError();
    }

}
