package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(net.minecraft.client.gui.components.AbstractWidget.class)
public interface AbstractWidgetAccessor {
    @Accessor("tooltip")
    net.minecraft.client.gui.components.WidgetTooltipHolder meep$tooltip();
}
