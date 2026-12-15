package de.lordmeep.meep.chat;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import de.lordmeep.meep.data.MeepConfig;
import de.lordmeep.meep.mixin.ChatComponentAccessor;
import de.lordmeep.meep.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;

/**
 * Modernes Chatfenster (Konzept v2).
 * <ul>
 * <li>Eine ruhige Fläche statt schwarzer Balken pro Zeile.</li>
 * <li>Geschlossen: höchstens 5 Zeilen, Trennlinien/Leerzeilen ausgeblendet.</li>
 * <li>Gleiche Nachricht direkt hintereinander → eine Zeile mit „×N“.</li>
 * <li>Erwähnungen des eigenen Namens leicht hervorgehoben.</li>
 * </ul>
 * Die Nachrichten selbst (Text, Farben, Schrift auch aus Resourcepacks) zeichnet weiterhin Vanilla. Wir ändern nur,
 * welche Zeilen in welcher Reihenfolge Vanilla gezeigt bekommt (über eine „virtuelle“ Zeilenliste), und die Flächen.
 */
public final class ModernChat {
    private ModernChat() {}

    public static final Identifier ROUND = Identifier.fromNamespaceAndPath("meepos", "chat/round");
    public static final Identifier RING = Identifier.fromNamespaceAndPath("meepos", "chat/ring");
    public static final Identifier SEND = Identifier.fromNamespaceAndPath("meepos", "chat/send");

    private static final int GLASS = 0x0a0d13;
    private static final int CARD = 0x0d1117;
    private static final int DIM = 0x8b949e;
    private static final String[] FILTERS = {"All", "Players", "Server", "Mentions"};
    private static final Pattern COORDS = Pattern.compile("(-?\\d+(?:\\.\\d+)?)[\\s,/;]+(-?\\d+(?:\\.\\d+)?)[\\s,/;]+(-?\\d+(?:\\.\\d+)?)");
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");
    private static final int CLOSED_LINES = 5;

    // ------------------------------------------------------------------ Zustand pro Frame
    private static ChatComponent current;
    private static GuiGraphicsExtractor graphics;
    private static boolean drawing, layout, focused;
    private static GuiMessage hovered;
    public static GuiMessage.Line currentLine, textLine;

    /** Eine Nachricht, wie sie im Chat steht (evtl. mehrere Zeilen, evtl. mehrfach). */
    private static final class Entry {
        final GuiMessage parent;
        final String text;
        final boolean mention;
        float alpha = 1f;
        int count = 1;
        int firstRow = -1, rows = 0, real = 0;

        Entry(GuiMessage parent, String text, boolean mention) {
            this.parent = parent;
            this.text = text;
            this.mention = mention;
        }
    }

    private static final List<GuiMessage.Line> rows = new ArrayList<>();
    private static final Map<GuiMessage.Line, Entry> entryOf = new IdentityHashMap<>();
    private static final Set<GuiMessage.Line> decoRows = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final Map<GuiMessage, String> textCache = new IdentityHashMap<>();
    private static final Set<GuiMessage> expanded = Collections.newSetFromMap(new IdentityHashMap<>());
    private static int layoutScroll;
    private static List<GuiMessage.Line> original;
    private static float maxRight, maxAlpha;

    private static final List<GuiMessage.Line> VIEW = new AbstractList<>() {
        @Override
        public GuiMessage.Line get(int i) {
            // Andere Mods (z. B. Smooth Scroll) fragen auch Zeilen außerhalb unseres Fensters ab:
            // darunter liegen die echten Zeilen, darüber gibt es nichts Neues.
            int k = i - layoutScroll;
            if (k >= 0 && k < rows.size()) return rows.get(k);
            List<GuiMessage.Line> o = original;
            if (k < 0 && o != null && i >= 0 && i < o.size()) return o.get(i);
            if (!rows.isEmpty()) return rows.get(Math.max(0, Math.min(rows.size() - 1, k)));
            if (o != null && !o.isEmpty()) return o.get(Math.max(0, Math.min(o.size() - 1, i)));
            throw new IndexOutOfBoundsException(i);
        }

        @Override
        public int size() {
            return layoutScroll + rows.size();
        }
    };

    // ------------------------------------------------------------------ Zustand des offenen Chats
    private static int filter = 0;
    private static int unread = 0;
    private static final int[][] chipRects = new int[4][];
    private static final List<Object[]> badgeRects = new ArrayList<>();
    private static int[] pillRect;
    private static int mouseX, mouseY;
    public static EditBox screenInput;
    private static boolean menuOpen;
    private static int menuX, menuY;
    private static GuiMessage menuMsg;
    private static final List<String> menuItems = new ArrayList<>();
    private static String menuCoords;

    // Fläche im geschlossenen Chat (weich nachgeführt)
    private static float sTop = Float.NaN, sRight, sAlpha;
    private static long sLast;

    public static boolean enabled() {
        return MeepConfig.modernChat;
    }

    public static boolean active() {
        return drawing && enabled();
    }

    // ------------------------------------------------------------------ Einstieg aus der Chat-Komponente

    public static void begin(ChatComponent chat, GuiGraphicsExtractor g, boolean fg, int ticks, int guiH) {
        current = chat;
        graphics = g;
        focused = fg;
        drawing = true;
        if (fg) badgeRects.clear();
        ensureFilter(chat);
        beginLayout(chat, fg, ticks, guiH);
    }

    public static void end() {
        drawing = false;
        graphics = null;
        layout = false;
    }

    public static void beginLayout(ChatComponent chat, boolean fg, int ticks, int guiH) {
        current = chat;
        focused = fg;
        layout = enabled();
        if (layout) prepare(chat, fg, ticks);
    }

    public static void endLayout() {
        if (!drawing) layout = false;
    }

    /** Liste, die Vanilla beim Zeichnen statt der echten Zeilen bekommt. */
    public static List<GuiMessage.Line> view(List<GuiMessage.Line> original) {
        return layout && enabled() ? VIEW : original;
    }

    private static float timeAlpha(int ticks, int added) {
        double d = (ticks - added) / 200.0;
        d = (1.0 - d) * 10.0;
        d = Math.max(0, Math.min(1, d));
        return (float) (d * d);
    }

    private static void prepare(ChatComponent chat, boolean fg, int ticks) {
        ChatComponentAccessor acc = (ChatComponentAccessor) chat;
        List<GuiMessage.Line> lines = acc.meep$lines();
        int scroll = acc.meep$scroll();
        int perPage = chat.getLinesPerPage();
        int limit = fg ? perPage : (MeepConfig.chatShort ? Math.min(CLOSED_LINES, perPage) : perPage);
        original = lines;
        rows.clear();
        entryOf.clear();
        decoRows.clear();
        layoutScroll = scroll;
        maxRight = 0;
        maxAlpha = 0;
        if (textCache.size() > 6000) textCache.clear();
        Font font = Minecraft.getInstance().font;

        int size = lines.size();
        int cap = scroll + Math.max(perPage * 8, 80);
        int j = scroll;
        Entry prev = null;
        while (j < size && j < cap && rows.size() < limit) {
            GuiMessage p = lines.get(j).parent();
            int k = j;
            while (k < size && lines.get(k).parent() == p) k++;
            float alpha = fg ? 1f : timeAlpha(ticks, p.addedTime());
            if (alpha <= 1e-5f) break;
            String text = textCache.computeIfAbsent(p, m -> m.content().getString());
            if (MeepConfig.chatGroup && prev != null && prev.text.equals(text) && !text.isBlank()
                    && !(fg && expanded.contains(prev.parent))) {
                prev.count++;
                j = k;
                continue;
            }
            Entry e = new Entry(p, text, MeepConfig.chatMentions && isMention(text));
            e.alpha = alpha;
            for (int m = j; m < k && rows.size() < limit; m++) {
                GuiMessage.Line l = lines.get(m);
                boolean deco = isDeco(l);
                if (!fg && MeepConfig.chatHideDividers && deco) continue;
                if (e.firstRow < 0) e.firstRow = rows.size();
                entryOf.put(l, e);
                if (deco) decoRows.add(l);
                rows.add(l);
                e.rows++;
                if (!deco) {
                    e.real++;
                    float[] ext = extent(font, l);
                    if (ext != null) maxRight = Math.max(maxRight, ext[1]);
                }
            }
            if (e.real > 0) prev = e;
            if (e.rows > 0) {
                maxAlpha = Math.max(maxAlpha, alpha);
            }
            j = k;
        }
        // Platz für „×N“
        for (Map.Entry<GuiMessage.Line, Entry> me : entryOf.entrySet()) {
            Entry e = me.getValue();
            if (e.count > 1 && rowIndex(me.getKey()) == e.firstRow) {
                float[] ext = extent(font, me.getKey());
                float r = (ext == null ? 0 : ext[1]) + 4 + badgeWidth(font, e.count);
                maxRight = Math.max(maxRight, r);
            }
        }
    }

    private static int badgeWidth(Font font, int count) {
        return font.width("×" + count) + 6;
    }

    /** Zeile ohne Buchstaben/Ziffern (Leerzeile, ───, ====, ✦✦✦ …). */
    private static boolean isDeco(GuiMessage.Line line) {
        StringBuilder sb = new StringBuilder();
        line.content().accept((i, st, cp) -> {
            sb.appendCodePoint(cp);
            return true;
        });
        return sb.codePoints().noneMatch(Character::isLetterOrDigit);
    }

    private static boolean isMention(String text) {
        String name;
        try {
            name = Minecraft.getInstance().getUser().getName();
        } catch (Throwable t) {
            return false;
        }
        if (name == null || name.isEmpty()) return false;
        String low = text.toLowerCase(Locale.ROOT), n = name.toLowerCase(Locale.ROOT);
        if (low.contains("@" + n)) return true;
        int sep = -1;
        for (String s : new String[]{"» ", ": ", "> "}) {
            int i = low.indexOf(s);
            if (i >= 0 && (sep < 0 || i < sep)) sep = i;
        }
        return sep >= 0 && low.indexOf(n, sep) >= 0;
    }

    // ------------------------------------------------------------------ Zeichnen

    /** Rundes Rechteck mit Kommastellen (über die Pose). */
    public static void round(GuiGraphicsExtractor g, Identifier sprite, float x0, float y0, float x1, float y1, int argb) {
        float w = x1 - x0, h = y1 - y0;
        if (w <= 0.5f || h <= 0.5f || (argb >>> 24) == 0) return;
        int iw = Math.max(6, (int) Math.ceil(w)), ih = Math.max(6, (int) Math.ceil(h));
        g.pose().pushMatrix();
        g.pose().translate(x0, y0);
        g.pose().scale(w / iw, h / ih);
        g.blitSprite(RenderPipelines.GUI_TEXTURED, sprite, 0, 0, iw, ih, argb);
        g.pose().popMatrix();
    }

    private static int argb(int rgb, float a) {
        int al = Math.max(0, Math.min(255, Math.round(a * 255)));
        return (al << 24) | (rgb & 0xffffff);
    }

    /** Eine gemeinsame Fläche hinter dem geschlossenen Chat; wird vor den Zeilen gezeichnet. */
    public static void surface(int guiH) {
        if (!active() || focused || graphics == null || current == null) return;
        ChatComponentAccessor acc = (ChatComponentAccessor) current;
        float s = (float) acc.meep$scale();
        int lh = acc.meep$lineHeight();
        int bottom = (int) Math.floor((guiH - 40) / s);
        float tTop = bottom - rows.size() * lh, tRight = maxRight + 4;
        float bg;
        try {
            bg = Minecraft.getInstance().options.textBackgroundOpacity().get().floatValue();
        } catch (Throwable t) {
            bg = 0.5f;
        }
        float tAlpha = rows.isEmpty() ? 0 : Math.min(1f, maxAlpha * bg * 1.1f);
        long now = System.currentTimeMillis();
        float k = sLast == 0 ? 1 : Math.min(1f, (now - sLast) / 1000f * 14f);
        sLast = now;
        if (Float.isNaN(sTop) || sAlpha < 0.01f) {
            sTop = tTop;
            sRight = tRight;
        } else {
            sTop += (tTop - sTop) * k;
            sRight += (tRight - sRight) * k;
        }
        sAlpha += (tAlpha - sAlpha) * Math.min(1f, k * 1.5f);
        if (rows.isEmpty() && sAlpha < 0.02f) return;
        round(graphics, ROUND, -4, sTop - 1, Math.max(8, sRight), bottom + 1, argb(GLASS, sAlpha));
    }

    /**
     * Hintergrund einer Zeile. Vanilla zeichnet hier sonst einen schwarzen Balken.
     * true = Vanilla zeichnet nichts.
     */
    public static boolean lineBackground(GuiMessage.Line line, int x0, int y0, int x1, int y1, int color) {
        if (!active() || graphics == null || current == null || line == null) return false;
        Entry e = entryOf.get(line);
        if (e == null) return true;
        int row = rowIndex(line);
        if (row != e.firstRow) return true;
        int lh = y1 - y0;
        int localW = x1 - 8;
        float top = y1 - e.rows * lh;
        Theme.Accent a = Theme.accent();
        if (e.mention) {
            float right = focused ? localW + 3 : Math.min(localW + 4, maxRight + 3);
            round(graphics, ROUND, -3, top + 0.5f, right, y1 - 0.5f, argb(a.c1(), 0.16f * e.alpha));
            graphics.fill(-4, (int) top + 1, -2, y1 - 1, argb(a.c1(), 0.9f * e.alpha));
        }
        if (focused && (line.parent() == hovered || (menuOpen && line.parent() == menuMsg))) {
            round(graphics, ROUND, -3, top + 0.5f, localW + 3, y1 - 0.5f, 0x16ffffff);
            Font font = Minecraft.getInstance().font;
            String ts = time(line.parent());
            if (ts != null) {
                int tw = font.width(ts);
                if (font.width(line.content()) + tw + 8 + (e.count > 1 ? badgeWidth(font, e.count) + 4 : 0) < localW)
                    graphics.text(font, ts, localW - tw, y1 - lh + (lh - 8) / 2 + 1, argb(DIM, 1f), false);
            }
        }
        return true;
    }

    private static int rowIndex(GuiMessage.Line line) {
        for (int i = 0; i < rows.size(); i++) if (rows.get(i) == line) return i;
        return -1;
    }

    /** Textdeckkraft: Trennlinien im offenen Chat gedimmt. */
    public static float textAlpha(GuiMessage.Line line, float a) {
        if (!active() || line == null) return a;
        return decoRows.contains(line) ? a * (focused ? 0.4f : 1f) : a;
    }

    /** Nach dem Text einer Zeile: „×N“-Badge. */
    public static void afterText(GuiMessage.Line line, int y, float alpha) {
        if (!active() || graphics == null || line == null) return;
        Entry e = entryOf.get(line);
        if (e == null || e.count < 2 || rowIndex(line) != e.firstRow) return;
        Font font = Minecraft.getInstance().font;
        float[] ext = extent(font, line);
        int x = (int) Math.ceil(ext == null ? 0 : ext[1]) + 4;
        String t = "×" + e.count;
        int bw = badgeWidth(font, e.count);
        boolean open = expanded.contains(e.parent);
        round(graphics, ROUND, x, y - 1, x + bw, y + 9, argb(open ? Theme.accent().c1() : 0xffffff, (open ? 0.3f : 0.16f) * alpha));
        graphics.text(font, t, x + 3, y, argb(0xd0d7de, alpha), false);
        if (focused && current != null) {
            float s = (float) ((ChatComponentAccessor) current).meep$scale();
            badgeRects.add(new Object[]{e.parent, new float[]{(x + 4) * s, (y - 1) * s, bw * s, 10 * s}});
        }
    }

    /** Sichtbare Ausdehnung einer Zeile ohne führende/abschließende Leerzeichen; null = leer. */
    private static float[] extent(Font font, GuiMessage.Line line) {
        FormattedCharSequence seq = line.content();
        List<Integer> cps = new ArrayList<>();
        seq.accept((i, st, cp) -> {
            cps.add(cp);
            return true;
        });
        int first = -1, last = -1;
        for (int i = 0; i < cps.size(); i++) {
            int cp = cps.get(i);
            if (!Character.isWhitespace(cp) && cp != 0x2800) {
                if (first < 0) first = i;
                last = i;
            }
        }
        if (first < 0) return null;
        return new float[]{prefixWidth(font, seq, first), prefixWidth(font, seq, last + 1)};
    }

    private static float prefixWidth(Font font, FormattedCharSequence seq, int count) {
        if (count <= 0) return 0;
        FormattedCharSequence pre = sink -> {
            int[] n = {0};
            return seq.accept((i, st, cp) -> n[0]++ < count ? sink.accept(i, st, cp) : false);
        };
        return font.width(pre);
    }

    private static String time(GuiMessage msg) {
        try {
            int now = Minecraft.getInstance().gui.hud.getGuiTicks();
            long ms = (long) (now - msg.addedTime()) * 50L;
            return de.lordmeep.meep.ui.Fmt.time(LocalTime.now().minusNanos(ms * 1_000_000L));
        } catch (Throwable t) {
            return null;
        }
    }

    public static int scrollbarColor(int vanilla) {
        if (!active() || !focused) return vanilla;
        boolean fresh = (vanilla & 0xffffff) == 0xCC3333;
        return fresh ? argb(Theme.accent().c1(), 0.9f) : 0x55ffffff;
    }

    public static void onMessage(ChatComponent chat, GuiMessage msg) {
        try {
            if (chat.isChatFocused() && ((ChatComponentAccessor) chat).meep$scroll() > 0 && passes(msg)) unread++;
        } catch (Throwable ignored) {
        }
    }

    private static boolean passes(GuiMessage m) {
        String text = m.content().getString();
        if (!MeepConfig.chatHidden.isEmpty() && MeepConfig.chatHidden.contains(pattern(text))) return false;
        if (searchMode && !query.isBlank() && !text.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))) return false;
        if (filter == 0) return true;
        if (filter == 1) return m.source() == GuiMessageSource.PLAYER;
        if (filter == 2) return m.source() != GuiMessageSource.PLAYER;
        return isMention(text);
    }

    // ------------------------------------------------------------------ Ausblenden & Suche

    /** Muster einer Nachricht: Zahlen werden zu #, damit „in 10 seconds“ und „in 5 seconds“ gleich sind. */
    public static String pattern(String text) {
        return text.replaceAll("\\d+", "#").replaceAll("\\s+", " ").strip().toLowerCase(Locale.ROOT);
    }

    private static boolean filterInstalled, filterDirty;
    private static boolean searchMode;
    private static String query = "", savedInput = "";
    private static int searchCount;

    /** Filter neu anwenden (nach Änderung von Regeln, Filter oder Suche). */
    public static void refilter() {
        filterDirty = true;
    }

    private static void ensureFilter(ChatComponent chat) {
        boolean want = enabled();
        if (!filterInstalled || filterDirty) {
            filterInstalled = true;
            filterDirty = false;
            chat.setVisibleMessageFilter(want ? ModernChat::passes : m -> true);
            de.lordmeep.meep.MeepOS.debug("Chat filter applied (filter=" + filter + ", hidden rules=" + MeepConfig.chatHidden.size() + ", search=" + searchMode + ")");
        }
    }

    public static boolean searching() {
        return searchMode && enabled();
    }

    private static void enterSearch(ChatScreen screen, EditBox input) {
        searchMode = true;
        savedInput = input == null ? "" : input.getValue();
        if (input != null) input.setValue("");
        query = "";
        countResults();
        refilter();
    }

    private static void exitSearch(EditBox input, GuiMessage jumpTo) {
        ChatComponent chat = Minecraft.getInstance().gui.hud.getChat();
        searchMode = false;
        query = "";
        if (input != null) input.setValue(savedInput);
        chat.setVisibleMessageFilter(ModernChat::passes);
        filterDirty = false;
        chat.resetChatScroll();
        if (jumpTo != null) {
            List<GuiMessage.Line> lines = ((ChatComponentAccessor) chat).meep$lines();
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).parent() == jumpTo) {
                    int target = Math.max(0, i - chat.getLinesPerPage() / 2);
                    if (target > 0) chat.scrollChat(target);
                    break;
                }
            }
        }
    }

    private static void countResults() {
        searchCount = 0;
        if (query.isBlank()) return;
        String q = query.toLowerCase(Locale.ROOT);
        GuiMessage last = null;
        for (GuiMessage.Line l : ((ChatComponentAccessor) Minecraft.getInstance().gui.hud.getChat()).meep$lines()) {
            if (l.parent() == last) continue;
            last = l.parent();
            if (textCache.computeIfAbsent(last, m -> m.content().getString()).toLowerCase(Locale.ROOT).contains(q)) searchCount++;
        }
    }

    /** Tasten im offenen Chat. true = verbraucht. */
    public static boolean key(ChatScreen screen, EditBox input, net.minecraft.client.input.KeyEvent e) {
        if (!enabled()) return false;
        if (e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_F && e.hasControlDown()) {
            if (searchMode) exitSearch(input, null);
            else enterSearch(screen, input);
            return true;
        }
        if (!searchMode) return false;
        if (e.isEscape() || e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || e.key() == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER) {
            exitSearch(input, null);
            return true;
        }
        return false;
    }

    /** Anzahl Zeilen, die Vanilla maximal behält. */
    public static int historyLimit(int vanilla) {
        return MeepConfig.chatLongHistory ? Math.max(vanilla, 5000) : vanilla;
    }

    // ------------------------------------------------------------------ Offener Chat (ChatScreen)

    private record Geo(float s, int lw, int lh, int n, int bottomL, int x0, int x1, int y0, int y1) {}

    private static Geo geo(ChatComponent chat, int guiH) {
        ChatComponentAccessor acc = (ChatComponentAccessor) chat;
        float s = (float) acc.meep$scale();
        int lw = (int) Math.ceil(acc.meep$width() / s);
        int lh = acc.meep$lineHeight();
        int n = rows.size();
        int per = chat.getLinesPerPage();
        int bottomL = (int) Math.floor((guiH - 40) / s);
        int x0 = Math.max(1, Math.round(2 * s) - 1);
        int x1 = Math.round((lw + 14) * s);
        int y1 = Math.round(bottomL * s) + 3;
        // immer volle Höhe, damit Filter und Fläche beim Filtern nicht springen
        int y0 = Math.round((bottomL - Math.max(per, 1) * lh) * s) - 4;
        return new Geo(s, lw, lh, n, bottomL, x0, x1, y0, y1);
    }

    public static void screenBegin(ChatScreen screen, GuiGraphicsExtractor g, int mx, int my) {
        hovered = null;
        pillRect = null;
        mouseX = mx;
        mouseY = my;
        Minecraft mc = Minecraft.getInstance();
        ChatComponent chat = mc.gui.hud.getChat();
        if (!enabled()) {
            searchMode = false;
            ensureFilter(chat);
            return;
        }
        ChatComponentAccessor acc = (ChatComponentAccessor) chat;
        if (searchMode && screenInput != null && !screenInput.getValue().equals(query)) {
            query = screenInput.getValue();
            countResults();
            chat.setVisibleMessageFilter(ModernChat::passes);
            filterDirty = false;
            chat.resetChatScroll();
        }
        ensureFilter(chat);
        if (acc.meep$scroll() == 0) unread = 0;
        // gleich hier ausrechnen, damit Fläche und Zeilen im selben Frame zusammenpassen
        prepare(chat, true, mc.gui.hud.getGuiTicks());
        Geo geo = geo(chat, screen.height);
        Font font = mc.font;

        round(g, ROUND, geo.x0, geo.y0, geo.x1, geo.y1, argb(GLASS, 0.66f));
        filterChips(g, font, geo);
        if (dragging) {
            int[] z = scrollZone(chat, geo);
            if (z != null && mc.mouseHandler.isLeftPressed()) scrollTo(chat, z, my);
            else dragging = false;
        }
        if (geo.n == 0) {
            String empty = filter == 0 ? "No messages yet" : filter == 1 ? "No player messages" : filter == 2 ? "No server messages" : "Nobody mentioned you yet";
            g.text(font, empty, geo.x0 + 6, geo.y1 - 12, argb(0x6e7681, 1f), false);
        }

        if (!menuOpen) {
            float lx = mx / geo.s - 4, ly = my / geo.s;
            if (lx >= -4 && lx <= geo.lw + 4 && ly < geo.bottomL && ly >= geo.bottomL - geo.n * geo.lh) {
                int row = (int) ((geo.bottomL - ly) / geo.lh);
                if (row >= 0 && row < rows.size()) hovered = rows.get(row).parent();
            }
        }
    }

    private static int[] sendRect;

    /** Eingabefeld: ruhig, ohne Akzentrahmen; rechts ein Senden-Knopf. */
    public static boolean inputBackground(ChatScreen screen, GuiGraphicsExtractor g, EditBox input) {
        if (!enabled()) return false;
        int w = screen.width, h = screen.height;
        round(g, ROUND, 2, h - 15, w - 2, h - 1, argb(GLASS, 0.78f));
        round(g, RING, 2, h - 15, w - 2, h - 1, searchMode ? argb(Theme.accent().c1(), 0.45f) : 0x1affffff);
        String value = input == null ? "" : input.getValue();
        if (searchMode) {
            if (value.isEmpty()) g.text(Minecraft.getInstance().font, "Search the whole chat history…", 5, h - 12, 0xff6e7681, false);
            sendRect = null;
            return true;
        }
        boolean has = !value.isBlank();
        int bx = w - 16, by = h - 13;
        boolean hov = !menuOpen && mouseX >= bx && mouseX < bx + 12 && mouseY >= by && mouseY < by + 10;
        if (has && hov) round(g, ROUND, bx, by, bx + 12, by + 10, 0x24ffffff);
        int c = has ? (hov ? 0xffffffff : 0xffc9d1d9) : 0x40ffffff;
        g.pose().pushMatrix();
        g.pose().translate(bx + 2.5f, by + 1.5f);
        g.pose().scale(7f / 40f, 7f / 40f);
        g.blitSprite(RenderPipelines.GUI_TEXTURED, SEND, 0, 0, 40, 40, c);
        g.pose().popMatrix();
        sendRect = has ? new int[]{bx, by, 12, 10} : null;
        return true;
    }

    /** Filter oben links über dem Chatfenster. */
    private static void filterChips(GuiGraphicsExtractor g, Font font, Geo geo) {
        Theme.Accent a = Theme.accent();
        int x = geo.x0, y = geo.y0 - 13;
        for (int i = 0; i < FILTERS.length; i++) {
            int cw = font.width(FILTERS[i]) + 10;
            boolean sel = filter == i;
            boolean hov = !menuOpen && mouseX >= x && mouseX < x + cw && mouseY >= y && mouseY < y + 11;
            round(g, ROUND, x, y, x + cw, y + 11, sel ? argb(a.c1(), 0.28f) : argb(GLASS, hov ? 0.8f : 0.6f));
            if (sel) round(g, RING, x, y, x + cw, y + 11, argb(a.c1(), 0.55f));
            g.text(font, FILTERS[i], x + 5, y + 2, sel ? 0xffffffff : hov ? 0xffe6edf3 : 0xffaeb6bf, false);
            chipRects[i] = new int[]{x, y, cw, 11};
            x += cw + 3;
        }
        if (searchMode) {
            String t = query.isBlank() ? "Search chat · Esc to close" : searchCount + (searchCount == 1 ? " result" : " results") + " · Esc to close";
            int cw = font.width(t) + 12;
            x += 6;
            round(g, ROUND, x, y, x + cw, y + 11, argb(a.c1(), 0.85f));
            g.text(font, t, x + 6, y + 2, argb(a.onAccent(), 1f), false);
        }
    }

    // ------------------------------------------------------------------ Scrollleiste ziehen
    private static boolean dragging;

    private static int[] scrollZone(ChatComponent chat, Geo geo) {
        ChatComponentAccessor acc = (ChatComponentAccessor) chat;
        int per = chat.getLinesPerPage();
        if (acc.meep$lines().size() <= per) return null;
        int x0 = Math.round((geo.lw + 6) * geo.s) - 2, x1 = Math.round((geo.lw + 12) * geo.s) + 2;
        int y0 = Math.round((geo.bottomL - per * geo.lh) * geo.s), y1 = Math.round(geo.bottomL * geo.s);
        return new int[]{x0, y0, x1 - x0, y1 - y0};
    }

    private static void scrollTo(ChatComponent chat, int[] z, double my) {
        ChatComponentAccessor acc = (ChatComponentAccessor) chat;
        int max = Math.max(0, acc.meep$lines().size() - chat.getLinesPerPage());
        double frac = (z[1] + z[3] - my) / Math.max(1.0, z[3]);
        frac = Math.max(0, Math.min(1, frac));
        int target = (int) Math.round(frac * max);
        int d = target - acc.meep$scroll();
        if (d != 0) chat.scrollChat(d);
        if (target == 0) unread = 0;
    }

    public static void screenEnd(ChatScreen screen, GuiGraphicsExtractor g, int mx, int my) {
        if (!enabled()) return;
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        ChatComponent chat = mc.gui.hud.getChat();
        ChatComponentAccessor acc = (ChatComponentAccessor) chat;
        Geo geo = geo(chat, screen.height);
        Theme.Accent a = Theme.accent();

        if (unread > 0 && acc.meep$scroll() > 0) {
            String t = unread + (unread == 1 ? " new message" : " new messages") + "  ↓";
            int w = font.width(t) + 14, h = 12;
            int x = (geo.x0 + geo.x1) / 2 - w / 2, y = geo.y1 - h - 4;
            boolean hov = !menuOpen && mx >= x && mx < x + w && my >= y && my < y + h;
            g.nextStratum();
            round(g, ROUND, x, y, x + w, y + h, argb(hov ? a.c2() : a.c1(), 0.95f));
            g.text(font, t, x + 7, y + 2, argb(a.onAccent(), 1f), false);
            pillRect = new int[]{x, y, w, h};
        }

        if (menuOpen) {
            int w = 0;
            for (String it : menuItems) w = Math.max(w, font.width(it));
            w += 16;
            int h = menuItems.size() * 12 + 6;
            int x = Math.min(menuX, screen.width - w - 2), y = Math.min(menuY, screen.height - h - 2);
            menuX = x;
            menuY = y;
            g.nextStratum();
            round(g, ROUND, x, y, x + w, y + h, argb(CARD, 0.97f));
            round(g, RING, x, y, x + w, y + h, 0x24ffffff);
            for (int i = 0; i < menuItems.size(); i++) {
                int ry = y + 3 + i * 12;
                boolean hov = mx >= x && mx < x + w && my >= ry && my < ry + 12;
                if (hov) round(g, ROUND, x + 2, ry, x + w - 2, ry + 12, argb(a.c1(), 0.18f));
                g.text(font, menuItems.get(i), x + 8, ry + 2, hov ? 0xffffffff : 0xffc9d1d9, false);
            }
        }
    }

    /** Klicks im offenen Chat. true = verbraucht. */
    public static boolean click(ChatScreen screen, double mx, double my, int button) {
        if (!enabled()) return false;
        Minecraft mc = Minecraft.getInstance();
        ChatComponent chat = mc.gui.hud.getChat();
        if (menuOpen) {
            Font font = mc.font;
            int w = 0;
            for (String it : menuItems) w = Math.max(w, font.width(it));
            w += 16;
            for (int i = 0; i < menuItems.size(); i++) {
                int ry = menuY + 3 + i * 12;
                if (mx >= menuX && mx < menuX + w && my >= ry && my < ry + 12) {
                    String it = menuItems.get(i);
                    if (menuMsg != null) {
                        String text = menuMsg.content().getString();
                        if (it.startsWith("Copy message")) mc.keyboardHandler.setClipboard(text);
                        else if (it.startsWith("Copy coordinates") && menuCoords != null) mc.keyboardHandler.setClipboard(menuCoords);
                        else if (it.startsWith("Save coordinates") && menuCoords != null) {
                            String[] c = menuCoords.split(" ");
                            try {
                                int x = (int) Math.floor(Double.parseDouble(c[0])), y = (int) Math.floor(Double.parseDouble(c[1])), z = (int) Math.floor(Double.parseDouble(c[2]));
                                String note = text.length() > 120 ? text.substring(0, 117) + "…" : text;
                                if (de.lordmeep.meep.data.QuickNotes.addWaypoint(note + " #chat", x, y, z, null))
                                    de.lordmeep.meep.screen.MeepToast.show("pin-note", "Saved to Meep Notes", x + " " + y + " " + z + " · Waypoints");
                            } catch (Exception ignored) {
                            }
                        } else if (it.startsWith("Hide messages")) {
                            String pat = pattern(text);
                            if (!pat.isBlank() && !MeepConfig.chatHidden.contains(pat)) {
                                MeepConfig.chatHidden.add(pat);
                                MeepConfig.save();
                                refilter();
                                de.lordmeep.meep.screen.MeepToast.show("eye-off", "Messages hidden", "Undo in Settings › MeepOS › Chat");
                            }
                        } else if (it.startsWith("Jump to message")) {
                            closeMenu();
                            exitSearch(screenInput, menuMsg);
                            return true;
                        }
                    }
                    break;
                }
            }
            closeMenu();
            return true;
        }
        if (button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT && hovered != null) {
            menuMsg = hovered;
            menuItems.clear();
            menuItems.add("Copy message");
            Matcher m = COORDS.matcher(hovered.content().getString());
            menuCoords = m.find() ? m.group(1) + " " + m.group(2) + " " + m.group(3) : null;
            if (menuCoords != null) {
                menuItems.add("Copy coordinates");
                if (QuickNotesAvailable()) menuItems.add("Save coordinates to Meep Notes");
            }
            menuItems.add("Hide messages like this");
            if (searchMode) menuItems.add(0, "Jump to message");
            menuX = (int) mx + 2;
            menuY = (int) my + 2;
            menuOpen = true;
            return true;
        }
        if (button != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (sendRect != null && mx >= sendRect[0] && mx < sendRect[0] + sendRect[2] && my >= sendRect[1] && my < sendRect[1] + sendRect[3]) {
            screen.keyPressed(new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN, 0, 0));
            return true;
        }
        int[] z = scrollZone(chat, geo(chat, screen.height));
        if (z != null && mx >= z[0] && mx < z[0] + z[2] && my >= z[1] && my < z[1] + z[3]) {
            dragging = true;
            scrollTo(chat, z, my);
            return true;
        }
        for (int i = 0; i < chipRects.length; i++) {
            int[] r = chipRects[i];
            if (r != null && mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                setFilter(chat, i);
                return true;
            }
        }
        for (Object[] b : badgeRects) {
            float[] r = (float[]) b[1];
            if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                GuiMessage p = (GuiMessage) b[0];
                if (!expanded.remove(p)) expanded.add(p);
                return true;
            }
        }
        if (pillRect != null && mx >= pillRect[0] && mx < pillRect[0] + pillRect[2] && my >= pillRect[1] && my < pillRect[1] + pillRect[3]) {
            chat.resetChatScroll();
            unread = 0;
            return true;
        }
        return false;
    }

    private static void setFilter(ChatComponent chat, int f) {
        if (filter == f) return;
        filter = f;
        unread = 0;
        chat.setVisibleMessageFilter(ModernChat::passes);
        chat.resetChatScroll();
    }

    /** Chat wurde geschlossen: Suche beenden, damit der normale Chat wieder alles zeigt. */
    public static void chatClosed(EditBox input) {
        if (searchMode) {
            searchMode = false;
            query = "";
            filterDirty = true;
        }
    }

    public static void closeMenu() {
        dragging = false;
        menuOpen = false;
        menuMsg = null;
    }

    private static boolean QuickNotesAvailable() {
        return de.lordmeep.meep.data.QuickNotes.here() != null;
    }

    public static boolean isChat(Object screen) {
        return enabled() && screen instanceof ChatScreen;
    }

    public static int card(float a) {
        return argb(CARD, a);
    }
}
