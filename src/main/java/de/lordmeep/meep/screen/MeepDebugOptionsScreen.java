package de.lordmeep.meep.screen;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import de.lordmeep.meep.ui.AdvancedView;
import de.lordmeep.meep.ui.Fonts;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Theme;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.gui.components.debug.DebugEntryCategory;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.gui.components.debug.DebugScreenEntryStatus;
import net.minecraft.client.gui.components.debug.DebugScreenProfile;
import net.minecraft.resources.Identifier;

/**
 * F3 + F6: was der F3-Screen zeigt. Lesbare Namen mit kurzer Erklärung, Gruppen, Suche, Voreinstellungen.
 * Geschaltet wird direkt in Minecrafts eigener Liste – auch die Einträge von Mods.
 */
public class MeepDebugOptionsScreen extends MeepScreen {

    private record Info(Identifier id, String name, String desc, String group, DebugScreenEntry entry) {}

    private static final String[] GROUPS = {"Position & world", "Looking at", "Performance", "Statistics", "System", "In the world", "Mods", "More"};
    private static final Map<String, String[]> NAMES = new LinkedHashMap<>();

    static {
        n("player_position", "Coordinates", "X Y Z, block, chunk and facing", 0);
        n("player_section_position", "Section position", "Where you are inside the 16×16×16 section", 0);
        n("player_speed", "Speed", "How fast you move", 0);
        n("biome", "Biome", "The biome you stand in", 0);
        n("light_levels", "Light", "Sky and block light where you stand", 0);
        n("heightmap", "Heightmap", "Surface and ocean floor heights", 0);
        n("local_difficulty", "Local difficulty", "How dangerous this area is", 0);
        n("day_count", "Day", "How many in-game days have passed", 0);
        n("sound_mood", "Cave sound mood", "Timer for spooky cave sounds", 0);
        n("looking_at_block_state", "Block", "The block you look at, with its state", 1);
        n("looking_at_block_tags", "Block tags", "Tags of the block you look at", 1);
        n("looking_at_fluid_state", "Fluid", "Water or lava you look at", 1);
        n("looking_at_fluid_tags", "Fluid tags", "Tags of the fluid you look at", 1);
        n("looking_at_entity", "Entity", "The mob or entity you look at", 1);
        n("looking_at_entity_tags", "Entity tags", "Tags of the entity you look at", 1);
        n("fps", "Frame rate", "FPS, frame limit and refresh rate", 2);
        n("tps", "Server tick rate", "Server speed and network traffic", 2);
        n("gpu_utilization", "GPU usage", "How busy your graphics card is", 2);
        n("simple_performance_impactors", "Performance hints", "Settings that cost the most FPS", 2);
        n("post_effects", "Post effects", "Active screen shader", 2);
        n("memory", "Memory", "How much RAM the game uses", 2);
        n("detailed_memory", "Detailed memory", "Allocation rate and more", 2);
        n("chunk_render_stats", "Chunk rendering", "Chunks being drawn and updated", 3);
        n("chunk_generation_stats", "Chunk generation", "World generation progress", 3);
        n("chunk_source_stats", "Chunk cache", "Loaded chunks on client and server", 3);
        n("entity_render_stats", "Entity rendering", "Entities being drawn", 3);
        n("particle_render_stats", "Particles", "Particles being drawn", 3);
        n("entity_spawn_counts", "Mob spawning", "Mob counts per spawn group", 3);
        n("sound_cache", "Sound cache", "Loaded sounds", 3);
        n("game_version", "Game version", "Minecraft version and mod loader", 4);
        n("system_specs", "System", "CPU, Java, display and graphics card", 4);
        n("entity_hitboxes", "Hitboxes", "Boxes around entities (F3 + B)", 5);
        n("chunk_borders", "Chunk borders", "Lines around chunks (F3 + G)", 5);
        n("3d_crosshair", "3D crosshair", "Axis cross instead of the crosshair", 5);
        n("chunk_section_paths", "Section paths", "Renderer internals", 5);
        n("chunk_section_octree", "Section tree", "Renderer internals", 5);
        n("chunk_section_visibility", "Section visibility", "Renderer internals", 5);
        n("visualize_water_levels", "Water levels", "Show water height in the world", 5);
        n("visualize_heightmap", "Heightmap view", "Show heightmaps in the world", 5);
        n("visualize_collision_boxes", "Collision boxes", "Show block collision boxes", 5);
        n("visualize_entity_supporting_blocks", "Supporting blocks", "Show the block an entity stands on", 5);
        n("visualize_block_light_levels", "Block light", "Show block light levels", 5);
        n("visualize_sky_light_levels", "Sky light", "Show sky light levels", 5);
        n("visualize_solid_faces", "Solid faces", "Show which faces are solid", 5);
        n("visualize_chunks_on_server", "Server chunks", "Show chunks loaded on the server", 5);
        n("visualize_sky_light_sections", "Sky light sections", "Show sky light sections", 5);
    }

    private static void n(String id, String name, String desc, int group) {
        NAMES.put(id, new String[]{name, desc, GROUPS[group]});
    }

    private static final String[][] SHORTCUTS = {{"B", "Hitboxes"}, {"G", "Chunk borders"}, {"H", "Advanced tooltips"}, {"F4", "Game modes"},
            {"N", "Spectator ↔ last mode"}, {"C", "Copy your location"}, {"T", "Reload resources"}, {"D", "Clear chat"}, {"Q", "All shortcuts in chat"}};

    private final net.minecraft.client.gui.screens.Screen parent;
    private final List<Info> all = new ArrayList<>();
    private final TextField search = new TextField("", "Search, e.g. light, chunk, memory", 40);
    private final TextField presetName = new TextField("", "Name, e.g. Building", 24);
    /** Stand vor der letzten Voreinstellung (zum Rückgängig machen) */
    private Map<Identifier, DebugScreenEntryStatus> undo;
    private String undoLabel;
    private String group = "All";
    private double scroll;

    public MeepDebugOptionsScreen(net.minecraft.client.gui.screens.Screen parent) {
        super("Debug screen");
        this.parent = parent;
        fields.put("f:search", search);
        fields.put("f:preset", presetName);
        for (Map.Entry<Identifier, DebugScreenEntry> e : DebugScreenEntries.allEntries().entrySet()) {
            Identifier id = e.getKey();
            String[] nm = id.getNamespace().equals("minecraft") ? NAMES.get(id.getPath()) : null;
            String name, desc, grp;
            if (nm != null) {
                name = nm[0];
                desc = nm[1];
                grp = nm[2];
            } else {
                name = pretty(id.getPath());
                boolean mod = !id.getNamespace().equals("minecraft");
                desc = mod ? "From " + modName(id.getNamespace()) : id.toString();
                grp = mod ? "Mods" : e.getValue().category() == DebugEntryCategory.RENDERER ? "In the world" : "More";
            }
            all.add(new Info(id, name, desc, grp, e.getValue()));
        }
        all.sort((a, b) -> {
            int ga = groupIndex(a.group), gb = groupIndex(b.group);
            return ga != gb ? Integer.compare(ga, gb) : Integer.compare(order(a.id), order(b.id));
        });
    }

    private static int order(Identifier id) {
        int i = 0;
        if (id.getNamespace().equals("minecraft")) for (String k : NAMES.keySet()) {
            if (k.equals(id.getPath())) return i;
            i++;
        }
        return 1000;
    }

    private static int groupIndex(String g) {
        for (int i = 0; i < GROUPS.length; i++) if (GROUPS[i].equals(g)) return i;
        return GROUPS.length;
    }

    private static String pretty(String p) {
        String s = p.replace('_', ' ').replace('/', ' ');
        return s.isEmpty() ? p : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static String modName(String ns) {
        try {
            var m = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer(ns);
            if (m.isPresent()) return m.get().getMetadata().getName();
        } catch (Throwable ignored) {
        }
        return ns;
    }

    private List<Info> shown() {
        String q = search.text.strip().toLowerCase(Locale.ROOT);
        List<Info> out = new ArrayList<>();
        for (Info i : all) {
            if (!q.isEmpty()) {
                if (!(i.name.toLowerCase(Locale.ROOT).contains(q) || i.desc.toLowerCase(Locale.ROOT).contains(q) || i.id.toString().contains(q))) continue;
            } else if (!group.equals("All") && !i.group.equals(group)) continue;
            out.add(i);
        }
        return out;
    }

    private DebugScreenEntryStatus status(Identifier id) {
        DebugScreenEntryStatus s = minecraft.debugEntries.getStatus(id);
        return s == null ? DebugScreenEntryStatus.NEVER : s;
    }

    // ---------- Zeichnen ----------

    @Override
    protected void draw(Ui u) {
        double[] p = AdvancedView.page(u, "Game", "Debug screen", "Choose what F3 shows");
        double x = p[0], w = p[1], top = p[2];
        Theme.Accent a = Theme.accent();
        // Suche + Voreinstellungen
        u.textField("f:search", x, top, 330, 42, search, Fonts.inter(Fonts.MEDIUM, 13), null, 0);
        u.textRight("Changes apply right away", x + w, top + 15, Fonts.inter(Fonts.MEDIUM, 12), c(DIM));

        double by = top + 60, bh = u.f.vh - by - 28;
        double navW = 200, rightW = 300, gap = 18;
        double lx = x + navW + gap, lw = w - navW - rightW - gap * 2, rx = x + w - rightW;
        nav(u, x, by, navW);
        list(u, lx, by, lw, bh);
        side(u, rx, by, rightW, bh);
    }

    private void nav(Ui u, double x, double y, double w) {
        Theme.Accent a = Theme.accent();
        Font f = Fonts.inter(Fonts.SEMIBOLD, 13.5f), cf = Fonts.inter(Fonts.MEDIUM, 11.5f);
        List<String> groups = new ArrayList<>();
        groups.add("All");
        for (String g : GROUPS) for (Info i : all) if (i.group.equals(g)) {
            groups.add(g);
            break;
        }
        boolean searching = !search.text.isBlank();
        for (String g : groups) {
            int total = 0, on = 0;
            for (Info i : all) if (g.equals("All") || i.group.equals(g)) {
                total++;
                if (status(i.id) != DebugScreenEntryStatus.NEVER) on++;
            }
            String id = "group:" + g;
            boolean sel = !searching && g.equals(group);
            float hp = u.hp(id);
            u.rr(x, y, w, 40, 12, sel ? c(a.c1(), 0.18f) : c(0xffffff, 0.05f * hp));
            if (sel) u.strokeRr(x, y, w, 40, 12, c(lighten(a.c1()), 0.45f));
            u.textMid(g, x + 14, y + 20, f, c(sel ? TEXT_BRIGHT : SOFT));
            String cnt = on + "/" + total;
            u.textRight(cnt, x + w - 14, y + 13, cf, c(MUTED));
            u.hit(id, x, y, w, 40, 12);
            y += 44;
        }
    }

    private void list(Ui u, double x, double y, double w, double h) {
        Theme.Accent a = Theme.accent();
        u.rr(x, y, w, h, 18, c(0x0d1117, 0.82f));
        u.strokeRr(x, y, w, h, 18, c(0xffffff, 0.08f));
        List<Info> rows = shown();
        boolean reduced;
        try {
            reduced = minecraft.showOnlyReducedInfo();
        } catch (Throwable t) {
            reduced = false;
        }
        double rowH = 56, headH = 30, pad = 8;
        boolean grouped = group.equals("All") || !search.text.isBlank();
        double contentH = pad * 2;
        String last = null;
        for (Info i : rows) {
            if (grouped && !i.group.equals(last)) {
                contentH += headH;
                last = i.group;
            }
            contentH += rowH;
        }
        if (rows.isEmpty()) contentH = 80;
        double max = Math.max(0, contentH - h);
        scroll = Math.max(0, Math.min(max, u.scrollFor("dbg", scroll)));
        Shape keep = u.g.getClip();
        u.g.clip(new Rectangle2D.Double(x, y + 1, w, h - 2));
        double ry = y + pad - scroll;
        if (rows.isEmpty()) u.text("Nothing matches \"" + search.text + "\".", x + 20, y + 30, Fonts.inter(Fonts.MEDIUM, 13), c(MUTED));
        last = null;
        Font nf = Fonts.inter(Fonts.SEMIBOLD, 13.5f), idf = Fonts.inter(Fonts.MEDIUM, 10.5f), df = Fonts.inter(Fonts.REGULAR, 12), bf = Fonts.inter(Fonts.SEMIBOLD, 12);
        String[] labels = {"Off", "In F3", "Always"};
        DebugScreenEntryStatus[] vals = {DebugScreenEntryStatus.NEVER, DebugScreenEntryStatus.IN_OVERLAY, DebugScreenEntryStatus.ALWAYS_ON};
        for (Info i : rows) {
            if (grouped && !i.group.equals(last)) {
                last = i.group;
                if (ry + headH > y && ry < y + h) u.text(i.group.toUpperCase(Locale.ROOT), x + 16, ry + 12, Fonts.inter(Fonts.BOLD, 11), c(MUTED));
                ry += headH;
            }
            if (ry + rowH > y && ry < y + h) {
                boolean allowed = i.entry.isAllowed(reduced);
                double segW = 3 * 70 + 6, sx = x + w - 14 - segW, sy = ry + rowH / 2 - 17;
                u.text(u.fit(i.name, nf, sx - x - 40), x + 16, ry + 10, nf, c(allowed ? TEXT_BRIGHT : MUTED));
                double nw = u.width(u.fit(i.name, nf, sx - x - 40), nf);
                if (nw + 10 + 120 < sx - x - 24) u.text(u.fit(i.id.toString().replace("minecraft:", ""), idf, sx - x - 40 - nw - 10), x + 16 + nw + 10, ry + 12, idf, c(DIM));
                String desc = allowed ? i.desc : "Hidden on this server (reduced debug info)";
                u.text(u.fit(desc, df, sx - x - 30), x + 16, ry + 30, df, c(MUTED));
                // Off / In F3 / Always
                u.rr(sx, sy, segW, 34, 11, c(0xffffff, 0.05f));
                u.strokeRr(sx, sy, segW, 34, 11, c(0xffffff, 0.08f));
                DebugScreenEntryStatus cur = status(i.id);
                for (int k = 0; k < 3; k++) {
                    String bid = "set:" + i.id + ":" + k;
                    double bx = sx + 3 + k * 70;
                    boolean on = cur == vals[k];
                    float hp = allowed ? u.hp(bid) : 0;
                    if (on) u.rr(bx, sy + 3, 68, 28, 8, k == 0 ? c(0xffffff, 0.12f) : c(a.c1(), allowed ? 0.3f : 0.12f));
                    else if (hp > 0) u.rr(bx, sy + 3, 68, 28, 8, c(0xffffff, 0.05f * hp));
                    if (on && k > 0) u.strokeRr(bx, sy + 3, 68, 28, 8, c(lighten(a.c1()), allowed ? 0.6f : 0.25f));
                    u.textMid(labels[k], bx + 34 - u.width(labels[k], bf) / 2, sy + 17, bf, c(on ? (allowed ? TEXT_BRIGHT : MUTED) : MUTED));
                    if (allowed) u.hit(bid, bx, sy + 3, 68, 28, 8);
                }
            }
            ry += rowH;
        }
        u.g.setClip(keep);
        if (max > 0) u.scrollbar("dbg", x + w - 6, y + 10, h - 20, contentH, scroll, max, 4, false);
    }

    /** Chips mit Zeilenumbruch: {id, Text, an?} → Höhe; zeichnet nur, wenn draw */
    private double chips(Ui u, List<String[]> items, double x, double y, double w, boolean draw) {
        Font cf = Fonts.inter(Fonts.SEMIBOLD, 12);
        Theme.Accent a = Theme.accent();
        double cx = x, ry = y;
        for (String[] it : items) {
            double cw = u.width(it[1], cf) + 22;
            if (cx + cw > x + w) {
                cx = x;
                ry += 32;
            }
            if (draw) {
                boolean on = "1".equals(it[2]);
                float hp = u.hp(it[0]);
                u.rr(cx, ry, cw, 26, 13, on ? c(a.c1(), 0.24f) : c(0xffffff, 0.06f + 0.06f * hp));
                u.strokeRr(cx, ry, cw, 26, 13, on ? c(lighten(a.c1()), 0.5f) : c(0xffffff, 0.08f + 0.06f * hp));
                u.textMid(it[1], cx + 11, ry + 13, cf, c(on ? TEXT_BRIGHT : SOFT));
                u.hit(it[0], cx, ry, cw, 26, 13);
            }
            cx += cw + 6;
        }
        return ry + 26 - y;
    }

    private void side(Ui u, double x, double y, double w, double h) {
        Font lf = Fonts.inter(Fonts.BOLD, 11), kf = Fonts.inter(Fonts.BOLD, 11), sf = Fonts.inter(Fonts.REGULAR, 12.5f), hf = Fonts.inter(Fonts.REGULAR, 11.5f);
        var list = minecraft.debugEntries;
        // ---- Voreinstellungen
        u.text("PRESETS", x, y + 4, lf, c(MUTED));
        double cy = y + 24;
        List<String[]> items = new ArrayList<>();
        items.add(new String[]{"preset:default", "Default", list.isUsingProfile(DebugScreenProfile.DEFAULT) ? "1" : "0"});
        items.add(new String[]{"preset:performance", "Performance", list.isUsingProfile(DebugScreenProfile.PERFORMANCE) ? "1" : "0"});
        items.add(new String[]{"preset:nothing", "Nothing", "0"});
        for (String name : de.lordmeep.meep.data.MeepConfig.f3Presets.keySet())
            items.add(new String[]{"upreset:" + name, name, matches(name) ? "1" : "0"});
        double ph = chips(u, items, x + 12, cy + 12, w - 24, false);
        double boxH = ph + 24 + 46 + (undo != null ? 34 : 0) + 18;
        u.rr(x, cy, w, boxH, 14, c(0xffffff, 0.04f));
        chips(u, items, x + 12, cy + 12, w - 24, true);
        double ry = cy + 12 + ph + 12;
        if (undo != null) {
            u.button("undo", x + 12, ry, w - 24, 28, "Undo " + undoLabel + " (back to your setup)", Ui.Style.SECONDARY, null);
            ry += 34;
        }
        // eigene speichern
        u.textField("f:preset", x + 12, ry, w - 24 - 76, 34, presetName, Fonts.inter(Fonts.MEDIUM, 12.5f), null, 0);
        u.button("preset:save", x + w - 12 - 70, ry, 70, 34, "Save", presetName.text.isBlank() ? Ui.Style.GHOST : Ui.Style.PRIMARY, null);
        ry += 40;
        u.text(de.lordmeep.meep.data.MeepConfig.f3Presets.isEmpty() ? "Saves what is on right now as your own preset." : "Right-click your own preset to delete it.",
                x + 12, ry, hf, c(DIM));
        cy += boxH + 22;

        // ---- Immer sichtbar: wie ausführlich
        u.text("ALWAYS ON SCREEN", x, cy, lf, c(MUTED));
        cy += 20;
        List<String[]> always = new ArrayList<>();
        for (Info i : all)
            if (status(i.id) == DebugScreenEntryStatus.ALWAYS_ON) {
                boolean full = de.lordmeep.meep.data.MeepConfig.f3Full.contains(i.id.toString());
                always.add(new String[]{"full:" + i.id, i.name + "  ·  " + (full ? "Full" : "Minimal"), full ? "1" : "0"});
            }
        if (always.isEmpty()) {
            u.rr(x, cy, w, 48, 14, c(0xffffff, 0.04f));
            u.text("Nothing – F3 closed shows nothing.", x + 14, cy + 16, sf, c(MUTED));
            cy += 48;
        } else {
            double ah = chips(u, always, x + 12, cy + 12, w - 24, false);
            u.rr(x, cy, w, ah + 24 + 22, 14, c(0xffffff, 0.04f));
            chips(u, always, x + 12, cy + 12, w - 24, true);
            u.text("Click: Minimal = small line, Full = card", x + 12, cy + 12 + ah + 8, hf, c(DIM));
            cy += ah + 24 + 22;
        }
        cy += 22;
        // ---- Tastenkürzel (so viele wie passen)
        if (y + h - cy < 60) return;
        u.text("F3 SHORTCUTS", x, cy, lf, c(MUTED));
        cy += 20;
        double sh = Math.min(h - (cy - y), 16 + SHORTCUTS.length * 28);
        u.rr(x, cy, w, sh, 14, c(0xffffff, 0.04f));
        double sy = cy + 10;
        for (String[] s : SHORTCUTS) {
            if (sy + 24 > cy + sh) break;
            double kx = x + 14;
            for (String key : new String[]{"F3", s[0]}) {
                double kw = u.width(key, kf) + 14;
                u.rr(kx, sy + 2, kw, 20, 6, c(0xffffff, 0.08f));
                u.strokeRr(kx, sy + 2, kw, 20, 6, c(0xffffff, 0.14f));
                u.textMid(key, kx + 7, sy + 12, kf, c(TEXT));
                kx += kw + 4;
            }
            u.textMid(s[1], x + 90, sy + 12, sf, c(SOFT));
            sy += 28;
        }
    }

    /** Stimmt der aktuelle Stand mit dieser eigenen Voreinstellung überein? */
    private boolean matches(String name) {
        Map<String, String> p = de.lordmeep.meep.data.MeepConfig.f3Presets.get(name);
        if (p == null) return false;
        for (Info i : all) {
            String want = p.getOrDefault(i.id.toString(), "never");
            if (!want.equals(status(i.id).getSerializedName())) return false;
        }
        return true;
    }

    private Map<Identifier, DebugScreenEntryStatus> snapshot() {
        Map<Identifier, DebugScreenEntryStatus> m = new LinkedHashMap<>();
        for (Info i : all) m.put(i.id, status(i.id));
        return m;
    }

    /** vor dem Laden einer Voreinstellung merken, was eingestellt war */
    private void remember(String label) {
        undo = snapshot();
        undoLabel = label;
    }

    // ---------- Eingaben ----------

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        scroll -= amount * 70;
        return true;
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        scroll = 0;
    }

    @Override
    protected void onAction(String id) {
        var list = minecraft.debugEntries;
        if (id.startsWith("group:")) {
            group = id.substring(6);
            search.setText("");
            scroll = 0;
        } else if (id.startsWith("set:")) {
            int k = id.lastIndexOf(':');
            Identifier eid = Identifier.parse(id.substring(4, k));
            int v = Integer.parseInt(id.substring(k + 1));
            list.setStatus(eid, v == 0 ? DebugScreenEntryStatus.NEVER : v == 1 ? DebugScreenEntryStatus.IN_OVERLAY : DebugScreenEntryStatus.ALWAYS_ON);
        } else if (id.startsWith("full:")) {
            String eid = id.substring(5);
            if (!de.lordmeep.meep.data.MeepConfig.f3Full.remove(eid)) de.lordmeep.meep.data.MeepConfig.f3Full.add(eid);
            de.lordmeep.meep.data.MeepConfig.save();
        } else if (id.startsWith("upreset:")) {
            String name = id.substring(8);
            Map<String, String> p = de.lordmeep.meep.data.MeepConfig.f3Presets.get(name);
            if (p != null) {
                remember("\"" + name + "\"");
                for (Info i : all) list.setStatus(i.id, parse(p.getOrDefault(i.id.toString(), "never")));
            }
        } else switch (id) {
            case "preset:default" -> {
                remember("Default");
                list.loadProfile(DebugScreenProfile.DEFAULT);
            }
            case "preset:performance" -> {
                remember("Performance");
                list.loadProfile(DebugScreenProfile.PERFORMANCE);
            }
            case "preset:nothing" -> {
                remember("Nothing");
                for (Info i : all) list.setStatus(i.id, DebugScreenEntryStatus.NEVER);
            }
            case "undo" -> {
                if (undo != null) undo.forEach(list::setStatus);
                undo = null;
            }
            case "preset:save" -> savePreset();
            case "back", "back:crumb" -> onClose();
            default -> {
            }
        }
        markDirty();
    }

    private static DebugScreenEntryStatus parse(String s) {
        for (DebugScreenEntryStatus v : DebugScreenEntryStatus.values()) if (v.getSerializedName().equals(s)) return v;
        return DebugScreenEntryStatus.NEVER;
    }

    private void savePreset() {
        String name = presetName.text.strip();
        if (name.isEmpty()) return;
        Map<String, String> p = new LinkedHashMap<>();
        for (Info i : all) if (status(i.id) != DebugScreenEntryStatus.NEVER) p.put(i.id.toString(), status(i.id).getSerializedName());
        de.lordmeep.meep.data.MeepConfig.f3Presets.put(name, p);
        de.lordmeep.meep.data.MeepConfig.save();
        presetName.setText("");
        markDirty();
    }

    @Override
    protected void onSubmit(TextField tf) {
        if (tf == presetName) savePreset();
    }

    /** Rechtsklick auf eine eigene Voreinstellung: löschen */
    @Override
    public boolean mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT) {
            var hit = frame.hitAt(event.x() * (frame.vw / width), event.y() * (frame.vh / height));
            if (hit != null && hit.id().startsWith("upreset:")) {
                de.lordmeep.meep.data.MeepConfig.f3Presets.remove(hit.id().substring(8));
                de.lordmeep.meep.data.MeepConfig.save();
                de.lordmeep.meep.screen.UiSounds.click();
                markDirty();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    protected String redrawKey() {
        StringBuilder k = new StringBuilder(group).append('|').append(Math.round(scroll)).append('|').append(undo != null)
                .append(de.lordmeep.meep.data.MeepConfig.f3Presets.keySet()).append(de.lordmeep.meep.data.MeepConfig.f3Full).append(presetName.text.isBlank());
        for (Info i : all) k.append(status(i.id).ordinal());
        return k.toString();
    }

    @Override
    public void removed() {
        try {
            minecraft.debugEntries.save();
        } catch (Throwable ignored) {
        }
        super.removed();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
