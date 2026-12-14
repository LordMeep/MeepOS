package de.lordmeep.meep.screen;

import de.lordmeep.meep.data.Json;
import de.lordmeep.meep.data.MeepConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * „Vibes“ fürs Hauptmenü: leise Hintergrundgeräusche (Regen, Kamin, Wald …) und passende Partikel ({@link VibeFx}).
 * Spielt im Hauptmenü und in Meep-Menüs über dem Spiel; beim Wechseln wird übergeblendet. Kategorie „Interface“.
 */
public final class Vibes {

    /** id, Name, Icon, Kreisfarbe, Iconfarbe, Beschreibung */
    public record Vibe(String id, String name, String icon, int bg, int fg, String info) {}

    public static final Vibe[] ALL = {
            new Vibe("none", "None", "vibe-none", 0x1c212b, 0x8b949e, "Quiet main menu, no background sounds."),
            new Vibe("rain", "Rain", "rain", 0x1b3350, 0x9ec5ff, "Soft rain on the window with drops on wood."),
            new Vibe("fire", "Fireplace", "flame", 0x3a1d0c, 0xfb923c, "A crackling fire with glowing embers."),
            new Vibe("forest", "Forest", "tree", 0x12301f, 0x86efac, "Wind in the trees, rustling leaves and birds."),
            new Vibe("ocean", "Ocean", "waves", 0x0c2a3d, 0x67e8f9, "Slow waves rolling onto the shore."),
            new Vibe("night", "Night", "moon", 0x15153a, 0xc7d2fe, "Crickets, a light breeze and an owl now and then."),
            new Vibe("snow", "Snowfall", "snow", 0x22303f, 0xe2e8f0, "A soft winter wind while the snow falls."),
            new Vibe("classical", "Classical", "music", 0x2e2412, 0xfde68a, "Soft piano in random order: Bach, Pachelbel and a calm waltz in the style of Satie."),
            new Vibe("lofi", "Lo-fi", "headphones", 0x261d3d, 0xc4b5fd, "Warm keys, a soft beat and vinyl crackle in an endless loop."),
    };

    private static Track current;
    /** Wer gerade Ruhe braucht (z. B. Meepedia spielt eine Musikplatte): solange wird der Vibe stumm, läuft aber weiter. */
    private static final java.util.Set<String> quiet = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Für andere Mods: on = Vibe sanft ausblenden, off = wieder einblenden (macht an derselben Stelle weiter). */
    public static void quiet(String who, boolean on) {
        if (on) quiet.add(who);
        else quiet.remove(who);
    }

    public static boolean quieted() {
        return !quiet.isEmpty();
    }
    /** 0 = normal, 1 = Ruhemodus ganz aktiv (setzt das Hauptmenü). */
    public static float calmBoost;
    private static long previewUntil;

    private Vibes() {
    }

    public static Vibe selected() {
        for (Vibe v : ALL) if (v.id.equals(MeepConfig.vibe)) return v;
        return ALL[0];
    }

    public static int index() {
        for (int i = 0; i < ALL.length; i++) if (ALL[i].id.equals(MeepConfig.vibe)) return i;
        return 0;
    }

    public static void select(int i) {
        MeepConfig.vibe = ALL[Math.max(0, Math.min(ALL.length - 1, i))].id;
        MeepConfig.save();
        previewUntil = System.currentTimeMillis() + 8000; // in einer Welt kurz vorhören
    }

    /** Hauptmenü (keine Welt) oder ein Meep-Menü über dem Spiel (Pausemenü, Meep Notes, Settings …). */
    public static boolean inMenu() {
        Minecraft mc = Minecraft.getInstance();
        var screen = mc.gui.screen();
        if (screen != null && screen.getClass().getName().startsWith("de.lordmeep.blockwrapped")) return false; // Wrapped hat eigene Musik
        if (MeepSplash.waiting()) return false; // „Press any key“: noch still, startet mit dem Hauptmenü
        if (mc.level == null) return true;
        return screen instanceof MeepScreen && !(screen instanceof MeepConsoleScreen);
    }

    /** Partikel zeigen? */
    public static boolean effectsVisible() {
        return MeepConfig.vibeEffects && !MeepConfig.lightweight && !MeepConfig.vibe.equals("none") && inMenu();
    }

    /** Spielt gerade hörbar ein Vibe (dann keine Musik von Minecraft). */
    public static boolean audible() {
        // Auch stummgeschaltet (Lautstärke 0) soll die Menümusik von Minecraft nicht anspringen
        return current != null || !fading.isEmpty() || (!MeepConfig.vibe.equals("none") && inMenu());
    }

    private static final java.util.List<Track> fading = new java.util.ArrayList<>();

    /**
     * Jeden Client-Tick (läuft auch, wenn das Spiel pausiert ist): gewünschten Vibe starten, Lautstärke weich nachführen,
     * andere ausblenden. Die Lautstärke wird selbst an den Kanal gegeben, weil Minecraft pausiert keine Sounds tickt.
     */
    public static void tick(Minecraft mc) {
        String want = MeepConfig.vibe.equals("none") || MeepConfig.vibeVolume <= 0 || System.currentTimeMillis() < UiSounds.startQuietUntil ? null
                : inMenu() || System.currentTimeMillis() < previewUntil ? MeepConfig.vibe : null;
        // Ruhemodus im Hauptmenü: Vibe sanft etwas lauter (bis +40 %), danach wieder normal
        float target = Math.min(1f, MeepConfig.vibeVolume / 100f * (1f + 0.4f * calmBoost));
        if (current != null && !current.id.equals(want)) {
            fading.add(current);
            current = null;
        }
        // Minecraft stoppt beim Betreten/Verlassen einer Welt alle Sounds: dann neu starten
        if (current != null && ++current.age > 10 && !mc.getSoundManager().isActive(current)) current = null;
        fading.removeIf(t -> t.age > 10 && !mc.getSoundManager().isActive(t));
        boolean changed = false;
        if (want != null && current == null) {
            try {
                mc.getMusicManager().stopPlaying();
                current = new Track(want, eventFor(want));
                mc.getSoundManager().play(current);
            } catch (Throwable t) {
                current = null;
            }
        }
        boolean hush = !quiet.isEmpty();
        if (hush) target = 0f;
        if (current != null && current.vol() != target) {
            if (hush) {
                current.setVol(Math.max(0f, current.vol() - 0.05f)); // ~0,5 s aus
                changed = true;
            } else
            // ein: ~2,5 s; leiser werden nach dem Ruhemodus: sanft statt sofort
            current.setVol(current.vol() < target ? Math.min(target, current.vol() + Math.max(0.01f, target) / 50f)
                    : calmBoost > 0.001f || current.vol() - target < 0.2f ? Math.max(target, current.vol() - 0.006f) : target);
            changed = true;
        }
        for (java.util.Iterator<Track> it = fading.iterator(); it.hasNext(); ) {
            Track t = it.next();
            t.setVol(t.vol() - 0.04f); // ~1 s aus – bewusst unabhängig vom Ziel (bei Stumm ist es 0 und das Ausblenden würde Minuten dauern)
            changed = true;
            if (t.vol() <= 0f) {
                t.setVol(0f);
                mc.getSoundManager().stop(t);
                it.remove();
            }
        }
        if (changed) {
            try {
                ((de.lordmeep.meep.mixin.SoundManagerAccessor) mc.getSoundManager()).meep$engine().refreshCategoryVolume(SoundSource.UI);
            } catch (Throwable ignored) {
            }
        }
    }

    // ---------- Klassik: mehrere Stücke, zufällige Reihenfolge ohne direkte Wiederholung ----------

    private static int classicalCount = -1;
    private static int lastClassical;

    /** Zählt die Einträge „vibe.classical.1“, „.2“ … in sounds.json. */
    private static int classicalTracks() {
        if (classicalCount < 0) {
            int n = 0;
            try (java.io.InputStream in = Vibes.class.getResourceAsStream("/assets/meepos/sounds.json")) {
                if (in != null && Json.parse(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)) instanceof java.util.Map<?, ?> m)
                    while (m.containsKey("vibe.classical." + (n + 1))) n++;
            } catch (Exception ignored) {
            }
            classicalCount = n;
        }
        return classicalCount;
    }

    private static String eventFor(String id) {
        if (!id.equals("classical")) return "vibe." + id;
        int n = classicalTracks();
        if (n <= 0) return "vibe.classical";
        int pick = 1 + java.util.concurrent.ThreadLocalRandom.current().nextInt(n);
        if (n > 1 && pick == lastClassical) pick = pick % n + 1;
        lastClassical = pick;
        return "vibe.classical." + pick;
    }

    static final class Track extends AbstractTickableSoundInstance {
        final String id;
        int age;

        float vol() {
            return volume;
        }

        void setVol(float v) {
            volume = Math.max(0f, v);
        }

        Track(String id, String event) {
            // „Interface“: läuft auch im pausierten Spiel weiter (Umgebungsgeräusche würden pausiert)
            super(SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("meepos", event)), SoundSource.UI,
                    SoundInstance.createUnseededRandom());
            this.id = id;
            looping = !id.equals("classical"); // Klassik läuft stückweise: nach dem Ende wählt Vibes.tick das nächste
            delay = 0;
            volume = 0.0001f;
            relative = true;
            attenuation = Attenuation.NONE;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            // Lautstärke steuert Vibes.tick
        }
    }
}
