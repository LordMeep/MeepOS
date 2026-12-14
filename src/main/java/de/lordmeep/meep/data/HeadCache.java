package de.lordmeep.meep.data;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

/**
 * Köpfe (Gesicht + Hut-Ebene, 8×8) von Minecraft-Skins für Avatare. Lädt im Hintergrund über die
 * offiziellen Mojang-Dienste und merkt sie sich auf der Platte (config/meep/heads, 3 Tage).
 * Solange nichts da ist, zeichnen die Avatare weiter den Anfangsbuchstaben.
 */
public final class HeadCache {

    private static final Map<String, BufferedImage> MEM = new ConcurrentHashMap<>();
    private static final Set<String> PENDING = ConcurrentHashMap.newKeySet(), FAILED = ConcurrentHashMap.newKeySet();
    private static final long MAX_AGE = Duration.ofDays(3).toMillis();
    private static final Pattern ID = Pattern.compile("\"id\"\\s*:\\s*\"([0-9a-fA-F]{32})\"");
    private static final Pattern VALUE = Pattern.compile("\"value\"\\s*:\\s*\"([A-Za-z0-9+/=]+)\"");
    private static final Pattern URL = Pattern.compile("\"SKIN\"\\s*:\\s*\\{[^}]*?\"url\"\\s*:\\s*\"(https?://[^\"]+)\"");
    private static HttpClient http;

    /** Wird erhöht, sobald ein neuer Kopf geladen ist – Screens zeichnen dann neu. */
    public static volatile int version;

    private HeadCache() {
    }

    /** Kopf für eine UUID (mit oder ohne Bindestriche) oder – wenn keine – für einen Spielernamen. null = (noch) keiner. */
    public static BufferedImage get(String uuid, String name) {
        String id = uuid == null ? null : uuid.replace("-", "").toLowerCase(Locale.ROOT);
        if (id != null && !id.matches("[0-9a-f]{32}")) id = null;
        if (id == null && (name == null || !name.matches("[A-Za-z0-9_]{2,16}"))) return null;
        String key = id != null ? id : "n_" + name.toLowerCase(Locale.ROOT);
        BufferedImage img = MEM.get(key);
        if (img != null || FAILED.contains(key)) return img;
        if (PENDING.add(key)) {
            String fid = id;
            Thread t = new Thread(() -> load(key, fid, name), "Head loader");
            t.setDaemon(true);
            t.start();
        }
        return null;
    }

    private static Path dir() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("meep").resolve("heads");
    }

    private static void load(String key, String uuid, String name) {
        try {
            Path file = dir().resolve(key + ".png");
            if (Files.exists(file) && System.currentTimeMillis() - Files.getLastModifiedTime(file).toMillis() < MAX_AGE) {
                BufferedImage img = ImageIO.read(file.toFile());
                if (img != null) {
                    done(key, img);
                    return;
                }
            }
            String id = uuid;
            if (id == null) {
                String body = get("https://api.mojang.com/users/profiles/minecraft/" + name);
                Matcher m = body == null ? null : ID.matcher(body);
                if (m == null || !m.find()) throw new IllegalStateException("unknown player");
                id = m.group(1).toLowerCase(Locale.ROOT);
            }
            String prof = get("https://sessionserver.mojang.com/session/minecraft/profile/" + id);
            Matcher v = prof == null ? null : VALUE.matcher(prof);
            if (v == null || !v.find()) throw new IllegalStateException("no profile");
            String tex = new String(Base64.getDecoder().decode(v.group(1)), StandardCharsets.UTF_8);
            Matcher u = URL.matcher(tex);
            if (!u.find()) throw new IllegalStateException("no skin");
            HttpResponse<byte[]> r = client().send(HttpRequest.newBuilder(URI.create(u.group(1))).timeout(Duration.ofSeconds(10)).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            BufferedImage skin = ImageIO.read(new ByteArrayInputStream(r.body()));
            if (skin == null || skin.getWidth() < 64) throw new IllegalStateException("bad skin");
            int s = skin.getWidth() / 64; // HD-Skins
            BufferedImage face = new BufferedImage(8 * s, 8 * s, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = face.createGraphics();
            g.drawImage(skin.getSubimage(8 * s, 8 * s, 8 * s, 8 * s), 0, 0, null);
            g.drawImage(skin.getSubimage(40 * s, 8 * s, 8 * s, 8 * s), 0, 0, null); // Hut-Ebene
            g.dispose();
            Files.createDirectories(dir());
            ImageIO.write(face, "png", file.toFile());
            done(key, face);
        } catch (Throwable e) {
            FAILED.add(key);
        } finally {
            PENDING.remove(key);
        }
    }

    private static void done(String key, BufferedImage img) {
        MEM.put(key, img);
        version++;
    }

    private static synchronized HttpClient client() {
        if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).followRedirects(HttpClient.Redirect.NORMAL).build();
        return http;
    }

    private static String get(String url) throws Exception {
        HttpResponse<String> r = client().send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).build(),
                HttpResponse.BodyHandlers.ofString());
        return r.statusCode() == 200 ? r.body() : null;
    }

    /** Zeichnet den Kopf pixelig scharf in ein abgerundetes Quadrat. */
    public static void draw(Graphics2D g, BufferedImage face, double x, double y, double size, double radius) {
        java.awt.Shape old = g.getClip();
        Object ip = g.getRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION);
        g.clip(new java.awt.geom.RoundRectangle2D.Double(x, y, size, size, radius * 2, radius * 2));
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        java.awt.geom.AffineTransform at = new java.awt.geom.AffineTransform();
        at.translate(x, y);
        at.scale(size / face.getWidth(), size / face.getHeight());
        g.drawImage(face, at, null);
        if (ip != null) g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, ip);
        g.setClip(old);
    }
}
