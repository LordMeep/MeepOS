package de.lordmeep.meep.ui;

/** Aktuelles Erscheinungsbild – wird aus der Config gesetzt und von allen Screens gelesen. */
public final class Theme {

    private Theme() {}

    public record Accent(String name, int c1, int c2, int c3, int onAccent) {}

    public static final Accent[] ACCENTS = {
            new Accent("Aurora", 0x22d3ee, 0x6366f1, 0xa855f7, 0x05121a),
            new Accent("Mint", 0x4ade80, 0x14b8a6, 0x22d3ee, 0x04130c),
            new Accent("Sunset", 0xfbbf24, 0xf97316, 0xef4444, 0x1a0d00),
            new Accent("Rose", 0xf43f5e, 0xd946ef, 0xa855f7, 0x1a0510),
            new Accent("Ocean", 0x60a5fa, 0x4f46e5, 0x818cf8, 0x050a1a),
            new Accent("Mono", 0xe5e7eb, 0x9ca3af, 0x6b7280, 0x0b0d10),
            new Accent("Lime", 0xa3e635, 0x84cc16, 0x22c55e, 0x0d1a03),
            new Accent("Gold", 0xfde047, 0xfacc15, 0xf59e0b, 0x1a1400),
            new Accent("Coral", 0xfb923c, 0xf87171, 0xf472b6, 0x1a0a05),
            new Accent("Crimson", 0xf87171, 0xdc2626, 0xbe123c, 0x1a0505),
            new Accent("Lavender", 0xc4b5fd, 0xa78bfa, 0xf0abfc, 0x140a1f),
            new Accent("Ice", 0xbae6fd, 0x7dd3fc, 0xa5b4fc, 0x05121a),
    };

    public static int accentIndex = 0;
    public static boolean showClock = true, showContinue = true, showToday = true, ripples = true, reducedMotion = false;

    public static Accent accent() {
        return ACCENTS[Math.max(0, Math.min(ACCENTS.length - 1, accentIndex))];
    }

    // Grundfarben (wie im Mockup)
    public static final int TEXT = 0xe6edf3, TEXT_BRIGHT = 0xf0f6fc, SOFT = 0xc9d1d9, MUTED = 0x8b949e, DIM = 0x6e7681,
            PANEL = 0x0a0d13, CARD = 0x121822, DIALOG = 0x0f141c, GOOD = 0x56d364, WARN = 0xe3b341, BAD = 0xff7b72;
}
