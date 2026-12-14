package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(net.minecraft.client.gui.components.Tooltip.class)
public interface TooltipAccessor {
    @Accessor("message")
    net.minecraft.network.chat.Component meep$message();
}
