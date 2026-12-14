package de.lordmeep.meep.screen;

import java.nio.file.Path;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

/**
 * Direkt in eine andere Welt oder auf einen anderen Server wechseln – auch mitten im Spiel (Pausenmenü →
 * Singleplayer/Multiplayer). Vorher wird die aktuelle Welt sauber verlassen (Singleplayer: gespeichert).
 */
public final class Switcher {

    private Switcher() {
    }

    /** Gerade in einer Welt oder auf einem Server? */
    public static boolean inGame() {
        return Minecraft.getInstance().level != null;
    }

    private static void leave() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        de.lordmeep.meep.data.MeepData.save();
        mc.disconnectFromWorld(net.minecraft.client.multiplayer.ClientLevel.DEFAULT_QUIT_MESSAGE);
    }

    /** Server betreten; back = wohin es bei Abbruch/Fehler geht (ohne laufende Welt). */
    public static void connect(net.minecraft.client.gui.screens.Screen back, ServerAddress address, ServerData data) {
        Minecraft mc = Minecraft.getInstance();
        if (inGame()) {
            ServerData cur = mc.getCurrentServer();
            if (cur != null && cur.ip != null && data != null && data.ip != null
                    && cur.ip.trim().equalsIgnoreCase(data.ip.trim()) && !mc.hasSingleplayerServer()) {
                mc.gui.setScreen(null); // schon dort: einfach zurück ins Spiel
                return;
            }
            leave();
            back = new MeepMultiplayerScreen(new MeepTitleScreen());
        }
        ConnectScreen.startConnecting(back, mc, address, data, false, null);
    }

    /** Welt öffnen (Ordnername); back = wohin es bei Abbruch/Fehler geht. */
    public static void openWorld(String levelId, net.minecraft.client.gui.screens.Screen back) {
        Minecraft mc = Minecraft.getInstance();
        if (inGame()) {
            if (mc.getSingleplayerServer() != null) {
                Path root = mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
                String cur = root.toAbsolutePath().normalize().getFileName().toString();
                if (cur.toLowerCase(Locale.ROOT).equals(levelId.toLowerCase(Locale.ROOT))) {
                    mc.gui.setScreen(null);
                    return;
                }
            }
            leave();
            back = new MeepSingleplayerScreen(new MeepTitleScreen());
        }
        net.minecraft.client.gui.screens.Screen b = back;
        mc.createWorldOpenFlows().openWorld(levelId, () -> mc.gui.setScreen(b));
    }

    /** Vor dem Anlegen einer neuen Welt im Spiel: erst die aktuelle verlassen. Liefert den Screen für „zurück“. */
    public static net.minecraft.client.gui.screens.Screen beforeCreate(net.minecraft.client.gui.screens.Screen back) {
        if (!inGame()) return back;
        leave();
        return new MeepSingleplayerScreen(new MeepTitleScreen());
    }
}
