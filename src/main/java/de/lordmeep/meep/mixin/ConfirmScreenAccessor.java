package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.network.chat.Component;

@Mixin(ConfirmScreen.class)
public interface ConfirmScreenAccessor {
    @Accessor("message")
    Component meep$message();

    @Accessor("yesButtonComponent")
    Component meep$yes();

    @Accessor("noButtonComponent")
    Component meep$no();

    @Accessor("callback")
    BooleanConsumer meep$callback();
}
