package de.lordmeep.meep.data;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

/**
 * Screenshots für Meep Notes: Bilder aus screenshots/ plus ihre Stempel (screenshots/.meep/&lt;name&gt;.json, siehe
 * {@link ScreenshotTags}). Vorschaubilder werden einmal verkleinert in .meep/thumbs gespeichert und im Hintergrund geladen.
 */
public final class Shots {

    public static final class Shot {
        public Path file, meta;
        public String name;
        public long taken, size;
        /** "world" oder "server"; place = Welt- bzw. Servername (leer = unbekannt). */
        public String type = "", place = "", address = "", scope = "", dim = "", biome = "", player = "";
        public Long x, y, z;
        public Float yaw, pitch;
        public boolean favorite;
        Map<String, Object> raw = new LinkedHashMap<>();

        public boolean hasPos() {
            return x != null && z != null;
        }

        public String placeOrUnknown() {
            return place == null || place.isBlank() ? "Unknown place" : place;
        }

        /** "overworld" statt "minecraft:overworld", "nether" statt "the_nether". */
        public String dimShort() {
            String d = dim == null ? "" : dim.replace("minecraft:", "");
            return switch (d) {
                case "the_nether" -> "nether";
                case "the_end" -> "end";
                default -> d;
            };
        }

        public String biomeShort() {
            String b = biome == null ? "" : biome.replace("minecraft:", "");
            return b.replace('_', ' ');
        }

        public String coords() {
            return hasPos() ? x + " / " + (y == null ? "?" : y) + " / " + z : "";
        }
    }

    private static final DateTimeFormatter NAME_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss");

    private Shots() {
    }

    public static Path dir() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().resolve("screenshots");
    }

    /** Alle Screenshots, neueste zuerst. */
    public static List<Shot> scan() {
        List<Shot> out = new ArrayList<>();
        Path dir = dir();
        if (!Files.isDirectory(dir)) return out;
        try (Stream<Path> files = Files.list(dir)) {
            for (Path p : (Iterable<Path>) files::iterator) {
                String name = p.getFileName().toString();
                if (!name.toLowerCase().endsWith(".png") || !Files.isRegularFile(p)) continue;
                out.add(read(p));
            }
        } catch (Exception e) {
            System.err.println("[Meep] Screenshots: " + e);
        }
        out.sort((a, b) -> Long.compare(b.taken, a.taken));
        return out;
    }

    /** Einen einzelnen Screenshot lesen (z. B. gerade aufgenommen). */
    public static Shot load(Path p) {
        return read(p);
    }

    private static Shot read(Path p) {
        Shot s = new Shot();
        s.file = p;
        s.name = p.getFileName().toString();
        String base = s.name.substring(0, s.name.length() - 4);
        s.meta = p.getParent().resolve(".meep").resolve(base + ".json");
        try {
            s.size = Files.size(p);
            s.taken = Files.getLastModifiedTime(p).toMillis();
        } catch (Exception ignored) {
        }
        // Zeit aus dem Dateinamen (Minecraft: 2026-12-03_18.31.07.png), falls die Datei verschoben wurde
        try {
            String t = base.length() >= 19 ? base.substring(0, 19) : base;
            s.taken = LocalDateTime.parse(t, NAME_TIME).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        } catch (Exception ignored) {
        }
        if (Files.exists(s.meta)) {
            try {
                if (Json.parse(Files.readString(s.meta, StandardCharsets.UTF_8)) instanceof Map<?, ?> m) {
                    for (Map.Entry<?, ?> e : m.entrySet()) s.raw.put(String.valueOf(e.getKey()), e.getValue());
                    s.type = str(m.get("type"));
                    s.place = s.type.equals("server") ? str(m.get("server")) : str(m.get("world"));
                    s.address = str(m.get("address"));
                    s.scope = str(m.get("scope"));
                    s.dim = str(m.get("dimension"));
                    s.biome = str(m.get("biome"));
                    s.player = str(m.get("player"));
                    s.x = lng(m.get("x"));
                    s.y = lng(m.get("y"));
                    s.z = lng(m.get("z"));
                    s.yaw = flt(m.get("yaw"));
                    s.pitch = flt(m.get("pitch"));
                    s.favorite = Boolean.TRUE.equals(m.get("favorite"));
                    if (m.get("taken") instanceof String t) {
                        try {
                            s.taken = Instant.parse(t).toEpochMilli();
                        } catch (Exception ignored) {
                        }
                    }
                }
            } catch (Exception e) {
                System.err.println("[Meep] Screenshot-Stempel " + s.meta + ": " + e);
            }
        }
        return s;
    }

    private static String str(Object o) {
        return o == null ? "" : String.valueOf(o);
    }

    private static Long lng(Object o) {
        return o instanceof Number n ? n.longValue() : null;
    }

    private static Float flt(Object o) {
        return o instanceof Number n ? n.floatValue() : null;
    }

    private static void writeMeta(Shot s) throws Exception {
        s.raw.put("file", s.name);
        if (!s.raw.containsKey("taken")) s.raw.put("taken", Instant.ofEpochMilli(s.taken).toString());
        if (s.favorite) s.raw.put("favorite", true);
        else s.raw.remove("favorite");
        Files.createDirectories(s.meta.getParent());
        Files.writeString(s.meta, Json.write(s.raw), StandardCharsets.UTF_8);
    }

    public static void setFavorite(Shot s, boolean fav) {
        s.favorite = fav;
        try {
            writeMeta(s);
        } catch (Exception e) {
            System.err.println("[Meep] Favorit: " + e);
        }
    }

    /** Umbenennen (Bild + Stempel). Liefert eine Fehlermeldung oder null. */
    public static String rename(Shot s, String newBase) {
        String clean = newBase.strip().replaceAll("[\\\\/:*?\"<>|]", "_");
        if (clean.isEmpty()) return "The name can't be empty.";
        Path target = s.file.getParent().resolve(clean + ".png");
        if (Files.exists(target)) return "A screenshot with that name already exists.";
        try {
            Files.move(s.file, target);
            Path newMeta = s.meta.getParent().resolve(clean + ".json");
            if (Files.exists(s.meta)) Files.move(s.meta, newMeta);
            Path thumb = thumbPath(s);
            Files.deleteIfExists(thumb);
            THUMBS.remove(s.file.toString());
            s.file = target;
            s.meta = newMeta;
            s.name = clean + ".png";
            if (!s.raw.containsKey("taken")) s.raw.put("taken", Instant.ofEpochMilli(s.taken).toString());
            writeMeta(s);
            return null;
        } catch (Exception e) {
            return "Couldn't rename: " + e.getMessage();
        }
    }

    /** In screenshots/.meep/trash verschieben (wiederherstellbar). */
    public static String trash(Shot s) {
        try {
            Path trash = dir().resolve(".meep").resolve("trash");
            Files.createDirectories(trash);
            Files.move(s.file, trash.resolve(s.name), StandardCopyOption.REPLACE_EXISTING);
            if (Files.exists(s.meta)) Files.move(s.meta, trash.resolve(s.meta.getFileName()), StandardCopyOption.REPLACE_EXISTING);
            Files.deleteIfExists(thumbPath(s));
            THUMBS.remove(s.file.toString());
            return null;
        } catch (Exception e) {
            return "Couldn't delete: " + e.getMessage();
        }
    }

    // ------------------------------------------------------------------ Bilder

    private static final Map<String, Optional<BufferedImage>> THUMBS = new ConcurrentHashMap<>();
    private static final Map<String, Boolean> LOADING = new ConcurrentHashMap<>();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "Meep screenshots");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static volatile String fullKey;
    private static volatile BufferedImage full;

    private static Path thumbPath(Shot s) {
        return dir().resolve(".meep").resolve("thumbs").resolve(s.name.substring(0, s.name.length() - 4) + ".jpg");
    }

    private static final Map<String, Integer> FAILS = new ConcurrentHashMap<>();

    /** Fehlversuch zählen und kurz warten; true = später erneut versuchen (max. 10× in ~4 s). */
    private static boolean retry(String key) {
        int n = FAILS.merge(key, 1, Integer::sum);
        if (n > 10) return false;
        try {
            Thread.sleep(400);
        } catch (InterruptedException ignored) {
        }
        return true;
    }

    /** Vorschaubild (max. 480 px breit); null, solange es lädt. onLoaded wird danach aufgerufen. */
    public static BufferedImage thumb(Shot s, Runnable onLoaded) {
        String key = s.file.toString();
        Optional<BufferedImage> img = THUMBS.get(key);
        if (img != null) return img.orElse(null);
        if (LOADING.putIfAbsent(key, true) == null) {
            POOL.submit(() -> {
                BufferedImage out = null;
                try {
                    Path tp = thumbPath(s);
                    if (Files.exists(tp) && Files.getLastModifiedTime(tp).toMillis() >= Files.getLastModifiedTime(s.file).toMillis()) {
                        out = ImageIO.read(tp.toFile());
                    }
                    if (out == null) {
                        BufferedImage src = ImageIO.read(s.file.toFile());
                        if (src != null) {
                            out = scale(src, 480);
                            Files.createDirectories(tp.getParent());
                            ImageIO.write(out, "jpg", tp.toFile());
                        }
                    }
                } catch (Throwable e) {
                    System.err.println("[Meep] Vorschau " + s.name + ": " + e);
                }
                if (out == null && retry(key)) { // Datei evtl. noch nicht fertig: gleich nochmal versuchen
                    LOADING.remove(key);
                    return;
                }
                FAILS.remove(key);
                THUMBS.put(key, Optional.ofNullable(out));
                LOADING.remove(key);
                if (onLoaded != null) onLoaded.run();
            });
        }
        return null;
    }

    /** Bild in voller Größe (das zuletzt geöffnete bleibt im Speicher); null, solange es lädt. */
    public static BufferedImage full(Shot s, Runnable onLoaded) {
        String key = s.file.toString();
        if (key.equals(fullKey) && full != null) return full;
        if (LOADING.putIfAbsent("full:" + key, true) == null) {
            POOL.submit(() -> {
                try {
                    BufferedImage img = ImageIO.read(s.file.toFile());
                    if (img != null) {
                        full = img;
                        fullKey = key;
                    }
                } catch (Throwable e) {
                    System.err.println("[Meep] Screenshot " + s.name + ": " + e);
                } finally {
                    LOADING.remove("full:" + key);
                    if (onLoaded != null) onLoaded.run();
                }
            });
        }
        return null;
    }

    private static BufferedImage scale(BufferedImage src, int maxW) {
        if (src.getWidth() <= maxW) return toRgb(src);
        int w = maxW, h = Math.max(1, (int) Math.round(src.getHeight() * (maxW / (double) src.getWidth())));
        // in Schritten halbieren: sieht deutlich besser aus als ein großer Sprung
        BufferedImage cur = toRgb(src);
        while (cur.getWidth() / 2 >= w) cur = resize(cur, cur.getWidth() / 2, cur.getHeight() / 2);
        return resize(cur, w, h);
    }

    private static BufferedImage toRgb(BufferedImage src) {
        if (src.getType() == BufferedImage.TYPE_INT_RGB) return src;
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.dispose();
        return out;
    }

    private static BufferedImage resize(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    // ------------------------------------------------------------------ Stempel

    public static String dateLong(long t) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(t), ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.ENGLISH));
    }

    public static String time(long t) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(t), ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"));
    }

    /** Eine Kopie mit eingebranntem Zeit- und Ortsstempel unten links speichern. Liefert den neuen Pfad oder wirft. */
    /** Kopie mit Stempel in eine temporäre Datei (zum Kopieren in die Zwischenablage). */
    public static Path stampedTemp(Shot s, java.util.function.BiConsumer<Graphics2D, int[]> drawStamp) throws Exception {
        BufferedImage out = stampedImage(s, drawStamp);
        Path t = Files.createTempFile("meep-stamped-", ".png");
        t.toFile().deleteOnExit();
        ImageIO.write(out, "png", t.toFile());
        return t;
    }

    private static BufferedImage stampedImage(Shot s, java.util.function.BiConsumer<Graphics2D, int[]> drawStamp) throws Exception {
        BufferedImage src = ImageIO.read(s.file.toFile());
        if (src == null) throw new IllegalStateException("Couldn't read the image.");
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        drawStamp.accept(g, new int[]{src.getWidth(), src.getHeight()});
        g.dispose();
        return out;
    }

    public static Path saveStamped(Shot s, java.util.function.BiConsumer<Graphics2D, int[]> drawStamp) throws Exception {
        BufferedImage src = ImageIO.read(s.file.toFile());
        if (src == null) throw new IllegalStateException("Couldn't read the image.");
        BufferedImage out = new BufferedImage(src.getWidth(), src.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.drawImage(src, 0, 0, null);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        drawStamp.accept(g, new int[]{src.getWidth(), src.getHeight()});
        g.dispose();
        String base = s.name.substring(0, s.name.length() - 4);
        Path target = s.file.getParent().resolve(base + "_stamped.png");
        int n = 2;
        while (Files.exists(target)) target = s.file.getParent().resolve(base + "_stamped_" + n++ + ".png");
        ImageIO.write(out, "png", target.toFile());
        // Stempel-Daten mitnehmen
        Shot copy = read(target);
        copy.raw.putAll(s.raw);
        copy.raw.remove("favorite");
        copy.raw.put("stamped", true);
        writeMeta(copy);
        return target;
    }
}
