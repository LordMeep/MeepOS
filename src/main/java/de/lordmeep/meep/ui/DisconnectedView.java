package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.BAD;
import static de.lordmeep.meep.ui.Theme.DIM;
import static de.lordmeep.meep.ui.Theme.MUTED;
import static de.lordmeep.meep.ui.Theme.TEXT;
import static de.lordmeep.meep.ui.Theme.TEXT_BRIGHT;
import static de.lordmeep.meep.ui.Ui.c;

import java.awt.Font;
import java.util.ArrayList;
import java.util.List;

/** „Connection lost“ mit Grund, Erklärung, Session-Zeit, Serverstatus, Reconnect. Reines Java. Aktionen: back, reconnect, stop. */
public final class DisconnectedView {

    public static final class Model {
        public String title = "Connection lost";
        public String server;            // null = unbekannt
        public String reason = "";
        public String explanation = "";
        public String session;           // null = ausblenden
        public String status = "";       // Serverstatus
        public int statusColor = MUTED;
        public String backLabel = "Back to servers";
        public boolean canReconnect;
        public int countdown = -1;       // Sekunden bis Auto-Reconnect, -1 = aus
    }

    private DisconnectedView() {
    }

    public static void draw(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.55f));
        double cw = 560, x = (vw - cw) / 2, cx = vw / 2;

        Font rf = Fonts.inter(Fonts.MEDIUM, 14.5f);
        List<String> reasonLines = wrap(u, m.reason, rf, cw - 48, 5);
        Font ef = Fonts.inter(Fonts.REGULAR, 12.5f);
        List<String> explLines = wrap(u, m.explanation, ef, cw - 48, 3);
        double boxH = 20 + 18 + reasonLines.size() * 21 + (explLines.isEmpty() ? 0 : 6 + explLines.size() * 18) + 18;
        double total = 72 + 20 + 40 + 26 + 22 + boxH + (m.session != null || !m.status.isEmpty() ? 14 + 40 : 0) + 24 + 48 + (m.countdown >= 0 ? 34 : 0);
        double y = Math.max(30, (vh - total) / 2);

        // Symbol
        u.rr(cx - 36, y, 72, 72, 22, c(BAD, 0.14f));
        u.strokeRr(cx - 36, y, 72, 72, 22, c(BAD, 0.3f));
        u.drawIcon("wifi-off", cx - 18, y + 18, 36, c(0xfca5a5), 2f);
        y += 72 + 20;

        Font tf = Fonts.display(30);
        String title = u.fit(m.title, tf, cw);
        u.text(title, cx - u.width(title, tf) / 2, y, tf, c(TEXT_BRIGHT));
        y += 40;
        Font sf = Fonts.inter(Fonts.REGULAR, 14);
        if (m.server != null) {
            String pre = m.session != null ? "You were disconnected from " : "Couldn't connect to ";
            Font bf = Fonts.inter(Fonts.BOLD, 14);
            String name = u.fit(m.server, bf, cw - u.width(pre, sf));
            double w = u.width(pre, sf) + u.width(name, bf);
            double sx = cx - w / 2;
            sx += u.text(pre, sx, y, sf, c(MUTED));
            u.text(name, sx, y, bf, c(TEXT));
        }
        y += 26 + 22;

        // Grund
        u.glass(x, y, cw, boxH, 18);
        double by = y + 20;
        u.text("REASON", x + 24, by, Fonts.inter(Fonts.BOLD, 11.5f), c(DIM));
        by += 18;
        for (String line : reasonLines) {
            u.text(line, x + 24, by, rf, c(TEXT_BRIGHT));
            by += 21;
        }
        if (!explLines.isEmpty()) {
            by += 6;
            for (String line : explLines) {
                u.text(line, x + 24, by, ef, c(MUTED));
                by += 18;
            }
        }
        y += boxH;

        // Session + Status
        if (m.session != null || !m.status.isEmpty()) {
            y += 14;
            Font lf = Fonts.inter(Fonts.REGULAR, 12.5f), vf = Fonts.inter(Fonts.BOLD, 12.5f);
            boolean both = m.session != null && !m.status.isEmpty();
            double half = both ? (cw - 12) / 2 : cw;
            if (m.session != null) {
                u.rr(x, y, half, 40, 12, c(0xffffff, 0.04f));
                double lx = x + 16 + u.textMid("Session ", x + 16, y + 20, lf, c(MUTED));
                u.textMid(m.session, lx, y + 20, vf, c(TEXT));
            }
            if (!m.status.isEmpty()) {
                double sx = both ? x + half + 12 : x;
                u.rr(sx, y, half, 40, 12, c(0xffffff, 0.04f));
                double lx = sx + 16 + u.textMid("Server status ", sx + 16, y + 20, lf, c(MUTED));
                u.rr(lx, y + 16, 8, 8, 4, c(m.statusColor));
                u.textMid(m.status, lx + 14, y + 20, vf, c(m.statusColor));
            }
            y += 40;
        }

        // Buttons
        y += 24;
        if (m.canReconnect) {
            double half = (cw - 12) / 2;
            u.button("back", x, y, half, 48, m.backLabel, Ui.Style.SECONDARY, null);
            u.button("reconnect", x + half + 12, y, half, 48, m.session != null ? "Reconnect" : "Try again", Ui.Style.PRIMARY, "refresh");
        } else {
            u.button("back", x, y, cw, 48, m.backLabel, Ui.Style.PRIMARY, null);
        }
        y += 48;
        if (m.countdown >= 0) {
            Font cf = Fonts.inter(Fonts.REGULAR, 12.5f);
            String t = "Auto-reconnect in " + m.countdown + " s · ";
            Font stop = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
            double w = u.width(t, cf) + u.width("Stop", stop);
            double sx = cx - w / 2;
            sx += u.text(t, sx, y + 16, cf, c(MUTED));
            float p = u.hp("stop");
            u.text("Stop", sx, y + 16, stop, c(Ui.mix(0x7dd3fc, 0xbae6fd, p)));
            u.hit("stop", sx - 4, y + 10, u.width("Stop", stop) + 8, 24, 6);
        }
    }

    /** Text an Wortgrenzen umbrechen (auch an vorhandenen Zeilenumbrüchen), höchstens maxLines Zeilen. */
    public static List<String> wrap(Ui u, String text, Font f, double maxW, int maxLines) {
        List<String> out = new ArrayList<>();
        if (text == null || text.isBlank()) return out;
        for (String para : text.split("\n")) {
            String line = "";
            for (String word : para.trim().split(" +")) {
                String next = line.isEmpty() ? word : line + " " + word;
                if (u.width(next, f) <= maxW || line.isEmpty()) {
                    line = next;
                } else {
                    out.add(line);
                    line = word;
                }
            }
            if (!line.isEmpty()) out.add(line);
        }
        if (out.size() > maxLines) {
            List<String> cut = new ArrayList<>(out.subList(0, maxLines));
            cut.set(maxLines - 1, u.fit(cut.get(maxLines - 1) + " …", f, maxW));
            return cut;
        }
        for (int i = 0; i < out.size(); i++) out.set(i, u.fit(out.get(i), f, maxW));
        return out;
    }
}
