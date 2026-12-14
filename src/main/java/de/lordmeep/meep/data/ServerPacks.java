package de.lordmeep.meep.data;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;

/** Resourcepacks pro Server merken: beim Betreten anwenden, beim Verlassen sichern und die normalen Packs zurückholen. */
public final class ServerPacks {
    private ServerPacks() {}

    private static String active;
    private static List<String> base;

    public static void onJoin(Minecraft mc, String address) {
        if (!MeepConfig.packsPerServer || address == null || address.isBlank()) return;
        String key = address.toLowerCase(Locale.ROOT);
        active = key;
        base = new ArrayList<>(mc.options.resourcePacks);
        List<String> saved = MeepConfig.serverPacks.get(key);
        if (saved != null && !saved.equals(mc.options.resourcePacks)) mc.execute(() -> apply(mc, saved));
    }

    public static void onLeave(Minecraft mc) {
        if (active == null) return;
        String key = active;
        active = null;
        MeepConfig.serverPacks.put(key, new ArrayList<>(mc.options.resourcePacks));
        MeepConfig.save();
        List<String> b = base;
        base = null;
        if (b != null && !b.equals(mc.options.resourcePacks)) mc.execute(() -> apply(mc, b));
    }

    /** Spiel wird beendet, während man auf einem Server ist: sichern und die normalen Packs ohne Neuladen zurückschreiben. */
    public static void onStop(Minecraft mc) {
        if (active == null) return;
        MeepConfig.serverPacks.put(active, new ArrayList<>(mc.options.resourcePacks));
        MeepConfig.save();
        if (base != null) {
            mc.options.resourcePacks.clear();
            mc.options.resourcePacks.addAll(base);
            mc.options.save();
        }
        active = null;
        base = null;
    }

    private static void apply(Minecraft mc, List<String> ids) {
        try {
            PackRepository repo = mc.getResourcePackRepository();
            List<String> ok = new ArrayList<>();
            for (String id : ids) if (repo.getAvailableIds().contains(id)) ok.add(id);
            de.lordmeep.meep.MeepOS.debug("Resource packs → " + ok);
            repo.setSelected(ok);
            mc.options.updateResourcePacks(repo);
        } catch (Exception e) {
            System.err.println("[Meep] Resourcepacks konnten nicht gewechselt werden: " + e);
        }
    }
}
