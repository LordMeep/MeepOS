package de.lordmeep.meep.data;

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
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import javax.imageio.ImageIO;

import com.mojang.blaze3d.platform.NativeImage;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/**
 * Kleiderschrank: eigene Skin-Sammlung (config/meep/skins) und die Capes des Kontos.
 * Skins wechseln und Capes an-/ablegen geht über die offizielle Minecraft-API mit dem Konto, mit dem man spielt –
 * genau wie im Launcher. Ohne Aktion des Spielers wird nichts gesendet.
 */
public final class Wardrobe {
    private Wardrobe() {}

    public static final class Skin {
        public String file, name;
        public boolean slim, favorite, main;
        public BufferedImage image;
        public byte[] png;
        public Identifier texture;
        /** Aktueller Skin des Kontos (nicht in der Sammlung gespeichert, bis man ihn sichert). */
        public boolean current;
    }

    public static final class Cape {
        public String id, alias, url;
        public boolean active;
        public BufferedImage image;
        public byte[] png;
        public Identifier texture;
    }

    public static final List<Skin> skins = new ArrayList<>();
    public static final List<Cape> capes = new ArrayList<>();
    public static Skin currentSkin;
    public static volatile boolean profileLoaded, profileLoading;
    public static volatile String profileError;
    /** Zähler: ändert sich, wenn sich etwas geladen hat (für Neuzeichnen). */
    public static volatile int version;
    /** Nach einem Wechsel: diese Texturen im Hauptmenü zeigen, bis Minecraft neu startet. */
    public static Identifier overrideSkin, overrideCape;
    public static boolean overrideSlim, overrideNoCape;

    private static HttpClient http;
    private static int texCounter;

    public static Path dir() {
        return FabricLoader.getInstance().getConfigDir().resolve("meep").resolve("skins");
    }

    private static synchronized HttpClient client() {
        if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).followRedirects(HttpClient.Redirect.NORMAL).build();
        return http;
    }

    // ------------------------------------------------------------------ Sammlung

    public static void loadLibrary() {
        skins.clear();
        try {
            Files.createDirectories(dir());
            Map<String, Object> meta = meta();
            try (var s = Files.list(dir())) {
                s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png")).sorted().forEach(p -> {
                    try {
                        byte[] bytes = Files.readAllBytes(p);
                        BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
                        if (!validSkin(img)) return;
                        Skin sk = new Skin();
                        sk.file = p.getFileName().toString();
                        sk.png = bytes;
                        sk.image = img;
                        Object m = meta.get(sk.file);
                        if (m instanceof Map<?, ?> mm) {
                            sk.name = String.valueOf(mm.get("name"));
                            sk.slim = Boolean.TRUE.equals(mm.get("slim"));
                            sk.favorite = Boolean.TRUE.equals(mm.get("favorite"));
                            sk.main = Boolean.TRUE.equals(mm.get("main"));
                        } else {
                            sk.name = sk.file.substring(0, sk.file.length() - 4);
                            sk.slim = detectSlim(img);
                        }
                        skins.add(sk);
                    } catch (Exception ignored) {
                    }
                });
            }
        } catch (Exception e) {
            System.err.println("[Meep] Skins konnten nicht geladen werden: " + e);
        }
        version++;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> meta() {
        try {
            Path p = dir().resolve("skins.json");
            if (Files.exists(p) && Json.parse(Files.readString(p)) instanceof Map<?, ?> m) return (Map<String, Object>) m;
        } catch (Exception ignored) {
        }
        return new LinkedHashMap<>();
    }

    private static void saveMeta() {
        Map<String, Object> m = new LinkedHashMap<>();
        for (Skin s : skins) {
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("name", s.name);
            e.put("slim", s.slim);
            if (s.favorite) e.put("favorite", true);
            if (s.main) e.put("main", true);
            m.put(s.file, e);
        }
        try {
            Files.writeString(dir().resolve("skins.json"), Json.write(m));
        } catch (Exception e) {
            System.err.println("[Meep] skins.json nicht gespeichert: " + e);
        }
    }

    public static boolean validSkin(BufferedImage img) {
        return img != null && img.getWidth() == 64 && (img.getHeight() == 64 || img.getHeight() == 32);
    }

    /** Schmale Arme: bei 64×64-Skins ist die äußere Spalte des rechten Arms durchsichtig. */
    public static boolean detectSlim(BufferedImage img) {
        if (img == null || img.getHeight() != 64) return false;
        return (img.getRGB(54, 20) >>> 24) == 0 && (img.getRGB(55, 31) >>> 24) == 0;
    }

    private static String safeName(String name) {
        String s = name.replaceAll("[^A-Za-z0-9 _.-]", "").trim();
        return s.isEmpty() ? "skin" : s;
    }

    /** Fügt eine Skin-Datei hinzu. null = ok, sonst Fehlermeldung. */
    public static String addFile(Path p) {
        try {
            byte[] bytes = Files.readAllBytes(p);
            String n = p.getFileName().toString();
            if (n.toLowerCase(Locale.ROOT).endsWith(".png")) n = n.substring(0, n.length() - 4);
            return addBytes(bytes, n, null);
        } catch (Exception e) {
            return "Couldn't read " + p.getFileName();
        }
    }

    public static String addBytes(byte[] bytes, String name, Boolean slim) {
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
            if (!validSkin(img)) return "That's not a Minecraft skin (it must be a 64×64 PNG).";
            Files.createDirectories(dir());
            String base = safeName(name), file = base + ".png";
            for (int i = 2; Files.exists(dir().resolve(file)); i++) file = base + " " + i + ".png";
            Files.write(dir().resolve(file), bytes);
            Skin sk = new Skin();
            sk.file = file;
            sk.name = name;
            sk.png = bytes;
            sk.image = img;
            sk.slim = slim != null ? slim : detectSlim(img);
            skins.add(sk);
            saveMeta();
            version++;
            return null;
        } catch (Exception e) {
            return "Couldn't save the skin: " + e.getMessage();
        }
    }

    public static void remove(Skin s) {
        if (s.main) return; // Hauptskin lässt sich nicht löschen
        skins.remove(s);
        try {
            Files.deleteIfExists(dir().resolve(s.file));
        } catch (Exception ignored) {
        }
        release(s.texture);
        saveMeta();
        version++;
    }

    public static void rename(Skin s, String name) {
        s.name = name.isBlank() ? s.name : name.trim();
        saveMeta();
        version++;
    }

    public static void toggleFavorite(Skin s) {
        s.favorite = !s.favorite;
        saveMeta();
        version++;
    }

    /** Genau ein Hauptskin: lässt sich nicht löschen und wird angelegt, wenn man den getragenen Skin löscht. */
    public static void setMain(Skin s) {
        for (Skin o : skins) o.main = o == s;
        saveMeta();
        version++;
    }

    public static Skin mainSkin() {
        for (Skin s : skins) if (s.main) return s;
        return null;
    }

    /** Gleiche Pixel (Mojang speichert PNGs neu, deshalb kein Byte-Vergleich). */
    public static boolean samePixels(Skin a, Skin b) {
        if (a == null || b == null || a.image == null || b.image == null) return false;
        BufferedImage x = a.image, y = b.image;
        if (x.getWidth() != y.getWidth() || x.getHeight() != y.getHeight()) return false;
        for (int py = 0; py < x.getHeight(); py++)
            for (int px = 0; px < x.getWidth(); px++) {
                int p = x.getRGB(px, py), q = y.getRGB(px, py);
                if ((p >>> 24) == 0 && (q >>> 24) == 0) continue;
                if (p != q) return false;
            }
        return true;
    }

    /** Der gespeicherte Skin, den man gerade trägt (oder null). */
    public static Skin wornSaved() {
        if (currentSkin == null) return null;
        for (Skin s : skins) if (samePixels(s, currentSkin)) return s;
        return null;
    }

    public static void setSlim(Skin s, boolean slim) {
        s.slim = slim;
        if (!s.current) saveMeta();
        version++;
    }

    /** Skin eines anderen Spielers (per Name) in die Sammlung holen. */
    public static CompletableFuture<String> addFromPlayer(String player) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                String body = get("https://api.mojang.com/users/profiles/minecraft/" + player.trim(), null);
                if (body == null) return "No player called \"" + player.trim() + "\".";
                Object o = Json.parse(body);
                if (!(o instanceof Map<?, ?> m) || m.get("id") == null) return "No player called \"" + player.trim() + "\".";
                String prof = get("https://sessionserver.mojang.com/session/minecraft/profile/" + m.get("id"), null);
                String[] skin = skinFromProfile(prof);
                if (skin == null) return player.trim() + " uses a default skin.";
                byte[] png = getBytes(skin[0]);
                String name = String.valueOf(m.get("name"));
                String err = addBytes(png, name, "slim".equals(skin[1]));
                return err;
            } catch (Exception e) {
                return "Couldn't reach Mojang right now.";
            }
        });
    }

    /** {url, "slim"|"classic"} aus einer sessionserver-Antwort. */
    private static String[] skinFromProfile(String prof) {
        if (prof == null) return null;
        if (!(Json.parse(prof) instanceof Map<?, ?> pm) || !(pm.get("properties") instanceof List<?> props)) return null;
        for (Object p : props) {
            if (p instanceof Map<?, ?> pp && "textures".equals(pp.get("name"))) {
                String json = new String(Base64.getDecoder().decode(String.valueOf(pp.get("value"))), StandardCharsets.UTF_8);
                if (Json.parse(json) instanceof Map<?, ?> tm && tm.get("textures") instanceof Map<?, ?> tx && tx.get("SKIN") instanceof Map<?, ?> sk) {
                    boolean slim = sk.get("metadata") instanceof Map<?, ?> md && "slim".equals(md.get("model"));
                    return new String[]{String.valueOf(sk.get("url")), slim ? "slim" : "classic"};
                }
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ Konto (Minecraft-API)

    private static String token() {
        try {
            String t = Minecraft.getInstance().getUser().getAccessToken();
            return t == null || t.isBlank() || t.equals("0") ? null : t;
        } catch (Throwable e) {
            return null;
        }
    }

    /** Aktuellen Skin und die Capes des Kontos laden. */
    public static void loadProfile() {
        if (profileLoading) return;
        profileLoading = true;
        profileError = null;
        CompletableFuture.runAsync(() -> {
            try {
                String tk = token();
                if (tk == null) {
                    profileError = "You're not signed in with a Microsoft account.";
                    return;
                }
                String body = get("https://api.minecraftservices.com/minecraft/profile", tk);
                if (body == null || !(Json.parse(body) instanceof Map<?, ?> m)) {
                    profileError = "Couldn't load your profile from Minecraft right now.";
                    return;
                }
                Skin cur = null;
                if (m.get("skins") instanceof List<?> sl) for (Object o : sl) {
                    if (o instanceof Map<?, ?> s && "ACTIVE".equals(s.get("state"))) {
                        byte[] png = getBytes(String.valueOf(s.get("url")));
                        BufferedImage img = ImageIO.read(new ByteArrayInputStream(png));
                        if (validSkin(img)) {
                            cur = new Skin();
                            cur.current = true;
                            cur.name = "Current skin";
                            cur.png = png;
                            cur.image = img;
                            cur.slim = "SLIM".equalsIgnoreCase(String.valueOf(s.get("variant")));
                        }
                    }
                }
                List<Cape> cl = new ArrayList<>();
                if (m.get("capes") instanceof List<?> cs) for (Object o : cs) {
                    if (o instanceof Map<?, ?> c) {
                        Cape cp = new Cape();
                        cp.id = String.valueOf(c.get("id"));
                        cp.alias = String.valueOf(c.get("alias"));
                        cp.url = String.valueOf(c.get("url"));
                        cp.active = "ACTIVE".equals(c.get("state"));
                        try {
                            cp.png = getBytes(cp.url);
                            cp.image = ImageIO.read(new ByteArrayInputStream(cp.png));
                        } catch (Exception ignored) {
                        }
                        cl.add(cp);
                    }
                }
                Skin fc = cur;
                Minecraft.getInstance().execute(() -> {
                    currentSkin = fc;
                    capes.clear();
                    capes.addAll(cl);
                    profileLoaded = true;
                    version++;
                });
            } catch (Exception e) {
                profileError = "Couldn't load your profile from Minecraft right now.";
            } finally {
                profileLoading = false;
                version++;
            }
        });
    }

    /** Skin hochladen. Liefert null bei Erfolg, sonst eine Fehlermeldung. */
    public static CompletableFuture<String> apply(Skin s) {
        byte[] png = s.png;
        boolean slim = s.slim;
        return CompletableFuture.supplyAsync(() -> {
            String tk = token();
            if (tk == null) return "You're not signed in with a Microsoft account.";
            try {
                String boundary = "----MeepOS" + UUID.randomUUID();
                var out = new java.io.ByteArrayOutputStream();
                String head = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"variant\"\r\n\r\n" + (slim ? "slim" : "classic") + "\r\n"
                        + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"skin.png\"\r\nContent-Type: image/png\r\n\r\n";
                out.write(head.getBytes(StandardCharsets.UTF_8));
                out.write(png);
                out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
                HttpRequest req = HttpRequest.newBuilder(URI.create("https://api.minecraftservices.com/minecraft/profile/skins"))
                        .timeout(Duration.ofSeconds(20)).header("Authorization", "Bearer " + tk)
                        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                        .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build();
                HttpResponse<String> r = client().send(req, HttpResponse.BodyHandlers.ofString());
                if (r.statusCode() == 429) return "Minecraft says: too many changes. Wait a minute and try again.";
                if (r.statusCode() / 100 != 2) return "Minecraft didn't accept the skin (" + r.statusCode() + ").";
                Minecraft.getInstance().execute(() -> {
                    overrideSkin = textureFor(s);
                    overrideSlim = slim;
                    loadProfile();
                });
                return null;
            } catch (Exception e) {
                return "Couldn't reach Minecraft right now.";
            }
        });
    }

    /** Cape anlegen (id) oder ablegen (null). */
    public static CompletableFuture<String> setCape(Cape c) {
        String id = c == null ? null : c.id;
        return CompletableFuture.supplyAsync(() -> {
            String tk = token();
            if (tk == null) return "You're not signed in with a Microsoft account.";
            try {
                HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("https://api.minecraftservices.com/minecraft/profile/capes/active"))
                        .timeout(Duration.ofSeconds(15)).header("Authorization", "Bearer " + tk);
                if (id == null) b.DELETE();
                else b.header("Content-Type", "application/json").PUT(HttpRequest.BodyPublishers.ofString("{\"capeId\":\"" + id + "\"}"));
                HttpResponse<String> r = client().send(b.build(), HttpResponse.BodyHandlers.ofString());
                if (r.statusCode() == 429) return "Minecraft says: too many changes. Wait a minute and try again.";
                if (r.statusCode() / 100 != 2) return "Minecraft didn't accept the change (" + r.statusCode() + ").";
                Minecraft.getInstance().execute(() -> {
                    for (Cape x : capes) x.active = c != null && x.id.equals(c.id);
                    overrideNoCape = c == null;
                    overrideCape = c == null ? null : textureFor(c);
                    version++;
                });
                return null;
            } catch (Exception e) {
                return "Couldn't reach Minecraft right now.";
            }
        });
    }

    // ------------------------------------------------------------------ Texturen (Render-Thread)

    public static Identifier textureFor(Skin s) {
        if (s.texture == null && s.png != null) s.texture = register(s.png, "skin");
        return s.texture;
    }

    public static Identifier textureFor(Cape c) {
        if (c.texture == null && c.png != null) c.texture = register(c.png, "cape");
        return c.texture;
    }

    private static Identifier register(byte[] png, String kind) {
        try {
            NativeImage img = NativeImage.read(png);
            Identifier id = Identifier.fromNamespaceAndPath("meepos", "wardrobe/" + kind + "_" + (texCounter++));
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, img));
            return id;
        } catch (Exception e) {
            return null;
        }
    }

    private static void release(Identifier id) {
        if (id == null) return;
        try {
            Minecraft.getInstance().getTextureManager().release(id);
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ HTTP

    private static String get(String url, String bearer) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).GET();
        if (bearer != null) b.header("Authorization", "Bearer " + bearer);
        HttpResponse<String> r = client().send(b.build(), HttpResponse.BodyHandlers.ofString());
        return r.statusCode() == 200 ? r.body() : null;
    }

    private static byte[] getBytes(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url.replace("http://", "https://"))).timeout(Duration.ofSeconds(10)).GET().build();
        HttpResponse<byte[]> r = client().send(req, HttpResponse.BodyHandlers.ofByteArray());
        if (r.statusCode() != 200) throw new IllegalStateException("HTTP " + r.statusCode());
        return r.body();
    }
}
