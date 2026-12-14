package de.lordmeep.meep.screen;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import de.lordmeep.meep.ui.StatsView;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatType;
import net.minecraft.stats.Stats;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;

/** Statistiken im Meep-Stil (ersetzt den Vanilla-Statistik-Screen). */
public class MeepStatsScreen extends MeepScreen {

    private static final long REFRESH_MS = 1000;

    private final Screen parent;
    private final StatsView.Model m = new StatsView.Model();
    private final TextField search = new TextField("", "Search", 64);
    private static String lastTab = "general";
    private long lastBuild, requestedAt;
    private String lastQuery = "";

    // Spalten je Tab
    private static final String[] ITEM_COLS = {"Mined", "Crafted", "Used", "Broken", "Picked up", "Dropped"};
    private static final String[] ITEM_CATS = {"All", "Blocks", "Tools & weapons", "Food", "Other"};
    private static final String[] MOB_COLS = {"Killed", "Killed you"};
    private static final String[] MOB_CATS = {"All", "Hostile", "Friendly"};
    private int itemSort, mobSort;
    private boolean itemAsc, mobAsc;
    private int itemCat, mobCat;

    private static final Map<Item, String> NAMES = new HashMap<>();

    public MeepStatsScreen(Screen parent) {
        super("Statistics");
        this.parent = parent;
        m.tab = lastTab;
        m.search = search;
        fields.put("f:search", search);
    }

    @Override
    protected void init() {
        super.init();
        Progress.lastStats = true;
        // Wie Vanilla: aktuelle Zahlen beim Server anfragen
        try {
            if (minecraft.getConnection() != null && System.currentTimeMillis() - requestedAt > 2000) {
                minecraft.getConnection().send(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.REQUEST_STATS));
                requestedAt = System.currentTimeMillis();
                m.loading = true;
            }
        } catch (Throwable ignored) {
        }
        lastBuild = 0;
    }

    @Override
    protected Collection<TextField> visibleFields() {
        return m.tab.equals("general") ? List.of() : List.of(search);
    }

    @Override
    protected String transitionKey() {
        return m.tab;
    }

    @Override
    protected String redrawKey() {
        long bucket = System.currentTimeMillis() / REFRESH_MS;
        return m.tab + "|" + bucket + "|" + search.text + "|" + itemSort + itemAsc + itemCat + mobSort + mobAsc + mobCat;
    }

    @Override
    protected void draw(Ui u) {
        long now = System.currentTimeMillis();
        if (now - lastBuild >= REFRESH_MS || !search.text.equals(lastQuery)) {
            build();
            lastBuild = now;
            lastQuery = search.text;
        }
        StatsView.draw(u, m);
    }

    private StatsCounter stats() {
        return minecraft.player == null ? new StatsCounter() : minecraft.player.getStats();
    }

    private void build() {
        StatsCounter st = stats();
        m.scope = scope();
        int play = st.getValue(Stats.CUSTOM.get(Stats.PLAY_TIME));
        if (play > 0) m.loading = false;
        switch (m.tab) {
            case "items" -> buildItems(st);
            case "mobs" -> buildMobs(st);
            default -> buildGeneral(st);
        }
    }

    private String scope() {
        try {
            var sd = minecraft.getCurrentServer();
            if (sd != null) return (sd.name == null || sd.name.isBlank() ? sd.ip : sd.name).replaceAll("§.", "") + " · all time";
            var srv = minecraft.getSingleplayerServer();
            if (srv != null) return srv.getWorldData().getLevelName() + " · all time";
        } catch (Throwable ignored) {
        }
        return "All time";
    }

    // ------------------------------------------------------------------ General

    private static final List<Identifier> MOVEMENT = List.of(Stats.WALK_ONE_CM, Stats.SPRINT_ONE_CM, Stats.AVIATE_ONE_CM, Stats.SWIM_ONE_CM,
            Stats.BOAT_ONE_CM, Stats.HORSE_ONE_CM, Stats.FLY_ONE_CM, Stats.WALK_UNDER_WATER_ONE_CM, Stats.WALK_ON_WATER_ONE_CM, Stats.CROUCH_ONE_CM,
            Stats.MINECART_ONE_CM, Stats.PIG_ONE_CM, Stats.STRIDER_ONE_CM, Stats.HAPPY_GHAST_ONE_CM, Stats.NAUTILUS_ONE_CM, Stats.FALL_ONE_CM,
            Stats.CLIMB_ONE_CM);

    private void buildGeneral(StatsCounter st) {
        m.heroes.clear();
        int playTicks = value(st, Stats.PLAY_TIME);
        long distCm = 0;
        for (Identifier id : MOVEMENT) if (id != Stats.FALL_ONE_CM) distCm += value(st, id);
        int mined = 0, bestOre = 0;
        Block best = null;
        for (Block b : BuiltInRegistries.BLOCK) {
            int v = st.getValue(Stats.BLOCK_MINED, b);
            mined += v;
        }
        int kills = value(st, Stats.MOB_KILLS), deaths = value(st, Stats.DEATHS);
        EntityType<?> topMob = null;
        int topKills = 0;
        for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
            int v = st.getValue(Stats.ENTITY_KILLED, t);
            if (v > topKills) {
                topKills = v;
                topMob = t;
            }
        }
        int jumps = value(st, Stats.JUMP);
        hero("clock", "Play time", duration(playTicks), null);
        hero("route", "Distance", distance(distCm), "walked, flown, swum and ridden");
        hero("pickaxe", "Blocks mined", num(mined), null);
        hero("sword", "Mobs killed", num(kills), topMob == null ? null : "top: " + topMob.getDescription().getString() + " · " + num(topKills));
        hero("skull", "Deaths", num(deaths), jumps > 0 ? num(jumps) + " jumps" : null);

        // Karten: Bewegung, Aktivität, Blöcke & Menüs
        StatsView.Card move = card(0, "MOVEMENT"), act = card(1, "ACTIVITY"), blocks = card(2, "BLOCKS & MENUS");
        int max = 1;
        for (Identifier id : MOVEMENT) max = Math.max(max, value(st, id));
        for (Identifier id : MOVEMENT) {
            int v = value(st, id);
            if (v <= 0) continue;
            StatsView.Line l = line(id, st);
            l.bar = v / (double) max;
            move.lines.add(l);
        }
        move.lines.sort(Comparator.comparingDouble((StatsView.Line l) -> -l.bar));
        List<Object[]> a = new ArrayList<>(), b = new ArrayList<>();
        for (Stat<Identifier> s : Stats.CUSTOM) {
            Identifier id = s.getValue();
            if (MOVEMENT.contains(id) || id.equals(Stats.PLAY_TIME)) continue;
            int v = st.getValue(s);
            if (v <= 0) continue;
            String p = id.getPath();
            boolean block = p.startsWith("interact_with_") || p.startsWith("open_") || p.startsWith("inspect_") || p.contains("_cauldron")
                    || p.startsWith("clean_") || p.startsWith("fill_") || p.startsWith("play_") || p.startsWith("trigger_") || p.startsWith("tune_")
                    || p.startsWith("pot_") || p.equals("eat_cake_slice") || p.equals("bell_ring") || p.equals("target_hit");
            (block ? b : a).add(new Object[]{v, line(id, st)});
        }
        a.sort((x, y) -> Integer.compare((int) y[0], (int) x[0]));
        b.sort((x, y) -> Integer.compare((int) y[0], (int) x[0]));
        for (Object[] o : a) act.lines.add((StatsView.Line) o[1]);
        for (Object[] o : b) blocks.lines.add((StatsView.Line) o[1]);
    }

    private StatsView.Card card(int i, String title) {
        while (m.cards.size() <= i) m.cards.add(new StatsView.Card());
        StatsView.Card c = m.cards.get(i);
        c.title = title;
        c.lines.clear();
        return c;
    }

    private void hero(String icon, String label, String value, String sub) {
        StatsView.Hero h = new StatsView.Hero();
        h.icon = icon;
        h.label = label;
        h.value = value;
        h.sub = sub;
        m.heroes.add(h);
    }

    private static int value(StatsCounter st, Identifier id) {
        return st.getValue(Stats.CUSTOM.get(id));
    }

    private static StatsView.Line line(Identifier id, StatsCounter st) {
        Stat<Identifier> s = Stats.CUSTOM.get(id);
        StatsView.Line l = new StatsView.Line();
        l.label = Component.translatable("stat." + id.toString().replace(':', '.')).getString();
        l.value = s.format(st.getValue(s));
        return l;
    }

    // ------------------------------------------------------------------ Items

    private void buildItems(StatsCounter st) {
        m.cats = ITEM_CATS;
        m.cat = itemCat;
        m.columns = ITEM_COLS;
        m.sortCol = itemSort;
        m.sortAsc = itemAsc;
        String q = search.text.strip().toLowerCase(Locale.ROOT);
        List<StatsView.Row> rows = new ArrayList<>();
        int touched = 0;
        for (Item it : BuiltInRegistries.ITEM) {
            int[] v = new int[6];
            if (it instanceof BlockItem bi) v[0] = st.getValue(Stats.BLOCK_MINED, bi.getBlock());
            v[1] = get(st, Stats.ITEM_CRAFTED, it);
            v[2] = get(st, Stats.ITEM_USED, it);
            v[3] = get(st, Stats.ITEM_BROKEN, it);
            v[4] = get(st, Stats.ITEM_PICKED_UP, it);
            v[5] = get(st, Stats.ITEM_DROPPED, it);
            boolean any = false;
            for (int x : v) any |= x > 0;
            if (!any) continue;
            touched++;
            if (!inItemCat(it, itemCat)) continue;
            String name = NAMES.computeIfAbsent(it, k -> new ItemStack(k).getHoverName().getString());
            if (!q.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(q) && !BuiltInRegistries.ITEM.getKey(it).getPath().contains(q)) continue;
            StatsView.Row r = new StatsView.Row();
            r.icon = BuiltInRegistries.ITEM.getKey(it).toString();
            r.name = name;
            r.raw = v;
            r.values = new String[6];
            for (int i = 0; i < 6; i++) r.values[i] = num(v[i]);
            rows.add(r);
        }
        sortRows(rows, itemSort, itemAsc);
        m.rows.clear();
        m.rows.addAll(rows);
        m.countLabel = touched == 1 ? "1 item you have touched" : num(touched) + " items you have touched";
        m.empty = touched == 0 ? "Nothing here yet – mine, craft or pick something up." : "No item matches.";
    }

    private static boolean inItemCat(Item it, int cat) {
        if (cat == 0) return true;
        ItemStack s = new ItemStack(it);
        boolean block = it instanceof BlockItem;
        boolean tool = s.isDamageableItem();
        boolean food = s.has(DataComponents.FOOD);
        return switch (cat) {
            case 1 -> block;
            case 2 -> tool;
            case 3 -> food;
            default -> !block && !tool && !food;
        };
    }

    private static <T> int get(StatsCounter st, StatType<T> type, T value) {
        return type.contains(value) ? st.getValue(type, value) : 0;
    }

    // ------------------------------------------------------------------ Mobs

    private void buildMobs(StatsCounter st) {
        m.cats = MOB_CATS;
        m.cat = mobCat;
        m.columns = MOB_COLS;
        m.sortCol = mobSort;
        m.sortAsc = mobAsc;
        String q = search.text.strip().toLowerCase(Locale.ROOT);
        List<StatsView.Row> rows = new ArrayList<>();
        int touched = 0;
        for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) {
            int k = st.getValue(Stats.ENTITY_KILLED, t), by = st.getValue(Stats.ENTITY_KILLED_BY, t);
            if (k <= 0 && by <= 0) continue;
            touched++;
            boolean hostile = t.getCategory() == net.minecraft.world.entity.MobCategory.MONSTER;
            if (mobCat == 1 && !hostile || mobCat == 2 && hostile) continue;
            String name = t.getDescription().getString();
            if (!q.isEmpty() && !name.toLowerCase(Locale.ROOT).contains(q)) continue;
            StatsView.Row r = new StatsView.Row();
            r.name = name;
            r.icon = SpawnEggItem.byId(t).map(h -> BuiltInRegistries.ITEM.getKey(h.value()).toString()).orElse(null);
            r.raw = new int[]{k, by};
            r.values = new String[]{num(k), num(by)};
            rows.add(r);
        }
        sortRows(rows, mobSort, mobAsc);
        m.rows.clear();
        m.rows.addAll(rows);
        m.countLabel = touched == 1 ? "1 mob you have met" : num(touched) + " mobs you have met in battle";
        m.empty = touched == 0 ? "No fights yet." : "No mob matches.";
    }

    private static void sortRows(List<StatsView.Row> rows, int col, boolean asc) {
        Comparator<StatsView.Row> c = Comparator.comparingInt(r -> r.raw[Math.min(col, r.raw.length - 1)]);
        if (!asc) c = c.reversed();
        rows.sort(c.thenComparing(r -> r.name));
    }

    // ------------------------------------------------------------------ Formatierung

    private static String num(long v) {
        return String.format(Locale.ROOT, "%,d", v);
    }

    private static String duration(int ticks) {
        long min = ticks / 20 / 60;
        if (min < 60) return min + " min";
        long h = min / 60;
        return h < 100 ? h + " h " + (min % 60) + " min" : num(h) + " h";
    }

    private static String distance(long cm) {
        double m = cm / 100.0;
        if (m < 1000) return Math.round(m) + " m";
        return String.format(Locale.ROOT, m < 100_000 ? "%.1f km" : "%,.0f km", m / 1000.0);
    }

    // ------------------------------------------------------------------ Eingaben

    @Override
    protected void onFieldChanged(TextField tf) {
        m.scroll = 0;
        markDirty();
    }

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        if (m.tab.equals("general")) {
            // Karte unter der Maus scrollen
            double w = frame.vw - 96, gap = 14, cw = (w - gap * 2) / 3;
            int i = (int) Math.floor((vx - 48) / (cw + gap));
            if (i >= 0 && i < m.cards.size()) m.cards.get(i).scroll -= amount * 60;
        } else m.scroll -= amount * 60;
        markDirty();
        return true;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    protected void onAction(String id) {
        if (id.startsWith("tab:")) {
            m.tab = lastTab = id.substring(4);
            m.scroll = 0;
            search.setText("");
            focus(null);
            lastBuild = 0;
            markDirty();
            return;
        }
        if (id.startsWith("cat:")) {
            int c = Integer.parseInt(id.substring(4));
            if (m.tab.equals("items")) itemCat = c;
            else mobCat = c;
            m.scroll = 0;
            lastBuild = 0;
            markDirty();
            return;
        }
        if (id.startsWith("sort:")) {
            int c = Integer.parseInt(id.substring(5));
            if (m.tab.equals("items")) {
                if (itemSort == c) itemAsc = !itemAsc;
                else {
                    itemSort = c;
                    itemAsc = false;
                }
            } else {
                if (mobSort == c) mobAsc = !mobAsc;
                else {
                    mobSort = c;
                    mobAsc = false;
                }
            }
            lastBuild = 0;
            markDirty();
            return;
        }
        switch (id) {
            case "prog:adv" -> Progress.show(parent, false);
            case "back", "back:crumb" -> onClose();
            default -> {
            }
        }
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (event.hasControlDown() && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_F && !m.tab.equals("general")) {
            focus(search);
            return true;
        }
        if (event.hasControlDown() && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_F) {
            onAction("tab:items");
            focus(search);
            return true;
        }
        return super.keyPressed(event);
    }
}
