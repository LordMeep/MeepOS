package de.lordmeep.meep.data;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Kleine Datenbasis für Hauptmenü und Pausemenü: zuletzt gespielt (für „Continue playing“),
 * Werte pro Tag (für „Today“) und die laufende Session. Datei: config/meepos-data.json
 */
public final class MeepData {

    /** Zähler eines Zeitraums. */
    public static final class Counts {
        public long ticks, mined, cm, deaths;

        List<Long> toList() {
            return List.of(ticks, mined, cm, deaths);
        }

        static Counts of(Object o) {
            Counts c = new Counts();
            if (o instanceof List<?> l && l.size() >= 4) {
                c.ticks = ((Number) l.get(0)).longValue();
                c.mined = ((Number) l.get(1)).longValue();
                c.cm = ((Number) l.get(2)).longValue();
                c.deaths = ((Number) l.get(3)).longValue();
            }
            return c;
        }
    }

    public record LastPlayed(boolean server, String id, String name, String address, long time) {}

    private static Path file;
    private static LastPlayed last;
    private static final TreeMap<String, Counts> days = new TreeMap<>();
    /** Server (Adresse, klein) → zuletzt gespielt (ms). */
    private static final Map<String, Long> played = new HashMap<>();
    /** Server (Adresse, klein) → gespielte Ticks (eigene Zählung, falls Blockwrapped fehlt). */
    private static final Map<String, Long> serverTicks = new HashMap<>();
    /** Zuletzt direkt verbundene Adressen, neueste zuerst: {Adresse, ms}. */
    private static final List<Object[]> recentDirect = new java.util.ArrayList<>();
    private static Counts session = new Counts();
    private static long sessionStart;
    /** Zusätzliche Session-Zähler (nur im Speicher) und die Reihenfolge, in der Session-Werte zum ersten Mal auftauchten. */
    private static final Map<String, Long> extra = new HashMap<>();
    private static final LinkedHashMap<String, Long> firstSeen = new LinkedHashMap<>();

    public static final String MINED = "mined", DISTANCE = "distance", DEATHS = "deaths", JUMPS = "jumps",
            FISH = "fish", CRAFTED = "crafted", CHESTS = "chests", DOORS = "doors";

    private MeepData() {}

    @SuppressWarnings("unchecked")
    public static void load(Path configDir) {
        file = configDir.resolve("meepos-data.json");
        try {
            if (!Files.exists(file)) return;
            Object o = Json.parse(Files.readString(file, StandardCharsets.UTF_8));
            if (!(o instanceof Map<?, ?>)) return;
            Map<String, Object> m = (Map<String, Object>) o;
            Map<String, Object> lp = Json.getMap(m, "last");
            if (!lp.isEmpty()) {
                last = new LastPlayed(Boolean.TRUE.equals(lp.get("server")), Json.getString(lp, "id", ""),
                        Json.getString(lp, "name", ""), Json.getString(lp, "address", ""), Json.getLong(lp, "time"));
            }
            Json.getMap(m, "days").forEach((k, v) -> days.put(k, Counts.of(v)));
            Json.getMap(m, "played").forEach((k, v) -> {
                if (v instanceof Number n) played.put(k, n.longValue());
            });
            Json.getMap(m, "serverTicks").forEach((k, v) -> {
                if (v instanceof Number n) serverTicks.put(k, n.longValue());
            });
            if (m.get("recentDirect") instanceof List<?> rl) {
                for (Object o2 : rl) {
                    if (o2 instanceof List<?> e && e.size() >= 2 && e.get(1) instanceof Number n) recentDirect.add(new Object[]{String.valueOf(e.get(0)), n.longValue()});
                }
            }
        } catch (Exception e) {
            System.err.println("[Meep] Daten konnten nicht gelesen werden: " + e);
        }
    }

    public static void save() {
        if (file == null) return;
        while (days.size() > 14) days.pollFirstEntry();
        Map<String, Object> m = new LinkedHashMap<>();
        if (last != null) {
            Map<String, Object> lp = new LinkedHashMap<>();
            lp.put("server", last.server());
            lp.put("id", last.id());
            lp.put("name", last.name());
            lp.put("address", last.address());
            lp.put("time", last.time());
            m.put("last", lp);
        }
        Map<String, Object> d = new LinkedHashMap<>();
        days.forEach((k, v) -> d.put(k, v.toList()));
        m.put("days", d);
        m.put("played", new LinkedHashMap<>(played));
        m.put("serverTicks", new LinkedHashMap<>(serverTicks));
        List<Object> rd = new java.util.ArrayList<>();
        for (Object[] e : recentDirect) rd.add(List.of(e[0], e[1]));
        m.put("recentDirect", rd);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, Json.write(m), StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.err.println("[Meep] Daten konnten nicht gespeichert werden: " + e);
        }
    }

    // ---------- Sitzung ----------

    public static void startSession(boolean server, String id, String name, String address) {
        last = new LastPlayed(server, id, name, address, System.currentTimeMillis());
        if (server) played.put(address.toLowerCase(java.util.Locale.ROOT), System.currentTimeMillis());
        session = new Counts();
        sessionStart = System.currentTimeMillis();
        extra.clear();
        firstSeen.clear();
        save();
    }

    public static void endSession() {
        if (last != null) last = new LastPlayed(last.server(), last.id(), last.name(), last.address(), System.currentTimeMillis());
        if (last != null && last.server()) played.put(last.address().toLowerCase(java.util.Locale.ROOT), System.currentTimeMillis());
        save();
    }

    public static void addTick() {
        if (last != null && last.server()) serverTicks.merge(last.address().toLowerCase(java.util.Locale.ROOT), 1L, Long::sum);
        session.ticks++;
        today().ticks++;
    }

    public static void addMined() {
        seen(MINED);
        session.mined++;
        today().mined++;
    }

    public static void addCm(long cm) {
        if (session.cm + cm >= 1000) seen(DISTANCE); // ab 10 m
        session.cm += cm;
        today().cm += cm;
    }

    public static void addDeath() {
        seen(DEATHS);
        session.deaths++;
        today().deaths++;
    }

    /** Session-Zähler für Kacheln, die nur im Pausemenü erscheinen (Fische, Sprünge, Kisten …). */
    public static void count(String key, long n) {
        if (n <= 0) return;
        seen(key);
        extra.merge(key, n, Long::sum);
    }

    public static long extra(String key) {
        return extra.getOrDefault(key, 0L);
    }

    private static void seen(String key) {
        firstSeen.putIfAbsent(key, System.currentTimeMillis());
    }

    /** Session-Werte in der Reihenfolge ihres ersten Auftretens (Schlüssel → Zeitpunkt). */
    public static Map<String, Long> firstSeen() {
        return firstSeen;
    }

    /** Zuletzt gespielt auf diesem Server (ms) oder 0. */
    public static long playedAt(String address) {
        return address == null ? 0 : played.getOrDefault(address.toLowerCase(java.util.Locale.ROOT), 0L);
    }

    /** Selbst gezählte Spielzeit auf einem Server (Ticks). */
    public static long serverTicks(String address) {
        return address == null ? 0 : serverTicks.getOrDefault(address.toLowerCase(java.util.Locale.ROOT), 0L);
    }

    public static void addRecentDirect(String address) {
        recentDirect.removeIf(e -> address.equalsIgnoreCase((String) e[0]));
        recentDirect.add(0, new Object[]{address, System.currentTimeMillis()});
        while (recentDirect.size() > 5) recentDirect.remove(recentDirect.size() - 1);
        save();
    }

    public static List<Object[]> recentDirect() {
        return recentDirect;
    }

    public static Counts today() {
        return days.computeIfAbsent(LocalDate.now().toString(), k -> new Counts());
    }

    public static Counts todayOrNull() {
        return days.get(LocalDate.now().toString());
    }

    public static Counts session() {
        return session;
    }

    public static LastPlayed last() {
        return last;
    }
}
