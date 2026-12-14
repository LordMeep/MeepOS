package de.lordmeep.meep.ui;

import java.awt.Font;

import static de.lordmeep.meep.ui.Theme.MUTED;
import static de.lordmeep.meep.ui.Theme.SOFT;
import static de.lordmeep.meep.ui.Theme.TEXT;
import static de.lordmeep.meep.ui.Theme.TEXT_BRIGHT;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lg;
import static de.lordmeep.meep.ui.Ui.lighten;

/** Pausemenü (reines Zeichnen). */
public final class PauseView {

    private PauseView() {}

    public static final class Model {
        public boolean multiplayer;
        public String where = "World";
        public String whereSub = "";
        public String sessionTime = "0 min";
        public int ping = -1;
        public int online = -1;
        public String yourTime;              // aus Blockwrapped, optional
        public String[][] sessionStats = {};  // {label, value}
        public float[] appear = {};            // 0..1 Einblenden pro Kachel
        public boolean wrapped;
        public boolean worldOptions;
        public java.util.Set<String> hidden = java.util.Set.of(); // "where", "stats"
        /** Seitenleiste: 0 = eingeklappt (nur Icons), 1 = offen */
        public float side = 1f;
        /** Seitliches Scrollen der Session-Reihe (virtuelle Einheiten). */
        public double statsScroll;
    }

    public static final double SIDE_FULL = 320, SIDE_RAIL = 72;
    private static double tipX, tipY;

    /** Aktuelle Breite der Seitenleiste. */
    public static double sideWidth(float p) {
        return SIDE_RAIL + (SIDE_FULL - SIDE_RAIL) * p;
    }

    public static void draw(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        float sp = m.side;
        double w = sideWidth(sp);
        boolean lt = Palette.light(); // helle Themes: zarterer Schleier, sonst wirkt es milchig
        u.g.setPaint(lg(0, 0, vw, 0, Ui.alpha(0x07090d, lt ? 0.16f : 0.45f), Ui.alpha(0x07090d, lt ? 0.08f : 0.55f)));
        u.g.fillRect(0, 0, (int) Math.ceil(vw), (int) vh);

        // Seitenleiste (eingeklappt nur Icons, klappt beim Drüberfahren auf)
        u.rr(-20, 0, w + 20, vh, 0, c(0x0a0d13, 0.86f));
        u.g.setPaint(c(0xffffff, 0.07f));
        u.g.fillRect((int) Math.round(w) - 1, 0, 1, (int) vh);
        java.awt.Shape oldClip = u.g.getClip();
        u.g.clip(new java.awt.geom.Rectangle2D.Double(0, 0, w, vh));
        Theme.Accent a = Theme.accent();
        double ix0 = SIDE_RAIL / 2 - 26, ix = ix0 + (28 - ix0) * sp, iw = w - 2 * ix; // eingeklappt: genau mittig
        double hx = (SIDE_RAIL / 2 - 21) + (28 - (SIDE_RAIL / 2 - 21)) * sp, hy = 36;
        float lp = u.hp("logo");
        if (lp > 0) u.rr(hx - 8, hy - 8, Math.max(58, w - 40 - (hx - 28)), 58, 14, c(0xffffff, 0.05f * lp));
        u.rr(hx, hy, 42, 42, 12, lg(hx, hy, hx + 42, hy + 42, a.c1(), a.c2(), a.c3()));
        Icons.pause(u.g, hx + 10, hy + 10, 22, c(0xffffff));
        if (sp > 0.01f) {
            double fhx = hx;
            u.withAlpha(sp, () -> {
                u.text("Game paused", fhx + 56, hy + 1, Fonts.display(22), c(TEXT_BRIGHT));
                u.text(u.fit(m.where + " · " + m.sessionTime, Fonts.inter(Fonts.REGULAR, 12), SIDE_FULL - 130), fhx + 56, hy + 27, Fonts.inter(Fonts.REGULAR, 12), c(MUTED));
                u.drawIcon("gear", SIDE_FULL - 50, hy + 11, 20, c(Ui.mix(MUTED, Ui.lighten(a.c1()), lp)), 1.9f);
            });
        }
        u.hit("logo", hx - 8, hy - 8, Math.max(58, w - 40 - (hx - 28)), 58, 14);

        double y = 134;
        Ui.labelAlpha = sp;
        try {
            u.button("back", ix, y, iw, 54, "Back to game", Ui.Style.PRIMARY, "play");
            y += 54 + 12;
            // gleiche Reihenfolge wie im Hauptmenü
            var comps = de.lordmeep.meep.api.MeepCompanions.all();
            boolean world = m.worldOptions && m.hidden.contains("where");
            int n = 5 + (m.wrapped ? 1 : 0) + comps.size() + (world ? 1 : 0);
            // viele Einträge: etwas enger, damit nichts unter die Knöpfe unten rutscht
            double st = Math.max(44, Math.min(52, (vh - 28 - 48 - 58 - 12 - y - 48) / Math.max(1, n - 1)));
            double nh = Math.min(48, st - 4);
            u.navItem("nav:singleplayer", ix, y, iw, nh, "person", "Singleplayer", false, null, false);
            u.navItem("nav:multiplayer", ix, y += st, iw, nh, "people", "Multiplayer", false, null, false);
            u.navItem("nav:notes", ix, y += st, iw, nh, "notes", "Meep Notes", false, null, false);
            for (var cp : comps) u.navItem("nav:comp:" + cp.id(), ix, y += st, iw, nh, cp.icon(), cp.name(), false, null, false);
            if (m.wrapped) u.navItem("nav:wrapped", ix, y += st, iw, nh, "chart", "Wrapped", false, null, false);
            u.navItem("nav:progress", ix, y += st, iw, nh, "trophy", "Progress", false, null, false);
            u.navItem("nav:settings", ix, y += st, iw, nh, "gear", "Settings", false, null, false);
            // „World options“ sitzt in der Welt-Karte rechts – nur wenn die ausgeblendet ist, hier in der Liste
            if (world) u.navItem("nav:world", ix, y += st, iw, nh, "globe", "World options", false, null, false);

            // unten: eingeklappt übereinander (Verlassen, darunter Beenden), offen nebeneinander
            double by = vh - 28 - 48, qs = 48;
            double qx = (SIDE_RAIL - qs) / 2 + (28 - (SIDE_RAIL - qs) / 2) * sp;
            double dx = ix + (qx + qs + 10 - ix) * sp, dw = (iw) + ((SIDE_FULL - 56 - qs - 10) - iw) * sp, dy = by - (qs + 10) * (1 - sp);
            u.button("disconnect", dx, dy, dw, 48, m.multiplayer ? "Disconnect" : "Save & quit to title", Ui.Style.DANGER, "logout");
            quitButton(u, m, qx, by, qs);
            tipX = qx;
            tipY = by;
        } finally {
            Ui.labelAlpha = 1f;
            u.g.setClip(oldClip);
        }
        quitTip(u, m, tipX, tipY);

        // rechts: Verbindung + Session
        sessionArea(u, m, w + 56);
        reminderBar(u, w + 56);
    }

    /** Laufende Terminerinnerungen („alle 10 Minuten, bis abgeschaltet“): hier abschalten */
    private static void reminderBar(Ui u, double x0) {
        java.util.List<de.lordmeep.meep.data.Calendar.Event> ring = de.lordmeep.meep.data.Calendar.ringing();
        if (ring.isEmpty()) return;
        Theme.Accent a = Theme.accent();
        double vw = u.f.vw, vh = u.f.vh, h = 52;
        Font tf = Fonts.inter(Fonts.SEMIBOLD, 14), sf = Fonts.inter(Fonts.REGULAR, 12);
        de.lordmeep.meep.data.Calendar.Event e = ring.get(0);
        String title = ring.size() == 1 ? e.title : ring.size() + " reminders running";
        String sub = ring.size() == 1 ? (e.allDay() ? "Today" : e.timeText()) + " · reminds you every " + e.nag + " min" : "They keep reminding you until you stop them";
        double w = Math.min(vw - 36 - x0, Math.max(u.width(title, tf), u.width(sub, sf)) + 16 + 32 + 14 + 24 + 110);
        double x = x0 + (vw - 36 - x0) / 2 - w / 2, y = vh - 28 - h;
        u.shadow(x, y + 6, w, h, 18, 0.45f, 0x000000);
        u.rr(x, y, w, h, 18, c(0x0f141c, 0.97f));
        u.strokeRr(x, y, w, h, 18, c(lighten(a.c1()), 0.45f));
        u.rr(x + 12, y + 10, 32, 32, 16, lg(x + 12, y + 10, x + 44, y + 42, a.c1(), a.c2()));
        u.drawIcon("bell", x + 20, y + 18, 16, c(a.onAccent()), 2f);
        double tx = x + 56, bw = 96;
        u.text(u.fit(title, tf, w - 56 - bw - 24), tx, y + 9, tf, c(TEXT_BRIGHT));
        u.text(u.fit(sub, sf, w - 56 - bw - 24), tx, y + 29, sf, c(MUTED));
        u.button("reminder:stop", x + w - bw - 10, y + 9, bw, 34, ring.size() == 1 ? "Stop" : "Stop all", Ui.Style.PRIMARY, null);
    }

    /** Runder Power-Button: Spiel speichern und komplett beenden (mit Hinweis beim Drüberfahren). */
    private static void quitButton(Ui u, Model m, double qx, double by, double qs) {
        float qp = u.hp("quitgame");
        u.g.setPaint(c(0xf85149, 0.10f + 0.10f * qp));
        u.g.fill(new java.awt.geom.Ellipse2D.Double(qx, by, qs, qs));
        u.g.setStroke(new java.awt.BasicStroke(1f));
        u.g.setPaint(c(0xf85149, 0.30f + 0.3f * qp));
        u.g.draw(new java.awt.geom.Ellipse2D.Double(qx + 0.5, by + 0.5, qs - 1, qs - 1));
        u.drawIcon("power", qx + 13, by + 13, 22, c(Ui.mix(0xff7b72, 0xffc2bd, qp)), 2.2f);
        u.hit("quitgame", qx, by, qs, qs, qs / 2);
    }

    /** Hinweis über dem Power-Button (außerhalb der Leisten-Begrenzung gezeichnet). */
    private static void quitTip(Ui u, Model m, double qx, double by) {
        float qp = u.hp("quitgame");
        String tip = m.multiplayer ? "Quit game – disconnects and closes Minecraft" : "Quit game – saves the world and closes Minecraft";
        Font tf = Fonts.inter(Fonts.MEDIUM, 12.5f);
        double tw = u.width(tip, tf) + 28, th = 34, tx = qx, ty = by - 12 - th;
        u.hoverExtent("quitgame", tx, ty, tw, th + 8);
        if (qp > 0.01f) {
            u.withAlpha(qp, () -> {
                u.shadow(tx, ty + 4, tw, th, 10, 0.4f, 0x000000);
                u.rr(tx, ty, tw, th, 10, c(0x151b24));
                u.strokeRr(tx, ty, tw, th, 10, c(0xffffff, 0.12f));
                u.textMid(tip, tx + 14, ty + th / 2, tf, c(TEXT));
            });
        }
    }

    private static void sessionArea(Ui u, Model m, double x0) {
        double vw = u.f.vw, vh = u.f.vh;
        Theme.Accent a = Theme.accent();
        double x1 = vw - 36, cw = x1 - x0;
        double top = 36;
        boolean whereShown = !m.hidden.contains("where");
        if (whereShown) {
        u.beginCard("card:where", x0, 36, cw, 108, 20);
        u.glass(x0, 36, cw, 108, 20);
        u.rr(x0 + 24, 58, 64, 64, 16, lg(x0 + 24, 58, x0 + 88, 122, 0xfde047, 0xf59e0b));
        Font lf = Fonts.display(28);
        String letter = m.where.isEmpty() ? "?" : m.where.substring(0, 1).toUpperCase();
        u.textMid(letter, x0 + 56 - u.width(letter, lf) / 2, 90, lf, c(0x1a1200));
        u.label(m.multiplayer ? "CONNECTED TO" : "SINGLEPLAYER", x0 + 106, 60);
        u.text(u.fit(m.where, Fonts.display(26), cw - 520), x0 + 106, 76, Fonts.display(26), c(TEXT_BRIGHT));
        u.text(u.fit(m.whereSub, Fonts.inter(Fonts.REGULAR, 12.5f), cw - 520), x0 + 106, 110, Fonts.inter(Fonts.REGULAR, 12.5f), c(MUTED));
        double sx = x1 - 24 - 40; // rechts oben ist Platz für das Auge
        sx = metric(u, sx, "Your time", m.yourTime == null ? "—" : m.yourTime, TEXT);
        if (m.multiplayer) {
            sx = metric(u, sx, "Online", m.online < 0 ? "—" : String.format("%,d", m.online), TEXT);
            sx = metric(u, sx, "Ping", m.ping < 0 ? "—" : m.ping + " ms", m.ping < 0 ? TEXT : m.ping < 80 ? Theme.GOOD : m.ping < 180 ? Theme.WARN : Theme.BAD);
        }
        if (m.worldOptions && !m.multiplayer) {
            double bw = u.width("World options", Fonts.inter(Fonts.SEMIBOLD, 13.5f)) + 58;
            u.button("nav:world", sx - bw - 4, 70, bw, 40, "World options", Ui.Style.SECONDARY, "globe");
        }
        eye(u, "hide:where", "card:where", x1 - 12, 36 + 12, false);
        u.endCard();
        top = 168;
        }

        // Diese Session: eine Reihe, bei mehr als 4 Kacheln seitlich scrollbar; ein Auge blendet alle aus
        int n = m.sessionStats.length;
        boolean statsShown = !m.hidden.contains("stats") && n > 0;
        int cols = 4;
        double gap = 14, tw = (cw - gap * (cols - 1)) / cols, th = 96, rowY = top + 24;
        statsMax = Math.max(0, n * (tw + gap) - gap - cw);
        if (statsShown) {
            u.text("THIS SESSION", x0, top, Fonts.inter(Fonts.SEMIBOLD, 12), c(SOFT));
            // Auge für alle Kacheln: neben der Überschrift, sichtbar beim Drüberfahren über die Reihe
            float rowHover = u.hp("passive:statsrow");
            float ep = u.hp("hide:stats");
            float vis = Math.max(rowHover, ep);
            // rechts in der Überschriftenzeile, genau unter dem Auge der „Connected to“-Karte (gleiche Größe, gleicher rechter Rand)
            double ex = x0 + cw - 12 - 28, ey = top - 8;
            if (vis > 0.01f) u.withAlpha(Math.min(1f, vis), () -> {
                u.rr(ex, ey, 28, 28, 9, c(0xffffff, 0.06f + 0.10f * ep));
                u.strokeRr(ex, ey, 28, 28, 9, c(0xffffff, 0.10f + 0.15f * ep));
                u.drawIcon("eye", ex + 7, ey + 7, 14, c(ep > 0 ? TEXT_BRIGHT : MUTED), 2f);
            });
            // Reihe zuerst, Auge danach: der zuletzt registrierte Treffer gewinnt, sonst ist das Auge nicht klickbar
            u.hit("passive:statsrow", x0, top - 8, cw, rowY + th - top + 8, 0);
            u.hit("hide:stats", ex, ey, 28, 28, 9);
            u.hoverExtent("passive:statsrow", ex, ey, 28, 28);
            u.hoverExtent("hide:stats", x0, top - 8, cw, rowY + th - top + 8);
            double off = Math.max(0, Math.min(statsMax, m.statsScroll));
            java.awt.Shape oldClip = u.g.getClip();
            u.g.clip(new java.awt.geom.Rectangle2D.Double(x0 - 6, rowY - 6, cw + 12, th + 24));
            for (int i = 0; i < n; i++) {
                double tx = x0 + i * (tw + gap) - off, ty = rowY;
                if (tx + tw < x0 - 10 || tx > x1 + 10) continue;
                float ap = i < m.appear.length ? m.appear[i] : 1f;
                if (ap <= 0f) continue;
                float e = 1f - (1f - ap) * (1f - ap) * (1f - ap); // ease-out
                java.awt.Composite oldComp = u.g.getComposite();
                java.awt.geom.AffineTransform oldTf = u.g.getTransform();
                if (e < 1f) {
                    u.g.setComposite(java.awt.AlphaComposite.getInstance(java.awt.AlphaComposite.SRC_OVER, e));
                    double sc = 0.9 + 0.1 * e, cx = tx + tw / 2, cy = ty + th / 2;
                    u.g.translate(cx, cy + (1 - e) * 14);
                    u.g.scale(sc, sc);
                    u.g.translate(-cx, -cy);
                }
                // jede Kachel eine eigene Hover-Karte (hebt sich wie die Server-Karte leicht an)
                u.beginCard("card:stat:" + i, tx, ty, tw, th, 18);
                u.glass(tx, ty, tw, th, 18);
                u.text(m.sessionStats[i][0], tx + 20, ty + 18, Fonts.inter(Fonts.REGULAR, 12), c(MUTED));
                u.text(u.fit(m.sessionStats[i][1], Fonts.display(28), tw - 40), tx + 20, ty + 40, Fonts.display(28), c(TEXT_BRIGHT));
                u.endCard();
                u.g.setTransform(oldTf);
                u.g.setComposite(oldComp);
            }
            u.g.setClip(oldClip);
            // Pfeile an den Rändern, wenn es mehr gibt
            if (statsMax > 0) {
                if (off > 1) statArrow(u, "stats:prev", x0 - 14, rowY + th / 2 - 16, "chevron-left");
                if (off < statsMax - 1) statArrow(u, "stats:next", x1 - 18, rowY + th / 2 - 16, "chevron-right");
            }
        }

        // Ausgeblendetes: zwei kleine Augen-Kreise am oberen Rand (Server-/Welt-Infos und Session-Kacheln)
        java.util.List<String> hiddenNow = new java.util.ArrayList<>();
        if (m.hidden.contains("where")) hiddenNow.add("where");
        if (m.hidden.contains("stats") && n > 0) hiddenNow.add("stats");
        if (!hiddenNow.isEmpty()) {
            double cx = x0, cy = 6;
            for (String h : hiddenNow) {
                String label = h.equals("where") ? (m.multiplayer ? "server info" : "world info") : "session stats";
                String id = "unhide:" + h;
                float p = u.hp(id);
                u.g.setPaint(c(0x0a0d13, 0.7f + 0.2f * p));
                u.g.fill(new java.awt.geom.Ellipse2D.Double(cx, cy, 24, 24));
                u.g.setStroke(new java.awt.BasicStroke(1f));
                u.g.setPaint(p > 0 ? c(Ui.lighten(a.c1()), 0.6f) : c(0xffffff, 0.14f));
                u.g.draw(new java.awt.geom.Ellipse2D.Double(cx + 0.5, cy + 0.5, 23, 23));
                u.drawIcon("eye-off", cx + 5, cy + 5, 14, c(p > 0 ? TEXT_BRIGHT : MUTED), 2f);
                u.hit(id, cx - 2, cy - 2, 28, 28, 14);
                u.hoverExtent(id, cx + 30, cy - 1, u.width("Show " + label, Fonts.inter(Fonts.MEDIUM, 11.5f)) + 24, 28);
                if (p > 0.01f) {
                    Font tf = Fonts.inter(Fonts.MEDIUM, 11.5f);
                    String tip = "Show " + label;
                    double ttw = u.width(tip, tf) + 20, ttx = cx + 30, tty = cy - 1;
                    final double fx = ttx, fy = tty, fw = ttw;
                    u.withAlpha(p, () -> {
                        u.rr(fx, fy, fw, 26, 8, c(0x151b24));
                        u.strokeRr(fx, fy, fw, 26, 8, c(0xffffff, 0.12f));
                        u.textMid(tip, fx + 10, fy + 13, tf, c(TEXT));
                    });
                }
                cx += 32;
            }
        }

        // ESC-Hinweis
        Font kf = Fonts.inter(Fonts.BOLD, 11.5f);
        String hint = "Back to game";
        Font hf = Fonts.inter(Fonts.REGULAR, 12.5f);
        double hw = 16 + u.width("ESC", kf) + 16 + 10 + u.width(hint, hf) + 16;
        double kx = vw - 36 - hw, ky = vh - 36 - 40;
        u.rr(kx, ky, hw, 40, 12, c(0x0a0d13, 0.7f));
        u.strokeRr(kx, ky, hw, 40, 12, c(0xffffff, 0.08f));
        double ew = u.width("ESC", kf) + 16;
        u.rr(kx + 16, ky + 10, ew, 20, 6, c(0xffffff, 0.1f));
        u.textMid("ESC", kx + 24, ky + 20, kf, c(TEXT));
        u.textMid(hint, kx + 16 + ew + 10, ky + 20, hf, c(SOFT));
    }

    /** Wie weit die Session-Reihe höchstens scrollen kann (für den Screen). */
    public static double statsMax;

    private static void statArrow(Ui u, String id, double x, double y, String icon) {
        float p = u.hp(id);
        u.g.setPaint(c(0x10151d, 0.92f));
        u.g.fill(new java.awt.geom.Ellipse2D.Double(x, y, 32, 32));
        u.g.setStroke(new java.awt.BasicStroke(1f));
        u.g.setPaint(c(0xffffff, 0.12f + 0.15f * p));
        u.g.draw(new java.awt.geom.Ellipse2D.Double(x + 0.5, y + 0.5, 31, 31));
        u.drawIcon(icon, x + 8, y + 8, 16, c(p > 0 ? TEXT_BRIGHT : SOFT), 2.2f);
        u.hit(id, x, y, 32, 32, 16);
    }

    /** Augen-Knopf oben rechts in einer Karte, sichtbar beim Drüberfahren. x = rechte Kante. */
    private static void eye(Ui u, String id, String card, double right, double y, boolean hiddenState) {
        float cp = card.equals(u.f.focusCard) ? 1f : 0f;
        float p = u.hp(id);
        float vis = Math.max(Math.max(cp, p), u.f.focusProg.getOrDefault(card, 0f));
        if (vis <= 0.01f) return;
        double s = 28, x = right - s;
        u.withAlpha(Math.min(1f, vis), () -> {
            u.rr(x, y, s, s, 9, c(0xffffff, 0.06f + 0.10f * p));
            u.strokeRr(x, y, s, s, 9, c(0xffffff, 0.10f + 0.15f * p));
            u.drawIcon("eye", x + 7, y + 7, 14, c(p > 0 ? TEXT_BRIGHT : MUTED), 2f);
        });
        u.hit(id, x, y, s, s, 9);
    }

    private static double metric(Ui u, double right, String label, String value, int color) {
        Font vf = Fonts.display(22), lf = Fonts.inter(Fonts.REGULAR, 12);
        double w = Math.max(u.width(value, vf), u.width(label, lf));
        u.textRight(label, right, 62, lf, c(MUTED));
        u.textRight(value, right, 80, vf, c(color));
        return right - w - 28;
    }
}
