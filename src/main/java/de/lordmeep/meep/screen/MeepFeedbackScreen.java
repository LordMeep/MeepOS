package de.lordmeep.meep.screen;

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

import de.lordmeep.meep.MeepOS;
import de.lordmeep.meep.data.Json;
import de.lordmeep.meep.ui.FeedbackView;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.screens.Screen;

/** Feedback-Formular. Gesendet wird nur auf Knopfdruck, und nur das, was der Spieler auswählt. */
public class MeepFeedbackScreen extends MeepScreen {

    private static long lastSent;

    private final Screen parent;
    private final FeedbackView.Model model = new FeedbackView.Model();
    private final TextField text = new TextField();

    public MeepFeedbackScreen(Screen parent) {
        super("Feedback");
        this.parent = parent;
        text.multiline = true;
        text.enterNewline = true;
        text.maxLength = 2000;
        text.placeholder = "Write as much or as little as you like…";
        fields.put("f:text", text);
        model.text = text;
    }

    @Override
    protected void init() {
        super.init();
        model.name = minecraft.getUser().getName();
        model.canSend = !MeepOS.FEEDBACK_ENDPOINT.isBlank();
        if (focusedField == null) focus(text);
    }

    @Override
    protected boolean redrawAllOnHover() {
        return true; // Sterne bis zur Maus hervorheben
    }

    @Override
    protected String redrawKey() {
        return model.kind + model.rating + model.withName + model.withMods + model.sending + model.status + text.text.isBlank() + model.sent + model.error;
    }

    @Override
    protected void draw(Ui u) {
        FeedbackView.draw(u, model);
    }

    private Map<String, Object> payload() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("kind", model.kind);
        if (model.rating > 0) m.put("rating", model.rating);
        m.put("message", text.text.trim());
        if (model.withName) m.put("player", model.name);
        // Briefkasten-ID: damit das Team in der MeepOS-Inbox antworten kann (nur wenn die Inbox an ist)
        if (de.lordmeep.meep.data.Inbox.enabled()) m.put("inbox", de.lordmeep.meep.data.Inbox.boxForSending());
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

    private String asText() {
        Map<String, Object> p = payload();
        StringBuilder sb = new StringBuilder("MeepOS feedback (" + p.get("kind") + ")");
        if (p.containsKey("rating")) sb.append(" · ").append(p.get("rating")).append("/5");
        sb.append("\n\n").append(p.get("message")).append("\n");
        if (p.containsKey("player")) sb.append("\n— ").append(p.get("player"));
        if (p.containsKey("mods")) sb.append("\n\nMeepOS ").append(p.get("meepos")).append(" · Minecraft ").append(p.get("minecraft"))
                .append("\nMods: ").append(String.join(", ", (List<String>) p.get("mods")));
        return sb.toString();
    }

    /** Betreff für das Ticket in der Inbox: Art + Anfang des Texts */
    private String ticketSubject(String text) {
        String label = "Feedback";
        for (String[] k : FeedbackView.KINDS) if (k[0].equals(model.kind)) label = switch (k[0]) {
            case "bug" -> "Bug";
            case "idea" -> "Idea";
            case "praise" -> "Praise";
            default -> "Feedback";
        };
        String first = text.strip().split("\\R", 2)[0];
        if (first.length() > 48) first = first.substring(0, 47).stripTrailing() + "…";
        return label + ": " + first;
    }

    private void send() {
        if (model.sending || text.text.isBlank()) return;
        if (System.currentTimeMillis() - lastSent < 60_000) {
            model.status = "Thanks! Please wait a minute before sending more.";
            markDirty();
            return;
        }
        model.sending = true;
        String body = Json.write(payload());
        String sentText = text.text.trim();
        model.error = null;
        CompletableFuture.supplyAsync(() -> {
            try {
                HttpRequest req = HttpRequest.newBuilder(URI.create(MeepOS.FEEDBACK_ENDPOINT)).timeout(Duration.ofSeconds(12))
                        .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
                HttpResponse<String> r = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build().send(req, HttpResponse.BodyHandlers.ofString());
                if (r.statusCode() / 100 != 2) return "server";
                // mit Inbox: der Server sagt, welches Ticket daraus wurde
                try {
                    if (Json.parse(r.body()) instanceof Map<?, ?> res && res.get("ticket") instanceof String id) return "ticket:" + id;
                } catch (Exception ignored) {
                }
                return "ok";
            } catch (java.net.UnknownHostException | java.net.ConnectException | java.net.http.HttpConnectTimeoutException e) {
                return "offline"; // kein Internet / Adresse nicht auflösbar / keine Verbindung
            } catch (Exception e) {
                // Zeitüberschreitung oder anderes Problem unterwegs: am wahrscheinlichsten der Server
                Throwable c = e.getCause();
                if (c instanceof java.net.UnknownHostException || c instanceof java.net.ConnectException) return "offline";
                return "server";
            }
        }).thenAccept(res -> minecraft.execute(() -> {
            model.sending = false;
            if (res.equals("ok") || res.startsWith("ticket:")) {
                lastSent = System.currentTimeMillis();
                if (res.startsWith("ticket:")) de.lordmeep.meep.data.Inbox.addTicket(res.substring(7), ticketSubject(sentText), sentText);
                model.sent = true; // Danke-Ansicht statt sofort schließen
            } else {
                model.error = res;
                model.status = null;
            }
            markDirty();
        }));
        markDirty();
    }

    @Override
    protected void onAction(String id) {
        if (id.startsWith("kind:")) {
            model.kind = id.substring(5);
            if (model.kind.equals("bug")) model.withMods = true;
        } else if (id.startsWith("star:")) {
            int r = Integer.parseInt(id.substring(5));
            model.rating = model.rating == r ? 0 : r;
        } else {
            switch (id) {
                case "t:name" -> model.withName = !model.withName;
                case "t:mods" -> model.withMods = !model.withMods;
                case "send" -> send();
                case "copy" -> {
                    minecraft.keyboardHandler.setClipboard(asText());
                    MeepToast.show("copy", "Feedback copied", "Paste it wherever you like – thank you!");
                }
                case "cancel", "back", "back:crumb", "done" -> onClose();
                case "again" -> {
                    model.sent = false;
                    model.error = null;
                    model.rating = 0;
                    model.status = null;
                    text.setText("");
                    focus(text);
                }
                default -> {
                }
            }
        }
        markDirty();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
