package de.lordmeep.meep.chat;

import java.util.Comparator;
import java.util.List;

import de.lordmeep.meep.data.MeepConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.NumberFormat;
import net.minecraft.network.chat.numbers.StyledFormat;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * Ruhiges Scoreboard rechts: runde Fläche, Titel abgesetzt, die roten Zahlen auf Wunsch weg. Zeilen, Farben, Präfixe und
 * Zahlenformate kommen unverändert vom Server (auch von Plugins wie TAB, die jede Zeile selbst setzen).
 */
public final class ModernScoreboard {
    private ModernScoreboard() {}

    private static final int GLASS = 0x0a0d13;
    private static final Comparator<PlayerScoreEntry> ORDER = Comparator.comparing(PlayerScoreEntry::value).reversed()
            .thenComparing(PlayerScoreEntry::owner, String.CASE_INSENSITIVE_ORDER);

    public static void render(GuiGraphicsExtractor g, Objective obj) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        Scoreboard sb = obj.getScoreboard();
        NumberFormat fmt = obj.numberFormatOrDefault(StyledFormat.SIDEBAR_DEFAULT);
        List<PlayerScoreEntry> entries = sb.listPlayerScores(obj).stream().filter(e -> !e.isHidden()).sorted(ORDER).limit(15).toList();
        int n = entries.size();
        Component[] names = new Component[n], scores = new Component[n];
        Component title = obj.getDisplayName();
        boolean numbers = MeepConfig.scoreNumbers;
        for (int i = 0; i < n; i++) {
            PlayerScoreEntry e = entries.get(i);
            PlayerTeam team = sb.getPlayersTeam(e.owner());
            names[i] = PlayerTeam.formatNameForTeam(team, e.ownerName());
            Component sc = numbers ? e.formatValue(fmt) : null;
            if (sc != null && sc.getString().isEmpty()) sc = null; // Server hat die Zahlen schon ausgeblendet
            scores[i] = sc;
        }
        draw(g, title, names, scores);
    }

    /** Scoreboard zeichnen – aus echten oder simulierten Zeilen (scores[i] == null: keine Zahl) */
    public static void draw(GuiGraphicsExtractor g, Component title, Component[] names, Component[] scores) {
        Font font = Minecraft.getInstance().font;
        int n = names.length;
        int titleW = font.width(title), w = titleW;
        for (int i = 0; i < n; i++) {
            int sw = scores[i] == null ? 0 : font.width(scores[i]);
            w = Math.max(w, font.width(names[i]) + (sw > 0 ? 10 + sw : 0));
        }
        int pad = 6, lineH = 9, titleH = 9 + 7;
        int gw = g.guiWidth(), gh = g.guiHeight();
        int bottom = gh / 2 + n * lineH / 3;
        int linesTop = bottom - n * lineH;
        int x1 = gw - 4, x0 = x1 - w - pad * 2;
        int y0 = linesTop - titleH - pad + 2, y1 = bottom + pad - 1;
        de.lordmeep.meep.data.HudLayout.begin(g, "scoreboard", x0, y0, x1 - x0, y1 - y0, x1, (y0 + y1) / 2f);
        ModernChat.round(g, ModernChat.ROUND, x0, y0, x1, y1, ModernTab.argb(GLASS, 0.62f));
        ModernChat.round(g, ModernChat.ROUND, x0 + 2, y0 + 2, x1 - 2, y0 + titleH + 2, ModernTab.argb(0xffffff, 0.06f));
        g.text(font, title, x0 + (x1 - x0) / 2 - titleW / 2, y0 + 5, -1, false);
        for (int i = 0; i < n; i++) {
            int y = linesTop + i * lineH;
            g.text(font, names[i], x0 + pad, y, -1, false);
            if (scores[i] != null) g.text(font, scores[i], x1 - pad - font.width(scores[i]), y, -1, false);
        }
        de.lordmeep.meep.data.HudLayout.end(g);
    }
}
