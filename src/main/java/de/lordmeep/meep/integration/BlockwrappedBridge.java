package de.lordmeep.meep.integration;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.Map;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;

/**
 * Optionale Anbindung an Blockwrapped – ohne harte Abhängigkeit (nur per Reflection).
 * Ist Blockwrapped nicht installiert, liefern alle Methoden neutrale Werte.
 */
public final class BlockwrappedBridge {

    private BlockwrappedBridge() {}

    public static boolean installed() {
        return FabricLoader.getInstance().isModLoaded("blockwrapped");
    }

    /** Öffnet Wrapped; beim Schließen geht es zurück zu {@code returnTo} (statt ins Spiel). */
    public static boolean open(Minecraft mc, net.minecraft.client.gui.screens.Screen returnTo) {
        return open(mc, returnTo, LocalDate.now().getYear());
    }

    /** Wrapped für ein bestimmtes Jahr öffnen (z. B. Anfang Januar noch das Vorjahr) */
    public static boolean open(Minecraft mc, net.minecraft.client.gui.screens.Screen returnTo, int year) {
        if (!installed()) return false;
        de.lordmeep.meep.MeepOS.returnAfterWrapped(returnTo);
        try {
            Class<?> c = Class.forName("de.lordmeep.blockwrapped.BlockwrappedClient");
            Object inst = c.getMethod("get").invoke(null);
            c.getMethod("open", Minecraft.class, int.class, String.class).invoke(inst, mc, year, null);
            return true;
        } catch (Throwable t) {
            System.err.println("[Meep] Blockwrapped konnte nicht geöffnet werden: " + t);
            return false;
        }
    }

    /** Ticks, die der Account dieses Jahr auf einem Server (Adresse) bzw. in einer Welt (Name) verbracht hat, oder -1. */
    public static long ticksAt(Minecraft mc, boolean server, String key) {
        if (!installed() || key == null) return -1;
        try {
            Class<?> storageClass = Class.forName("de.lordmeep.blockwrapped.data.Storage");
            Object storage = storageClass.getMethod("defaultStorage").invoke(null);
            Method load = storageClass.getMethod("load", String.class, int.class);
            Object stats = load.invoke(storage, mc.getUser().getProfileId().toString(), LocalDate.now().getYear());
            Field mapField = stats.getClass().getField(server ? "servers" : "worlds");
            Object place = ((Map<?, ?>) mapField.get(stats)).get(server ? key.toLowerCase() : key);
            if (place == null) return 0;
            return place.getClass().getField("ticks").getLong(place);
        } catch (Throwable t) {
            return -1;
        }
    }

    /** Alle Server (Adresse, klein) bzw. Welten (Name) → Ticks dieses Jahr, in einem Rutsch. Leer ohne Blockwrapped. */
    public static Map<String, Long> placeTicks(Minecraft mc, boolean server) {
        Map<String, Long> out = new java.util.HashMap<>();
        if (!installed()) return out;
        try {
            Class<?> storageClass = Class.forName("de.lordmeep.blockwrapped.data.Storage");
            Object storage = storageClass.getMethod("defaultStorage").invoke(null);
            Method load = storageClass.getMethod("load", String.class, int.class);
            Object stats = load.invoke(storage, mc.getUser().getProfileId().toString(), LocalDate.now().getYear());
            Field mapField = stats.getClass().getField(server ? "servers" : "worlds");
            for (Map.Entry<?, ?> e : ((Map<?, ?>) mapField.get(stats)).entrySet()) {
                Object place = e.getValue();
                out.put(String.valueOf(e.getKey()), place.getClass().getField("ticks").getLong(place));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }
}
