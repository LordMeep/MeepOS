package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import it.unimi.dsi.fastutil.objects.Object2BooleanMap;
import net.minecraft.client.gui.screens.worldselection.ExperimentsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.repository.Pack;

@Mixin(ExperimentsScreen.class)
public interface ExperimentsScreenAccessor {

    @Accessor("packs")
    Object2BooleanMap<Pack> meep$packs();

    @Invoker("onDone")
    void meep$done();

    @Invoker("getHumanReadableTitle")
    static Component meep$title(Pack pack) {
        throw new AssertionError();
    }
}
