package de.lordmeep.meep.data;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import de.lordmeep.meep.MeepOS;

/**
 * Inbox: Antworten vom MeepOS-Team auf Feedback, und eigene Antworten darauf.
 * <p>
 * Kein Konto: MeepOS erzeugt einmal eine zufällige Briefkasten-ID (nur lokal gespeichert). Sie wird nur mitgeschickt,
 * wenn der Spieler selbst Feedback oder eine Nachricht sendet. Beim Öffnen des Hauptmenüs fragt MeepOS einmal nach,
 * ob unter dieser ID eine Antwort liegt. Ohne Feedback gibt es keinen Briefkasten beim Server – also nichts abzuholen.
 * Datei: config/meepos-inbox.json
 */
public final class Inbox {
    private Inbox() {}

    public static final class Msg {
        public String id;
        /** "team" oder "me" */
        public String from;
        public String text;
        public long at;
        public boolean read;
    }

    private static Path file;
    private static String box;
    /** ob schon einmal etwas mit dieser ID gesendet wurde (sonst lohnt sich das Abholen nicht) */
    private static boolean used;
    private static final List<Msg> MESSAGES = new ArrayList<>();
    private static boolean fetching, fetchedThisSession;
    private static long lastFetch;

    // ------------------------------------------------------------------ Zugriff

    public static synchronized List<Msg> messages() {
        return new ArrayList<>(MESSAGES);
    }

    public static synchronized int unread() {
        int n = 0;
        for (Msg m : MESSAGES) if (!m.read) n++;
        return n;
    }

    public static synchronized void markAllRead() {
        boolean changed = false;
        for (Msg m : MESSAGES) {
            if (!m.read) {
                m.read = true;
                changed = true;
            }
        }
        if (changed) save();
    }

    /** Briefkasten-ID für Feedback; legt sie beim ersten Mal an und merkt sich, dass sie benutzt wurde. */
    public static synchronized String boxForSending() {
        if (box == null) {
            byte[] b = new byte[24];
            new SecureRandom().nextBytes(b);
            box = HexFormat.of().formatHex(b);
        }
        if (!used) {
            used = true;
            save();
        }
        return box;
    }

    public static boolean enabled() {
        return MeepConfig.inbox && !MeepOS.FEEDBACK_ENDPOINT.isBlank();
    }

    // ------------------------------------------------------------------ Netzwerk

    private static HttpResponse<String> post(String path, Map<String, Object> body) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(MeepOS.FEEDBACK_ENDPOINT + path)).timeout(Duration.ofSeconds(12))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(Json.write(body))).build();
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build().send(req, HttpResponse.BodyHandlers.ofString());
    }

    /**
     * Neue Antworten abholen. Läuft im Hintergrund; {@code onNew} bekommt (im Spiel-Thread) die Zahl neuer Nachrichten.
     * Macht nichts, wenn die Inbox aus ist, noch nie etwas gesendet wurde oder gerade erst abgeholt wurde.
     */
    public static void fetch(boolean force, Consumer<Integer> onNew) {
        String id;
        synchronized (Inbox.class) {
            if (!enabled() || !used || box == null || fetching) return;
            if (!force && fetchedThisSession && System.currentTimeMillis() - lastFetch < 10 * 60_000) return;
            fetching = true;
            id = box;
        }
        CompletableFuture.supplyAsync(() -> {
            try {
                Map<String, Object> b = new LinkedHashMap<>();
                b.put("box", id);
                HttpResponse<String> r = post("/inbox/fetch", b);
                if (r.statusCode() / 100 != 2) return -1;
                if (!(Json.parse(r.body()) instanceof Map<?, ?> res) || !(res.get("messages") instanceof List<?> list)) return 0;
                int added = 0;
                synchronized (Inbox.class) {
                    for (Object o : list) {
                        if (!(o instanceof Map<?, ?> m)) continue;
                        String mid = String.valueOf(m.get("id"));
                        if (MESSAGES.stream().anyMatch(x -> mid.equals(x.id))) continue;
                        Msg msg = new Msg();
                        msg.id = mid;
                        msg.from = "team";
                        msg.text = String.valueOf(m.get("text"));
                        msg.at = m.get("at") instanceof Number n ? n.longValue() : System.currentTimeMillis();
                        MESSAGES.add(msg);
                        added++;
                    }
                    if (added > 0) {
                        MESSAGES.sort((a, c) -> Long.compare(a.at, c.at));
                        save();
                    }
                }
                return added;
            } catch (Exception e) {
                return -1;
            }
        }).thenAccept(n -> {
            synchronized (Inbox.class) {
                fetching = false;
                if (n >= 0) {
                    fetchedThisSession = true;
                    lastFetch = System.currentTimeMillis();
                }
            }
            if (n > 0 && onNew != null) net.minecraft.client.Minecraft.getInstance().execute(() -> onNew.accept(n));
        });
    }

    /** Eigene Nachricht an das Team. {@code done} bekommt "ok", "offline" oder "server" (im Spiel-Thread). */
    public static void send(String text, String player, Consumer<String> done) {
        String id = boxForSending();
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("box", id);
        b.put("text", text);
        if (player != null) b.put("player", player);
        b.put("meepos", net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("meepos")
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?"));
        CompletableFuture.supplyAsync(() -> {
            try {
                HttpResponse<String> r = post("/inbox/send", b);
                return r.statusCode() / 100 == 2 ? "ok" : r.statusCode() == 429 ? "slow" : "server";
            } catch (java.net.UnknownHostException | java.net.ConnectException | java.net.http.HttpConnectTimeoutException e) {
                return "offline";
            } catch (Exception e) {
                Throwable c = e.getCause();
                if (c instanceof java.net.UnknownHostException || c instanceof java.net.ConnectException) return "offline";
                return "server";
            }
        }).thenAccept(res -> net.minecraft.client.Minecraft.getInstance().execute(() -> {
            if (res.equals("ok")) {
                synchronized (Inbox.class) {
                    Msg m = new Msg();
                    m.id = "me-" + System.currentTimeMillis();
                    m.from = "me";
                    m.text = text;
                    m.at = System.currentTimeMillis();
                    m.read = true;
                    MESSAGES.add(m);
                    save();
                }
            }
            done.accept(res);
        }));
    }

    /** Nach einem gesendeten Feedback: die eigene Nachricht in den Verlauf, damit eine Antwort Sinn ergibt. */
    public static synchronized void rememberFeedback(String text) {
        Msg m = new Msg();
        m.id = "me-" + System.currentTimeMillis();
        m.from = "me";
        m.text = text;
        m.at = System.currentTimeMillis();
        m.read = true;
        MESSAGES.add(m);
        save();
    }

    public static synchronized void clear() {
        MESSAGES.clear();
        save();
    }

    // ------------------------------------------------------------------ Laden & Speichern

    public static synchronized void load(Path configDir) {
        file = configDir.resolve("meepos-inbox.json");
        MESSAGES.clear();
        try {
            if (Files.exists(file) && Json.parse(Files.readString(file, StandardCharsets.UTF_8)) instanceof Map<?, ?> m) {
                Object b = m.get("box");
                if (b instanceof String s && s.matches("[0-9a-f]{48}")) box = s;
                used = Boolean.TRUE.equals(m.get("used"));
                if (m.get("messages") instanceof List<?> l) {
                    for (Object o : l) {
                        if (!(o instanceof Map<?, ?> x)) continue;
                        Msg msg = new Msg();
                        msg.id = String.valueOf(x.get("id"));
                        msg.from = "me".equals(x.get("from")) ? "me" : "team";
                        msg.text = String.valueOf(x.get("text"));
                        msg.at = x.get("at") instanceof Number n ? n.longValue() : 0;
                        msg.read = Boolean.TRUE.equals(x.get("read"));
                        MESSAGES.add(msg);
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("[Meep] Inbox laden: " + e);
        }
    }

    private static void save() {
        if (file == null) return;
        try {
            Map<String, Object> m = new LinkedHashMap<>();
            if (box != null) m.put("box", box);
            m.put("used", used);
            List<Object> l = new ArrayList<>();
            for (Msg x : MESSAGES) {
                Map<String, Object> o = new LinkedHashMap<>();
                o.put("id", x.id);
                o.put("from", x.from);
                o.put("text", x.text);
                o.put("at", x.at);
                o.put("read", x.read);
                l.add(o);
            }
            m.put("messages", l);
            Files.createDirectories(file.getParent());
            Files.writeString(file, Json.write(m), StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.err.println("[Meep] Inbox speichern: " + e);
        }
    }
}
