package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import de.lordmeep.meep.screen.ScreenGuard;

import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

/** Absturzsicherung: Tastatur-Eingaben in Meep-Screens. */
@Mixin(KeyboardHandler.class)
public abstract class ScreenGuardKeyMixin {

    @WrapOperation(method = "keyPress", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;keyPressed(Lnet/minecraft/client/input/KeyEvent;)Z"), require = 0)
    private boolean meep$guardKey(Screen s, KeyEvent e, Operation<Boolean> op) {
        return ScreenGuard.call(s, "Tastendruck", () -> op.call(s, e), true);
    }

    @WrapOperation(method = "charTyped", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;charTyped(Lnet/minecraft/client/input/CharacterEvent;)Z"), require = 0)
    private boolean meep$guardChar(Screen s, CharacterEvent e, Operation<Boolean> op) {
        return ScreenGuard.call(s, "Tippen", () -> op.call(s, e), true);
    }
}
