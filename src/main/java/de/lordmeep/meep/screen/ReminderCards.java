package de.lordmeep.meep.screen;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.awt.Shape;
import java.awt.geom.RoundRectangle2D;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import de.lordmeep.meep.data.Calendar;
import de.lordmeep.meep.data.Json;
import de.lordmeep.meep.data.MeepConfig;
import de.lordmeep.meep.ui.Fonts;
import de.lordmeep.meep.ui.Theme;
import de.lordmeep.meep.ui.Ui;

/**
 * Kalender-Erinnerungen als Karten oben rechts (unter Timern): sie bleiben stehen, bis man sie mit „Done“ schließt,
 * auf später schiebt („Snooze“) oder sie sich nach einer einstellbaren Zeit selbst schließen. Erinnerungen, die fällig
 * wurden, während das Spiel zu war, erscheinen einmal als „Missed“. Offene Karten überstehen einen Neustart.
 */
public final class ReminderCards {

    public static final class Card {
        public String eventId, title, when;
        public long firedAt, shownAt, snoozeUntil;
        public boolean missed;
        int id;
    }

    private static final List<Card> CARDS = new ArrayList<>();
    private static int nextId = 1;
    private static final double W = 300, GAP = 10;
    private static final long PULSE_MS = 4000;

    private ReminderCards() {
    }

    private static Path file() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("meep").resolve("reminder-cards.json");
    }

    // ------------------------------------------------------------------ Daten

    /** Eine Erinnerung ist fällig (again = „alle n Minuten“ kam wieder, missed = Spiel war zu). */
    public static void fire(Calendar.Event e, String when, boolean again, boolean missed) {
        long now = System.currentTimeMillis();
        for (Card c : CARDS) {
            if (!c.eventId.equals(e.id)) continue;
            // schon offen: nur neu aufleuchten lassen
            c.when = when;
            c.shownAt = now;
            c.snoozeUntil = 0;
            c.missed = c.missed && missed;
            UiSounds.chime();
            save();
            return;
        }
        Card c = new Card();
        c.id = nextId++;
        c.eventId = e.id;
        c.title = e.title;
        c.when = when;
        c.firedAt = now;
        c.shownAt = now;
        c.missed = missed;
        CARDS.add(c);
        UiSounds.chime();
        save();
    }

    /** Sichtbare Karten (nicht gerade verschoben), älteste zuerst */
    public static List<Card> visible() {
        List<Card> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (Card c : CARDS) if (c.snoozeUntil <= now) out.add(c);
        return out;
    }

    /** Jede Sekunde: verschobene Karten zurückholen, alte selbst schließen */
    public static void tick() {
        if (CARDS.isEmpty()) return;
        long now = System.currentTimeMillis();
        boolean changed = false;
        for (Card c : CARDS) {
            if (c.snoozeUntil > 0 && c.snoozeUntil <= now) {
                c.snoozeUntil = 0;
                c.shownAt = now;
                UiSounds.chime();
                changed = true;
            }
        }
        int min = MeepConfig.calendarCardMinutes;
        if (min > 0) {
            List<Card> old = new ArrayList<>();
            for (Card c : CARDS) if (c.snoozeUntil == 0 && now - c.shownAt > min * 60_000L) old.add(c);
            for (Card c : old) done(c);
            changed |= !old.isEmpty();
        }
        if (changed) save();
    }

    private static void done(Card c) {
        CARDS.remove(c);
        Calendar.Event e = Calendar.find(c.eventId);
        if (e != null && e.ringing) Calendar.stop(e);
        save();
    }

    private static void snooze(Card c, int minutes) {
        c.snoozeUntil = System.currentTimeMillis() + minutes * 60_000L;
        save();
    }

    public static void load() {
        CARDS.clear();
        try {
            Path f = file();
            if (Files.exists(f) && Json.parse(Files.readString(f, StandardCharsets.UTF_8)) instanceof List<?> l) {
                for (Object o : l) {
                    if (!(o instanceof Map<?, ?> m)) continue;
                    Card c = new Card();
                    c.id = nextId++;
                    c.eventId = String.valueOf(m.get("event"));
                    c.title = String.valueOf(m.get("title"));
                    c.when = m.get("when") == null ? "" : String.valueOf(m.get("when"));
                    c.firedAt = m.get("fired") instanceof Number n ? n.longValue() : System.currentTimeMillis();
                    c.shownAt = System.currentTimeMillis(); // nach dem Start nochmal die volle Zeit
                    c.snoozeUntil = m.get("snooze") instanceof Number n ? n.longValue() : 0;
                    c.missed = Boolean.TRUE.equals(m.get("missed"));
                    CARDS.add(c);
                }
            }
        } catch (Exception ex) {
            System.err.println("[Meep] Erinnerungskarten laden: " + ex);
        }
    }

    private static void save() {
        List<Object> out = new ArrayList<>();
        for (Card c : CARDS) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("event", c.eventId);
            m.put("title", c.title);
            m.put("when", c.when);
            m.put("fired", c.firedAt);
            if (c.snoozeUntil > 0) m.put("snooze", c.snoozeUntil);
            if (c.missed) m.put("missed", true);
            out.add(m);
        }
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.writeString(f, Json.write(out), StandardCharsets.UTF_8);
        } catch (Exception ex) {
            System.err.println("[Meep] Erinnerungskarten speichern: " + ex);
        }
    }

    // ------------------------------------------------------------------ Aussehen

    static double height(Card c, boolean interactive) {
        if (c.missed) return 42;
        return interactive ? 112 : 96;
    }

    /** Rechtecke aller Karten ab startY, rechtsbündig */
    static List<double[]> layout(List<Card> cards, double vw, double startY, boolean interactive) {
        List<double[]> out = new ArrayList<>();
        double y = startY;
        for (Card c : cards) {
            double h = height(c, interactive);
            out.add(new double[]{vw - 20 - W, y, W, h});
            y += h + GAP;
        }
        return out;
    }

    /** Knöpfe einer Karte: {id, x, y, w, h} */
    static List<Object[]> buttons(Card c, double[] r, boolean interactive) {
        List<Object[]> out = new ArrayList<>();
        if (!interactive) return out;
        double x = r[0], y = r[1];
        if (c.missed) {
            out.add(new Object[]{"rc:close:" + c.id, x + r[2] - 34, y + 9, 24.0, 24.0});
            return out;
        }
        Ui m = Ui.measurer();
        Font f = Fonts.inter(Fonts.SEMIBOLD, 12);
        double bx = x + 14, by = y + 76;
        double dw = m.width("Done", f) + 40;
        out.add(new Object[]{"rc:done:" + c.id, bx, by, dw, 26.0});
        bx += dw + 6;
        double sw = m.width("Snooze 5 min", f) + 24;
        out.add(new Object[]{"rc:snooze5:" + c.id, bx, by, sw, 26.0});
        bx += sw + 6;
        out.add(new Object[]{"rc:snooze10:" + c.id, bx, by, m.width("10 min", f) + 20, 26.0});
        return out;
    }

    static String ago(long ms) {
        long min = ms / 60_000;
        if (min < 1) return "just now";
        if (min < 60) return min + " min ago";
        return (min / 60) + " h ago";
    }

    /** Schlüssel fürs Neuzeichnen */
    static String key(boolean interactive) {
        StringBuilder k = new StringBuilder();
        long now = System.currentTimeMillis();
        for (Card c : visible()) {
            k.append(c.id).append(c.title).append(c.when).append((now - c.firedAt) / 60_000).append(c.missed);
            if (now - c.shownAt < PULSE_MS) k.append('p').append(now / 60);
            if (!interactive && MeepConfig.calendarCardMinutes > 0) k.append('c').append((now - c.shownAt) / 60_000);
        }
        return k.toString();
    }

    static boolean animating() {
        long now = System.currentTimeMillis();
        for (Card c : visible()) if (now - c.shownAt < PULSE_MS) return true;
        return false;
    }

    static void draw(Ui u, double startY, boolean interactive) {
        List<Card> cs = visible();
        List<double[]> rs = layout(cs, u.f.vw, startY, interactive);
        Theme.Accent a = Theme.accent();
        int acc = lighten(a.c1());
        long now = System.currentTimeMillis();
        for (int i = 0; i < cs.size(); i++) {
            Card c = cs.get(i);
            double[] r = rs.get(i);
            double x = r[0], y = r[1], w = r[2], h = r[3];
            if (c.missed) {
                drawMissed(u, c, r, interactive);
                continue;
            }
            // Leuchten: die ersten Sekunden pulsierend, dann ruhig
            long age = now - c.shownAt;
            float glow = 0.14f;
            if (age < PULSE_MS) glow = 0.14f + 0.22f * (float) (0.5 + 0.5 * Math.sin(age / 180.0));
            u.shadow(x, y + 4, w, h, 14, 0.32f, 0x000000);
            u.rr(x - 3, y - 3, w + 6, h + 6, 17, c(a.c1(), glow));
            u.rr(x, y, w, h, 14, c(0x0c1017, 0.92f));
            u.rr(x, y, w, h, 14, Ui.lg(x, y, x + w, y + h, Ui.alpha(a.c1(), 0.10f), Ui.alpha(a.c2(), 0.06f)));
            Shape keep = u.g.getClip();
            u.g.clip(new RoundRectangle2D.Double(x, y, w, h, 28, 28));
            u.g.setPaint(Ui.lg(x, y, x, y + h, a.c1(), a.c2()));
            u.g.fill(new java.awt.geom.Rectangle2D.Double(x, y, 4, h));
            u.g.setClip(keep);
            u.strokeRr(x, y, w, h, 14, c(acc, 0.55f));
            u.drawIcon("bell", x + 16, y + 12, 15, c(acc), 2f);
            u.text("REMINDER", x + 38, y + 13, Fonts.inter(Fonts.BOLD, 10.5f), c(acc));
            u.textRight(ago(now - c.firedAt), x + w - 14, y + 13, Fonts.inter(Fonts.REGULAR, 11.5f), c(MUTED));
            Font tf = Fonts.inter(Fonts.BOLD, 15);
            u.text(u.fit(c.title, tf, w - 32), x + 16, y + 33, tf, c(TEXT_BRIGHT));
            Font sf = Fonts.inter(Fonts.REGULAR, 12);
            u.text(u.fit(c.when, sf, w - 32), x + 16, y + 55, sf, c(0x9aa4ae));
            if (interactive) {
                for (Object[] b : buttons(c, r, true)) {
                    String id = (String) b[0];
                    double bx = (double) b[1], by = (double) b[2], bw = (double) b[3], bh = (double) b[4];
                    float p = u.hp(id);
                    Font bf = Fonts.inter(Fonts.SEMIBOLD, 12);
                    if (id.startsWith("rc:done:")) {
                        u.rr(bx, by, bw, bh, 8, Ui.lg(bx, by, bx + bw, by + bh, lighten(a.c1()), lighten(a.c2())));
                        if (p > 0) u.rr(bx, by, bw, bh, 8, c(0xffffff, 0.15f * p));
                        u.drawIcon("check", bx + 11, by + 6.5, 13, c(0x0b1220), 2.6f);
                        u.textMid("Done", bx + 29, by + bh / 2, bf, c(0x0b1220));
                    } else {
                        boolean five = id.startsWith("rc:snooze5:");
                        u.rr(bx, by, bw, bh, 8, c(0xffffff, (five ? 0.07f : 0.04f) + 0.06f * p));
                        u.strokeRr(bx, by, bw, bh, 8, c(0xffffff, (five ? 0.12f : 0.08f) + 0.12f * p));
                        String t = five ? "Snooze 5 min" : "10 min";
                        u.textMid(t, bx + (bw - u.width(t, bf)) / 2, by + bh / 2, bf, c(five || p > 0 ? TEXT_BRIGHT : 0x9aa4ae));
                    }
                    u.hit(id, bx, by, bw, bh, 8);
                }
                u.hit("rc:card:" + c.id, x, y, w, h, 14);
            } else {
                Font hf = Fonts.inter(Fonts.REGULAR, 11);
                String hint = "Open chat or pause to answer";
                int min = MeepConfig.calendarCardMinutes;
                if (min > 0) {
                    long left = Math.max(1, min - (now - c.shownAt) / 60_000);
                    hint += " · closes in " + left + " min";
                }
                u.text(u.fit(hint, hf, w - 32), x + 16, y + 76, hf, c(MUTED));
            }
        }
    }

    private static void drawMissed(Ui u, Card c, double[] r, boolean interactive) {
        double x = r[0], y = r[1], w = r[2], h = r[3];
        int red = 0xf87171;
        u.shadow(x, y + 4, w, h, 12, 0.28f, 0x000000);
        u.rr(x, y, w, h, 12, c(0x0c1017, 0.9f));
        u.strokeRr(x, y, w, h, 12, c(red, 0.35f));
        u.drawIcon("alert", x + 14, y + 13, 15, c(red), 2f);
        Font lf = Fonts.inter(Fonts.BOLD, 10.5f);
        u.text("MISSED", x + 36, y + 14, lf, c(red));
        double tx = x + 36 + u.width("MISSED", lf) + 8;
        Font sf = Fonts.inter(Fonts.REGULAR, 11.5f);
        String when = c.when;
        double ww = u.width(when, sf);
        double right = x + w - (interactive ? 40 : 14);
        Font tf = Fonts.inter(Fonts.SEMIBOLD, 13);
        u.text(u.fit(c.title, tf, right - ww - 10 - tx), tx, y + 12, tf, c(TEXT_BRIGHT));
        u.textRight(when, right, y + 14, sf, c(MUTED));
        if (interactive) {
            for (Object[] b : buttons(c, r, true)) {
                String id = (String) b[0];
                double bx = (double) b[1], by = (double) b[2];
                float p = u.hp(id);
                if (p > 0) u.rr(bx, by, 24, 24, 7, c(0xffffff, 0.1f * p));
                u.drawIcon("close", bx + 6, by + 6, 12, c(p > 0 ? TEXT_BRIGHT : MUTED), 2.2f);
                u.hit(id, bx, by, 24, 24, 7);
            }
            u.hit("rc:card:" + c.id, x, y, w, h, 12);
        }
    }

    // ------------------------------------------------------------------ Maus

    /** Was liegt unter (x, y)? null = keine Karte */
    static String hitTest(double vw, double startY, double x, double y) {
        List<Card> cs = visible();
        List<double[]> rs = layout(cs, vw, startY, true);
        for (int i = 0; i < cs.size(); i++) {
            double[] r = rs.get(i);
            if (x < r[0] || x > r[0] + r[2] || y < r[1] || y > r[1] + r[3]) continue;
            for (Object[] b : buttons(cs.get(i), r, true)) {
                double bx = (double) b[1], by = (double) b[2], bw = (double) b[3], bh = (double) b[4];
                if (x >= bx && x <= bx + bw && y >= by && y <= by + bh) return (String) b[0];
            }
            return "rc:card:" + cs.get(i).id;
        }
        return null;
    }

    static void click(String id) {
        String[] p = id.split(":");
        if (p.length < 3) return;
        int cid = Integer.parseInt(p[2]);
        for (Card c : new ArrayList<>(CARDS)) {
            if (c.id != cid) continue;
            switch (p[1]) {
                case "done", "close" -> done(c);
                case "snooze5" -> snooze(c, 5);
                case "snooze10" -> snooze(c, 10);
                default -> {
                    return;
                }
            }
            UiSounds.click();
            return;
        }
    }
}
