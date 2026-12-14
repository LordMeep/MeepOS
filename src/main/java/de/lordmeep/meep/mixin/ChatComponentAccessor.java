package de.lordmeep.meep.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;

@Mixin(ChatComponent.class)
public interface ChatComponentAccessor {
    @Accessor("trimmedMessages")
    List<GuiMessage.Line> meep$lines();

    @Accessor("chatScrollbarPos")
    int meep$scroll();

    @Invoker("getScale")
    double meep$scale();

    @Invoker("getWidth")
    int meep$width();

    @Invoker("getLineHeight")
    int meep$lineHeight();
}
