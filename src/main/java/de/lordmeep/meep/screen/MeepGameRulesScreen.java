package de.lordmeep.meep.screen;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.mojang.brigadier.arguments.IntegerArgumentType;

import de.lordmeep.meep.ui.AdvancedView;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.options.HasGamemasterPermissionReaction;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundSetGameRulePacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRuleCategory;
import net.minecraft.world.level.gamerules.GameRules;

/** Game rules beim Welt-Erstellen – bearbeitet eine Kopie, „Done“ übernimmt sie in den Vanilla-Zustand. */
public class MeepGameRulesScreen extends MeepScreen implements HasGamemasterPermissionReaction {

    private static final List<GameRuleCategory> ORDER = List.of(GameRuleCategory.PLAYER, GameRuleCategory.MOBS, GameRuleCategory.SPAWNING,
            GameRuleCategory.DROPS, GameRuleCategory.UPDATES, GameRuleCategory.CHAT, GameRuleCategory.MISC);

    private final Screen parent;
    private final WorldCreationUiState ui;
    private final GameRules rules;
    private final List<Entry> entries = new ArrayList<>();
    private final TextField search = new TextField("", "Search rules", 64);
    private String category = "all";
    private double scroll;

    private static final class Entry {
        GameRule<?> rule;
        String id, name, desc, category, categoryKey;
        int order;
        boolean bool;
        int min = Integer.MIN_VALUE, max = Integer.MAX_VALUE;
        TextField field;
    }

    // Ingame-Modus (Server liefert die Werte, Änderungen gehen als Paket zurück)
    private final ClientPacketListener connection;
    private final Map<String, String> initial = new HashMap<>();
    private boolean loaded, requested;

    /** Beim Welt-Erstellen: bearbeitet eine Kopie, „Done“ übernimmt sie. */
    public MeepGameRulesScreen(Screen parent, WorldCreationUiState ui) {
        super("Game rules");
        this.parent = parent;
        this.ui = ui;
        this.connection = null;
        this.rules = ui.getGameRules().copy(ui.getSettings().dataConfiguration().enabledFeatures());
        rules.availableRules().forEach(this::addEntry);
        sortEntries();
        loaded = true;
    }

    /** Ingame (Pause → World → Edit Game Rules). Werte kommen vom Server. */
    public MeepGameRulesScreen(Screen lastScreen, ClientPacketListener connection) {
        super("Game rules");
        this.parent = lastScreen;
        this.ui = null;
        this.connection = connection;
        this.rules = new GameRules(connection.enabledFeatures());
    }

    private void addEntry(GameRule<?> r) {
        Entry e = new Entry();
        e.rule = r;
        e.id = r.id();
        String key = r.getDescriptionId();
        var lang = net.minecraft.locale.Language.getInstance();
        e.name = lang.has(key) ? I18n.get(key) : e.id;
        e.desc = lang.has(key + ".description") ? I18n.get(key + ".description") : "";
        e.category = r.category().label().getString();
        e.categoryKey = r.category().id().getPath();
        int o = ORDER.indexOf(r.category());
        e.order = o < 0 ? ORDER.size() : o;
        e.bool = r.valueClass() == Boolean.class;
        if (!e.bool) {
            if (r.argument() instanceof IntegerArgumentType ia) {
                e.min = ia.getMinimum();
                e.max = ia.getMaximum();
            }
            e.field = new TextField(rules.getAsString(r), "", 11);
            if (fieldsReady) fields.put("f:r:" + e.id, e.field);
        }
        entries.add(e);
    }

    private boolean fieldsReady;

    private void sortEntries() {
        entries.sort((a, b) -> a.order != b.order ? Integer.compare(a.order, b.order) : a.name.compareToIgnoreCase(b.name));
    }

    /** Vom Server gelieferte Werte (über ClientPacketListenerMixin). */
    public void receiveValues(Map<ResourceKey<GameRule<?>>, String> values) {
        if (loaded || connection == null) return;
        values.forEach((key, str) -> {
            GameRule<?> r = BuiltInRegistries.GAME_RULE.getValue(key);
            if (r == null) return;
            if (!applyString(r, str)) return;
            initial.put(r.id(), rules.getAsString(r));
            addEntry(r);
        });
        sortEntries();
        loaded = true;
        markDirty();
    }

    private <T> boolean applyString(GameRule<T> r, String str) {
        var res = r.deserialize(str).result();
        res.ifPresent(v -> rules.set(r, v, null));
        return res.isPresent();
    }

    private boolean hasPending() {
        for (Entry e : entries) if (!rules.getAsString(e.rule).equals(initial.get(e.id))) return true;
        return false;
    }

    @Override
    public void onGamemasterPermissionChanged(boolean allowed) {
        if (!allowed) minecraft.gui.setScreen(parent);
    }

    @Override
    protected void init() {
        super.init();
        fields.put("f:search", search);
        for (Entry e : entries) if (e.field != null) fields.put("f:r:" + e.id, e.field);
        fieldsReady = true;
        if (connection != null && !requested) {
            requested = true;
            connection.send(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.REQUEST_GAMERULE_VALUES));
        }
    }

    @Override
    protected Collection<TextField> visibleFields() {
        List<TextField> list = new ArrayList<>();
        list.add(search);
        for (Entry e : shown()) if (e.field != null) list.add(e.field);
        return list;
    }

    // ---------- Werte ----------

    @SuppressWarnings("unchecked")
    private <T> T value(Entry e) {
        return rules.get((GameRule<T>) e.rule);
    }

    @SuppressWarnings("unchecked")
    private <T> void set(Entry e, Object v) {
        rules.set((GameRule<T>) e.rule, (T) v, null);
    }

    private boolean changed(Entry e) {
        return !String.valueOf((Object) value(e)).equals(String.valueOf(e.rule.defaultValue()));
    }

    private Integer parse(Entry e) {
        try {
            long v = Long.parseLong(e.field.text.trim());
            if (v < e.min || v > e.max) return null;
            return (int) v;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private void setInt(Entry e, int v) {
        v = Math.max(e.min, Math.min(e.max, v));
        set(e, v);
        e.field.setText(String.valueOf(v));
    }

    private List<Entry> shown() {
        String q = search.text.trim().toLowerCase(Locale.ROOT);
        List<Entry> out = new ArrayList<>();
        for (Entry e : entries) {
            if ("changed".equals(category) ? !changed(e) : !"all".equals(category) && !e.categoryKey.equals(category)) continue;
            if (!q.isEmpty() && !e.name.toLowerCase(Locale.ROOT).contains(q) && !e.id.toLowerCase(Locale.ROOT).contains(q)
                    && !e.desc.toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(e);
        }
        return out;
    }

    private Entry entry(String id) {
        for (Entry e : entries) if (e.id.equals(id)) return e;
        return null;
    }

    // ---------- Zeichnen ----------

    @Override
    protected void draw(Ui u) {
        AdvancedView.RulesModel m = new AdvancedView.RulesModel();
        m.search = search;
        Map<String, String> cats = new LinkedHashMap<>();
        int changed = 0;
        for (Entry e : entries) {
            cats.putIfAbsent(e.categoryKey, e.category);
            if (changed(e)) changed++;
        }
        cats.forEach((k, v) -> m.categories.add(new String[]{k, v}));
        if ("changed".equals(category) && changed == 0) category = "all";
        m.category = category;
        m.changed = changed;
        for (Entry e : shown()) {
            AdvancedView.Rule r = new AdvancedView.Rule();
            r.id = e.id;
            r.name = e.name;
            r.desc = e.desc;
            r.category = e.category;
            r.bool = e.bool;
            r.changed = changed(e);
            if (e.bool) r.boolValue = (Boolean) value(e);
            else {
                r.field = e.field;
                r.invalid = parse(e) == null;
            }
            m.rules.add(r);
        }
        m.scroll = scroll;
        m.loading = !loaded;
        m.crumb = connection != null ? "World" : "Create world";
        AdvancedView.gameRules(u, m);
        scroll = m.scroll;
    }

    // ---------- Eingabe ----------

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        scroll -= amount * 70;
        return true;
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        if (tf == search) {
            scroll = 0;
            return;
        }
        for (Entry e : entries) {
            if (e.field != tf) continue;
            Integer v = parse(e);
            if (v != null) set(e, v);
        }
    }

    @Override
    protected void focus(TextField tf) {
        // Beim Verlassen eines Zahlenfelds ungültige Eingaben auf den gültigen Wert zurücksetzen
        TextField before = focusedField;
        super.focus(tf);
        if (before != null && before != tf) {
            for (Entry e : entries) {
                if (e.field == before && parse(e) == null) e.field.setText(String.valueOf((Object) value(e)));
            }
        }
    }

    @Override
    protected void onSubmit(TextField tf) {
        focus(null);
    }

    @Override
    protected boolean onFieldEscape(TextField tf) {
        focus(null);
        return true;
    }

    @Override
    public void onClose() {
        if (connection != null && loaded && hasPending()) {
            minecraft.gui.setScreen(new ConfirmScreen(discard -> minecraft.gui.setScreen(discard ? parent : this),
                    Component.translatable("editGamerule.inGame.discardChanges.title"),
                    Component.translatable("editGamerule.inGame.discardChanges.message")));
            return;
        }
        minecraft.gui.setScreen(parent);
    }

    @Override
    protected void onAction(String id) {
        if (id.startsWith("cat:")) {
            category = id.substring(4);
            scroll = 0;
            return;
        }
        int c = id.indexOf(':');
        Entry e = c > 0 ? entry(id.substring(c + 1)) : null;
        if (e != null) {
            switch (id.substring(0, c)) {
                case "rule" -> {
                    if (e.bool) set(e, !(Boolean) value(e));
                }
                case "inc", "dec" -> {
                    focus(null);
                    int cur = (Integer) value(e);
                    long step = hasShiftDown() ? 10 : 1;
                    long nv = cur + ("inc".equals(id.substring(0, c)) ? step : -step);
                    setInt(e, (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, nv)));
                }
                case "reset" -> {
                    set(e, e.rule.defaultValue());
                    if (e.field != null) e.field.setText(String.valueOf(e.rule.defaultValue()));
                }
                default -> {
                }
            }
            return;
        }
        switch (id) {
            case "resetall" -> {
                for (Entry x : entries) {
                    set(x, x.rule.defaultValue());
                    if (x.field != null) x.field.setText(String.valueOf(x.rule.defaultValue()));
                }
            }
            case "done" -> {
                if (connection != null) {
                    List<ServerboundSetGameRulePacket.Entry> changes = new ArrayList<>();
                    for (Entry x : entries) {
                        String now = rules.getAsString(x.rule);
                        if (now.equals(initial.get(x.id))) continue;
                        BuiltInRegistries.GAME_RULE.getResourceKey(x.rule).ifPresent(k -> changes.add(new ServerboundSetGameRulePacket.Entry(k, now)));
                    }
                    if (!changes.isEmpty()) connection.send(new ServerboundSetGameRulePacket(changes));
                } else {
                    ui.setGameRules(rules);
                }
                minecraft.gui.setScreen(parent);
            }
            case "cancel", "back", "back:crumb" -> onClose();
            default -> {
            }
        }
    }

    private static boolean hasShiftDown() {
        return com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_LSHIFT)
                || com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_RSHIFT);
    }
}
