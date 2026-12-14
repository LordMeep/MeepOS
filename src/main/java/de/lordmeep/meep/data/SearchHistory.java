package de.lordmeep.meep.data;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Letzte Suchbegriffe je Suchleiste (config/meep/search_history.json). */
public final class SearchHistory {

    private static final int MAX = 8;
    private static Map<String, List<String>> data;

    private SearchHistory() {
    }

    private static Path file() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("meep").resolve("search_history.json");
    }

    private static Map<String, List<String>> data() {
        if (data != null) return data;
        data = new LinkedHashMap<>();
        try {
            Path f = file();
            if (Files.exists(f) && Json.parse(Files.readString(f, StandardCharsets.UTF_8)) instanceof Map<?, ?> m)
                for (var e : m.entrySet())
                    if (e.getValue() instanceof List<?> l) {
                        List<String> out = new ArrayList<>();
                        for (Object o : l) if (o instanceof String s) out.add(s);
                        data.put(String.valueOf(e.getKey()), out);
                    }
        } catch (Exception ignored) {
        }
        return data;
    }

    public static List<String> get(String key) {
        return data().getOrDefault(key, List.of());
    }

    public static void add(String key, String term) {
        term = term == null ? "" : term.strip();
        if (term.length() < 2) return;
        List<String> l = data().computeIfAbsent(key, k -> new ArrayList<>());
        final String t = term;
        l.removeIf(x -> x.equalsIgnoreCase(t));
        // Zwischenstände beim Tippen nicht doppelt speichern ("cob" → "cobble")
        l.removeIf(x -> t.toLowerCase().startsWith(x.toLowerCase()) && x.length() < t.length());
        l.add(0, t);
        while (l.size() > MAX) l.remove(l.size() - 1);
        save();
    }

    public static void remove(String key, String term) {
        List<String> l = data().get(key);
        if (l != null && l.remove(term)) save();
    }

    private static void save() {
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Map<String, Object> m = new LinkedHashMap<>(data);
            Files.writeString(f, Json.write(m), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }
}
