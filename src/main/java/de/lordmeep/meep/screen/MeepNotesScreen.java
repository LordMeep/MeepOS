package de.lordmeep.meep.screen;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;

import de.lordmeep.meep.MeepOS;
import de.lordmeep.meep.data.Notebook;
import de.lordmeep.meep.data.Shots;
import de.lordmeep.meep.data.Sketches;
import de.lordmeep.meep.ui.NotebookView;
import de.lordmeep.meep.ui.Frame;
import de.lordmeep.meep.ui.NotesView;
import de.lordmeep.meep.ui.RichText;
import de.lordmeep.meep.ui.SketchView;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

/**
 * Meep Notes: Bereiche Notes (kommt als Nächstes) und Screenshots. Screenshots mit Zeit- und Ortsstempel, sortiert nach
 * Tag, filterbar nach Ort; Einzelansicht mit Zoom, Infos, Favorit, Stempel, Umbenennen, Löschen.
 */
public class MeepNotesScreen extends MeepScreen {

    private static String pendingSection, lastFilter = "all";
    private static boolean newestFirst = true, showStamp = true;

    private final Screen parent;
    private final TextField search = new TextField("", "", 64);
    private final TextField rename = new TextField("", "", 80);
    private String section = takeSection(), filter = lastFilter, status;
    /** Screenshot wurde aus einem Chat geöffnet → Zurück führt in diesen Chat. */
    private String returnToNote;

    private static String takeSection() {
        String s = pendingSection == null ? "notes" : pendingSection;
        pendingSection = null;
        return s;
    }
    private boolean statusGood;
    private long statusUntil;
    private List<Shots.Shot> all = new ArrayList<>(), visible = new ArrayList<>();
    private long dirStamp = -1;
    private double scroll, sideScroll;
    private int ticks;

    // Einzelansicht
    private int viewIndex = -1;
    private double zoom, panX, panY;
    private boolean renaming, confirmDelete, dragging;
    private double dragVX, dragVY, dragPX, dragPY;
    private String openName;
    // Seitenleisten ziehen, Rechtsklick-Menü
    private int edgeDrag; // 0 nichts, 1 links, 2 rechts
    private NotesView.Menu menu;
    private int menuTarget = -1;
    // Mehrfachauswahl (nach Dateiname, übersteht Neuladen)
    private final java.util.LinkedHashSet<String> selected = new java.util.LinkedHashSet<>();
    private int anchor = -1;
    private boolean clickCtrl, clickShift, confirmBulk;
    // Notizen
    private static String lastChannel;
    private static final java.util.Set<String> collapsed = new java.util.HashSet<>();
    private final TextField compose = new TextField("", "Write a note…  #tags · “# ” makes a heading", 2000);
    private final TextField nsearch = new TextField("", "Search notes, tags, coords…", 64);
    private final TextField nrename = new TextField("", "", 60);
    private Notebook.Channel channel;
    private boolean nbHeading, nbAttachPos = true, nbAttachOpen, nbLoaded;
    private final List<String> nbShots = new ArrayList<>();
    private String nbConfirmDel, nbEditing, nbRenaming, nbScrollTo;
    private double nbScroll, treeScroll;
    private String nbFlashId;
    private long nbFlashAt;

    private float nbFlash() {
        if (nbFlashId == null) return 0;
        long t = System.currentTimeMillis() - nbFlashAt;
        if (t > 1600) return 0;
        // zweimal sanft pulsieren, dann ausblenden
        double k = t / 1600.0;
        return (float) ((1 - k) * (0.55 + 0.45 * Math.cos(k * Math.PI * 4)));
    }

    /**
     * Wechsel zwischen Bereichen (Notizen, Screenshots, Skizzen), Filtern, Notiz-Kanälen, Skizzen und der
     * Einzelansicht blendet weich über – wie in den Einstellungen und in Meepedia. Tippen und Scrollen nicht.
     */
    @Override
    protected String transitionKey() {
        return section + "|" + filter + "|" + (viewIndex >= 0) + "|" + (channel == null ? "" : channel.key()) + "|" + (skEdit == null ? "" : skEdit.id);
    }

    @Override
    protected boolean extraAnimating(long now) {
        boolean waiting = false;
        // Beim Ziehen über einen zugeklappten Ordner: nach kurzem Verweilen aufklappen
        if (dragActive && hoverFold != null && collapsed.contains(hoverFold)) {
            if (now - hoverSince > 550) {
                collapsed.remove(hoverFold);
                tempOpened.add(hoverFold);
                markDirty();
            } else waiting = true;
        }
        return waiting || nbFlash() > 0 || super.extraAnimating(now);
    }

    private String hoverFold;
    private long hoverSince;
    private final List<String> tempOpened = new ArrayList<>();

    private static boolean pathInside(String path, String folder) {
        return path != null && (path.equals(folder) || path.startsWith(folder + "/"));
    }

    // ---------- Platzhalter :item / :mob

    private static final java.util.Map<String, String[]> RESOLVED = new java.util.HashMap<>();
    private static final String[] NONE = new String[0];

    /** {Icon-Item, Name} für :cobblestone, :sheep, :mob:chicken, :create:cogwheel – sonst null. */
    static String[] resolveToken(String t) {
        String[] r = RESOLVED.computeIfAbsent(t.toLowerCase(Locale.ROOT), k -> {
            try {
                boolean mob = k.startsWith("mob:");
                if (!mob) {
                    net.minecraft.resources.Identifier id = k.contains(":") ? net.minecraft.resources.Identifier.tryParse(k) : net.minecraft.resources.Identifier.withDefaultNamespace(k);
                    if (id != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(id) && !id.getPath().equals("air")) {
                        var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(id);
                        return new String[]{id.toString(), itemName(item)};
                    }
                }
                String e = mob ? k.substring(4) : k;
                net.minecraft.resources.Identifier eid = e.contains(":") ? net.minecraft.resources.Identifier.tryParse(e) : net.minecraft.resources.Identifier.withDefaultNamespace(e);
                if (eid != null && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(eid)) {
                    var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(eid);
                    String icon = net.minecraft.world.item.SpawnEggItem.byId(type)
                            .map(h -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(h.value()).toString()).orElse(null);
                    return new String[]{icon, type.getDescription().getString()};
                }
            } catch (Exception ignored) {
            }
            return NONE;
        });
        return r.length == 0 ? null : r;
    }

    /** Löst Items/Mobs und Chat-Verweise ([[pfad]]) für die Darstellung auf. */
    static final RichText.Resolver RESOLVER = new RichText.Resolver() {
        @Override
        public String[] resolve(String token) {
            return resolveToken(token);
        }

        @Override
        public String[] link(String key) {
            for (Notebook.Folder f : Notebook.allFolders())
                for (Notebook.Channel c : f.channels) if (c.key().equals(key)) return new String[]{null, c.name, f.root().name};
            return null;
        }
    };

    /** Name eines Items – ohne ItemStack, denn im Hauptmenü sind die Item-Daten noch nicht geladen. */
    private static String itemName(net.minecraft.world.item.Item item) {
        return net.minecraft.network.chat.Component.translatable(item.getDescriptionId()).getString();
    }

    private static List<String[]> acAll; // {token, icon, name, sub, suche}
    private final List<String[]> acList = new ArrayList<>();
    private int acIndex, acStart = -1;
    private String acQuery = "";
    private static final java.util.regex.Pattern AC = java.util.regex.Pattern.compile("(?<![\\w:/]):([a-z0-9_.:\\-]{1,40})$");

    private static List<String[]> acAll() {
        if (acAll != null) return acAll;
        List<String[]> l = new ArrayList<>();
        java.util.Set<String> itemPaths = new java.util.HashSet<>();
        for (var id : net.minecraft.core.registries.BuiltInRegistries.ITEM.keySet()) {
            if (id.getPath().equals("air")) continue;
            String tok = id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
            itemPaths.add(id.getPath());
            String name = itemName(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(id));
            l.add(new String[]{tok, id.toString(), name, id.getNamespace().equals("minecraft") ? "item" : id.getNamespace(), (name + " " + id.getPath()).toLowerCase(Locale.ROOT)});
        }
        for (var id : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.keySet()) {
            var type = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getValue(id);
            String icon = net.minecraft.world.item.SpawnEggItem.byId(type).map(h -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(h.value()).toString()).orElse(null);
            if (icon == null) continue; // nur Mobs (mit Spawn-Ei)
            String base = id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
            String tok = itemPaths.contains(id.getPath()) ? "mob:" + base : base;
            String name = type.getDescription().getString();
            l.add(new String[]{tok, icon, name, "mob", (name + " " + id.getPath()).toLowerCase(Locale.ROOT)});
        }
        acAll = l;
        return l;
    }

    /** Feld, für das gerade Vorschläge gezeigt werden (Eingabe oder Tabellenzelle). */
    private TextField acField;

    private void updateAc() {
        int prevStart = acStart;
        acList.clear();
        acStart = -1;
        TextField tf = acField;
        if (tf == null || !tf.focused) return;
        String before = tf.text.substring(0, Math.min(tf.caret, tf.text.length()));
        java.util.regex.Matcher mm = AC.matcher(before);
        if (!mm.find()) return;
        String q = mm.group(1).toLowerCase(Locale.ROOT);
        if (q.startsWith("mob:")) q = q.substring(4);
        List<String[]> starts = new ArrayList<>(), contains = new ArrayList<>();
        for (String[] it : acAll()) {
            String tokPath = it[0].startsWith("mob:") ? it[0].substring(4) : it[0];
            if (tokPath.startsWith(q) || it[2].toLowerCase(Locale.ROOT).startsWith(q)) starts.add(it);
            else if (it[4].contains(q.replace('_', ' ')) || tokPath.contains(q)) contains.add(it);
        }
        starts.sort(java.util.Comparator.comparingInt(it -> it[0].length()));
        starts.addAll(contains);
        for (int i = 0; i < Math.min(8, starts.size()); i++) acList.add(starts.get(i));
        if (mm.start() != prevStart || !q.equals(acQuery)) acIndex = 0; // neue Eingabe → oberster Treffer
        acStart = mm.start();
        acQuery = q;
        // exakter Treffer immer zuerst
        for (int i = 0; i < acList.size(); i++) {
            String tok = acList.get(i)[0];
            if (tok.equals(q) || tok.equals("mob:" + q)) {
                acList.add(0, acList.remove(i));
                break;
            }
        }
    }

    private void applyAc(int i) {
        if (i < 0 || i >= acList.size() || acStart < 0) return;
        TextField tf = acField == null ? compose : acField;
        String tok = ":" + acList.get(i)[0] + " ";
        int caret = Math.min(tf.caret, tf.text.length());
        tf.text = tf.text.substring(0, acStart) + tok + tf.text.substring(caret);
        tf.caret = tf.anchor = acStart + tok.length();
        tf.touch();
        acList.clear();
        acStart = -1;
        markDirty();
    }

    public MeepNotesScreen(Screen parent) {
        this(parent, null);
    }

    /** openName: diesen Screenshot direkt öffnen ("last" = neuester). */
    public MeepNotesScreen(Screen parent, String openName) {
        super("Meep Notes");
        this.parent = parent;
        this.openName = openName;
        if (openName != null) section = "screenshots";
    }

    public static void openSection(String s) {
        pendingSection = s;
    }

    public static void open(String section, String shot) {
        Minecraft mc = Minecraft.getInstance();
        if (section != null) pendingSection = section;
        mc.gui.setScreen(new MeepNotesScreen(mc.gui.screen(), shot));
    }

    @Override
    protected void init() {
        super.init();
        fields.put("f:search", search);
        fields.put("f:rename", rename);
        fields.put("f:compose", compose);
        fields.put("f:nsearch", nsearch);
        fields.put("f:chrename", nrename);
        fields.put("f:dlgname", dlgName);
        fields.put("f:cell", cellTf);
        fields.put("f:skname", skName);
        fields.put("f:sktext", skText);
        fields.put("f:cpx", cpX);
        fields.put("f:cpy", cpY);
        fields.put("f:cpz", cpZ);
        compose.multiline = true;
        compose.maxLength = 4000;
        NotebookView.resolver = RESOLVER;
        reload();
        if (!nbLoaded) {
            nbLoaded = true;
            loadNotes();
        }
        if (openName != null) {
            rebuildVisible();
            if (openName.equals("last")) {
                filter = "all";
                rebuildVisible();
                if (!visible.isEmpty()) openViewer(0);
            } else {
                filter = "all";
                rebuildVisible();
                for (int i = 0; i < visible.size(); i++) if (visible.get(i).name.equals(openName)) openViewer(i);
            }
            openName = null;
        }
    }

    @Override
    protected Collection<TextField> visibleFields() {
        if (section.equals("sketches")) {
            List<TextField> l = new ArrayList<>();
            if (skEdit != null) l.add(skName);
            if (skTextAt != null) l.add(skText);
            return l;
        }
        if (section.equals("notes")) {
            List<TextField> l = new ArrayList<>();
            l.add(nsearch);
            if (channel != null) l.add(compose);
            if (nbRenaming != null) l.add(nrename);
            if (dlgOpen) l.add(dlgName);
            if (cellEntry != null) l.add(cellTf);
            return l;
        }
        return viewIndex >= 0 ? (renaming ? List.of(rename) : List.of()) : List.of(search);
    }

    @Override
    public void onClose() {
        lastFilter = filter;
        minecraft.gui.setScreen(parent);
    }

    // ------------------------------------------------------------------ Daten

    private void reload() {
        all = Shots.scan();
        try {
            dirStamp = Files.getLastModifiedTime(Shots.dir()).toMillis();
        } catch (Exception e) {
            dirStamp = 0;
        }
        rebuildVisible();
    }

    @Override
    public void tick() {
        super.tick();
        if (++ticks % 40 == 0) {
            try {
                long st = Files.getLastModifiedTime(Shots.dir()).toMillis();
                if (st != dirStamp) {
                    String keep = viewIndex >= 0 && viewIndex < visible.size() ? visible.get(viewIndex).name : null;
                    reload();
                    if (keep != null) {
                        viewIndex = -1;
                        for (int i = 0; i < visible.size(); i++) if (visible.get(i).name.equals(keep)) viewIndex = i;
                    }
                    markDirty();
                }
            } catch (Exception ignored) {
            }
        }
    }

    /** Wo bin ich gerade? {typ, name} oder null im Menü. */
    private String[] here() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        if (mc.getSingleplayerServer() != null) return new String[]{"world", mc.getSingleplayerServer().getWorldData().getLevelName()};
        var sd = mc.getCurrentServer();
        return new String[]{"server", sd == null ? "" : sd.name};
    }

    private static String placeKey(Shots.Shot s) {
        return "p:" + (s.place.isBlank() ? "?" : s.type + ":" + s.place);
    }

    private boolean inFilter(Shots.Shot s) {
        switch (filter) {
            case "all" -> {
                return true;
            }
            case "fav" -> {
                return s.favorite;
            }
            case "here" -> {
                String[] h = here();
                return h != null && h[0].equals(s.type) && h[1].equals(s.place);
            }
            default -> {
                return placeKey(s).equals(filter);
            }
        }
    }

    private boolean matches(Shots.Shot s, String q) {
        if (q.isEmpty()) return true;
        String hay = (s.name + " " + s.place + " " + s.biomeShort() + " " + s.dimShort() + " " + s.coords() + " " + Shots.dateLong(s.taken) + " "
                + Shots.time(s.taken) + " " + s.player).toLowerCase(Locale.ROOT);
        for (String part : q.toLowerCase(Locale.ROOT).split("\\s+")) if (!hay.contains(part)) return false;
        return true;
    }

    private void rebuildVisible() {
        String q = search.text.strip();
        List<Shots.Shot> out = new ArrayList<>();
        for (Shots.Shot s : all) if (inFilter(s) && matches(s, q)) out.add(s);
        if (!newestFirst) java.util.Collections.reverse(out);
        visible = out;
        java.util.Set<String> names = new java.util.HashSet<>();
        for (Shots.Shot s : out) names.add(s.name);
        selected.retainAll(names);
        if (anchor >= out.size()) anchor = -1;
    }

    private String filterLabel() {
        return switch (filter) {
            case "all" -> "All screenshots";
            case "fav" -> "Favorites";
            case "here" -> {
                String[] h = here();
                yield h == null ? "Here" : h[1];
            }
            default -> filter.equals("p:?") ? "Unknown place" : filter.substring(filter.indexOf(':', 2) + 1);
        };
    }

    // ------------------------------------------------------------------ Zeichnen

    @Override
    protected String redrawKey() {
        return sketchKey() + section + "|" + filter + "|" + search.text + "|" + viewIndex + "|" + (menu != null) + NotesView.sideOpen + NotesView.infoOpen + "|" + (System.currentTimeMillis() < statusUntil) + "|" + rename.text + renaming + confirmDelete + "|" + selected.size() + confirmBulk + "|" + notesKey();
    }

    @Override
    protected void draw(Ui u) {
        NotesView.Model m = new NotesView.Model();
        m.section = section;
        String[] h = here();
        m.inWorld = h != null;
        m.where = h == null ? "Main menu – all worlds and servers" : (h[0].equals("server") ? "You're on " : "You're in ") + h[1];
        m.notesCount = Notebook.total();
        if (section.equals("notes")) m.book = bookModel();
        if (section.equals("sketches")) m.sketch = sketchModel();
        m.sketchCount = Sketches.all().size();
        m.shotsCount = all.size();
        m.search = search;
        m.newestFirst = newestFirst;
        m.filter = filter;
        m.filterLabel = filterLabel();
        // Bibliothek + Orte
        int favs = 0, hereCount = 0;
        Map<String, int[]> places = new LinkedHashMap<>();
        Map<String, Shots.Shot> placeSample = new LinkedHashMap<>();
        for (Shots.Shot s : all) {
            if (s.favorite) favs++;
            if (h != null && h[0].equals(s.type) && h[1].equals(s.place)) hereCount++;
            places.computeIfAbsent(placeKey(s), k -> new int[1])[0]++;
            placeSample.putIfAbsent(placeKey(s), s);
        }
        m.library.add(new NotesView.Filter("all", "All", "image", all.size(), 0));
        if (h != null) m.library.add(new NotesView.Filter("here", h[0].equals("server") ? "This server" : "This world", "pin", hereCount, 0));
        m.library.add(new NotesView.Filter("fav", "Favorites", "star", favs, 0));
        List<String> keys = new ArrayList<>(places.keySet());
        keys.sort((a, b) -> places.get(b)[0] - places.get(a)[0]);
        for (String k : keys) {
            Shots.Shot s = placeSample.get(k);
            int dot = k.equals("p:?") || s.type.equals("menu") ? 0x8b949e : s.type.equals("server") ? 0xfbbf24 : 0x67e8f9;
            m.places.add(new NotesView.Filter(k, k.equals("p:?") ? "Unknown place" : s.place, null, places.get(k)[0], dot));
        }
        m.sideScroll = sideScroll;
        // Tage
        m.total = visible.size();
        LocalDate today = LocalDate.now();
        NotesView.Day day = null;
        LocalDate dayDate = null;
        for (int i = 0; i < visible.size(); i++) {
            Shots.Shot s = visible.get(i);
            LocalDate d = java.time.Instant.ofEpochMilli(s.taken).atZone(ZoneId.systemDefault()).toLocalDate();
            if (!d.equals(dayDate)) {
                day = new NotesView.Day();
                day.firstIndex = i;
                day.title = d.equals(today) ? "Today" : d.equals(today.minusDays(1)) ? "Yesterday"
                        : d.format(DateTimeFormatter.ofPattern(d.getYear() == today.getYear() ? "EEEE, d MMM" : "d MMM yyyy", Locale.ENGLISH));
                m.days.add(day);
                dayDate = d;
            }
            day.tiles.add(tile(s));
        }
        for (NotesView.Day d : m.days) d.count = d.tiles.size() + (d.tiles.size() == 1 ? " screenshot" : " screenshots");
        if (visible.isEmpty())
            m.empty = all.isEmpty() ? "No screenshots yet – press F2 in game. Time and place are saved with every new one."
                    : "Nothing matches" + (search.text.isBlank() ? "." : " “" + search.text.strip() + "”.");
        m.scroll = scroll;
        if (viewIndex >= 0 && viewIndex < visible.size()) m.viewer = viewer(visible.get(viewIndex));
        m.menu = menu;
        m.selected = selected.size();
        m.confirmBulk = confirmBulk;
        if (System.currentTimeMillis() < statusUntil) {
            m.status = status;
            m.statusGood = statusGood;
        }
        NotesView.draw(u, m);
        scroll = m.scroll;
        sideScroll = m.sideScroll;
        if (m.sketch != null) skScroll = m.sketch.scroll;
        if (m.book != null) {
            nbScroll = m.book.scroll;
            dlgScroll = m.book.dlgScroll;
            pickScroll = m.book.pickScroll;
            linkScroll = m.book.linkScroll;
            treeScroll = m.book.treeScroll;
            nbScrollTo = null;
        }
        if (m.viewer != null) {
            panX = m.viewer.panX;
            panY = m.viewer.panY;
            shownScale = m.viewer.shownScale;
        }
        maxScroll = m.maxScroll;
    }

    private double maxScroll, shownScale = 1;

    private NotesView.Tile tile(Shots.Shot s) {
        NotesView.Tile t = new NotesView.Tile();
        t.time = Shots.time(s.taken);
        t.place = s.placeOrUnknown();
        t.known = !s.place.isBlank();
        t.server = s.type.equals("server");
        t.dim = s.dimShort();
        t.coords = s.hasPos() ? s.x + " / " + (s.y == null ? "?" : s.y) + " / " + s.z : "";
        t.biome = s.biomeShort();
        t.favorite = s.favorite;
        t.thumb = Shots.thumb(s, this::markDirty);
        t.selected = selected.contains(s.name);
        t.key = s.file + "|" + s.favorite + "|" + s.place + "|" + (t.thumb == null ? 0 : System.identityHashCode(t.thumb));
        return t;
    }

    static NotesView.Stamp stampOf(Shots.Shot s) {
        NotesView.Stamp st = new NotesView.Stamp();
        st.date = Shots.dateLong(s.taken);
        st.time = Shots.time(s.taken);
        st.place = s.place;
        st.server = s.type.equals("server");
        st.dim = s.dimShort();
        st.coords = s.hasPos() ? s.x + " / " + (s.y == null ? "?" : s.y) + " / " + s.z : "";
        return st;
    }

    private NotesView.Viewer viewer(Shots.Shot s) {
        NotesView.Viewer v = new NotesView.Viewer();
        v.name = s.name;
        v.title = s.name;
        v.sub = Shots.dateLong(s.taken) + ", " + Shots.time(s.taken) + " · " + s.placeOrUnknown();
        java.awt.image.BufferedImage full = Shots.full(s, this::markDirty);
        java.awt.image.BufferedImage img = full != null ? full : Shots.thumb(s, this::markDirty);
        v.image = img;
        if (full != null) {
            v.imgW = full.getWidth();
            v.imgH = full.getHeight();
        } else if (img != null) {
            v.imgW = img.getWidth();
            v.imgH = img.getHeight();
        }
        v.zoom = zoom;
        v.panX = panX;
        v.panY = panY;
        v.favorite = s.favorite;
        v.showStamp = showStamp;
        v.renaming = renaming;
        v.rename = rename;
        v.confirmDelete = confirmDelete;
        v.stamp = stampOf(s);
        v.index = viewIndex;
        v.total = visible.size();
        v.info.add(new String[]{"Taken", Shots.dateLong(s.taken) + ", " + Shots.time(s.taken), null});
        v.info.add(new String[]{"Place", s.placeOrUnknown() + (s.place.isBlank() || s.type.equals("menu") ? "" : s.type.equals("server") ? " (server)" : " (world)"), null});
        if (!s.dimShort().isEmpty()) v.info.add(new String[]{"Dimension", cap(s.dimShort()), null});
        if (s.hasPos()) v.info.add(new String[]{"Coordinates", s.coords(), "copycoords"});
        if (!s.biomeShort().isEmpty()) v.info.add(new String[]{"Biome", cap(s.biomeShort()), null});
        if (s.yaw != null) v.info.add(new String[]{"Looking", facing(s.yaw) + (s.pitch != null && Math.round(s.pitch) != 0 ? ", " + Math.abs(Math.round(s.pitch)) + "° " + (s.pitch > 0 ? "down" : "up") : ""), null});
        String size = full != null ? full.getWidth() + " × " + full.getHeight() + " · " : "";
        v.info.add(new String[]{"Size", size + String.format(Locale.ROOT, "%.1f MB", s.size / 1024.0 / 1024.0), null});
        v.direction = direction(s);
        return v;
    }

    private static String cap(String t) {
        return t.isEmpty() ? t : t.substring(0, 1).toUpperCase(Locale.ROOT) + t.substring(1);
    }

    private static String facing(float yaw) {
        String[] d = {"south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east"};
        return d[Math.floorMod(Math.round(yaw / 45f), 8)];
    }

    /** Richtung von dir zum Aufnahmeort, wenn du am selben Ort und in derselben Dimension bist. */
    private String direction(Shots.Shot s) {
        String[] h = here();
        var p = Minecraft.getInstance().player;
        if (h == null || p == null || !s.hasPos() || !h[0].equals(s.type) || !h[1].equals(s.place)) return null;
        String myDim = MeepConsoleScreen.dimension();
        if (myDim == null || !myDim.equals(s.dimShort())) return "Taken in the " + s.dimShort();
        double dx = s.x + 0.5 - p.getX(), dz = s.z + 0.5 - p.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist < 2) return "You're standing right there";
        String[] dirs = {"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"};
        String dir = dirs[(int) Math.floorMod(Math.round(Math.toDegrees(Math.atan2(dx, -dz)) / 45.0), 8)];
        String up = "";
        if (s.y != null) {
            long dy = s.y - (long) Math.floor(p.getY());
            if (Math.abs(dy) >= 2) up = ", " + Math.abs(dy) + (dy > 0 ? " up" : " down");
        }
        return dir + ", " + Math.round(dist) + " blocks" + up;
    }

    private void flash(String s, boolean good) {
        status = s;
        statusGood = good;
        statusUntil = System.currentTimeMillis() + 2600;
        markDirty();
    }

    // ------------------------------------------------------------------ Aktionen

    private void openViewer(int i) {
        viewIndex = i;
        zoom = 0;
        panX = panY = 0;
        renaming = false;
        confirmDelete = false;
        focus(null);
        markDirty();
    }

    private Shots.Shot current() {
        return viewIndex >= 0 && viewIndex < visible.size() ? visible.get(viewIndex) : null;
    }

    @Override
    protected void onAction(String id) {
        int c = id.indexOf(':');
        String k = c > 0 ? id.substring(0, c) : id, rid = c > 0 ? id.substring(c + 1) : "";
        switch (k) {
            case "back" -> {
                if (viewIndex >= 0) {
                    closeViewer();
                    markDirty();
                } else onClose();
            }
            case "sec" -> {
                if (skEdit != null) closeSketch(false);
                section = rid;
                viewIndex = -1;
                returnToNote = null;
                markDirty();
            }
            case "filter" -> {
                filter = rid;
                viewIndex = -1;
                scroll = 0;
                rebuildVisible();
                markDirty();
            }
            case "sort" -> {
                newestFirst = !newestFirst;
                rebuildVisible();
                markDirty();
            }
            case "folder" -> openPath(Shots.dir());
            case "shot" -> {
                int i = Integer.parseInt(rid);
                if (clickCtrl || clickShift || !selected.isEmpty()) select(i);
                else openViewer(i);
            }
            case "sel" -> selAction(rid);
            case "fav" -> {
                Shots.Shot s = visible.get(Integer.parseInt(rid));
                Shots.setFavorite(s, !s.favorite);
                markDirty();
            }
            case "v" -> viewerAction(rid);
            case "nb" -> nbAction(rid);
            case "sk" -> skAction(rid);
            case "toggle" -> {
                if (rid.equals("left")) NotesView.sideOpen = !NotesView.sideOpen;
                else NotesView.infoOpen = !NotesView.infoOpen;
                de.lordmeep.meep.data.MeepConfig.save();
                markDirty();
            }
            case "menu" -> {
                NotesView.Menu was = menu;
                int target = menuTarget;
                menu = null;
                menuTarget = -1;
                if (was != null && rid.startsWith("nbm:")) nbMenu(rid.substring(4));
                else if (was != null && rid.startsWith("nbi:")) {
                    String[] p = rid.substring(4).split(":", 2);
                    de.lordmeep.meep.api.MeepCompanions.openItem(this, p[1], p[0].equals("recipe") ? "@recipe" : null);
                }
                else if (was != null && rid.startsWith("skm:")) {
                    String[] p = rid.substring(4).split(":", 2);
                    Sketches.Sketch sk = Sketches.byId(p[1]);
                    if (sk != null && p[0].equals("open")) openSketch(sk);
                    if (sk != null && p[0].equals("delete")) {
                        Sketches.trash(sk);
                        flash("Sketch moved to trash", true);
                    }
                }
                else if (was != null && rid.startsWith("nbt:")) {
                    String[] p = rid.substring(4).split(":");
                    tableOp(p[0], p[1], Integer.parseInt(p[2]), Integer.parseInt(p[3]));
                }
                else if (was != null && rid.startsWith("sel:")) selAction(rid.substring(4));
                else if (was != null && rid.startsWith("v:") && target >= 0 && target < visible.size()) {
                    if (target == viewIndex || viewIndex < 0) shotAction(rid.substring(2), visible.get(target));
                }
                markDirty();
            }
            default -> {
            }
        }
    }

    /** Strg+Klick: an/aus; Shift+Klick: alles vom zuerst angeklickten bis hierher. */
    private void select(int i) {
        if (i < 0 || i >= visible.size()) return;
        confirmBulk = false;
        if (clickShift && anchor >= 0 && anchor < visible.size()) {
            for (int k = Math.min(anchor, i); k <= Math.max(anchor, i); k++) selected.add(visible.get(k).name);
        } else {
            String n = visible.get(i).name;
            if (!selected.remove(n)) selected.add(n);
            anchor = i;
        }
        if (selected.isEmpty()) anchor = -1;
        markDirty();
    }

    private List<Shots.Shot> selectedShots() {
        List<Shots.Shot> out = new ArrayList<>();
        for (Shots.Shot s : visible) if (selected.contains(s.name)) out.add(s);
        return out;
    }

    private void selAction(String a) {
        if (!a.equals("delete")) confirmBulk = false;
        switch (a) {
            case "all" -> {
                for (Shots.Shot s : visible) selected.add(s.name);
            }
            case "clear" -> {
                selected.clear();
                anchor = -1;
            }
            case "fav" -> {
                List<Shots.Shot> list = selectedShots();
                boolean allFav = list.stream().allMatch(s -> s.favorite);
                for (Shots.Shot s : list) Shots.setFavorite(s, !allFav);
                flash(allFav ? "Removed from favorites" : "Added to favorites", true);
            }
            case "delete" -> {
                if (!confirmBulk) {
                    confirmBulk = true;
                    break;
                }
                confirmBulk = false;
                int ok = 0;
                String err = null;
                for (Shots.Shot s : selectedShots()) {
                    String e = Shots.trash(s);
                    if (e == null) ok++;
                    else err = e;
                }
                selected.clear();
                anchor = -1;
                reload();
                if (err != null) flash(err, false);
                else flash("Moved " + ok + (ok == 1 ? " screenshot" : " screenshots") + " to screenshots/.meep/trash", true);
            }
            default -> {
            }
        }
        markDirty();
    }

    /** Bildansicht schließen – kam sie aus einem Chat, geht es dorthin zurück. */
    private void closeViewer() {
        viewIndex = -1;
        if (returnToNote != null) {
            section = "notes";
            nbScrollTo = returnToNote;
            nbFlashId = returnToNote;
            nbFlashAt = System.currentTimeMillis();
            returnToNote = null;
        }
    }

    private void viewerAction(String a) {
        Shots.Shot s = current();
        if (s == null) return;
        shotAction(a, s);
    }

    private void shotAction(String a, Shots.Shot s) {
        if (!a.equals("delete")) confirmDelete = false;
        switch (a) {
            case "gallery" -> closeViewer();
            case "prev" -> step(-1);
            case "next" -> step(1);
            case "fit" -> {
                zoom = 0;
                panX = panY = 0;
            }
            case "zoomin" -> setZoom(shownScale * 1.4);
            case "zoomout" -> setZoom(shownScale / 1.4);
            case "fav" -> Shots.setFavorite(s, !s.favorite);
            case "stamp" -> showStamp = !showStamp;
            case "copycoords" -> {
                minecraft.keyboardHandler.setClipboard(s.x + " " + (s.y == null ? "~" : s.y) + " " + s.z);
                flash("Coordinates copied", true);
            }
            case "savestamped" -> saveStamped(s);
            case "open" -> openPath(s.file);
            case "folder" -> openPath(s.file.getParent());
            case "copy" -> copyImage(s, false);
            case "copystamped" -> copyImage(s, true);
            case "view" -> {
                int i = visible.indexOf(s);
                if (i >= 0) openViewer(i);
            }
            case "rename" -> {
                if (viewIndex < 0 || current() != s) {
                    int i = visible.indexOf(s);
                    if (i >= 0) openViewer(i);
                }
                if (renaming) commitRename();
                else {
                    renaming = true;
                    rename.setText(s.name.substring(0, s.name.length() - 4));
                    focus(rename);
                }
            }
            case "delete" -> {
                if (!confirmDelete && viewIndex >= 0) confirmDelete = true;
                else {
                    String err = Shots.trash(s);
                    confirmDelete = false;
                    if (err != null) flash(err, false);
                    else {
                        flash("Moved to screenshots/.meep/trash", true);
                        int keep = viewIndex;
                        reload();
                        if (keep < 0 || visible.isEmpty()) viewIndex = -1;
                        else openViewer(Math.min(keep, visible.size() - 1));
                    }
                }
            }
            default -> {
            }
        }
        markDirty();
    }

    private void step(int d) {
        int n = viewIndex + d;
        if (n >= 0 && n < visible.size()) openViewer(n);
    }

    private void setZoom(double z) {
        zoom = Math.max(0.05, Math.min(8, z));
        markDirty();
    }

    private void commitRename() {
        Shots.Shot s = current();
        if (s == null) return;
        String err = Shots.rename(s, rename.text);
        if (err != null) {
            flash(err, false);
            return;
        }
        renaming = false;
        focus(null);
        String name = s.name;
        reload();
        for (int i = 0; i < visible.size(); i++) if (visible.get(i).name.equals(name)) viewIndex = i;
        flash("Renamed", true);
    }

    private static void drawStamp(java.awt.Graphics2D g, int[] size, NotesView.Stamp st) {
        Ui u = new Ui(g, new Frame());
        double sc = size[1] / 720.0 * 1.5;
        NotesView.stamp(u, st, 28 * sc / 1.5, size[1] - 28 * sc / 1.5, sc);
    }

    private void copyImage(Shots.Shot s, boolean stamped) {
        flash(stamped ? "Copying with stamp…" : "Copying…", true);
        NotesView.Stamp st = stampOf(s);
        Thread t = new Thread(() -> {
            String err;
            try {
                Path p = stamped ? Shots.stampedTemp(s, (g, size) -> drawStamp(g, size, st)) : s.file;
                err = de.lordmeep.meep.data.ImageClipboard.copy(p);
            } catch (Exception e) {
                err = e.getMessage();
            }
            String e2 = err;
            Minecraft.getInstance().execute(() -> flash(e2 == null ? (stamped ? "Image with stamp copied" : "Image copied") : e2, e2 == null));
        }, "Meep copy image");
        t.setDaemon(true);
        t.start();
    }

    private void saveStamped(Shots.Shot s) {
        flash("Saving a copy with stamp…", true);
        NotesView.Stamp st = stampOf(s);
        Thread t = new Thread(() -> {
            try {
                Path p = Shots.saveStamped(s, (g, size) -> drawStamp(g, size, st));
                Minecraft.getInstance().execute(() -> {
                    reload();
                    flash("Saved " + p.getFileName(), true);
                });
            } catch (Exception e) {
                Minecraft.getInstance().execute(() -> flash("Couldn't save: " + e.getMessage(), false));
            }
        }, "Meep stamp");
        t.setDaemon(true);
        t.start();
    }

    private void openPath(Path p) {
        try {
            Blaze3D.openPath(p);
        } catch (Exception e) {
            flash("Couldn't open it", false);
        }
    }

    // ------------------------------------------------------------------ Notizen

    /** Aktueller Ort für Notizen: {art, bereich, name} oder null im Menü. */
    private String[] noteHere() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        if (mc.getSingleplayerServer() != null) {
            String n = mc.getSingleplayerServer().getWorldData().getLevelName();
            return new String[]{"world", "world:" + n, n};
        }
        var sd = mc.getCurrentServer();
        String ip = sd == null ? "" : sd.ip.toLowerCase(Locale.ROOT);
        return new String[]{"server", "server:" + ip, sd == null || sd.name.isBlank() ? ip : sd.name};
    }

    private void loadNotes() {
        Notebook.load();
        boolean hasGlobal = false;
        for (Notebook.Folder f : Notebook.folders()) hasGlobal |= f.global();
        if (!hasGlobal) Notebook.newChannel(Notebook.newGlobalFolder("Global"), "General");
        String[] h = noteHere();
        Notebook.Folder hereFolder = null;
        if (h != null) {
            hereFolder = Notebook.folderFor(h[0], h[1], h[2]);
            if (hereFolder.channels.isEmpty()) Notebook.newChannel(hereFolder, "General");
        }
        channel = find(lastChannel);
        if (channel == null && hereFolder != null) channel = hereFolder.channels.get(0);
        if (channel == null) for (Notebook.Folder f : Notebook.allFolders()) if (!f.channels.isEmpty()) {
            channel = f.channels.get(0);
            break;
        }
        loadTargets();
    }

    private Notebook.Channel find(String key) {
        if (key == null) return null;
        for (Notebook.Folder f : Notebook.allFolders()) for (Notebook.Channel c : f.channels) if (c.key().equals(key)) return c;
        return null;
    }

    private Notebook.Folder folderByDir(String key) {
        for (Notebook.Folder f : Notebook.allFolders()) if (f.key().equals(key)) return f;
        return null;
    }

    private Object[] findEntry(String id) {
        for (Notebook.Folder f : Notebook.allFolders())
            for (Notebook.Channel c : f.channels)
                for (Notebook.Entry e : c.entries) if (e.id.equals(id)) return new Object[]{c, e};
        return null;
    }

    private void selectChannel(Notebook.Channel c) {
        channel = c;
        lastChannel = c == null ? null : c.key();
        nbScroll = 0;
        nbConfirmDel = null;
        nbEditing = null;
        if (c != null) for (Notebook.Folder f = c.folder; f != null; f = f.parent) collapsed.remove(f.key());
        markDirty();
    }

    private String notesKey() {
        if (!section.equals("notes")) return "";
        float fl = nbFlash();
        if (fl > 0) return "flash" + Math.round(fl * 60) + System.nanoTime(); // während des Aufleuchtens jedes Bild neu
        int n = 0;
        for (Notebook.Folder f : Notebook.allFolders()) n += f.channels.size() * 31 + f.name.hashCode();
        return (channel == null ? "-" : channel.key() + channel.entries.size() + channel.name) + "|" + n + nbHeading + nbAttachPos + nbAttachOpen + nbShots + "|" + msgSel + dragActive + dropId + dropZone + (dragActive ? Math.round(dragX) + "," + Math.round(dragY) : "") + "|" + pickOpen + pickSel + pickScroll + "|" + acList.size() + acIndex + compose.caret + "|" + linkOpen + linkScroll + "|" + (tResize == null ? "" : tResize[0] + "" + tResize[2] + System.identityHashCode(tableEntry((String) tResize[0]) == null ? null : tableEntry((String) tResize[0]).colW) + (tableEntry((String) tResize[0]) == null ? "" : String.valueOf(tableEntry((String) tResize[0]).colW) + tableEntry((String) tResize[0]).rowH)) + "|" + coordOpen + coordDim + coordError + cpX.text + cpY.text + cpZ.text + "|" + tablePick + cellEntry + cellR + cellC + cellTf.text + cellTf.caret + cellTf.anchor + (cellTf.focused && cellTf.caretVisible(System.currentTimeMillis()))
                + nbConfirmDel + nbEditing + nbRenaming + "|" + compose.text + compose.focused + compose.caret + compose.anchor
                + (compose.focused && compose.caretVisible(System.currentTimeMillis())) + "|" + nsearch.text + nsearch.focused + nsearch.caret
                + (nsearch.focused && nsearch.caretVisible(System.currentTimeMillis())) + nrename.text + nrename.caret + (nrename.focused && nrename.caretVisible(System.currentTimeMillis()))
                + collapsed.hashCode() + "|" + dlgOpen + dlgLocal + dlgTarget + dlgScroll + dlgName.text + dlgName.caret + (dlgName.focused && dlgName.caretVisible(System.currentTimeMillis())) + targets.size();
    }

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm"), DMY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);

    private static String when(long t) {
        var dt = java.time.Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault());
        LocalDate d = dt.toLocalDate(), today = LocalDate.now();
        if (d.equals(today)) return "Today " + de.lordmeep.meep.ui.Fmt.time(dt);
        if (d.equals(today.minusDays(1))) return "Yesterday " + de.lordmeep.meep.ui.Fmt.time(dt);
        return dt.format(DMY) + ", " + de.lordmeep.meep.ui.Fmt.time(dt);
    }

    private static String dimName(String dim) {
        if (dim == null) return null;
        return switch (dim) {
            case "minecraft:overworld", "overworld" -> "Overworld";
            case "minecraft:the_nether", "the_nether", "nether" -> "Nether";
            case "minecraft:the_end", "the_end", "end" -> "The End";
            default -> dim.contains(":") ? dim.substring(dim.indexOf(':') + 1) : dim;
        };
    }

    private static String posText(Notebook.Entry e) {
        return e.x + " · " + e.y + " · " + e.z;
    }

    /** Dimension · Entfernung (nur wenn man am selben Ort und in derselben Dimension ist). */
    private String posSub(Notebook.Entry e, Notebook.Folder f) {
        String base = posSub0(e, f);
        StringBuilder sb = new StringBuilder(base == null ? "" : base);
        if (e.biome != null && !e.biome.isEmpty()) {
            String b = e.biome.replace('_', ' ');
            b = Character.toUpperCase(b.charAt(0)) + b.substring(1);
            if (sb.length() > 0) sb.append(" · ");
            sb.append(b);
        }
        if (e.day != null) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("Day ").append(e.day);
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    private String posSub0(Notebook.Entry e, Notebook.Folder f) {
        String d = dimName(e.dim);
        Minecraft mc = Minecraft.getInstance();
        String[] h = noteHere();
        if (mc.player != null && h != null && f.scope.equals(h[1]) && e.dim != null && e.dim.equals(mc.level.dimension().identifier().toString())) {
            double dx = e.x - mc.player.getX(), dz = e.z - mc.player.getZ();
            double dist = Math.sqrt(dx * dx + dz * dz);
            String ds = dist >= 1000 ? String.format(Locale.ROOT, "%.1f km", dist / 1000) : Math.round(dist) + " m";
            return (d == null ? "" : d + " · ") + ds;
        }
        return d;
    }

    private Shots.Shot shotByName(String name) {
        for (Shots.Shot s : all) if (s.name.equals(name)) return s;
        return null;
    }

    private NotebookView.Model bookModel() {
        NotebookView.Model m = new NotebookView.Model();
        m.compose = compose;
        m.search = nsearch;
        m.rename = nrename;
        m.heading = nbHeading;
        m.attachOpen = nbAttachOpen;
        {
            List<String> parts = new ArrayList<>();
            if (!nbShots.isEmpty()) parts.add(nbShots.size() == 1 ? "Screenshot" : nbShots.size() + " screenshots");
            if (!nbSketches.isEmpty()) parts.add(nbSketches.size() == 1 ? "Sketch" : nbSketches.size() + " sketches");
            m.attachShot = parts.isEmpty() ? null : String.join(" + ", parts);
        }
        m.trash = Notebook.trashCount();
        m.treeScroll = treeScroll;
        Minecraft mc = Minecraft.getInstance();
        String[] h = noteHere();
        m.inWorld = h != null && mc.player != null;
        if (m.inWorld) {
            m.posText = mc.player.getBlockX() + " · " + mc.player.getBlockY() + " · " + mc.player.getBlockZ();
            m.hereLabel = m.posText + " · " + dimName(mc.level.dimension().identifier().toString());
            m.attachPos = nbAttachPos;
        }
        // Baum: aktueller Ort ganz oben (wechselt automatisch), dann globale Ordner, dann der Rest
        List<Notebook.Folder> order = new ArrayList<>();
        for (Notebook.Folder f : Notebook.folders()) if (!f.global() && h != null && f.scope.equals(h[1])) order.add(f);
        int pinnedTop = order.size();
        for (Notebook.Folder f : Notebook.folders()) if (f.global()) order.add(f);
        List<Notebook.Folder> rest = new ArrayList<>();
        for (Notebook.Folder f : Notebook.folders()) if (!order.contains(f)) rest.add(f);
        rest.sort((a, b) -> Long.compare(b.modified, a.modified));
        order.addAll(rest);
        for (int i = 0; i < order.size(); i++) {
            int before = m.tree.size();
            addTree(m, order.get(i), 0, h);
            if (i == pinnedTop - 1) m.tree.get(m.tree.size() - 1).divider = true; // Trennlinie unter dem angepinnten Ort
            if (i < pinnedTop) m.tree.get(before).pinnedTop = true;
        }
        // Verlauf
        if (channel != null) {
            m.hasChannel = true;
            Notebook.Folder f = channel.folder;
            m.title = channel.name;
            m.crumb = f.name + " › " + channel.name;
            if (!f.global()) {
                m.scopeChip = f.name + " only";
                m.scopeColor = f.kind.equals("world") ? 0x22d3ee : 0xf59e0b;
            } else {
                m.scopeChip = "Global";
                m.scopeColor = 0xa855f7;
            }
            String me = mc.getUser().getName();
            Map<String, int[]> chapterCount = new LinkedHashMap<>();
            String curChapter = null;
            for (Notebook.Entry e : channel.entries) {
                NotebookView.Msg g = new NotebookView.Msg();
                g.id = e.id;
                g.heading = e.heading;
                g.author = e.author == null ? me : e.author;
                g.time = when(e.time);
                g.body = e.heading ? e.text : e.body();
                g.tags = e.heading ? List.of() : e.tags();
                g.pinned = e.pinned;
                g.confirmDelete = e.id.equals(nbConfirmDel);
                g.table = e.table;
                g.colW = e.colW;
                g.rowH = e.rowH;
                if (e.id.equals(cellEntry)) {
                    g.editR = cellR;
                    g.editC = cellC;
                    g.cellTf = cellTf;
                }
                if (e.hasPos()) {
                    g.pos = posText(e);
                    g.posSub = posSub(e, f);
                }
                if (e.sketch != null && e.shot == null) {
                    g.sketch = e.sketch;
                    Sketches.Sketch k = Sketches.byId(e.sketch);
                    if (k != null) g.thumb = Sketches.thumb(k);
                }
                if (e.shot != null) {
                    g.shot = e.shot;
                    Shots.Shot s = shotByName(e.shot);
                    if (s != null) g.thumb = Shots.thumb(s, this::markDirty);
                }
                m.msgs.add(g);
                if (e.heading) {
                    curChapter = e.id;
                    m.chapters.add(new String[]{e.id, e.text, "0"});
                    chapterCount.put(e.id, new int[1]);
                } else if (curChapter != null) chapterCount.get(curChapter)[0]++;
            }
            for (String[] ch : m.chapters) ch[2] = Integer.toString(chapterCount.get(ch[0])[0]);
        }
        // Pins: immer der aktuelle Ort (Welt/Server) – sonst der lokale Ordner des offenen Chats – plus alle globalen
        Notebook.Folder pinRoot = null;
        if (h != null) for (Notebook.Folder f : Notebook.folders()) if (!f.global() && f.scope.equals(h[1])) pinRoot = f;
        if (pinRoot == null && channel != null && !channel.folder.root().global()) pinRoot = channel.folder.root();
        if (pinRoot != null) {
            List<Notebook.Folder> sub = new ArrayList<>();
            collectFolders(pinRoot, sub);
            for (Notebook.Folder x : sub) for (Notebook.Channel c : x.channels) for (Notebook.Entry e : c.entries) if (e.pinned) m.pinsHere.add(pin(e, c));
            m.pinsHereLabel = "PINNED · " + pinRoot.name.toUpperCase(Locale.ROOT);
            m.pinsHereOpen = !collapsed.contains("pins:here");
        }
        for (Notebook.Folder f : Notebook.folders())
            if (f.global()) {
                List<Notebook.Folder> sub = new ArrayList<>();
                collectFolders(f, sub);
                for (Notebook.Folder x : sub) for (Notebook.Channel c : x.channels) for (Notebook.Entry e : c.entries) if (e.pinned) m.pinsGlobal.add(pin(e, c));
            }
        // Suche mit Filtern (has:image, before:…, near:… – siehe searchFilters)
        String q = nsearch.text.strip();
        for (String[] f : FILTERS) m.filters.add(new String[]{f[0], f[1], hasFilter(f[0]) ? "1" : "0"});
        if (!q.isEmpty()) {
            Search sq = new Search(q);
            for (Notebook.Folder f : Notebook.allFolders())
                for (Notebook.Channel c : f.channels)
                    for (Notebook.Entry e : c.entries) {
                        if (!sq.matches(e, c, f)) continue;
                        NotebookView.Result r = new NotebookView.Result();
                        r.id = e.id;
                        r.where = f.name + " › " + c.name + " · " + when(e.time);
                        r.body = e.text.isBlank() ? (e.shot != null ? "Screenshot" : e.table != null ? "Table" : "") : RichText.plain(e.text, RESOLVER);
                        if (e.table != null) r.body = (r.body.isEmpty() ? "" : r.body + " · ") + "Table " + e.table.size() + "×" + (e.table.isEmpty() ? 0 : e.table.get(0).size());
                        r.pos = e.hasPos() ? posText(e) + (e.dim != null ? " · " + dimName(e.dim) : "") : null;
                        m.results.add(r);
                    }
        }
        m.pinsGlobalOpen = !collapsed.contains("pins:global");
        for (NotebookView.Msg g : m.msgs) g.selected = msgSel.contains(g.id);
        for (String[] it : acList) m.acItems.add(new String[]{it[1], it[2], it[0].startsWith("mob:") || it[3].equals("mob") ? "Mob · :" + it[0] : ":" + it[0]});
        m.acIndex = acIndex;
        m.acInCell = acField == cellTf;
        m.underKey = (channel == null ? "-" : channel.key() + channel.entries.size()) + "|" + nbScroll + "|" + compose.text + "|" + nsearch.text + "|" + msgSel + "|" + collapsed.hashCode() + "|" + treeScroll + "|" + nbShots;
        if (dragActive) {
            m.dragging = true;
            m.dragX = dragX;
            m.dragY = dragY;
            m.dropId = dropId;
            m.dropZone = dropZone;
            m.dragLabel = dragLabel();
            m.dragIcon = pressId.startsWith("msg:") ? "message" : pressId.startsWith("nb:folder:") ? "folder" : "message";
        }
        m.tablePick = tablePick;
        m.coordOpen = coordOpen;
        m.coordX = cpX;
        m.coordY = cpY;
        m.coordZ = cpZ;
        m.coordDim = coordDim;
        m.coordError = coordError;
        if (cellEntry != null && !cellTf.focused) stopCell(); // Klick woandershin übernimmt die Zelle
        if (linkOpen) {
            m.linkOpen = true;
            m.linkScroll = linkScroll;
            for (Object o : linkFlat()) {
                if (o instanceof Notebook.Folder f)
                    m.linkItems.add(new String[]{f.name, Integer.toString(f.depth()), "1", f.global() ? "c4b5fd" : f.kind.equals("world") ? "67e8f9" : "fcd34d"});
                else if (o instanceof Notebook.Channel c)
                    m.linkItems.add(new String[]{c.name, Integer.toString(c.folder.depth() + 1), "0", "ffffff"});
            }
        }
        if (pickOpen && pickSketch) {
            List<Sketches.Sketch> ks = Sketches.all();
            m.pickOpen = true;
            m.pickSketch = true;
            m.pickScroll = pickScroll;
            m.pickCount = ks.size();
            List<String> selList = new ArrayList<>(pickSel);
            for (Sketches.Sketch k : ks) {
                m.pickSel.add(selList.indexOf(k.id));
                m.pickLabel.add(k.name);
                m.pickNames.add(k.id + "@" + k.version);
                m.pickSub.add(Shots.dateLong(k.modified) + " · " + Shots.time(k.modified));
            }
            m.pickThumb = i -> i >= 0 && i < ks.size() ? Sketches.thumb(ks.get(i)) : null;
        } else if (pickOpen) {
            List<Shots.Shot> sorted = pickList();
            m.pickOpen = true;
            m.pickScroll = pickScroll;
            m.pickCount = sorted.size();
            for (Shots.Shot sh : sorted) {
                int k = new ArrayList<>(pickSel).indexOf(sh.name);
                m.pickSel.add(k);
                m.pickLabel.add(sh.place == null || sh.place.isEmpty() ? Shots.dateLong(sh.taken) : sh.place);
                m.pickNames.add(sh.name);
                m.pickSub.add(Shots.dateLong(sh.taken) + " · " + Shots.time(sh.taken));
            }
            m.pickThumb = i -> i >= 0 && i < sorted.size() ? Shots.thumb(sorted.get(i), this::markDirty) : null;
        }
        m.scroll = nbScroll;
        m.scrollTo = nbScrollTo;
        m.flashId = nbFlashId;
        m.flash = nbFlash();
        // Dialog „Neuer Ordner“
        if (dlgOpen) {
            m.dialog = true;
            m.dlgName = dlgName;
            m.dlgLocal = dlgLocal;
            m.dlgParent = dlgParent == null ? null : dlgParent.name;
            m.dlgScroll = dlgScroll;
            for (int i = 0; i < targets.size(); i++) {
                String[] t = targets.get(i);
                m.dlgTargets.add(new String[]{"nb:dlg:t:" + i, t[2], t[3], t[0].equals("world") ? "67e8f9" : "fcd34d", t[1].equals(dlgTarget) ? "1" : ""});
            }
        }
        return m;
    }

    private void addTree(NotebookView.Model m, Notebook.Folder f, int depth, String[] h) {
        NotebookView.Node fn = new NotebookView.Node();
        fn.id = "nb:folder:" + f.key();
        fn.folder = true;
        fn.label = f.name;
        fn.depth = depth;
        fn.open = !collapsed.contains(f.key());
        fn.color = f.global() ? 0xc4b5fd : f.kind.equals("world") ? 0x67e8f9 : 0xfcd34d;
        fn.badge = depth > 0 || f.global() ? null : f.kind.equals("world") ? "WORLD" : "SERVER";
        fn.here = depth == 0 && h != null && f.scope.equals(h[1]);
        fn.renaming = fn.id.substring(3).equals(nbRenaming);
        m.tree.add(fn);
        if (!fn.open) return;
        for (Notebook.Folder c : f.children) addTree(m, c, depth + 1, h);
        for (Notebook.Channel c : f.channels) {
            NotebookView.Node cn = new NotebookView.Node();
            cn.id = "nb:ch:" + c.key();
            cn.label = c.name;
            cn.depth = depth + 1;
            cn.count = c.entries.isEmpty() ? null : Integer.toString(c.entries.size());
            cn.selected = c == channel;
            cn.renaming = cn.id.substring(3).equals(nbRenaming);
            m.tree.add(cn);
        }
    }

    private static void collectFolders(Notebook.Folder f, List<Notebook.Folder> out) {
        out.add(f);
        for (Notebook.Folder c : f.children) collectFolders(c, out);
    }

    // ---------- Dialog „Neuer Ordner“: global oder lokal (aktueller Ort, alle Welten, alle Server)

    private final TextField dlgName = new TextField("", "Folder name", 40);
    private boolean dlgOpen, dlgLocal;
    private String dlgTarget;
    private Notebook.Folder dlgParent; // gesetzt = Unterordner anlegen
    private double dlgScroll;
    /** {art, bereich, name, zusatz} */
    private final List<String[]> targets = new ArrayList<>();

    private void loadTargets() {
        targets.clear();
        String[] h = noteHere();
        if (h != null) targets.add(new String[]{h[0], h[1], h[2], h[0].equals("world") ? "Current world" : "Current server"});
        java.util.Set<String> seen = new java.util.HashSet<>();
        if (h != null) seen.add(h[1]);
        for (Notebook.Folder f : Notebook.folders())
            if (!f.global() && seen.add(f.scope)) targets.add(new String[]{f.kind, f.scope, f.name, f.kind.equals("world") ? "World · has notes" : "Server · has notes"});
        try {
            net.minecraft.client.multiplayer.ServerList list = new net.minecraft.client.multiplayer.ServerList(minecraft);
            list.load();
            for (int i = 0; i < list.size(); i++) {
                var sd = list.get(i);
                String scope = "server:" + sd.ip.toLowerCase(Locale.ROOT);
                if (seen.add(scope)) targets.add(new String[]{"server", scope, sd.name.isBlank() ? sd.ip : sd.name, "Server · " + sd.ip});
            }
        } catch (Exception ignored) {
        }
        try {
            var source = minecraft.getLevelSource();
            source.loadLevelSummaries(source.findLevelCandidates()).whenCompleteAsync((list, err) -> {
                if (list == null) return;
                for (var sum : list) {
                    String scope = "world:" + sum.getLevelName();
                    if (seen.add(scope)) targets.add(new String[]{"world", scope, sum.getLevelName(), "World · " + sum.getLevelId()});
                }
                markDirty();
            }, minecraft);
        } catch (Exception ignored) {
        }
    }

    private void openFolderDialog(Notebook.Folder parent) {
        dlgOpen = true;
        dlgParent = parent;
        dlgLocal = parent == null && noteHere() != null;
        dlgTarget = targets.isEmpty() ? null : targets.get(0)[1];
        dlgScroll = 0;
        dlgName.setText("");
        focus(dlgName);
        markDirty();
    }

    private void createFromDialog() {
        String name = dlgName.text.strip();
        if (name.isEmpty()) name = "New folder";
        Notebook.Folder f;
        if (dlgParent != null) f = Notebook.newSubfolder(dlgParent, name);
        else if (!dlgLocal) f = Notebook.newGlobalFolder(name);
        else {
            String[] t = null;
            for (String[] x : targets) if (x[1].equals(dlgTarget)) t = x;
            if (t == null) {
                flash("Pick a world or server", false);
                return;
            }
            Notebook.Folder root = Notebook.folderFor(t[0], t[1], t[2]);
            f = Notebook.newSubfolder(root, name);
        }
        Notebook.Channel ch = Notebook.newChannel(f, "General");
        dlgOpen = false;
        focus(null);
        selectChannel(ch);
        flash("Folder “" + f.name + "” created", true);
    }

    private static NotebookView.Pin pin(Notebook.Entry e, Notebook.Channel c) {
        NotebookView.Pin p = new NotebookView.Pin();
        StringBuilder path = new StringBuilder(c.name);
        for (Notebook.Folder f = c.folder; f != null; f = f.parent) path.insert(0, f.name + " / ");
        p.where = path.toString();
        p.id = e.id;
        p.body = e.text.isBlank() ? "Screenshot" : RichText.plain(e.body().isBlank() ? e.text : e.body(), RESOLVER);
        p.pos = e.hasPos() ? posText(e) : null;
        return p;
    }

    private void sendNote() {
        if (channel == null) return;
        String text = compose.text.strip();
        if (text.isEmpty() && nbShots.isEmpty() && nbSketches.isEmpty()) {
            focus(null);
            return;
        }
        if (nbEditing != null) {
            for (Notebook.Entry e : channel.entries) if (e.id.equals(nbEditing)) e.text = text;
            Notebook.save(channel);
            nbEditing = null;
            compose.setText("");
            flash("Note updated", true);
            return;
        }
        boolean heading = nbHeading || text.startsWith("# ");
        if (text.startsWith("# ")) text = text.substring(2).strip();
        Notebook.Entry e = Notebook.add(channel, text, heading);
        e.author = Minecraft.getInstance().getUser().getName();
        Minecraft mc = Minecraft.getInstance();
        if (!heading && nbAttachPos && mc.player != null && mc.level != null) {
            e.x = mc.player.getBlockX();
            e.y = mc.player.getBlockY();
            e.z = mc.player.getBlockZ();
            e.dim = mc.level.dimension().identifier().toString();
            try {
                e.biome = mc.level.getBiome(mc.player.blockPosition()).unwrapKey().map(k -> k.identifier().getPath()).orElse(null);
                e.day = mc.level.getOverworldClockTime() / 24000L;
            } catch (Exception ignored) {
            }
        }
        if (!heading) {
            // Anhänge: der erste kommt an diese Nachricht, jeder weitere als eigene Nachricht direkt dahinter
            List<String[]> att = new ArrayList<>();
            for (String sh : nbShots) att.add(new String[]{"shot", sh});
            for (String sk : nbSketches) att.add(new String[]{"sketch", sk});
            for (int i = 0; i < att.size(); i++) {
                Notebook.Entry x = e;
                if (i > 0) {
                    x = Notebook.add(channel, "", false);
                    x.author = e.author;
                    x.time = e.time + i;
                }
                if (att.get(i)[0].equals("shot")) x.shot = att.get(i)[1];
                else x.sketch = att.get(i)[1];
            }
        }
        Notebook.save(channel);
        compose.setText("");
        nbHeading = false;
        nbShots.clear();
        nbSketches.clear();
        nbScroll = 0;
        markDirty();
    }

    // ---------- Koordinaten mitten im Text: [pos x y z dimension]

    private void openCoords() {
        coordOpen = true;
        coordError = null;
        coordCaret = Math.min(compose.caret, compose.text.length());
        tablePick = false;
        focus(cpX);
        markDirty();
    }

    private void closeCoords() {
        coordOpen = false;
        coordError = null;
        focus(compose);
        markDirty();
    }

    private void coordAction(String r) {
        Minecraft mc = Minecraft.getInstance();
        if (r.startsWith("dim:")) {
            coordDim = r.substring(4);
        } else switch (r) {
            case "here" -> {
                if (mc.player != null && mc.level != null) {
                    cpX.setText(String.valueOf(mc.player.getBlockX()));
                    cpY.setText(String.valueOf(mc.player.getBlockY()));
                    cpZ.setText(String.valueOf(mc.player.getBlockZ()));
                    String d = mc.level.dimension().identifier().toString();
                    coordDim = d.endsWith("the_nether") ? "nether" : d.endsWith("the_end") ? "end" : "overworld";
                    coordError = null;
                }
            }
            case "cancel" -> closeCoords();
            case "insert" -> {
                Integer x = num(cpX.text, 30_000_000), y = num(cpY.text, 4096), z = num(cpZ.text, 30_000_000);
                if (x == null || z == null || (y == null && !cpY.text.isBlank())) {
                    coordError = "Use whole numbers, like 120 64 -300";
                    markDirty();
                    return;
                }
                if (y == null) y = 64;
                String ins = "[pos " + x + " " + y + " " + z + " " + coordDim + "] ";
                int caret = Math.min(coordCaret, compose.text.length());
                String before = compose.text.substring(0, caret);
                if (!before.isEmpty() && !before.endsWith(" ") && !before.endsWith("\n")) ins = " " + ins;
                compose.text = before + ins + compose.text.substring(caret);
                compose.caret = compose.anchor = caret + ins.length();
                cpX.setText("");
                cpY.setText("");
                cpZ.setText("");
                closeCoords();
            }
            default -> {
            }
        }
        markDirty();
    }

    private static Integer num(String s, int limit) {
        try {
            int v = Integer.parseInt(s.strip().replace("~", ""));
            return Math.abs(v) <= limit ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private void nbAction(String a) {
        if (!a.startsWith("del:")) nbConfirmDel = null;
        if (!a.equals("attach") && !a.startsWith("att:")) nbAttachOpen = false;
        if (coordOpen && !a.startsWith("cp:") && !a.startsWith("att:")) {
            coordOpen = false;
            coordError = null;
        }
        int c = a.indexOf(':');
        String k = c > 0 ? a.substring(0, c) : a, r = c > 0 ? a.substring(c + 1) : "";
        Minecraft mc = Minecraft.getInstance();
        switch (k) {
            case "item" -> de.lordmeep.meep.api.MeepCompanions.openItem(this, r, null); // Klick auf ein Item: seine Meepedia-Seite
            case "folder" -> {
                if (!collapsed.remove(r)) collapsed.add(r);
            }
            case "ch" -> {
                selectChannel(find(r));
                nsearch.setText("");
            }
            case "newchat" -> {
                Notebook.Folder f = channel != null ? channel.folder : null;
                if (f == null && !Notebook.folders().isEmpty()) f = Notebook.folders().get(0);
                if (f == null) f = Notebook.newGlobalFolder("Global");
                newChat(f);
            }
            case "newfolder" -> openFolderDialog(null);
            case "dlg" -> {
                switch (r) {
                    case "global" -> dlgLocal = false;
                    case "local" -> dlgLocal = true;
                    case "create" -> createFromDialog();
                    case "cancel", "backdrop" -> {
                        dlgOpen = false;
                        focus(null);
                    }
                    default -> {
                        if (r.startsWith("t:")) {
                            int i = Integer.parseInt(r.substring(2));
                            if (i >= 0 && i < targets.size()) dlgTarget = targets.get(i)[1];
                        }
                    }
                }
            }
            case "trash" -> {
                try {
                    Path t = Notebook.root().resolve(".trash");
                    Files.createDirectories(t);
                    openPath(t);
                } catch (Exception ignored) {
                }
            }
            case "openfolder" -> {
                try {
                    Files.createDirectories(Notebook.root());
                    openPath(Notebook.root());
                } catch (Exception ignored) {
                }
            }
            case "attach" -> {
                nbAttachOpen = !nbAttachOpen && !tablePick;
                tablePick = false;
            }
            case "att" -> {
                nbAttachOpen = false;
                switch (r) {
                    case "pos" -> nbAttachPos = !nbAttachPos;
                    case "heading" -> nbHeading = !nbHeading;
                    case "coords" -> {
                        openCoords();
                        return;
                    }
                    case "table" -> {
                        tablePick = true;
                        markDirty();
                        return;
                    }
                    case "link" -> {
                        linkOpen = true;
                        linkScroll = 0;
                        markDirty();
                        return;
                    }
                    case "sketch" -> {
                        pickOpen = true;
                        pickSketch = true;
                        pickSel.clear();
                        pickSel.addAll(nbSketches);
                        pickScroll = 0;
                        markDirty();
                        return;
                    }
                    case "shot" -> {
                        if (all.isEmpty()) flash("No screenshots yet – press F2 in game", false);
                        else {
                            pickSketch = false;
                            pickOpen = true;
                            pickSel.clear();
                            pickSel.addAll(nbShots);
                            pickScroll = 0;
                            markDirty();
                            return;
                        }
                    }
                    default -> {
                    }
                }
                focus(compose);
            }
            case "nopos" -> nbAttachPos = false;
            case "cp" -> coordAction(r);
            case "ipos" -> {
                String c3 = r.replace(',', ' ');
                mc.keyboardHandler.setClipboard(c3);
                flash("Copied " + c3, true);
            }
            case "noshot" -> {
                nbShots.clear();
                nbSketches.clear();
            }
            case "filter" -> toggleFilter(r);
            case "tsize" -> {
                tablePick = false;
                String[] p = r.split(":");
                createTable(Integer.parseInt(p[0]), Integer.parseInt(p[1]));
            }
            case "cell" -> {
                String[] p = r.split(":");
                editCell(p[0], Integer.parseInt(p[1]), Integer.parseInt(p[2]));
            }
            case "tadd" -> {
                String[] p = r.split(":");
                tableOp(p[0].equals("col") ? "addcol" : "addrow", p[1], 0, 0);
            }
            case "lnk" -> {
                switch (r) {
                    case "cancel", "backdrop" -> linkOpen = false;
                    default -> {
                        List<Object> flat = linkFlat();
                        int i = Integer.parseInt(r);
                        if (i >= 0 && i < flat.size() && flat.get(i) instanceof Notebook.Channel lch) {
                            String ins = "[[" + lch.key() + "]] ";
                            int caret = Math.min(compose.caret, compose.text.length());
                            String before = compose.text.substring(0, caret);
                            if (!before.isEmpty() && !before.endsWith(" ") && !before.endsWith("\n")) ins = " " + ins;
                            compose.text = before + ins + compose.text.substring(caret);
                            compose.caret = compose.anchor = caret + ins.length();
                            linkOpen = false;
                            focus(compose);
                        }
                    }
                }
            }
            case "cchk" -> { // Checkbox im Eingabefeld umschalten
                int at = Integer.parseInt(r);
                String t = compose.text;
                int close = t.indexOf(']', at);
                if (at < t.length() && t.charAt(at) == '[' && close > at && close - at <= 2) {
                    boolean on = close - at == 2 && Character.toLowerCase(t.charAt(at + 1)) == 'x';
                    compose.text = t.substring(0, at) + (on ? "[ ]" : "[x]") + t.substring(close + 1);
                    if (compose.caret > at) compose.caret = compose.anchor = Math.min(compose.text.length(), compose.caret + (close - at == 1 ? 1 : 0));
                }
                focus(compose);
            }
            case "pick" -> {
                switch (r) {
                    case "cancel", "backdrop" -> pickOpen = false;
                    case "attach" -> {
                        List<String> target = pickSketch ? nbSketches : nbShots;
                        target.clear();
                        target.addAll(pickSel);
                        pickOpen = false;
                        focus(compose);
                    }
                    case "new" -> {
                        pickOpen = false;
                        skReturnAttach = true;
                        openSketch(newSketch());
                    }
                    case "clear" -> pickSel.clear();
                    default -> {
                        if (r.startsWith("t:") && pickSketch) {
                            List<Sketches.Sketch> ks = Sketches.all();
                            int i = Integer.parseInt(r.substring(2));
                            if (i >= 0 && i < ks.size() && !pickSel.remove(ks.get(i).id)) pickSel.add(ks.get(i).id);
                        } else if (r.startsWith("t:")) {
                            List<Shots.Shot> sorted = pickList();
                            int i = Integer.parseInt(r.substring(2));
                            if (i >= 0 && i < sorted.size()) {
                                String nm = sorted.get(i).name;
                                if (!pickSel.remove(nm)) pickSel.add(nm);
                            }
                        }
                    }
                }
            }
            case "noheading" -> nbHeading = false;
            case "send" -> sendNote();
            case "ac" -> {
                TextField back = acField == null ? compose : acField;
                applyAc(Integer.parseInt(r));
                focus(back);
            }
            case "chk" -> { // n-te Checkbox einer Nachricht oder Tabellenzelle abhaken
                int c2 = r.lastIndexOf(':');
                String ctx = r.substring(0, c2);
                int ord = Integer.parseInt(r.substring(c2 + 1));
                if (ctx.startsWith("cell~")) {
                    String[] p = ctx.split("~");
                    Notebook.Entry e = tableEntry(p[1]);
                    if (e != null && e.table != null) {
                        int row = Integer.parseInt(p[2]), col = Integer.parseInt(p[3]);
                        if (row < e.table.size() && col < e.table.get(row).size()) {
                            e.table.get(row).set(col, toggleCheck(e.table.get(row).get(col), ord));
                            Notebook.save(tableChannel(p[1]));
                        }
                    }
                } else {
                    Object[] f = findEntry(ctx);
                    if (f != null) {
                        Notebook.Entry e = (Notebook.Entry) f[1];
                        e.text = toggleCheck(e.text, ord);
                        Notebook.save((Notebook.Channel) f[0]);
                    }
                }
            }
            case "link" -> {
                Notebook.Channel best = null;
                for (Notebook.Folder x : Notebook.allFolders())
                    for (Notebook.Channel lc : x.channels) if (lc.key().equals(r)) best = lc;
                if (best != null) {
                    selectChannel(best);
                    return;
                }
                for (Notebook.Folder x : Notebook.allFolders())
                    for (Notebook.Channel lc : x.channels)
                        if (lc.name.equalsIgnoreCase(r.strip()) && (best == null || (channel != null && lc.folder.root() == channel.folder.root()))) best = lc;
                if (best != null) selectChannel(best);
                else flash("No chat named “" + r + "”", false);
            }
            case "coords" -> {
                Object[] f = findEntry(r);
                if (f != null && ((Notebook.Entry) f[1]).hasPos()) {
                    Notebook.Entry e = (Notebook.Entry) f[1];
                    mc.keyboardHandler.setClipboard(e.x + " " + e.y + " " + e.z);
                    flash("Copied " + e.x + " " + e.y + " " + e.z, true);
                }
            }
            case "tag" -> {
                String tag = r.contains(":") ? r.substring(0, r.indexOf(':')) : r;
                nsearch.setText("#" + tag);
            }
            case "sketch" -> {
                Object[] f = findEntry(r);
                if (f != null) {
                    Sketches.Sketch sk = Sketches.byId(((Notebook.Entry) f[1]).sketch);
                    if (sk == null) flash("This sketch was deleted", false);
                    else {
                        skReturnNote = r;
                        openSketch(sk);
                    }
                }
            }
            case "shot" -> {
                Object[] f = findEntry(r);
                if (f != null) {
                    String name = ((Notebook.Entry) f[1]).shot;
                    section = "screenshots";
                    filter = "all";
                    returnToNote = r;
                    rebuildVisible();
                    for (int i = 0; i < visible.size(); i++) if (visible.get(i).name.equals(name)) openViewer(i);
                }
            }
            case "pinsfold" -> {
                if (!collapsed.remove("pins:" + r)) collapsed.add("pins:" + r);
            }
            case "unpin" -> {
                Object[] f = findEntry(r);
                if (f != null) {
                    ((Notebook.Entry) f[1]).pinned = false;
                    Notebook.save((Notebook.Channel) f[0]);
                    flash("Unpinned", true);
                }
            }
            case "pin" -> {
                Object[] f = findEntry(r);
                if (f != null) {
                    Notebook.Entry e = (Notebook.Entry) f[1];
                    e.pinned = !e.pinned;
                    Notebook.save((Notebook.Channel) f[0]);
                    flash(e.pinned ? "Pinned" : "Unpinned", true);
                }
            }
            case "edit" -> {
                Object[] f = findEntry(r);
                if (f != null) {
                    nbEditing = r;
                    compose.setText(((Notebook.Entry) f[1]).text);
                    focus(compose);
                }
            }
            case "del" -> {
                if (!r.equals(nbConfirmDel)) {
                    nbConfirmDel = r;
                } else {
                    Object[] f = findEntry(r);
                    if (f != null) {
                        ((Notebook.Channel) f[0]).entries.remove(f[1]);
                        Notebook.save((Notebook.Channel) f[0]);
                        flash("Note deleted", true);
                    }
                    nbConfirmDel = null;
                }
            }
            case "chapter", "pinjump", "result" -> {
                Object[] f = findEntry(r);
                if (f != null) {
                    if (f[0] != channel) selectChannel((Notebook.Channel) f[0]);
                    nbScrollTo = r;
                    nbFlashId = r; // kurz aufleuchten lassen
                    nbFlashAt = System.currentTimeMillis();
                    if (k.equals("result")) nsearch.setText("");
                }
            }
            default -> {
            }
        }
        markDirty();
    }

    private void newChat(Notebook.Folder f) {
        Notebook.Channel ch = Notebook.newChannel(f, "New chat");
        selectChannel(ch);
        startRename("ch:" + ch.key(), ch.name);
    }

    private void startRename(String node, String current) {
        nbRenaming = node;
        nrename.setText(current);
        nrename.selectAll();
        focus(nrename);
        markDirty();
    }

    private void commitNbRename() {
        String node = nbRenaming;
        nbRenaming = null;
        focus(null);
        if (node == null) return;
        String name = nrename.text.strip();
        if (name.isEmpty()) return;
        if (node.startsWith("ch:")) {
            Notebook.Channel c = find(node.substring(3));
            if (c != null) {
                Notebook.renameChannel(c, name);
                if (c == channel) lastChannel = c.key();
            }
        } else if (node.startsWith("folder:")) {
            Notebook.Folder f = folderByDir(node.substring(7));
            if (f != null) Notebook.renameFolder(f, name);
        }
        markDirty();
    }

    private void nbMenu(String a) {
        int c = a.indexOf(':');
        String k = a.substring(0, c), node = a.substring(c + 1);
        boolean folder = node.startsWith("folder:");
        Notebook.Folder f = folder ? folderByDir(node.substring(7)) : null;
        Notebook.Channel ch = folder ? null : find(node.substring(3));
        switch (k) {
            case "newchat" -> {
                if (f != null) newChat(f);
            }
            case "subfolder" -> {
                if (f != null) openFolderDialog(f);
            }
            case "rename" -> startRename(node, folder ? (f == null ? "" : f.name) : (ch == null ? "" : ch.name));
            case "open" -> {
                if (f != null) openPath(f.dir);
            }
            case "delete" -> {
                boolean ok = folder ? f != null && Notebook.trashFolder(f) : ch != null && Notebook.trash(ch);
                if (ok) {
                    if (channel != null && (channel == ch || (f != null && channel.folder == f))) {
                        channel = null;
                        for (Notebook.Folder x : Notebook.allFolders()) if (!x.channels.isEmpty()) {
                            channel = x.channels.get(0);
                            break;
                        }
                        lastChannel = channel == null ? null : channel.key();
                    }
                    flash("Moved to the notes trash", true);
                } else flash("Couldn't delete it", false);
            }
            default -> {
            }
        }
        markDirty();
    }

    // ------------------------------------------------------------------ Eingaben

    @Override
    protected void onFieldChanged(TextField tf) {
        if (tf == compose || tf == cellTf) {
            acField = tf;
            updateAc();
        }
        if (tf == search) {
            scroll = 0;
            rebuildVisible();
        }
    }

    @Override
    protected void onSubmit(TextField tf) {
        if (tf == skText) {
            commitSkText();
            return;
        }
        if (tf == skName) {
            if (skEdit != null && !skName.text.isBlank()) {
                skEdit.name = skName.text.strip();
                Sketches.save(skEdit);
            }
            focus(null);
            return;
        }
        if (tf == cellTf && cellEntry != null) {
            Notebook.Entry e = tableEntry(cellEntry);
            if (e != null && cellR + 1 < e.table.size()) editCell(cellEntry, cellR + 1, cellC);
            else stopCell();
            return;
        }
        if (tf == compose) {
            sendNote();
            return;
        }
        if (tf == nrename) {
            commitNbRename();
            return;
        }
        if (tf == dlgName) {
            createFromDialog();
            return;
        }
        if (tf == rename) commitRename();
        else focus(null);
    }

    @Override
    protected boolean onFieldEscape(TextField tf) {
        if (tf == skText) {
            skTextAt = null;
            focus(null);
            markDirty();
            return true;
        }
        if (tf == cellTf) {
            stopCell();
            return true;
        }
        if (tf == dlgName) {
            dlgOpen = false;
            focus(null);
            markDirty();
            return true;
        }
        if (tf == nrename) {
            nbRenaming = null;
            focus(null);
            markDirty();
            return true;
        }
        if (tf == compose && nbEditing != null) {
            nbEditing = null;
            compose.setText("");
            focus(null);
            markDirty();
            return true;
        }
        if (tf == rename) {
            renaming = false;
            focus(null);
            markDirty();
            return true;
        }
        if (!tf.text.isEmpty()) {
            tf.setText("");
            onFieldChanged(tf);
            return true;
        }
        focus(null);
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        int key = event.key();
        // Strg + V mit einem Bild in der Zwischenablage: als Bild an die Nachricht hängen
        if (focusedField == compose && channel != null && event.hasControlDown() && key == InputConstants.KEY_V) {
            String clip = minecraft.keyboardHandler.getClipboard();
            if (clip == null || clip.isEmpty()) {
                de.lordmeep.meep.data.ClipboardImage.pasteAsync(name -> {
                    if (name == null) return;
                    reload();
                    nbShots.add(name);
                    MeepToast.show("image", "Image attached", "It's sent with your next message");
                    markDirty();
                });
                return true;
            }
        }
        if (section.equals("sketches") && skEdit != null && focusedField == null) {
            if (event.hasControlDown() && key == InputConstants.KEY_Z) {
                skUndoRedo(event.hasShiftDown());
                return true;
            }
            if (event.hasControlDown() && key == InputConstants.KEY_Y) {
                skUndoRedo(true);
                return true;
            }
            if (key == InputConstants.KEY_ESCAPE) {
                closeSketch(false);
                return true;
            }
            String t = switch (key) {
                case InputConstants.KEY_P, InputConstants.KEY_B -> "pen";
                case InputConstants.KEY_M -> "marker";
                case InputConstants.KEY_L -> "line";
                case InputConstants.KEY_A -> "arrow";
                case InputConstants.KEY_R -> "rect";
                case InputConstants.KEY_O -> "ellipse";
                case InputConstants.KEY_T -> "text";
                case InputConstants.KEY_E -> "eraser";
                default -> null;
            };
            if (t != null && !event.hasControlDown()) {
                skTool = t;
                markDirty();
                return true;
            }
            if (key >= InputConstants.KEY_1 && key <= InputConstants.KEY_9) {
                skColor = Math.min(Sketches.COLORS.length - 1, key - InputConstants.KEY_1);
                markDirty();
                return true;
            }
        }
        if (focusedField == cellTf && cellEntry != null && key == InputConstants.KEY_TAB && acList.isEmpty()) {
            Notebook.Entry e = tableEntry(cellEntry);
            if (e != null) {
                int n = tableCols(e), r = cellR, c = cellC + (event.hasShiftDown() ? -1 : 1);
                if (c >= n) {
                    c = 0;
                    r++;
                    if (r >= e.table.size()) {
                        String id = cellEntry;
                        tableOp("addrow", id, 0, 0);
                        editCell(id, r, 0);
                        return true;
                    }
                } else if (c < 0) {
                    c = n - 1;
                    r = Math.max(0, r - 1);
                }
                editCell(cellEntry, r, c);
            }
            return true;
        }
        if (coordOpen && key == InputConstants.KEY_ESCAPE) {
            closeCoords();
            return true;
        }
        if (coordOpen && (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER)) {
            coordAction("insert");
            return true;
        }
        if (coordOpen && key == InputConstants.KEY_TAB) {
            TextField next = focusedField == cpX ? cpY : focusedField == cpY ? cpZ : cpX;
            focus(next);
            markDirty();
            return true;
        }
        if (tablePick && key == InputConstants.KEY_ESCAPE) {
            tablePick = false;
            markDirty();
            return true;
        }
        if ((focusedField == compose || focusedField == cellTf) && focusedField == acField && !acList.isEmpty()) {
            if (key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN) {
                acIndex = Math.floorMod(acIndex + (key == InputConstants.KEY_UP ? -1 : 1), acList.size());
                markDirty();
                return true;
            }
            if (key == InputConstants.KEY_TAB || ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) && !event.hasShiftDown())) {
                applyAc(acIndex);
                return true;
            }
            if (key == InputConstants.KEY_ESCAPE) {
                acList.clear();
                acStart = -1;
                markDirty();
                return true;
            }
        }
        // Pfeil hoch im leeren Eingabefeld: letzte Nachricht bearbeiten (wie in Discord)
        if (focusedField == compose && key == InputConstants.KEY_UP && compose.text.isEmpty() && channel != null && nbEditing == null) {
            String me = Minecraft.getInstance().getUser().getName();
            for (int i = channel.entries.size() - 1; i >= 0; i--) {
                Notebook.Entry e = channel.entries.get(i);
                if (e.text.isBlank() || (e.author != null && !e.author.equals(me))) continue;
                nbEditing = e.id;
                compose.setText(e.text);
                compose.caret = compose.anchor = compose.text.length();
                nbScrollTo = e.id;
                nbFlashId = e.id;
                nbFlashAt = System.currentTimeMillis();
                markDirty();
                return true;
            }
        }
        if ((focusedField == compose || focusedField == cellTf) && (key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT)) {
            boolean r = super.keyPressed(event);
            updateAc();
            return r;
        }
        if (focusedField == null) {
            if (MeepOS.isNotesKey(event) && !event.hasControlDown()) {
                onClose();
                return true;
            }
            if (viewIndex >= 0 && event.hasControlDown() && key == InputConstants.KEY_C) {
                copyImage(current(), false);
                return true;
            }
            if (menu != null && key == InputConstants.KEY_ESCAPE) {
                menu = null;
                markDirty();
                return true;
            }
            if (section.equals("notes")) {
                if (linkOpen) {
                    if (key == InputConstants.KEY_ESCAPE) linkOpen = false;
                    markDirty();
                    return true;
                }
                if (pickOpen) {
                    if (key == InputConstants.KEY_ESCAPE) onAction("nb:pick:cancel");
                    else if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) onAction("nb:pick:attach");
                    markDirty();
                    return true;
                }
                if (!msgSel.isEmpty() && key == InputConstants.KEY_ESCAPE && focusedField == null) {
                    msgSel.clear();
                    markDirty();
                    return true;
                }
                if (event.hasControlDown() && key == InputConstants.KEY_F) {
                    focus(nsearch);
                    return true;
                }
                if ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) && channel != null) {
                    focus(compose);
                    return true;
                }
                if (dlgOpen && key == InputConstants.KEY_ESCAPE) {
                    dlgOpen = false;
                    markDirty();
                    return true;
                }
                if (nbAttachOpen && key == InputConstants.KEY_ESCAPE) {
                    nbAttachOpen = false;
                    markDirty();
                    return true;
                }
            }
            if (viewIndex < 0 && section.equals("screenshots")) {
                if (event.hasControlDown() && key == InputConstants.KEY_A) {
                    selAction("all");
                    return true;
                }
                if (!selected.isEmpty() && key == InputConstants.KEY_DELETE) {
                    selAction("delete");
                    return true;
                }
                if (!selected.isEmpty() && key == InputConstants.KEY_ESCAPE) {
                    if (confirmBulk) confirmBulk = false;
                    else selAction("clear");
                    markDirty();
                    return true;
                }
            }
            if (viewIndex >= 0) {
                switch (key) {
                    case InputConstants.KEY_LEFT -> {
                        step(-1);
                        return true;
                    }
                    case InputConstants.KEY_RIGHT -> {
                        step(1);
                        return true;
                    }
                    case InputConstants.KEY_F2 -> {
                        viewerAction("rename");
                        return true;
                    }
                    case InputConstants.KEY_DELETE -> {
                        viewerAction("delete");
                        return true;
                    }
                    case InputConstants.KEY_ESCAPE -> {
                        closeViewer();
                        markDirty();
                        return true;
                    }
                    default -> {
                    }
                }
            }
        }
        return super.keyPressed(event);
    }

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        if (menu != null) return true;
        if (section.equals("sketches")) {
            if (skEdit == null) skScroll -= amount * 60;
            markDirty();
            return true;
        }
        if (section.equals("notes")) {
            if (linkOpen) {
                linkScroll -= amount * 40;
                markDirty();
                return true;
            }
            if (pickOpen) {
                pickScroll -= amount * 60;
                markDirty();
                return true;
            }
            if (dlgOpen) {
                dlgScroll -= amount * 40;
                markDirty();
                return true;
            }
            if (vx < NotesView.L()) treeScroll -= amount * 40;
            else if (vx < frame.vw - NotesView.R()) nbScroll += amount * 60; // nach oben = ältere Notizen
            markDirty();
            return true;
        }
        if (vx < NotesView.L()) {
            sideScroll -= amount * 40;
            return true;
        }
        if (viewIndex >= 0) {
            if (vx > frame.vw - NotesView.R()) return false;
            if (amount == 0) return true;
            // weich: pro Raste ×1.12, auch wenn das Rad in vielen kleinen Schritten kommt
            double old = shownScale, nz = Math.max(0.05, Math.min(8, old * Math.pow(1.12, amount)));
            double cx = NotesView.L() + (frame.vw - NotesView.L() - NotesView.R()) / 2, cy = 76 + (frame.vh - 76 - 24) / 2;
            double rx = vx - cx - panX, ry = vy - cy - panY;
            panX -= rx * (nz / old - 1);
            panY -= ry * (nz / old - 1);
            zoom = nz;
            shownScale = nz;
            markDirty();
            return true;
        }
        scroll -= amount * 60;
        return true;
    }

    @Override
    protected void onClick(Frame.Hit hit, double vx, double vy, boolean doubleClick) {
        if (hit != null && hit.id().startsWith("passive:edge:")) {
            edgeDrag = hit.id().endsWith("left") ? 1 : 2;
            return;
        }
        if (menu != null && hit != null && hit.id().equals("menu:panel")) return;
        if (menu == null && notesPress(hit, vx, vy)) return;
        if (menu == null && hit != null && hit.id().equals("passive:sk:canvas") && skPress(vx, vy)) return;
        if (menu == null && hit != null && (hit.id().startsWith("passive:nb:tcol:") || hit.id().startsWith("passive:nb:trow:"))) {
            boolean col = hit.id().startsWith("passive:nb:tcol:");
            String[] p = hit.id().substring(16).split(":");
            double[] sizes = (col ? NotebookView.LAST_COLS : NotebookView.LAST_ROWS).get(p[0]);
            int idx = Integer.parseInt(p[1]);
            if (sizes != null && idx < sizes.length) {
                commitCell();
                tResize = new Object[]{p[0], col, idx, col ? vx : vy, sizes.clone()};
                NotebookView.resizing = p[0] + "|" + (col ? "col:" : "row:") + idx;
            }
            return;
        }
        if (hit != null && hit.id().equals("passive:v:image")) {
            if (doubleClick) {
                if (zoom == 0) setZoom(1);
                else {
                    zoom = 0;
                    panX = panY = 0;
                }
                markDirty();
                return;
            }
            dragging = true;
            dragVX = vx;
            dragVY = vy;
            dragPX = panX;
            dragPY = panY;
            return;
        }
        super.onClick(hit, vx, vy, doubleClick);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        clickCtrl = event.hasControlDown();
        clickShift = event.hasShiftDown();
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT && section.equals("notes")) {
            double vx = event.x() * (frame.vw / width), vy = event.y() * (frame.vh / height);
            Frame.Hit hit = frame.hitAt(vx, vy);
            if (hit != null && hit.id().startsWith("nb:cell:")) {
                String[] p = hit.id().substring(8).split(":");
                String ctx = p[0] + ":" + p[1] + ":" + p[2];
                menu = new NotesView.Menu();
                menu.x = vx;
                menu.y = vy;
                menu.items.add(new String[]{"nbt:rowabove:" + ctx, "Insert row above", "plus", null});
                menu.items.add(new String[]{"nbt:rowbelow:" + ctx, "Insert row below", "plus", null});
                menu.items.add(new String[]{"nbt:colleft:" + ctx, "Insert column left", "plus", null});
                menu.items.add(new String[]{"nbt:colright:" + ctx, "Insert column right", "plus", null});
                menu.items.add(new String[]{"-", "", "", null});
                menu.items.add(new String[]{"nbt:delrow:" + ctx, "Delete row", "minus", null});
                menu.items.add(new String[]{"nbt:delcol:" + ctx, "Delete column", "minus", null});
                menu.items.add(new String[]{"nbt:deltable:" + ctx, "Delete table", "trash", null});
                markDirty();
                return true;
            }
            if (hit != null && hit.id().startsWith("nb:item:")) {
                String item = hit.id().substring(8);
                menu = new NotesView.Menu();
                menu.x = vx;
                menu.y = vy;
                menu.items.add(new String[]{"nbi:page:" + item, "View Meepedia page", "book", null});
                menu.items.add(new String[]{"nbi:recipe:" + item, "View crafting recipe on Meepedia page", "grid", null});
                markDirty();
                return true;
            }
            if (hit != null && (hit.id().startsWith("nb:ch:") || hit.id().startsWith("nb:folder:"))) {
                String node = hit.id().substring(3);
                menu = new NotesView.Menu();
                menu.x = vx;
                menu.y = vy;
                boolean folder = node.startsWith("folder:");
                if (folder) menu.items.add(new String[]{"nbm:newchat:" + node, "New chat here", "plus", null});
                if (folder) menu.items.add(new String[]{"nbm:subfolder:" + node, "New subfolder", "folder-plus", null});
                menu.items.add(new String[]{"nbm:rename:" + node, "Rename", "edit", "F2"});
                if (folder) menu.items.add(new String[]{"nbm:open:" + node, "Show in folder", "folder", null});
                menu.items.add(new String[]{"-", "", "", null});
                menu.items.add(new String[]{"nbm:delete:" + node, folder ? "Delete folder (to trash)" : "Delete chat (to trash)", "trash", null});
                markDirty();
                return true;
            }
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT && section.equals("sketches") && skEdit == null) {
            double vx = event.x() * (frame.vw / width), vy = event.y() * (frame.vh / height);
            Frame.Hit hit = frame.hitAt(vx, vy);
            if (hit != null && hit.id().startsWith("sk:open:")) {
                String id = hit.id().substring(8);
                menu = new NotesView.Menu();
                menu.x = vx;
                menu.y = vy;
                menu.items.add(new String[]{"skm:open:" + id, "Open", "pencil", null});
                menu.items.add(new String[]{"-", "", "", null});
                menu.items.add(new String[]{"skm:delete:" + id, "Delete (to trash)", "trash", null});
                markDirty();
                return true;
            }
        }
        if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT && section.equals("screenshots")) {
            double vx = event.x() * (frame.vw / width), vy = event.y() * (frame.vh / height);
            Frame.Hit hit = frame.hitAt(vx, vy);
            int target = -1;
            if (hit != null && hit.id().equals("passive:v:image")) target = viewIndex;
            else if (hit != null && (hit.id().startsWith("shot:") || hit.id().startsWith("fav:"))) target = Integer.parseInt(hit.id().substring(hit.id().indexOf(':') + 1));
            if (target >= 0 && target < visible.size()) {
                Shots.Shot s = visible.get(target);
                menu = new NotesView.Menu();
                menu.x = vx;
                menu.y = vy;
                menuTarget = target;
                if (viewIndex < 0 && selected.size() > 1 && selected.contains(s.name)) {
                    int n = selected.size();
                    menu.items.add(new String[]{"sel:fav", "Favorite " + n + " screenshots", "star", null});
                    menu.items.add(new String[]{"sel:all", "Select all", "check", "Ctrl+A"});
                    menu.items.add(new String[]{"sel:clear", "Clear selection", "close", "Esc"});
                    menu.items.add(new String[]{"-", "", "", null});
                    menu.items.add(new String[]{"sel:delete", "Delete " + n + " screenshots", "trash", "Del"});
                    markDirty();
                    return true;
                }
                if (viewIndex < 0) menu.items.add(new String[]{"v:view", "Open", "image", null});
                menu.items.add(new String[]{"v:copy", "Copy image", "copy", viewIndex >= 0 ? "Ctrl+C" : null});
                menu.items.add(new String[]{"v:copystamped", "Copy with stamp", "calendar", null});
                if (s.hasPos()) menu.items.add(new String[]{"v:copycoords", "Copy coordinates", "pin", null});
                menu.items.add(new String[]{"-", "", "", null});
                menu.items.add(new String[]{"v:fav", s.favorite ? "Remove from favorites" : "Add to favorites", "star", null});
                menu.items.add(new String[]{"v:savestamped", "Save copy with stamp", "download", null});
                menu.items.add(new String[]{"v:open", "Open in image viewer", "external", null});
                menu.items.add(new String[]{"v:folder", "Show in folder", "folder", null});
                menu.items.add(new String[]{"-", "", "", null});
                menu.items.add(new String[]{"v:rename", "Rename", "edit", "F2"});
                menu.items.add(new String[]{"v:delete", viewIndex >= 0 ? "Delete" : "Delete (to trash)", "trash", "Del"});
                markDirty();
                return true;
            }
        }
        if (menu != null && event.button() != InputConstants.MOUSE_BUTTON_LEFT) {
            menu = null;
            markDirty();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (edgeDrag != 0) {
            double vx = event.x() * (frame.vw / width);
            if (edgeDrag == 1) NotesView.sideW = Math.max(NotesView.SIDE_MIN, Math.min(NotesView.SIDE_MAX, vx));
            else NotesView.infoW = Math.max(NotesView.INFO_MIN, Math.min(NotesView.INFO_MAX, frame.vw - vx));
            markDirty();
            return true;
        }
        if (pressId != null && notesDrag(event.x() * (frame.vw / width), event.y() * (frame.vh / height))) return true;
        skShift = event.hasShiftDown();
        if (tResize != null) {
            tableResize(event.x() * (frame.vw / width), event.y() * (frame.vh / height));
            return true;
        }
        if (skDrag(event.x() * (frame.vw / width), event.y() * (frame.vh / height))) return true;
        if (dragging) {
            double vx = event.x() * (frame.vw / width), vy = event.y() * (frame.vh / height);
            panX = dragPX + vx - dragVX;
            panY = dragPY + vy - dragVY;
            markDirty();
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (notesRelease(event.hasAltDown())) return true;
        if (skRelease()) return true;
        if (tResize != null) {
            Notebook.Channel ch = tableChannel((String) tResize[0]);
            if (ch != null) Notebook.save(ch);
            tResize = null;
            NotebookView.resizing = null;
            markDirty();
            return true;
        }
        dragging = false;
        if (edgeDrag != 0) de.lordmeep.meep.data.MeepConfig.save(); // Breite merken
        edgeDrag = 0;
        return super.mouseReleased(event);
    }

    // ---------- Chat verlinken

    private boolean linkOpen;
    private double linkScroll;

    /** Ordner und Chats in Baum-Reihenfolge (Ordner = Folder, Chat = Channel). */
    private List<Object> linkFlat() {
        List<Object> out = new ArrayList<>();
        String[] h = noteHere();
        List<Notebook.Folder> roots = new ArrayList<>();
        for (Notebook.Folder f : Notebook.folders()) if (!f.global() && h != null && f.scope.equals(h[1])) roots.add(f);
        for (Notebook.Folder f : Notebook.folders()) if (f.global()) roots.add(f);
        for (Notebook.Folder f : Notebook.folders()) if (!roots.contains(f)) roots.add(f);
        for (Notebook.Folder f : roots) linkCollect(f, out);
        return out;
    }

    private void linkCollect(Notebook.Folder f, List<Object> out) {
        out.add(f);
        for (Notebook.Folder c : f.children) linkCollect(c, out);
        out.addAll(f.channels);
    }

    // ---------- Screenshot-Auswahl

    private boolean pickOpen;
    private final java.util.LinkedHashSet<String> pickSel = new java.util.LinkedHashSet<>();
    private double pickScroll;

    private List<Shots.Shot> pickList() {
        List<Shots.Shot> l = new ArrayList<>(all);
        l.sort((a, b) -> Long.compare(b.taken, a.taken));
        return l;
    }

    // ---------- Drag & Drop und Nachrichten-Auswahl

    /** Gewählte Nachrichten (ids) im offenen Chat. */
    private final java.util.LinkedHashSet<String> msgSel = new java.util.LinkedHashSet<>();
    private String msgAnchor;
    /** Gedrückt auf: "nb:folder:…", "nb:ch:…" oder "msg:<id>". */
    private String pressId, dropId;
    private double pressX, pressY, dragX, dragY;
    private boolean dragActive, pressPlain;
    private int dropZone; // -1 davor, 0 hinein, 1 dahinter

    private String dragLabel() {
        if (pressId == null) return "";
        if (pressId.startsWith("msg:")) {
            int n = msgSel.size();
            if (n > 1) return n + " notes";
            Object[] f = findEntry(pressId.substring(4));
            if (f == null) return "Note";
            Notebook.Entry e = (Notebook.Entry) f[1];
            String b = e.text.isBlank() ? (e.shot != null ? "Screenshot" : "Note") : RichText.plain(e.text, RESOLVER);
            return b.length() > 40 ? b.substring(0, 40) + "…" : b;
        }
        if (pressId.startsWith("nb:folder:")) {
            Notebook.Folder f = folderByDir(pressId.substring(10));
            return f == null ? "Folder" : f.name;
        }
        Notebook.Channel c = find(pressId.substring(6));
        return c == null ? "Chat" : c.name;
    }

    private boolean notesPress(Frame.Hit hit, double vx, double vy) {
        if (!section.equals("notes") || hit == null || dlgOpen || pickOpen) return false;
        String id = hit.id();
        if (id.startsWith("nb:folder:") && !id.substring(3).equals(nbRenaming)) {
            pressId = id;
            pressX = vx;
            pressY = vy;
            return true; // Auf-/Zuklappen erst beim Loslassen
        }
        if (id.startsWith("nb:ch:") && !id.substring(3).equals(nbRenaming)) {
            pressId = id;
            pressX = vx;
            pressY = vy;
            return false; // Chat wird sofort geöffnet
        }
        if (id.startsWith("passive:nb:msg:") && channel != null) {
            String eid = id.substring("passive:nb:msg:".length());
            pressPlain = !clickCtrl && !clickShift;
            if (clickCtrl) {
                if (!msgSel.remove(eid)) msgSel.add(eid);
                msgAnchor = eid;
            } else if (clickShift && msgAnchor != null) {
                int a = -1, b = -1;
                for (int i = 0; i < channel.entries.size(); i++) {
                    String x = channel.entries.get(i).id;
                    if (x.equals(msgAnchor)) a = i;
                    if (x.equals(eid)) b = i;
                }
                if (a >= 0 && b >= 0) {
                    msgSel.clear();
                    for (int i = Math.min(a, b); i <= Math.max(a, b); i++) msgSel.add(channel.entries.get(i).id);
                }
            } else {
                if (!msgSel.contains(eid)) msgSel.clear();
                msgAnchor = eid;
            }
            pressId = "msg:" + eid;
            pressX = vx;
            pressY = vy;
            markDirty();
            return true;
        }
        return false;
    }

    private void updateDrop(double vx, double vy) {
        dropId = null;
        dropZone = 0;
        Frame.Hit hit = frame.hitAt(vx, vy);
        String id = hit == null ? null : hit.id();
        // Verweilen über einem Ordner merken (klappt ihn nach kurzer Zeit auf)
        String fold = id != null && id.startsWith("nb:folder:") ? id.substring(10) : null;
        if (fold != null && fold.equals(pressId.startsWith("nb:folder:") ? pressId.substring(10) : null)) fold = null;
        if (!java.util.Objects.equals(fold, hoverFold)) {
            hoverFold = fold;
            hoverSince = System.currentTimeMillis();
        }
        // vorübergehend aufgeklappte Ordner wieder schließen, wenn die Maus sie verlässt
        String at = id == null ? null : id.startsWith("nb:folder:") ? id.substring(10) : id.startsWith("nb:ch:") ? id.substring(6) : null;
        for (java.util.Iterator<String> it = tempOpened.iterator(); it.hasNext(); ) {
            String t = it.next();
            if (!pathInside(at, t)) {
                collapsed.add(t);
                it.remove();
            }
        }
        boolean msg = pressId.startsWith("msg:");
        if (id != null && (id.startsWith("nb:ch:") || id.startsWith("nb:folder:"))) {
            String target = id.substring(3);
            if (target.equals(pressId.substring(3)) && !msg) return; // auf sich selbst
            double rel = (vy - hit.rect().getY()) / hit.rect().getHeight();
            boolean onFolder = target.startsWith("folder:");
            if (msg) {
                if (onFolder) return; // Nachrichten nur in Chats
                if (channel != null && target.equals("ch:" + channel.key())) return;
                dropZone = 0;
            } else if (onFolder) dropZone = rel < 0.28 ? -1 : rel > 0.72 ? 1 : 0;
            else dropZone = rel < 0.5 ? -1 : 1;
            // Ordner nicht in sich selbst
            if (pressId.startsWith("nb:folder:")) {
                Notebook.Folder src = folderByDir(pressId.substring(10));
                Notebook.Folder dst = onFolder ? folderByDir(target.substring(7)) : null;
                if (!onFolder) {
                    Notebook.Channel tc = find(target.substring(3));
                    dst = tc == null ? null : tc.folder;
                    dropZone = 0;
                }
                if (src == null || dst == null || Notebook.isInside(dst, src)) return;
            }
            dropId = target;
            return;
        }
        // freie Fläche im Explorer: Ordner wird ein eigener globaler Ordner
        if (pressId.startsWith("nb:folder:") && NotesView.sideOpen && vx < NotesView.L() && vy > 200 && vy < frame.vh - 110) dropId = "root";
    }

    private void finishDrop(boolean copy) {
        String src = pressId, dst = dropId;
        int zone = dropZone;
        if (dst == null) return;
        if (src.startsWith("msg:")) {
            Notebook.Channel t = find(dst.substring(3));
            if (t == null || channel == null || t == channel) return;
            List<Notebook.Entry> list = new ArrayList<>();
            for (Notebook.Entry e : channel.entries) if (msgSel.contains(e.id) || e.id.equals(src.substring(4))) list.add(e);
            Notebook.moveEntries(list, channel, t, copy);
            msgSel.clear();
            flash((copy ? "Copied " : "Moved ") + list.size() + (list.size() == 1 ? " note to " : " notes to ") + t.name, true);
            return;
        }
        if (src.startsWith("nb:ch:")) {
            Notebook.Channel c = find(src.substring(6));
            if (c == null) return;
            if (dst.startsWith("folder:")) {
                Notebook.Folder f = folderByDir(dst.substring(7));
                if (f == null) return;
                if (zone != 0 && f.parent != null) Notebook.moveChannel(c, f.parent, -1);
                else Notebook.moveChannel(c, f, zone == -1 ? 0 : -1);
            } else {
                Notebook.Channel t = find(dst.substring(3));
                if (t == null) return;
                int idx = t.folder.channels.indexOf(t) + (zone == 1 ? 1 : 0);
                if (c.folder == t.folder && c.folder.channels.indexOf(c) < idx) idx--;
                Notebook.moveChannel(c, t.folder, idx);
            }
            if (c == channel) lastChannel = c.key();
            for (Notebook.Folder x = c.folder; x != null; x = x.parent) collapsed.remove(x.key());
            flash("Moved “" + c.name + "”", true);
            return;
        }
        if (src.startsWith("nb:folder:")) {
            Notebook.Folder f = folderByDir(src.substring(10));
            if (f == null) return;
            java.nio.file.Path oldDir = f.dir, cur = channel == null ? null : channel.file;
            java.nio.file.Path to;
            if (dst.equals("root")) to = Notebook.moveFolder(f, null, "global", -1);
            else if (dst.startsWith("ch:")) {
                Notebook.Channel t = find(dst.substring(3));
                to = t == null ? null : Notebook.moveFolder(f, t.folder, t.folder.kind, -1);
            } else {
                Notebook.Folder t = folderByDir(dst.substring(7));
                if (t == null) return;
                if (zone == 0) to = Notebook.moveFolder(f, t, t.kind, -1);
                else if (t.parent != null) {
                    int idx = t.parent.children.indexOf(t) + (zone == 1 ? 1 : 0);
                    if (f.parent == t.parent && t.parent.children.indexOf(f) < idx) idx--;
                    to = Notebook.moveFolder(f, t.parent, t.kind, idx);
                } else to = Notebook.moveFolder(f, null, t.kind, -1);
            }
            if (to == null) {
                flash("Can't move the folder there", false);
                return;
            }
            // offenen Chat wiederfinden (Pfade haben sich evtl. geändert)
            channel = null;
            if (cur != null) {
                java.nio.file.Path now = cur.startsWith(oldDir) ? to.resolve(oldDir.relativize(cur)) : cur;
                for (Notebook.Folder x : Notebook.allFolders()) for (Notebook.Channel c : x.channels) if (c.file.equals(now)) channel = c;
            }
            lastChannel = channel == null ? null : channel.key();
            flash("Moved “" + f.name + "”", true);
        }
    }

    private boolean notesDrag(double vx, double vy) {
        if (pressId == null) return false;
        if (!dragActive && Math.hypot(vx - pressX, vy - pressY) > 6) {
            dragActive = true;
            if (pressId.startsWith("msg:")) msgSel.add(pressId.substring(4));
        }
        if (!dragActive) return true;
        dragX = vx;
        dragY = vy;
        updateDrop(vx, vy);
        markDirty();
        return true;
    }

    private boolean notesRelease(boolean alt) {
        if (pressId == null) return false;
        String p = pressId;
        boolean was = dragActive;
        try {
            if (was) finishDrop(alt);
            else if (p.startsWith("nb:folder:")) onAction(p);
            else if (p.startsWith("msg:") && pressPlain) msgSel.clear(); // einfacher Klick hebt die Auswahl auf
        } finally {
            // vorübergehend geöffnete Ordner: offen lassen, wenn dort abgelegt wurde – sonst wieder zu
            String landed = dropId == null ? null : dropId.startsWith("folder:") ? dropId.substring(7) : dropId.startsWith("ch:") ? dropId.substring(3) : null;
            for (String t : tempOpened) if (!was || !pathInside(landed, t)) collapsed.add(t);
            tempOpened.clear();
            hoverFold = null;
            pressId = null;
            dropId = null;
            dragActive = false;
            markDirty();
        }
        return was || p.startsWith("nb:folder:");
    }

    // ---------- Suche mit Filtern

    static final String[][] FILTERS = {
            {"has:image", "Images"}, {"has:sketch", "Sketches"}, {"has:table", "Tables"}, {"has:coords", "Coords"}, {"has:todo", "To-dos"}, {"is:open", "Open to-dos"},
            {"is:pinned", "Pinned"}, {"date:today", "Today"}, {"after:-7d", "7 days"}, {"after:-30d", "30 days"}, {"in:here", "This chat"}};

    private boolean hasFilter(String token) {
        for (String w : nsearch.text.strip().split("\\s+")) if (w.equalsIgnoreCase(token)) return true;
        return false;
    }

    private void toggleFilter(String token) {
        String t = nsearch.text.strip();
        if (hasFilter(token)) {
            StringBuilder sb = new StringBuilder();
            for (String w : t.split("\\s+")) if (!w.equalsIgnoreCase(token) && !w.isEmpty()) sb.append(sb.length() > 0 ? " " : "").append(w);
            t = sb.toString();
        } else {
            // Zeit-Chips schließen sich gegenseitig aus
            if (token.startsWith("date:") || token.startsWith("after:")) {
                StringBuilder sb = new StringBuilder();
                for (String w : t.split("\\s+")) if (!w.isEmpty() && !w.toLowerCase(Locale.ROOT).startsWith("date:") && !w.toLowerCase(Locale.ROOT).startsWith("after:")) sb.append(sb.length() > 0 ? " " : "").append(w);
                t = sb.toString();
            }
            t = (t.isEmpty() ? "" : t + " ") + token;
        }
        nsearch.setText(t + (t.isEmpty() ? "" : " "));
        nsearch.caret = nsearch.anchor = nsearch.text.length();
    }

    /** Eine Suchanfrage: freie Wörter + Filter. */
    private final class Search {
        final List<String> words = new ArrayList<>();
        boolean img, table, coords, todo, open, pinned, sketch;
        Long after, before; // Millisekunden
        int hourFrom = -1, hourTo = -1;
        Integer nx, nz;
        int nr = 150;
        String in, from, item;
        boolean inHere;

        Search(String q) {
            ZoneId zone = ZoneId.systemDefault();
            for (String w : q.split("\\s+")) {
                if (w.isEmpty()) continue;
                String l = w.toLowerCase(Locale.ROOT);
                int c = l.indexOf(':');
                String k = c > 0 ? l.substring(0, c) : "", v = c > 0 ? w.substring(c + 1) : "";
                try {
                    switch (k) {
                        case "has" -> {
                            switch (v.toLowerCase(Locale.ROOT)) {
                                case "image", "img", "screenshot", "shot" -> img = true;
                                case "table" -> table = true;
                                case "sketch", "drawing" -> sketch = true;
                                case "coords", "pos", "coordinates" -> coords = true;
                                case "todo", "todos", "checkbox" -> todo = true;
                                default -> words.add(l);
                            }
                        }
                        case "is" -> {
                            switch (v.toLowerCase(Locale.ROOT)) {
                                case "pinned" -> pinned = true;
                                case "open", "todo" -> open = true;
                                default -> words.add(l);
                            }
                        }
                        case "after" -> after = dayStart(v, zone);
                        case "before" -> before = dayStart(v, zone);
                        case "date" -> {
                            after = dayStart(v, zone);
                            before = after + 86_400_000L;
                        }
                        case "time" -> {
                            String[] p = v.split("-");
                            hourFrom = Integer.parseInt(p[0].split(":")[0]);
                            hourTo = p.length > 1 ? Integer.parseInt(p[1].split(":")[0]) : hourFrom + 1;
                        }
                        case "near" -> {
                            String[] p = v.split(",");
                            nx = Integer.parseInt(p[0].strip());
                            nz = Integer.parseInt(p[1].strip());
                            if (p.length >= 3) nr = Integer.parseInt(p[2].strip());
                        }
                        case "in" -> {
                            if (v.equalsIgnoreCase("here")) inHere = true;
                            else in = v.toLowerCase(Locale.ROOT).replace('_', ' ');
                        }
                        case "from" -> from = v.toLowerCase(Locale.ROOT);
                        case "item" -> item = v.toLowerCase(Locale.ROOT).replace("minecraft:", "");
                        default -> words.add(l);
                    }
                } catch (Exception ex) {
                    words.add(l);
                }
            }
        }

        private Long dayStart(String v, ZoneId zone) {
            v = v.toLowerCase(Locale.ROOT);
            LocalDate d;
            if (v.equals("today")) d = LocalDate.now(zone);
            else if (v.equals("yesterday")) d = LocalDate.now(zone).minusDays(1);
            else if (v.matches("-\\d+d")) d = LocalDate.now(zone).minusDays(Long.parseLong(v.substring(1, v.length() - 1)));
            else d = LocalDate.parse(v);
            return d.atStartOfDay(zone).toInstant().toEpochMilli();
        }

        boolean matches(Notebook.Entry e, Notebook.Channel c, Notebook.Folder f) {
            if (img && e.shot == null) return false;
            if (table && e.table == null) return false;
            if (sketch && e.sketch == null) return false;
            if (coords && !e.hasPos()) return false;
            if (todo && !e.hasTodo()) return false;
            if (open && !e.hasOpenTodo()) return false;
            if (pinned && !e.pinned) return false;
            if (after != null && e.time < after) return false;
            if (before != null && e.time >= before) return false;
            if (hourFrom >= 0) {
                int h = java.time.Instant.ofEpochMilli(e.time).atZone(ZoneId.systemDefault()).getHour();
                boolean ok = hourFrom <= hourTo ? h >= hourFrom && h < hourTo : h >= hourFrom || h < hourTo;
                if (!ok) return false;
            }
            if (nx != null) {
                if (!e.hasPos()) return false;
                double dx = e.x - nx, dz = e.z - nz;
                if (dx * dx + dz * dz > (double) nr * nr) return false;
            }
            if (inHere && c != channel) return false;
            if (in != null) {
                boolean ok = c.name.toLowerCase(Locale.ROOT).contains(in);
                for (Notebook.Folder x = f; x != null && !ok; x = x.parent) ok = x.name.toLowerCase(Locale.ROOT).contains(in);
                if (!ok) return false;
            }
            if (from != null && (e.author == null || !e.author.toLowerCase(Locale.ROOT).contains(from))) return false;
            if (item != null && !e.text.toLowerCase(Locale.ROOT).matches("(?s).*:(minecraft:)?(mob:)?" + java.util.regex.Pattern.quote(item) + "\\b.*")) return false;
            if (!words.isEmpty()) {
                StringBuilder hay = new StringBuilder(e.text).append(' ').append(RichText.plain(e.text, RESOLVER)).append(' ');
                if (e.hasPos()) hay.append(e.x).append(' ').append(e.y).append(' ').append(e.z).append(' ').append(posText(e)).append(' ');
                if (e.biome != null) hay.append(e.biome.replace('_', ' ')).append(' ');
                if (e.table != null) for (List<String> row : e.table) for (String cell : row) hay.append(cell).append(' ');
                hay.append(c.name).append(' ').append(f.name);
                String h = hay.toString().toLowerCase(Locale.ROOT);
                for (String w : words) if (!h.contains(w)) return false;
            }
            return true;
        }
    }

    /** n-te Checkbox im Text umschalten. */
    private static String toggleCheck(String text, int ord) {
        java.util.regex.Matcher m = RichText.CHECK_ANY.matcher(text);
        int i = 0;
        while (m.find()) {
            if (i++ == ord) {
                boolean on = m.group(1) != null && !m.group(1).equals(" ");
                return text.substring(0, m.start()) + (on ? "[ ]" : "[x]") + text.substring(m.end());
            }
        }
        return text;
    }

    // ---------- Tabellen

    /** Ziehen eines Tabellenrands: {id, Spalte?, Index, Start-Mausposition, Größen beim Start}. */
    private Object[] tResize;

    private void tableResize(double vx, double vy) {
        Notebook.Entry e = tableEntry((String) tResize[0]);
        if (e == null) return;
        boolean col = (boolean) tResize[1];
        int idx = (int) tResize[2];
        double start = (double) tResize[3];
        double[] sizes = (double[]) tResize[4];
        double v = Math.round(sizes[idx] + (col ? vx : vy) - start);
        List<Double> list = new ArrayList<>();
        for (double d : sizes) list.add(col ? d : 0.0);
        if (col) {
            list.set(idx, Math.max(50, Math.min(900, v)));
            e.colW = list;
        } else {
            if (e.rowH != null) for (int i = 0; i < Math.min(list.size(), e.rowH.size()); i++) list.set(i, e.rowH.get(i));
            list.set(idx, Math.max(32, Math.min(600, v)));
            e.rowH = list;
        }
        markDirty();
    }

    private final TextField cellTf = new TextField("", "", 400);
    private String cellEntry;
    private int cellR = -1, cellC = -1;
    private boolean tablePick;
    // Koordinaten mitten im Text
    private boolean coordOpen;
    private String coordDim = "overworld", coordError;
    private final TextField cpX = new TextField("", "0", 9), cpY = new TextField("", "64", 6), cpZ = new TextField("", "0", 9);
    /** Cursor im Eingabefeld, als das Menü aufging (dort wird eingefügt) */
    private int coordCaret;

    private Notebook.Entry tableEntry(String id) {
        Object[] f = findEntry(id);
        return f == null ? null : (Notebook.Entry) f[1];
    }

    private Notebook.Channel tableChannel(String id) {
        Object[] f = findEntry(id);
        return f == null ? null : (Notebook.Channel) f[0];
    }

    private static int tableCols(Notebook.Entry e) {
        int n = 1;
        for (List<String> r : e.table) n = Math.max(n, r.size());
        return n;
    }

    private static void padTable(Notebook.Entry e) {
        int n = tableCols(e);
        for (List<String> r : e.table) while (r.size() < n) r.add("");
    }

    /** Bearbeitete Zelle übernehmen (true = es gab eine). */
    private boolean commitCell() {
        if (cellEntry == null) return false;
        Notebook.Entry e = tableEntry(cellEntry);
        if (e != null && e.table != null && cellR < e.table.size()) {
            padTable(e);
            List<String> row = e.table.get(cellR);
            if (cellC < row.size() && !row.get(cellC).equals(cellTf.text)) {
                row.set(cellC, cellTf.text);
                Notebook.save(tableChannel(cellEntry));
            }
        }
        return true;
    }

    private void editCell(String id, int r, int c) {
        commitCell();
        Notebook.Entry e = tableEntry(id);
        if (e == null || e.table == null) {
            cellEntry = null;
            return;
        }
        padTable(e);
        r = Math.max(0, Math.min(e.table.size() - 1, r));
        c = Math.max(0, Math.min(tableCols(e) - 1, c));
        cellEntry = id;
        cellR = r;
        cellC = c;
        cellTf.setText(e.table.get(r).get(c));
        cellTf.selectAll();
        focus(cellTf);
        markDirty();
    }

    private void stopCell() {
        commitCell();
        cellEntry = null;
        cellR = cellC = -1;
        if (focusedField == cellTf) focus(null);
        markDirty();
    }

    private void createTable(int rows, int cols) {
        if (channel == null) return;
        String text = compose.text.strip();
        Notebook.Entry e = Notebook.add(channel, text, false);
        e.author = Minecraft.getInstance().getUser().getName();
        e.table = new ArrayList<>();
        for (int r = 0; r < rows; r++) {
            List<String> row = new ArrayList<>();
            for (int c = 0; c < cols; c++) row.add("");
            e.table.add(row);
        }
        Notebook.save(channel);
        compose.setText("");
        nbScroll = 0;
        editCell(e.id, 0, 0);
    }

    private void tableOp(String op, String id, int r, int c) {
        commitCell();
        Notebook.Entry e = tableEntry(id);
        if (e == null || e.table == null) return;
        padTable(e);
        int n = tableCols(e);
        switch (op) {
            case "rowabove", "rowbelow", "addrow" -> {
                List<String> row = new ArrayList<>();
                for (int i = 0; i < n; i++) row.add("");
                int at = op.equals("addrow") ? e.table.size() : op.equals("rowabove") ? r : r + 1;
                e.table.add(at, row);
                if (e.rowH != null && at <= e.rowH.size()) e.rowH.add(at, 0.0);
            }
            case "delrow" -> {
                if (e.table.size() > 1) {
                    e.table.remove(r);
                    if (e.rowH != null && r < e.rowH.size()) e.rowH.remove(r);
                }
            }
            case "colleft", "colright", "addcol" -> {
                if (n >= 12) {
                    flash("Tables can have up to 12 columns", false);
                    return;
                }
                int at = op.equals("addcol") ? n : op.equals("colleft") ? c : c + 1;
                for (List<String> row : e.table) row.add(Math.min(at, row.size()), "");
                if (e.colW != null && at <= e.colW.size()) e.colW.add(at, 0.0);
            }
            case "delcol" -> {
                if (n > 1) {
                    for (List<String> row : e.table) if (c < row.size()) row.remove(c);
                    if (e.colW != null && c < e.colW.size()) e.colW.remove(c);
                }
            }
            case "deltable" -> {
                e.table = null;
                if (e.text.isBlank() && e.shot == null) tableChannel(id).entries.remove(e);
            }
            default -> {
            }
        }
        if (cellEntry != null && cellEntry.equals(id)) {
            cellEntry = null;
            cellR = cellC = -1;
            if (focusedField == cellTf) focus(null);
        }
        Notebook.save(tableChannel(id) != null ? tableChannel(id) : channel);
        markDirty();
    }

    // ---------- Skizzen

    private Sketches.Sketch skEdit;
    private Sketches.Stroke skLive;
    private boolean skErasing, skConfirmClear, skReturnAttach, pickSketch;
    private String skReturnNote, skTool = "pen";
    private int skColor, skWidth = 1;
    private double skScroll;
    private double[] skHover, skTextAt;
    private final List<String> nbSketches = new ArrayList<>();
    private final java.util.ArrayDeque<List<Sketches.Stroke>> skUndo = new java.util.ArrayDeque<>(), skRedo = new java.util.ArrayDeque<>();
    private final TextField skName = new TextField("", "Untitled sketch", 60), skText = new TextField("", "Type text…", 120);

    private Sketches.Sketch newSketch() {
        String name = "Sketch " + java.time.LocalDate.now().format(DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH));
        String[] h = noteHere();
        if (h != null) name = h[2] + " – " + name;
        return Sketches.create(name);
    }

    private void openSketch(Sketches.Sketch k) {
        skEdit = k;
        skUndo.clear();
        skRedo.clear();
        skLive = null;
        skTextAt = null;
        skConfirmClear = false;
        skName.setText(k.name);
        section = "sketches";
        viewIndex = -1;
        focus(null);
        markDirty();
    }

    /** Editor schließen; attach: an die Nachricht anhängen und zurück zu den Notizen. */
    private void closeSketch(boolean done) {
        if (skEdit == null) return;
        commitSkText();
        if (!skName.text.isBlank()) skEdit.name = skName.text.strip();
        Sketches.save(skEdit);
        Sketches.Sketch k = skEdit;
        skEdit = null;
        skLive = null;
        if (skReturnAttach) {
            skReturnAttach = false;
            if (done && !k.strokes.isEmpty()) nbSketches.add(k.id);
            section = "notes";
            focus(compose);
        } else if (skReturnNote != null) {
            section = "notes";
            nbScrollTo = skReturnNote;
            nbFlashId = skReturnNote;
            nbFlashAt = System.currentTimeMillis();
        }
        skReturnNote = null;
        markDirty();
    }

    private void skPush() {
        List<Sketches.Stroke> snap = new ArrayList<>();
        for (Sketches.Stroke s : skEdit.strokes) snap.add(s.copy());
        skUndo.push(snap);
        while (skUndo.size() > 100) skUndo.removeLast();
        skRedo.clear();
    }

    private void skUndoRedo(boolean redo) {
        java.util.ArrayDeque<List<Sketches.Stroke>> from = redo ? skRedo : skUndo, to = redo ? skUndo : skRedo;
        if (skEdit == null || from.isEmpty()) return;
        List<Sketches.Stroke> cur = new ArrayList<>();
        for (Sketches.Stroke s : skEdit.strokes) cur.add(s.copy());
        to.push(cur);
        skEdit.strokes = from.pop();
        Sketches.save(skEdit);
        markDirty();
    }

    private void commitSkText() {
        if (skTextAt == null || skEdit == null) return;
        String t = skText.text.strip();
        if (!t.isEmpty()) {
            skPush();
            Sketches.Stroke s = new Sketches.Stroke();
            s.tool = "text";
            s.color = Sketches.COLORS[skColor];
            s.width = Sketches.WIDTHS[skWidth];
            s.text = t;
            s.pts = new double[]{skTextAt[0], skTextAt[1]};
            skEdit.strokes.add(s);
            Sketches.save(skEdit);
        }
        skTextAt = null;
        if (focusedField == skText) focus(null);
        markDirty();
    }

    private void skAction(String a) {
        int c = a.indexOf(':');
        String k = c > 0 ? a.substring(0, c) : a, r = c > 0 ? a.substring(c + 1) : "";
        if (!k.equals("clear")) skConfirmClear = false;
        switch (k) {
            case "new", "new2" -> openSketch(newSketch());
            case "open" -> {
                Sketches.Sketch s = Sketches.byId(r);
                if (s != null) openSketch(s);
            }
            case "back" -> closeSketch(false);
            case "done" -> closeSketch(true);
            case "tool" -> {
                commitSkText();
                skTool = r;
            }
            case "color" -> skColor = Integer.parseInt(r);
            case "width" -> skWidth = Integer.parseInt(r);
            case "bg" -> {
                if (skEdit != null) {
                    skEdit.bg = skEdit.bg.equals("grid") ? "dots" : skEdit.bg.equals("dots") ? "blank" : "grid";
                    Sketches.save(skEdit);
                }
            }
            case "undo" -> skUndoRedo(false);
            case "redo" -> skUndoRedo(true);
            case "clear" -> {
                if (skEdit == null || skEdit.strokes.isEmpty()) return;
                if (!skConfirmClear) skConfirmClear = true;
                else {
                    skPush();
                    skEdit.strokes = new ArrayList<>();
                    Sketches.save(skEdit);
                    skConfirmClear = false;
                }
            }
            default -> {
            }
        }
        markDirty();
    }

    private SketchView.Model sketchModel() {
        SketchView.Model m = new SketchView.Model();
        m.list = Sketches.all();
        m.scroll = skScroll;
        m.sketch = skEdit;
        m.live = skLive;
        m.name = skName;
        m.text = skText;
        m.textAt = skTextAt;
        m.hover = skHover;
        m.tool = skTool;
        m.color = skColor;
        m.width = skWidth;
        m.canUndo = !skUndo.isEmpty();
        m.canRedo = !skRedo.isEmpty();
        m.confirmClear = skConfirmClear;
        m.doneLabel = skReturnAttach ? "Attach" : "Done";
        return m;
    }

    private String sketchKey() {
        if (!section.equals("sketches")) return "";
        return (skEdit == null ? "-" : skEdit.id + skEdit.version + skEdit.strokes.size() + skEdit.bg) + "|" + (skLive == null ? 0 : skLive.pts.length) + skTool + skColor + skWidth
                + skConfirmClear + skUndo.size() + skRedo.size() + "|" + (skHover == null ? "" : Math.round(skHover[0]) + "," + Math.round(skHover[1])) + "|" + java.util.Arrays.toString(skTextAt)
                + skText.text + skText.caret + skName.text + skName.caret + "|" + skScroll + Sketches.all().size();
    }

    private boolean skPress(double vx, double vy) {
        if (skEdit == null) return false;
        double[] p = SketchView.toCanvas(vx, vy);
        if (p == null) return false;
        commitSkText();
        skConfirmClear = false;
        switch (skTool) {
            case "text" -> {
                skTextAt = p;
                skText.setText("");
                focus(skText);
            }
            case "eraser" -> {
                skPush();
                skErasing = true;
                eraseAt(p);
            }
            default -> {
                skLive = new Sketches.Stroke();
                skLive.tool = skTool;
                skLive.color = Sketches.COLORS[skColor];
                skLive.width = Sketches.WIDTHS[skWidth];
                skLive.pts = new double[]{p[0], p[1], p[0], p[1]};
            }
        }
        markDirty();
        return true;
    }

    private void eraseAt(double[] p) {
        double r = 10 + Sketches.WIDTHS[skWidth] * 2;
        boolean changed = skEdit.strokes.removeIf(s -> Sketches.hits(s, p[0], p[1], r));
        if (changed) {
            skEdit.version++;
            markDirty();
        }
    }

    private boolean skDrag(double vx, double vy) {
        if (skEdit == null || (skLive == null && !skErasing)) return false;
        double[] p = SketchView.toCanvas(vx, vy);
        if (p == null) return true;
        p[0] = Math.max(0, Math.min(Sketches.W, p[0]));
        p[1] = Math.max(0, Math.min(Sketches.H, p[1]));
        skHover = p;
        if (skErasing) {
            eraseAt(p);
            return true;
        }
        boolean free = skLive.tool.equals("pen") || skLive.tool.equals("marker");
        if (free) {
            int n = skLive.pts.length;
            if (Math.hypot(p[0] - skLive.pts[n - 2], p[1] - skLive.pts[n - 1]) < 2.5) return true;
            double[] np = java.util.Arrays.copyOf(skLive.pts, n + 2);
            np[n] = p[0];
            np[n + 1] = p[1];
            skLive.pts = np;
        } else {
            // Shift: gerade Linien / Quadrate / Kreise
            double x0 = skLive.pts[0], y0 = skLive.pts[1], x1 = p[0], y1 = p[1];
            if (hasShiftDown()) {
                if (skLive.tool.equals("line") || skLive.tool.equals("arrow")) {
                    double ang = Math.round(Math.atan2(y1 - y0, x1 - x0) / (Math.PI / 4)) * (Math.PI / 4), len = Math.hypot(x1 - x0, y1 - y0);
                    x1 = x0 + Math.cos(ang) * len;
                    y1 = y0 + Math.sin(ang) * len;
                } else {
                    double d = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
                    x1 = x0 + Math.signum(x1 - x0) * d;
                    y1 = y0 + Math.signum(y1 - y0) * d;
                }
            }
            skLive.pts = new double[]{x0, y0, x1, y1};
        }
        markDirty();
        return true;
    }

    private boolean skShift;

    private boolean hasShiftDown() {
        return skShift;
    }

    private boolean skRelease() {
        if (skErasing) {
            skErasing = false;
            Sketches.save(skEdit);
            markDirty();
            return true;
        }
        if (skLive == null) return false;
        Sketches.Stroke s = skLive;
        skLive = null;
        boolean tiny = s.pts.length == 4 && Math.hypot(s.pts[2] - s.pts[0], s.pts[3] - s.pts[1]) < 3 && !(s.tool.equals("pen") || s.tool.equals("marker"));
        if (!tiny) {
            skPush();
            skEdit.strokes.add(s);
            Sketches.save(skEdit);
        }
        markDirty();
        return true;
    }

    @Override
    public void mouseMoved(double x, double y) {
        super.mouseMoved(x, y);
        if (skEdit != null && section.equals("sketches") && skTool.equals("eraser")) {
            double[] p = SketchView.toCanvas(x * (frame.vw / width), y * (frame.vh / height));
            skHover = p != null && p[0] >= 0 && p[1] >= 0 && p[0] <= Sketches.W && p[1] <= Sketches.H ? p : null;
            markDirty();
        }
    }
}
