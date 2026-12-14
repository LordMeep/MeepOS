package de.lordmeep.meep.screen;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Supplier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/**
 * Absturzsicherung für alle Meep-Screens: Wirft ein Meep-Screen beim Zeichnen, Öffnen oder bei einer Eingabe einen
 * Fehler (z. B. wegen einer Mod-Kombination, die nie getestet wurde), stürzt nicht das Spiel ab – stattdessen erscheint
 * der normale Minecraft-Screen, und dieser Screen bleibt bis zum Neustart vanilla. Der Fehler landet vollständig im Log.
 */
public final class ScreenGuard {

    /** Vanilla-Screens, deren Meep-Version in dieser Sitzung schon einmal gescheitert ist. */
    private static final Set<Class<?>> BROKEN = new HashSet<>();

    private ScreenGuard() {
    }

    public static boolean isBroken(Class<?> vanillaClass) {
        return BROKEN.contains(vanillaClass);
    }

    public static <T> T call(Screen s, String where, Supplier<T> body, T fallback) {
        if (!(s instanceof MeepScreen ms)) return body.get();
        if (ms.guardFailed) return fallback;
        try {
            return body.get();
        } catch (Throwable t) {
            fail(ms, t, where);
            return fallback;
        }
    }

    public static void run(Screen s, String where, Runnable body) {
        call(s, where, () -> {
            body.run();
            return null;
        }, null);
    }

    private static void fail(MeepScreen ms, Throwable t, String where) {
        if (ms.guardFailed) return;
        ms.guardFailed = true;
        System.err.println("[Meep] " + ms.getClass().getSimpleName() + " ist beim " + where + " abgestürzt – zeige den normalen Minecraft-Screen:");
        t.printStackTrace();
        Minecraft mc = Minecraft.getInstance();
        Screen vanilla = ms.vanillaFallback;
        if (vanilla != null) BROKEN.add(vanilla.getClass());
        else if (ms instanceof MeepTitleScreen) {
            BROKEN.add(net.minecraft.client.gui.screens.TitleScreen.class);
            vanilla = new net.minecraft.client.gui.screens.TitleScreen();
        } else if (ms instanceof MeepPauseScreen) {
            BROKEN.add(net.minecraft.client.gui.screens.PauseScreen.class);
            vanilla = new net.minecraft.client.gui.screens.PauseScreen(true);
        }
        Screen target = vanilla;
        try {
            MeepToast.show("alert", "MeepOS hit a snag", "Showing the regular Minecraft screen instead");
        } catch (Throwable ignored) {
        }
        // nicht mitten im Zeichnen/Eingabe wechseln, sondern gleich danach
        mc.execute(() -> {
            if (mc.gui.screen() != ms) return;
            de.lordmeep.meep.MeepOS.showVanillaOnce();
            if (target == null && mc.level == null) mc.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            else mc.gui.setScreen(target);
        });
    }
}
