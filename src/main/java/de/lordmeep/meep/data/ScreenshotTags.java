package de.lordmeep.meep.data;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos;

/**
 * Merkt sich zu jedem neuen Screenshot, wo und wann er entstanden ist (Welt/Server, Dimension, Koordinaten, Biom,
 * Uhrzeit). Gespeichert als kleine JSON-Datei in screenshots/.meep/ – für den späteren Screenshot-Manager.
 * Screenshots in Menüs außerhalb einer Welt bekommen den Ort „Main menu“ (type menu) ohne Position.
 */
public final class ScreenshotTags {

    private static long lastSeen = System.currentTimeMillis();
    private static int ticks;
    /** Änderungszeit des Ordners beim letzten Durchsuchen; true = ein Screenshot wurde noch geschrieben. */
    private static long lastDirMod = -1;
    private static boolean pending;

    private ScreenshotTags() {
    }

    public static void tick(Minecraft mc) {
        if (++ticks % 10 != 0) return; // zweimal pro Sekunde reicht
        Path dir = mc.gameDirectory.toPath().resolve("screenshots");
        if (!Files.isDirectory(dir)) return;
        // Nur durchsuchen, wenn im Ordner etwas Neues liegt (spart bei vielen Screenshots ständige Dateizugriffe)
        long dirMod;
        try {
            dirMod = Files.getLastModifiedTime(dir).toMillis();
        } catch (Exception e) {
            dirMod = -2;
        }
        if (dirMod == lastDirMod && !pending && ticks % 200 != 0) return; // alle 10 s trotzdem kurz nachsehen
        lastDirMod = dirMod;
        long since = lastSeen;
        long newest = since, waitFor = Long.MAX_VALUE;
        try (Stream<Path> files = Files.list(dir)) {
            for (Path p : (Iterable<Path>) files::iterator) {
                String name = p.getFileName().toString();
                if (!name.endsWith(".png") || name.contains("_stamped")) continue; // eigene Kopien mit Stempel
                long mod = Files.getLastModifiedTime(p).toMillis();
                if (mod <= since) continue;
                if (!complete(p)) { // Minecraft schreibt noch: beim nächsten Durchlauf nochmal
                    waitFor = Math.min(waitFor, mod);
                    continue;
                }
                newest = Math.max(newest, mod);
                write(mc, dir, name, mod);
            }
        } catch (Exception e) {
            System.err.println("[Meep] Screenshot-Tags: " + e);
        }
        lastSeen = waitFor == Long.MAX_VALUE ? newest : Math.min(newest, waitFor - 1);
        pending = waitFor != Long.MAX_VALUE;
    }

    /** PNG fertig geschrieben? Die Datei endet dann mit dem IEND-Block. */
    static boolean complete(Path p) {
        try (var ch = java.nio.channels.FileChannel.open(p, java.nio.file.StandardOpenOption.READ)) {
            long size = ch.size();
            if (size < 20) return false;
            java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(12);
            ch.read(b, size - 12);
            byte[] a = b.array();
            return a[4] == 'I' && a[5] == 'E' && a[6] == 'N' && a[7] == 'D';
        } catch (Exception e) {
            return false;
        }
    }

    private static void write(Minecraft mc, Path dir, String name, long modified) {
        try {
            Path meta = dir.resolve(".meep").resolve(name.substring(0, name.length() - 4) + ".json");
            if (Files.exists(meta)) return;
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("file", name);
            m.put("taken", Instant.ofEpochMilli(modified).toString());
            var server = mc.getSingleplayerServer();
            if (mc.level == null || mc.player == null) {
                // In a menu outside any world: no place or position, just "Main menu"
                m.put("type", "menu");
                m.put("world", "Main menu");
                m.put("scope", "menu");
                m.put("player", mc.getUser().getName());
                Files.createDirectories(meta.getParent());
                Files.writeString(meta, Json.write(m), StandardCharsets.UTF_8);
                de.lordmeep.meep.screen.ShotToast.show(dir.resolve(name));
                return;
            }
            if (server != null) {
                m.put("type", "world");
                m.put("world", server.getWorldData().getLevelName());
            } else {
                ServerData sd = mc.getCurrentServer();
                m.put("type", "server");
                m.put("server", sd == null ? "" : sd.name);
                m.put("address", sd == null ? "" : sd.ip);
            }
            m.put("scope", server != null ? "world:" + server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize().getFileName()
                    : "server:" + (mc.getCurrentServer() == null ? "" : mc.getCurrentServer().ip.trim().toLowerCase(java.util.Locale.ROOT)));
            BlockPos pos = mc.player.blockPosition();
            m.put("yaw", Math.round(net.minecraft.util.Mth.wrapDegrees(mc.player.getYRot()) * 10) / 10.0);
            m.put("pitch", Math.round(mc.player.getXRot() * 10) / 10.0);
            m.put("dimension", mc.level.dimension().identifier().toString());
            m.put("x", (long) pos.getX());
            m.put("y", (long) pos.getY());
            m.put("z", (long) pos.getZ());
            m.put("biome", mc.level.getBiome(pos).unwrapKey().map(k -> k.identifier().toString()).orElse(""));
            m.put("player", mc.getUser().getName());
            Files.createDirectories(meta.getParent());
            Files.writeString(meta, Json.write(m), StandardCharsets.UTF_8);
            de.lordmeep.meep.screen.ShotToast.show(dir.resolve(name));
        } catch (Exception e) {
            System.err.println("[Meep] Screenshot-Tag konnte nicht gespeichert werden: " + e);
        }
    }
}
