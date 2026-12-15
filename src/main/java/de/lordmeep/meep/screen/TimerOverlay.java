package de.lordmeep.meep.screen;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.util.List;

import de.lordmeep.meep.console.TimerManager;
import de.lordmeep.meep.ui.Fonts;
import de.lordmeep.meep.ui.Frame;
import de.lordmeep.meep.ui.Theme;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/**
 * Timer der Konsole als kleine Karten über HUD und Menüs. Bei offenem Screen (Maus frei) lassen sie sich verschieben,
 * in der Breite ändern, pausieren und stoppen; abgelaufene Timer leuchten, bis man sie anklickt.
 */
public final class TimerOverlay {

    private static final OverlayCanvas CANVAS = new OverlayCanvas("timers");
    private static final double H = 58, GAP = 10, MIN_W = 170, MAX_W = 420;

    private static TimerManager.Timer dragging;
    private static int dragMode; // 1 verschieben, 2 Breite
    private static double dragVX, dragVY, startX, startY, startW;
    private static boolean interactive;

    private TimerOverlay() {
    }

    private static java.nio.file.Path file() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("meep").resolve("timers.json");
    }

    /** Beim Start: gespeicherte Timer laden und ab dann bei jeder Änderung speichern. */
    public static void init() {
        try {
            java.nio.file.Path f = file();
            if (java.nio.file.Files.exists(f)) tm().fromJson(java.nio.file.Files.readString(f));
        } catch (Exception e) {
            System.err.println("[Meep] Timer konnten nicht geladen werden: " + e);
        }
        tm().onChange = () -> {
            try {
                java.nio.file.Path f = file();
                java.nio.file.Files.createDirectories(f.getParent());
                java.nio.file.Files.writeString(f, tm().toJson());
            } catch (Exception e) {
                System.err.println("[Meep] Timer konnten nicht gespeichert werden: " + e);
            }
        };
    }

    private static TimerManager tm() {
        return MeepConsoleScreen.TIMERS;
    }

    /** Pro Tick: abgelaufene Timer melden. */
    public static void tick(Minecraft mc) {
        for (TimerManager.Timer t : tm().newlyFinished()) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING, 1.6f));
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL, 1.2f));
        }
    }

    /** Wo die Karte liegt (automatisch rechts oben gestapelt, bis man sie verschiebt). */
    private static double[] rect(TimerManager.Timer t, int index, double vw) {
        double w = Math.max(MIN_W, Math.min(MAX_W, t.w));
        double x = Double.isNaN(t.x) ? vw - 20 - w : t.x;
        double y = Double.isNaN(t.y) ? 20 + ShotToast.reserved() + index * (H + GAP) : t.y;
        x = Math.max(0, Math.min(vw - w, x));
        y = Math.max(0, Math.min(720 - H, y));
        return new double[]{x, y, w, H};
    }

    /** Laufende Konsolen-Skripte, die angezeigt werden (wait-Schleifen, when, Makros). */
    private static List<de.lordmeep.meep.console.ConsoleEngine.Job> jobs() {
        List<de.lordmeep.meep.console.ConsoleEngine.Job> out = new java.util.ArrayList<>();
        for (var j : MeepConsoleScreen.jobs()) if (j.visible() && !j.stop && j.card == null) out.add(j);
        return out;
    }

    private static List<de.lordmeep.meep.console.ConsoleEngine.MacroCard> cards() {
        return MeepConsoleScreen.cards();
    }

    private static final double CARD_W = 264;

    /** Makro-Karte: unter Timern und Skripten rechts gestapelt. */
    private static double[] cardRect(int k, double vw) {
        int idx = tm().timers().size() + jobs().size() + k;
        return new double[]{vw - 20 - CARD_W, 20 + ShotToast.reserved() + idx * (H + GAP), CARD_W, H};
    }

    /** Kalender-Karten: unter Timern, Skripten und Makro-Karten */
    private static double reminderTop() {
        int idx = tm().timers().size() + jobs().size() + cards().size();
        return 20 + ShotToast.reserved() + idx * (H + GAP);
    }

    /** Knöpfe einer Makro-Karte, von links nach rechts. */
    private static String[] cardButtons(de.lordmeep.meep.console.ConsoleEngine.MacroCard c) {
        return switch (c.state) {
            case READY -> new String[]{"play", "trash", "close"};
            case RUNNING -> new String[]{"stop"};
            default -> new String[]{"refresh", "trash", "close"};
        };
    }

    private static double cardButtonX(double[] r, int i, int n) {
        return r[0] + r[2] - 12 - (n - i) * 28 + 4;
    }

    /** Karte eines Skripts: unter den Timern rechts gestapelt (nicht verschiebbar). */
    private static double[] jobRect(int k, double vw) {
        int idx = tm().timers().size() + k;
        double w = 232;
        return new double[]{vw - 20 - w, 20 + ShotToast.reserved() + idx * (H + GAP), w, H};
    }

    public static void render(GuiGraphicsExtractor g, Screen screen, int mouseX, int mouseY) {
        List<TimerManager.Timer> timers = tm().timers();
        if (timers.isEmpty() && jobs().isEmpty() && cards().isEmpty() && ReminderCards.visible().isEmpty()) {
            if (dragging != null) dragging = null;
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        interactive = screen != null;
        int guiW = g.guiWidth(), guiH = g.guiHeight();
        double vw = CANVAS.virtualWidth(mc);
        double mvx = interactive ? mouseX * (vw / guiW) : -1, mvy = interactive ? mouseY * (720.0 / guiH) : -1;
        Frame.Hit hov = interactive ? CANVAS.frame.hitAt(mvx, mvy) : null;
        StringBuilder key = new StringBuilder(interactive ? "i" : "h").append(hov == null ? "" : hov.id()).append('|').append(Theme.accentIndex);
        for (TimerManager.Timer t : timers)
            key.append(t.label).append(t.done() ? "!" : TimerManager.clock(t.remaining())).append(t.paused()).append((int) t.x).append((int) t.y).append((int) t.w).append(';');
        // abgelaufene Timer pulsieren
        boolean anyDone = timers.stream().anyMatch(TimerManager.Timer::done);
        if (anyDone) key.append(System.currentTimeMillis() / 80);
        key.append(ShotToast.reserved());
        key.append('r').append(ReminderCards.key(interactive));
        if (ReminderCards.animating()) key.append(System.currentTimeMillis() / 33);
        for (var j : jobs()) key.append('j').append(j.id).append(j.waitingForScreen).append((System.currentTimeMillis() - j.started) / 1000);
        long nowMs = System.currentTimeMillis();
        for (var c : cards()) {
            key.append('m').append(c.id).append(c.state).append(nowMs < c.confirmDeleteUntil);
            if (c.state == de.lordmeep.meep.console.ConsoleEngine.MacroCard.State.RUNNING)
                key.append((nowMs - c.started) / 1000).append(c.job != null && c.job.waitingForScreen);
        }
        CANVAS.render(mc, g, guiW, guiH, mvx, mvy, u -> draw(u, timers, hov == null ? null : hov.id()), key.toString(), 0xffffffff);
    }

    private static void draw(Ui u, List<TimerManager.Timer> timers, String hover) {
        Theme.Accent a = Theme.accent();
        List<de.lordmeep.meep.console.ConsoleEngine.Job> js = jobs();
        for (int k = 0; k < js.size(); k++) {
            var j = js.get(k);
            double[] r = jobRect(k, u.f.vw);
            double x = r[0], y = r[1], w = r[2];
            u.shadow(x, y + 4, w, H, 14, 0.3f, 0x000000);
            u.rr(x, y, w, H, 14, c(0x0c1017, 0.84f));
            u.strokeRr(x, y, w, H, 14, c(0xfbbf24, 0.35f));
            de.lordmeep.meep.ui.Icons.play(u.g, x + 15, y + 12, 12, c(0xfbbf24));
            Font lf = Fonts.mono(true, 12);
            String elapsed = TimerManager.clock(System.currentTimeMillis() - j.started);
            Font cf = Fonts.mono(false, 12);
            double cw = u.width(elapsed, cf);
            double right = x + w - 14 - (interactive ? 30 : 0);
            u.text(u.fit(j.name, lf, right - cw - 10 - (x + 37)), x + 37, y + 10, lf, c(TEXT_BRIGHT));
            u.textRight(elapsed, right, y + 11, cf, c(MUTED));
            String sub = j.waitingForScreen ? "Waiting – close the menu to start" : j.trigger ? "Watching" : "Script running";
            u.text(u.fit(sub + (interactive ? "" : " · Ctrl+C in the console stops"), Fonts.inter(Fonts.REGULAR, 11), w - 50),
                    x + 37, y + 33, Fonts.inter(Fonts.REGULAR, 11), c(SOFT));
            if (interactive) iconButton(u, "job:stop:" + j.id, x + w - 14 - 24, y + 7, "stop");
        }
        List<de.lordmeep.meep.console.ConsoleEngine.MacroCard> cs = cards();
        for (int k = 0; k < cs.size(); k++) macroCard(u, cs.get(k), cardRect(k, u.f.vw), a);
        ReminderCards.draw(u, reminderTop(), interactive);
        for (int i = 0; i < timers.size(); i++) {
            TimerManager.Timer t = timers.get(i);
            double[] r = rect(t, i, u.f.vw);
            double x = r[0], y = r[1], w = r[2];
            String id = "timer:" + i;
            boolean hov = interactive && hover != null && (hover.equals(id) || hover.endsWith(":" + i));
            if (t.done()) {
                float pulse = 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() / 300.0);
                u.shadow(x, y + 2, w, H, 14, 0.35f + 0.25f * pulse, a.c1());
                u.rr(x, y, w, H, 14, Ui.lg(x, y, x + w, y + H, Ui.alpha(a.c1(), 0.30f), Ui.alpha(a.c2(), 0.28f)));
                u.rr(x, y, w, H, 14, c(0x0c1017, 0.55f));
                u.strokeRr(x, y, w, H, 14, c(lighten(a.c1()), 0.5f + 0.3f * pulse));
                u.drawIcon("check", x + 14, y + 12, 15, c(lighten(a.c1())), 2.4f);
                Font lf = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
                u.text(u.fit(t.label, lf, w - 110), x + 37, y + 11, lf, c(TEXT_BRIGHT));
                u.textRight("Done!", x + w - 14, y + 11, Fonts.inter(Fonts.BOLD, 12.5f), c(lighten(a.c1())));
                u.text(interactive ? "Click to dismiss" : "Open a menu to dismiss", x + 14, y + 34, Fonts.inter(Fonts.REGULAR, 11), c(SOFT));
                if (interactive) u.hit(id, x, y, w, H, 14);
                continue;
            }
            u.shadow(x, y + 4, w, H, 14, 0.3f, 0x000000);
            u.rr(x, y, w, H, 14, c(0x0c1017, 0.84f));
            u.strokeRr(x, y, w, H, 14, hov ? c(lighten(a.c1()), 0.45f) : c(0xffffff, 0.09f));
            u.drawIcon("clock", x + 14, y + 12, 15, c(t.paused() ? WARN : lighten(a.c1())), 2f);
            Font cf = Fonts.mono(true, 18);
            String clock = TimerManager.clock(t.remaining());
            double cw = u.width(clock, cf);
            Font lf = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
            double btns = hov ? 2 * 26 + 6 : 0;
            u.text(u.fit(t.label, lf, w - 50 - cw - 12 - btns), x + 37, y + 11, lf, c(SOFT));
            u.textRight(clock, x + w - 14, y + 8, cf, c(t.paused() ? WARN : TEXT_BRIGHT));
            double bw = w - 28;
            u.rr(x + 14, y + 40, bw, 5, 2.5, c(0xffffff, 0.08f));
            double pw = bw * t.progress();
            if (pw > 1) u.rr(x + 14, y + 40, pw, 5, 2.5, t.paused() ? c(WARN) : Ui.lg(x, 0, x + bw, 0, a.c1(), a.c2()));
            if (!interactive) continue;
            u.hit(id, x, y, w, H, 14);
            if (hov) {
                // Knöpfe in der Karte (links neben der Uhr) + Breiten-Griff am rechten Rand
                double bx = x + w - 14 - cw - 10 - 26;
                iconButton(u, "timer:stop:" + i, bx, y + 7, "stop");
                iconButton(u, "timer:pause:" + i, bx - 28, y + 7, t.paused() ? "play" : "pause");
                u.rr(x + w - 5, y + H / 2 - 9, 4, 18, 2, c(lighten(a.c1()), 0.7f));
                u.hit("timer:resize:" + i, x + w - 9, y + 14, 12, H - 28, 4);
            }
        }
    }

    /** Makro-Karte: bereit (▶), läuft, fertig / gestoppt / Fehler – mit Knöpfen, solange ein Menü offen ist. */
    private static void macroCard(Ui u, de.lordmeep.meep.console.ConsoleEngine.MacroCard mc, double[] r, Theme.Accent a) {
        double x = r[0], y = r[1], w = r[2];
        var st = mc.state;
        long now = System.currentTimeMillis();
        boolean ready = st == de.lordmeep.meep.console.ConsoleEngine.MacroCard.State.READY;
        boolean running = st == de.lordmeep.meep.console.ConsoleEngine.MacroCard.State.RUNNING;
        boolean failed = st == de.lordmeep.meep.console.ConsoleEngine.MacroCard.State.FAILED;
        boolean done = st == de.lordmeep.meep.console.ConsoleEngine.MacroCard.State.DONE;
        int accent = lighten(a.c1());
        int tint = failed ? 0xff7b72 : running ? 0xfbbf24 : accent;
        u.shadow(x, y + 4, w, H, 14, 0.3f, 0x000000);
        u.rr(x, y, w, H, 14, c(0x0c1017, 0.86f));
        if (ready) u.rr(x, y, w, H, 14, Ui.lg(x, y, x + w, y + H, Ui.alpha(a.c1(), 0.14f), Ui.alpha(a.c2(), 0.10f)));
        u.strokeRr(x, y, w, H, 14, c(tint, ready || running ? 0.45f : 0.28f));
        // Symbol links
        double ix = x + 14, iy = y + 12;
        if (running) de.lordmeep.meep.ui.Icons.play(u.g, ix, iy, 15, c(tint));
        else if (failed) u.drawIcon("alert", ix, iy, 15, c(tint), 2.2f);
        else if (done) u.drawIcon("check", ix, iy, 15, c(tint), 2.4f);
        else if (ready) u.drawIcon("code", ix, iy, 15, c(tint), 2.2f);
        else u.rr(ix + 2, iy + 2, 11, 11, 2.5, c(MUTED));
        String[] btns = interactive ? cardButtons(mc) : new String[0];
        double textRight = x + w - 14 - btns.length * 28;
        Font lf = Fonts.mono(true, 12.5f);
        u.text(u.fit(mc.name, lf, textRight - (x + 37)), x + 37, y + 10, lf, c(TEXT_BRIGHT));
        String sub;
        int subCol = SOFT;
        if (now < mc.confirmDeleteUntil) {
            sub = "Click the bin again to delete it";
            subCol = 0xff7b72;
        } else sub = switch (st) {
            case READY -> interactive ? "Ready · press ▶ to start" : "Ready · open a menu to start it";
            case RUNNING -> mc.job != null && mc.job.waitingForScreen ? "Waiting – close the menu to start"
                    : "Running · " + TimerManager.clock(now - mc.started);
            case DONE -> "Done · took " + TimerManager.clock(Math.max(0, mc.ended - mc.started));
            case STOPPED -> "Stopped";
            case FAILED -> mc.error == null ? "Failed" : mc.error;
        };
        if (failed && now >= mc.confirmDeleteUntil) subCol = 0xfca5a5;
        Font sf = Fonts.inter(Fonts.REGULAR, 11);
        u.text(u.fit(sub, sf, textRight - (x + 37)), x + 37, y + 33, sf, c(subCol));
        for (int i = 0; i < btns.length; i++)
            iconButton(u, "mc:" + btns[i] + ":" + mc.id, cardButtonX(r, i, btns.length), y + 17, btns[i]);
    }

    /** Quadratischer Mini-Knopf (24×24) in der Karte. */
    private static void iconButton(Ui u, String id, double x, double y, String icon) {
        float p = u.hp(id);
        u.rr(x, y, 24, 24, 7, c(0xffffff, 0.06f + 0.10f * p));
        u.strokeRr(x, y, 24, 24, 7, c(0xffffff, 0.10f + 0.15f * p));
        int col = p > 0 ? TEXT_BRIGHT : SOFT;
        switch (icon) {
            case "play" -> de.lordmeep.meep.ui.Icons.play(u.g, x + 7.5, y + 6.5, 11, c(col));
            case "pause" -> {
                u.rr(x + 8, y + 7, 3, 10, 1, c(col));
                u.rr(x + 13, y + 7, 3, 10, 1, c(col));
            }
            case "stop" -> u.rr(x + 7.5, y + 7.5, 9, 9, 2, c(p > 0 ? 0xff7b72 : col));
            case "trash" -> u.drawIcon("trash", x + 5.5, y + 5.5, 13, c(p > 0 ? 0xff7b72 : col), 2f);
            default -> u.drawIcon(icon, x + 6, y + 6, 12, c(col), 2.2f);
        }
        u.hit(id, x, y, 24, 24, 7);
    }

    /** Kleiner Knopf, rechtsbündig bis right. Liefert die Breite. */
    private static double mini(Ui u, String id, double right, double y, String label, String icon) {
        Font f = Fonts.inter(Fonts.MEDIUM, 10.5f);
        float p = u.hp(id);
        double w = 26 + u.width(label, f);
        double x = right - w;
        u.rr(x, y, w, 22, 7, c(0x121822, 0.96f));
        u.strokeRr(x, y, w, 22, 7, c(0xffffff, 0.12f + 0.15f * p));
        if (icon.equals("play")) de.lordmeep.meep.ui.Icons.play(u.g, x + 7, y + 6, 10, c(SOFT));
        else if (icon.equals("pause")) {
            u.rr(x + 8, y + 6, 3, 10, 1, c(SOFT));
            u.rr(x + 13, y + 6, 3, 10, 1, c(SOFT));
        } else u.drawIcon(icon, x + 6, y + 5, 12, c(SOFT), 2f);
        u.text(label, x + 21, y + 4, f, c(p > 0 ? TEXT_BRIGHT : SOFT));
        u.hit(id, x, y, w, 22, 7);
        return w;
    }

    // ------------------------------------------------------------------ Maus (nur mit offenem Screen)

    private static double vx(Screen s, double x) {
        return x * (CANVAS.virtualWidth(Minecraft.getInstance()) / s.width);
    }

    private static double vy(Screen s, double y) {
        return y * (720.0 / s.height);
    }

    /** true = Klick gehörte einem Timer (nicht an den Screen weitergeben). */
    public static boolean click(Screen s, MouseButtonEvent e) {
        if ((tm().timers().isEmpty() && jobs().isEmpty() && cards().isEmpty() && ReminderCards.visible().isEmpty())
                || e.button() != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) return false;
        double x = vx(s, e.x()), y = vy(s, e.y());
        String rc = ReminderCards.hitTest(CANVAS.virtualWidth(Minecraft.getInstance()), reminderTop(), x, y);
        if (rc != null) {
            ReminderCards.click(rc);
            return true;
        }
        String id = hitTest(CANVAS.virtualWidth(Minecraft.getInstance()), x, y);
        if (id == null) return false;
        if (id.startsWith("mc:")) {
            cardClick(id);
            return true;
        }
        if (id.startsWith("job:")) {
            if (id.startsWith("job:stop:")) {
                int jid = Integer.parseInt(id.substring(9));
                for (var j : MeepConsoleScreen.jobs()) if (j.id == jid) {
                    j.stop = true;
                    if (j.thread() != null) j.thread().interrupt();
                }
            }
            return true;
        }
        String[] p = id.split(":");
        List<TimerManager.Timer> timers = tm().timers();
        int i = Integer.parseInt(p[p.length - 1]);
        if (i >= timers.size()) return true;
        TimerManager.Timer t = timers.get(i);
        Minecraft mc = Minecraft.getInstance();
        if (p.length == 2) {
            if (t.done()) {
                tm().remove(t);
                return true;
            }
            dragging = t;
            dragMode = 1;
        } else if (p[1].equals("resize")) {
            dragging = t;
            dragMode = 2;
        } else if (p[1].equals("stop")) {
            tm().remove(t);
            return true;
        } else if (p[1].equals("pause")) {
            tm().togglePause(t);
            return true;
        }
        double[] r = rect(t, i, CANVAS.virtualWidth(mc));
        dragVX = x;
        dragVY = y;
        startX = r[0];
        startY = r[1];
        startW = r[2];
        return true;
    }

    private static void cardClick(String id) {
        String[] p = id.split(":");
        if (p.length < 3 || p[1].equals("none")) return;
        int cid = Integer.parseInt(p[2]);
        var eng = MeepConsoleScreen.engine();
        for (var c : cards()) {
            if (c.id != cid) continue;
            switch (p[1]) {
                case "play", "refresh" -> eng.playCard(c);
                case "stop" -> eng.stopCard(c);
                case "close" -> eng.closeCard(c);
                case "trash" -> {
                    if (System.currentTimeMillis() < c.confirmDeleteUntil) eng.deleteMacro(c.name);
                    else c.confirmDeleteUntil = System.currentTimeMillis() + 3000;
                }
                default -> {
                }
            }
            UiSounds.click();
            return;
        }
    }

    /** Was liegt unter (x, y)? Rechnet die Geometrie direkt nach (gleich wie beim Zeichnen), oberste Karte zuerst. */
    private static String hitTest(double vw, double x, double y) {
        List<de.lordmeep.meep.console.ConsoleEngine.MacroCard> cs = cards();
        for (int k = 0; k < cs.size(); k++) {
            double[] r = cardRect(k, vw);
            if (x < r[0] || x > r[0] + r[2] || y < r[1] || y > r[1] + r[3]) continue;
            String[] btns = cardButtons(cs.get(k));
            for (int i = 0; i < btns.length; i++) {
                double bx = cardButtonX(r, i, btns.length);
                if (x >= bx && x <= bx + 24 && y >= r[1] + 17 && y <= r[1] + 41) return "mc:" + btns[i] + ":" + cs.get(k).id;
            }
            return "mc:none:0";
        }
        List<de.lordmeep.meep.console.ConsoleEngine.Job> js = jobs();
        for (int k = 0; k < js.size(); k++) {
            double[] r = jobRect(k, vw);
            if (x >= r[0] + r[2] - 38 && x <= r[0] + r[2] - 14 && y >= r[1] + 7 && y <= r[1] + 31) return "job:stop:" + js.get(k).id;
            if (x >= r[0] && x <= r[0] + r[2] && y >= r[1] && y <= r[1] + r[3]) return "job:none:0";
        }
        List<TimerManager.Timer> timers = tm().timers();
        Ui m = Ui.measurer();
        for (int i = timers.size() - 1; i >= 0; i--) {
            TimerManager.Timer t = timers.get(i);
            double[] r = rect(t, i, vw);
            if (x < r[0] || x > r[0] + r[2] || y < r[1] || y > r[1] + r[3]) continue;
            if (!t.done()) {
                double cw = m.width(TimerManager.clock(t.remaining()), Fonts.mono(true, 18));
                double bx = r[0] + r[2] - 14 - cw - 10 - 26;
                if (y >= r[1] + 7 && y <= r[1] + 31) {
                    if (x >= bx && x <= bx + 24) return "timer:stop:" + i;
                    if (x >= bx - 28 && x <= bx - 4) return "timer:pause:" + i;
                }
                if (x >= r[0] + r[2] - 12) return "timer:resize:" + i;
            }
            return "timer:" + i;
        }
        return null;
    }

    public static boolean drag(Screen s, MouseButtonEvent e) {
        if (dragging == null) return false;
        double x = vx(s, e.x()), y = vy(s, e.y());
        if (dragMode == 1) {
            dragging.x = startX + x - dragVX;
            dragging.y = startY + y - dragVY;
        } else {
            dragging.w = Math.max(MIN_W, Math.min(MAX_W, startW + x - dragVX));
            if (Double.isNaN(dragging.x)) {
                dragging.x = startX;
                dragging.y = startY;
            }
        }
        return true;
    }

    public static boolean release() {
        if (dragging == null) return false;
        dragging = null;
        tm().changed();
        return true;
    }
}
