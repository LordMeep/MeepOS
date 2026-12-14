package de.lordmeep.meep.data;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import de.lordmeep.meep.screen.MeepToast;
import de.lordmeep.meep.screen.UiSounds;

import net.minecraft.client.Minecraft;

/**
 * Termine im Kalender unter der Uhr, mit Erinnerung als Toast. Ein Termin hat einen Tag, eine Uhrzeit (oder „ganztägig“),
 * wie lange vorher erinnert wird, ob er sich wiederholt (täglich/wöchentlich) und ob die Erinnerung immer wieder kommt
 * („alle 10 Minuten, bis ich sie abschalte“). Liegt in config/meepos-calendar.json.
 */
public final class Calendar {

    public static final class Event {
        public String id, title;
        public LocalDate date;
        /** Minuten seit Mitternacht; -1 = ganztägig */
        public int minute = -1;
        /** Minuten vorher erinnern (ganztägig: 0 = am Tag, 1440 = am Tag davor) */
        public int before;
        /** 0 = einmalig, 1 = täglich, 7 = wöchentlich */
        public int repeat;
        /** Erinnerung alle n Minuten wiederholen, bis abgeschaltet (0 = nur einmal) */
        public int nag;
        /** Für welchen Termin-Tag schon erinnert wurde (bei Wiederholungen jedes Mal neu) */
        public String firedFor;
        /** Läuft gerade (wiederholt sich, bis abgeschaltet) */
        public boolean ringing;
        public transient long nextNag;

        public boolean allDay() {
            return minute < 0;
        }

        public String timeText() {
            return allDay() ? "All day" : String.format(Locale.ROOT, "%02d:%02d", minute / 60, minute % 60);
        }

        /** Findet dieser Termin an diesem Tag statt? */
        public boolean on(LocalDate d) {
            if (d.isBefore(date)) return false;
            if (repeat == 0) return d.equals(date);
            long days = java.time.temporal.ChronoUnit.DAYS.between(date, d);
            return days % repeat == 0;
        }

        /** Zeitpunkt des Termins an diesem Tag (ganztägig: Tagesbeginn) */
        LocalDateTime at(LocalDate d) {
            return allDay() ? d.atStartOfDay() : d.atTime(LocalTime.of(minute / 60, minute % 60));
        }

        LocalDateTime remindAt(LocalDate d) {
            if (allDay()) return before >= 1440 ? d.minusDays(1).atTime(9, 0) : d.atStartOfDay();
            return at(d).minusMinutes(before);
        }

        public String sub() {
            StringBuilder s = new StringBuilder();
            if (allDay()) s.append(before >= 1440 ? "Reminder the day before" : "Reminder on the day");
            else s.append(before == 0 ? "Reminder at the time" : before >= 60 ? "Reminder " + (before / 60) + " h before" : "Reminder " + before + " min before");
            if (nag > 0) s.append(" · every ").append(nag).append(" min until stopped");
            if (repeat == 1) s.append(" · daily");
            else if (repeat == 7) s.append(" · weekly");
            return s.toString();
        }
    }

    private static final List<Event> LIST = new ArrayList<>();
    private static Path file;

    private Calendar() {
    }

    public static List<Event> all() {
        return LIST;
    }

    public static List<Event> on(LocalDate d) {
        List<Event> out = new ArrayList<>();
        for (Event e : LIST) if (e.on(d)) out.add(e);
        out.sort(Comparator.comparingInt((Event e) -> e.minute).thenComparing(e -> e.title.toLowerCase(Locale.ROOT)));
        return out;
    }

    public static boolean hasEvents(LocalDate d) {
        for (Event e : LIST) if (e.on(d)) return true;
        return false;
    }

    public static List<Event> ringing() {
        List<Event> out = new ArrayList<>();
        for (Event e : LIST) if (e.ringing) out.add(e);
        return out;
    }

    public static Event find(String id) {
        for (Event e : LIST) if (e.id.equals(id)) return e;
        return null;
    }

    public static Event add(String title, LocalDate date, int minute, int before, int repeat, int nag) {
        Event e = new Event();
        e.id = Long.toString(System.currentTimeMillis(), 36) + Integer.toString((int) (Math.random() * 1296), 36);
        e.title = title;
        e.date = date;
        e.minute = minute;
        e.before = before;
        e.repeat = repeat;
        e.nag = nag;
        LIST.add(e);
        skipPast(e);
        save();
        return e;
    }

    public static void update(Event e) {
        e.firedFor = null;
        e.ringing = false;
        skipPast(e);
        save();
    }

    public static void remove(Event e) {
        LIST.remove(e);
        save();
    }

    /** Erinnerung abschalten (bei „alle n Minuten“) */
    public static void stop(Event e) {
        e.ringing = false;
        save();
    }

    public static void stopAll() {
        for (Event e : LIST) e.ringing = false;
        save();
    }

    /** Neu angelegt/geändert: Erinnerungen, deren Zeit heute schon lange vorbei ist, nicht nachholen */
    private static void skipPast(Event e) {
        LocalDate d = LocalDate.now();
        if (e.on(d) && e.remindAt(d).isBefore(LocalDateTime.now().minusMinutes(1)) && !e.allDay()) e.firedFor = d.toString();
    }

    // ------------------------------------------------------------------ Laden & Speichern

    public static void load(Path configDir) {
        file = configDir.resolve("meepos-calendar.json");
        LIST.clear();
        try {
            if (Files.exists(file) && Json.parse(Files.readString(file, StandardCharsets.UTF_8)) instanceof List<?> l) {
                for (Object o : l) {
                    if (!(o instanceof Map<?, ?> m)) continue;
                    Event e = new Event();
                    e.id = String.valueOf(m.get("id"));
                    e.title = String.valueOf(m.get("title"));
                    e.date = LocalDate.parse(String.valueOf(m.get("date")));
                    e.minute = num(m.get("minute"), -1);
                    e.before = num(m.get("before"), 0);
                    e.repeat = num(m.get("repeat"), 0);
                    e.nag = num(m.get("nag"), 0);
                    e.firedFor = m.get("firedFor") == null ? null : String.valueOf(m.get("firedFor"));
                    e.ringing = Boolean.TRUE.equals(m.get("ringing"));
                    if (e.title != null && !e.title.isBlank()) LIST.add(e);
                }
            }
        } catch (Exception ex) {
            System.err.println("[Meep] Kalender laden: " + ex);
        }
    }

    private static int num(Object o, int def) {
        return o instanceof Number n ? n.intValue() : def;
    }

    public static void save() {
        if (file == null) return;
        List<Object> out = new ArrayList<>();
        for (Event e : LIST) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", e.id);
            m.put("title", e.title);
            m.put("date", e.date.toString());
            m.put("minute", e.minute);
            m.put("before", e.before);
            m.put("repeat", e.repeat);
            m.put("nag", e.nag);
            if (e.firedFor != null) m.put("firedFor", e.firedFor);
            if (e.ringing) m.put("ringing", true);
            out.add(m);
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, Json.write(out), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            System.err.println("[Meep] Kalender speichern: " + ex);
        }
    }

    // ------------------------------------------------------------------ Erinnern

    private static int ticks;
    /** Wie spät eine verpasste Erinnerung noch kommt (Spiel war zur Erinnerungszeit zu) */
    private static final long LATE_MS = 30 * 60_000L;

    public static void tick(Minecraft mc) {
        if (++ticks % 20 != 0 || LIST.isEmpty()) return;
        LocalDateTime now = LocalDateTime.now();
        long nowMs = System.currentTimeMillis();
        LocalDate today = now.toLocalDate();
        boolean changed = false;
        for (Event e : LIST) {
            // der Termin von heute und (für „am Tag davor“ / kurz nach Mitternacht) von morgen
            for (LocalDate d : new LocalDate[]{today, today.plusDays(1)}) {
                if (!e.on(d) || d.toString().equals(e.firedFor)) continue;
                LocalDateTime when = e.remindAt(d);
                if (now.isBefore(when)) continue;
                long late = java.time.Duration.between(when, now).toMillis();
                e.firedFor = d.toString();
                changed = true;
                if (!e.allDay() && late > LATE_MS && now.isAfter(e.at(d))) continue; // längst vorbei: still überspringen
                remind(e, d, false);
                if (e.nag > 0) {
                    e.ringing = true;
                    e.nextNag = nowMs + e.nag * 60_000L;
                }
            }
            if (e.ringing && e.nag > 0) {
                if (e.nextNag == 0) e.nextNag = nowMs + e.nag * 60_000L; // nach einem Neustart
                else if (nowMs >= e.nextNag) {
                    e.nextNag = nowMs + e.nag * 60_000L;
                    remind(e, today, true);
                }
            }
        }
        if (changed) save();
    }

    private static void remind(Event e, LocalDate d, boolean again) {
        String when;
        if (e.allDay()) when = d.equals(LocalDate.now()) ? "Today" : "Tomorrow";
        else {
            long min = java.time.Duration.between(LocalDateTime.now(), e.at(d)).toMinutes();
            when = min > 1 ? "In " + (min >= 120 ? (min / 60) + " h" : min + " min") + " · " + e.timeText() : min < -1 ? "Since " + e.timeText() : "Now · " + e.timeText();
        }
        String sub = when + (e.nag > 0 ? " · stop it in the pause menu" : "");
        MeepToast.showLong("calendar", (again ? "Still: " : "") + e.title, sub, 7000);
        UiSounds.chime();
    }

    /** Zeit als Text aus „1430“, „14:30“, „14.30“, „9“, „9h“, „2:30pm“ – oder -2, wenn unlesbar */
    public static int parseTime(String s) {
        if (s == null) return -2;
        String t = s.strip().toLowerCase(Locale.ROOT).replace(" ", "");
        if (t.isEmpty()) return -2;
        boolean pm = t.endsWith("pm"), am = t.endsWith("am");
        if (pm || am) t = t.substring(0, t.length() - 2);
        if (t.endsWith("h") || t.endsWith("uhr")) t = t.replace("uhr", "").replace("h", "");
        int h, m = 0;
        try {
            if (t.contains(":") || t.contains(".")) {
                String[] p = t.split("[:.]");
                h = Integer.parseInt(p[0]);
                m = p.length > 1 && !p[1].isEmpty() ? Integer.parseInt(p[1]) : 0;
            } else if (t.length() >= 3) {
                h = Integer.parseInt(t.substring(0, t.length() - 2));
                m = Integer.parseInt(t.substring(t.length() - 2));
            } else h = Integer.parseInt(t);
        } catch (NumberFormatException ex) {
            return -2;
        }
        if (pm && h < 12) h += 12;
        if (am && h == 12) h = 0;
        if (h < 0 || h > 23 || m < 0 || m > 59) return -2;
        return h * 60 + m;
    }
}
