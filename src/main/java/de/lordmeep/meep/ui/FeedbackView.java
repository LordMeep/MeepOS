package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;

/** Feedback wie ein kurzer Brief: Art, optional Sterne, Text, und was mitgeschickt wird. */
public final class FeedbackView {
    private FeedbackView() {}

    public static final String[][] KINDS = {
            {"bug", "Something's broken", "bug"},
            {"idea", "Idea or wish", "bolt"},
            {"praise", "I like it", "heart"},
            {"other", "Something else", "message"},
    };

    public static final class Model {
        public String kind = "idea";
        public int rating;
        public TextField text;
        /** Betreff – wird in der Inbox der Name des Tickets */
        public TextField subject;
        public boolean withName, withMods = true, canSend, sending;
        public String name = "";
        public String status;
        /** nach dem erfolgreichen Senden: Danke-Ansicht statt Formular */
        public boolean sent;
        /** letzter Sendefehler: "offline" oder "server", sonst null */
        public String error;
    }

    public static void draw(Ui u, Model m) {
        double[] p = AdvancedView.page(u, "Settings", "Feedback", "Read by the developer – thank you!");
        double x = p[0], w = p[1], top = p[2];
        Theme.Accent a = Theme.accent();
        double cw = Math.min(720, w), cx = x + (w - cw) / 2;
        double vh = u.f.vh;
        double ch = vh - top - 100;
        // Brief
        u.rr(cx, top, cw, ch, 20, c(0x0d1117, 0.78f));
        u.strokeRr(cx, top, cw, ch, 20, c(0xffffff, 0.08f));
        if (m.sent) {
            thanks(u, m, cx, top, cw, ch);
            return;
        }
        form(u, m, cx + 32, cw - 64, top + 26, top + ch);

        // Fußleiste
        double fy = vh - 72;
        u.rr(0, fy - 1, u.f.vw, 1, 0, c(0xffffff, 0.06f));
        double sbx = cx + cw - 150;
        boolean empty = !ready(m);
        if (m.canSend && m.error != null && !m.sending) {
            // nach einem Fehler: nochmal versuchen oder Text kopieren
            u.button("send", sbx, fy + 16, 150, 42, "Try again", Ui.Style.PRIMARY, "refresh");
            u.button("copy", sbx - 12 - 150, fy + 16, 150, 42, "Copy text", Ui.Style.SECONDARY, "copy");
            u.button("cancel", sbx - 24 - 150 - 120, fy + 16, 120, 42, "Cancel", Ui.Style.SECONDARY, null);
            return;
        }
        if (m.canSend) {
            if (empty || m.sending) u.withAlpha(0.45f, () -> u.button("noop", sbx, fy + 16, 150, 42, m.sending ? "Sending…" : "Send", Ui.Style.PRIMARY, "send"));
            else u.button("send", sbx, fy + 16, 150, 42, "Send", Ui.Style.PRIMARY, "send");
        } else {
            if (m.text.text.isBlank()) u.withAlpha(0.45f, () -> u.button("noop", sbx, fy + 16, 150, 42, "Copy text", Ui.Style.PRIMARY, "copy"));
            else u.button("copy", sbx, fy + 16, 150, 42, "Copy text", Ui.Style.PRIMARY, "copy");
        }
        u.button("cancel", sbx - 12 - 120, fy + 16, 120, 42, "Cancel", Ui.Style.SECONDARY, null);
    }

    /** Betreff und Text ausgefüllt? */
    public static boolean ready(Model m) {
        return !m.text.text.isBlank() && (m.subject == null || !m.subject.text.isBlank());
    }

    /**
     * Das Formular selbst (ohne Seite, Karte und Knöpfe) – auch die Inbox benutzt es für „New ticket“.
     * ix/iw = Inhaltsbreite, y = oberer Rand des Inhalts, bottom = unterer Rand der Karte.
     */
    public static void form(Ui u, Model m, double ix, double iw, double y, double bottom) {
        Theme.Accent a = Theme.accent();
        u.text("Hey,", ix, y, Fonts.display(22), c(TEXT_BRIGHT));
        y += 38;
        u.text("What is it about?", ix, y, Fonts.inter(Fonts.SEMIBOLD, 12.5f), c(MUTED));
        y += 22;
        double bx = ix;
        for (String[] k : KINDS) {
            boolean on = k[0].equals(m.kind);
            String id = "kind:" + k[0];
            float hp = u.hp(id);
            Font f = Fonts.inter(Fonts.SEMIBOLD, 13);
            double bw = u.width(k[1], f) + 48;
            u.rr(bx, y, bw, 36, 18, c(on ? a.c1() : 0xffffff, on ? 0.18f : 0.04f + 0.05f * hp));
            if (on) u.strokeRr(bx, y, bw, 36, 18, c(lighten(a.c1()), 0.55f));
            u.drawIcon(k[2], bx + 13, y + 9, 18, c(on ? lighten(a.c1()) : MUTED), 2f);
            u.textMid(k[1], bx + 36, y + 18, f, c(on ? TEXT_BRIGHT : SOFT));
            u.hit(id, bx, y, bw, 36, 18);
            bx += bw + 8;
        }
        y += 52;
        u.text("How do you like MeepOS so far?  (optional)", ix, y, Fonts.inter(Fonts.SEMIBOLD, 12.5f), c(MUTED));
        y += 22;
        int hoverStar = 0;
        if (u.f.hover != null && u.f.hover.startsWith("star:")) hoverStar = Integer.parseInt(u.f.hover.substring(5));
        for (int i = 1; i <= 5; i++) {
            String id = "star:" + i;
            boolean on = hoverStar > 0 ? i <= hoverStar : i <= m.rating;
            int col = hoverStar > 0 ? (on ? 0xfde68a : DIM) : (on ? 0xfbbf24 : DIM);
            u.drawIcon("star", ix + (i - 1) * 34, y, 26, c(col), on ? 2.4f : 1.8f);
            u.hit(id, ix + (i - 1) * 34 - 3, y - 3, 32, 32, 8);
        }
        y += 44;
        if (m.subject != null) {
            u.textField("f:subject", ix, y, iw, 42, m.subject, Fonts.inter(Fonts.MEDIUM, 14), null, 0, 16);
            y += 54;
        }
        double th = Math.max(90, bottom - y - 150);
        u.textArea("f:text", ix, y, iw, th, m.text, Fonts.inter(Fonts.MEDIUM, 14), 16, 21);
        y += th + 14;
        // Was mitgeschickt wird
        u.toggle("t:name", ix, y, m.withName);
        // feste Beschriftung: der Schalter sagt immer dasselbe, an = mit Namen, aus = anonym
        Font lf = Fonts.inter(Fonts.MEDIUM, 13.5f);
        u.text("Include my name (" + (m.withName ? m.name : "Anonymous") + ")", ix + 54, y + 3, lf, c(SOFT));
        u.hit("t:name", ix, y, iw / 2, 26, 8);
        u.toggle("t:mods", ix + iw / 2, y, m.withMods);
        u.text("Include version and mod list", ix + iw / 2 + 54, y + 3, Fonts.inter(Fonts.MEDIUM, 13.5f), c(SOFT));
        u.hit("t:mods", ix + iw / 2, y, iw / 2, 26, 8);
        y += 40;
        if (m.error != null) {
            // deutlicher Hinweis, warum es nicht ging
            boolean off = m.error.equals("offline");
            int col = off ? Theme.WARN : Theme.BAD;
            String head = off ? "You seem to be offline." : "The feedback server didn't answer.";
            String sub = off ? "Check your connection and try again – your text is still here." : "Please try again in a moment, or copy your text and post it on Discord.";
            double bh = 52;
            u.rr(ix, y - 6, iw, bh, 12, c(col, 0.12f));
            u.strokeRr(ix, y - 6, iw, bh, 12, c(col, 0.35f));
            u.drawIcon(off ? "wifi-off" : "alert", ix + 14, y + 7, 20, c(col), 2f);
            u.text(u.fit(head, Fonts.inter(Fonts.SEMIBOLD, 13.5f), iw - 60), ix + 46, y + 2, Fonts.inter(Fonts.SEMIBOLD, 13.5f), c(TEXT_BRIGHT));
            u.text(u.fit(sub, Fonts.inter(Fonts.REGULAR, 12), iw - 60), ix + 46, y + 22, Fonts.inter(Fonts.REGULAR, 12), c(SOFT));
        } else {
            String foot = m.status != null ? m.status
                    : m.canSend ? "Nothing is sent until you press Send. Your IP address isn't stored."
                    : "Sending from the game goes live with the release. Until then you can copy your feedback.";
            u.text(u.fit(foot, Fonts.inter(Fonts.REGULAR, 12), iw), ix, y, Fonts.inter(Fonts.REGULAR, 12), c(DIM));
        }
    }

    /** Bestätigung nach dem Senden */
    private static void thanks(Ui u, Model m, double cx, double top, double cw, double ch) {
        Theme.Accent a = Theme.accent();
        double mx = cx + cw / 2, cy = top + ch / 2 - 40;
        double r = 40;
        u.shadow(mx - r, cy - r + 6, r * 2, r * 2, r, 0.35f, a.c1());
        u.rr(mx - r, cy - r, r * 2, r * 2, r, de.lordmeep.meep.ui.Ui.lg(mx - r, cy - r, mx + r, cy + r, a.c1(), a.c2()));
        u.drawIcon("check", mx - 18, cy - 18, 36, c(a.onAccent()), 3.2f);
        Font tf = Fonts.display(26), sf = Fonts.inter(Fonts.REGULAR, 14.5f);
        String title = "Thank you!";
        u.text(title, mx - u.width(title, tf) / 2, cy + r + 24, tf, c(TEXT_BRIGHT));
        String l1 = "Your feedback has been delivered.";
        String l2 = de.lordmeep.meep.data.Inbox.enabled() ? "I read every message. If I answer, you'll find it in your inbox (the letter in the main menu)."
                : "I read every message – it really helps make MeepOS better.";
        u.text(l1, mx - u.width(l1, sf) / 2, cy + r + 66, sf, c(SOFT));
        u.text(l2, mx - u.width(l2, sf) / 2, cy + r + 88, sf, c(MUTED));

        double fy = u.f.vh - 72;
        u.rr(0, fy - 1, u.f.vw, 1, 0, c(0xffffff, 0.06f));
        double sbx = cx + cw - 150;
        u.button("done", sbx, fy + 16, 150, 42, "Done", Ui.Style.PRIMARY, null);
        u.button("again", sbx - 12 - 170, fy + 16, 170, 42, "Send another", Ui.Style.SECONDARY, null);
    }
}
