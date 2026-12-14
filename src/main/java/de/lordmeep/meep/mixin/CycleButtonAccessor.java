package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(net.minecraft.client.gui.components.CycleButton.class)
public interface CycleButtonAccessor {
    @Accessor("name")
    net.minecraft.network.chat.Component meep$name();
}
