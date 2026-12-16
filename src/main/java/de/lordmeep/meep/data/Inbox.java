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
 * Inbox mit Tickets: jedes Ticket ist ein eigenes Gespräch mit dem MeepOS-Team (im Discord ein Post im #inbox-Forum).
 * <p>
 * Kein Konto: MeepOS erzeugt einmal eine zufällige Briefkasten-ID (nur lokal gespeichert). Sie wird nur mitgeschickt,
 * wenn der Spieler selbst ein Ticket öffnet oder Feedback sendet. Beim Öffnen des Hauptmenüs fragt MeepOS einmal nach
 * Antworten – aber nur, wenn es überhaupt Tickets gibt. Abgeholte Antworten werden auf dem Server gelöscht.
 * Höchstens {@link #MAX_OPEN} offene Tickets gleichzeitig (Feedback zählt mit) – zum Öffnen eines neuen erst eins schließen.
 * Datei: config/meepos-inbox.json
 */
public final class Inbox {
    private Inbox() {}

    public static final int MAX_OPEN = 5;
    public static final long DAY = 24 * 60 * 60 * 1000L;

    public static final class Msg {
        public String id;
        /** "me", "team" oder "system" (z. B. Ticket geschlossen) */
        public String from;
        public String text;
        public long at;
    }

    public static final class Ticket {
        public String id;
        public String subject;
        public boolean open = true;
        public long opened;
        public int unread;
        public final List<Msg> messages = new ArrayList<>();

        public long lastActivity() {
            return messages.isEmpty() ? opened : messages.get(messages.size() - 1).at;
        }
    }

    private static Path file;
    private static String box;
    private static long lastOpen;
    private static final List<Ticket> TICKETS = new ArrayList<>();
    private static boolean fetching, fetchedThisSession;
    private static long lastFetch;

    // ------------------------------------------------------------------ Zugriff

    public static boolean enabled() {
        return MeepConfig.inbox && !MeepOS.FEEDBACK_ENDPOINT.isBlank();
    }

    /** Kopie der Tickets, neueste Aktivität zuerst */
    public static synchronized List<Ticket> tickets() {
        List<Ticket> l = new ArrayList<>(TICKETS);
        l.sort((a, b) -> Long.compare(b.lastActivity(), a.lastActivity()));
        return l;
    }

    public static synchronized Ticket ticket(String id) {
        for (Ticket t : TICKETS) if (t.id.equals(id)) return t;
        return null;
    }

    public static synchronized int unread() {
        int n = 0;
        for (Ticket t : TICKETS) n += t.unread;
        return n;
    }

    public static synchronized void markRead(String id) {
        Ticket t = ticket(id);
        if (t != null && t.unread > 0) {
            t.unread = 0;
            save();
        }
    }

    public static synchronized int openCount() {
        int n = 0;
        for (Ticket t : TICKETS) if (t.open) n++;
        return n;
    }

    /** Darf gerade ein neues Ticket geöffnet werden? */
    public static synchronized boolean canOpen() {
        return openCount() < MAX_OPEN;
    }

    /** Briefkasten-ID; legt sie beim ersten Mal an */
    public static synchronized String boxForSending() {
        if (box == null) {
            byte[] b = new byte[24];
            new SecureRandom().nextBytes(b);
            box = HexFormat.of().formatHex(b);
            save();
        }
        return box;
    }

    // ------------------------------------------------------------------ Netzwerk

    private static HttpResponse<String> post(String path, Map<String, Object> body) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(MeepOS.FEEDBACK_ENDPOINT + path)).timeout(Duration.ofSeconds(12))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(Json.write(body))).build();
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build().send(req, HttpResponse.BodyHandlers.ofString());
    }

    private static String version() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("meepos")
                .map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?");
    }

    private static String classify(Exception e) {
        if (e instanceof java.net.UnknownHostException || e instanceof java.net.ConnectException || e instanceof java.net.http.HttpConnectTimeoutException) return "offline";
        Throwable c = e.getCause();
        if (c instanceof java.net.UnknownHostException || c instanceof java.net.ConnectException) return "offline";
        return "server";
    }

    private static String errorOf(HttpResponse<String> r) {
        try {
            if (Json.parse(r.body()) instanceof Map<?, ?> m && m.get("error") instanceof String s) return s;
        } catch (Exception ignored) {
        }
        return r.statusCode() == 429 ? "slow" : "server";
    }

    private static void onGame(Runnable r) {
        net.minecraft.client.Minecraft.getInstance().execute(r);
    }

    /**
     * Neue Antworten abholen (im Hintergrund). {@code onNew} bekommt im Spiel-Thread die Zahl neuer Antworten,
     * {@code onDone} wird immer aufgerufen (auch ohne Neues oder bei Fehlern).
     */
    public static void fetch(boolean force, Consumer<Integer> onNew, Runnable onDone) {
        String id;
        synchronized (Inbox.class) {
            // ohne Erzwingen: höchstens alle 2 Minuten, und nach dem ersten Mal nur noch bei offenen Tickets
            boolean skip = !enabled() || box == null || TICKETS.isEmpty() || fetching
                    || (!force && fetchedThisSession && (System.currentTimeMillis() - lastFetch < 2 * 60_000 || openCount() == 0));
            if (skip) {
                if (onDone != null) onGame(onDone);
                return;
            }
            fetching = true;
            id = box;
        }
        CompletableFuture.supplyAsync(() -> {
            try {
                Map<String, Object> b = new LinkedHashMap<>();
                b.put("box", id);
                HttpResponse<String> r = post("/inbox/fetch", b);
                if (r.statusCode() / 100 != 2) return -1;
                if (!(Json.parse(r.body()) instanceof Map<?, ?> res)) return 0;
                return apply(res);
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
            onGame(() -> {
                if (n > 0 && onNew != null) onNew.accept(n);
                if (onDone != null) onDone.run();
            });
        });
    }

    /** Antwort vom Server einarbeiten; gibt die Zahl neuer Team-Antworten zurück */
    private static synchronized int apply(Map<?, ?> res) {
        int added = 0;
        boolean changed = false;
        if (res.get("events") instanceof List<?> list) {
            for (Object o : list) {
                if (!(o instanceof Map<?, ?> e)) continue;
                String tid = String.valueOf(e.get("ticket"));
                Ticket t = ticket(tid);
                if (t == null) { // Ticket von einer anderen Installation o. Ä.
                    t = new Ticket();
                    t.id = tid;
                    t.subject = "Ticket";
                    t.opened = System.currentTimeMillis();
                    TICKETS.add(t);
                }
                String mid = String.valueOf(e.get("id"));
                if (t.messages.stream().anyMatch(x -> mid.equals(x.id))) continue;
                Msg m = new Msg();
                m.id = mid;
                m.at = e.get("at") instanceof Number num ? num.longValue() : System.currentTimeMillis();
                if ("closed".equals(e.get("type"))) {
                    m.from = "system";
                    m.text = "The MeepOS team closed this ticket.";
                    t.open = false;
                } else {
                    m.from = "team";
                    m.text = String.valueOf(e.get("text"));
                    t.unread++;
                    added++;
                }
                t.messages.add(m);
                changed = true;
            }
        }
        // Status abgleichen (z. B. im Discord geschlossen)
        if (res.get("status") instanceof Map<?, ?> st) {
            for (Ticket t : TICKETS) {
                Object s = st.get(t.id);
                if ("closed".equals(s) && t.open) {
                    t.open = false;
                    changed = true;
                }
            }
        }
        if (changed) save();
        return added;
    }

    /** Neues Ticket öffnen. {@code done} bekommt (im Spiel-Thread) die Ticket-ID oder "!fehler". */
    public static void open(String subject, String text, String player, Consumer<String> done) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("box", boxForSending());
        b.put("subject", subject);
        b.put("text", text);
        if (player != null) b.put("player", player);
        b.put("meepos", version());
        CompletableFuture.supplyAsync(() -> {
            try {
                HttpResponse<String> r = post("/inbox/open", b);
                if (r.statusCode() / 100 != 2) return "!" + errorOf(r);
                if (Json.parse(r.body()) instanceof Map<?, ?> m && m.get("ticket") instanceof String id) return id;
                return "!server";
            } catch (Exception e) {
                return "!" + classify(e);
            }
        }).thenAccept(res -> onGame(() -> {
            if (!res.startsWith("!")) addTicket(res, subject, text);
            done.accept(res);
        }));
    }

    /** Nachricht in ein offenes Ticket. {@code done}: "ok" oder ein Fehler. */
    public static void send(String ticketId, String text, String player, Consumer<String> done) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("box", boxForSending());
        b.put("ticket", ticketId);
        b.put("text", text);
        if (player != null) b.put("player", player);
        b.put("meepos", version());
        CompletableFuture.supplyAsync(() -> {
            try {
                HttpResponse<String> r = post("/inbox/send", b);
                return r.statusCode() / 100 == 2 ? "ok" : errorOf(r);
            } catch (Exception e) {
                return classify(e);
            }
        }).thenAccept(res -> onGame(() -> {
            synchronized (Inbox.class) {
                Ticket t = ticket(ticketId);
                if (t != null) {
                    if (res.equals("ok")) {
                        Msg m = new Msg();
                        m.id = "me-" + System.currentTimeMillis();
                        m.from = "me";
                        m.text = text;
                        m.at = System.currentTimeMillis();
                        t.messages.add(m);
                        save();
                    } else if (res.equals("closed")) {
                        t.open = false;
                        save();
                    }
                }
            }
            done.accept(res);
        }));
    }

    /** Ticket schließen (vom Spieler). */
    public static void close(String ticketId, Consumer<String> done) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("box", boxForSending());
        b.put("ticket", ticketId);
        CompletableFuture.supplyAsync(() -> {
            try {
                HttpResponse<String> r = post("/inbox/close", b);
                return r.statusCode() / 100 == 2 || r.statusCode() == 404 ? "ok" : errorOf(r);
            } catch (Exception e) {
                return classify(e);
            }
        }).thenAccept(res -> onGame(() -> {
            if (res.equals("ok")) {
                synchronized (Inbox.class) {
                    Ticket t = ticket(ticketId);
                    if (t != null && t.open) {
                        t.open = false;
                        Msg m = new Msg();
                        m.id = "sys-" + System.currentTimeMillis();
                        m.from = "system";
                        m.text = "You closed this ticket.";
                        m.at = System.currentTimeMillis();
                        t.messages.add(m);
                        save();
                    }
                }
            }
            done.accept(res);
        }));
    }

    /** Ein gesendetes Feedback ist zum Ticket geworden (die ID kommt vom Server). */
    public static synchronized void addTicket(String id, String subject, String text) {
        if (ticket(id) != null) return;
        Ticket t = new Ticket();
        t.id = id;
        t.subject = subject;
        t.opened = System.currentTimeMillis();
        Msg m = new Msg();
        m.id = "me-" + t.opened;
        m.from = "me";
        m.text = text;
        m.at = t.opened;
        t.messages.add(m);
        TICKETS.add(t);
        lastOpen = t.opened;
        save();
    }

    /** Geschlossenes Ticket aus der Liste entfernen (nur lokal). */
    public static synchronized void remove(String id) {
        TICKETS.removeIf(t -> t.id.equals(id) && !t.open);
        save();
    }

    // ------------------------------------------------------------------ Laden & Speichern

    public static synchronized void load(Path configDir) {
        file = configDir.resolve("meepos-inbox.json");
        TICKETS.clear();
        try {
            if (Files.exists(file) && Json.parse(Files.readString(file, StandardCharsets.UTF_8)) instanceof Map<?, ?> m) {
                if (m.get("box") instanceof String s && s.matches("[0-9a-f]{48}")) box = s;
                lastOpen = m.get("lastOpen") instanceof Number n ? n.longValue() : 0;
                if (m.get("tickets") instanceof List<?> l) {
                    for (Object o : l) {
                        if (!(o instanceof Map<?, ?> x)) continue;
                        Ticket t = new Ticket();
                        t.id = String.valueOf(x.get("id"));
                        t.subject = String.valueOf(x.get("subject"));
                        t.open = !Boolean.FALSE.equals(x.get("open"));
                        t.opened = x.get("opened") instanceof Number n ? n.longValue() : 0;
                        t.unread = x.get("unread") instanceof Number n ? n.intValue() : 0;
                        if (x.get("messages") instanceof List<?> ml) {
                            for (Object mo : ml) {
                                if (!(mo instanceof Map<?, ?> y)) continue;
                                Msg msg = new Msg();
                                msg.id = String.valueOf(y.get("id"));
                                Object f = y.get("from");
                                msg.from = "me".equals(f) ? "me" : "system".equals(f) ? "system" : "team";
                                msg.text = String.valueOf(y.get("text"));
                                msg.at = y.get("at") instanceof Number n ? n.longValue() : 0;
                                t.messages.add(msg);
                            }
                        }
                        TICKETS.add(t);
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
            m.put("lastOpen", lastOpen);
            List<Object> l = new ArrayList<>();
            for (Ticket t : TICKETS) {
                Map<String, Object> o = new LinkedHashMap<>();
                o.put("id", t.id);
                o.put("subject", t.subject);
                o.put("open", t.open);
                o.put("opened", t.opened);
                o.put("unread", t.unread);
                List<Object> ml = new ArrayList<>();
                for (Msg x : t.messages) {
                    Map<String, Object> mo = new LinkedHashMap<>();
                    mo.put("id", x.id);
                    mo.put("from", x.from);
                    mo.put("text", x.text);
                    mo.put("at", x.at);
                    ml.add(mo);
                }
                o.put("messages", ml);
                l.add(o);
            }
            m.put("tickets", l);
            Files.createDirectories(file.getParent());
            Files.writeString(file, Json.write(m), StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.err.println("[Meep] Inbox speichern: " + e);
        }
    }
}
