package de.lordmeep.meep.data;

import java.util.Locale;

import net.minecraft.client.Minecraft;

/** Schnell etwas in die Meep Notes der aktuellen Welt / des aktuellen Servers schreiben (Kanal „Waypoints“). */
public final class QuickNotes {
    private QuickNotes() {}

    /** {kind, scope, name} wie in den Meep Notes, oder null im Menü. */
    public static String[] here() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return null;
        if (mc.getSingleplayerServer() != null) {
            String n = mc.getSingleplayerServer().getWorldData().getLevelName();
            return new String[]{"world", "world:" + n, n};
        }
        var sd = mc.getCurrentServer();
        String ip = sd == null ? "" : sd.ip.toLowerCase(Locale.ROOT);
        return new String[]{"server", "server:" + ip, sd == null || sd.name.isBlank() ? ip : sd.name};
    }

    /** Legt einen Eintrag mit Koordinaten an. dim darf null sein (dann die aktuelle Dimension). */
    public static boolean addWaypoint(String text, int x, int y, int z, String dim) {
        try {
            String[] h = here();
            if (h == null) return false;
            Notebook.load();
            Notebook.Folder f = Notebook.folderFor(h[0], h[1], h[2]);
            Notebook.Channel ch = null;
            for (Notebook.Channel c : f.channels) if (c.name.equalsIgnoreCase("Waypoints")) ch = c;
            if (ch == null) ch = Notebook.newChannel(f, "Waypoints");
            Notebook.Entry e = Notebook.add(ch, text, false);
            Minecraft mc = Minecraft.getInstance();
            e.author = mc.getUser().getName();
            e.x = x;
            e.y = y;
            e.z = z;
            e.dim = dim != null ? dim : mc.level == null ? null : mc.level.dimension().identifier().toString();
            try {
                if (mc.level != null) e.day = mc.level.getOverworldClockTime() / 24000L;
            } catch (Exception ignored) {
            }
            Notebook.save(ch);
            return true;
        } catch (Exception ex) {
            System.err.println("[Meep] Waypoint konnte nicht gespeichert werden: " + ex);
            return false;
        }
    }
}
