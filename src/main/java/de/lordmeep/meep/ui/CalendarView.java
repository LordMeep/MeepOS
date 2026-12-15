package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import de.lordmeep.meep.data.Calendar;

/**
 * Kalender unter der Uhr: rechts der Monat, links (wenn ein Tag gewählt ist) die Termine dieses Tages und das Formular
 * für einen neuen Termin mit Erinnerung.
 */
public final class CalendarView {
    private CalendarView() {}

    public static final double CAL_W = 304, DAY_W = 324, TOP = 82, GAP = 12;
    private static final double MONTH_H = 16 + 22 + 14 + 1 + 14 + 28 + 26 + 6 * 34 + 12;

    public static final class State {
        public boolean open;
        public YearMonth month = YearMonth.now();
        public LocalDate today = LocalDate.now();
        /** gewählter Tag (null = nur der Monat) */
        public LocalDate day;
        /** Formular offen; editing = Termin, der bearbeitet wird (null = neu) */
        public boolean form;
        public Calendar.Event editing;
        public final TextField title = new TextField("", "e.g. Dentist, raid at 8 pm …", 60);
        /** Uhrzeit aus den Rädern: Stunde 0–23, Minute 0–59 */
        public int hour = 9, min;
        /** Räder: Versatz in Zeilen, der weich auf 0 zurückläuft (Animation nach einem Schritt) */
        public float hourOff, minOff;
        long animAt;
        /** Ziehen: Spalte ('h'/'m', 0 = keine) und Versatz in Zeilen, der direkt der Maus folgt */
        public char dragCol;
        public float dragFrac;
        /** Wo die Räder zuletzt gezeichnet wurden (virtuell); die Zahlen liegen auf einer eigenen kleinen Ebene */
        public double wheelX, wheelY;
        public boolean wheelShown;
        /** Tag, an dem das Formular geöffnet wurde (zum Verschieben auf einen anderen Tag) */
        public LocalDate formDay;
        public boolean allDay;
        public int before, nag, repeat;
        /** Speichern versucht, aber etwas fehlt */
        public boolean tried;
        /** Änderungen am Inhalt (für das Neuzeichnen) */
        public int version;

        public String key() {
            return open + "|" + month + "|" + today + "|" + day + "|" + form + "|" + allDay + before + nag + repeat + tried + "|" + version + "|"
                     + title.text + "|" + (hour >= 12) + "|" + formDay + "|" + Calendar.all().size() + Calendar.ringing().size();
        }
    }

    // ------------------------------------------------------------------ Zeichnen

    public static void draw(Ui u, State s, boolean hits) {
        s.wheelShown = false;
        if (!s.open) return;
        double vw = u.f.vw, x = vw - 36 - CAL_W;
        if (hits) u.hit("cal:backdrop", 0, 0, vw, u.f.vh, 0); // daneben klicken schließt
        List<Calendar.Event> ringing = Calendar.ringing();
        double mh = MONTH_H + 34 + (ringing.isEmpty() ? 0 : 46);
        month(u, s, x, TOP, mh, ringing, hits);
        if (s.day != null) day(u, s, x - GAP - DAY_W, TOP, Math.max(mh, s.form ? 0 : mh), hits);
    }

    private static void panel(Ui u, double x, double y, double w, double h, String id, boolean hits) {
        u.shadow(x, y + 8, w, h, 18, 0.55f, 0x000000);
        u.rr(x, y, w, h, 18, c(0x111620, 0.97f));
        u.strokeRr(x, y, w, h, 18, c(0xffffff, 0.10f));
        if (hits) u.hit(id, x, y, w, h, 18);
    }

    private static void month(Ui u, State s, double x, double y, double h, List<Calendar.Event> ringing, boolean hits) {
        double cell = (CAL_W - 32) / 7, rowH = 34;
        Theme.Accent a = Theme.accent();
        int sun = lighten(a.c1());
        panel(u, x, y, CAL_W, h, "passive:cal:panel", hits);
        String full = s.today.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US));
        u.text(full, x + 18, y + 16, Fonts.inter(Fonts.SEMIBOLD, 15), c(TEXT_BRIGHT));
        double dy = y + 16 + 22 + 14;
        u.g.setPaint(c(0xffffff, 0.07f));
        u.g.fillRect((int) (x + 1), (int) dy, (int) (CAL_W - 2), 1);

        double my = dy + 14;
        String month = s.month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US));
        u.textMid(month, x + 18, my + 14, Fonts.inter(Fonts.BOLD, 14), c(TEXT_BRIGHT));
        double bx = x + CAL_W - 16 - 28;
        arrow(u, "cal:next", bx, my, "chevron-down", hits);
        arrow(u, "cal:prev", bx - 32, my, "chevron-up", hits);
        if (!s.month.equals(YearMonth.from(s.today))) {
            Font tf = Fonts.inter(Fonts.SEMIBOLD, 11.5f);
            double tw = u.width("Today", tf) + 20, tx = bx - 32 - 8 - tw;
            float tp = u.hp("cal:today");
            u.rr(tx, my + 3, tw, 22, 11, c(a.c1(), 0.16f + 0.14f * tp));
            u.strokeRr(tx, my + 3, tw, 22, 11, c(sun, 0.35f + 0.3f * tp));
            u.textMid("Today", tx + 10, my + 14, tf, c(sun));
            if (hits) u.hit("cal:today", tx, my + 3, tw, 22, 11);
        }

        double gy = my + 28 + 8;
        String[] wd = {"Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"};
        Font hf = Fonts.inter(Fonts.BOLD, 11.5f);
        for (int i = 0; i < 7; i++) {
            double cx = x + 16 + i * cell + cell / 2;
            u.textMid(wd[i], cx - u.width(wd[i], hf) / 2, gy + 8, hf, c(i == 6 ? sun : Theme.SOFT, i == 6 ? 1f : 0.9f));
        }
        LocalDate first = s.month.atDay(1);
        LocalDate d = first.minusDays(first.getDayOfWeek().getValue() - 1);
        double ry = gy + 26;
        Font df = Fonts.inter(Fonts.MEDIUM, 13), tdf = Fonts.inter(Fonts.BOLD, 13);
        for (int r = 0; r < 6; r++) {
            for (int i = 0; i < 7; i++, d = d.plusDays(1)) {
                double cx = x + 16 + i * cell + cell / 2, cy = ry + r * rowH + rowH / 2;
                boolean inMonth = d.getMonth() == s.month.getMonth(), today = d.equals(s.today), sunday = i == 6, sel = d.equals(s.day);
                String id = "cal:day:" + d;
                float hp = u.hp(id);
                String t = Integer.toString(d.getDayOfMonth());
                double rad = 15;
                if (today) {
                    u.g.setPaint(Ui.lg(cx - rad, cy - rad, cx + rad, cy + rad, a.c1(), a.c2()));
                    u.g.fill(new java.awt.geom.Ellipse2D.Double(cx - rad, cy - rad, rad * 2, rad * 2));
                } else if (sel || hp > 0) {
                    u.g.setPaint(c(sel ? a.c1() : 0xffffff, sel ? 0.22f : 0.07f * hp));
                    u.g.fill(new java.awt.geom.Ellipse2D.Double(cx - rad, cy - rad, rad * 2, rad * 2));
                }
                if (sel) {
                    u.g.setPaint(c(sun, 0.8f));
                    u.g.setStroke(new java.awt.BasicStroke(1.6f));
                    u.g.draw(new java.awt.geom.Ellipse2D.Double(cx - rad - 2, cy - rad - 2, rad * 2 + 4, rad * 2 + 4));
                }
                if (today) u.textMid(t, cx - u.width(t, tdf) / 2, cy - 1, tdf, c(a.onAccent()));
                else {
                    int col = sunday ? sun : inMonth ? TEXT : Theme.MUTED;
                    u.textMid(t, cx - u.width(t, df) / 2, cy - 1, df, c(col, inMonth ? 1f : 0.45f));
                }
                // Punkt: an diesem Tag ist etwas geplant
                if (Calendar.hasEvents(d)) {
                    u.g.setPaint(today ? c(a.onAccent(), 0.9f) : c(sun, inMonth ? 1f : 0.5f));
                    u.g.fill(new java.awt.geom.Ellipse2D.Double(cx - 2, cy + 8, 4, 4));
                }
                if (hits) u.hit(id, cx - 16, cy - 16, 32, 32, 16);
            }
        }
        double fy = ry + 6 * rowH + 4;
        if (!ringing.isEmpty()) {
            // Erinnerungen, die sich wiederholen, bis man sie abschaltet
            Calendar.Event e = ringing.get(0);
            u.rr(x + 12, fy, CAL_W - 24, 38, 12, c(a.c1(), 0.16f));
            u.strokeRr(x + 12, fy, CAL_W - 24, 38, 12, c(sun, 0.4f));
            u.drawIcon("bell", x + 24, fy + 11, 16, c(sun), 2f);
            String label = ringing.size() == 1 ? e.title : ringing.size() + " reminders running";
            Font lf = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
            u.textMid(u.fit(label, lf, CAL_W - 24 - 40 - 76), x + 48, fy + 19, lf, c(TEXT_BRIGHT));
            chip(u, "cal:stopall", "Stop", x + CAL_W - 12 - 8 - 62, fy + 7, 62, true, hits);
            fy += 46;
        }
        Font hint = Fonts.inter(Fonts.REGULAR, 12);
        String ht = s.day == null ? "Click a day to plan something" : s.form ? "Click another day to change the date" : "";
        if (!ht.isEmpty()) u.textMid(ht, x + CAL_W / 2 - u.width(ht, hint) / 2, fy + 12, hint, c(MUTED));
    }

    private static void day(Ui u, State s, double x, double y, double minH, boolean hits) {
        Theme.Accent a = Theme.accent();
        double pad = 18, w = DAY_W, iw = w - pad * 2;
        List<Calendar.Event> events = Calendar.on(s.day);
        double h = s.form ? formHeight(u, s, iw) : Math.max(minH, 70 + Math.max(1, events.size()) * 58 + 60);
        panel(u, x, y, w, h, "passive:cal:day", hits);
        // Kopf: Datum
        String title = s.day.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US));
        long diff = java.time.temporal.ChronoUnit.DAYS.between(s.today, s.day);
        String rel = diff == 0 ? "Today" : diff == 1 ? "Tomorrow" : diff == -1 ? "Yesterday" : diff > 0 ? "In " + diff + " days" : (-diff) + " days ago";
        if (s.form) {
            rel = s.editing == null ? "New reminder" : "Edit reminder";
            if (s.editing != null && s.formDay != null && !s.formDay.equals(s.day))
                rel = "Moving from " + s.formDay.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US));
        }
        u.text(title, x + pad, y + 16, Fonts.inter(Fonts.SEMIBOLD, 15), c(TEXT_BRIGHT));
        u.text(rel, x + pad, y + 38, Fonts.inter(Fonts.MEDIUM, 12), c(s.form ? lighten(a.c1()) : MUTED));
        float cp = u.hp("cal:dayclose");
        u.rr(x + w - 44, y + 14, 30, 30, 9, c(0xffffff, 0.04f + 0.08f * cp));
        u.drawIcon("close", x + w - 37, y + 21, 16, c(cp > 0 ? TEXT_BRIGHT : MUTED), 2.2f);
        if (hits) u.hit("cal:dayclose", x + w - 44, y + 14, 30, 30, 9);
        double cy = y + 66;
        if (s.form) {
            form(u, s, x + pad, cy, iw, y + h, hits);
            return;
        }
        if (events.isEmpty()) {
            u.drawIcon("calendar", x + pad, cy + 6, 18, c(DIM), 2f);
            u.text("Nothing planned yet.", x + pad + 28, cy + 7, Fonts.inter(Fonts.MEDIUM, 13), c(MUTED));
            cy += 44;
        }
        Font tf = Fonts.inter(Fonts.SEMIBOLD, 13.5f), sf = Fonts.inter(Fonts.REGULAR, 11.5f), timeF = Fonts.inter(Fonts.BOLD, 13);
        for (Calendar.Event e : events) {
            String id = "cal:edit:" + e.id;
            float hp = u.hp(id);
            double rh = 52;
            u.rr(x + 10, cy, w - 20, rh, 12, c(0xffffff, 0.035f + 0.04f * hp));
            String tt = e.allDay() ? "All day" : e.timeText();
            Font tff = e.allDay() ? Fonts.inter(Fonts.BOLD, 11) : timeF;
            u.textMid(tt, x + pad, cy + rh / 2, tff, c(lighten(a.c1())));
            double tx = x + pad + 54, right = x + w - 18;
            boolean ring = e.ringing;
            double bw = ring ? 62 : 30;
            u.text(u.fit(e.title, tf, right - bw - 8 - tx), tx, cy + 9, tf, c(TEXT_BRIGHT));
            u.text(u.fit(e.sub(), sf, right - bw - 8 - tx), tx, cy + 29, sf, c(MUTED));
            if (hits) u.hit(id, x + 10, cy, w - 20, rh, 12);
            if (ring) chip(u, "cal:stop:" + e.id, "Stop", right - 62, cy + rh / 2 - 13, 62, true, hits);
            else if (hp > 0 || u.hp("cal:del:" + e.id) > 0) {
                String did = "cal:del:" + e.id;
                float dp = u.hp(did);
                u.rr(right - 30, cy + rh / 2 - 15, 30, 30, 9, c(0xff6b6b, 0.08f + 0.14f * dp));
                u.drawIcon("trash", right - 23, cy + rh / 2 - 8, 16, c(dp > 0 ? 0xff9b9b : MUTED), 2f);
                if (hits) u.hit(did, right - 30, cy + rh / 2 - 15, 30, 30, 9);
            }
            cy += rh + 6;
        }
        // neuer Termin
        double by = Math.max(cy + 6, y + h - 18 - 40);
        String id = "cal:new";
        float p = u.hp(id);
        u.rr(x + pad, by, w - pad * 2, 40, 12, Ui.lg(x, by, x + w, by + 40, a.c1(), a.c2()));
        if (p > 0) u.rr(x + pad, by, w - pad * 2, 40, 12, c(0xffffff, 0.08f * p));
        Font bf = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
        String bl = "Add a reminder";
        double lw = u.width(bl, bf) + 22;
        u.drawIcon("plus", x + w / 2 - lw / 2, by + 12, 16, c(a.onAccent()), 2.2f);
        u.textMid(bl, x + w / 2 - lw / 2 + 22, by + 20, bf, c(a.onAccent()));
        if (hits) u.hit(id, x + pad, by, w - pad * 2, 40, 12);
    }

    // ------------------------------------------------------------------ Formular

    private static final int[][] BEFORE = {{0, 5, 15, 60}, {0, 1440}};
    private static final String[][] BEFORE_L = {{"At the time", "5 min before", "15 min before", "1 hour before"}, {"On the day", "The day before"}};
    private static final int[] NAG = {0, 5, 10, 30};
    private static final String[] NAG_L = {"Just once", "Every 5 min", "Every 10 min", "Every 30 min"};
    private static final int[] REPEAT = {0, 1, 7};
    private static final String[] REPEAT_L = {"Only this day", "Every day", "Every week"};

    private static double formHeight(Ui u, State s, double iw) {
        double h = 66;
        h += 20 + 40 + 14; // Was
        h += 20 + WHEEL_H + 14; // Wann
        h += 20 + chipsHeight(u, s.allDay ? BEFORE_L[1] : BEFORE_L[0], iw) + 14;
        h += 20 + chipsHeight(u, NAG_L, iw) + (s.nag > 0 ? 20 : 0) + 14;
        h += 20 + chipsHeight(u, REPEAT_L, iw) + 18;
        h += 40 + 18;
        return h;
    }


    private static void form(Ui u, State s, double x, double y, double w, double bottom, boolean hits) {
        Theme.Accent a = Theme.accent();
        Font lf = Fonts.inter(Fonts.SEMIBOLD, 11.5f), ff = Fonts.inter(Fonts.MEDIUM, 13.5f);
        label(u, "WHAT", x, y, lf);
        u.textField("cal:f:title", x, y + 20, w, 40, s.title, ff, null, 0, 14);
        if (s.tried && s.title.text.isBlank()) u.strokeRr(x, y + 20, w, 40, 12, c(0xff7b7b, 0.8f));
        y += 20 + 40 + 14;
        label(u, "WHEN", x, y, lf);
        wheel(u, s, x, y + 20, hits);
        chip(u, "cal:allday", "All day", x + wheelW() + 10, y + 20 + WHEEL_H / 2 - 14, 0, s.allDay, hits);
        y += 20 + WHEEL_H;
        y += 14;
        label(u, "REMIND ME", x, y, lf);
        int[] bv = s.allDay ? BEFORE[1] : BEFORE[0];
        y = chips(u, "cal:before:", s.allDay ? BEFORE_L[1] : BEFORE_L[0], bv, s.before, x, y + 20, w, hits) + 14;
        label(u, "KEEP REMINDING", x, y, lf);
        y = chips(u, "cal:nag:", NAG_L, NAG, s.nag, x, y + 20, w, hits);
        if (s.nag > 0) {
            u.text("Until you press Stop here or in the pause menu", x, y + 4, Fonts.inter(Fonts.REGULAR, 11.5f), c(MUTED));
            y += 20;
        }
        y += 14;
        label(u, "REPEAT", x, y, lf);
        chips(u, "cal:repeat:", REPEAT_L, REPEAT, s.repeat, x, y + 20, w, hits);
        // Knöpfe unten
        double by = bottom - 18 - 40;
        double delW = s.editing != null ? 40 : 0;
        double gap = 8, bw = (w - delW - (delW > 0 ? gap : 0) - gap) / 2;
        double bx = x + delW + (delW > 0 ? gap : 0);
        if (s.editing != null) {
            float dp = u.hp("cal:delete");
            u.rr(x, by, 40, 40, 12, c(0xff6b6b, 0.08f + 0.14f * dp));
            u.drawIcon("trash", x + 12, by + 12, 16, c(dp > 0 ? 0xffb0b0 : 0xff8f8f), 2f);
            if (hits) u.hit("cal:delete", x, by, 40, 40, 12);
        }
        float cp = u.hp("cal:cancel");
        u.rr(bx, by, bw, 40, 12, c(0xffffff, 0.05f + 0.06f * cp));
        Font bf = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
        u.textMid("Cancel", bx + bw / 2 - u.width("Cancel", bf) / 2, by + 20, bf, c(SOFT));
        if (hits) u.hit("cal:cancel", bx, by, bw, 40, 12);
        double sx = bx + bw + gap;
        float sp = u.hp("cal:save");
        u.rr(sx, by, bw, 40, 12, Ui.lg(sx, by, sx + bw, by + 40, a.c1(), a.c2()));
        if (sp > 0) u.rr(sx, by, bw, 40, 12, c(0xffffff, 0.08f * sp));
        u.textMid("Save", sx + bw / 2 - u.width("Save", bf) / 2, by + 20, bf, c(a.onAccent()));
        if (hits) u.hit("cal:save", sx, by, bw, 40, 12);
    }

    // ------------------------------------------------------------------ Uhrzeit-Räder

    public static final double WHEEL_W = 200, WHEEL_H = 96, ROW = 30;

    /** ohne AM/PM-Knöpfe (24-Stunden-Format) ist das Rad schmaler */
    private static double wheelW() {
        return de.lordmeep.meep.data.MeepConfig.clock24 ? 148 : WHEEL_W;
    }

    /** Zwei Räder (Stunde 1–12, Minute) wie beim Handy-Wecker, rechts AM/PM. Ganztägig: ausgegraut, Klick schaltet zurück. */
    private static void wheel(Ui u, State s, double x, double y, boolean hits) {
        Theme.Accent a = Theme.accent();
        boolean off = s.allDay;
        float on = off ? 0.35f : 1f;
        float hp = off ? u.hp("cal:timeon") : 0;
        double w = wheelW(), h = WHEEL_H, cy = y + h / 2;
        u.rr(x, y, w, h, 12, c(0xffffff, 0.035f + 0.04f * hp));
        u.strokeRr(x, y, w, h, 12, c(0xffffff, 0.08f));
        // Auswahlband in der Mitte
        u.rr(x + 6, cy - 17, 136, 34, 10, c(a.c1(), off ? 0.05f : 0.14f));
        double hx = x + 42, mx = x + 106;
        // Zeile über/unter der Mitte: beim Überfahren leicht hinterlegen (Klick = ein Schritt)
        for (String col : new String[] {"h", "m"}) {
            double cx = col.equals("h") ? hx : mx;
            float up = u.hp("cal:wh:" + col + ":up"), dn = u.hp("cal:wh:" + col + ":dn");
            if (up > 0) u.rr(cx - 24, cy - 17 - ROW + 2, 48, ROW - 4, 8, c(0xffffff, 0.05f * up));
            if (dn > 0) u.rr(cx - 24, cy + 17 + 2, 48, ROW - 4, 8, c(0xffffff, 0.05f * dn));
        }
        s.wheelX = x;
        s.wheelY = y;
        s.wheelShown = true;
        Font colon = Fonts.inter(Fonts.BOLD, 20);
        u.textMid(":", x + 74 - u.width(":", colon) / 2, cy - 2, colon, c(TEXT_BRIGHT, 0.8f * on));
        // AM / PM untereinander, klar getrennt (nicht im 24-Stunden-Format)
        if (!de.lordmeep.meep.data.MeepConfig.clock24) {
            double px = x + 148, pw = w - 148 - 8;
            boolean pm = s.hour >= 12;
            ampm(u, "cal:ampm:am", "AM", px, cy - 31, pw, !pm, on, hits && !off);
            ampm(u, "cal:ampm:pm", "PM", px, cy + 3, pw, pm, on, hits && !off);
        }
        if (!hits) return;
        if (off) {
            u.hit("cal:timeon", x, y, w, h, 12);
            return;
        }
        // Spalten: Mitte zum Ziehen, darüber/darunter klicken = ein Schritt; Mausrad über der ganzen Spalte
        for (String col : new String[] {"h", "m"}) {
            double cx = col.equals("h") ? hx : mx;
            u.hit("cal:wh:" + col + ":up", cx - 28, y, 56, cy - 17 - y, 8);
            u.hit("cal:wh:" + col, cx - 28, cy - 17, 56, 34, 8);
            u.hit("cal:wh:" + col + ":dn", cx - 28, cy + 17, 56, y + h - cy - 17, 8);
        }
    }

    /**
     * Die Zahlen der Räder – eigene kleine Ebene, die jedes Bild neu gezeichnet wird, ohne dass der Kalender oder das
     * Menü darunter neu gezeichnet werden müssen (sonst ruckelt das Drehen).
     */
    public static void wheelNumbers(Ui u, State s) {
        if (!s.wheelShown) return;
        double x = s.wheelX, y = s.wheelY, cy = y + WHEEL_H / 2;
        float on = s.allDay ? 0.35f : 1f;
        java.awt.Shape clip = u.g.getClip();
        u.g.clip(new java.awt.geom.RoundRectangle2D.Double(x, y, 140, WHEEL_H, 24, 24));
        boolean h24 = de.lordmeep.meep.data.MeepConfig.clock24;
        int h12 = s.hour % 12 == 0 ? 12 : s.hour % 12;
        double hx = x + 42, mx = x + 106;
        float ho = s.hourOff + (s.dragCol == 'h' ? s.dragFrac : 0), mo = s.minOff + (s.dragCol == 'm' ? s.dragFrac : 0);
        for (int i = -3; i <= 3; i++) {
            String hv = h24 ? String.format(Locale.ROOT, "%02d", Math.floorMod(s.hour + i, 24)) : Integer.toString(Math.floorMod(h12 - 1 + i, 12) + 1);
            String mv = String.format(Locale.ROOT, "%02d", Math.floorMod(s.min + i, 60));
            wheelCell(u, hv, hx, cy + (i + ho) * ROW, i + ho, on, 0);
            wheelCell(u, mv, mx, cy + (i + mo) * ROW, i + mo, on, 0);
        }
        u.g.setClip(clip);
    }

    /** Bereich der Zahlen (virtuell): x, y, w, h. */
    public static double[] wheelBox(State s) {
        return new double[] {s.wheelX, s.wheelY, 140, WHEEL_H};
    }

    private static void wheelCell(Ui u, String t, double cx, double cy, double dist, float on, float hover) {
        double d = Math.min(2, Math.abs(dist));
        float size = (float) (22 - Math.min(1, d) * 6);
        Font f = Fonts.inter(d < 0.5 ? Fonts.BOLD : Fonts.MEDIUM, size);
        float alpha = (float) Math.max(0, 1 - d * 0.62) + 0.2f * hover;
        u.textMid(t, cx - u.width(t, f) / 2, cy, f, c(d < 0.5 ? TEXT_BRIGHT : SOFT, Math.min(1f, alpha) * on));
    }

    private static void ampm(Ui u, String id, String label, double x, double y, double w, boolean sel, float on, boolean hits) {
        Theme.Accent a = Theme.accent();
        Font f = Fonts.inter(Fonts.BOLD, 12);
        float p = u.hp(id);
        u.rr(x, y, w, 28, 9, sel ? c(a.c1(), (0.30f + 0.08f * p) * on) : c(0xffffff, (0.04f + 0.06f * p) * on));
        if (sel) u.strokeRr(x, y, w, 28, 9, c(lighten(a.c1()), 0.7f * on));
        u.textMid(label, x + w / 2 - u.width(label, f) / 2, y + 14, f, c(sel ? TEXT_BRIGHT : MUTED, on));
        if (hits) u.hit(id, x, y, w, 28, 9);
    }

    /** Ein Rad um delta Schritte drehen ('h' = Stunde, 'm' = Minute). */
    public static void step(State s, char col, int delta) {
        step(s, col, delta, true);
    }

    /** anim = false: beim Ziehen folgt das Rad direkt der Maus, ohne nachzufedern. */
    public static void step(State s, char col, int delta, boolean anim) {
        if (s.allDay) {
            s.allDay = false;
            s.before = 0;
            s.version++;
        }
        if (!anim) {
            if (col == 'h') s.hour = de.lordmeep.meep.data.MeepConfig.clock24 ? Math.floorMod(s.hour + delta, 24)
                    : Math.floorMod(s.hour % 12 + delta, 12) + (s.hour >= 12 ? 12 : 0);
            else s.min = Math.floorMod(s.min + delta, 60);
            return;
        }
        if (col == 'h') {
            boolean pm = s.hour >= 12;
            s.hour = de.lordmeep.meep.data.MeepConfig.clock24 ? Math.floorMod(s.hour + delta, 24) : Math.floorMod(s.hour % 12 + delta, 12) + (pm ? 12 : 0);
            s.hourOff = Math.max(-2.5f, Math.min(2.5f, s.hourOff + delta));
        } else {
            s.min = Math.floorMod(s.min + delta, 60);
            s.minOff = Math.max(-2.5f, Math.min(2.5f, s.minOff + delta));
        }
    }

    /** Räder weich einrasten lassen. true = bewegt sich noch. */
    public static boolean tick(State s, long now) {
        long dt = Math.min(50, Math.max(0, now - s.animAt));
        s.animAt = now;
        if (s.hourOff == 0 && s.minOff == 0) return false;
        float k = (float) Math.exp(-dt / 70.0);
        s.hourOff *= k;
        s.minOff *= k;
        if (Math.abs(s.hourOff) < 0.01f) s.hourOff = 0;
        if (Math.abs(s.minOff) < 0.01f) s.minOff = 0;
        return true;
    }

    private static void label(Ui u, String t, double x, double y, Font f) {
        u.text(t, x, y, f, c(MUTED));
    }

    private static double chipsHeight(Ui u, String[] labels, double w) {
        Font f = Fonts.inter(Fonts.SEMIBOLD, 12);
        double cx = 0, rows = 1;
        for (String l : labels) {
            double cw = u.width(l, f) + 24;
            if (cx > 0 && cx + cw > w) {
                rows++;
                cx = 0;
            }
            cx += cw + 6;
        }
        return rows * 28 + (rows - 1) * 6;
    }

    private static double chips(Ui u, String prefix, String[] labels, int[] values, int current, double x, double y, double w, boolean hits) {
        Font f = Fonts.inter(Fonts.SEMIBOLD, 12);
        double cx = x, cy = y;
        for (int i = 0; i < labels.length; i++) {
            double cw = u.width(labels[i], f) + 24;
            if (cx > x && cx + cw > x + w) {
                cx = x;
                cy += 34;
            }
            chip(u, prefix + values[i], labels[i], cx, cy, cw, values[i] == current, hits);
            cx += cw + 6;
        }
        return cy + 28;
    }

    private static void chip(Ui u, String id, String label, double x, double y, double w, boolean on, boolean hits) {
        Theme.Accent a = Theme.accent();
        Font f = Fonts.inter(Fonts.SEMIBOLD, 12);
        if (w <= 0) w = u.width(label, f) + 24;
        float p = u.hp(id);
        u.rr(x, y, w, 26 + 2, 14, on ? c(a.c1(), 0.24f + 0.08f * p) : c(0xffffff, 0.05f + 0.06f * p));
        u.strokeRr(x, y, w, 28, 14, on ? c(lighten(a.c1()), 0.65f) : c(0xffffff, 0.08f + 0.06f * p));
        u.textMid(label, x + w / 2 - u.width(label, f) / 2, y + 14, f, c(on ? TEXT_BRIGHT : SOFT));
        if (hits) u.hit(id, x, y, w, 28, 14);
    }

    private static void arrow(Ui u, String id, double x, double y, String icon, boolean hits) {
        float p = u.hp(id);
        if (p > 0) u.rr(x, y, 28, 28, 8, c(0xffffff, 0.08f * p));
        u.drawIcon(icon, x + 7, y + 7, 14, c(Ui.mix(Theme.SOFT, TEXT_BRIGHT, p)), 2.2f);
        if (hits) u.hit(id, x, y, 28, 28, 8);
    }

    // ------------------------------------------------------------------ Eingaben

    /** Liegt (vx, vy) über dem Kalender (für das Mausrad)? */
    public static boolean overMonth(State s, double vw, double vx, double vy) {
        return s.open && vx >= vw - 36 - CAL_W && vy >= TOP && vy <= TOP + MONTH_H + 80;
    }

    /** Escape: erst das Formular, dann den Tag, dann den Kalender schließen. */
    public static void escape(State s) {
        if (s.form) s.form = false;
        else if (s.day != null) s.day = null;
        else s.open = false;
        s.version++;
    }

    /** Aktion aus dem Kalender. true = gehört hierher. */
    public static boolean action(State s, String id) {
        if (!id.startsWith("cal:")) return false;
        String r = id.substring(4);
        if (r.startsWith("wh:")) {
            // Rad um einen Schritt drehen: nur die kleine Zahlen-Ebene ändert sich, nichts sonst neu zeichnen
            if (r.endsWith(":up")) step(s, r.charAt(3), -1);
            else if (r.endsWith(":dn")) step(s, r.charAt(3), 1);
            return true;
        }
        s.version++;
        switch (r) {
            case "backdrop" -> s.open = false;
            case "prev" -> s.month = s.month.minusMonths(1);
            case "next" -> s.month = s.month.plusMonths(1);
            case "today" -> s.month = YearMonth.now();
            case "dayclose" -> {
                if (s.form) s.form = false;
                else s.day = null;
            }
            case "new" -> startForm(s, null);
            case "cancel" -> s.form = false;
            case "allday" -> {
                s.allDay = !s.allDay;
                s.before = 0;
            }
            case "timeon" -> {
                s.allDay = false;
                s.before = 0;
            }
            case "save" -> save(s);
            case "delete" -> {
                if (s.editing != null) Calendar.remove(s.editing);
                s.form = false;
            }
            case "stopall" -> Calendar.stopAll();
            default -> {
                if (r.startsWith("day:")) {
                    LocalDate d = LocalDate.parse(r.substring(4));
                    if (s.form) {
                        // Formular offen: nur den Tag wechseln, Eingaben bleiben (verschiebt beim Speichern)
                        s.day = d;
                        if (!YearMonth.from(d).equals(s.month)) s.month = YearMonth.from(d);
                    } else if (d.equals(s.day)) s.day = null;
                    else {
                        s.day = d;
                        s.form = false;
                        if (!YearMonth.from(d).equals(s.month)) s.month = YearMonth.from(d);
                    }
                } else if (r.startsWith("edit:")) {
                    Calendar.Event e = Calendar.find(r.substring(5));
                    if (e != null) startForm(s, e);
                } else if (r.startsWith("del:")) {
                    Calendar.Event e = Calendar.find(r.substring(4));
                    if (e != null) Calendar.remove(e);
                } else if (r.startsWith("stop:")) {
                    Calendar.Event e = Calendar.find(r.substring(5));
                    if (e != null) Calendar.stop(e);
                } else if (r.startsWith("ampm:")) {
                    s.hour = s.hour % 12 + (r.endsWith("pm") ? 12 : 0);
                } else if (r.startsWith("before:")) s.before = Integer.parseInt(r.substring(7));
                else if (r.startsWith("nag:")) s.nag = Integer.parseInt(r.substring(4));
                else if (r.startsWith("repeat:")) s.repeat = Integer.parseInt(r.substring(7));
                else if (r.startsWith("f:") || r.startsWith("passive")) return true;
            }
        }
        return true;
    }

    private static void startForm(State s, Calendar.Event e) {
        s.form = true;
        s.tried = false;
        s.editing = e;
        s.formDay = s.day;
        s.hourOff = s.minOff = 0;
        if (e != null) {
            s.title.setText(e.title);
            s.allDay = e.allDay();
            int m = e.allDay() ? 9 * 60 : e.minute;
            s.hour = m / 60;
            s.min = m % 60;
            s.before = e.before;
            s.nag = e.nag;
            s.repeat = e.repeat;
        } else {
            s.title.setText("");
            s.allDay = false;
            java.time.LocalTime now = java.time.LocalTime.now();
            int def = s.day != null && s.day.equals(LocalDate.now()) ? Math.min(23, now.getHour() + 1) * 60 : 9 * 60;
            s.hour = def / 60;
            s.min = def % 60;
            s.before = 0;
            s.nag = 0;
            s.repeat = 0;
        }
    }

    private static void save(State s) {
        s.tried = true;
        String t = s.title.text.strip();
        int minute = s.allDay ? -1 : s.hour * 60 + s.min;
        if (t.isEmpty() || s.day == null) return;
        if (s.editing != null && Calendar.all().contains(s.editing)) {
            Calendar.Event e = s.editing;
            e.title = t;
            e.minute = minute;
            e.before = s.before;
            e.nag = s.nag;
            e.repeat = s.repeat;
            // auf einen anderen Tag gelegt: dorthin verschieben (bei Wiederholungen beginnt die Reihe dann dort)
            if (e.repeat == 0 || !s.day.equals(s.formDay)) e.date = s.day;
            Calendar.update(e);
        } else Calendar.add(t, s.day, minute, s.before, s.repeat, s.nag);
        s.form = false;
        s.tried = false;
    }
}
