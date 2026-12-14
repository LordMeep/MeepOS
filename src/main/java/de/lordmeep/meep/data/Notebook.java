package de.lordmeep.meep.data;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Meep Notes: Ordner (global oder je Welt/Server) mit Chats; jeder Chat ist eine Datei mit Einträgen wie Nachrichten.
 * Alles liegt lesbar in config/meep/notes:
 * <pre>
 * notes/global/&lt;Ordner&gt;/&lt;Chat&gt;.json
 * notes/worlds/&lt;Welt&gt;/&lt;Chat&gt;.json
 * notes/servers/&lt;Server&gt;/&lt;Chat&gt;.json
 * notes/.trash/…            (gelöschte Chats)
 * </pre>
 * Jeder Ordner hat eine folder.json mit Anzeigename, Art und Bereich (z. B. „server:play.example.net“).
 */
public final class Notebook {

    public static final Pattern TAG = Pattern.compile("(?<![\\w#])#([\\p{L}\\p{N}_\\-]{1,32})");

    public static final class Entry {
        public String id, text = "", dim, shot, author, biome, sketch;
        public long time;
        /** Ingame-Tag beim Schreiben (null = unbekannt) */
        public Long day;
        /** Tabelle (erste Zeile = Kopfzeile) oder null */
        public List<List<String>> table;
        /** eigene Spaltenbreiten / Mindest-Zeilenhöhen (null = automatisch) */
        public List<Double> colW, rowH;

        public boolean hasTodo() {
            return text.matches("(?s).*(^|\\n)\\s*\\[( |x|X)?\\]\\s.*");
        }

        public boolean hasOpenTodo() {
            return text.matches("(?s).*(^|\\n)\\s*\\[ ?\\]\\s.*");
        }
        public boolean heading, pinned;
        public Integer x, y, z;

        public boolean hasPos() {
            return x != null && y != null && z != null;
        }

        /** Text ohne #tags (die werden als Chips gezeigt). */
        public String body() {
            // Zeilen bleiben erhalten (Stichpunkte, Checkboxen); nur doppelte Leerzeichen und Ränder weg
            String t = TAG.matcher(text).replaceAll("");
            StringBuilder sb = new StringBuilder();
            String[] lines = t.split("\n", -1);
            for (int i = 0; i < lines.length; i++) {
                String l = lines[i];
                int lead = 0;
                while (lead < l.length() && l.charAt(lead) == ' ') lead++;
                String rest = l.substring(lead).replaceAll(" {2,}", " ").stripTrailing();
                if (i > 0) sb.append('\n');
                sb.append(" ".repeat(lead)).append(rest);
            }
            String out = sb.toString();
            while (out.endsWith("\n")) out = out.substring(0, out.length() - 1);
            return out.isBlank() ? "" : out;
        }

        public List<String> tags() {
            List<String> out = new ArrayList<>();
            Matcher m = TAG.matcher(text);
            while (m.find()) if (!out.contains(m.group(1).toLowerCase(Locale.ROOT))) out.add(m.group(1).toLowerCase(Locale.ROOT));
            return out;
        }
    }

    public static final class Channel {
        public String name;
        public Path file;
        public Folder folder;
        public final List<Entry> entries = new ArrayList<>();
        public long modified;

        /** Eindeutiger Schlüssel: Pfad relativ zu notes/. */
        public String key() {
            return root().relativize(file).toString().replace('\\', '/');
        }
    }

    public static final class Folder {
        public String name, kind = "global", scope = "";
        public Path dir;
        public Folder parent;
        public final List<Folder> children = new ArrayList<>();
        public final List<Channel> channels = new ArrayList<>();
        public long modified;
        /** Eigene Reihenfolge (Datei-/Ordnernamen); was fehlt, kommt alphabetisch dahinter. */
        public final List<String> order = new ArrayList<>();

        public boolean global() {
            return kind.equals("global");
        }

        /** Oberster Ordner (Global-Ordner bzw. der Ordner der Welt/des Servers). */
        public Folder root() {
            Folder f = this;
            while (f.parent != null) f = f.parent;
            return f;
        }

        public String key() {
            return Notebook.root().relativize(dir).toString().replace('\\', '/');
        }

        public int depth() {
            int d = 0;
            for (Folder f = parent; f != null; f = f.parent) d++;
            return d;
        }
    }

    /** Alle Ordner, auch Unterordner. */
    public static List<Folder> allFolders() {
        List<Folder> out = new ArrayList<>();
        for (Folder f : FOLDERS) collect(f, out);
        return out;
    }

    private static void collect(Folder f, List<Folder> out) {
        out.add(f);
        for (Folder c : f.children) collect(c, out);
    }

    private static Path root;
    private static final List<Folder> FOLDERS = new ArrayList<>();

    private Notebook() {
    }

    public static Path root() {
        if (root == null) root = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("meep").resolve("notes");
        return root;
    }

    public static List<Folder> folders() {
        return FOLDERS;
    }

    // ------------------------------------------------------------------ Laden

    public static synchronized void load() {
        FOLDERS.clear();
        for (String kind : new String[]{"global", "worlds", "servers"}) {
            Path base = root().resolve(kind);
            if (!Files.isDirectory(base)) continue;
            try (Stream<Path> s = Files.list(base)) {
                for (Path d : s.filter(Files::isDirectory).toList()) FOLDERS.add(loadFolder(d, kind.equals("global") ? "global" : kind.substring(0, kind.length() - 1), null));
            } catch (Exception e) {
                System.err.println("[Meep] Notizen konnten nicht gelesen werden: " + e);
            }
        }
        FOLDERS.sort(Comparator.comparing((Folder f) -> !f.global()).thenComparing(f -> -f.modified));
    }

    private static Folder loadFolder(Path dir, String kind, Folder parent) {
        Folder f = new Folder();
        f.dir = dir;
        f.kind = kind;
        f.parent = parent;
        if (parent != null) f.scope = parent.scope;
        f.name = dir.getFileName().toString();
        Path meta = dir.resolve("folder.json");
        try {
            if (Files.exists(meta) && Json.parse(Files.readString(meta, StandardCharsets.UTF_8)) instanceof Map<?, ?> m) {
                if (m.get("name") instanceof String n && !n.isBlank()) f.name = n;
                if (parent == null && m.get("scope") instanceof String sc) f.scope = sc;
                if (m.get("order") instanceof List<?> ol) for (Object o : ol) if (o instanceof String os) f.order.add(os);
            }
        } catch (Exception ignored) {
        }
        try (Stream<Path> s = Files.list(dir)) {
            for (Path p : s.filter(p -> p.toString().endsWith(".json") && !p.getFileName().toString().equals("folder.json")).toList()) {
                Channel c = loadChannel(p, f);
                if (c != null) f.channels.add(c);
            }
        } catch (Exception ignored) {
        }
        try (Stream<Path> s = Files.list(dir)) {
            for (Path d : s.filter(Files::isDirectory).toList()) f.children.add(loadFolder(d, kind, f));
        } catch (Exception ignored) {
        }
        sortByOrder(f);
        for (Channel c : f.channels) f.modified = Math.max(f.modified, c.modified);
        for (Folder c : f.children) f.modified = Math.max(f.modified, c.modified);
        return f;
    }

    private static Channel loadChannel(Path p, Folder f) {
        Channel c = new Channel();
        c.file = p;
        c.folder = f;
        String fn = p.getFileName().toString();
        c.name = fn.substring(0, fn.length() - 5);
        try {
            c.modified = Files.getLastModifiedTime(p).toMillis();
            if (Json.parse(Files.readString(p, StandardCharsets.UTF_8)) instanceof Map<?, ?> m) {
                if (m.get("name") instanceof String n && !n.isBlank()) c.name = n;
                if (m.get("entries") instanceof List<?> l) {
                    for (Object o : l) {
                        if (!(o instanceof Map<?, ?> em)) continue;
                        Entry e = new Entry();
                        e.id = String.valueOf(em.get("id"));
                        e.text = em.get("text") instanceof String t ? t : "";
                        e.time = em.get("time") instanceof Number n ? n.longValue() : 0;
                        e.heading = Boolean.TRUE.equals(em.get("heading"));
                        e.pinned = Boolean.TRUE.equals(em.get("pinned"));
                        if (em.get("pos") instanceof List<?> pos && pos.size() == 3) {
                            e.x = ((Number) pos.get(0)).intValue();
                            e.y = ((Number) pos.get(1)).intValue();
                            e.z = ((Number) pos.get(2)).intValue();
                        }
                        e.dim = em.get("dim") instanceof String d ? d : null;
                        e.shot = em.get("screenshot") instanceof String s ? s : null;
                        e.sketch = em.get("sketch") instanceof String sk ? sk : null;
                        e.author = em.get("author") instanceof String a ? a : null;
                        e.biome = em.get("biome") instanceof String b ? b : null;
                        e.day = em.get("day") instanceof Number dn ? dn.longValue() : null;
                        e.colW = nums(em.get("colW"));
                        e.rowH = nums(em.get("rowH"));
                        if (em.get("table") instanceof List<?> tl) {
                            e.table = new ArrayList<>();
                            for (Object row : tl) {
                                List<String> r = new ArrayList<>();
                                if (row instanceof List<?> rl) for (Object cell : rl) r.add(cell == null ? "" : String.valueOf(cell));
                                e.table.add(r);
                            }
                        }
                        c.entries.add(e);
                    }
                }
            }
        } catch (Exception ex) {
            System.err.println("[Meep] Notiz-Datei defekt: " + p + " – " + ex);
        }
        return c;
    }

    private static List<Double> nums(Object o) {
        if (!(o instanceof List<?> l)) return null;
        List<Double> out = new ArrayList<>();
        for (Object x : l) out.add(x instanceof Number n ? n.doubleValue() : 0.0);
        return out;
    }

    // ------------------------------------------------------------------ Speichern

    public static void save(Channel c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", c.name);
        List<Object> l = new ArrayList<>();
        for (Entry e : c.entries) {
            Map<String, Object> em = new LinkedHashMap<>();
            em.put("id", e.id);
            em.put("time", e.time);
            if (e.author != null) em.put("author", e.author);
            if (e.heading) em.put("heading", true);
            if (e.pinned) em.put("pinned", true);
            em.put("text", e.text);
            if (e.hasPos()) em.put("pos", List.of(e.x, e.y, e.z));
            if (e.dim != null) em.put("dim", e.dim);
            if (e.shot != null) em.put("screenshot", e.shot);
            if (e.sketch != null) em.put("sketch", e.sketch);
            if (e.biome != null) em.put("biome", e.biome);
            if (e.day != null) em.put("day", e.day);
            if (e.table != null) {
                List<Object> tl = new ArrayList<>();
                for (List<String> row : e.table) tl.add(new ArrayList<Object>(row));
                em.put("table", tl);
                if (e.colW != null) em.put("colW", new ArrayList<Object>(e.colW));
                if (e.rowH != null) em.put("rowH", new ArrayList<Object>(e.rowH));
            }
            l.add(em);
        }
        m.put("entries", l);
        try {
            Files.createDirectories(c.file.getParent());
            Files.writeString(c.file, Json.write(m), StandardCharsets.UTF_8);
            c.modified = System.currentTimeMillis();
            for (Folder f = c.folder; f != null; f = f.parent) f.modified = Math.max(f.modified, c.modified);
        } catch (Exception e) {
            System.err.println("[Meep] Notiz konnte nicht gespeichert werden: " + e);
        }
    }

    private static void saveFolderMeta(Folder f) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", f.name);
        m.put("kind", f.kind);
        if (f.parent == null && !f.scope.isEmpty()) m.put("scope", f.scope);
        if (!f.order.isEmpty()) m.put("order", new ArrayList<>(f.order));
        try {
            Files.createDirectories(f.dir);
            Files.writeString(f.dir.resolve("folder.json"), Json.write(m), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ Ändern

    static String safe(String name) {
        String s = name.replaceAll("[\\\\/:*?\"<>|\\x00-\\x1f]", "_").strip();
        if (s.isEmpty()) s = "Untitled";
        return s.length() > 60 ? s.substring(0, 60) : s;
    }

    private static Path unique(Path dir, String base, String ext) {
        Path p = dir.resolve(base + ext);
        for (int i = 2; Files.exists(p); i++) p = dir.resolve(base + " " + i + ext);
        return p;
    }

    /** Ordner für eine Welt/einen Server (anlegen, falls es ihn noch nicht gibt). */
    public static Folder folderFor(String kind, String scope, String name) {
        for (Folder f : FOLDERS) if (f.kind.equals(kind) && f.scope.equals(scope)) return f;
        Folder f = new Folder();
        f.kind = kind;
        f.scope = scope;
        f.name = name;
        f.dir = unique(root().resolve(kind + "s"), safe(name), "");
        saveFolderMeta(f);
        FOLDERS.add(f);
        return f;
    }

    public static Folder newGlobalFolder(String name) {
        Folder f = new Folder();
        f.name = name;
        f.dir = unique(root().resolve("global"), safe(name), "");
        saveFolderMeta(f);
        FOLDERS.add(0, f);
        return f;
    }

    /** Unterordner anlegen. */
    public static Folder newSubfolder(Folder parent, String name) {
        Folder f = new Folder();
        f.name = name;
        f.kind = parent.kind;
        f.scope = parent.scope;
        f.parent = parent;
        f.dir = unique(parent.dir, safe(name), "");
        saveFolderMeta(f);
        parent.children.add(f);
        return f;
    }

    public static Channel newChannel(Folder f, String name) {
        Channel c = new Channel();
        c.folder = f;
        c.name = name;
        c.file = unique(f.dir, safe(name), ".json");
        save(c);
        f.channels.add(c);
        return c;
    }

    public static void renameChannel(Channel c, String name) {
        name = name.strip();
        if (name.isEmpty() || name.equals(c.name)) return;
        Path target = unique(c.folder.dir, safe(name), ".json");
        try {
            Files.move(c.file, target);
            c.file = target;
        } catch (Exception ignored) {
        }
        c.name = name;
        save(c);
    }

    public static void renameFolder(Folder f, String name) {
        name = name.strip();
        if (name.isEmpty()) return;
        f.name = name;
        saveFolderMeta(f);
    }

    /** Chat in den Papierkorb (notes/.trash) verschieben. */
    public static boolean trash(Channel c) {
        try {
            Path dir = root().resolve(".trash").resolve(c.folder.key());
            Files.createDirectories(dir);
            Files.move(c.file, unique(dir, c.file.getFileName().toString().replaceAll("\\.json$", ""), ".json"), StandardCopyOption.ATOMIC_MOVE);
            c.folder.channels.remove(c);
            return true;
        } catch (Exception e) {
            try {
                Path dir = root().resolve(".trash").resolve(c.folder.key());
                Files.move(c.file, unique(dir, c.file.getFileName().toString().replaceAll("\\.json$", ""), ".json"));
                c.folder.channels.remove(c);
                return true;
            } catch (Exception e2) {
                return false;
            }
        }
    }

    /** Leeren Ordner entfernen (nur wenn keine Chats mehr drin sind). */
    public static boolean trashFolder(Folder f) {
        for (Folder sub : new ArrayList<>(f.children)) if (!trashFolder(sub)) return false;
        for (Channel c : new ArrayList<>(f.channels)) if (!trash(c)) return false;
        try {
            Path dir = root().resolve(".trash").resolve(f.key());
            Files.createDirectories(dir);
            Path meta = f.dir.resolve("folder.json");
            if (Files.exists(meta)) Files.move(meta, dir.resolve("folder.json"), StandardCopyOption.REPLACE_EXISTING);
            Files.deleteIfExists(f.dir);
        } catch (Exception ignored) {
        }
        if (f.parent != null) f.parent.children.remove(f);
        else FOLDERS.remove(f);
        return true;
    }

    public static int trashCount() {
        Path t = root().resolve(".trash");
        if (!Files.isDirectory(t)) return 0;
        try (Stream<Path> s = Files.walk(t)) {
            return (int) s.filter(p -> p.toString().endsWith(".json") && !p.getFileName().toString().equals("folder.json")).count();
        } catch (Exception e) {
            return 0;
        }
    }

    public static Entry add(Channel c, String text, boolean heading) {
        Entry e = new Entry();
        e.id = Long.toString(System.currentTimeMillis(), 36) + Integer.toString((int) (Math.random() * 1296), 36);
        e.time = System.currentTimeMillis();
        e.text = text;
        e.heading = heading;
        c.entries.add(e);
        return e;
    }

    // ------------------------------------------------------------------ Reihenfolge & Verschieben

    private static int rank(Folder f, String fileName) {
        int i = f.order.indexOf(fileName);
        return i < 0 ? Integer.MAX_VALUE : i;
    }

    private static void sortByOrder(Folder f) {
        f.channels.sort(Comparator.comparingInt((Channel c) -> rank(f, c.file.getFileName().toString())).thenComparing(c -> c.name.toLowerCase(Locale.ROOT)));
        f.children.sort(Comparator.comparingInt((Folder c) -> rank(f, c.dir.getFileName().toString())).thenComparing(c -> c.name.toLowerCase(Locale.ROOT)));
    }

    /** Aktuelle Reihenfolge der Unterordner und Chats in folder.json festhalten. */
    public static void saveOrder(Folder f) {
        f.order.clear();
        for (Folder c : f.children) f.order.add(c.dir.getFileName().toString());
        for (Channel c : f.channels) f.order.add(c.file.getFileName().toString());
        saveFolderMeta(f);
    }

    /** Chat in einen Ordner verschieben; index = Position dort (-1 = ans Ende). */
    public static boolean moveChannel(Channel c, Folder target, int index) {
        if (c.folder != target) {
            Path to = unique(target.dir, c.file.getFileName().toString().replaceAll("\\.json$", ""), ".json");
            try {
                Files.createDirectories(target.dir);
                Files.move(c.file, to);
            } catch (Exception e) {
                System.err.println("[Meep] Chat konnte nicht verschoben werden: " + e);
                return false;
            }
            Folder from = c.folder;
            from.channels.remove(c);
            saveOrder(from);
            c.file = to;
            c.folder = target;
        } else target.channels.remove(c);
        if (index < 0 || index > target.channels.size()) target.channels.add(c);
        else target.channels.add(index, c);
        saveOrder(target);
        return true;
    }

    public static boolean isInside(Folder f, Folder maybeAncestor) {
        for (Folder x = f; x != null; x = x.parent) if (x == maybeAncestor) return true;
        return false;
    }

    /**
     * Ordner verschieben. newParent == null: wird ein eigener Ordner ganz oben im Bereich {@code kind} ("global", "world", "server").
     * index = Position unter den Geschwistern (-1 = ans Ende). Danach wird alles neu eingelesen.
     * @return neuer Pfad des Ordners oder null
     */
    public static Path moveFolder(Folder f, Folder newParent, String kind, int index) {
        if (newParent != null && isInside(newParent, f)) return null; // nicht in sich selbst
        Path base = newParent != null ? newParent.dir : root().resolve(kind.equals("global") ? "global" : kind + "s");
        Path to = f.dir.getParent().equals(base) ? f.dir : unique(base, f.dir.getFileName().toString(), "");
        try {
            if (!to.equals(f.dir)) {
                Files.createDirectories(base);
                Files.move(f.dir, to);
            }
        } catch (Exception e) {
            System.err.println("[Meep] Ordner konnte nicht verschoben werden: " + e);
            return null;
        }
        Folder oldParent = f.parent;
        if (oldParent != null) {
            oldParent.children.remove(f);
            saveOrder(oldParent);
        }
        if (newParent != null) {
            newParent.children.remove(f);
            f.dir = to;
            if (index < 0 || index > newParent.children.size()) newParent.children.add(f);
            else newParent.children.add(index, f);
            saveOrder(newParent);
        } else {
            // oberster Ordner: Art und Bereich festhalten
            f.dir = to;
            f.parent = null;
            f.kind = kind;
            saveFolderMeta(f);
        }
        load();
        return to;
    }

    /** Nachrichten in einen anderen Chat verschieben oder kopieren. */
    public static void moveEntries(List<Entry> entries, Channel from, Channel to, boolean copy) {
        for (Entry e : entries) {
            Entry n = e;
            if (copy) {
                n = new Entry();
                n.id = Long.toString(System.currentTimeMillis(), 36) + Integer.toString((int) (Math.random() * 46656), 36);
                n.text = e.text;
                n.dim = e.dim;
                n.shot = e.shot;
                n.sketch = e.sketch;
                n.biome = e.biome;
                n.day = e.day;
                if (e.colW != null) n.colW = new ArrayList<>(e.colW);
                if (e.rowH != null) n.rowH = new ArrayList<>(e.rowH);
                if (e.table != null) {
                    n.table = new ArrayList<>();
                    for (List<String> row : e.table) n.table.add(new ArrayList<>(row));
                }
                n.author = e.author;
                n.time = e.time;
                n.heading = e.heading;
                n.pinned = e.pinned;
                n.x = e.x;
                n.y = e.y;
                n.z = e.z;
            } else from.entries.remove(e);
            to.entries.add(n);
        }
        to.entries.sort(Comparator.comparingLong(e -> e.time));
        if (!copy) save(from);
        save(to);
    }

    public static int total() {
        int n = 0;
        for (Folder f : allFolders()) for (Channel c : f.channels) n += c.entries.size();
        return n;
    }
}
