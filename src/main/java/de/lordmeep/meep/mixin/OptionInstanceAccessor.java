package de.lordmeep.meep.mixin;

import java.util.function.Function;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.OptionInstance;
import net.minecraft.network.chat.Component;

@Mixin(OptionInstance.class)
public interface OptionInstanceAccessor {
    @Accessor("caption")
    Component meep$caption();

    @Accessor("toString")
    Function<Object, Component> meep$toStringFn();

    @Accessor("tooltip")
    OptionInstance.TooltipSupplier<Object> meep$tooltip();

    @Accessor("initialValue")
    Object meep$initial();
}
