package de.lordmeep.meep.data;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Bild aus der Zwischenablage holen und als PNG im Screenshot-Ordner ablegen (für Strg + V in Meep Notes).
 * Erst über Java (falls verfügbar), auf Windows sonst über PowerShell – Minecraft läuft oft ohne AWT-Fenster.
 * Läuft im Hintergrund; das Ergebnis (Dateiname oder null) kommt auf dem Spiel-Thread an.
 */
public final class ClipboardImage {

    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss");
    private static volatile boolean busy;

    private ClipboardImage() {
    }

    /** true = es wird geschaut (dann nicht zusätzlich Text einfügen, falls ein Bild kommt). */
    public static void pasteAsync(Consumer<String> onDone) {
        if (busy) return;
        busy = true;
        Thread t = new Thread(() -> {
            String name = null;
            try {
                name = grab();
            } catch (Throwable e) {
                System.err.println("[Meep] Bild aus der Zwischenablage: " + e);
            } finally {
                busy = false;
            }
            String result = name;
            net.minecraft.client.Minecraft.getInstance().execute(() -> onDone.accept(result));
        }, "Meep clipboard image");
        t.setDaemon(true);
        t.start();
    }

    private static String grab() throws Exception {
        Path dir = Shots.dir();
        Files.createDirectories(dir);
        String base = "Pasted " + LocalDateTime.now().format(NAME);
        String name = base + ".png";
        for (int i = 2; Files.exists(dir.resolve(name)); i++) name = base + " (" + i + ").png";
        Path out = dir.resolve(name);
        // Metadaten zuerst: so hält der Screenshot-Tagger das Bild nicht für einen Screenshot an deinem Standort
        writeMeta(dir, name);
        boolean ok = viaAwt(out) || viaPowerShell(out);
        if (!ok || !Files.exists(out) || Files.size(out) < 20) {
            Files.deleteIfExists(dir.resolve(".meep").resolve(name.substring(0, name.length() - 4) + ".json"));
            Files.deleteIfExists(out);
            return null;
        }
        return name;
    }

    private static void writeMeta(Path dir, String name) throws Exception {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("file", name);
        m.put("taken", java.time.Instant.now().toString());
        m.put("type", "pasted");
        Path meta = dir.resolve(".meep").resolve(name.substring(0, name.length() - 4) + ".json");
        Files.createDirectories(meta.getParent());
        Files.writeString(meta, Json.write(m), StandardCharsets.UTF_8);
    }

    private static boolean viaAwt(Path out) {
        try {
            if (java.awt.GraphicsEnvironment.isHeadless()) return false;
            var cb = java.awt.Toolkit.getDefaultToolkit().getSystemClipboard();
            if (!cb.isDataFlavorAvailable(java.awt.datatransfer.DataFlavor.imageFlavor)) return false;
            java.awt.Image img = (java.awt.Image) cb.getData(java.awt.datatransfer.DataFlavor.imageFlavor);
            BufferedImage bi = new BufferedImage(img.getWidth(null), img.getHeight(null), BufferedImage.TYPE_INT_ARGB);
            var g = bi.createGraphics();
            g.drawImage(img, 0, 0, null);
            g.dispose();
            return javax.imageio.ImageIO.write(bi, "png", out.toFile());
        } catch (Throwable e) {
            return false;
        }
    }

    private static boolean viaPowerShell(Path out) {
        if (!System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("win")) return false;
        try {
            String target = out.toAbsolutePath().toString().replace("'", "''");
            String script = "Add-Type -AssemblyName System.Windows.Forms; Add-Type -AssemblyName System.Drawing; "
                    + "$i = [System.Windows.Forms.Clipboard]::GetImage(); if ($i -ne $null) { $i.Save('" + target + "', [System.Drawing.Imaging.ImageFormat]::Png); exit 0 } else { exit 3 }";
            Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-STA", "-WindowStyle", "Hidden", "-Command", script)
                    .redirectErrorStream(true).start();
            p.getInputStream().readAllBytes();
            if (!p.waitFor(8, java.util.concurrent.TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return false;
            }
            return p.exitValue() == 0;
        } catch (Throwable e) {
            return false;
        }
    }
}
