package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;

@Mixin(net.minecraft.client.gui.screens.options.VideoSettingsScreen.class)
public interface VideoOptionsInvoker {
    @Invoker("qualityOptions")
    static OptionInstance<?>[] meep$qualityOptions(Options options) {
        throw new AssertionError();
    }

    @Invoker("displayOptions")
    static OptionInstance<?>[] meep$displayOptions(Options options) {
        throw new AssertionError();
    }

    @Invoker("preferenceOptions")
    static OptionInstance<?>[] meep$preferenceOptions(Options options) {
        throw new AssertionError();
    }

}
