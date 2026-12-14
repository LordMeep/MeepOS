package de.lordmeep.meep.data;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * Bilder in die Zwischenablage legen. Minecraft läuft ohne AWT-Desktop (headless), darum über das Betriebssystem:
 * Windows per PowerShell, macOS per osascript, Linux per wl-copy bzw. xclip.
 */
public final class ImageClipboard {

    private ImageClipboard() {
    }

    /** Blockiert bis zu 10 s – im Hintergrund aufrufen. Liefert eine Fehlermeldung oder null. */
    public static String copy(Path png) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String path = png.toAbsolutePath().toString();
        List<List<String>> tries;
        if (os.contains("win")) {
            String p = path.replace("'", "''");
            String script = "Add-Type -AssemblyName System.Windows.Forms,System.Drawing; $i=[System.Drawing.Image]::FromFile('" + p
                    + "'); [System.Windows.Forms.Clipboard]::SetImage($i); $i.Dispose()";
            tries = List.of(List.of("powershell", "-NoProfile", "-NonInteractive", "-STA", "-Command", script));
        } else if (os.contains("mac")) {
            tries = List.of(List.of("osascript", "-e", "set the clipboard to (read (POSIX file \"" + path.replace("\"", "\\\"") + "\") as «class PNGf»)"));
        } else {
            tries = List.of(List.of("sh", "-c", "wl-copy --type image/png < \"$0\"", path), List.of("xclip", "-selection", "clipboard", "-t", "image/png", "-i", path));
        }
        String last = "Copying images isn't supported here.";
        for (List<String> cmd : tries) {
            try {
                Process pr = new ProcessBuilder(cmd).redirectErrorStream(true).start();
                if (!pr.waitFor(10, TimeUnit.SECONDS)) {
                    pr.destroyForcibly();
                    last = "Copying took too long.";
                    continue;
                }
                if (pr.exitValue() == 0) return null;
                last = "Copying failed (" + new String(pr.getInputStream().readAllBytes()).strip() + ")";
            } catch (Exception e) {
                last = "Copying failed: " + e.getMessage();
            }
        }
        return last;
    }
}
