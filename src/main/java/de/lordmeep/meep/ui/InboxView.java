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

/** Inbox: Gespräch mit dem MeepOS-Team (Antworten auf Feedback), unten ein Feld zum Antworten. */
public final class InboxView {
    private InboxView() {}

    public static final class Model {
        public List<Inbox.Msg> messages = List.of();
        public TextField text;
        public boolean sending, checking;
        /** "offline", "server", "slow" oder null */
        public String error;
        public String status;
        /** Abstand vom unteren Ende des Verlaufs in Pixeln (0 = neueste Nachricht sichtbar) */
        public double scroll;
        public double maxScroll;
        /** Bereich des Verlaufs (für das Scrollen mit dem Mausrad) */
        public double listX, listY, listW, listH;
    }

    private static final double BUBBLE_MAX = 0.78;

    public static void draw(Ui u, Model m) {
        double[] p = AdvancedView.page(u, "Main menu", "Inbox", "Replies from the MeepOS team to your feedback");
        double x = p[0], w = p[1], top = p[2];
        double vh = u.f.vh;
        double cw = Math.min(760, w), cx = x + (w - cw) / 2;
        double ch = vh - top - 100;
        u.rr(cx, top, cw, ch, 20, c(0x0d1117, 0.78f));
        u.strokeRr(cx, top, cw, ch, 20, c(0xffffff, 0.08f));

        double ix = cx + 28, iw = cw - 56;
        double inputH = 96;
        double listTop = top + 20, listBottom = top + ch - inputH - 46;
        m.listX = cx;
        m.listY = listTop;
        m.listW = cw;
        m.listH = listBottom - listTop;

        if (m.messages.isEmpty()) empty(u, cx, listTop, cw, listBottom - listTop);
        else conversation(u, m, ix, iw, listTop, listBottom);

        // Antwortfeld
        double fy = listBottom + 14;
        u.rr(ix, fy - 8, iw, 1, 0, c(0xffffff, 0.06f));
        u.textArea("f:text", ix, fy + 6, iw, inputH, m.text, Fonts.inter(Fonts.MEDIUM, 14), 16, 21);
        double sy = fy + 6 + inputH + 10;
        String foot;
        int footCol = DIM;
        if (m.error != null) {
            foot = switch (m.error) {
                case "offline" -> "You seem to be offline. Your text is still here – try again in a moment.";
                case "slow" -> "That's a lot of messages – please wait a few minutes before sending more.";
                default -> "The MeepOS server didn't answer. Please try again in a moment.";
            };
            footCol = m.error.equals("offline") ? Theme.WARN : Theme.BAD;
        } else if (m.status != null) {
            foot = m.status;
        } else {
            foot = "Only what you write here is sent, with your MeepOS version. Your IP address isn't stored.";
        }
        u.text(u.fit(foot, Fonts.inter(Fonts.REGULAR, 12), iw), ix, sy, Fonts.inter(Fonts.REGULAR, 12), c(footCol));

        // Fußleiste
        double by = vh - 72;
        u.rr(0, by - 1, u.f.vw, 1, 0, c(0xffffff, 0.06f));
        double sbx = cx + cw - 150;
        boolean empty = m.text.text.isBlank();
        if (empty || m.sending) u.withAlpha(0.45f, () -> u.button("noop", sbx, by + 16, 150, 42, m.sending ? "Sending…" : "Send", Ui.Style.PRIMARY, "send"));
        else u.button("send", sbx, by + 16, 150, 42, "Send", Ui.Style.PRIMARY, "send");
        u.button("back", cx, by + 16, 120, 42, "Back", Ui.Style.SECONDARY, "arrow-left");
        String chk = m.checking ? "Checking…" : "Check for replies";
        if (m.checking) u.withAlpha(0.45f, () -> u.button("noop2", sbx - 12 - 190, by + 16, 190, 42, chk, Ui.Style.SECONDARY, "refresh"));
        else u.button("refresh", sbx - 12 - 190, by + 16, 190, 42, chk, Ui.Style.SECONDARY, "refresh");
    }

    private static void empty(Ui u, double cx, double y, double cw, double h) {
        Theme.Accent a = Theme.accent();
        double mx = cx + cw / 2, cy = y + h / 2 - 50;
        double r = 34;
        u.rr(mx - r, cy - r, r * 2, r * 2, r, c(a.c1(), 0.14f));
        u.strokeRr(mx - r, cy - r, r * 2, r * 2, r, c(lighten(a.c1()), 0.35f));
        u.drawIcon("mail", mx - 15, cy - 15, 30, c(lighten(a.c1())), 2.2f);
        Font tf = Fonts.display(20), sf = Fonts.inter(Fonts.REGULAR, 13.5f);
        String t = "No messages yet";
        u.text(t, mx - u.width(t, tf) / 2, cy + r + 20, tf, c(TEXT_BRIGHT));
        String l1 = "When you send feedback, the MeepOS team can answer you here.";
        String l2 = "You can also write to us directly below.";
        u.text(l1, mx - u.width(l1, sf) / 2, cy + r + 56, sf, c(SOFT));
        u.text(l2, mx - u.width(l2, sf) / 2, cy + r + 77, sf, c(MUTED));
    }

    private static void conversation(Ui u, Model m, double ix, double iw, double top, double bottom) {
        Theme.Accent a = Theme.accent();
        Font tf = Fonts.inter(Fonts.REGULAR, 14), hf = Fonts.inter(Fonts.SEMIBOLD, 12), df = Fonts.inter(Fonts.MEDIUM, 11.5f);
        double lineH = 20, pad = 14, gap = 16, maxW = iw * BUBBLE_MAX;
        // Höhen ausrechnen
        int n = m.messages.size();
        double[] hs = new double[n];
        double total = 0;
        for (int i = 0; i < n; i++) {
            Inbox.Msg msg = m.messages.get(i);
            int lines = u.wrapStarts(msg.text, tf, maxW - pad * 2).length;
            hs[i] = 22 + lines * lineH + pad * 2;
            total += hs[i] + gap;
        }
        double viewH = bottom - top;
        m.maxScroll = Math.max(0, total - viewH);
        m.scroll = Math.max(0, Math.min(m.scroll, m.maxScroll));
        Shape keep = u.g.getClip();
        u.g.clip(new java.awt.geom.Rectangle2D.Double(ix - 6, top, iw + 12, viewH));
        double y = bottom - total + m.scroll + gap;
        if (total < viewH) y = top; // wenige Nachrichten: oben anfangen
        for (int i = 0; i < n; i++) {
            Inbox.Msg msg = m.messages.get(i);
            double h = hs[i];
            if (y + h >= top && y <= bottom) {
                boolean me = "me".equals(msg.from);
                int[] starts = u.wrapStarts(msg.text, tf, maxW - pad * 2);
                double tw = 0;
                for (int s = 0; s < starts.length; s++) {
                    int e = s + 1 < starts.length ? starts[s + 1] : msg.text.length();
                    tw = Math.max(tw, u.width(msg.text.substring(starts[s], e).stripTrailing(), tf));
                }
                String who = me ? "You" : "MeepOS team";
                String when = when(msg.at);
                double headW = u.width(who, hf) + 10 + u.width(when, df);
                double bw = Math.min(maxW, Math.max(tw, headW) + pad * 2);
                double bx = me ? ix + iw - bw : ix;
                if (me) {
                    u.rr(bx, y, bw, h, 16, c(a.c1(), 0.16f));
                    u.strokeRr(bx, y, bw, h, 16, c(lighten(a.c1()), 0.28f));
                } else {
                    u.rr(bx, y, bw, h, 16, c(0xffffff, msg.read ? 0.05f : 0.08f));
                    u.strokeRr(bx, y, bw, h, 16, msg.read ? c(0xffffff, 0.08f) : c(lighten(a.c1()), 0.45f));
                }
                u.text(who, bx + pad, y + pad - 2, hf, c(me ? lighten(a.c1()) : TEXT_BRIGHT));
                u.text(when, bx + pad + u.width(who, hf) + 10, y + pad - 1, df, c(DIM));
                for (int s = 0; s < starts.length; s++) {
                    int e = s + 1 < starts.length ? starts[s + 1] : msg.text.length();
                    String line = msg.text.substring(starts[s], e).replace("\n", "");
                    u.text(line, bx + pad, y + pad + 20 + s * lineH, tf, c(TEXT));
                }
            }
            y += h + gap;
        }
        u.g.setClip(keep);
        u.hit("passive:list", ix, top, iw, viewH, 0);
    }

    private static String when(long at) {
        LocalDateTime t = LocalDateTime.ofInstant(Instant.ofEpochMilli(at), ZoneId.systemDefault());
        LocalDate d = t.toLocalDate(), today = LocalDate.now();
        String time = Fmt.time(t);
        if (d.equals(today)) return "Today " + time;
        if (d.equals(today.minusDays(1))) return "Yesterday " + time;
        return d.getDayOfMonth() + " " + d.getMonth().getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH) + " " + time;
    }
}
