package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.awt.Shape;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import de.lordmeep.meep.data.Inbox;

/**
 * Inbox: links die Liste der eigenen Tickets, rechts das gewählte Ticket als Verlauf (wie ein Mail-Thread,
 * Einträge untereinander) mit Antwortfeld – oder das Formular für ein neues Ticket.
 */
public final class InboxView {
    private InboxView() {}

    public static final class Model {
        public List<Inbox.Ticket> tickets = List.of();
        /** gewähltes Ticket, oder null = Formular „Neues Ticket“ */
        public Inbox.Ticket selected;
        public TextField subject, text;
        public boolean sending, checking, confirmClose;
        /** Fehlercode ("offline", "server", "slow", "too-many-open", "closed") oder null */
        public String error;
        public String status;
        public double scroll, maxScroll;
        public double threadX, threadY, threadW, threadH;
    }

    private static final double LIST_W = 290;

    public static void draw(Ui u, Model m) {
        double[] p = AdvancedView.page(u, "Main menu", "Inbox", "Your tickets with the MeepOS team");
        double x = p[0], w = p[1], top = p[2];
        double vh = u.f.vh;
        double cw = Math.min(1180, w), cx = x + (w - cw) / 2;
        double ch = vh - top - 100;
        u.rr(cx, top, cw, ch, 20, c(0x0d1117, 0.78f));
        u.strokeRr(cx, top, cw, ch, 20, c(0xffffff, 0.08f));

        list(u, m, cx, top, LIST_W, ch);
        u.rr(cx + LIST_W, top + 16, 1, ch - 32, 0, c(0xffffff, 0.07f));
        double px = cx + LIST_W + 28, pw = cw - LIST_W - 56;
        if (m.selected == null) newTicket(u, m, px, top + 24, pw, ch - 48);
        else ticket(u, m, m.selected, px, top + 22, pw, ch - 44);

        // Fußleiste
        double by = vh - 72;
        u.rr(0, by - 1, u.f.vw, 1, 0, c(0xffffff, 0.06f));
        u.button("back", cx, by + 16, 120, 42, "Back", Ui.Style.SECONDARY, "arrow-left");
        double sbx = cx + cw - 170;
        if (m.selected == null) {
            boolean ok = Inbox.canOpen() && !m.subject.text.isBlank() && !m.text.text.isBlank() && !m.sending;
            String label = m.sending ? "Opening…" : "Open ticket";
            if (ok) u.button("open", sbx, by + 16, 170, 42, label, Ui.Style.PRIMARY, "send");
            else u.withAlpha(0.45f, () -> u.button("noop", sbx, by + 16, 170, 42, label, Ui.Style.PRIMARY, "send"));
        } else if (m.selected.open) {
            boolean ok = !m.text.text.isBlank() && !m.sending;
            String label = m.sending ? "Sending…" : "Send";
            if (ok) u.button("send", sbx, by + 16, 170, 42, label, Ui.Style.PRIMARY, "send");
            else u.withAlpha(0.45f, () -> u.button("noop", sbx, by + 16, 170, 42, label, Ui.Style.PRIMARY, "send"));
        }
        String chk = m.checking ? "Checking…" : "Check for replies";
        double rx = (m.selected != null && !m.selected.open) ? cx + cw - 190 : sbx - 12 - 190;
        if (m.checking || m.tickets.isEmpty()) u.withAlpha(0.45f, () -> u.button("noop2", rx, by + 16, 190, 42, chk, Ui.Style.SECONDARY, "refresh"));
        else u.button("refresh", rx, by + 16, 190, 42, chk, Ui.Style.SECONDARY, "refresh");
    }

    // ------------------------------------------------------------------ Liste links

    private static void list(Ui u, Model m, double x, double y, double w, double h) {
        Theme.Accent a = Theme.accent();
        double ix = x + 18, iw = w - 36;
        u.text("Tickets", ix + 4, y + 22, Fonts.inter(Fonts.SEMIBOLD, 12.5f), c(MUTED));
        String cnt = Inbox.openCount() + " / " + Inbox.MAX_OPEN + " open";
        Font cf = Fonts.inter(Fonts.MEDIUM, 11.5f);
        u.text(cnt, ix + iw - u.width(cnt, cf) - 4, y + 23, cf, c(DIM));
        double ry = y + 50;
        // „Neues Ticket“
        boolean newSel = m.selected == null;
        float hp = u.hp("new");
        u.rr(ix, ry, iw, 44, 12, c(newSel ? a.c1() : 0xffffff, newSel ? 0.16f : 0.03f + 0.04f * hp));
        u.strokeRr(ix, ry, iw, 44, 12, newSel ? c(lighten(a.c1()), 0.45f) : c(0xffffff, 0.07f));
        u.drawIcon("plus", ix + 14, ry + 13, 18, c(newSel ? lighten(a.c1()) : SOFT), 2f);
        u.textMid("New ticket", ix + 42, ry + 22, Fonts.inter(Fonts.SEMIBOLD, 13.5f), c(newSel ? TEXT_BRIGHT : SOFT));
        u.hit("new", ix, ry, iw, 44, 12);
        ry += 58;

        Shape keep = u.g.getClip();
        u.g.clip(new java.awt.geom.Rectangle2D.Double(x, ry - 4, w, y + h - ry - 10));
        if (m.tickets.isEmpty()) {
            Font f = Fonts.inter(Fonts.REGULAR, 12.5f);
            u.text("No tickets yet.", ix + 4, ry + 6, f, c(DIM));
        }
        for (Inbox.Ticket t : m.tickets) {
            String id = "t:" + t.id;
            boolean sel = m.selected != null && m.selected.id.equals(t.id);
            float th = u.hp(id);
            double rh = 62;
            u.rr(ix, ry, iw, rh, 12, c(sel ? 0xffffff : 0xffffff, sel ? 0.09f : 0.02f * th + 0.0f));
            if (sel) u.strokeRr(ix, ry, iw, rh, 12, c(0xffffff, 0.12f));
            Font tf = Fonts.inter(t.unread > 0 ? Fonts.SEMIBOLD : Fonts.MEDIUM, 13.5f);
            double dotW = t.unread > 0 ? 16 : 0;
            u.text(u.fit(t.subject, tf, iw - 28 - dotW), ix + 14, ry + 12, tf, c(t.open ? TEXT_BRIGHT : MUTED));
            if (t.unread > 0) {
                u.g.setPaint(c(lighten(a.c1())));
                u.g.fill(new java.awt.geom.Ellipse2D.Double(ix + iw - 22, ry + 16, 9, 9));
            }
            // Status-Chip + Datum
            String st = t.open ? "Open" : "Closed";
            Font sf = Fonts.inter(Fonts.SEMIBOLD, 10.5f);
            double sw = u.width(st, sf) + 14;
            int scol = t.open ? Theme.GOOD : DIM;
            u.rr(ix + 14, ry + 35, sw, 18, 9, c(scol, 0.14f));
            u.textMid(st, ix + 21, ry + 44, sf, c(scol));
            u.text(when(t.lastActivity()), ix + 14 + sw + 8, ry + 37, Fonts.inter(Fonts.REGULAR, 11.5f), c(DIM));
            u.hit(id, ix, ry, iw, rh, 12);
            ry += rh + 6;
        }
        u.g.setClip(keep);
    }

    // ------------------------------------------------------------------ Neues Ticket

    private static void newTicket(Ui u, Model m, double x, double y, double w, double h) {
        u.text("New ticket", x, y, Fonts.display(22), c(TEXT_BRIGHT));
        u.text(u.fit("A question, a problem or an idea – the MeepOS team answers here, usually within a few days.", Fonts.inter(Fonts.REGULAR, 13.5f), w),
                x, y + 36, Fonts.inter(Fonts.REGULAR, 13.5f), c(MUTED));
        double fy = y + 78;
        if (!Inbox.canOpen()) {
            double bh = 58;
            u.rr(x, fy, w, bh, 12, c(Theme.WARN, 0.10f));
            u.strokeRr(x, fy, w, bh, 12, c(Theme.WARN, 0.32f));
            u.drawIcon("info", x + 16, fy + 19, 20, c(Theme.WARN), 2f);
            u.text("You have " + Inbox.MAX_OPEN + " open tickets.", x + 48, fy + 12, Fonts.inter(Fonts.SEMIBOLD, 13.5f), c(TEXT_BRIGHT));
            u.text("Close one of them to open a new ticket.", x + 48, fy + 32, Fonts.inter(Fonts.REGULAR, 12.5f), c(SOFT));
            return;
        }
        u.text("Subject", x, fy, Fonts.inter(Fonts.SEMIBOLD, 12.5f), c(MUTED));
        u.textField("f:subject", x, fy + 22, w, 42, m.subject, Fonts.inter(Fonts.MEDIUM, 14), null, 0, 16);
        double ly = fy + 82;
        u.text("Message", x, ly, Fonts.inter(Fonts.SEMIBOLD, 12.5f), c(MUTED));
        double ah = Math.max(120, y + h - (ly + 22) - 40);
        u.textArea("f:text", x, ly + 22, w, ah, m.text, Fonts.inter(Fonts.MEDIUM, 14), 16, 21);
        foot(u, m, x, ly + 22 + ah + 14, w, "Only what you write here is sent, with your MeepOS version. Your IP address isn't stored.");
    }

    // ------------------------------------------------------------------ Ticket-Verlauf

    private static void ticket(Ui u, Model m, Inbox.Ticket t, double x, double y, double w, double h) {
        Theme.Accent a = Theme.accent();
        // Kopf: Betreff, Status, Schließen
        Font hf = Fonts.display(20);
        double closeW = t.open ? 150 : 0;
        u.text(u.fit(t.subject, hf, w - closeW - 20), x, y, hf, c(TEXT_BRIGHT));
        String st = t.open ? "Open" : "Closed";
        Font sf = Fonts.inter(Fonts.SEMIBOLD, 11);
        int scol = t.open ? Theme.GOOD : DIM;
        double sw = u.width(st, sf) + 16;
        u.rr(x, y + 34, sw, 20, 10, c(scol, 0.14f));
        u.textMid(st, x + 8, y + 44, sf, c(scol));
        u.text("Opened " + when(t.opened), x + sw + 10, y + 36, Fonts.inter(Fonts.REGULAR, 12), c(DIM));
        if (t.open) {
            if (m.confirmClose) {
                u.button("close:yes", x + w - 150, y - 4, 150, 36, "Close ticket?", Ui.Style.DANGER, "lock");
                u.button("close:no", x + w - 150 - 10 - 90, y - 4, 90, 36, "Cancel", Ui.Style.SECONDARY, null);
            } else {
                u.button("close", x + w - 150, y - 4, 150, 36, "Close ticket", Ui.Style.SECONDARY, "lock");
            }
        }
        double listTop = y + 70;
        double inputH = t.open ? 92 : 0;
        double listBottom = y + h - (t.open ? inputH + 44 : 30);
        u.rr(x, listTop - 10, w, 1, 0, c(0xffffff, 0.06f));
        thread(u, m, t, x, w, listTop, listBottom);
        if (t.open) {
            double fy = listBottom + 12;
            u.textArea("f:text", x, fy, w, inputH, m.text, Fonts.inter(Fonts.MEDIUM, 14), 16, 21);
            foot(u, m, x, fy + inputH + 10, w, "Only what you write here is sent, with your MeepOS version. Your IP address isn't stored.");
        } else {
            Font nf = Fonts.inter(Fonts.REGULAR, 12.5f);
            String note = "This ticket is closed. Open a new ticket if you need anything else.";
            u.text(u.fit(note, nf, w), x, listBottom + 8, nf, c(DIM));
        }
    }

    private static void thread(Ui u, Model m, Inbox.Ticket t, double x, double w, double top, double bottom) {
        Theme.Accent a = Theme.accent();
        Font tf = Fonts.inter(Fonts.REGULAR, 14), nf = Fonts.inter(Fonts.SEMIBOLD, 13), df = Fonts.inter(Fonts.REGULAR, 11.5f);
        double lineH = 21, padX = 18, gap = 0;
        int n = t.messages.size();
        double[] hs = new double[n];
        double total = 0;
        double textW = w - padX * 2;
        for (int i = 0; i < n; i++) {
            Inbox.Msg msg = t.messages.get(i);
            hs[i] = "system".equals(msg.from) ? 40 : 46 + u.wrapStarts(msg.text, tf, textW).length * lineH + 16;
            total += hs[i] + gap;
        }
        double viewH = bottom - top;
        m.threadX = x;
        m.threadY = top;
        m.threadW = w;
        m.threadH = viewH;
        m.maxScroll = Math.max(0, total - viewH);
        m.scroll = Math.max(0, Math.min(m.scroll, m.maxScroll));
        Shape keep = u.g.getClip();
        u.g.clip(new java.awt.geom.Rectangle2D.Double(x - 4, top, w + 8, viewH));
        double yy = total <= viewH ? top : bottom - total + m.scroll;
        for (int i = 0; i < n; i++) {
            Inbox.Msg msg = t.messages.get(i);
            double h = hs[i];
            if (yy + h >= top && yy <= bottom) {
                if ("system".equals(msg.from)) {
                    Font f = Fonts.inter(Fonts.MEDIUM, 12);
                    String s = msg.text + "  ·  " + when(msg.at);
                    double sw = u.width(s, f);
                    u.drawIcon("lock", x + (w - sw) / 2 - 22, yy + 11, 15, c(DIM), 1.8f);
                    u.text(s, x + (w - sw) / 2, yy + 12, f, c(DIM));
                } else {
                    boolean me = "me".equals(msg.from);
                    // ein Eintrag: schmale Farbkante links, Name und Zeit, Text darunter
                    u.rr(x, yy + 6, w, h - 12, 12, c(0xffffff, me ? 0.025f : 0.05f));
                    u.rr(x, yy + 6, 3, h - 12, 1.5, me ? c(0xffffff, 0.18f) : c(lighten(a.c1()), 0.9f));
                    String who = me ? "You" : "MeepOS team";
                    u.text(who, x + padX, yy + 18, nf, c(me ? SOFT : lighten(a.c1())));
                    String tm = when(msg.at);
                    u.text(tm, x + w - padX - u.width(tm, df), yy + 19, df, c(DIM));
                    int[] starts = u.wrapStarts(msg.text, tf, textW);
                    for (int s = 0; s < starts.length; s++) {
                        int e = s + 1 < starts.length ? starts[s + 1] : msg.text.length();
                        String line = msg.text.substring(starts[s], e).replace("\n", "");
                        u.text(line, x + padX, yy + 44 + s * lineH, tf, c(TEXT));
                    }
                }
            }
            yy += h + gap;
        }
        u.g.setClip(keep);
    }

    private static void foot(Ui u, Model m, double x, double y, double w, String normal) {
        String foot;
        int col = DIM;
        if (m.error != null) {
            foot = switch (m.error) {
                case "offline" -> "You seem to be offline. Your text is still here – try again in a moment.";
                case "slow" -> "That's a lot of messages – please wait a bit before sending more.";
                case "too-many-open" -> "You have " + Inbox.MAX_OPEN + " open tickets. Close one of them to open a new ticket.";
                case "closed" -> "This ticket has been closed in the meantime.";
                default -> "The MeepOS server didn't answer. Please try again in a moment.";
            };
            col = m.error.equals("offline") ? Theme.WARN : Theme.BAD;
        } else if (m.status != null) {
            foot = m.status;
        } else {
            foot = normal;
        }
        u.text(u.fit(foot, Fonts.inter(Fonts.REGULAR, 12), w), x, y, Fonts.inter(Fonts.REGULAR, 12), c(col));
    }

    static String when(long at) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault());
        LocalDate d = t.toLocalDate(), today = LocalDate.now();
        String time = Fmt.time(t);
        if (d.equals(today)) return "Today " + time;
        if (d.equals(today.minusDays(1))) return "Yesterday " + time;
        return d.getDayOfMonth() + " " + d.getMonth().getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH)
                + (d.getYear() != today.getYear() ? " " + d.getYear() : "");
    }
}
