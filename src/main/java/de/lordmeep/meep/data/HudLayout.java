package de.lordmeep.meep.data;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Wo Tabliste, Scoreboard und die F3-Karten liegen und wie groß sie sind (im Layout-Editor eingestellt).
 * Jedes Element hat einen Ankerpunkt (Tabliste: oben Mitte, Scoreboard: rechts Mitte, F3-Karten: obere Ecke);
 * verschoben wird der Anker, vergrößert wird um ihn herum. Liegt in config/meepos-hud.json.
 */
public final class HudLayout {
    private HudLayout() {}

    public static final class Place {
        public float dx, dy, scale = 1f;

        boolean isDefault() {
            return dx == 0 && dy == 0 && scale == 1f;
        }
    }

    private static final Place DEFAULT = new Place();
    private static final Map<String, Place> MAP = new HashMap<>();
    private static Path file;

    /**
     * Gezeichnete Rechtecke des letzten Bilds: id → {x, y, w, h (auf dem Bildschirm), ankerX, ankerY (auf dem Bildschirm),
     * x, y, w, h, ankerX, ankerY (ohne Verschieben/Größe), Randkorrektur x, y}
     */
    public static final Map<String, float[]> BOUNDS = new LinkedHashMap<>();
    /** Im Editor: Rechtecke mitschreiben */
    public static boolean recording;

    public static Place get(String id) {
        Place p = MAP.get(id);
        return p == null ? DEFAULT : p;
    }

    public static Place edit(String id) {
        return MAP.computeIfAbsent(id, k -> new Place());
    }

    public static boolean moved(String id) {
        Place p = MAP.get(id);
        return p != null && !p.isDefault();
    }

    public static void reset(String id) {
        MAP.remove(id);
        save();
    }

    /** alle Elemente, deren id so beginnt (z. B. alle F3-Karten) */
    public static void resetPrefix(String prefix) {
        MAP.keySet().removeIf(k -> k.startsWith(prefix));
        save();
    }

    public static void resetAll() {
        MAP.clear();
        save();
    }

    public static boolean any() {
        for (Place p : MAP.values()) if (!p.isDefault()) return true;
        return false;
    }

    /**
     * Element zeichnen: Rechteck (x, y, w, h) wie ohne Verschieben, Anker (ax, ay). Danach {@link #end}.
     * Hält das Element im Bild, auch wenn das Fenster kleiner geworden ist.
     */
    public static void begin(GuiGraphicsExtractor g, String id, float x, float y, float w, float h, float ax, float ay) {
        Place p = get(id);
        float s = p.scale;
        float nx = ax + p.dx + (x - ax) * s, ny = ay + p.dy + (y - ay) * s, nw = w * s, nh = h * s;
        float sw = g.guiWidth(), sh = g.guiHeight();
        float cx = 0, cy = 0;
        if (nx + nw > sw) cx = sw - (nx + nw);
        if (nx + cx < 0) cx = -nx;
        if (ny + nh > sh) cy = sh - (ny + nh);
        if (ny + cy < 0) cy = -ny;
        g.pose().pushMatrix();
        g.pose().translate(ax + p.dx + cx, ay + p.dy + cy);
        g.pose().scale(s, s);
        g.pose().translate(-ax, -ay);
        if (recording) BOUNDS.put(id, new float[]{nx + cx, ny + cy, nw, nh, ax + p.dx + cx, ay + p.dy + cy, x, y, w, h, ax, ay, cx, cy});
    }

    public static void end(GuiGraphicsExtractor g) {
        g.pose().popMatrix();
    }

    // ------------------------------------------------------------------ Laden & Speichern

    public static void load(Path configDir) {
        file = configDir.resolve("meepos-hud.json");
        MAP.clear();
        try {
            if (Files.exists(file) && Json.parse(Files.readString(file, StandardCharsets.UTF_8)) instanceof Map<?, ?> m) {
                for (Map.Entry<?, ?> e : m.entrySet()) {
                    if (!(e.getValue() instanceof Map<?, ?> v)) continue;
                    Place p = new Place();
                    p.dx = num(v.get("dx"), 0);
                    p.dy = num(v.get("dy"), 0);
                    p.scale = Math.max(0.4f, Math.min(3f, num(v.get("scale"), 1)));
                    if (!p.isDefault()) MAP.put(String.valueOf(e.getKey()), p);
                }
            }
        } catch (Exception ex) {
            System.err.println("[Meep] HUD-Layout laden: " + ex);
        }
    }

    private static float num(Object o, float def) {
        return o instanceof Number n ? n.floatValue() : def;
    }

    public static void save() {
        if (file == null) return;
        Map<String, Object> out = new LinkedHashMap<>();
        MAP.forEach((k, p) -> {
            if (p.isDefault()) return;
            Map<String, Object> v = new LinkedHashMap<>();
            v.put("dx", (double) p.dx);
            v.put("dy", (double) p.dy);
            v.put("scale", (double) p.scale);
            out.put(k, v);
        });
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, Json.write(out), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            System.err.println("[Meep] HUD-Layout speichern: " + ex);
        }
    }
}
