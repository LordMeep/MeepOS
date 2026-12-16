package de.lordmeep.meep.screen;

import de.lordmeep.meep.data.Inbox;
import de.lordmeep.meep.ui.InboxView;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;
import net.minecraft.client.gui.screens.Screen;

/** Inbox: Antworten vom MeepOS-Team lesen und darauf antworten. */
public class MeepInboxScreen extends MeepScreen {

    private static long lastSent;

    private final Screen parent;
    private final InboxView.Model model = new InboxView.Model();
    private final TextField text = new TextField();

    public MeepInboxScreen(Screen parent) {
        super("Inbox");
        this.parent = parent;
        text.multiline = true;
        text.enterNewline = true;
        text.maxLength = 2000;
        text.placeholder = "Write a message to the MeepOS team…";
        fields.put("f:text", text);
        model.text = text;
    }

    @Override
    protected void init() {
        super.init();
        reload();
        Inbox.markAllRead();
        if (focusedField == null) focus(text);
        refresh(false);
    }

    private void reload() {
        model.messages = Inbox.messages();
    }

    private void refresh(boolean byHand) {
        model.checking = true;
        model.status = null;
        markDirty();
        Inbox.fetch(true, n -> {
            reload();
            model.scroll = 0;
            if (minecraft.gui.screen() == this) Inbox.markAllRead();
            markDirty();
        });
        // fetch meldet sich nur bei neuen Nachrichten – den Knopf nach kurzer Zeit wieder freigeben
        new Thread(() -> {
            try {
                Thread.sleep(1500);
            } catch (InterruptedException ignored) {
            }
            minecraft.execute(() -> {
                model.checking = false;
                if (byHand && Inbox.unread() == 0 && model.error == null) model.status = "No new replies.";
                markDirty();
            });
        }, "MeepOS-Inbox").start();
    }

    @Override
    protected String redrawKey() {
        return model.messages.size() + "|" + model.sending + model.checking + model.error + model.status + text.text.isBlank() + "|" + Math.round(model.scroll);
    }

    @Override
    protected void draw(Ui u) {
        InboxView.draw(u, model);
    }

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        if (model.maxScroll <= 0) return false;
        if (vx < model.listX || vx > model.listX + model.listW || vy < model.listY || vy > model.listY + model.listH) return false;
        model.scroll = Math.max(0, Math.min(model.maxScroll, model.scroll + amount * 40));
        return true;
    }

    private void send() {
        String msg = text.text.trim();
        if (model.sending || msg.isEmpty()) return;
        if (System.currentTimeMillis() - lastSent < 20_000) {
            model.status = "Please wait a few seconds before sending another message.";
            markDirty();
            return;
        }
        model.sending = true;
        model.error = null;
        model.status = null;
        markDirty();
        Inbox.send(msg, null, res -> {
            model.sending = false;
            if (res.equals("ok")) {
                lastSent = System.currentTimeMillis();
                text.setText("");
                reload();
                model.scroll = 0;
                model.status = "Sent. You'll find the answer here.";
            } else {
                model.error = res;
            }
            markDirty();
        });
    }

    @Override
    protected void onAction(String id) {
        switch (id) {
            case "send" -> send();
            case "refresh" -> refresh(true);
            case "back", "back:crumb" -> onClose();
            default -> {
            }
        }
        markDirty();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
