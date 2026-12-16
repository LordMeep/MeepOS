package de.lordmeep.meep.screen;

import de.lordmeep.meep.MeepOS;
import de.lordmeep.meep.data.FeedbackSender;
import de.lordmeep.meep.ui.FeedbackView;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;
import net.minecraft.client.gui.screens.Screen;

/** Feedback-Formular. Gesendet wird nur auf Knopfdruck, und nur das, was der Spieler auswählt. */
public class MeepFeedbackScreen extends MeepScreen {

    private final Screen parent;
    private final FeedbackView.Model model = new FeedbackView.Model();
    private final TextField text = new TextField();
    private final TextField subject = new TextField();

    public MeepFeedbackScreen(Screen parent) {
        super("Feedback");
        this.parent = parent;
        setupFields(model, subject, text);
        fields.put("f:subject", subject);
        fields.put("f:text", text);
    }

    /** gleiche Felder wie in der Inbox („New ticket“) */
    static void setupFields(FeedbackView.Model model, TextField subject, TextField text) {
        text.multiline = true;
        text.enterNewline = true;
        text.maxLength = 2000;
        text.placeholder = "Write as much or as little as you like…";
        subject.maxLength = 80;
        subject.placeholder = "Subject – e.g. \"My notes are gone after an update\"";
        model.text = text;
        model.subject = subject;
    }

    @Override
    protected void init() {
        super.init();
        model.name = minecraft.getUser().getName();
        model.canSend = !MeepOS.FEEDBACK_ENDPOINT.isBlank();
        if (focusedField == null) focus(subject);
    }

    @Override
    protected boolean redrawAllOnHover() {
        return true; // Sterne bis zur Maus hervorheben
    }

    @Override
    protected String redrawKey() {
        return model.kind + model.rating + model.withName + model.withMods + model.sending + model.status + FeedbackView.ready(model) + model.sent + model.error;
    }

    @Override
    protected void draw(Ui u) {
        FeedbackView.draw(u, model);
    }

    private void send() {
        if (model.sending || !FeedbackView.ready(model)) return;
        if (FeedbackSender.tooSoon()) {
            model.status = "Thanks! Please wait a minute before sending more.";
            markDirty();
            return;
        }
        model.sending = true;
        model.error = null;
        FeedbackSender.send(model, res -> {
            model.sending = false;
            if (res.equals("ok") || res.startsWith("ticket:")) {
                model.sent = true; // Danke-Ansicht statt sofort schließen
            } else {
                model.error = res;
                model.status = null;
            }
            markDirty();
        });
        markDirty();
    }

    /** Klicks im Formular, die beide Fenster gleich behandeln. true = erledigt */
    static boolean formAction(FeedbackView.Model model, String id) {
        if (id.startsWith("kind:")) {
            model.kind = id.substring(5);
            if (model.kind.equals("bug")) model.withMods = true;
            return true;
        }
        if (id.startsWith("star:")) {
            int r = Integer.parseInt(id.substring(5));
            model.rating = model.rating == r ? 0 : r;
            return true;
        }
        switch (id) {
            case "t:name" -> model.withName = !model.withName;
            case "t:mods" -> model.withMods = !model.withMods;
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void onAction(String id) {
        if (!formAction(model, id)) {
            switch (id) {
                case "send" -> send();
                case "copy" -> {
                    minecraft.keyboardHandler.setClipboard(FeedbackSender.asText(model));
                    MeepToast.show("copy", "Feedback copied", "Paste it wherever you like – thank you!");
                }
                case "cancel", "back", "back:crumb", "done" -> onClose();
                case "again" -> {
                    model.sent = false;
                    model.error = null;
                    model.rating = 0;
                    model.status = null;
                    text.setText("");
                    subject.setText("");
                    focus(subject);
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
