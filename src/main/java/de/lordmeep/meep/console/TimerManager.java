package de.lordmeep.meep.console;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Laufende Timer der Konsole (reines Java). Position/Größe der Overlays liegen am Timer selbst. */
public final class TimerManager {

    public static final class Timer {
        public final String label;
        public final long duration;
        long start, pausedAt = -1;
        public boolean notified;
        /** Overlay: Position (virtuelle Pixel, NaN = automatisch oben rechts) und Breite. */
        public double x = Double.NaN, y = Double.NaN, w = 232;

        Timer(String label, long duration, long now) {
            this.label = label;
            this.duration = duration;
            this.start = now;
        }

        public boolean paused() {
            return pausedAt >= 0;
        }

        public long elapsed() {
            return (paused() ? pausedAt : System.currentTimeMillis()) - start;
        }

        public long remaining() {
            return Math.max(0, duration - elapsed());
        }

        public boolean done() {
            return remaining() <= 0;
        }

        public float progress() {
            return duration <= 0 ? 1f : Math.min(1f, elapsed() / (float) duration);
        }
    }

    private final List<Timer> timers = new java.util.concurrent.CopyOnWriteArrayList<>();
    /** Wird nach jeder Änderung aufgerufen (zum Speichern). */
    public Runnable onChange;

    public void changed() {
        if (onChange != null) onChange.run();
    }

    public List<Timer> timers() {
        return timers;
    }

    public Timer start(String label, long ms) {
        Timer t = new Timer(label, ms, System.currentTimeMillis());
        timers.add(t);
        changed();
        return t;
    }

    /** Leerer Name: alle Timer stoppen. Liefert die Anzahl. */
    public int stop(String label) {
        if (label == null || label.isBlank() || label.equalsIgnoreCase("all")) {
            int n = timers.size();
            timers.clear();
            changed();
            return n;
        }
        Timer t = find(label);
        if (t == null) return 0;
        timers.remove(t);
        changed();
        return 1;
    }

    public void remove(Timer t) {
        timers.remove(t);
        changed();
    }

    /** Leerer Name: der erste laufende Timer. Sonst exakt, dann Anfang des Namens. */
    public Timer find(String label) {
        if (label == null || label.isBlank()) {
            for (Timer t : timers) if (!t.done()) return t;
            return timers.isEmpty() ? null : timers.get(0);
        }
        String l = label.toLowerCase(Locale.ROOT);
        for (Timer t : timers) if (t.label.equalsIgnoreCase(label)) return t;
        for (Timer t : timers) if (t.label.toLowerCase(Locale.ROOT).startsWith(l)) return t;
        return null;
    }

    public void togglePause(Timer t) {
        long now = System.currentTimeMillis();
        if (t.paused()) {
            t.start += now - t.pausedAt;
            t.pausedAt = -1;
        } else if (!t.done()) {
            t.pausedAt = now;
        }
        changed();
    }

    /** Timer, die gerade abgelaufen sind (einmal pro Timer). */
    public List<Timer> newlyFinished() {
        List<Timer> out = new ArrayList<>();
        for (Timer t : timers) {
            if (t.done() && !t.notified) {
                t.notified = true;
                out.add(t);
            }
        }
        if (!out.isEmpty()) changed();
        return out;
    }

    // ------------------------------------------------------------------ Speichern

    public String toJson() {
        List<Object> list = new ArrayList<>();
        for (Timer t : timers) {
            java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("label", t.label);
            m.put("duration", t.duration);
            m.put("start", t.start);
            if (t.paused()) m.put("pausedAt", t.pausedAt);
            if (t.notified) m.put("notified", true);
            if (!Double.isNaN(t.x)) {
                m.put("x", Math.round(t.x));
                m.put("y", Math.round(t.y));
            }
            m.put("w", Math.round(t.w));
            list.add(m);
        }
        return de.lordmeep.meep.data.Json.write(list);
    }

    public void fromJson(String json) {
        timers.clear();
        if (json == null || json.isBlank()) return;
        if (!(de.lordmeep.meep.data.Json.parse(json) instanceof List<?> list)) return;
        for (Object o : list) {
            if (!(o instanceof java.util.Map<?, ?> m) || !(m.get("label") instanceof String label) || !(m.get("duration") instanceof Number d)
                    || !(m.get("start") instanceof Number st)) continue;
            Timer t = new Timer(label, d.longValue(), st.longValue());
            if (m.get("pausedAt") instanceof Number pa) t.pausedAt = pa.longValue();
            t.notified = Boolean.TRUE.equals(m.get("notified"));
            if (m.get("x") instanceof Number x && m.get("y") instanceof Number y) {
                t.x = x.doubleValue();
                t.y = y.doubleValue();
            }
            if (m.get("w") instanceof Number w) t.w = w.doubleValue();
            timers.add(t);
        }
    }

    public static String clock(long ms) {
        long s = (ms + 999) / 1000;
        long h = s / 3600, m = (s % 3600) / 60, sec = s % 60;
        return h > 0 ? String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec) : String.format(Locale.ROOT, "%02d:%02d", m, sec);
    }
}
