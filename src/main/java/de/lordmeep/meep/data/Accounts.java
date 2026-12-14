package de.lordmeep.meep.data;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.services.MinecraftServicesDiscoveryService;
import com.mojang.authlib.services.ProfileResult;

import de.lordmeep.meep.mixin.MinecraftAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;

/**
 * Microsoft-Konten wechseln, ohne den Launcher: Anmeldung im Browser per Code (microsoft.com/link), danach
 * Xbox Live → Minecraft-Token → Profil. Gespeicherte Konten behalten ihr Anmelde-Token (config/meep/accounts.json),
 * damit man später ohne erneute Anmeldung wechseln kann. Das Konto aus dem Launcher bleibt bis zum Neustart wählbar.
 */
public final class Accounts {

    private static final String CLIENT_ID = "00000000402b5328"; // öffentliche Minecraft-Client-ID (Java Edition)
    private static final String SCOPE = "service::user.auth.xboxlive.com::MBI_SSL";
    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    public static final class Entry {
        public String name, uuid, refreshToken;
        public long added;
    }

    /** Laufende Anmeldung oder laufender Wechsel – wird vom Menü angezeigt. */
    public static final class Flow {
        public volatile String code, uri, status, error, done;
        public volatile boolean cancelled, finished;
    }

    private static final List<Entry> LIST = new ArrayList<>();
    private static Path file;
    private static User launcher;
    private static volatile Flow flow;

    private Accounts() {
    }

    // ------------------------------------------------------------------ Speicher

    public static synchronized void load(Path configDir) {
        file = configDir.resolve("meep").resolve("accounts.json");
        LIST.clear();
        try {
            if (!Files.exists(file)) return;
            Object o = Json.parse(Files.readString(file, StandardCharsets.UTF_8));
            if (o instanceof Map<?, ?> m && m.get("accounts") instanceof List<?> l) {
                for (Object e : l) {
                    if (!(e instanceof Map<?, ?> em)) continue;
                    Entry en = new Entry();
                    en.name = String.valueOf(em.get("name"));
                    en.uuid = String.valueOf(em.get("uuid"));
                    en.refreshToken = String.valueOf(em.get("refreshToken"));
                    en.added = em.get("added") instanceof Number n ? n.longValue() : 0;
                    LIST.add(en);
                }
            }
        } catch (Exception e) {
            System.err.println("[Meep] Konten konnten nicht gelesen werden: " + e);
        }
    }

    private static synchronized void save() {
        if (file == null) return;
        List<Object> l = new ArrayList<>();
        for (Entry e : LIST) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("name", e.name);
            m.put("uuid", e.uuid);
            m.put("refreshToken", e.refreshToken);
            m.put("added", e.added);
            l.add(m);
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("note", "Saved Microsoft sign-ins of MeepOS. Keep this file private.");
        root.put("accounts", l);
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, Json.write(root), StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.err.println("[Meep] Konten konnten nicht gespeichert werden: " + e);
        }
    }

    public static synchronized List<Entry> saved() {
        return new ArrayList<>(LIST);
    }

    public static synchronized void remove(String uuid) {
        LIST.removeIf(e -> e.uuid.equals(uuid));
        save();
    }

    /** Konto, mit dem das Spiel gestartet wurde. */
    public static User launcher() {
        if (launcher == null) launcher = Minecraft.getInstance().getUser();
        return launcher;
    }

    public static Flow flow() {
        return flow;
    }

    public static void clearFlow() {
        Flow f = flow;
        if (f != null) f.cancelled = true;
        flow = null;
    }

    // ------------------------------------------------------------------ Anmelden

    /** Neues Konto: Code anzeigen, auf die Anmeldung im Browser warten, dann wechseln. */
    public static Flow addAccount() {
        launcher();
        clearFlow();
        Flow f = new Flow();
        f.status = "Getting a sign-in code…";
        flow = f;
        Thread t = new Thread(() -> {
            try {
                Map<String, Object> dc = form("https://login.live.com/oauth20_connect.srf",
                        "client_id", CLIENT_ID, "scope", SCOPE, "response_type", "device_code");
                String device = str(dc, "device_code");
                f.code = str(dc, "user_code");
                f.uri = dc.get("verification_uri") instanceof String s ? s : "https://www.microsoft.com/link";
                long interval = Math.max(2, num(dc, "interval", 5));
                long until = System.currentTimeMillis() + num(dc, "expires_in", 900) * 1000;
                f.status = "Waiting for you to sign in…";
                Map<String, Object> tok = null;
                while (!f.cancelled && System.currentTimeMillis() < until) {
                    Thread.sleep(interval * 1000);
                    Map<String, Object> r = formRaw("https://login.live.com/oauth20_token.srf",
                            "client_id", CLIENT_ID, "grant_type", "urn:ietf:params:oauth:grant-type:device_code", "device_code", device);
                    if (r.containsKey("access_token")) {
                        tok = r;
                        break;
                    }
                    String err = String.valueOf(r.get("error"));
                    if (err.equals("authorization_pending")) continue;
                    if (err.equals("slow_down")) {
                        interval += 2;
                        continue;
                    }
                    throw new IllegalStateException(err.equals("expired_token") ? "The code expired. Try again." : "Sign-in was cancelled.");
                }
                if (f.cancelled) return;
                if (tok == null) throw new IllegalStateException("The code expired. Try again.");
                f.code = null;
                f.status = "Signing in to Minecraft…";
                finish(f, str(tok, "access_token"), str(tok, "refresh_token"));
            } catch (Exception e) {
                f.error = message(e);
                f.finished = true;
            }
        }, "Meep account sign-in");
        t.setDaemon(true);
        t.start();
        return f;
    }

    /** Gespeichertes Konto: mit dem gemerkten Token neu anmelden und wechseln. */
    public static Flow switchTo(Entry e) {
        launcher();
        clearFlow();
        Flow f = new Flow();
        f.status = "Switching to " + e.name + "…";
        flow = f;
        Thread t = new Thread(() -> {
            try {
                Map<String, Object> tok = form("https://login.live.com/oauth20_token.srf",
                        "client_id", CLIENT_ID, "scope", SCOPE, "grant_type", "refresh_token", "refresh_token", e.refreshToken);
                finish(f, str(tok, "access_token"), str(tok, "refresh_token"));
            } catch (Exception ex) {
                f.error = message(ex) + " Sign in again with \"Add account\".";
                f.finished = true;
            }
        }, "Meep account switch");
        t.setDaemon(true);
        t.start();
        return f;
    }

    /**
     * Öffnet die Seite in einem privaten Browserfenster (Edge, Chrome oder Firefox), damit der Browser nicht automatisch mit dem
     * Konto angemeldet ist, das gerade schon läuft. Gibt false zurück, wenn das nicht klappt (dann normal öffnen).
     */
    public static boolean openPrivate(String url) {
        if (!System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")) return false;
        String[][] browsers = {{"msedge", "-inprivate"}, {"chrome", "--incognito"}, {"firefox", "-private-window"}};
        for (String[] b : browsers) {
            try {
                Process p = new ProcessBuilder("cmd", "/c", "start", "", b[0], b[1], url).redirectErrorStream(true).start();
                if (!p.waitFor(4, java.util.concurrent.TimeUnit.SECONDS) || p.exitValue() == 0) return true;
            } catch (Exception ignored) {
            }
        }
        return false;
    }

    /** Zurück zum Launcher-Konto (bis zum Neustart gültig). */
    public static Flow switchToLauncher() {
        User u = launcher();
        clearFlow();
        Flow f = new Flow();
        f.status = "Switching to " + u.getName() + "…";
        flow = f;
        Thread t = new Thread(() -> {
            try {
                apply(f, u);
            } catch (Exception ex) {
                f.error = message(ex);
                f.finished = true;
            }
        }, "Meep account switch");
        t.setDaemon(true);
        t.start();
        return f;
    }

    private static void finish(Flow f, String msToken, String refresh) throws Exception {
        // Xbox Live
        Map<String, Object> xbl = json("https://user.auth.xboxlive.com/user/authenticate", Json.write(Map.of(
                "Properties", Map.of("AuthMethod", "RPS", "SiteName", "user.auth.xboxlive.com", "RpsTicket", msToken),
                "RelyingParty", "http://auth.xboxlive.com", "TokenType", "JWT")), null);
        String xblToken = str(xbl, "Token");
        Map<String, Object> xsts = json("https://xsts.auth.xboxlive.com/xsts/authorize", Json.write(Map.of(
                "Properties", Map.of("SandboxId", "RETAIL", "UserTokens", List.of(xblToken)),
                "RelyingParty", "rp://api.minecraftservices.com/", "TokenType", "JWT")), null);
        if (xsts.containsKey("XErr")) {
            long code = num(xsts, "XErr", 0);
            throw new IllegalStateException(code == 2148916233L ? "This Microsoft account has no Xbox profile yet. Create one on xbox.com first."
                    : code == 2148916238L ? "This is a child account – it has to be added to a Microsoft family first."
                    : "Xbox Live refused the sign-in (" + code + ").");
        }
        String uhs = "";
        if (xsts.get("DisplayClaims") instanceof Map<?, ?> dcl && dcl.get("xui") instanceof List<?> xl && !xl.isEmpty() && xl.get(0) instanceof Map<?, ?> x0)
            uhs = String.valueOf(x0.get("uhs"));
        Map<String, Object> mc = json("https://api.minecraftservices.com/authentication/login_with_xbox",
                Json.write(Map.of("identityToken", "XBL3.0 x=" + uhs + ";" + str(xsts, "Token"))), null);
        String mcToken = str(mc, "access_token");
        Map<String, Object> prof = get("https://api.minecraftservices.com/minecraft/profile", mcToken);
        if (!prof.containsKey("id")) throw new IllegalStateException("This account doesn't own Minecraft: Java Edition.");
        String id = str(prof, "id"), name = str(prof, "name");
        UUID uuid = UUID.fromString(id.replaceFirst("(\\w{8})(\\w{4})(\\w{4})(\\w{4})(\\w{12})", "$1-$2-$3-$4-$5"));
        if (uuid.equals(Minecraft.getInstance().getUser().getProfileId()))
            throw new IllegalStateException("That's " + name + ", the account you're already using – your browser signed in with it automatically. "
                    + "Open the link in a private window to sign in with a different account.");
        if (f.cancelled) return;
        // merken
        synchronized (Accounts.class) {
            LIST.removeIf(e -> e.uuid.equals(uuid.toString()));
            Entry e = new Entry();
            e.name = name;
            e.uuid = uuid.toString();
            e.refreshToken = refresh;
            e.added = System.currentTimeMillis();
            LIST.add(e);
            save();
        }
        apply(f, new User(name, uuid, mcToken, Optional.empty(), Optional.empty()));
    }

    /** Konto im laufenden Spiel einsetzen: Nutzer, Dienste, Chat-Schlüssel und Profil (Skin). */
    private static void apply(Flow f, User user) throws Exception {
        Minecraft mc = Minecraft.getInstance();
        f.status = "Loading " + user.getName() + "'s skin…";
        UserApiService api;
        try {
            api = MinecraftServicesDiscoveryService.create(mc.getProxy(), true).createUserApiService(user.getAccessToken());
        } catch (Exception e) {
            api = UserApiService.OFFLINE;
        }
        ProfileResult profile = null;
        try {
            profile = mc.services().sessionService().fetchProfile(user.getProfileId(), true);
        } catch (Exception ignored) {
        }
        UserApiService.UserProperties props;
        try {
            props = api.fetchProperties();
        } catch (Exception e) {
            props = UserApiService.OFFLINE_PROPERTIES;
        }
        UserApiService fApi = api;
        ProfileResult fProfile = profile;
        UserApiService.UserProperties fProps = props;
        CompletableFuture<Void> done = new CompletableFuture<>();
        mc.execute(() -> {
            try {
                MinecraftAccessor acc = (MinecraftAccessor) mc;
                acc.meep$setUser(user);
                acc.meep$setUserApiService(fApi);
                acc.meep$setProfileFuture(CompletableFuture.completedFuture(fProfile));
                acc.meep$setUserPropertiesFuture(CompletableFuture.completedFuture(fProps));
                acc.meep$setProfileKeyPairManager(ProfileKeyPairManager.create(fApi, user, mc.gameDirectory.toPath()));
                done.complete(null);
            } catch (Throwable t) {
                done.completeExceptionally(t);
            }
        });
        done.get();
        f.done = user.getName();
        f.status = "Signed in as " + user.getName();
        f.finished = true;
    }

    // ------------------------------------------------------------------ HTTP

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static Map<String, Object> formRaw(String url, String... kv) throws Exception {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < kv.length; i += 2) {
            if (b.length() > 0) b.append('&');
            b.append(enc(kv[i])).append('=').append(enc(kv[i + 1]));
        }
        HttpRequest r = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/x-www-form-urlencoded").header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(b.toString())).build();
        return parse(HTTP.send(r, HttpResponse.BodyHandlers.ofString()).body());
    }

    private static Map<String, Object> form(String url, String... kv) throws Exception {
        Map<String, Object> m = formRaw(url, kv);
        if (m.containsKey("error")) throw new IllegalStateException(String.valueOf(m.getOrDefault("error_description", m.get("error"))));
        return m;
    }

    private static Map<String, Object> json(String url, String body, String bearer) throws Exception {
        HttpRequest.Builder r = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
                .header("Content-Type", "application/json").header("Accept", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (bearer != null) r.header("Authorization", "Bearer " + bearer);
        HttpResponse<String> res = HTTP.send(r.build(), HttpResponse.BodyHandlers.ofString());
        Map<String, Object> m = parse(res.body());
        if (res.statusCode() >= 400 && !m.containsKey("XErr"))
            throw new IllegalStateException("Sign-in failed (" + res.statusCode() + " at " + URI.create(url).getHost() + ").");
        return m;
    }

    private static Map<String, Object> get(String url, String bearer) throws Exception {
        HttpRequest r = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
                .header("Authorization", "Bearer " + bearer).header("Accept", "application/json").GET().build();
        HttpResponse<String> res = HTTP.send(r, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() == 404) return Map.of();
        return parse(res.body());
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parse(String body) {
        try {
            Object o = Json.parse(body == null || body.isBlank() ? "{}" : body);
            return o instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        } catch (Exception e) {
            return Map.of();
        }
    }

    private static String str(Map<String, Object> m, String k) {
        Object v = m.get(k);
        if (v == null) throw new IllegalStateException("Unexpected answer from the sign-in service.");
        return String.valueOf(v);
    }

    private static long num(Map<String, Object> m, String k, long def) {
        return m.get(k) instanceof Number n ? n.longValue() : def;
    }

    private static String message(Exception e) {
        if (e instanceof java.net.http.HttpTimeoutException || e instanceof java.net.ConnectException) return "No connection to Microsoft.";
        String m = e.getMessage();
        return m == null || m.isBlank() ? "Something went wrong." : m;
    }
}
