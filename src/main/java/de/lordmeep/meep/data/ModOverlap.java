package de.lordmeep.meep.data;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.spongepowered.asm.mixin.FabricUtil;
import org.spongepowered.asm.mixin.Mixins;
import org.spongepowered.asm.mixin.extensibility.IMixinConfig;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.mixin.transformer.ClassInfo;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Welche anderen Mods verändern dieselben Minecraft-Klassen wie MeepOS? Liest die Mixin-Infos zur Laufzeit.
 * Hilft bei Fehlersuche (z. B. Smooth Scroll + Chat).
 */
public final class ModOverlap {
    private ModOverlap() {}

    public record Overlap(String modId, String modName, Set<String> classes, List<String> mixins) {}

    private static List<Overlap> cache;

    /** Mods, die zur Grundausstattung gehören und überall eingreifen – für Spieler uninteressant. */
    private static boolean infra(String id) {
        return id.startsWith("fabric-") || id.equals("fabric-api") || id.equals("fabricloader") || id.equals("mixinextras") || id.equals("meepos")
                || id.equals("minecraft") || id.equals("java");
    }

    public static List<Overlap> scan(boolean includeInfra) {
        if (cache == null) cache = compute();
        if (includeInfra) return cache;
        List<Overlap> out = new ArrayList<>();
        for (Overlap o : cache) if (!infra(o.modId())) out.add(o);
        return out;
    }

    public static void refresh() {
        cache = null;
    }

    private static String modOf(IMixinConfig cfg) {
        try {
            Object id = cfg.getDecoration(FabricUtil.KEY_MOD_ID);
            if (id != null) return id.toString();
        } catch (Throwable ignored) {
        }
        String n = cfg.getName();
        int dot = n.indexOf('.');
        return dot > 0 ? n.substring(0, dot) : n;
    }

    private static List<Overlap> compute() {
        Set<String> targets = new TreeSet<>();
        try {
            for (var c : Mixins.getConfigs()) {
                IMixinConfig cfg = c.getConfig();
                if ("meepos".equals(modOf(cfg))) targets.addAll(cfg.getTargets());
            }
        } catch (Throwable t) {
            System.err.println("[Meep] Mixin-Infos nicht lesbar: " + t);
        }
        Map<String, Set<String>> byMod = new TreeMap<>();
        Map<String, List<String>> mixinsByMod = new TreeMap<>();
        for (String target : targets) {
            ClassInfo ci;
            try {
                ci = ClassInfo.forName(target.replace('.', '/'));
            } catch (Throwable t) {
                continue;
            }
            if (ci == null) continue;
            Set<IMixinInfo> applied;
            try {
                applied = ci.getAppliedMixins();
            } catch (Throwable t) {
                continue;
            }
            for (IMixinInfo mi : applied) {
                String mod = modOf(mi.getConfig());
                if ("meepos".equals(mod)) continue;
                byMod.computeIfAbsent(mod, k -> new TreeSet<>()).add(pretty(target));
                mixinsByMod.computeIfAbsent(mod, k -> new ArrayList<>()).add(simple(mi.getClassName()) + " → " + simple(target));
            }
        }
        List<Overlap> out = new ArrayList<>();
        for (var e : byMod.entrySet()) {
            String name = FabricLoader.getInstance().getModContainer(e.getKey()).map(c -> c.getMetadata().getName()).orElse(e.getKey());
            out.add(new Overlap(e.getKey(), name, e.getValue(), mixinsByMod.get(e.getKey())));
        }
        out.sort((a, b) -> Integer.compare(b.classes().size(), a.classes().size()));
        return out;
    }

    private static String simple(String cls) {
        String s = cls.replace('/', '.');
        int i = s.lastIndexOf('.');
        return i >= 0 ? s.substring(i + 1) : s;
    }

    /** ChatComponent → „Chat“, TitleScreen → „Title screen“ … */
    public static String pretty(String cls) {
        String s = simple(cls).replace('$', ' ');
        s = s.replaceAll("Component$", "").replaceAll("([a-z])([A-Z])", "$1 $2");
        s = s.trim();
        if (s.isEmpty()) return simple(cls);
        return s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1).toLowerCase(Locale.ROOT);
    }

    /** Text für „Copy debug report“. */
    public static String report() {
        StringBuilder sb = new StringBuilder();
        sb.append("Mods that change the same classes as MeepOS:\n");
        for (Overlap o : scan(true)) {
            sb.append("- ").append(o.modName()).append(" (").append(o.modId()).append(")\n");
            for (String m : o.mixins()) sb.append("    ").append(m).append('\n');
        }
        return sb.toString();
    }
}
