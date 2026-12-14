package de.lordmeep.meep.mixin;

import net.minecraft.client.KeyMapping;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Klicks einer Taste auslösen (Konsolen-Aktionen me.attack() usw., nur Einzelspieler). */
@Mixin(KeyMapping.class)
public interface KeyMappingAccessor {
    @Accessor("clickCount")
    int meep$getClickCount();

    @Accessor("clickCount")
    void meep$setClickCount(int count);
}
