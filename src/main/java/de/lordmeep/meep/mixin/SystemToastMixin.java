package de.lordmeep.meep.mixin;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Minecraft;
import net.minecraft.client.NarratorStatus;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import de.lordmeep.meep.screen.ToastPainter;

/** Narrator an/aus: statt des Vanilla-Toasts eine ruhige MeepOS-Meldung. */
@Mixin(SystemToast.class)
public class SystemToastMixin {

    @Shadow private List<FormattedCharSequence> titleLines;
    @Shadow private List<FormattedCharSequence> messageLines;

    /** Systemmeldungen (Server-Warnung, Pack-Download, Fehler …) im Meep-Stil. */
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void meep$draw(net.minecraft.client.gui.GuiGraphicsExtractor g, net.minecraft.client.gui.Font font, long time, CallbackInfo ci) {
        if (!ToastPainter.enabled()) return;
        SystemToast self = (SystemToast) (Object) this;
        SystemToast.SystemToastId id = self.getToken();
        ToastPainter.Content ct = new ToastPainter.Content();
        StringBuilder title = new StringBuilder();
        for (FormattedCharSequence l : titleLines) title.append(title.isEmpty() ? "" : " ").append(ToastPainter.text(l));
        ct.title = title.toString();
        List<String> ls = new ArrayList<>();
        for (FormattedCharSequence l : messageLines) ls.add(ToastPainter.text(l));
        ct.lines = ls;
        boolean problem = id == SystemToast.SystemToastId.PACK_LOAD_FAILURE || id == SystemToast.SystemToastId.WORLD_ACCESS_FAILURE
                || id == SystemToast.SystemToastId.PACK_COPY_FAILURE || id == SystemToast.SystemToastId.FILE_DROP_FAILURE
                || id == SystemToast.SystemToastId.LOW_DISK_SPACE || id == SystemToast.SystemToastId.CHUNK_LOAD_FAILURE
                || id == SystemToast.SystemToastId.CHUNK_SAVE_FAILURE;
        ct.warn = problem;
        ct.icon = problem ? "alert"
                : id == SystemToast.SystemToastId.UNSECURE_SERVER_WARNING ? "shield"
                : id == SystemToast.SystemToastId.WORLD_BACKUP ? "download"
                : id == SystemToast.SystemToastId.PERIODIC_NOTIFICATION ? "clock"
                : id == SystemToast.SystemToastId.FRIEND_SYSTEM_NOTIFICATION ? "people"
                : ct.title.toLowerCase(java.util.Locale.ROOT).contains("resource pack") ? "download" : "info";
        ToastPainter.paint(g, this, self.width(), self.height(), ct);
        ci.cancel();
    }

    @Inject(method = "addOrUpdate", at = @At("HEAD"), cancellable = true)
    private static void meep$addOrUpdate(ToastManager manager, SystemToast.SystemToastId id, Component title, Component message, CallbackInfo ci) {
        if (meep$narrator(id, title, message)) ci.cancel();
    }

    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private static void meep$add(ToastManager manager, SystemToast.SystemToastId id, Component title, Component message, CallbackInfo ci) {
        if (meep$narrator(id, title, message)) ci.cancel();
    }

    private static boolean meep$narrator(SystemToast.SystemToastId id, Component title, Component message) {
        if (id != SystemToast.SystemToastId.NARRATOR_TOGGLE || !de.lordmeep.meep.data.MeepConfig.replaceMenus) return false;
        boolean off = Minecraft.getInstance().options.narrator().get() == NarratorStatus.OFF;
        de.lordmeep.meep.screen.MeepToast.show(off ? "speaker-off" : "speaker", title == null ? "Narrator" : title.getString(),
                message == null ? null : message.getString());
        return true;
    }
}
