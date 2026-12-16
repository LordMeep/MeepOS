package de.lordmeep.meep.screen;

import de.lordmeep.meep.data.Inbox;
import de.lordmeep.meep.ui.InboxView;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;
import net.minecraft.client.gui.screens.Screen;

/** Inbox: eigene Tickets mit dem MeepOS-Team – lesen, antworten, schließen, neue öffnen. */
public class MeepInboxScreen extends MeepScreen {

    private static long lastSent;
    /** zuletzt angesehenes Ticket (bleibt beim Wiederöffnen gewählt) */
    private static String lastSelected;

    private final Screen parent;
    private final InboxView.Model model = new InboxView.Model();
    private final TextField subject = new TextField();
    private final TextField formText = new TextField();
    private final TextField text = new TextField();
    private final de.lordmeep.meep.ui.FeedbackView.Model form = new de.lordmeep.meep.ui.FeedbackView.Model();

    public MeepInboxScreen(Screen parent) {
        super("Inbox");
        this.parent = parent;
        MeepFeedbackScreen.setupFields(form, subject, formText);
        form.canSend = true;
        text.multiline = true;
        text.enterNewline = true;
        text.maxLength = 2000;
        text.placeholder = "Write a reply…";
        fields.put("f:subject", subject);
        fields.put("f:text", formText);
        fields.put("f:reply", text);
        model.form = form;
        model.text = text;
    }

    @Override
    protected void init() {
        super.init();
        form.name = minecraft.getUser().getName();
        reload();
        if (model.selected == null && lastSelected != null) select(Inbox.ticket(lastSelected));
        else if (model.selected == null && !model.tickets.isEmpty()) {
            // ungelesenes Ticket zuerst, sonst das neueste
            Inbox.Ticket pick = model.tickets.stream().filter(t -> t.unread > 0).findFirst().orElse(model.tickets.get(0));
            select(pick);
        } else {
            select(model.selected);
        }
        refresh(false);
    }

    private void reload() {
        model.tickets = Inbox.tickets();
        if (model.selected != null) model.selected = Inbox.ticket(model.selected.id);
    }

    private void select(Inbox.Ticket t) {
        model.selected = t;
        model.scroll = 0;
        model.error = null;
        model.status = null;
        model.confirmClose = false;
        lastSelected = t == null ? null : t.id;
        if (t != null) Inbox.markRead(t.id);
        form.error = null;
        form.status = null;
        reload();
        focus(t == null ? subject : text);
        markDirty();
    }

    private void refresh(boolean byHand) {
        lastPoll = System.currentTimeMillis();
        model.checking = true;
        if (byHand) model.status = null;
        markDirty();
        Inbox.fetch(byHand, n -> {
            reload();
            if (model.selected != null) Inbox.markRead(model.selected.id);
            reload();
            model.scroll = 0;
            model.status = n == 1 ? "1 new reply." : n + " new replies.";
            markDirty();
        }, () -> {
            model.checking = false;
            reload();
            if (byHand && model.status == null && model.error == null) model.status = "No new replies.";
            markDirty();
        });
    }

    /** Solange die Inbox offen ist: alle 15 Sekunden still nach Antworten sehen */
    private long lastPoll = System.currentTimeMillis();

    @Override
    public void tick() {
        super.tick();
        long now = System.currentTimeMillis();
        if (now - lastPoll < 15_000 || model.checking || Inbox.openCount() == 0) return;
        lastPoll = now;
        Inbox.fetch(true, n -> {
            reload();
            if (model.selected != null) Inbox.markRead(model.selected.id);
            reload();
            model.scroll = 0;
            markDirty();
        }, () -> {
            reload();
            markDirty();
        });
    }

    @Override
    protected String redrawKey() {
        StringBuilder k = new StringBuilder();
        for (Inbox.Ticket t : model.tickets) k.append(t.id).append(t.open).append(t.unread).append(t.messages.size()).append(',');
        return k + "|" + (model.selected == null ? "-" : model.selected.id) + model.sending + model.checking + model.confirmClose + model.error + model.status
                + text.text.isBlank() + "|" + Math.round(model.scroll) + Inbox.canOpen()
                + "|" + form.kind + form.rating + form.withName + form.withMods + form.sending + form.status + form.error + de.lordmeep.meep.ui.FeedbackView.ready(form);
    }

    @Override
    protected void draw(Ui u) {
        InboxView.draw(u, model);
    }

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        if (model.selected == null || model.maxScroll <= 0) return false;
        if (vx < model.threadX || vx > model.threadX + model.threadW || vy < model.threadY || vy > model.threadY + model.threadH) return false;
        model.scroll = Math.max(0, Math.min(model.maxScroll, model.scroll + amount * 40));
        return true;
    }

    private boolean tooFast() {
        if (System.currentTimeMillis() - lastSent < 10_000) {
            model.status = "Please wait a few seconds before sending again.";
            markDirty();
            return true;
        }
        return false;
    }

    /** „New ticket“ – geht genau wie „Send feedback“ raus und wird zum Ticket. */
    private void openTicket() {
        if (form.sending || !de.lordmeep.meep.ui.FeedbackView.ready(form) || !Inbox.canOpen()) return;
        if (de.lordmeep.meep.data.FeedbackSender.tooSoon()) {
            form.status = "Please wait a minute before sending more.";
            markDirty();
            return;
        }
        form.sending = true;
        form.error = null;
        form.status = null;
        markDirty();
        de.lordmeep.meep.data.FeedbackSender.send(form, res -> {
            form.sending = false;
            if (res.startsWith("ticket:")) {
                subject.setText("");
                formText.setText("");
                form.rating = 0;
                reload();
                select(Inbox.ticket(res.substring(7)));
                model.status = "Sent. You'll find the answer here.";
            } else if (res.equals("ok")) {
                subject.setText("");
                formText.setText("");
                // kein Ticket zurück: Limit erreicht – oder der Server hat die Inbox (noch) nicht eingerichtet
                form.status = Inbox.canOpen() ? "Sent as feedback – but the inbox server didn't open a ticket. Please try again later."
                        : "Sent – but as plain feedback, because you already have " + Inbox.MAX_OPEN + " open tickets.";
            } else {
                form.error = res;
            }
            markDirty();
        });
    }

    private void send() {
        Inbox.Ticket t = model.selected;
        String msg = text.text.trim();
        if (t == null || !t.open || model.sending || msg.isEmpty() || tooFast()) return;
        model.sending = true;
        model.error = null;
        model.status = null;
        markDirty();
        Inbox.send(t.id, msg, null, res -> {
            model.sending = false;
            if (res.equals("ok")) {
                lastSent = System.currentTimeMillis();
                text.setText("");
                model.scroll = 0;
                model.status = "Sent.";
            } else {
                model.error = res;
            }
            reload();
            markDirty();
        });
    }

    private void closeTicket() {
        Inbox.Ticket t = model.selected;
        if (t == null || !t.open || model.sending) return;
        model.sending = true;
        model.confirmClose = false;
        markDirty();
        Inbox.close(t.id, res -> {
            model.sending = false;
            if (res.equals("ok")) {
                text.setText("");
                model.status = null;
                model.error = null;
            } else {
                model.error = res;
            }
            reload();
            markDirty();
        });
    }

    @Override
    protected boolean redrawAllOnHover() {
        return model.selected == null; // Sterne im Formular bis zur Maus hervorheben
    }

    @Override
    protected void onAction(String id) {
        if (model.selected == null && MeepFeedbackScreen.formAction(form, id)) {
            markDirty();
            return;
        }
        if (id.startsWith("t:") && !id.startsWith("t:name") && !id.startsWith("t:mods")) {
            select(Inbox.ticket(id.substring(2)));
            return;
        }
        switch (id) {
            case "new" -> select(null);
            case "open" -> openTicket();
            case "send" -> send();
            case "close" -> model.confirmClose = true;
            case "close:no" -> model.confirmClose = false;
            case "close:yes" -> closeTicket();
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
