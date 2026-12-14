package de.lordmeep.meep.screen;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import javax.imageio.ImageIO;

import de.lordmeep.meep.data.MeepConfig;
import de.lordmeep.meep.ui.ConnectView;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ServerData;

/** Meep-Look für „Welt wird geladen“ (LevelLoadingScreen) und kurze Meldungen wie „Saving world“. */
public final class MeepLoading {

    private static final OverlayCanvas CANVAS = new OverlayCanvas("loading");
    private static final List<String> TIPS = List.of(
            "Press F2 for a screenshot – it shows up in the Meep gallery later.",
            "The pause menu tracks this session: jumps, blocks, fish and more.",
            "Double-click a world tile to jump straight back in.",
            "Hold Shift while opening a menu to get the vanilla screen instead.");

    private static Screen current;
    private static long start;
    private static String tip = "";
    private static Path iconPath;
    private static BufferedImage icon;

    private MeepLoading() {
    }

    public static boolean enabled() {
        return MeepConfig.replaceMenus;
    }

    private static void begin(Screen s) {
        if (current == s) return;
        current = s;
        start = System.currentTimeMillis();
        tip = TIPS.get(ThreadLocalRandom.current().nextInt(TIPS.size()));
    }

    public static void renderLevel(Screen s, GuiGraphicsExtractor g, int mx, int my, float progress, boolean hasProgress) {
        begin(s);
        Minecraft mc = Minecraft.getInstance();
        ConnectView.Model m = new ConnectView.Model();
        m.steps = false;
        m.cancel = false;
        m.heading = "LOADING WORLD";
        var server = mc.getSingleplayerServer();
        if (server != null) {
            m.name = server.getWorldData().getLevelName();
            m.address = "Singleplayer";
            Path p = server.getWorldScreenshotFile().orElse(null);
            if (p != null && !p.equals(iconPath)) {
                iconPath = p;
                icon = null;
                try {
                    if (java.nio.file.Files.isRegularFile(p)) icon = ImageIO.read(p.toFile());
                } catch (Exception ignored) {
                }
            }
            m.icon = p != null && p.equals(iconPath) ? icon : null;
        } else {
            ServerData sd = mc.getCurrentServer();
            m.heading = "JOINING";
            m.name = sd == null ? "World" : (sd.name == null || sd.name.isBlank() ? sd.ip : sd.name);
            m.address = sd == null || sd.ip == null ? "" : sd.ip;
        }
        m.name = m.name.replaceAll("§.", "");
        for (char ch : m.name.toCharArray()) {
            if (Character.isLetterOrDigit(ch)) {
                m.letter = String.valueOf(Character.toUpperCase(ch));
                break;
            }
        }
        m.progress = hasProgress ? progress : 0.08f;
        m.status = hasProgress ? "Preparing the world · " + Math.round(progress * 100) + "%" : "Loading terrain…";
        m.time = System.currentTimeMillis() - start;
        m.tip = tip;
        draw(mc, s, g, mx, my, m);
    }

    public static void renderMessage(Screen s, GuiGraphicsExtractor g, int mx, int my, String title) {
        begin(s);
        Minecraft mc = Minecraft.getInstance();
        ConnectView.Model m = new ConnectView.Model();
        m.steps = false;
        m.cancel = false;
        m.bar = false;
        m.logo = true;
        m.heading = "ONE MOMENT";
        m.name = title == null || title.isBlank() ? "One moment…" : title;
        m.address = "";
        m.status = "";
        m.time = System.currentTimeMillis() - start;
        draw(mc, s, g, mx, my, m);
    }

    /** „Reconfiguring…“ beim Serverwechsel (Velocity/Proxy): Meep-Look, der Vanilla-Knopf liegt unsichtbar unter „Disconnect“. */
    public static void layoutReconfig(Screen s) {
        if (!enabled()) return;
        Minecraft mc = Minecraft.getInstance();
        double[] r = ConnectView.cancelRect(CANVAS.virtualWidth(mc));
        double k = s.height / 720.0;
        for (var child : s.children()) {
            if (child instanceof net.minecraft.client.gui.components.AbstractWidget w) {
                w.setX((int) Math.round(r[0] * k));
                w.setY((int) Math.round(r[1] * k));
                w.setSize((int) Math.round(r[2] * k), (int) Math.round(r[3] * k));
            }
        }
    }

    public static void renderReconfig(Screen s, GuiGraphicsExtractor g, int mx, int my) {
        begin(s);
        Minecraft mc = Minecraft.getInstance();
        ConnectView.Model m = new ConnectView.Model();
        m.steps = false;
        m.logo = true;
        boolean canLeave = false;
        for (var child : s.children())
            if (child instanceof net.minecraft.client.gui.components.AbstractWidget w && w.active) canLeave = true;
        m.cancel = canLeave;
        m.cancelLabel = "Disconnect";
        m.heading = "SWITCHING";
        ServerData sd = mc.getCurrentServer();
        m.name = "Reconfiguring";
        m.address = sd == null ? "" : (sd.name == null || sd.name.isBlank() ? sd.ip : sd.name).replaceAll("§.", "");
        m.time = System.currentTimeMillis() - start;
        m.progress = (float) (0.5 + 0.5 * Math.sin(m.time / 600.0)) * 0.3f + 0.1f;
        m.status = canLeave ? "This is taking a while · you can disconnect" : "The server is moving you to another world…";
        m.tip = tip;
        draw(mc, s, g, mx, my, m);
    }

    private static final OverlayCanvas PACKS = new OverlayCanvas("packreload");
    private static long packStart;

    /** Ressourcen im Vordergrund neu laden (über LoadingOverlayMixin), alpha = Ein-/Ausblenden. */
    public static void renderPackReload(GuiGraphicsExtractor g, int mx, int my, float progress, boolean done, float alpha) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (packStart == 0 || now - packStart > 120_000 && progress < 0.02f) packStart = now;
        ConnectView.Model m = new ConnectView.Model();
        m.steps = false;
        m.cancel = false;
        m.logo = true;
        m.heading = "RESOURCE PACKS";
        m.name = done ? "All set" : "Loading resource packs";
        int n = 0;
        try {
            n = mc.getResourcePackRepository().getSelectedIds().size();
        } catch (Throwable ignored) {
        }
        m.address = n <= 1 ? "Textures, sounds and fonts" : n + " packs active · textures, sounds and fonts";
        m.progress = done ? 1f : Math.max(0.03f, progress);
        m.status = done ? "Done" : "Loading · " + Math.round(progress * 100) + "%";
        m.time = now - packStart;
        m.tip = "Turn on \"Reload resource packs in the background\" in Settings › MeepOS to keep playing while packs load.";
        if (done) packStart = 0;
        int w = Math.max(1, g.guiWidth()), h = Math.max(1, g.guiHeight());
        double vw = PACKS.virtualWidth(mc);
        PACKS.render(mc, g, w, h, mx * (vw / w), my * (720.0 / h), u -> {
            // Deckender Hintergrund (ingame sonst Welt und HUD dahinter): dunkel mit sanftem Akzent-Schimmer
            de.lordmeep.meep.ui.Theme.Accent ac = de.lordmeep.meep.ui.Theme.accent();
            u.rr(0, 0, u.f.vw, u.f.vh, 0, de.lordmeep.meep.ui.Ui.c(0x07090d));
            u.g.setPaint(new java.awt.RadialGradientPaint(new java.awt.geom.Point2D.Double(u.f.vw / 2, 230), (float) (u.f.vw * 0.55),
                    new float[]{0f, 1f}, new java.awt.Color[]{de.lordmeep.meep.ui.Ui.c(ac.c1(), 0.16f), de.lordmeep.meep.ui.Ui.c(ac.c2(), 0f)}));
            u.g.fill(new java.awt.geom.Rectangle2D.Double(0, 0, u.f.vw, u.f.vh));
            ConnectView.draw(u, m);
        }, null,
                (Math.round(Math.max(0f, Math.min(1f, alpha)) * 255) << 24) | 0xffffff);
    }

    private static void draw(Minecraft mc, Screen s, GuiGraphicsExtractor g, int mx, int my, ConnectView.Model m) {
        double vw = CANVAS.virtualWidth(mc);
        CANVAS.render(mc, g, s.width, s.height, mx * (vw / Math.max(1, s.width)), my * (720.0 / Math.max(1, s.height)),
                u -> ConnectView.draw(u, m));
    }
}
