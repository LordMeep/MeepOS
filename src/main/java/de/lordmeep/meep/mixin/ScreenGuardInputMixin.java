package de.lordmeep.meep.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import de.lordmeep.meep.screen.ScreenGuard;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

/** Absturzsicherung: Maus-Eingaben in Meep-Screens. */
@Mixin(MouseHandler.class)
public abstract class ScreenGuardInputMixin {

    @WrapOperation(method = "onButton", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;Z)Z"), require = 0)
    private boolean meep$guardClick(Screen s, MouseButtonEvent e, boolean dbl, Operation<Boolean> op) {
        return ScreenGuard.call(s, "Klicken", () -> op.call(s, e, dbl), true);
    }

    @WrapOperation(method = "onButton", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseReleased(Lnet/minecraft/client/input/MouseButtonEvent;)Z"), require = 0)
    private boolean meep$guardRelease(Screen s, MouseButtonEvent e, Operation<Boolean> op) {
        return ScreenGuard.call(s, "Loslassen", () -> op.call(s, e), true);
    }

    @WrapOperation(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseScrolled(DDDD)Z"), require = 0)
    private boolean meep$guardScroll(Screen s, double x, double y, double sx, double sy, Operation<Boolean> op) {
        return ScreenGuard.call(s, "Scrollen", () -> op.call(s, x, y, sx, sy), true);
    }

    @WrapOperation(method = "handleAccumulatedMovement", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseDragged(Lnet/minecraft/client/input/MouseButtonEvent;DD)Z"), require = 0)
    private boolean meep$guardDrag(Screen s, MouseButtonEvent e, double dx, double dy, Operation<Boolean> op) {
        return ScreenGuard.call(s, "Ziehen", () -> op.call(s, e, dx, dy), true);
    }
}
