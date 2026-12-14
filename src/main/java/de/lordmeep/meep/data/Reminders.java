package de.lordmeep.meep.data;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import de.lordmeep.meep.screen.MeepToast;

import net.minecraft.client.Minecraft;

/**
 * Erinnerungen als Toast (z. B. alle 20 Minuten etwas trinken). Drei eingebaute, dazu eigene aus der Konsole
 * („reminder 30m "Feed the cat"“). Gezählt wird, solange das Spiel läuft; die Liste liegt in config/meepos-reminders.json.
 */
public final class Reminders {

    public static final class Reminder {
        public String id, text, sub, icon;
        public int minutes;
        public boolean on, builtin;
        public transient long next;
    }

    private static final List<Reminder> LIST = new ArrayList<>();
    private static Path file;

    private Reminders() {
    }

    public static List<Reminder> all() {
        return LIST;
    }

    public static void load(Path configDir) {
        file = configDir.resolve("meepos-reminders.json");
        LIST.clear();
        builtin("water", "Time for a sip of water", "Stay hydrated · Meep reminder", "rain", 20);
        builtin("break", "Stand up and stretch", "A short break helps · Meep reminder", "person", 45);
        builtin("eyes", "Rest your eyes", "Look at something far away for 20 seconds", "eye", 20);
        try {
            if (Files.exists(file)) {
                Object o = Json.parse(Files.readString(file, StandardCharsets.UTF_8));
                if (o instanceof List<?> l) for (Object e : l) {
                    if (!(e instanceof Map<?, ?> m)) continue;
                    String id = String.valueOf(m.get("id"));
                    Reminder r = find(id);
                    if (r == null) {
                        r = new Reminder();
                        r.id = id;
                        r.icon = "clock";
                        r.sub = "Your reminder";
                        LIST.add(r);
                    }
                    if (!r.builtin && m.get("text") != null) r.text = String.valueOf(m.get("text"));
                    if (m.get("minutes") instanceof Number n) r.minutes = Math.max(1, n.intValue());
                    if (m.get("on") instanceof Boolean b) r.on = b;
                }
            }
        } catch (Exception e) {
            System.err.println("[Meep] Erinnerungen laden: " + e);
        }
        LIST.removeIf(r -> r.text == null || r.text.isBlank());
        restart();
    }

    private static void builtin(String id, String text, String sub, String icon, int minutes) {
        Reminder r = new Reminder();
        r.id = id;
        r.text = text;
        r.sub = sub;
        r.icon = icon;
        r.minutes = minutes;
        r.builtin = true;
        LIST.add(r);
    }

    public static Reminder find(String key) {
        if (key == null) return null;
        String k = key.strip().toLowerCase(Locale.ROOT);
        for (Reminder r : LIST) if (r.id.equals(k)) return r;
        for (Reminder r : LIST) if (r.text.toLowerCase(Locale.ROOT).equals(k)) return r;
        for (Reminder r : LIST) if (!k.isEmpty() && r.text.toLowerCase(Locale.ROOT).contains(k)) return r;
        return null;
    }

    public static Reminder add(String text, int minutes) {
        Reminder r = new Reminder();
        int n = 1;
        while (find("custom" + n) != null) n++;
        r.id = "custom" + n;
        r.text = text;
        r.sub = "Your reminder · every " + minutes + " min";
        r.icon = "clock";
        r.minutes = Math.max(1, minutes);
        r.on = true;
        LIST.add(r);
        reset(r);
        save();
        return r;
    }

    public record Result(boolean ok, String message, Reminder reminder) {
    }

    /** Neue Erinnerung – gibt es den Text schon, wird die bestehende (wieder) eingeschaltet statt verdoppelt. */
    public static Result addOrReuse(String text, int minutes) {
        String t = text.strip();
        for (Reminder r : LIST) {
            if (!r.text.strip().equalsIgnoreCase(t)) continue;
            if (r.on && r.minutes == minutes) return new Result(false, "\"" + r.text + "\" already exists and is on.", r);
            r.on = true;
            setMinutes(r, minutes);
            return new Result(true, "\"" + r.text + "\" already existed – it's on now, every " + minutes + " min.", r);
        }
        Reminder r = add(t, minutes);
        return new Result(true, "Added \"" + r.text + "\" · every " + r.minutes + " min.", r);
    }

    public static boolean remove(Reminder r) {
        if (r.builtin) {
            r.on = false;
            save();
            return true;
        }
        boolean ok = LIST.remove(r);
        save();
        return ok;
    }

    public static void setOn(Reminder r, boolean on) {
        r.on = on;
        reset(r);
        save();
    }

    public static void setMinutes(Reminder r, int minutes) {
        r.minutes = Math.max(1, minutes);
        if (!r.builtin) r.sub = "Your reminder · every " + r.minutes + " min";
        reset(r);
        save();
    }

    private static void reset(Reminder r) {
        r.next = System.currentTimeMillis() + r.minutes * 60_000L;
    }

    private static void restart() {
        for (Reminder r : LIST) reset(r);
    }

    public static long remaining(Reminder r) {
        return Math.max(0, r.next - System.currentTimeMillis());
    }

    public static void save() {
        if (file == null) return;
        List<Object> out = new ArrayList<>();
        for (Reminder r : LIST) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.id);
            if (!r.builtin) m.put("text", r.text);
            m.put("minutes", r.minutes);
            m.put("on", r.on);
            out.add(m);
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, Json.write(out), StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.err.println("[Meep] Erinnerungen speichern: " + e);
        }
    }

    private static int ticks;

    public static void tick(Minecraft mc) {
        if (++ticks % 20 != 0) return;
        long now = System.currentTimeMillis();
        for (Reminder r : LIST) {
            if (!r.on) continue;
            if (now >= r.next) {
                r.next = now + r.minutes * 60_000L;
                MeepToast.show(r.icon, r.text, r.sub);
            }
        }
    }
}
