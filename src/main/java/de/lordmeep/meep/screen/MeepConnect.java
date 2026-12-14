package de.lordmeep.meep.screen;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

import javax.imageio.ImageIO;

import de.lordmeep.meep.data.MeepConfig;
import de.lordmeep.meep.integration.BlockwrappedBridge;
import de.lordmeep.meep.ui.ConnectView;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** Meep-Look für den Vanilla-ConnectScreen (über ConnectScreenMixin). */
public final class MeepConnect {

    private static final OverlayCanvas CANVAS = new OverlayCanvas("connect");
    private static final List<String> TIPS = List.of(
            "Hold Shift while opening a menu to get the vanilla screen instead.",
            "Click your name in the main menu to change how Meep greets you.",
            "Click the Meep logo to change the accent colour and other settings.",
            "Double-click a server tile to join it straight away.",
            "Add servers to your favourites in the … menu – they stay on top.",
            "Your session stats in the pause menu fill up as you play.");

    private static ConnectScreen current;
    private static boolean active;
    private static long start;
    private static float progress;
    private static String tip = "";
    private static byte[] iconBytes;
    private static BufferedImage icon;

    private MeepConnect() {
    }

    private static void begin(ConnectScreen s) {
        if (current == s) return;
        current = s;
        Minecraft mc = Minecraft.getInstance();
        active = MeepConfig.replaceMenus && !mc.hasShiftDown();
        start = System.currentTimeMillis();
        progress = 0;
        List<String> tips = new java.util.ArrayList<>(TIPS);
        if (BlockwrappedBridge.installed()) tips.add("Type /wrapped any time to see your year in Minecraft so far.");
        tip = tips.get(ThreadLocalRandom.current().nextInt(tips.size()));
    }

    public static void layout(ConnectScreen s) {
        begin(s);
        if (!active) return;
        Minecraft mc = Minecraft.getInstance();
        double vw = CANVAS.virtualWidth(mc);
        double[] r = ConnectView.cancelRect(vw);
        double k = s.height / 720.0;
        for (GuiEventListener child : s.children()) {
            if (child instanceof AbstractWidget w) {
                w.setX((int) Math.round(r[0] * k));
                w.setY((int) Math.round(r[1] * k));
                w.setSize((int) Math.round(r[2] * k), (int) Math.round(r[3] * k));
            }
        }
    }

    public static boolean render(ConnectScreen s, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta, Component status) {
        begin(s);
        if (!active) return false;
        Minecraft mc = Minecraft.getInstance();
        // Hintergrund zeichnet Minecraft schon vorher (nur einmal Blur pro Frame erlaubt)

        ConnectView.Model m = new ConnectView.Model();
        ServerData sd = mc.getCurrentServer();
        if (sd != null) {
            m.name = sd.name == null || sd.name.isBlank() ? sd.ip : sd.name;
            m.address = sd.ip == null ? "" : sd.ip;
            m.lan = sd.isLan();
            byte[] b = sd.getIconBytes();
            if (b != iconBytes) {
                iconBytes = b;
                icon = null;
                if (b != null) {
                    try {
                        icon = ImageIO.read(new ByteArrayInputStream(b));
                    } catch (Exception ignored) {
                    }
                }
            }
            m.icon = icon;
        }
        m.name = m.name.replaceAll("§.", "");
        for (char ch : m.name.toCharArray()) {
            if (Character.isLetterOrDigit(ch)) {
                m.letter = String.valueOf(Character.toUpperCase(ch));
                break;
            }
        }
        String key = status != null && status.getContents() instanceof TranslatableContents tc ? tc.getKey() : "";
        m.step = switch (key) {
            case "connect.authorizing", "connect.encrypting" -> 1;
            case "connect.negotiating", "connect.configuring", "connect.reconfiguring" -> 2;
            case "connect.joining" -> 3;
            default -> 0;
        };
        if (key.equals("connect.transferring")) m.detail = "Transferring";
        float target = (m.step + 0.65f) / ConnectView.STEPS.length;
        progress += (target - progress) * 0.06f;
        m.progress = progress;
        m.time = System.currentTimeMillis() - start;
        m.tip = tip;

        double vw = CANVAS.virtualWidth(mc);
        double mvx = mouseX * (vw / Math.max(1, s.width)), mvy = mouseY * (720.0 / Math.max(1, s.height));
        CANVAS.render(mc, g, s.width, s.height, mvx, mvy, u -> ConnectView.draw(u, m));
        return true;
    }

    static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
