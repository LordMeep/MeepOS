package de.lordmeep.meep.ui;

import java.awt.Font;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Lädt Inter und Space Grotesk (OFL) aus der Mod-Jar und cached abgeleitete Größen. */
public final class Fonts {

    public static final int REGULAR = 400, MEDIUM = 500, SEMIBOLD = 600, BOLD = 700, DISPLAY = -1, MONO = -400, MONO_BOLD = -700;

    private static final Map<Integer, Font> BASE = new HashMap<>();
    private static final Map<Long, Font> CACHE = new HashMap<>();

    private Fonts() {}

    private static Font base(int weight) {
        return BASE.computeIfAbsent(weight, w -> {
            String file = w == DISPLAY ? "space-grotesk-700.ttf" : w == MONO ? "jetbrains-mono-400.ttf" : w == MONO_BOLD ? "jetbrains-mono-700.ttf"
                    : "inter-" + w + ".ttf";
            try (InputStream in = Fonts.class.getResourceAsStream("/assets/meepos/fonts/" + file)) {
                if (in == null) throw new IllegalStateException("Schrift fehlt: " + file);
                return Font.createFont(Font.TRUETYPE_FONT, in);
            } catch (Exception e) {
                System.err.println("[Meep] Schrift konnte nicht geladen werden (" + file + "): " + e);
                return new Font(Font.SANS_SERIF, w >= SEMIBOLD || w == DISPLAY ? Font.BOLD : Font.PLAIN, 12);
            }
        });
    }

    public static Font get(int weight, float size) {
        long key = ((long) weight << 32) | Float.floatToIntBits(size);
        return CACHE.computeIfAbsent(key, k -> base(weight).deriveFont(size));
    }

    public static Font inter(int weight, float size) {
        return get(weight, size);
    }

    /** JetBrains Mono (OFL) für die Konsole. */
    public static Font mono(boolean bold, float size) {
        return get(bold ? MONO_BOLD : MONO, size);
    }

    public static Font display(float size) {
        return get(DISPLAY, size);
    }
}
