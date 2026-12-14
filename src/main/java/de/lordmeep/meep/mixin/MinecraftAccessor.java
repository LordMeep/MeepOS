package de.lordmeep.meep.mixin;

import java.util.concurrent.CompletableFuture;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.services.ProfileResult;

import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;

/** Zum Kontowechsel im laufenden Spiel. */
@Mixin(Minecraft.class)
public interface MinecraftAccessor {
    @Mutable
    @Accessor("user")
    void meep$setUser(User user);

    @Mutable
    @Accessor("userApiService")
    void meep$setUserApiService(UserApiService service);

    @Mutable
    @Accessor("profileKeyPairManager")
    void meep$setProfileKeyPairManager(ProfileKeyPairManager manager);

    @Mutable
    @Accessor("profileFuture")
    void meep$setProfileFuture(CompletableFuture<ProfileResult> future);

    @Mutable
    @Accessor("userPropertiesFuture")
    void meep$setUserPropertiesFuture(CompletableFuture<UserApiService.UserProperties> future);
}
