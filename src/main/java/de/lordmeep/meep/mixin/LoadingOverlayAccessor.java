package de.lordmeep.meep.mixin;

import java.util.Optional;
import java.util.function.Consumer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.server.packs.resources.ReloadInstance;

@Mixin(LoadingOverlay.class)
public interface LoadingOverlayAccessor {
    @Accessor("reload")
    ReloadInstance meep$reload();

    @Accessor("onFinish")
    Consumer<Optional<Throwable>> meep$onFinish();

    @Accessor("fadeIn")
    boolean meep$fadeIn();
}
