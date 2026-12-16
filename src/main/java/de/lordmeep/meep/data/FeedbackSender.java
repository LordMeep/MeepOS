package de.lordmeep.meep.data;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import de.lordmeep.meep.MeepOS;
import de.lordmeep.meep.ui.FeedbackView;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;

/**
 * Sendet das Feedback-Formular – vom Feedback-Fenster und von „New ticket“ in der Inbox, beides derselbe Weg.
 * Mit eingeschalteter Inbox wird daraus ein Ticket (sofern weniger als 5 offen sind).
 */
public final class FeedbackSender {
    private FeedbackSender() {}

    private static long lastSent;

    /** Feedback als Map (genau das, was gesendet wird) */
    public static Map<String, Object> payload(FeedbackView.Model model) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("kind", model.kind);
        if (model.rating > 0) m.put("rating", model.rating);
        if (model.subject != null && !model.subject.text.isBlank()) m.put("subject", model.subject.text.trim());
        m.put("message", model.text.text.trim());
        if (model.withName) m.put("player", model.name);
        if (model.withMods) {
            var fl = FabricLoader.getInstance();
            m.put("meepos", fl.getModContainer("meepos").map(c -> c.getMetadata().getVersion().getFriendlyString()).orElse("?"));
            m.put("minecraft", SharedConstants.getCurrentVersion().name());
            List<String> mods = new ArrayList<>();
            fl.getAllMods().forEach(c -> {
                if (c.getContainingMod().isPresent()) return; // in anderen Mods mitgelieferte Bibliotheken
                String id = c.getMetadata().getId();
                if ((!id.startsWith("fabric-") || id.equals("fabric-api")) && !id.equals("java") && !id.equals("minecraft"))
                    mods.add(id + " " + c.getMetadata().getVersion().getFriendlyString());
            });
            mods.sort(String::compareTo);
            m.put("mods", mods);
        }
        return m;
    }

    /** Text zum Kopieren (wenn Senden nicht geht) */
    @SuppressWarnings("unchecked")
    public static String asText(FeedbackView.Model model) {
        Map<String, Object> p = payload(model);
        StringBuilder sb = new StringBuilder("MeepOS feedback (" + p.get("kind") + ")");
        if (p.containsKey("rating")) sb.append(" · ").append(p.get("rating")).append("/5");
        if (p.containsKey("subject")) sb.append("\n").append(p.get("subject"));
        sb.append("\n\n").append(p.get("message")).append("\n");
        if (p.containsKey("player")) sb.append("\n— ").append(p.get("player"));
        if (p.containsKey("mods")) sb.append("\n\nMeepOS ").append(p.get("meepos")).append(" · Minecraft ").append(p.get("minecraft"))
                .append("\nMods: ").append(String.join(", ", (List<String>) p.get("mods")));
        return sb.toString();
    }

    /** Wartezeit zwischen zwei Sendungen abgelaufen? */
    public static boolean tooSoon() {
        return System.currentTimeMillis() - lastSent < 60_000;
    }

    /**
     * Senden. {@code done} bekommt im Spiel-Thread: "ticket:&lt;id&gt;" (Ticket in der Inbox angelegt), "ok" (ohne Ticket),
     * "offline" oder "server".
     */
    public static void send(FeedbackView.Model model, Consumer<String> done) {
        Map<String, Object> p = payload(model);
        if (Inbox.enabled()) p.put("inbox", Inbox.boxForSending());
        String body = Json.write(p);
        String subject = String.valueOf(p.getOrDefault("subject", "Feedback"));
        String text = String.valueOf(p.get("message"));
        CompletableFuture.supplyAsync(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(MeepOS.FEEDBACK_ENDPOINT)).timeout(Duration.ofSeconds(12))
                        .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
                HttpResponse<String> r = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build().send(req, HttpResponse.BodyHandlers.ofString());
                if (r.statusCode() / 100 != 2) return "server";
                try {
                    if (Json.parse(r.body()) instanceof Map<?, ?> res && res.get("ticket") instanceof String id) return "ticket:" + id;
                } catch (Exception ignored) {
                }
                return "ok";
            } catch (java.net.UnknownHostException | java.net.ConnectException | java.net.http.HttpConnectTimeoutException e) {
                return "offline"; // kein Internet / Adresse nicht auflösbar / keine Verbindung
            } catch (Exception e) {
                Throwable c = e.getCause();
                if (c instanceof java.net.UnknownHostException || c instanceof java.net.ConnectException) return "offline";
                return "server";
            }
        }).thenAccept(res -> net.minecraft.client.Minecraft.getInstance().execute(() -> {
            if (res.equals("ok") || res.startsWith("ticket:")) lastSent = System.currentTimeMillis();
            if (res.startsWith("ticket:")) Inbox.addTicket(res.substring(7), subject, text);
            done.accept(res);
        }));
    }
}
