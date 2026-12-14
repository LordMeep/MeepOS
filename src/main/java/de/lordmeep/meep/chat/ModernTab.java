package de.lordmeep.meep.chat;

import java.util.ArrayList;
import java.util.List;

import de.lordmeep.meep.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.ReadOnlyScoreInfo;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

/**
 * Ruhige Tabliste: eine runde Fläche statt schwarzer Balken, Ping als kleine farbige Balken. Alles, was der Server schickt,
 * bleibt genau so: Kopf- und Fußzeilen (auch mehrzeilig), Namen mit Präfixen/Farben (z. B. vom TAB-Plugin),
 * Reihenfolge, Werte im Tab und das Spalten-Raster (auch „Layouts“ aus Platzhalter-Spielern).
 */
public final class ModernTab {
    private ModernTab() {}

    private static final int GLASS = 0x0a0d13;
    private static final int ROW = 9, ROW_GAP = 1, COL_GAP = 4, PAD = 6;
    private static long openedAt;
    private static boolean wasVisible;

    /** Tab wird geöffnet/geschlossen (für das kurze Einblenden) */
    public static void visible(boolean v) {
        if (v && !wasVisible) openedAt = System.currentTimeMillis();
        wasVisible = v;
    }

    /** Eine Zeile der Tabliste (echt oder im Editor simuliert) */
    public record Row(Component name, Component score, int ping, net.minecraft.resources.Identifier skin, boolean hat, boolean upsideDown, boolean spectator) {}

    public static void render(PlayerTabOverlay tab, GuiGraphicsExtractor g, int width, Scoreboard sb, Objective obj, Component header, Component footer,
                              List<PlayerInfo> infos) {
        Minecraft mc = Minecraft.getInstance();
        boolean hearts = obj != null && obj.getRenderType() == ObjectiveCriteria.RenderType.HEARTS;
        List<Row> rows = new ArrayList<>(infos.size());
        for (PlayerInfo pi : infos) {
            Component sc = null;
            if (obj != null && pi.getGameMode() != GameType.SPECTATOR) {
                ReadOnlyScoreInfo si = sb.getPlayerScoreInfo(ScoreHolder.fromGameProfile(pi.getProfile()), obj);
                if (si != null) sc = hearts ? Component.literal("\u2764 " + si.value()).withColor(0xff6b6b)
                        : si.formatValue(obj.numberFormatOrDefault(StyledFormat.PLAYER_LIST_DEFAULT));
            }
            Player p = mc.level == null ? null : mc.level.getPlayerByUUID(pi.getProfile().id());
            rows.add(new Row(tab.getNameForDisplay(pi), sc, pi.getLatency(), pi.getSkin().body().texturePath(), pi.showHat(),
                    p != null && AvatarRenderer.isPlayerUpsideDown(p), pi.getGameMode() == GameType.SPECTATOR));
        }
        ClientPacketListener con = mc.getConnection();
        boolean heads = mc.isLocalServer() || con != null && con.onlineMode();
        draw(g, width, header, footer, rows, heads, fade());
    }

    private static float fade() {
        float t = Math.min(1f, (System.currentTimeMillis() - openedAt) / 140f);
        return 1 - (1 - t) * (1 - t);
    }

    /** Tabliste zeichnen – aus echten oder simulierten Zeilen */
    public static void draw(GuiGraphicsExtractor g, int width, Component header, Component footer, List<Row> rowsIn, boolean heads, float a) {
        draw(g, width, header, footer, rowsIn, heads, a, false);
    }

    /** fill: Spalten auf volle Breite ziehen (so sehen große Server-Tablisten aus, deren längste Einträge sehr breit sind) */
    public static void draw(GuiGraphicsExtractor g, int width, Component header, Component footer, List<Row> rowsIn, boolean heads, float a, boolean fill) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int n = rowsIn.size();
        int nameW = 0, scoreW = 0;
        for (Row r : rowsIn) {
            nameW = Math.max(nameW, font.width(r.name()));
            if (r.score() != null) scoreW = Math.max(scoreW, font.width(r.score()));
        }
        // Spalten wie Vanilla: höchstens 20 Zeilen pro Spalte (damit Server-Layouts stimmen)
        int rows = n, cols = 1;
        while (rows > 20) {
            cols++;
            rows = (n + cols - 1) / cols;
        }
        int pingW = 11;
        int cellW = (heads ? 10 : 0) + nameW + (scoreW > 0 ? 8 + scoreW : 0) + 6 + pingW + 4;
        int maxW = width - 50;
        cellW = Math.max(40, Math.min(cellW, (maxW - (cols - 1) * COL_GAP) / cols));
        if (fill) cellW = Math.max(cellW, (maxW - (cols - 1) * COL_GAP) / cols);
        int gridW = n == 0 ? 0 : cols * cellW + (cols - 1) * COL_GAP;

        List<FormattedCharSequence> head = header == null ? List.of() : font.split(header, maxW);
        List<FormattedCharSequence> foot = footer == null ? List.of() : font.split(footer, maxW);
        int textW = 0;
        for (FormattedCharSequence s : head) textW = Math.max(textW, font.width(s));
        for (FormattedCharSequence s : foot) textW = Math.max(textW, font.width(s));
        int innerW = Math.max(gridW, textW);
        int panelW = innerW + PAD * 2;
        int x0 = width / 2 - panelW / 2, y0 = 10;
        int headH = head.isEmpty() ? 0 : head.size() * ROW + 5;
        int gridH = n == 0 ? 0 : rows * (ROW + ROW_GAP) - ROW_GAP;
        int footH = foot.isEmpty() ? 0 : foot.size() * ROW + 5;
        int panelH = PAD + headH + gridH + footH + PAD;

        de.lordmeep.meep.data.HudLayout.begin(g, "tab", x0, y0, panelW, panelH, width / 2f, y0);
        g.pose().pushMatrix();
        g.pose().translate(0, (1 - a) * -4f);
        ModernChat.round(g, ModernChat.ROUND, x0, y0, x0 + panelW, y0 + panelH, argb(GLASS, 0.74f * a));
        int ta = Math.max(4, Math.round(255 * a)) << 24;
        int y = y0 + PAD;
        for (FormattedCharSequence s : head) {
            g.text(font, s, width / 2 - font.width(s) / 2, y, ta | 0xffffff);
            y += ROW;
        }
        if (!head.isEmpty()) {
            if (n > 0) g.fill(x0 + PAD, y + 2, x0 + panelW - PAD, y + 3, argb(0xffffff, 0.08f * a));
            y += 5;
        }
        int gx = width / 2 - gridW / 2;
        for (int i = 0; i < n; i++) {
            int col = i / rows, row = i % rows;
            int cx = gx + col * (cellW + COL_GAP), cy = y + row * (ROW + ROW_GAP);
            Row r = rowsIn.get(i);
            boolean blank = r.name().getString().isBlank();
            if (!blank) ModernChat.round(g, ModernChat.ROUND, cx - 1, cy - 0.5f, cx + cellW + 1, cy + ROW + 0.5f, argb(0xffffff, 0.06f * a));
            int tx = cx + 1;
            if (heads) {
                PlayerFaceExtractor.extractRenderState(g, r.skin(), tx, cy, 8, r.hat(), r.upsideDown(), ta | 0xffffff);
                tx += 10;
            }
            int right = cx + cellW - 2;
            ping(g, right - pingW, cy, r.ping(), a, blank);
            int scoreRight = right - pingW - 5;
            Component sc = r.score();
            int nameMax = scoreRight - tx - (sc != null ? font.width(sc) + 6 : 0);
            // Schere nur seitlich knapp; oben/unten großzügig, sonst schneidet Rundung beim Verkleinern Unterlängen und Schatten ab
            g.enableScissor(tx, cy - 3, Math.max(tx, tx + nameMax), cy + ROW + 4);
            g.text(font, r.name(), tx, cy + 1, r.spectator() ? (Math.round(144 * a) << 24) | 0xffffff : ta | 0xffffff);
            g.disableScissor();
            if (sc != null) g.text(font, sc, scoreRight - font.width(sc), cy + 1, ta | 0xffffff);
        }
        y += gridH;
        if (!foot.isEmpty()) {
            if (n > 0) g.fill(x0 + PAD, y + 2, x0 + panelW - PAD, y + 3, argb(0xffffff, 0.08f * a));
            y += 5;
            for (FormattedCharSequence s : foot) {
                g.text(font, s, width / 2 - font.width(s) / 2, y, ta | 0xffffff);
                y += ROW;
            }
        }
        g.pose().popMatrix();
        de.lordmeep.meep.data.HudLayout.end(g);
    }

    /** Ping als vier kleine Balken, farbig nach Güte (grau = unbekannt) */
    private static void ping(GuiGraphicsExtractor g, int x, int y, int ms, float a, boolean blank) {
        if (blank && ms <= 0) return; // Platzhalter in Server-Layouts
        int bars = ms < 0 ? 0 : ms < 150 ? 4 : ms < 300 ? 3 : ms < 600 ? 2 : ms < 1000 ? 1 : 0;
        int col = ms < 0 ? 0x8b949e : ms < 150 ? Theme.GOOD : ms < 300 ? 0xe3b341 : ms < 600 ? 0xf0883e : 0xff6b6b;
        for (int i = 0; i < 4; i++) {
            int h = 2 + i * 2, bx = x + 1 + i * 3, by = y + 8 - h;
            g.fill(bx, by, bx + 2, y + 8, i < bars ? argb(col, 0.95f * a) : argb(0xffffff, 0.16f * a));
        }
    }

    static int argb(int rgb, float a) {
        int al = Math.max(0, Math.min(255, Math.round(a * 255)));
        return (al << 24) | (rgb & 0xffffff);
    }
}
