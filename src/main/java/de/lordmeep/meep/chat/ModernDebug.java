package de.lordmeep.meep.chat;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.lordmeep.meep.ui.Theme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * F3 als ruhige Karten: Position, Welt, „Looking at“ links; Leistung, Speicher, System, Statistiken rechts. Die Inhalte
 * kommen direkt aus den F3-Einträgen von Minecraft (auch von Mods) – was in F3 + F6 aus ist, fehlt hier ebenso.
 * Gezeichnet wird mit der Spielschrift, damit es jedes Bild flüssig mitläuft.
 */
public final class ModernDebug {
    private ModernDebug() {}

    private static final int GLASS = 0x0a0d13, LABEL = 0x8b949e, VALUE = 0xf0f6fc, TITLE = 0x9aa4ae;

    private static final Set<String> POSITION = Set.of("player_position", "player_section_position", "player_speed");
    private static final Set<String> WORLD = Set.of("biome", "light_levels", "heightmap", "local_difficulty", "day_count", "sound_mood");
    private static final Set<String> LOOK = Set.of("looking_at_block_state", "looking_at_block_tags", "looking_at_fluid_state", "looking_at_fluid_tags",
            "looking_at_entity", "looking_at_entity_tags");
    private static final Set<String> PERF = Set.of("fps", "tps", "gpu_utilization", "simple_performance_impactors", "post_effects");
    private static final Set<String> MEMORY = Set.of("memory", "detailed_memory");
    private static final Set<String> SYSTEM = Set.of("game_version", "system_specs");
    private static final Set<String> STATS = Set.of("chunk_render_stats", "chunk_generation_stats", "chunk_source_stats", "entity_render_stats",
            "particle_render_stats", "entity_spawn_counts", "sound_cache");

    private static final Pattern XYZ = Pattern.compile("XYZ: (-?[\\d.]+) / (-?[\\d.]+) / (-?[\\d.]+)");
    private static final Pattern FACING = Pattern.compile("Facing: (\\w+) \\((.*?)\\) \\((-?[\\d.]+) / (-?[\\d.]+)\\)");
    private static final Pattern FPS = Pattern.compile("^(\\d+) fps(.*)$");

    /** Eine Karte: Titel + Zeilen. Sonderformen: XYZ-Felder, große FPS-Zahl */
    public static final class Card {
        final String id, title;
        final List<String> lines = new ArrayList<>();
        double[] xyz;
        String fps, fpsRest;
        /** Einträge, aus denen die Karte besteht */
        final java.util.Set<String> entries = new java.util.HashSet<>();
        /** außerhalb von F3 als kleine Zeile statt Karte */
        boolean minimal;

        Card(String id, String title) {
            this.id = id;
            this.title = title;
        }

        boolean empty() {
            return lines.isEmpty() && xyz == null && fps == null;
        }
    }

    /** Sammelt die Zeilen eines Eintrags (statt sie gleich zu zeichnen) */
    private static final class Collector implements DebugScreenDisplayer {
        final List<String> lines = new ArrayList<>();
        final Map<Identifier, List<String>> groups = new LinkedHashMap<>();

        @Override
        public void addPriorityLine(String s) {
            lines.add(s);
        }

        @Override
        public void addLine(String s) {
            lines.add(s);
        }

        @Override
        public void addToGroup(Identifier id, Collection<String> c) {
            groups.computeIfAbsent(id, k -> new ArrayList<>()).addAll(c);
        }

        @Override
        public void addToGroup(Identifier id, String s) {
            groups.computeIfAbsent(id, k -> new ArrayList<>()).add(s);
        }
    }

    /** true = gezeichnet (Vanilla-Text unterdrücken) */
    // ---------- Auf- und Zuklappen ----------
    /** 0 = zu, 1 = offen */
    private static float openT;
    private static long lastNanos;

    /** braucht noch Bilder, obwohl F3 zu ist (Zuklapp-Animation läuft) */
    public static boolean animating() {
        return openT > 0;
    }

    private static void tickAnim(boolean visible) {
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0 : Math.min(100f, (now - lastNanos) / 1_000_000f);
        lastNanos = now;
        int dur = de.lordmeep.meep.data.MeepConfig.f3AnimMs;
        if (dur <= 0) openT = visible ? 1 : 0;
        else openT = Math.max(0, Math.min(1, openT + (visible ? dt : -dt) / dur));
    }

    public static boolean render(GuiGraphicsExtractor g, Level level, LevelChunk cc, LevelChunk sc) {
        Minecraft mc = Minecraft.getInstance();
        boolean visible = mc.debugEntries.isOverlayVisible();
        tickAnim(visible);
        boolean overlay = visible || openT > 0;
        // F3 (auch beim Zuklappen): alles, was nicht „Off“ ist, in fester Reihenfolge; sonst nur „immer an“
        Collection<Identifier> ids;
        if (overlay) {
            ids = new ArrayList<>();
            for (Identifier id : DebugScreenEntries.allEntries().keySet())
                if (mc.debugEntries.getStatus(id) != net.minecraft.client.gui.components.debug.DebugScreenEntryStatus.NEVER) ids.add(id);
        } else ids = mc.debugEntries.getCurrentlyEnabled();
        if (ids.isEmpty()) return true;
        boolean reduced = mc.showOnlyReducedInfo();

        Card pos = new Card("f3:position", "POSITION"), world = new Card("f3:world", "WORLD"), perf = new Card("f3:performance", "PERFORMANCE"),
                mem = new Card("f3:memory", "MEMORY"), sys = new Card("f3:system", "SYSTEM"), stats = new Card("f3:stats", "STATISTICS");
        // Karten in Reihenfolge des Auftauchens; links: Position, Welt, „Looking at“; rechts: alles andere
        Map<String, Card> leftExtra = new LinkedHashMap<>(), rightExtra = new LinkedHashMap<>();
        for (Identifier id : ids) {
            DebugScreenEntry entry = DebugScreenEntries.getEntry(id);
            if (entry == null || !entry.isAllowed(reduced)) continue;
            Collector col = new Collector();
            try {
                entry.display(col, level, cc, sc);
            } catch (Throwable t) {
                continue;
            }
            String p = id.getPath();
            boolean mc0 = id.getNamespace().equals("minecraft");
            boolean lookEntry = mc0 && LOOK.contains(p);
            Card target;
            if (!mc0) target = rightExtra.computeIfAbsent("mod:" + id.getNamespace(), k -> modCard(id.getNamespace()));
            else if (POSITION.contains(p)) target = pos;
            else if (WORLD.contains(p)) target = world;
            else if (PERF.contains(p)) target = perf;
            else if (MEMORY.contains(p)) target = mem;
            else if (SYSTEM.contains(p)) target = sys;
            else if (STATS.contains(p)) target = stats;
            else if (lookEntry) target = leftExtra.computeIfAbsent(p, k -> new Card("f3:" + k, "LOOKING AT"));
            else target = rightExtra.computeIfAbsent("more", k -> new Card("f3:more", "MORE"));
            for (String line : col.lines) add(target, line);
            target.entries.add(id.toString());
            // Gruppen gehören zu ihrem Eintrag: bei festen Karten (Speicher, System …) einfach dazu,
            // bei „Looking at“ und Mods eine eigene Karte mit der ersten Zeile als Titel – auf derselben Seite
            for (Map.Entry<Identifier, List<String>> e : col.groups.entrySet()) {
                List<String> l = e.getValue();
                if (l.isEmpty()) continue;
                boolean own = target == pos || target == world || target == perf || target == mem || target == sys || target == stats;
                if (own) {
                    for (String line : l) add(target, line);
                    continue;
                }
                Map<String, Card> side = lookEntry ? leftExtra : rightExtra;
                String key = "g:" + e.getKey();
                Card c = side.get(key);
                if (c == null) {
                    String head = strip(l.get(0)), title = head, sub = null;
                    int colon = head.indexOf(": ");
                    if (colon > 0) {
                        title = head.substring(0, colon);
                        sub = head.substring(colon + 2);
                    }
                    c = new Card("f3:" + e.getKey().getPath().replace('/', '_'), title.replace("Targeted ", "Looking at ").toUpperCase(Locale.ROOT));
                    if (sub != null) c.lines.add("At: " + sub);
                    side.put(key, c);
                    c.entries.add(id.toString());
                    for (int k = 1; k < l.size(); k++) add(c, l.get(k));
                } else for (String line : l) add(c, line);
            }
        }
        // leere Karte eines „Looking at“-Eintrags (alles steckt in der Gruppenkarte) fällt weg
        leftExtra.values().removeIf(Card::empty);
        rightExtra.values().removeIf(Card::empty);

        List<Card> left = new ArrayList<>();
        left.add(pos);
        left.add(world);
        left.addAll(leftExtra.values());
        List<Card> right = new ArrayList<>(List.of(perf, mem, sys, stats));
        right.addAll(rightExtra.values());
        // F3 zu, nur „immer an“: klein, außer der Eintrag ist in F3 + F6 auf „Full“ gestellt
        if (!overlay)
            for (List<Card> side : List.of(left, right))
                for (Card c : side) {
                    c.minimal = true;
                    for (String e : c.entries) if (de.lordmeep.meep.data.MeepConfig.f3Full.contains(e)) c.minimal = false;
                }
        float t = overlay ? openT : 1;
        drawCards(g, left, right, 1 - (1 - t) * (1 - t) * (1 - t));
        return true;
    }

    /**
     * Karten in zwei Spalten; verschobene Karten (Layout-Editor) liegen frei, die anderen rücken nach.
     * Passt eine Spalte nicht in die Höhe, geht es daneben weiter (links nach rechts, rechts nach links).
     */
    public static void drawCards(GuiGraphicsExtractor g, List<Card> left, List<Card> right) {
        drawCards(g, left, right, 1);
    }

    /** anim: 0 = eingeklappt (Karten zur Seite raus), 1 = ganz da */
    public static void drawCards(GuiGraphicsExtractor g, List<Card> left, List<Card> right, float anim) {
        Font font = Minecraft.getInstance().font;
        int w = g.guiWidth(), h = g.guiHeight();
        int colW = Math.min(200, Math.max(120, w / 4 - 8));
        column(g, font, left, 4, colW, h, false, anim);
        column(g, font, right, w - 4, colW, h, true, anim);
    }

    /** edge: linker Rand (links) bzw. rechter Rand (rechts) der ersten Spalte */
    private static void column(GuiGraphicsExtractor g, Font font, List<Card> cards, int edge, int colW, int h, boolean rightSide, float anim) {
        int y = 4, idx = 0;
        for (Card c : cards) {
            if (c.empty()) continue;
            boolean moved = de.lordmeep.meep.data.HudLayout.moved(c.id);
            int cw = c.minimal ? minimalWidth(font, c) : colW;
            int ch = c.minimal ? 14 : height(font, c, colW);
            if (!moved && y > 4 && y + ch > h - 4) {
                edge += rightSide ? -(colW + 4) : colW + 4;
                y = 4;
            }
            int x = rightSide ? edge - cw : edge;
            // leicht versetzt nacheinander einklappen: obere Karten zuerst
            float e = anim >= 1 ? 1 : Math.max(0, Math.min(1, anim * 1.4f - Math.min(idx, 5) * 0.08f));
            idx++;
            if (e <= 0) {
                if (!moved) y += ch + 4;
                continue;
            }
            boolean shift = e < 1;
            if (shift) {
                g.pose().pushMatrix();
                g.pose().translate((1 - e) * (cw + 12) * (rightSide ? 1 : -1), 0);
            }
            if (c.minimal) drawMinimal(g, font, c, x, y, cw, rightSide);
            else draw(g, font, c, x, y, colW, rightSide);
            if (shift) g.pose().popMatrix();
            if (!moved) y += ch + 4;
        }
    }

    // ---------- minimal: eine kleine Zeile ----------

    private static String coord(double v) {
        return String.format(Locale.ROOT, "%." + de.lordmeep.meep.data.MeepConfig.f3Decimals + "f", v);
    }

    /** Teile der Zeile: {Text, Farbe} */
    private static List<Object[]> minimalParts(Card c) {
        List<Object[]> parts = new ArrayList<>();
        if (c.fps != null) {
            int fps = Integer.parseInt(c.fps);
            parts.add(new Object[]{c.fps, fps >= 60 ? Theme.GOOD : fps >= 30 ? 0xe3b341 : 0xff6b6b});
            parts.add(new Object[]{" fps", LABEL});
        } else if (c.xyz != null) {
            int[] cols = {0xff8f8f, 0x86efac, 0x93a8ff};
            String[] ax = {"X ", "Y ", "Z "};
            for (int i = 0; i < 3; i++) {
                parts.add(new Object[]{(i > 0 ? "  " : "") + ax[i], cols[i]});
                parts.add(new Object[]{coord(c.xyz[i]), VALUE});
            }
        } else if (!c.lines.isEmpty()) {
            String l = c.lines.get(0);
            int colon = labelEnd(l);
            if (colon > 0) {
                parts.add(new Object[]{l.substring(0, colon) + "  ", LABEL});
                parts.add(new Object[]{l.substring(colon + 2), VALUE});
            } else parts.add(new Object[]{l, VALUE});
        }
        return parts;
    }

    private static int minimalWidth(Font font, Card c) {
        int tw = 0;
        for (Object[] p : minimalParts(c)) tw += font.width((String) p[0]);
        return Math.min(240, tw + 10);
    }

    private static void drawMinimal(GuiGraphicsExtractor g, Font font, Card c, int x, int y, int w, boolean rightSide) {
        de.lordmeep.meep.data.HudLayout.begin(g, c.id, x, y, w, 14, rightSide ? x + w : x, y);
        ModernChat.round(g, ModernChat.ROUND, x, y, x + w, y + 14, ModernTab.argb(GLASS, 0.62f));
        int tx = x + 5;
        for (Object[] p : minimalParts(c)) {
            String t = fit(font, (String) p[0], x + w - 5 - tx);
            g.text(font, t, tx, y + 3, 0xff000000 | (Integer) p[1], false);
            tx += font.width(t);
        }
        de.lordmeep.meep.data.HudLayout.end(g);
    }

    /** Beispielkarten für den Layout-Editor */
    public static List<List<Card>> sample() {
        Card pos = new Card("f3:position", "POSITION");
        pos.xyz = new double[]{-142.3, 64, 318.7};
        pos.lines.add("Block: -143 64 318");
        pos.lines.add("Facing: North · towards negative Z");
        Card world = new Card("f3:world", "WORLD");
        world.lines.add("Biome: minecraft:cherry_grove");
        world.lines.add("Client Light: 15 sky, 7 block");
        world.lines.add("Local Difficulty: 2.21 // 0.37");
        Card look = new Card("f3:looking_at_block", "LOOKING AT BLOCK");
        look.lines.add("At: -143, 65, 317");
        look.lines.add("minecraft:cherry_log");
        look.lines.add("axis: y");
        Card perf = new Card("f3:performance", "PERFORMANCE");
        perf.fps = "144";
        perf.fpsRest = "T: 144 vsync @144Hz";
        perf.lines.add("Integrated server @ 3.1/50.0 ms");
        Card mem = new Card("f3:memory", "MEMORY");
        mem.lines.add("Mem: 52% 2104/4096MiB");
        mem.lines.add("Allocated: 68% 2786MiB");
        Card sys = new Card("f3:system", "SYSTEM");
        sys.lines.add("Minecraft 26.3 (fabric)");
        sys.lines.add("Java: 21.0.5");
        sys.lines.add("CPU: 16x AMD Ryzen 7 5800X");
        return List.of(List.of(pos, world, look), List.of(perf, mem, sys));
    }

    private static Card modCard(String ns) {
        String name = ns;
        try {
            var m = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(ns);
            if (m.isPresent()) name = m.get().getMetadata().getName();
        } catch (Throwable ignored) {
        }
        return new Card("f3:mod:" + ns, name.toUpperCase(Locale.ROOT));
    }

    private static void add(Card c, String raw) {
        String line = strip(raw);
        if (line.isBlank()) return;
        Matcher m = XYZ.matcher(line);
        if (m.find()) {
            c.xyz = new double[]{Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)), Double.parseDouble(m.group(3))};
            return;
        }
        m = FACING.matcher(line);
        if (m.find()) {
            String dir = m.group(1);
            c.lines.add("Facing: " + Character.toUpperCase(dir.charAt(0)) + dir.substring(1) + " · " + m.group(2).replace("Towards ", "towards "));
            c.lines.add("Rotation: " + m.group(3) + "° / " + m.group(4) + "°");
            return;
        }
        m = FPS.matcher(line);
        if (m.find() && c.fps == null) {
            c.fps = m.group(1);
            c.fpsRest = m.group(2).strip();
            return;
        }
        c.lines.add(line);
    }

    private static String strip(String s) {
        String t = ChatFormatting.stripFormatting(s);
        return t == null ? "" : t;
    }

    // ------------------------------------------------------------------ Zeichnen

    private static int height(Font font, Card c, int w) {
        int pad = 5, lh = 10;
        int hgt = pad + 10; // Titel
        if (c.xyz != null) hgt += 24;
        if (c.fps != null) hgt += 20;
        for (String l : c.lines) hgt += lh * rows(font, l, w - pad * 2);
        return hgt + pad - 1;
    }

    private static int draw(GuiGraphicsExtractor g, Font font, Card c, int x, int y, int w, boolean rightSide) {
        int pad = 5;
        int hgt = height(font, c, w);
        de.lordmeep.meep.data.HudLayout.begin(g, c.id, x, y, w, hgt, rightSide ? x + w : x, y);
        ModernChat.round(g, ModernChat.ROUND, x, y, x + w, y + hgt, ModernTab.argb(GLASS, 0.74f));
        int cy = y + pad;
        g.text(font, c.title, x + pad, cy, 0xff000000 | TITLE, false);
        cy += 11;
        if (c.xyz != null) {
            int bw = (w - pad * 2 - 6) / 3;
            int[] cols = {0xff8f8f, 0x86efac, 0x93a8ff};
            String[] ax = {"X", "Y", "Z"};
            for (int i = 0; i < 3; i++) {
                int bx = x + pad + i * (bw + 3);
                ModernChat.round(g, ModernChat.ROUND, bx, cy, bx + bw, cy + 21, ModernTab.argb(cols[i], 0.14f));
                g.text(font, ax[i], bx + 4, cy + 2, 0xff000000 | cols[i], false);
                String v = coord(c.xyz[i]);
                g.text(font, v, bx + bw - 4 - font.width(v), cy + 11, 0xff000000 | VALUE, false);
            }
            cy += 24;
        }
        if (c.fps != null) {
            int fps = Integer.parseInt(c.fps);
            int col = fps >= 60 ? Theme.GOOD : fps >= 30 ? 0xe3b341 : 0xff6b6b;
            g.pose().pushMatrix();
            g.pose().translate(x + pad, cy);
            g.pose().scale(2f, 2f);
            g.text(font, c.fps, 0, 0, 0xff000000 | col, false);
            g.pose().popMatrix();
            int nx = x + pad + font.width(c.fps) * 2 + 4;
            g.text(font, "fps", nx, cy + 2, 0xff000000 | LABEL, false);
            if (c.fpsRest != null && !c.fpsRest.isEmpty())
                g.text(font, fit(font, c.fpsRest, x + w - pad - nx), nx, cy + 11, 0xff000000 | LABEL, false);
            cy += 20;
        }
        for (String l : c.lines) cy = row(g, font, l, x + pad, cy, w - pad * 2);
        de.lordmeep.meep.data.HudLayout.end(g);
        return y + hgt;
    }

    private static int rows(Font font, String line, int w) {
        int colon = labelEnd(line);
        if (colon < 0) return 1;
        String label = line.substring(0, colon), value = line.substring(colon + 2);
        return font.width(label) + 8 + font.width(value) <= w ? 1 : 2;
    }

    private static int labelEnd(String line) {
        int i = line.indexOf(": ");
        return i > 0 && i <= 26 ? i : -1;
    }

    /** „Label: Wert“ → Label grau links, Wert hell rechts (bei Platzmangel in der nächsten Zeile) */
    private static int row(GuiGraphicsExtractor g, Font font, String line, int x, int y, int w) {
        int colon = labelEnd(line);
        if (colon < 0) {
            g.text(font, fit(font, line, w), x, y, 0xff000000 | VALUE, false);
            return y + 10;
        }
        String label = line.substring(0, colon), value = line.substring(colon + 2);
        g.text(font, label, x, y, 0xff000000 | LABEL, false);
        if (font.width(label) + 8 + font.width(value) <= w) {
            g.text(font, value, x + w - font.width(value), y, 0xff000000 | VALUE, false);
            return y + 10;
        }
        String v = fit(font, value, w - 6);
        g.text(font, v, x + w - font.width(v), y + 10, 0xff000000 | VALUE, false);
        return y + 20;
    }

    private static String fit(Font font, String s, int w) {
        if (font.width(s) <= w) return s;
        return font.plainSubstrByWidth(s, Math.max(0, w - font.width("…"))) + "…";
    }
}
