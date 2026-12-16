package de.lordmeep.meep.ui;

import java.awt.Font;

import static de.lordmeep.meep.ui.Theme.DIM;
import static de.lordmeep.meep.ui.Theme.MUTED;
import static de.lordmeep.meep.ui.Theme.SOFT;
import static de.lordmeep.meep.ui.Theme.TEXT;
import static de.lordmeep.meep.ui.Theme.TEXT_BRIGHT;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lg;
import static de.lordmeep.meep.ui.Ui.lighten;
import static de.lordmeep.meep.ui.Ui.mix;

/** Hauptmenü (reines Zeichnen, Daten kommen aus {@link Model}). */
public final class TitleView {

    private TitleView() {}

    public static final class Model {
        public String playerName = "Player";
        public String greeting = "Welcome";
        public String subline = "";
        public String clock = "";
        public Continue cont;              // null = noch nie gespielt
        public String todayTime;           // null = Karte ausblenden
        public String todayDetails = "";
        public boolean wrapped;
        /** Blockwrapped-Karte auf dem Startbildschirm: nur im Dezember (Seitenleiste und /wrapped gehen immer) */
        public boolean wrappedCard;
        /** Jahr auf der Karte: im Dezember das laufende, Anfang Januar noch das alte */
        public int recapYear;
        public int wrappedYear;
        public int modCount;
        public String version = "";
        public String accountName = "Player"; // echter Accountname (Seitenleiste)
        public boolean editingName;           // Name wird gerade bearbeitet
        public boolean caretOn;               // Blinkender Cursor sichtbar
        public boolean showPlayer = true;     // Platz für die Spielerfigur rechts
        // Vibe: Stumm-Knopf oben rechts, beim Drüberfahren mit Lautstärke-Regler
        public boolean vibe;
        public int vibeVolume;
        public boolean vibeMenu;
        // Konten
        public String accountSub = "Microsoft account";
        public boolean accountsOpen;
        /** Esc im Hauptmenü: „Spiel schließen?“ */
        public boolean quitAsk;
        public java.util.List<String[]> accounts = new java.util.ArrayList<>(); // {id, name, sub, active ("1"), removable ("1")}
        public String flowCode, flowUri, flowStatus, flowError;
        public boolean flowBusy, flowDone, flowConfirm, flowCopied;
        /** Seitenleiste: 0 = eingeklappt (nur Icons), 1 = offen */
        public float side = 1f;
        /** Ruhemodus: 1 = alles sichtbar, 0 = nur noch der Gruß */
        public float calm = 1f;
        /** Karten unten: 0 = schmale Streifen, 1 = ausgeklappt */
        public float cards = 1f;
        /** Kleiner Kalender unter der Uhr */
        public boolean calOpen;
        /** Brief-Knopf ganz oben rechts (Inbox) und wie viele Antworten ungelesen sind */
        public boolean inbox;
        public int inboxUnread;
        public CalendarView.State cal;
        public java.time.LocalDate today = java.time.LocalDate.now();
        public java.time.YearMonth calMonth = java.time.YearMonth.now();
    }

    public static final double SIDE_FULL = 320, SIDE_RAIL = 72;

    /** x der Begrüßung und der Karten (wandert mit der Seitenleiste). */
    public static double contentX(float side) {
        return SIDE_RAIL + 40 + (376 - SIDE_RAIL - 40) * side;
    }

    /** Lautstärke-Regler: x, oben, Höhe (virtuelle Einheiten) – für Klick und Ziehen. */
    public static final double[] VIBE_SLIDER = new double[3];

    /** Bereich der Spielerfigur rechts (virtuelle Einheiten: x, y, w, h). */
    public static double[] playerBox(double vw, double vh) {
        double cardsTop = vh - 36 - 130;
        double h = Math.min(430, cardsTop - 96);
        double w = h * 0.62;
        double cx = vw - Math.max(170, (vw - 376) * 0.2);
        return new double[]{cx - w / 2, cardsTop - 14 - h, w, h};
    }

    public record Continue(boolean server, String name, String sub, String info, int c1, int c2) {}

    public static void draw(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;

        // leichter Verlauf für Lesbarkeit über dem Panorama
        // Helle Themes: der Schleier wird hell und wirkte milchig – dort viel zarter, die Welt bleibt klar
        boolean lt = Palette.light();
        if (lt) {
            // nur ein schmaler, zarter Streifen hinter der Begrüßung
            u.g.setPaint(lg(0, 0, vw * 0.45, 0, Ui.alpha(0x07090d, 0.2f), Ui.alpha(0x07090d, 0f)));
            u.g.fillRect(0, 0, (int) Math.ceil(vw * 0.45), (int) vh);
        } else {
            u.g.setPaint(lg(0, 0, vw, 0, Ui.alpha(0x07090d, 0.45f), Ui.alpha(0x07090d, 0.18f), Ui.alpha(0x07090d, 0.5f)));
            u.g.fillRect(0, 0, (int) Math.ceil(vw), (int) vh);
        }
        u.g.setPaint(lg(0, vh * 0.55, 0, vh, Ui.alpha(0x07090d, 0f), Ui.alpha(0x07090d, lt ? 0.1f : 0.8f)));
        u.g.fillRect(0, (int) (vh * 0.55), (int) Math.ceil(vw), (int) (vh * 0.45) + 1);

        u.withAlpha(m.calm, () -> sidebar(u, m));

        // Begrüßung (bleibt auch im Ruhemodus)
        double gx = contentX(m.side);
        // Begrüßung liegt direkt auf der Welt: auch in hellen Themes weiße Schrift (mit zartem Schatten)
        Runnable greet = () -> {
            u.text(m.greeting, gx, 64, Fonts.inter(Fonts.SEMIBOLD, 14), c(lighten(Theme.accent().c1())));
            Font big = Fonts.display(52);
            if (lt) u.text("Welcome back,", gx, 88, big, c(0x000000, 0.28f));
            u.text("Welcome back,", gx, 86, big, c(TEXT_BRIGHT));
            nameLine(u, m, gx, 140, big, vw - gx - 60 - (m.showPlayer ? 300 : 0));
            if (!m.subline.isEmpty() && !m.editingName) {
                if (lt) u.text(m.subline, gx, 207, Fonts.inter(Fonts.REGULAR, 15), c(0x000000, 0.35f));
                u.text(m.subline, gx, 206, Fonts.inter(Fonts.REGULAR, 15), c(0xd0d7de));
            }
        };
        if (Palette.light()) Palette.raw(greet);
        else greet.run();

        if (m.showPlayer) {
            double[] b = playerBox(vw, vh);
            double fx = b[0] + b[2] / 2, fy = b[1] + b[3] - 4;
            java.awt.geom.Point2D center = new java.awt.geom.Point2D.Double(fx, fy);
            u.g.setPaint(new java.awt.RadialGradientPaint(center, (float) (b[2] * 0.55),
                    new float[]{0f, 1f}, new java.awt.Color[]{c(0x000000, 0.45f), c(0x000000, 0f)}));
            java.awt.geom.AffineTransform at = u.g.getTransform();
            u.g.translate(fx, fy);
            u.g.scale(1, 0.18);
            u.g.translate(-fx, -fy);
            u.g.fill(new java.awt.geom.Ellipse2D.Double(fx - b[2] * 0.55, fy - b[2] * 0.55, b[2] * 1.1, b[2] * 1.1));
            u.g.setTransform(at);
            // Figur: ziehen dreht sie, Klick öffnet den Kleiderschrank
            u.hit("figure", b[0] + b[2] * 0.15, b[1], b[2] * 0.7, b[3], 12);
        } else {
            // Ohne Figur (Lightweight, ausgeblendet, schmales Fenster): Kleiderschrank-Knopf am rechten Rand
            double bs = 46, bx = vw - bs - 22, by = vh / 2 - bs / 2;
            u.withAlpha(m.calm, () -> {
                float wp = u.hp("wardrobe");
                u.rr(bx, by, bs, bs, bs / 2, c(0x0d1117, 0.6f + 0.25f * wp));
                u.strokeRr(bx, by, bs, bs, bs / 2, c(wp > 0 ? lighten(Theme.accent().c1()) : 0xffffff, 0.12f + 0.4f * wp));
                u.drawIcon("hanger", bx + 12, by + 12, 22, c(wp > 0 ? TEXT_BRIGHT : SOFT), 1.9f);
            });
            u.hit("wardrobe", bx, by, bs, bs, bs / 2);
        }

        // nach der Figur: sonst liegt deren Klickfläche über dem Lautstärke-Regler (Klick öffnet dann den Kleiderschrank)
        u.withAlpha(m.calm, () -> topRight(u, m));

        if (m.calm > 0.01f) u.withAlpha(m.calm, () -> cards(u, m));
        calendar(u, m, true);
    }

    private static void topRight(Ui u, Model m) {
        double vw = u.f.vw;
        double right = vw - 36; // rechte Kante der Knopfreihe
        // Brief-Knopf (Inbox) ganz rechts
        if (m.inbox) {
            inboxButton(u, m, right - 36);
            right -= 36 + 10;
        }
        // Uhr
        if (Theme.showClock && !m.clock.isEmpty()) {
            Font cf = Fonts.inter(Fonts.SEMIBOLD, 13);
            double w = u.width(m.clock, cf) + 44;
            double x = right - w, cy = 36 + 18; // Mitte der Pille
            float p = Math.max(u.hp("clock"), m.calOpen ? 1f : 0f);
            u.rr(x, 36, w, 36, 12, c(Ui.mix(0x0a0d13, 0x1a2130, p), 0.62f + 0.2f * p));
            u.strokeRr(x, 36, w, 36, 12, m.calOpen ? c(lighten(Theme.accent().c1()), 0.5f) : c(0xffffff, 0.08f + 0.08f * p));
            u.g.setPaint(c(0x3fb950, 0.35f));
            u.g.fill(new java.awt.geom.Ellipse2D.Double(x + 12, cy - 6, 12, 12));
            u.g.setPaint(c(0x3fb950));
            u.g.fill(new java.awt.geom.Ellipse2D.Double(x + 14, cy - 4, 8, 8));
            u.textMid(m.clock, x + 32, cy, cf, c(TEXT));
            u.hit("clock", x, 36, w, 36, 12);
            right = x - 10;
        }
        if (m.vibe) vibeButton(u, m, right - 36);
    }

    /** Runder Knopf mit Brief; ungelesene Antworten als kleiner Punkt in der Akzentfarbe. */
    private static void inboxButton(Ui u, Model m, double x) {
        double y = 36, s = 36;
        float p = u.hp("inbox");
        boolean news = m.inboxUnread > 0;
        Theme.Accent a = Theme.accent();
        u.rr(x, y, s, s, 18, c(Ui.mix(0x0a0d13, 0x1a2130, p), 0.62f + 0.2f * p));
        u.strokeRr(x, y, s, s, 18, news ? c(lighten(a.c1()), 0.55f) : c(0xffffff, 0.08f + 0.08f * p));
        u.drawIcon("mail", x + 9, y + 9, 18, c(news ? TEXT_BRIGHT : TEXT), 2f);
        if (news) {
            double d = 11, dx = x + s - d + 1, dy = y - 1;
            u.g.setPaint(c(0x0a0d13, 0.9f));
            u.g.fill(new java.awt.geom.Ellipse2D.Double(dx - 2, dy - 2, d + 4, d + 4));
            u.g.setPaint(c(lighten(a.c1())));
            u.g.fill(new java.awt.geom.Ellipse2D.Double(dx, dy, d, d));
        }
        u.hit("inbox", x, y, s, s, 18);
    }

    /** Name unter „Welcome back," – anklickbar, wird dann zum Eingabefeld. */
    private static void nameLine(Ui u, Model m, double x, double y, Font big, double maxW) {
        float p = u.hp("name");
        Theme.Accent a = Theme.accent();
        double h = 64;
        if (m.editingName) {
            String t = m.playerName;
            double tw = u.width(t, big);
            double boxW = Math.max(260, Math.min(maxW, tw + 40));
            u.rr(x - 14, y + 2, boxW + 28, h - 2, 16, c(0x0a0d13, 0.55f));
            u.strokeRr(x - 14, y + 2, boxW + 28, h - 2, 16, c(lighten(a.c1()), 0.7f));
            // Text bei Überlänge links abschneiden, damit der Cursor sichtbar bleibt
            String shown = t;
            while (shown.length() > 1 && u.width(shown, big) > boxW - 10) shown = shown.substring(1);
            if (t.isEmpty()) u.text(m.accountName, x, y, big, c(TEXT_BRIGHT, 0.25f));
            double cw = u.text(shown, x, y, big, c(TEXT_BRIGHT));
            if (m.caretOn) u.rr(x + cw + 3, y + 8, 3, 48, 1.5, c(lighten(a.c1())));
            u.text("Enter to save · Esc to cancel · leave empty to use your account name", x, y + h + 6, Fonts.inter(Fonts.REGULAR, 12), c(MUTED));
            return;
        }
        String shown = u.fit(m.playerName, big, maxW - 40);
        double tw = u.width(shown, big);
        if (p > 0) u.rr(x - 14, y - 4, tw + 28 + 40 * p, h + 4, 16, c(0xffffff, 0.06f * p));
        if (Palette.light()) u.text(shown, x, y + 2, big, c(0x000000, 0.28f));
        u.text(shown, x, y, big, c(TEXT_BRIGHT));
        if (p > 0) u.drawIcon("edit", x + tw + 10, y + 20, 26, c(lighten(a.c1()), p), 2f);
        u.hit("name", x - 14, y - 4, tw + 28 + 40, h + 4, 16);
    }

    // ---------- Seitenleiste ----------

    private static void sidebar(Ui u, Model m) {
        float p = m.side;
        double w = SIDE_RAIL + (SIDE_FULL - SIDE_RAIL) * p, vh = u.f.vh;
        u.rr(-20, 0, w + 20, vh, 0, c(0x0a0d13, 0.84f));
        u.g.setPaint(c(0xffffff, 0.07f));
        u.g.fillRect((int) w - 1, 0, 1, (int) vh);
        java.awt.Shape oldClip = u.g.getClip();
        u.g.clip(new java.awt.geom.Rectangle2D.Double(0, 0, w, vh));

        double lx = (SIDE_RAIL / 2 - 23) + (28 - (SIDE_RAIL / 2 - 23)) * p;
        logo(u, lx, 36, SIDE_FULL - 56, "CALM BY DESIGN", p);

        double ix0 = SIDE_RAIL / 2 - 26, ix = ix0 + (28 - ix0) * p, iw = w - 2 * ix; // eingeklappt: Icon genau in der Mitte
        Ui.labelAlpha = p;
        try {
            double y = 148;
            u.navItem("nav:singleplayer", ix, y, iw, 50, "person", "Singleplayer", false, null, false);
            u.navItem("nav:multiplayer", ix, y += 54, iw, 50, "people", "Multiplayer", false, null, false);
            // Reihenfolge: Spielen, dann die Hauptfunktionen (Notes, Meepedia), dann Wrapped
            u.navItem("nav:notes", ix, y += 54, iw, 50, "notes", "Meep Notes", false, null, false);
            for (var cp : de.lordmeep.meep.api.MeepCompanions.all())
                u.navItem("nav:comp:" + cp.id(), ix, y += 54, iw, 50, cp.icon(), cp.name(), false, null, false);
            if (m.wrapped) u.navItem("nav:wrapped", ix, y += 54, iw, 50, "chart", "Wrapped", false, Integer.toString(m.wrappedYear), true);
            u.navItem("nav:mods", ix, y += 54, iw, 50, "grid", "Mods", false, Integer.toString(m.modCount), false);
            u.navItem("nav:settings", ix, y += 54, iw, 50, "gear", "Settings", false, null, false);
            y += 54 + 8;
            u.g.setPaint(c(0xffffff, 0.07f));
            u.g.fillRect((int) (ix + 16), (int) y, (int) Math.max(0, iw - 32), 1);
            u.navTinted("nav:quit", ix, y + 10, iw, 50, "power", "Quit game", 0xf87171);
        } finally {
            Ui.labelAlpha = 1f;
        }

        // Account + Version unten
        double ay = vh - 28 - 20 - 58;
        float ap = Math.max(u.hp("account"), m.accountsOpen ? 1f : 0f);
        u.rr(ix, ay, iw, 58, 14, c(0xffffff, 0.04f + 0.04f * ap));
        u.strokeRr(ix, ay, iw, 58, 14, m.accountsOpen ? c(lighten(Theme.accent().c1()), 0.5f) : c(0xffffff, 0.08f + 0.06f * ap));
        u.avatar(ix + 8 + 4 * p, ay + 11, 36, m.accountName, 0xf59e0b, 0xef4444);
        if (p > 0.01f) u.withAlpha(p, () -> {
            u.text(u.fit(m.accountName, Fonts.inter(Fonts.SEMIBOLD, 14), SIDE_FULL - 150), 88, ay + 12, Fonts.inter(Fonts.SEMIBOLD, 14), c(TEXT));
            u.text(u.fit(ap > 0.5f ? "Switch account" : m.accountSub, Fonts.inter(Fonts.REGULAR, 11.5f), SIDE_FULL - 150), 88, ay + 31, Fonts.inter(Fonts.REGULAR, 11.5f),
                    c(ap > 0.5f ? lighten(Theme.accent().c1()) : MUTED));
            u.drawIcon("chevron-updown", SIDE_FULL - 28 - 30, ay + 20, 18, c(mix(DIM, SOFT, ap)), 2f);
            u.text("Minecraft " + m.version + " · Fabric · " + m.modCount + " mods", 32, vh - 40, Fonts.inter(Fonts.REGULAR, 11), c(DIM));
        });
        u.hit("account", ix, ay, iw, 58, 14);
        u.g.setClip(oldClip);
    }

    /** Logo als Button (öffnet das Client-Menü). */
    static void logo(Ui u, double x, double y, double w, String sub) {
        logo(u, x, y, w, sub, 1f);
    }

    /** textAlpha &lt; 1: eingeklappte Seitenleiste – nur die Kachel ist voll sichtbar. */
    static void logo(Ui u, double x, double y, double w, String sub, float textAlpha) {
        float p = u.hp("logo");
        double hw = 62 + (w + 16 - 62) * textAlpha; // eingeklappt: nur die Kachel ist klickbar
        if (p > 0) u.rr(x - 8, y - 8, hw, 62, 16, c(0xffffff, 0.05f * p));
        u.logoTile(x, y, 46);
        if (textAlpha > 0.01f) u.withAlpha(textAlpha, () -> {
            u.wordmark(x + 60, y + 2, Fonts.display(26));
            Font sf = Fonts.inter(Fonts.SEMIBOLD, 11);
            int col = mix(MUTED, lighten(Theme.accent().c1()), p);
            double sx = x + 61;
            u.g.setFont(sf);
            for (char ch : (p > 0.5f ? "SETTINGS" : sub).toCharArray()) {
                String s = String.valueOf(ch);
                u.text(s, sx, y + 31, sf, c(col));
                sx += u.width(s, sf) + 2;
            }
            u.drawIcon("gear", x + w - 22, y + 13, 20, c(mix(MUTED, lighten(Theme.accent().c1()), p)), 1.9f);
        });
        u.hit("logo", x - 8, y - 8, hw, 62, 16);
    }

    // ---------- Karten unten ----------

    /** Höhe der Karten unten: ausgeklappt bzw. als schmaler Streifen. */
    public static final double CARD_H = 130, STRIP_H = 46;

    /** Aktuelle Höhe der Kartenreihe (für die Hover-Erkennung). */
    public static double cardsHeight(float p) {
        return STRIP_H + (CARD_H - STRIP_H) * p;
    }

    private static void cards(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        float p = m.cards;
        double x0 = contentX(m.side), x1 = vw - 36, h = cardsHeight(p), y = vh - 36 - h, gap = 16;
        boolean showCont = Theme.showContinue, showToday = Theme.showToday && m.todayTime != null;
        double total = (showCont ? 2.0 : 0) + (showToday ? 1 : 0) + (m.wrappedCard ? 1 : 0);
        if (total == 0) return;
        int count = (showCont ? 1 : 0) + (showToday ? 1 : 0) + (m.wrappedCard ? 1 : 0);
        double unit = (x1 - x0 - gap * (count - 1)) / total;
        double x = x0;
        if (showCont) {
            double w = unit * 2.0;
            continueCard(u, m, x, y, w, h, p);
            x += w + gap;
        }
        if (showToday) {
            double w = unit, cx = x;
            u.beginCard("card:today", x, y, w, h, 20);
            u.glass(x, y, w, h, 20);
            u.label("TODAY", x + 22, labelY(y, p));
            body(u, x, y, w, h, p, () -> {
                u.text(m.todayTime, cx + 22, y + 42, Fonts.display(32), c(TEXT_BRIGHT));
                Font df = Fonts.inter(Fonts.REGULAR, 12.5f);
                String[] parts = m.todayDetails.split(" · ");
                String line1 = "", line2 = "";
                for (String part : parts) {
                    String cand = line1.isEmpty() ? part : line1 + " · " + part;
                    if (line2.isEmpty() && u.width(cand, df) <= w - 44) line1 = cand;
                    else line2 = line2.isEmpty() ? part : line2 + " · " + part;
                }
                u.text(line1, cx + 22, y + (line2.isEmpty() ? 92 : 84), df, c(SOFT));
                if (!line2.isEmpty()) u.text(u.fit(line2, df, w - 44), cx + 22, y + 102, df, c(SOFT));
            });
            stripCover(u, "today", x, y, w, h, p);
            u.endCard();
            x += w + gap;
        }
        if (m.wrappedCard) {
            double w = unit, cx = x;
            Theme.Accent a = Theme.accent();
            u.beginCard("card:wrapped", x, y, w, h, 20);
            u.rr(x, y, w, h, 20, lg(x, y, x + w, y + h, Ui.alpha(a.c1(), 0.35f), Ui.alpha(a.c2(), 0.35f), Ui.alpha(a.c3(), 0.45f)));
            u.strokeRr(x, y, w, h, 20, c(lighten(a.c3()), 0.45f));
            // farbige Karte: Schrift bleibt auch in hellen Themes weiß
            Palette.raw(() -> u.label("BLOCKWRAPPED", cx + 22, labelY(y, p), c(0xffffff, Palette.light() ? 0.9f : 0.6f)));
            if (Palette.light()) Palette.raw(() -> body(u, cx, y, w, h, p, () -> {
                Font wf = Fonts.display(20);
                u.text("Your " + m.recapYear, cx + 22, y + 40, wf, c(TEXT_BRIGHT));
                u.text(u.fit("recap is ready", wf, w - 44), cx + 22, y + 64, wf, c(TEXT_BRIGHT));
                double tw = u.text("Open Wrapped", cx + 22, y + CARD_H - 34, Fonts.inter(Fonts.BOLD, 13), c(TEXT_BRIGHT));
                u.drawIcon("chevron-right", cx + 26 + tw, y + CARD_H - 33, 14, c(TEXT_BRIGHT), 2.6f);
            }));
            else body(u, x, y, w, h, p, () -> {
                Font wf = Fonts.display(20);
                u.text("Your " + m.recapYear, cx + 22, y + 40, wf, c(TEXT_BRIGHT));
                u.text(u.fit("recap is ready", wf, w - 44), cx + 22, y + 64, wf, c(TEXT_BRIGHT));
                double tw = u.text("Open Wrapped", cx + 22, y + CARD_H - 34, Fonts.inter(Fonts.BOLD, 13), c(TEXT_BRIGHT));
                u.drawIcon("chevron-right", cx + 26 + tw, y + CARD_H - 33, 14, c(TEXT_BRIGHT), 2.6f);
            });
            if (p < 0.99f) Palette.raw(() -> u.drawIcon("chevron-up", cx + w - 22 - 12, labelY(y, p), 12, c(TEXT_BRIGHT, (Palette.light() ? 0.9f : 0.6f) * (1 - p)), 2.2f));
            u.hit("card:wrapped", x, y, w, h, 20); // auch als Streifen anklickbar
            u.endCard();
        }
    }

    /** Überschrift: im Streifen mittig, ausgeklappt an ihrem normalen Platz. */
    private static double labelY(double y, float p) {
        return y + 17 + 3 * p;
    }

    /** Inhalt einer Karte: wird beim Aufklappen von unten freigelegt und eingeblendet. */
    private static void body(Ui u, double x, double y, double w, double h, float p, Runnable content) {
        if (p < 0.01f) return;
        java.awt.Shape oldClip = u.g.getClip();
        u.g.clip(new java.awt.geom.RoundRectangle2D.Double(x, y, w, h, 40, 40));
        try {
            u.withAlpha(Math.min(1f, p * 1.4f - 0.2f), content);
        } finally {
            u.g.setClip(oldClip);
        }
    }

    /** Eingeklappt: verdeckte Knöpfe nicht anklickbar machen, kleiner Pfeil als Hinweis. */
    private static void stripCover(Ui u, String id, double x, double y, double w, double h, float p) {
        if (p < 0.99f) u.drawIcon("chevron-up", x + w - 22 - 12, labelY(y, p), 12, c(DIM, 0.8f * (1 - p)), 2.2f);
        if (p < 0.6f) u.hit("passive:strip:" + id, x, y, w, h, 20);
    }

    private static void continueCard(Ui u, Model m, double x, double y, double w, double h, float p) {
        u.beginCard("card:continue", x, y, w, h, 20);
        u.glass(x, y, w, h, 20);
        if (m.cont == null) {
            u.label("GET STARTED", x + 22, labelY(y, p));
            body(u, x, y, w, h, p, () -> {
                u.text("Pick a world or a server", x + 22, y + 38, Fonts.display(22), c(TEXT_BRIGHT));
                double bw = (w - 44 - 12) / 2;
                u.button("nav:singleplayer", x + 22, y + CARD_H - 18 - 38, bw, 38, "Singleplayer", Ui.Style.SECONDARY, "person");
                u.button("nav:multiplayer", x + 22 + bw + 12, y + CARD_H - 18 - 38, bw, 38, "Multiplayer", Ui.Style.PRIMARY, "people");
            });
            stripCover(u, "continue", x, y, w, h, p);
            u.endCard();
            return;
        }
        Continue c = m.cont;
        u.label("CONTINUE PLAYING", x + 22, labelY(y, p));
        body(u, x, y, w, h, p, () -> {
            double iy = y + 50;
            u.rr(x + 22, iy, 56, 56, 14, lg(x + 22, iy, x + 78, iy + 56, c.c1(), c.c2()));
            Font lf = Fonts.display(24);
            String letter = c.name().isEmpty() ? "?" : c.name().substring(0, 1).toUpperCase();
            u.textMid(letter, x + 50 - u.width(letter, lf) / 2, iy + 28, lf, c(0x1a1200));
            double bw = 96;
            double tx = x + 92, maxW = w - 92 - 22 - bw - 16;
            u.text(u.fit(c.name(), Fonts.inter(Fonts.BOLD, 18), maxW), tx, iy - 2, Fonts.inter(Fonts.BOLD, 18), c(TEXT));
            u.text(u.fit(c.sub(), Fonts.inter(Fonts.REGULAR, 12.5f), maxW), tx, iy + 22, Fonts.inter(Fonts.REGULAR, 12.5f), c(MUTED));
            u.text(u.fit(c.info(), Fonts.inter(Fonts.REGULAR, 12), maxW), tx, iy + 41, Fonts.inter(Fonts.REGULAR, 12), c(SOFT));
            u.button("continue", x + w - 22 - bw, iy + 5, bw, 46, c.server() ? "Join" : "Play", Ui.Style.PRIMARY, null);
        });
        stripCover(u, "continue", x, y, w, h, p);
        u.endCard();
    }

    // ------------------------------------------------------------------ Vibe-Lautstärke

    /** Linke Kante des Lautsprecher-Knopfs (für die Ebene über der Spielerfigur). */
    public static double vibeButtonX = -1;

    // ------------------------------------------------------------------ Kalender

    public static final double CAL_W = 304;

    /** Kalender unter der Uhr. {@code hits}: Klickflächen anlegen (in der Ebene über der Spielerfigur nicht nötig). */
    public static void calendar(Ui u, Model m, boolean hits) {
        if (m.cal != null) CalendarView.draw(u, m.cal, hits);
    }

    /** Ausklapp-Menü nochmal über der Spielerfigur zeichnen (ohne Klickflächen). */
    public static void vibeOverlay(Ui u, Model m) {
        if (vibeButtonX < 0 || !m.vibeMenu) return;
        vibeButton(u, m, vibeButtonX); // Klickflächen landen in der eigenen Ebene und stören nicht
    }

    private static void vibeButton(Ui u, Model m, double x) {
        vibeButtonX = x;
        double y = 36, s = 36;
        boolean muted = m.vibeVolume <= 0;
        float p = Math.max(u.hp("vibe:mute"), m.vibeMenu ? 0.6f : 0f);
        u.rr(x, y, s, s, 18, c(0x0a0d13, 0.62f + 0.2f * p));
        u.strokeRr(x, y, s, s, 18, m.vibeMenu ? c(lighten(Theme.accent().c1()), 0.45f) : c(0xffffff, 0.08f + 0.08f * p));
        u.drawIcon(muted ? "speaker-off" : "speaker", x + 9, y + 9, 18, c(muted ? MUTED : TEXT), 2f);
        u.hit("vibe:mute", x, y, s, s, 18);
        if (!m.vibeMenu) return;
        // Ausklapp-Menü mit senkrechtem Regler
        double pw = 56, ph = 196, px = x + s / 2 - pw / 2, py = y + s + 8;
        u.hit("passive:vibe:bridge", px, y + s, pw, 10, 0); // Lücke überbrücken, damit es offen bleibt
        u.hit("passive:vibe:panel", px, py, pw, ph, 16);
        u.shadow(px, py + 4, pw, ph, 16, 0.4f, 0x000000);
        u.rr(px, py, pw, ph, 16, c(0x0f141c, 0.96f));
        u.strokeRr(px, py, pw, ph, 16, c(0xffffff, 0.10f));
        double tx = px + pw / 2, top = py + 18, th = 130;
        VIBE_SLIDER[0] = tx;
        VIBE_SLIDER[1] = top;
        VIBE_SLIDER[2] = th;
        double t = Math.max(0, Math.min(1, m.vibeVolume / 100.0));
        Theme.Accent a = Theme.accent();
        u.rr(tx - 3, top, 6, th, 3, c(0xffffff, 0.10f));
        if (t > 0) u.rr(tx - 3, top + th * (1 - t), 6, th * t, 3, lg(0, top + th, 0, top, a.c1(), a.c2()));
        float kp = u.hp("vibe:slider");
        double kr = 8 + 1.5 * kp, ky = top + th * (1 - t);
        u.rr(tx - kr, ky - kr, kr * 2, kr * 2, kr, c(TEXT_BRIGHT));
        u.hit("vibe:slider", px + 6, top - 10, pw - 12, th + 20, 10);
        Font f = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
        String pct = m.vibeVolume + "%";
        u.textMid(pct, tx - u.width(pct, f) / 2, py + ph - 24, f, c(m.vibeVolume > 0 ? TEXT : MUTED));
    }

    // ------------------------------------------------------------------ Spiel schließen?

    /** Rückfrage nach Esc im Hauptmenü */
    public static void quitDialog(Ui u, Model m) {
        if (!m.quitAsk) return;
        double vw = u.f.vw, vh = u.f.vh;
        u.g.setPaint(c(0x000000, 0.45f));
        u.g.fill(new java.awt.geom.Rectangle2D.Double(0, 0, vw, vh));
        u.hit("quit:backdrop", 0, 0, vw, vh, 0);
        double w = 440, h = 196, x = (vw - w) / 2, y = (vh - h) / 2;
        u.shadow(x, y + 10, w, h, 18, 0.6f, 0x000000);
        u.rr(x, y, w, h, 18, c(0x111620, 0.98f));
        u.strokeRr(x, y, w, h, 18, c(0xffffff, 0.10f));
        u.hit("quit:panel", x, y, w, h, 18);
        u.rr(x + 26, y + 26, 44, 44, 13, c(0xff7b72, 0.14f));
        u.drawIcon("power", x + 37, y + 37, 22, c(0xfca5a5), 2f);
        u.text("Quit Minecraft?", x + 86, y + 26, Fonts.display(22), c(TEXT_BRIGHT));
        u.text("The game will close. Your worlds are saved.", x + 86, y + 58, Fonts.inter(Fonts.REGULAR, 13), c(MUTED));
        double bw = (w - 52 - 12) / 2, by = y + h - 26 - 44;
        u.button("quit:cancel", x + 26, by, bw, 44, "Cancel", Ui.Style.SECONDARY, null);
        u.button("quit:yes", x + 26 + bw + 12, by, bw, 44, "Quit game", Ui.Style.DANGER, "power");
        u.text("Esc cancels · Enter quits", x + 86, y + 80, Fonts.inter(Fonts.REGULAR, 11), c(DIM));
    }

    // ------------------------------------------------------------------ Konten

    /** Kontoauswahl über der Account-Karte unten links. */
    public static void accounts(Ui u, Model m) {
        if (!m.accountsOpen) return;
        double vw = u.f.vw, vh = u.f.vh;
        u.hit("acc:backdrop", 0, 0, vw, vh, 0);
        double w = 380, x = 28, rowH = 54;
        boolean flow = m.flowConfirm || m.flowBusy || m.flowError != null || m.flowCode != null || m.flowDone;
        double h = m.flowConfirm ? 226 : flow ? (m.flowCode != null ? 314 : 168) : 64 + m.accounts.size() * rowH + 64;
        double bottom = vh - 28 - 20 - 58 - 10, y = bottom - h;
        u.shadow(x, y + 6, w, h, 18, 0.5f, 0x000000);
        u.rr(x, y, w, h, 18, c(0x0f141c, 0.98f));
        u.strokeRr(x, y, w, h, 18, c(0xffffff, 0.10f));
        u.hit("acc:panel", x, y, w, h, 18);
        Theme.Accent a = Theme.accent();
        u.text(flow ? "Add a Microsoft account" : "Accounts", x + 20, y + 18, Fonts.inter(Fonts.BOLD, 15), c(TEXT_BRIGHT));
        float cp = u.hp("acc:close");
        u.rr(x + w - 44, y + 12, 30, 30, 9, c(0xffffff, 0.04f + 0.08f * cp));
        u.drawIcon("close", x + w - 37, y + 19, 16, c(cp > 0 ? TEXT_BRIGHT : MUTED), 2.2f);
        u.hit("acc:close", x + w - 44, y + 12, 30, 30, 9);
        double cy = y + 54;
        if (flow) {
            Font sf = Fonts.inter(Fonts.REGULAR, 13);
            if (m.flowConfirm) {
                double ty = cy;
                for (String line : wrap(u, "Microsoft signs you in with the account your browser already uses – that is usually the one you are playing with. "
                        + "To add a different account, sign in inside a private browser window. We open one for you in the next step.", sf, w - 40)) {
                    u.text(line, x + 20, ty, sf, c(SOFT));
                    ty += 19;
                }
                u.button("acc:continue", x + 20, y + h - 58, w - 40 - 120 - 10, 40, "Continue", Ui.Style.PRIMARY, null);
                u.button("acc:cancel", x + w - 20 - 120, y + h - 58, 120, 40, "Cancel", Ui.Style.SECONDARY, null);
            } else if (m.flowCode != null) {
                u.text("1. Open microsoft.com/link in a private window", x + 20, cy, sf, c(SOFT));
                u.text("2. Enter this code, sign in with the account to add:", x + 20, cy + 20, sf, c(SOFT));
                Font cf = Fonts.mono(true, 30);
                double cw = u.width(m.flowCode, cf);
                u.rr(x + 20, cy + 48, w - 40, 62, 14, c(a.c1(), 0.10f));
                u.strokeRr(x + 20, cy + 48, w - 40, 62, 14, c(lighten(a.c1()), 0.35f));
                u.textMid(m.flowCode, x + w / 2 - cw / 2, cy + 79, cf, c(TEXT_BRIGHT));
                u.button("acc:private", x + 20, cy + 124, w - 40 - 110, 42, "Open private window", Ui.Style.PRIMARY, "external");
                u.button("acc:copy", x + w - 20 - 100, cy + 124, 100, 42, m.flowCopied ? "Copied" : "Copy", Ui.Style.SECONDARY, m.flowCopied ? "check" : "copy");
                u.button("acc:open", x + 20, cy + 172, w - 40, 36, "Open in normal window instead", Ui.Style.SECONDARY, null);
                if (m.flowCopied) {
                    u.drawIcon("check", x + 20, cy + 224, 14, c(Theme.GOOD), 2.4f);
                    u.text("Code copied – paste it with Ctrl+V", x + 40, cy + 226, Fonts.inter(Fonts.MEDIUM, 12), c(Theme.GOOD));
                } else u.text(m.flowStatus == null ? "" : m.flowStatus, x + 20, cy + 226, Fonts.inter(Fonts.REGULAR, 12), c(MUTED));
            } else if (m.flowError != null) {
                u.drawIcon("alert", x + 20, cy + 2, 18, c(Theme.BAD), 2f);
                double ty = cy;
                for (String line : wrap(u, m.flowError, Fonts.inter(Fonts.MEDIUM, 13), w - 70)) {
                    u.text(line, x + 46, ty, Fonts.inter(Fonts.MEDIUM, 13), c(0xfca5a5));
                    ty += 18;
                }
                u.button("acc:back", x + 20, y + h - 58, 120, 40, "Back", Ui.Style.SECONDARY, "arrow-left");
            } else {
                u.drawIcon(m.flowDone ? "check" : "refresh", x + 20, cy + 2, 18, c(m.flowDone ? Theme.GOOD : lighten(a.c1())), 2.2f);
                u.text(m.flowStatus == null ? "" : m.flowStatus, x + 46, cy, Fonts.inter(Fonts.MEDIUM, 13.5f), c(TEXT));
                if (!m.flowDone) u.button("acc:cancel", x + 20, y + h - 58, 120, 40, "Cancel", Ui.Style.SECONDARY, null);
            }
            return;
        }
        for (String[] e : m.accounts) {
            String id = "acc:use:" + e[0];
            boolean active = "1".equals(e[3]);
            float p = u.hp(id);
            if (active || p > 0) u.rr(x + 8, cy, w - 16, rowH - 4, 12, active ? c(a.c1(), 0.12f) : c(0xffffff, 0.05f * p));
            u.avatar(x + 18, cy + 9, 32, e[1], 0xf59e0b, 0xef4444);
            u.text(u.fit(e[1], Fonts.inter(Fonts.SEMIBOLD, 14), w - 150), x + 62, cy + 8, Fonts.inter(Fonts.SEMIBOLD, 14), c(TEXT_BRIGHT));
            u.text(u.fit(e[2], Fonts.inter(Fonts.REGULAR, 11.5f), w - 150), x + 62, cy + 27, Fonts.inter(Fonts.REGULAR, 11.5f), c(MUTED));
            if (active) u.drawIcon("check", x + w - 44, cy + 16, 18, c(lighten(a.c1())), 2.4f);
            u.hit(id, x + 8, cy, w - 16, rowH - 4, 12);
            if (!active && "1".equals(e[4])) {
                String rid = "acc:remove:" + e[0];
                float rp = u.hp(rid);
                if (p > 0 || rp > 0) {
                    u.rr(x + w - 50, cy + 11, 28, 28, 8, c(rp > 0 ? Theme.BAD : 0xffffff, rp > 0 ? 0.18f : 0.06f));
                    u.drawIcon("trash", x + w - 43, cy + 18, 14, c(rp > 0 ? 0xfecaca : MUTED), 2f);
                    u.hit(rid, x + w - 50, cy + 11, 28, 28, 8);
                }
            }
            cy += rowH;
        }
        u.button("acc:add", x + 16, y + h - 56, w - 32, 42, "Add Microsoft account", Ui.Style.SECONDARY, "plus");
    }

    private static java.util.List<String> wrap(Ui u, String text, Font f, double maxW) {
        java.util.List<String> out = new java.util.ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            String t = line.length() == 0 ? word : line + " " + word;
            if (u.width(t, f) > maxW && line.length() > 0) {
                out.add(line.toString());
                line = new StringBuilder(word);
            } else line = new StringBuilder(t);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }
}
