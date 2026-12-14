package de.lordmeep.meep.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** „Progress“ im Pausenmenü: Advancements und Statistics als zwei Seiten; öffnet die zuletzt benutzte. */
public final class Progress {

    static boolean lastStats;

    private Progress() {
    }

    public static void open(Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.gui.setScreen(lastStats ? new MeepStatsScreen(parent) : new MeepAdvancementsScreen(parent));
    }

    static void show(Screen parent, boolean stats) {
        lastStats = stats;
        open(parent);
    }
}
