package de.lordmeep.meep.screen;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.mojang.blaze3d.Blaze3D;

import de.lordmeep.meep.data.MeepConfig;
import de.lordmeep.meep.data.MeepData;
import de.lordmeep.meep.ui.Frame;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import de.lordmeep.meep.integration.BlockwrappedBridge;
import de.lordmeep.meep.ui.Fmt;
import de.lordmeep.meep.ui.TitleView;
import de.lordmeep.meep.ui.Ui;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/** Meep-Hauptmenü (ersetzt den Titelbildschirm). */
public final class MeepTitleScreen extends MeepScreen {

    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("EEE, MMM d · ", Locale.US);

    private final long lastTicks; // Blockwrapped-Zeit am zuletzt gespielten Ort (einmal beim Öffnen gelesen)
    private final boolean wrapped = BlockwrappedBridge.installed();

    private static final OverlayCanvas SPLASH_LOGO = new OverlayCanvas("splash_logo");
    private static final OverlayCanvas SPLASH_PROMPT = new OverlayCanvas("splash_prompt");
    private net.minecraft.client.gui.components.LogoRenderer mcLogo;

    public MeepTitleScreen() {
        super("MeepOS");
        MeepSplash.maybeBegin();
        MeepData.LastPlayed lp = MeepData.last();
        this.lastTicks = lp == null ? -1 : BlockwrappedBridge.ticksAt(net.minecraft.client.Minecraft.getInstance(), lp.server(), lp.server() ? lp.address() : lp.name());
    }

    private PlayerFigure figure;
    private boolean editingName;
    private String nameBuffer = "";
    private long inboxCheck;
    private long editStart;

    @Override
    protected void init() {
        super.init();
        lastActivity = System.currentTimeMillis(); // zurück im Menü: nicht sofort in den Ruhemodus
        lastAnim = 0;
        double from = takeSidebarFrom();
        if (!Double.isNaN(from)) {
            // Leiste des vorherigen Screens weich übernehmen: mit genau dieser Breite starten
            float p = (float) Math.max(0, Math.min(1, (from - TitleView.SIDE_RAIL) / (TitleView.SIDE_FULL - TitleView.SIDE_RAIL)));
            float lo = 0f, hi = 1f;
            for (int i = 0; i < 20; i++) {
                float mid = (lo + hi) / 2;
                if (smooth(mid) < p) lo = mid;
                else hi = mid;
            }
            sideLin = (lo + hi) / 2;
            sideP = p;
            // War die Leiste offen (z. B. „Home“ in Singleplayer geklickt), offen bleiben – sonst klappt sie kurz ein
            // und wegen der Maus darauf gleich wieder auf
            sideOpen = !MeepConfig.compactSidebar || p > 0.5f;
            hoverStart = sideOpen ? System.currentTimeMillis() - 1000 : -1;
            leaveStart = -1;
        }
        try { // aktuelle Mausposition statt der vom letzten Besuch
            mouseVX = minecraft.mouseHandler.xpos() * frame.vw / Math.max(1, minecraft.getWindow().getScreenWidth());
            mouseVY = minecraft.mouseHandler.ypos() * frame.vh / Math.max(1, minecraft.getWindow().getScreenHeight());
        } catch (Throwable ignored) {
        }
        // Inbox: einmal nachsehen, ob das Team geantwortet hat (nur wenn schon mal etwas gesendet wurde)
        de.lordmeep.meep.data.Inbox.fetch(false, n -> MeepToast.show("mail",
                n == 1 ? "The MeepOS team replied" : n + " new replies from the MeepOS team", "Open the letter in the top right to read it."), null);
        if (figure == null) {
            try {
                figure = new PlayerFigure(minecraft);
            } catch (Throwable t) {
                System.err.println("[Meep] Spielerfigur nicht verfügbar: " + t);
            }
        }
    }

    private void openWardrobe() {
        if (playerVisible()) PlayerFigure.flyFrom(TitleView.playerBox(frame.vw, frame.vh), "wardrobe");
        minecraft.gui.setScreen(new MeepWardrobeScreen(this));
    }

    public boolean showsFigure() {
        return playerVisible();
    }

    private boolean playerVisible() {
        return MeepConfig.showPlayer && !MeepConfig.lightweight && figure != null && frame.vw >= 1100;
    }

    private String displayName() {
        String n = MeepConfig.displayName == null ? "" : MeepConfig.displayName.trim();
        return n.isEmpty() ? minecraft.getUser().getName() : n;
    }

    private boolean caretOn() {
        return ((System.currentTimeMillis() - editStart) / 530) % 2 == 0;
    }

    @Override
    protected String redrawKey() {
        String key = LocalDateTime.now().format(CLOCK) + de.lordmeep.meep.ui.Fmt.time(LocalDateTime.now()) + "|" + vibeMenuOpen() + MeepConfig.vibeVolume + MeepConfig.vibe + "|" + accountsOpen + addConfirm + (System.currentTimeMillis() - codeCopiedAt < 2200) + flowKey()
                + minecraft.getUser().getName() + "|" + Math.round(sideP * 300) + "|" + Math.round(calmP * 300) + "|" + Math.round(cardsP * 300) + "|" + cal.key()
                + "|" + de.lordmeep.meep.data.Inbox.enabled() + de.lordmeep.meep.data.Inbox.unread();
        return editingName ? key + "|" + nameBuffer + "|" + caretOn() : key;
    }

    // ---------- Vibe-Lautstärke oben rechts ----------

    // ---------- Kalender unter der Uhr

    private final de.lordmeep.meep.ui.CalendarView.State cal = new de.lordmeep.meep.ui.CalendarView.State();
    /** Uhrzeit-Rad, das gerade gezogen wird ('h'/'m', 0 = keins) */
    private char calDrag;
    private double calDragAcc;

    {
        fields.put("cal:f:title", cal.title);
    }

    private void openCalendar(boolean open) {
        cal.open = open;
        cal.month = java.time.YearMonth.now();
        cal.today = java.time.LocalDate.now();
        cal.day = null;
        cal.form = false;
        if (!open) focus(null);
        markDirty();
    }

    @Override
    protected java.util.Collection<de.lordmeep.meep.ui.TextField> visibleFields() {
        return cal.open && cal.form ? java.util.List.of(cal.title) : java.util.List.of();
    }

    private static final OverlayCanvas CAL_LAYER = new OverlayCanvas("calendar");
    private static final OverlayCanvas WHEEL_LAYER = new OverlayCanvas("calendar_wheel");

    private long vibeMenuUntil;
    private boolean draggingVibe;

    private boolean vibeMenuOpen() {
        if (MeepConfig.vibe.equals("none")) return false;
        String h = frame.hover;
        long now = System.currentTimeMillis();
        if (h != null && (h.startsWith("vibe:") || h.startsWith("passive:vibe:"))) vibeMenuUntil = now + 350;
        return draggingVibe || now < vibeMenuUntil;
    }

    private void setVibeVolumeAt(double vy) {
        double top = TitleView.VIBE_SLIDER[1], th = TitleView.VIBE_SLIDER[2];
        if (th <= 0) return;
        int v = (int) Math.round(Math.max(0, Math.min(1, 1 - (vy - top) / th)) * 100);
        MeepConfig.vibeVolume = v;
        MeepConfig.vibeMutedFrom = 0;
        markDirty();
    }

    private void toggleVibeMute() {
        if (MeepConfig.vibeVolume > 0) {
            MeepConfig.vibeMutedFrom = MeepConfig.vibeVolume; // merken
            MeepConfig.vibeVolume = 0;
        } else {
            MeepConfig.vibeVolume = MeepConfig.vibeMutedFrom > 0 ? MeepConfig.vibeMutedFrom : 70;
            MeepConfig.vibeMutedFrom = 0;
        }
        MeepConfig.save();
    }

    private boolean figDrag, figMoved;
    /** Wie weit die Maus seit dem Klick auf die Figur gewandert ist (GUI-Pixel). Kleines Zittern zählt noch als Klick. */
    private double figTravel;

    @Override
    protected void onClick(Frame.Hit hit, double vx, double vy, boolean doubleClick) {
        if (hit != null && hit.id().equals("figure") && figure != null) {
            figDrag = true;
            figMoved = false;
            figTravel = 0;
            return;
        }
        if (hit != null && (hit.id().equals("cal:wh:h") || hit.id().equals("cal:wh:m"))) {
            // Uhrzeit-Rad greifen: Ziehen dreht es
            focus(null);
            calDrag = hit.id().charAt(7);
            calDragAcc = 0;
            cal.dragCol = calDrag;
            cal.dragFrac = 0;
            return;
        }
        if (hit != null && hit.id().equals("vibe:slider")) {
            draggingVibe = true;
            setVibeVolumeAt(vy);
            return;
        }
        super.onClick(hit, vx, vy, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (figDrag && figure != null) {
            double[] b = TitleView.playerBox(frame.vw, frame.vh);
            figure.drag(dx, b[3] * height / frame.vh);
            figTravel += Math.abs(dx) + Math.abs(dy);
            if (figTravel > 6) figMoved = true;
            return true;
        }
        if (draggingVibe) {
            setVibeVolumeAt(event.y() * (frame.vh / height));
            return true;
        }
        if (calDrag != 0) {
            // Rad folgt der Maus direkt; jede halbe Zeile rastet die nächste Zahl in die Mitte
            calDragAcc -= dy * (frame.vh / Math.max(1, height));
            double row = de.lordmeep.meep.ui.CalendarView.ROW;
            while (calDragAcc >= row / 2) {
                de.lordmeep.meep.ui.CalendarView.step(cal, calDrag, 1, false);
                calDragAcc -= row;
            }
            while (calDragAcc <= -row / 2) {
                de.lordmeep.meep.ui.CalendarView.step(cal, calDrag, -1, false);
                calDragAcc += row;
            }
            cal.dragFrac = (float) (-calDragAcc / row);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (calDrag != 0) {
            // loslassen: vom aktuellen Versatz weich einrasten
            if (calDrag == 'h') cal.hourOff += cal.dragFrac;
            else cal.minOff += cal.dragFrac;
            cal.dragFrac = 0;
            cal.dragCol = 0;
            calDrag = 0;
            return true;
        }
        if (figDrag) {
            figDrag = false;
            if (figure != null) figure.release();
            if (!figMoved) openWardrobe();
            return true;
        }
        if (draggingVibe) {
            draggingVibe = false;
            vibeMenuUntil = System.currentTimeMillis() + 600;
            MeepConfig.save();
            return true;
        }
        return super.mouseReleased(event);
    }

    // ---------- Konten ----------

    private boolean accountsOpen;
    private boolean addConfirm; // Hinweis vor dem Code: Browser meldet evtl. automatisch das aktuelle Konto an
    private long codeCopiedAt;  // Rückmeldung „Copied“
    private long flowDoneAt;

    private String flowKey() {
        de.lordmeep.meep.data.Accounts.Flow f = de.lordmeep.meep.data.Accounts.flow();
        if (f == null) return "";
        if (f.finished && f.error == null && f.done != null) {
            if (flowDoneAt == 0) {
                flowDoneAt = System.currentTimeMillis();
                figure = null; // neuer Skin
                init();
            } else if (System.currentTimeMillis() - flowDoneAt > 1400) {
                de.lordmeep.meep.data.Accounts.clearFlow();
                accountsOpen = false;
                flowDoneAt = 0;
            }
        }
        return f.code + "|" + f.status + "|" + f.error + "|" + f.finished;
    }

    private void accountAction(String id) {
        var acc = de.lordmeep.meep.data.Accounts.class;
        String rest = id.substring(4);
        switch (rest) {
            case "backdrop", "close" -> {
                addConfirm = false;
                de.lordmeep.meep.data.Accounts.Flow f = de.lordmeep.meep.data.Accounts.flow();
                if (f == null || f.finished) de.lordmeep.meep.data.Accounts.clearFlow();
                else if (f.code != null) de.lordmeep.meep.data.Accounts.clearFlow(); // Anmeldung abbrechen
                accountsOpen = false;
            }
            case "panel" -> {
            }
            case "add" -> addConfirm = true;
            case "continue" -> {
                addConfirm = false;
                de.lordmeep.meep.data.Accounts.addAccount();
            }
            case "private" -> {
                de.lordmeep.meep.data.Accounts.Flow f = de.lordmeep.meep.data.Accounts.flow();
                if (f != null && f.code != null) {
                    minecraft.keyboardHandler.setClipboard(f.code);
                    codeCopiedAt = System.currentTimeMillis();
                    if (!de.lordmeep.meep.data.Accounts.openPrivate("https://www.microsoft.com/link?otc=" + f.code))
                        com.mojang.blaze3d.Blaze3D.openUri(java.net.URI.create(f.uri == null ? "https://www.microsoft.com/link" : f.uri));
                }
            }
            case "open", "copy" -> {
                de.lordmeep.meep.data.Accounts.Flow f = de.lordmeep.meep.data.Accounts.flow();
                if (f != null && f.code != null) {
                    minecraft.keyboardHandler.setClipboard(f.code);
                    codeCopiedAt = System.currentTimeMillis();
                    if (rest.equals("open")) com.mojang.blaze3d.Blaze3D.openUri(java.net.URI.create(f.uri == null ? "https://www.microsoft.com/link" : f.uri));
                }
            }
            case "cancel", "back" -> {
                addConfirm = false;
                de.lordmeep.meep.data.Accounts.clearFlow();
            }
            default -> {
                if (rest.startsWith("use:")) {
                    String key = rest.substring(4);
                    if (key.equals("launcher")) {
                        if (!minecraft.getUser().getProfileId().equals(de.lordmeep.meep.data.Accounts.launcher().getProfileId()))
                            de.lordmeep.meep.data.Accounts.switchToLauncher();
                    } else if (!minecraft.getUser().getProfileId().toString().equals(key)) {
                        for (var e : de.lordmeep.meep.data.Accounts.saved()) if (e.uuid.equals(key)) de.lordmeep.meep.data.Accounts.switchTo(e);
                    }
                } else if (rest.startsWith("remove:")) {
                    de.lordmeep.meep.data.Accounts.remove(rest.substring(7));
                }
            }
        }
        markDirty();
    }

    private void fillAccounts(TitleView.Model m) {
        var me = minecraft.getUser();
        var launcher = de.lordmeep.meep.data.Accounts.launcher();
        boolean switched = !me.getProfileId().equals(launcher.getProfileId());
        m.accountSub = switched ? "Microsoft account · switched" : "Microsoft account";
        m.accountsOpen = accountsOpen;
        m.flowCopied = System.currentTimeMillis() - codeCopiedAt < 2200;
        m.flowConfirm = accountsOpen && addConfirm && de.lordmeep.meep.data.Accounts.flow() == null;
        if (!accountsOpen) return;
        m.accounts.add(new String[]{"launcher", launcher.getName(), "From the launcher", switched ? "" : "1", ""});
        for (var e : de.lordmeep.meep.data.Accounts.saved()) {
            if (e.uuid.equals(launcher.getProfileId().toString())) continue;
            boolean active = e.uuid.equals(me.getProfileId().toString());
            m.accounts.add(new String[]{e.uuid, e.name, "Saved · signed in with Microsoft", active ? "1" : "", "1"});
        }
        de.lordmeep.meep.data.Accounts.Flow f = de.lordmeep.meep.data.Accounts.flow();
        if (f != null) {
            m.flowCode = f.code;
            m.flowUri = f.uri;
            m.flowStatus = f.status;
            m.flowError = f.error;
            m.flowDone = f.finished && f.error == null;
            m.flowBusy = !f.finished;
        }
    }

    // ---------- Kompakte Seitenleiste & Ruhemodus

    /** Linearer Fortschritt (0..1); angezeigt wird die geglättete Kurve davon. */
    private float sideLin = MeepConfig.compactSidebar ? 0f : 1f, calmLin = 1f;
    private float sideP = sideLin, calmP = 1f;
    private boolean sideOpen = !MeepConfig.compactSidebar, layoutMoving;
    private long hoverStart = -1, leaveStart = -1, lastActivity = System.currentTimeMillis(), lastAnim;
    private double mouseVX = -1, mouseVY = -1;
    /** Karten unten: eingeklappt als Streifen, klappen beim Darüberfahren auf. */
    private float cardsLin = MeepConfig.compactCards ? 0f : 1f, cardsP = cardsLin;
    private boolean cardsOpen = !MeepConfig.compactCards;
    private long cHoverStart = -1, cLeaveStart = -1;
    private static final long CALM_AFTER_MS = 5000;
    private static final float SIDE_SECS = 0.32f, CALM_OUT_SECS = 1.4f, CALM_IN_SECS = 0.25f;

    /** Läuft jedes Bild (vor dem Zeichnen): Ziele bestimmen und zeitbasiert annähern. */
    private void tickLayout(long now) {
        float dt = lastAnim == 0 ? 0f : Math.min(0.05f, (now - lastAnim) / 1000f);
        lastAnim = now;
        boolean moving = false;
        // Konsole offen (oder angedockt): kein Ruhemodus, die Oberfläche bleibt sichtbar
        if (minecraft.gui.screen() instanceof MeepConsoleScreen || MeepConsoleScreen.docked()) lastActivity = now;
        boolean idle = MeepConfig.calmMode && !accountsOpen && !cal.open && !editingName && !vibeMenuOpen() && MeepSplash.menuAlpha() >= 1f
                && now - lastActivity >= CALM_AFTER_MS;
        // Seitenleiste
        if (!MeepConfig.compactSidebar) sideOpen = true;
        else {
            double edge = TitleView.SIDE_RAIL + (TitleView.SIDE_FULL - TitleView.SIDE_RAIL) * sideP;
            // im Ruhemodus zählt die Maus nicht mehr als „auf der Leiste“ (z. B. auf dem zweiten Bildschirm)
            boolean inside = !idle && ((mouseVX >= 0 && mouseVX < edge && !blocksHoverBelow(mouseVX, mouseVY)) || accountsOpen);
            if (inside) {
                leaveStart = -1;
                if (hoverStart < 0) hoverStart = now;
                if (!sideOpen && (accountsOpen || now - hoverStart >= 150)) sideOpen = true;
            } else {
                hoverStart = -1;
                if (leaveStart < 0) leaveStart = now;
                if (sideOpen && (idle || now - leaveStart >= 400)) sideOpen = false;
            }
        }
        // Karten unten
        if (!MeepConfig.compactCards) cardsOpen = true;
        else {
            double top = frame.vh - 36 - TitleView.cardsHeight(cardsP) - 10;
            // liegt der Kalender (oder ein Dialog) über den Karten, klappen sie nicht auf
            boolean inside = !idle && mouseVY >= top && mouseVX >= TitleView.contentX(sideP) - 10 && !blocksHoverBelow(mouseVX, mouseVY);
            if (inside) {
                cLeaveStart = -1;
                if (cHoverStart < 0) cHoverStart = now;
                if (!cardsOpen && now - cHoverStart >= 120) cardsOpen = true;
            } else {
                cHoverStart = -1;
                if (cLeaveStart < 0) cLeaveStart = now;
                if (cardsOpen && (idle || now - cLeaveStart >= 400)) cardsOpen = false;
            }
        }
        float cardsTarget = cardsOpen ? 1f : 0f;
        float sideTarget = sideOpen ? 1f : 0f, calmTarget = idle ? 0f : 1f;
        boolean reduced = de.lordmeep.meep.ui.Theme.reducedMotion;
        sideLin = reduced ? sideTarget : step(sideLin, sideTarget, dt / SIDE_SECS);
        calmLin = reduced ? calmTarget : step(calmLin, calmTarget, dt / (calmTarget < calmLin ? CALM_OUT_SECS : CALM_IN_SECS));
        cardsLin = reduced ? cardsTarget : step(cardsLin, cardsTarget, dt / SIDE_SECS);
        float ns = smooth(sideLin), nc = smooth(calmLin), nk = smooth(cardsLin);
        if (ns != sideP || nc != calmP || nk != cardsP) moving = true;
        cardsP = nk;
        sideP = ns;
        calmP = nc;
        Vibes.calmBoost = 1f - calmP; // Ruhemodus: Vibe etwas lauter
        layoutMoving = moving;
    }

    private static float step(float v, float target, float amount) {
        return v < target ? Math.min(target, v + amount) : Math.max(target, v - amount);
    }

    /** Weiche S-Kurve (langsam an, langsam aus). */
    private static float smooth(float t) {
        t = Math.max(0f, Math.min(1f, t));
        return t * t * (3 - 2 * t);
    }

    private void activity() {
        lastActivity = System.currentTimeMillis();
    }

    @Override
    public void mouseMoved(double x, double y) {
        super.mouseMoved(x, y);
        mouseVX = x * (frame.vw / Math.max(1, width));
        mouseVY = y * (frame.vh / Math.max(1, height));
        activity();
    }

    /** Mausrad über den Uhrzeit-Rädern: gesammelte Drehung, letzter Schritt */
    private double wheelAcc;
    private long wheelLast, wheelStepAt;
    private char wheelCol;

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        activity();
        if (cal.open && sy != 0 && frame.hover != null && frame.hover.startsWith("cal:wh:")) {
            // Mausrad über einem Uhrzeit-Rad: drehen (runter = weiter). Bruchteile (z. B. von Smooth-Scroll-Mods)
            // zusammenzählen, nur ganze Rasten drehen, und nicht schneller als ~20 Schritte pro Sekunde
            long now = System.currentTimeMillis();
            char col = frame.hover.charAt(7);
            if (now - wheelLast > 250 || Math.signum(sy) != Math.signum(wheelAcc) || col != wheelCol) wheelAcc = 0;
            wheelCol = col;
            wheelLast = now;
            wheelAcc += sy;
            if (Math.abs(wheelAcc) >= 0.99 && now - wheelStepAt >= 50) {
                de.lordmeep.meep.ui.CalendarView.step(cal, col, wheelAcc < 0 ? 1 : -1);
                wheelStepAt = now;
                wheelAcc -= Math.signum(wheelAcc); // was in der Zwischenzeit nachkommt, verfällt – kein Nachdrehen
            } else if (Math.abs(wheelAcc) >= 0.99) wheelAcc = Math.signum(wheelAcc) * 0.99;
            return true;
        }
        if (cal.open && sy != 0) {
            // Mausrad über dem Kalender: Monate blättern
            double vx = x * (frame.vw / Math.max(1, width)), vy = y * (frame.vh / Math.max(1, height));
            if (de.lordmeep.meep.ui.CalendarView.overMonth(cal, frame.vw, vx, vy)) {
                cal.month = sy > 0 ? cal.month.minusMonths(1) : cal.month.plusMonths(1);
                cal.version++;
                markDirty();
                return true;
            }
        }
        return super.mouseScrolled(x, y, sx, sy);
    }

    @Override
    protected boolean extraAnimating(long now) {
        return layoutMoving || accountsOpen && de.lordmeep.meep.data.Accounts.flow() != null || super.extraAnimating(now);
    }

    @Override
    protected double sidebarWidth() {
        return TitleView.SIDE_RAIL + (TitleView.SIDE_FULL - TitleView.SIDE_RAIL) * sideP;
    }

    @Override
    protected float overlayAlpha() {
        return MeepSplash.menuAlpha();
    }

    @Override
    protected void extractMenuBackground(GuiGraphicsExtractor g) {
        float a = MeepSplash.menuAlpha();
        if (a >= 1f) {
            super.extractMenuBackground(g);
        } else if (a > 0f) {
            int color = (Math.round(a * 255) << 24) | 0xffffff;
            g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, Screen.MENU_BACKGROUND, 0, 0, 0f, 0f, width, height, 32, 32, color);
        }
    }

    /** Startbildschirm: Minecraft-Logo, Meep-Logo in der Ecke, „Press any key to start“. */
    private void extractSplash(GuiGraphicsExtractor g) {
        float a = MeepSplash.splashAlpha();
        if (a <= 0f) {
            if (MeepSplash.phase() == MeepSplash.Phase.NONE) {
                SPLASH_LOGO.release(minecraft);
                SPLASH_PROMPT.release(minecraft);
            }
            return;
        }
        if (mcLogo == null) mcLogo = new net.minecraft.client.gui.components.LogoRenderer(false);
        int logoY = (int) (height * 0.36) - 22;
        mcLogo.extractRenderState(g, width, a, logoY);
        int ca = Math.round(a * 255);
        SPLASH_LOGO.render(minecraft, g, width, height, -1, -1, de.lordmeep.meep.ui.SplashView::logo, "logo", (ca << 24) | 0xffffff);
        double py = (logoY + 78) * (720.0 / Math.max(1, height));
        double t = (System.currentTimeMillis() % 100000L) / 1000.0;
        float pulse = (float) (0.5 + 0.5 * Math.sin(t * 2.4));
        int pa = Math.round(a * (0.45f + 0.55f * pulse) * 255);
        SPLASH_PROMPT.render(minecraft, g, width, height, -1, -1, u -> de.lordmeep.meep.ui.SplashView.prompt(u, py), "prompt" + Math.round(py),
                (pa << 24) | 0xffffff);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        tickLayout(System.currentTimeMillis()); // jedes Bild, damit die Animation gleichmäßig läuft
        // Inbox: bei offenen Tickets alle 2 Minuten still nachsehen (fetch begrenzt das selbst)
        if (System.currentTimeMillis() - inboxCheck > 5_000) {
            inboxCheck = System.currentTimeMillis();
            de.lordmeep.meep.data.Inbox.fetch(false, n -> MeepToast.show("mail",
                    n == 1 ? "The MeepOS team replied" : n + " new replies from the MeepOS team", "Open the letter in the top right to read it."), null);
        }
        super.extractRenderState(g, mouseX, mouseY, delta);
        extractSplash(g);
        if (MeepSplash.menuAlpha() < 0.85f) return;
        if (!playerVisible()) return;
        double[] b = PlayerFigure.flyBox("title", TitleView.playerBox(frame.vw, frame.vh));
        if (PlayerFigure.flying("title")) markDirty();
        double sx = width / frame.vw, sy = height / frame.vh;
        try {
            figure.render(g, (int) Math.round(b[0] * sx), (int) Math.round(b[1] * sy),
                    (int) Math.round((b[0] + b[2]) * sx), (int) Math.round((b[1] + b[3]) * sy),
                    blocksHoverBelow(mouseX * (frame.vw / width), mouseY * (frame.vh / height)) ? -10000 : mouseX, mouseY);
        } catch (Throwable t) {
            System.err.println("[Meep] Spielerfigur konnte nicht gezeichnet werden: " + t);
            figure = null;
        }
        // Kalender liegt über der Spielerfigur
        if (cal.open) {
            TitleView.Model cm = new TitleView.Model();
            cm.cal = cal;
            double mvx = mouseX * (frame.vw / width), mvy = mouseY * (frame.vh / height);
            boolean caret = focusedField != null && focusedField.caretVisible(System.currentTimeMillis());
            CAL_LAYER.render(minecraft, g, width, height, mvx, mvy, u -> TitleView.calendar(u, cm, true),
                    "c" + cal.key() + "|" + frame.hover + "|" + caret + focusedField + "|" + de.lordmeep.meep.ui.Theme.accentIndex + de.lordmeep.meep.ui.Palette.mode, 0xffffffff);
            if (cal.form && cal.wheelShown) {
                // Zahlen der Uhrzeit-Räder: eigene kleine Ebene, jedes Bild weich animiert
                de.lordmeep.meep.ui.CalendarView.tick(cal, System.currentTimeMillis());
                double px = minecraft.getWindow().getHeight() / 720.0;
                double[] wb = de.lordmeep.meep.ui.CalendarView.wheelBox(cal);
                WHEEL_LAYER.fixedBox = new java.awt.Rectangle((int) Math.floor(wb[0] * px) - 1, (int) Math.floor(wb[1] * px) - 1,
                        (int) Math.ceil(wb[2] * px) + 3, (int) Math.ceil(wb[3] * px) + 3);
                WHEEL_LAYER.render(minecraft, g, width, height, mvx, mvy, u -> de.lordmeep.meep.ui.CalendarView.wheelNumbers(u, cal),
                        "w" + cal.hour + ":" + cal.min + "|" + cal.allDay + "|" + Math.round(cal.hourOff * 1000) + "," + Math.round(cal.minOff * 1000) + ","
                                + Math.round(cal.dragFrac * 1000) + cal.dragCol + "|" + wb[0] + "," + wb[1] + de.lordmeep.meep.ui.Theme.accentIndex, 0xffffffff);
            }
        }
        // Lautstärke-Menü liegt über der Spielerfigur
        if (vibeMenuOpen()) {
            TitleView.Model vm = new TitleView.Model();
            vm.vibe = true;
            vm.vibeVolume = MeepConfig.vibeVolume;
            vm.vibeMenu = true;
            double mvx = mouseX * (frame.vw / width), mvy = mouseY * (frame.vh / height);
            VIBE_LAYER.render(minecraft, g, width, height, mvx, mvy, u -> TitleView.vibeOverlay(u, vm),
                    "v" + vm.vibeVolume + "|" + frame.hover + "|" + de.lordmeep.meep.ui.Theme.accentIndex + de.lordmeep.meep.ui.Palette.mode, 0xffffffff);
        }
    }

    private static final OverlayCanvas VIBE_LAYER = new OverlayCanvas("vibe_menu");

    // ---------- Name bearbeiten ----------

    private void startEditing() {
        editingName = true;
        nameBuffer = MeepConfig.displayName == null ? "" : MeepConfig.displayName.trim();
        editStart = System.currentTimeMillis();
        // SDL liefert Zeichen (charTyped) nur, solange Texteingabe aktiv ist
        minecraft.onTextInputFocusChange(this, true);
        markDirty();
    }

    private void stopEditing(boolean save) {
        if (!editingName) return;
        editingName = false;
        minecraft.onTextInputFocusChange(this, false);
        if (save) {
            String n = nameBuffer.trim();
            MeepConfig.displayName = n.equals(minecraft.getUser().getName()) ? "" : n;
            MeepConfig.save();
        }
        markDirty();
    }

    private void type(String str) {
        StringBuilder sb = new StringBuilder(nameBuffer);
        str.codePoints().filter(cp -> cp >= 32 && cp != 127).forEach(sb::appendCodePoint);
        nameBuffer = sb.length() > 24 ? sb.substring(0, 24) : sb.toString();
        editStart = System.currentTimeMillis();
        markDirty();
    }

    /** Während des Startbildschirms startet jede Taste/jeder Klick das Menü; im Übergang wird nichts weitergereicht. */
    private boolean splashInput() {
        if (MeepSplash.waiting()) {
            MeepSplash.go();
            markDirty();
            return true;
        }
        return MeepSplash.phase() == MeepSplash.Phase.TRANSITION;
    }

    /** Esc im Hauptmenü fragt, ob das Spiel geschlossen werden soll */
    private boolean quitAsk;

    /** Liegt die Maus auf dem Kalender oder einem Dialog? Dann reagiert darunter nichts auf Hover. */
    @Override
    protected boolean blocksHoverBelow(double vx, double vy) {
        if (quitAsk) return true;
        if (!cal.open) return false;
        var hit = frame.hitAt(vx, vy);
        if (hit == null) return false;
        String id = hit.id();
        return !id.equals("cal:backdrop") && (id.startsWith("cal:") || id.startsWith("passive:cal:"));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        activity();
        if (splashInput()) return true;
        if (cal.open && focusedField != null && focusedField == cal.title) {
            if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
                focus(null);
                onAction("cal:save");
                return true;
            }
            boolean r = super.keyPressed(event);
            cal.version++;
            markDirty();
            return r;
        }
        if (cal.open && event.key() == InputConstants.KEY_ESCAPE) {
            de.lordmeep.meep.ui.CalendarView.escape(cal);
            if (!cal.open) openCalendar(false);
            markDirty();
            return true;
        }
        if (accountsOpen && event.key() == InputConstants.KEY_ESCAPE) {
            accountAction("acc:close");
            return true;
        }
        if (quitAsk) {
            int k = event.key();
            if (k == InputConstants.KEY_ESCAPE) quitAsk = false;
            else if (k == InputConstants.KEY_RETURN || k == InputConstants.KEY_NUMPADENTER) minecraft.stop();
            markDirty();
            return true;
        }
        if (!editingName && event.key() == InputConstants.KEY_ESCAPE && focusedField == null && !vibeMenuOpen()) {
            quitAsk = true;
            UiSounds.click();
            markDirty();
            return true;
        }
        if (!editingName) return super.keyPressed(event);
        int key = event.key();
        if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) stopEditing(true);
        else if (key == InputConstants.KEY_ESCAPE) stopEditing(false);
        else if (key == InputConstants.KEY_BACKSPACE) {
            if (event.hasControlDown()) nameBuffer = "";
            else if (!nameBuffer.isEmpty()) nameBuffer = nameBuffer.substring(0, nameBuffer.offsetByCodePoints(nameBuffer.length(), -1));
            editStart = System.currentTimeMillis();
            markDirty();
        } else if (event.isPaste()) type(minecraft.keyboardHandler.getClipboard().replace("\n", " "));
        else if (event.isSelectAll()) {
            nameBuffer = "";
            markDirty();
        }
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (MeepSplash.phase() != MeepSplash.Phase.NONE) return true;
        if (!editingName) return super.charTyped(event);
        if (event.isAllowedChatCharacter()) type(event.codepointAsString());
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        activity();
        if (splashInput()) return true;
        if (editingName && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double vx = event.x() * (frame.vw / width), vy = event.y() * (frame.vh / height);
            Frame.Hit hit = frame.hitAt(vx, vy);
            if (hit == null || !"name".equals(hit.id())) stopEditing(true);
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void removed() {
        stopEditing(true);
        Vibes.calmBoost = 0f;
        super.removed();
    }

    @Override
    protected void draw(Ui u) {
        TitleView.Model m = new TitleView.Model();
        m.accountName = minecraft.getUser().getName();
        m.playerName = editingName ? nameBuffer : displayName();
        m.editingName = editingName;
        m.caretOn = editingName && caretOn();
        m.showPlayer = playerVisible();
        LocalDateTime now = LocalDateTime.now();
        m.greeting = Fmt.greeting(now.getHour());
        m.clock = now.format(CLOCK) + de.lordmeep.meep.ui.Fmt.time(now);
        m.version = SharedConstants.getCurrentVersion().name();
        m.modCount = FabricLoader.getInstance().getAllMods().size();
        m.wrapped = wrapped;
        // Rückblick-Karte: ganzer Dezember und die ersten 14 Tage im Januar (dann fürs Vorjahr)
        boolean earlyJan = now.getMonthValue() == 1 && now.getDayOfMonth() <= 14;
        m.wrappedCard = wrapped && (now.getMonthValue() == 12 || earlyJan);
        m.recapYear = earlyJan ? now.getYear() - 1 : now.getYear();
        m.wrappedYear = now.getYear();

        MeepData.LastPlayed lp = MeepData.last();
        if (lp != null) {
            m.subline = "Last played " + Fmt.ago(lp.time()) + " on " + lp.name();
            String info = (lastTicks > 0 ? Fmt.hours(lastTicks) + " played · " : "") + "last played " + Fmt.ago(lp.time());
            int[] col = colorsFor(lp.name());
            m.cont = new TitleView.Continue(lp.server(), lp.name(), lp.server() ? lp.address() : "Singleplayer world", info, col[0], col[1]);
        } else {
            m.subline = "Ready for a new adventure?";
        }
        MeepData.Counts today = MeepData.todayOrNull();
        if (today != null && today.ticks > 0) {
            m.todayTime = Fmt.duration(today.ticks);
            m.todayDetails = Fmt.num(today.mined) + " blocks · " + Fmt.km(today.cm) + " · " + today.deaths + (today.deaths == 1 ? " death" : " deaths");
        }
        m.vibe = !MeepConfig.vibe.equals("none");
        m.inbox = de.lordmeep.meep.data.Inbox.enabled();
        m.inboxUnread = m.inbox ? de.lordmeep.meep.data.Inbox.unread() : 0;
        m.vibeVolume = MeepConfig.vibeVolume;
        m.vibeMenu = vibeMenuOpen();
        fillAccounts(m);
        m.side = sideP;
        m.calm = calmP;
        m.cards = cardsP;
        m.calOpen = cal.open;
        m.cal = cal;
        m.today = java.time.LocalDate.now();
        TitleView.draw(u, m);
        TitleView.accounts(u, m);
        m.quitAsk = quitAsk;
        TitleView.quitDialog(u, m);
    }

    @Override
    protected void onAction(String id) {
        if (id.startsWith("cal:wh:")) {
            de.lordmeep.meep.ui.CalendarView.action(cal, id);
            return;
        }
        if (id.startsWith("cal:")) {
            boolean wasOpen = cal.open;
            if (!id.startsWith("cal:f:")) focus(null);
            de.lordmeep.meep.ui.CalendarView.action(cal, id);
            if (wasOpen && !cal.open) openCalendar(false);
            markDirty();
            return;
        }
        if (id.startsWith("nav:comp:")) {
            de.lordmeep.meep.api.MeepCompanions.open(id.substring(9), this);
            return;
        }
        if (id.startsWith("quit:")) {
            switch (id) {
                case "quit:yes" -> minecraft.stop();
                case "quit:cancel", "quit:backdrop" -> quitAsk = false;
                default -> {
                }
            }
            markDirty();
            return;
        }
        switch (id) {
            case "nav:singleplayer" -> minecraft.gui.setScreen(new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(this));
            case "nav:multiplayer" -> minecraft.gui.setScreen(new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(this));
            case "nav:wrapped" -> BlockwrappedBridge.open(minecraft, this);
            case "card:wrapped" -> {
                java.time.LocalDate d = java.time.LocalDate.now();
                BlockwrappedBridge.open(minecraft, this, d.getMonthValue() == 1 ? d.getYear() - 1 : d.getYear());
            }
            case "nav:mods" -> openMods(this);
            case "nav:notes" -> minecraft.gui.setScreen(new MeepNotesScreen(this));
            case "nav:settings" -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options));
            case "nav:quit" -> minecraft.stop();
            case "logo" -> MeepSettingsScreen.open(this, "meep");
            case "wardrobe" -> openWardrobe();
            case "continue" -> continuePlaying();
            case "name" -> {
                if (!editingName) startEditing();
            }
            case "vibe:mute" -> toggleVibeMute();
            case "clock" -> openCalendar(!cal.open);
            case "inbox" -> minecraft.gui.setScreen(new MeepInboxScreen(this));
            case "account" -> {
                accountsOpen = !accountsOpen;
                addConfirm = false;
                if (!accountsOpen) de.lordmeep.meep.data.Accounts.clearFlow();
            }
            default -> {
                if (id.startsWith("acc:")) accountAction(id);
            }
        }
    }

    private void continuePlaying() {
        MeepData.LastPlayed lp = MeepData.last();
        if (lp == null) return;
        if (lp.server()) {
            ServerData data = new ServerData(lp.name(), lp.address(), ServerData.Type.OTHER);
            ConnectScreen.startConnecting(this, minecraft, ServerAddress.parseString(lp.address()), data, false, null);
        } else {
            minecraft.createWorldOpenFlows().openWorld(lp.id(), () -> minecraft.gui.setScreen(this));
        }
    }

    /** Mod-Liste: über den Screen von Mod Menu (damit Shift das Original zeigt), sonst direkt die Meep-Liste. */
    static void openMods(Screen parent) {
        var mc = net.minecraft.client.Minecraft.getInstance();
        if (FabricLoader.getInstance().isModLoaded("modmenu")) {
            try {
                Class<?> c = Class.forName("com.terraformersmc.modmenu.gui.ModsScreen");
                mc.gui.setScreen((Screen) c.getConstructor(Screen.class).newInstance(parent));
                return;
            } catch (Throwable ignored) {
            }
        }
        mc.gui.setScreen(new MeepModsScreen(parent));
    }

    static int[] colorsFor(String name) {
        int[][] palette = {{0xfde047, 0xf59e0b}, {0x86efac, 0x16a34a}, {0xc4b5fd, 0x7c3aed}, {0x7dd3fc, 0x2563eb}, {0xfda4af, 0xe11d48}, {0xfdba74, 0xea580c}};
        return palette[Math.floorMod(name.hashCode(), palette.length)];
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }
}
