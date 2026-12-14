package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.network.chat.Component;

@Mixin(BackupConfirmScreen.class)
public interface BackupConfirmScreenAccessor {
    @Accessor("onCancel")
    Runnable meep$onCancel();

    @Accessor("onProceed")
    BackupConfirmScreen.Listener meep$onProceed();

    @Accessor("description")
    Component meep$description();

    @Accessor("promptForCacheErase")
    boolean meep$promptForCacheErase();

    @Accessor("confirmation")
    Component meep$confirmation();
}
