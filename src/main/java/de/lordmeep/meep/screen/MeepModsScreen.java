package de.lordmeep.meep.screen;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;

import de.lordmeep.meep.data.ModCatalog;
import de.lordmeep.meep.ui.ModsView;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.metadata.ModEnvironment;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;

/**
 * Eigene Mod-Liste: ersetzt den Screen von Mod Menu (Shift = Original). Links Suche, Filter und Liste, rechts Details
 * mit Configure, Links, Abhängigkeiten, enthaltenen Modulen und Key binds.
 */
public class MeepModsScreen extends MeepScreen {

    private static final Set<String> SHOWN_BADGES = Set.of("library", "client", "modpack");
    private static String lastSelected, lastFilter = "mods";

    private final Screen parent;
    private final ModCatalog catalog = new ModCatalog();
    private final TextField search = new TextField("", "Search mods", 64);
    private String filter = lastFilter, selected = lastSelected, status;
    private long statusUntil;
    private double listScroll, detailScroll, detailMax;
    private boolean reveal = true;
    /** Zuletzt angezeigte Liste (für Pfeiltasten). */
    private List<String> shown = new ArrayList<>();

    /** Beim nächsten Öffnen diese Mod auswählen (z. B. „open mods sodium“ in der Konsole). */
    public static void preselect(String id) {
        lastSelected = id;
        lastFilter = "mods";
    }

    public MeepModsScreen(Screen parent) {
        super("Mods");
        this.parent = parent;
    }

    /** Eltern-Screen aus dem Screen von Mod Menu holen (Feld previousScreen). */
    public static MeepModsScreen fromModMenu(Screen modMenuScreen) {
        Screen parent = null;
        try {
            var f = modMenuScreen.getClass().getDeclaredField("previousScreen");
            f.setAccessible(true);
            parent = (Screen) f.get(modMenuScreen);
        } catch (Throwable ignored) {
        }
        return new MeepModsScreen(parent);
    }

    @Override
    protected void init() {
        super.init();
        fields.put("f:search", search);
    }

    @Override
    protected Collection<TextField> visibleFields() {
        return List.of(search);
    }

    @Override
    public void onClose() {
        lastSelected = selected;
        lastFilter = filter;
        minecraft.gui.setScreen(parent);
    }

    // ------------------------------------------------------------------ Liste

    private boolean topLevel(ModCatalog.Mod m) {
        if (m == null) return false;
        return m.parent == null;
    }

    private boolean inFilter(ModCatalog.Mod m, String f) {
        return switch (f) {
            case "libraries" -> topLevel(m) && m.library;
            case "meep" -> m.meep;
            case "updates" -> m.update;
            default -> topLevel(m) && !m.library;
        };
    }

    private boolean matches(ModCatalog.Mod m, String q) {
        if (q.isEmpty()) return true;
        if (m.name.toLowerCase(Locale.ROOT).contains(q) || m.id.toLowerCase(Locale.ROOT).contains(q)) return true;
        for (String a : m.authors) if (a.toLowerCase(Locale.ROOT).contains(q)) return true;
        return m.description.toLowerCase(Locale.ROOT).contains(q);
    }

    private List<ModCatalog.Mod> visible() {
        String q = search.text.trim().toLowerCase(Locale.ROOT);
        List<ModCatalog.Mod> out = new ArrayList<>();
        for (ModCatalog.Mod m : catalog.all()) {
            // Suche läuft über alle Mods, auch Module (z. B. einzelne Fabric-API-Teile)
            if (q.isEmpty() ? inFilter(m, filter) : matches(m, q)) out.add(m);
        }
        if (!q.isEmpty()) {
            // Namenstreffer zuerst
            out.sort((a, b) -> {
                boolean an = a.name.toLowerCase(Locale.ROOT).contains(q), bn = b.name.toLowerCase(Locale.ROOT).contains(q);
                if (an != bn) return an ? -1 : 1;
                return a.sortName().compareTo(b.sortName());
            });
        } else {
            out.sort((a, b) -> a.sortName().compareTo(b.sortName()));
        }
        return out;
    }

    private int count(String f) {
        int n = 0;
        for (ModCatalog.Mod m : catalog.all()) if (inFilter(m, f)) n++;
        return n;
    }

    private static int[] colors(String name) {
        return MeepTitleScreen.colorsFor(name);
    }

    private String authors(ModCatalog.Mod m, int max) {
        if (m.authors.isEmpty()) return "";
        if (m.authors.size() <= max) return String.join(", ", m.authors);
        return String.join(", ", m.authors.subList(0, max)) + " +" + (m.authors.size() - max);
    }

    private List<String> badges(ModCatalog.Mod m) {
        List<String> out = new ArrayList<>();
        for (String b : m.badges) if (SHOWN_BADGES.contains(b)) out.add(b.substring(0, 1).toUpperCase(Locale.ROOT) + b.substring(1));
        return out;
    }

    // ------------------------------------------------------------------ Zeichnen

    @Override
    protected String redrawKey() {
        return search.text + "|" + (status != null && System.currentTimeMillis() < statusUntil);
    }

    @Override
    protected void draw(Ui u) {
        ModsView.Model m = new ModsView.Model();
        m.search = search;
        m.query = search.text.trim();
        m.filter = filter;
        int top = (int) catalog.all().stream().filter(this::topLevel).count();
        m.count = top + " mods · " + catalog.all().size() + " total";
        m.filters.add(new ModsView.Filter("mods", "Mods", count("mods")));
        m.filters.add(new ModsView.Filter("libraries", "Libraries", count("libraries")));
        if (count("meep") > 0) m.filters.add(new ModsView.Filter("meep", "Meep", count("meep")));
        int updates = count("updates");
        if (updates > 0) m.filters.add(new ModsView.Filter("updates", "Updates", updates));

        List<ModCatalog.Mod> list = visible();
        shown = new ArrayList<>();
        for (ModCatalog.Mod mod : list) {
            shown.add(mod.id);
            ModsView.Item it = new ModsView.Item();
            it.id = mod.id;
            it.name = mod.name;
            it.version = mod.version;
            String a = authors(mod, 2);
            it.sub = mod.version + (a.isEmpty() ? "" : " · by " + a);
            if (!m.query.isEmpty() && mod.parent != null) it.sub = "in " + catalog.get(mod.parent).name + " · " + it.sub;
            it.icon = catalog.icon(mod, this::markDirty);
            int[] cs = colors(mod.name);
            it.c1 = cs[0];
            it.c2 = cs[1];
            it.badges = badges(mod);
            it.configurable = mod.configurable;
            it.update = mod.update;
            it.children = mod.children.size();
            m.items.add(it);
        }
        if (selected == null || catalog.get(selected) == null) selected = list.isEmpty() ? null : list.get(0).id;
        m.selected = selected;
        if (list.isEmpty()) m.empty = m.query.isEmpty() ? "Nothing here." : "No mod matches “" + m.query + "”.";
        m.listScroll = listScroll;
        m.revealSelected = reveal;
        reveal = false;
        m.detailScroll = detailScroll;
        if (selected != null) m.detail = detail(catalog.get(selected));
        if (status != null && System.currentTimeMillis() < statusUntil) m.status = status;

        ModsView.draw(u, m);
        listScroll = m.listScroll;
        detailMax = m.detailMax;
        detailScroll = Math.min(m.detailScroll, detailMax);
    }

    private ModsView.Detail detail(ModCatalog.Mod mod) {
        ModsView.Detail d = new ModsView.Detail();
        d.id = mod.id;
        d.name = mod.name;
        d.version = mod.version;
        d.authors = authors(mod, 6);
        d.description = mod.description;
        d.icon = catalog.icon(mod, this::markDirty);
        int[] cs = colors(mod.name);
        d.c1 = cs[0];
        d.c2 = cs[1];
        d.badges = badges(mod);
        d.configurable = mod.configurable;
        d.website = mod.website != null && mod.website.startsWith("http");
        d.issues = mod.issues != null && mod.issues.startsWith("http");
        d.source = mod.source != null && mod.source.startsWith("http");
        d.file = mod.file != null;
        d.update = mod.update;
        if (mod.update && mod.updateLink != null) d.updateText = "A newer version of " + mod.name + " is available.";
        if (mod.parent != null) d.parent = chip(catalog.get(mod.parent));
        // Fakten
        d.facts.add(new ModsView.Fact("Mod ID", mod.id, null));
        d.facts.add(new ModsView.Fact("License", mod.licenses.isEmpty() ? "Not specified" : String.join(", ", mod.licenses), null));
        d.facts.add(new ModsView.Fact("Environment", mod.environment == ModEnvironment.CLIENT ? "Client only"
                : mod.environment == ModEnvironment.SERVER ? "Server only" : "Client and server", null));
        if (mod.file != null) d.facts.add(new ModsView.Fact("File", mod.file.getFileName() + " · " + size(mod.fileSize), null));
        else if (mod.system) d.facts.add(new ModsView.Fact("File", "Built in", null));
        int keys = keyBinds(mod).size();
        if (keys > 0) d.facts.add(new ModsView.Fact("Key binds", keys + (keys == 1 ? " key bind" : " key binds"), "keys"));
        for (String r : mod.requires) {
            ModCatalog.Mod dep = catalog.get(r);
            if (dep != null) d.requires.add(chip(dep));
            else {
                ModsView.Chip c = new ModsView.Chip();
                c.id = r;
                c.label = r;
                c.link = false;
                d.requires.add(c);
            }
        }
        for (String r : mod.requiredBy) d.requiredBy.add(chip(catalog.get(r)));
        for (String r : mod.children) d.includes.add(chip(catalog.get(r)));
        d.contributors = String.join(", ", mod.contributors);
        return d;
    }

    private ModsView.Chip chip(ModCatalog.Mod m) {
        ModsView.Chip c = new ModsView.Chip();
        c.id = m.id;
        c.label = m.name;
        c.icon = catalog.icon(m, this::markDirty);
        int[] cs = colors(m.name);
        c.c1 = cs[0];
        c.c2 = cs[1];
        return c;
    }

    private static String size(long b) {
        if (b < 0) return "?";
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return Math.round(b / 1024.0) + " KB";
        return String.format(Locale.ROOT, "%.1f MB", b / 1024.0 / 1024.0);
    }

    /** Key binds der Mod: Kategorien, deren Namespace die Mod-Id ist. */
    private List<KeyMapping> keyBinds(ModCatalog.Mod mod) {
        List<KeyMapping> out = new ArrayList<>();
        if (mod.id.equals("minecraft")) return out;
        for (KeyMapping km : minecraft.options.keyMappings) if (km.getCategory().id().getNamespace().equals(mod.id)) out.add(km);
        return out;
    }

    // ------------------------------------------------------------------ Eingaben

    private void select(String id, boolean revealInList) {
        if (id == null || id.equals(selected)) return;
        selected = id;
        detailScroll = 0;
        reveal = revealInList;
        markDirty();
    }

    private void showStatus(String s) {
        status = s;
        statusUntil = System.currentTimeMillis() + 4000;
        markDirty();
    }

    @Override
    protected void onAction(String id) {
        int c = id.indexOf(':');
        String k = c > 0 ? id.substring(0, c) : id, rid = c > 0 ? id.substring(c + 1) : "";
        switch (k) {
            case "back" -> onClose();
            case "filter" -> {
                filter = rid;
                search.setText("");
                listScroll = 0;
                focus(null);
                List<ModCatalog.Mod> v = visible();
                if (!v.isEmpty() && v.stream().noneMatch(m -> m.id.equals(selected))) select(v.get(0).id, true);
                markDirty();
            }
            case "mod" -> select(rid, false);
            case "chip" -> select(rid, true);
            case "cfg" -> openConfig(rid);
            case "folder" -> openFolder(FabricLoader.getInstance().getGameDir().resolve("mods"));
            case "act" -> {
                ModCatalog.Mod m = catalog.get(selected);
                if (m == null) return;
                switch (rid) {
                    case "configure" -> openConfig(m.id);
                    case "website" -> link(m.website);
                    case "issues" -> link(m.issues);
                    case "source" -> link(m.source);
                    case "update" -> link(m.updateLink);
                    case "file" -> {
                        if (m.file != null) openFolder(m.file.getParent());
                    }
                    case "keys" -> openKeys(m);
                    default -> {
                    }
                }
            }
            default -> {
            }
        }
    }

    private void openConfig(String id) {
        lastSelected = selected;
        lastFilter = filter;
        Screen s = ModCatalog.configScreen(id, this);
        if (s != null) minecraft.gui.setScreen(s);
        else showStatus("Couldn't open the settings of " + (catalog.get(id) == null ? id : catalog.get(id).name) + ".");
    }

    private void link(String url) {
        if (url == null) return;
        try {
            ConfirmLinkScreen.confirmLinkNow(this, URI.create(url.trim()));
        } catch (Exception e) {
            showStatus("That link doesn't look valid: " + url);
        }
    }

    private void openFolder(Path dir) {
        try {
            Files.createDirectories(dir);
            Blaze3D.openPath(dir);
        } catch (Exception e) {
            showStatus("Couldn't open the folder.");
        }
    }

    private void openKeys(ModCatalog.Mod m) {
        lastSelected = selected;
        lastFilter = filter;
        List<KeyMapping> keys = keyBinds(m);
        Set<String> cats = new java.util.LinkedHashSet<>();
        for (KeyMapping km : keys) cats.add(km.getCategory().label().getString());
        if (cats.size() == 1) {
            MeepSettingsScreen.pendingKeyMode = "category";
            MeepSettingsScreen.pendingKeyCategory = de.lordmeep.meep.screen.VanillaWidgets.strip(cats.iterator().next());
        } else {
            MeepSettingsScreen.pendingKeyMode = "mods";
        }
        MeepSettingsScreen.open(this, "keys");
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int key = event.key();
        if ((key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN) && !shown.isEmpty()) {
            int i = shown.indexOf(selected);
            i = i < 0 ? 0 : Math.max(0, Math.min(shown.size() - 1, i + (key == InputConstants.KEY_DOWN ? 1 : -1)));
            select(shown.get(i), true);
            return true;
        }
        if ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) && focusedField == null && selected != null) {
            ModCatalog.Mod m = catalog.get(selected);
            if (m != null && m.configurable) openConfig(m.id);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    protected void onSubmit(TextField tf) {
        // Enter in der Suche: ersten Treffer wählen
        if (!shown.isEmpty()) select(shown.get(0), true);
        focus(null);
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        listScroll = 0;
        List<ModCatalog.Mod> v = visible();
        if (!v.isEmpty() && v.stream().noneMatch(m -> m.id.equals(selected))) select(v.get(0).id, false);
    }

    @Override
    protected boolean onFieldEscape(TextField tf) {
        if (!tf.text.isEmpty()) {
            tf.setText("");
            onFieldChanged(tf);
            return true;
        }
        focus(null);
        return true;
    }

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        if (vx < ModsView.LIST_W) {
            listScroll -= amount * 60;
        } else {
            detailScroll = Math.max(0, Math.min(detailMax, detailScroll - amount * 60));
        }
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }
}
