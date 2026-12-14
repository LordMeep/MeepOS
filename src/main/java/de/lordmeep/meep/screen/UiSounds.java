package de.lordmeep.meep.screen;

import de.lordmeep.meep.data.MeepConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Dezente Hover- und Klickgeräusche der Meep-Menüs (Kategorie „Interface“, eigene Lautstärke in den Meep-Settings). */
public final class UiSounds {

    private static final SoundEvent HOVER = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("meepos", "ui.hover"));
    private static final SoundEvent CLICK = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("meepos", "ui.click"));
    private static final SoundEvent START = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("meepos", "ui.start"));
    private static final java.util.Random RNG = new java.util.Random();
    private static long lastHover, lastClick;

    private UiSounds() {
    }

    public static void hover() {
        if (!MeepConfig.hoverSounds) return;
        long now = System.currentTimeMillis();
        if (now - lastHover < 55 || now - lastClick < 120) return; // schnelles Drüberfahren rattert nicht
        lastHover = now;
        play(HOVER, 0.97f + RNG.nextFloat() * 0.06f, 1f);
    }

    /** Der Meep-Sound beim Verlassen von „Press any key“. */
    /** Bis wann der Start-Sound noch hörbar ausklingt – so lange warten die Vibe-Geräusche. */
    public static long startQuietUntil;

    public static void start() {
        if (!MeepConfig.startSound) return;
        startQuietUntil = System.currentTimeMillis() + 7000; // Aufbau ~1 s, Akkord und Hall bis ~7 s
        try {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(START, 1f, 1f));
        } catch (Throwable ignored) {
        }
    }

    /** Heller Glockenton für Erinnerungen (Termine) */
    public static void chime() {
        float v = Math.max(0.35f, MeepConfig.uiSoundVolume / 100f);
        try {
            var sm = Minecraft.getInstance().getSoundManager();
            sm.play(SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value(), 1.19f, v));
            sm.playDelayed(SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.NOTE_BLOCK_BELL.value(), 1.5f, v), 4);
        } catch (Throwable ignored) {
        }
    }

    public static void click() {
        if (!MeepConfig.clickSounds) return;
        lastClick = System.currentTimeMillis();
        play(CLICK, 0.98f + RNG.nextFloat() * 0.04f, 1f);
    }

    private static void play(SoundEvent ev, float pitch, float vol) {
        float v = vol * MeepConfig.uiSoundVolume / 100f;
        if (v <= 0.001f) return;
        try {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ev, pitch, v));
        } catch (Throwable ignored) {
        }
    }

    /** Soll ein Element beim Drüberfahren klingen? Große Flächen, Listenzeilen und Textfelder nicht. */
    static boolean hoverable(String id) {
        if (id == null) return false;
        return !(id.startsWith("passive:") || id.startsWith("scrollbar:") || id.startsWith("row:") || id.startsWith("f:")
                || id.startsWith("sl:") || id.equals("menu:close") || id.equals("menu:panel") || id.endsWith(":backdrop") || id.endsWith(":panel"));
    }
}
