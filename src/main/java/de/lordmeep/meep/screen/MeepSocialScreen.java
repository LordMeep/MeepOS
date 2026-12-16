package de.lordmeep.meep.screen;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.awt.Shape;
import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import de.lordmeep.meep.ui.Fonts;
import de.lordmeep.meep.ui.Frame;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Theme;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.social.PlayerEntry;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.gui.screens.social.SocialInteractionsScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Spieler-Menü (Taste P) im Meep-Stil: dieselben Funktionen wie Vanilla – Chat ausblenden, blockieren (über das
 * Microsoft-Konto) und melden –, aber klar beschriftet. Wer in dieser Sitzung gegangen ist, steht gedimmt darunter.
 */
public class MeepSocialScreen extends MeepScreen {

    private enum Tab { ALL, HIDDEN, BLOCKED }

    private record Player(UUID id, String name, java.util.function.Supplier<PlayerSkin> skin, boolean online, boolean chatReportable) {
    }

    private record Face(java.util.function.Supplier<PlayerSkin> skin, double x, double y, double size) {
    }

    private final Screen parent;
    private final TextField search = new TextField("", "Search players…", 32);
    private Tab tab = Tab.ALL;
    private double scroll;
    private final List<Face> faces = new ArrayList<>();
    private double[] listClip;

    private static final double W = 760, H = 600, ROW = 58;

    public MeepSocialScreen(Screen parent) {
        super("Players");
        this.parent = parent;
        fields.put("f:search", search);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected Collection<TextField> visibleFields() {
        return List.of(search);
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        scroll = 0;
        markDirty();
    }

    @Override
    protected String redrawKey() {
        ClientPacketListener c = minecraft.getConnection();
        if (c == null) return "";
        PlayerSocialManager sm = minecraft.getPlayerSocialManager();
        return c.getOnlinePlayerIds().size() + "|" + c.getSeenPlayers().size() + "|" + sm.getHiddenPlayers().size();
    }

    // ------------------------------------------------------------------ Daten

    /** Online zuerst (alphabetisch), dann wer in dieser Sitzung gegangen ist */
    private List<Player> players() {
        Map<UUID, Player> out = new LinkedHashMap<>();
        ClientPacketListener c = minecraft.getConnection();
        if (c == null) return List.of();
        List<Player> on = new ArrayList<>(), off = new ArrayList<>();
        for (UUID id : c.getOnlinePlayerIds()) {
            PlayerInfo pi = c.getPlayerInfo(id);
            if (pi == null) continue;
            on.add(new Player(id, pi.getProfile().name(), pi::getSkin, true, pi.hasVerifiableChat()));
        }
        for (var e : c.getSeenPlayers().entrySet()) {
            if (c.getPlayerInfo(e.getKey()) != null) continue;
            PlayerInfo pi = e.getValue();
            off.add(new Player(e.getKey(), pi.getProfile().name(), pi::getSkin, false, pi.hasVerifiableChat()));
        }
        UUID me = minecraft.player == null ? null : minecraft.player.getUUID();
        on.sort((a, b) -> a.id.equals(me) ? -1 : b.id.equals(me) ? 1 : a.name.compareToIgnoreCase(b.name));
        off.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        for (Player p : on) out.put(p.id, p);
        for (Player p : off) out.putIfAbsent(p.id, p);
        return new ArrayList<>(out.values());
    }

    private boolean isMe(Player p) {
        return minecraft.player != null && p.id.equals(minecraft.player.getUUID());
    }

    private List<Player> filtered(List<Player> all, Tab t) {
        PlayerSocialManager sm = minecraft.getPlayerSocialManager();
        String q = search.text.trim().toLowerCase(Locale.ROOT);
        List<Player> out = new ArrayList<>();
        for (Player p : all) {
            if (t == Tab.HIDDEN && !sm.isHidden(p.id)) continue;
            if (t == Tab.BLOCKED && !sm.isBlocked(p.id)) continue;
            if (!q.isEmpty() && !p.name.toLowerCase(Locale.ROOT).contains(q)) continue;
            out.add(p);
        }
        return out;
    }

    // ------------------------------------------------------------------ Zeichnen

    @Override
    protected void draw(Ui u) {
        faces.clear();
        Theme.Accent a = Theme.accent();
        int acc = lighten(a.c1());
        double vw = u.f.vw, vh = u.f.vh;
        double x = (vw - W) / 2, y = (vh - H) / 2;
        u.g.setPaint(c(0x05080c, 0.45f));
        u.g.fill(new Rectangle2D.Double(0, 0, vw, vh));
        u.hit("soc:backdrop", 0, 0, vw, vh, 0);
        u.shadow(x, y + 12, W, H, 20, 0.55f, 0x000000);
        u.rr(x, y, W, H, 20, c(0x0c1017, 0.95f));
        u.strokeRr(x, y, W, H, 20, c(0xffffff, 0.10f));
        u.hit("soc:panel", x, y, W, H, 20);

        List<Player> all = players();
        PlayerSocialManager sm = minecraft.getPlayerSocialManager();
        int online = 0;
        for (Player p : all) if (p.online) online++;

        // Kopf
        double hx = x + 26, hy = y + 24;
        u.rr(hx, hy, 44, 44, 13, Ui.lg(hx, hy, hx + 44, hy + 44, Ui.alpha(a.c1(), 0.25f), Ui.alpha(a.c2(), 0.25f)));
        u.drawIcon("people", hx + 11, hy + 11, 22, c(acc), 2f);
        u.text("Players", hx + 58, hy + 1, Fonts.display(21), c(TEXT_BRIGHT));
        String where = minecraft.getCurrentServer() != null ? minecraft.getCurrentServer().name
                : minecraft.hasSingleplayerServer() ? "This world" : "This server";
        int left = all.size() - online;
        String sub = where + " · " + online + " online" + (left > 0 ? " · " + left + " left this session" : "");
        u.rr(hx + 58, hy + 33, 7, 7, 3.5, c(0x56d364));
        u.text(u.fit(sub, Fonts.inter(Fonts.REGULAR, 12.5f), W - 200), hx + 71, hy + 27, Fonts.inter(Fonts.REGULAR, 12.5f), c(0x9aa4ae));
        iconBtn(u, "soc:close", "close", x + W - 26 - 34, hy + 2);

        // Tabs + Suche
        double ty = y + 92;
        double tx = x + 30;
        u.rr(x + 26, ty, tabsWidth(u, all, sm) + 8, 42, 12, c(0xffffff, 0.04f));
        u.strokeRr(x + 26, ty, tabsWidth(u, all, sm) + 8, 42, 12, c(0xffffff, 0.07f));
        for (Tab t : Tab.values()) {
            String label = tabLabel(t);
            int n = filteredCount(all, t, sm);
            Font tf = Fonts.inter(Fonts.SEMIBOLD, 13);
            Font cf = Fonts.inter(Fonts.BOLD, 11);
            String cnt = Integer.toString(n);
            double tw = u.width(label, tf) + 14 + u.width(cnt, cf) + 14 + 28;
            String id = "soc:tab:" + t.name();
            float hp = u.hp(id);
            boolean on = t == tab;
            if (on) {
                u.rr(tx, ty + 4, tw, 34, 9, c(a.c1(), 0.18f));
                u.strokeRr(tx, ty + 4, tw, 34, 9, c(acc, 0.45f));
            } else if (hp > 0) u.rr(tx, ty + 4, tw, 34, 9, c(0xffffff, 0.05f * hp));
            u.textMid(label, tx + 14, ty + 21, tf, c(on ? TEXT_BRIGHT : 0x9aa4ae));
            double bx = tx + 14 + u.width(label, tf) + 8;
            u.rr(bx, ty + 13, u.width(cnt, cf) + 14, 17, 8.5, c(0xffffff, 0.08f));
            u.textMid(cnt, bx + 7, ty + 21.5, cf, c(0xc9d1d9));
            u.hit(id, tx, ty + 4, tw, 34, 9);
            tx += tw + 4;
        }
        double sx = x + 26 + tabsWidth(u, all, sm) + 18, sw = x + W - 26 - sx;
        u.textField("f:search", sx, ty + 1, sw, 40, search, Fonts.inter(Fonts.MEDIUM, 13), null, 0, 38);
        u.drawIcon("search", sx + 13, ty + 13, 15, c(MUTED), 2.2f);

        // Liste
        double ly = ty + 56, lh = y + H - 64 - ly;
        listClip = new double[]{x + 14, ly, W - 28, lh};
        List<Player> shown = filtered(all, tab);
        double content = 0;
        List<Object> items = new ArrayList<>(); // String = Abschnitt, Player = Zeile
        if (tab == Tab.ALL) {
            List<Player> on = new ArrayList<>(), off = new ArrayList<>();
            for (Player p : shown) (p.online ? on : off).add(p);
            if (!on.isEmpty()) items.add("ONLINE · " + on.size());
            items.addAll(on);
            if (!off.isEmpty()) items.add("LEFT THIS SESSION · " + off.size());
            items.addAll(off);
        } else items.addAll(shown);
        for (Object o : items) content += o instanceof String ? 30 : ROW + 4;
        double max = Math.max(0, content - lh);
        scroll = u.scrollFor("soclist", scroll);
        scroll = Math.max(0, Math.min(max, scroll));
        Shape keep = u.g.getClip();
        Rectangle2D view = new Rectangle2D.Double(x + 14, ly, W - 28, lh);
        u.g.clip(view);
        double sk = u.g.getTransform().getScaleY();
        double cy = ly - (sk > 0 ? Math.round(scroll * sk) / sk : scroll);
        String hv = u.f.hover;
        for (int i = 0; i < items.size(); i++) {
            Object o = items.get(i);
            if (o instanceof String sec) {
                if (cy + 30 > ly && cy < ly + lh) u.text(sec, x + 38, cy + 10, Fonts.inter(Fonts.BOLD, 10.5f), c(0x8b949e));
                cy += 30;
                continue;
            }
            Player p = (Player) o;
            if (cy + ROW > ly && cy < ly + lh) row(u, p, i, x + 26, cy, W - 52, sm, hv, view, acc);
            cy += ROW + 4;
        }
        u.g.setClip(keep);
        if (items.isEmpty()) {
            String e = !search.text.isBlank() ? "No players match your search" : switch (tab) {
                case ALL -> "No other players here";
                case HIDDEN -> "You haven't hidden anyone's chat";
                case BLOCKED -> "No blocked players here";
            };
            Font ef = Fonts.inter(Fonts.MEDIUM, 13);
            u.textMid(e, x + W / 2 - u.width(e, ef) / 2, ly + 50, ef, c(MUTED));
        }
        if (max > 0) u.scrollbar("soclist", x + W - 18, ly + 2, lh - 4, content, scroll, max, 4, false);

        // Fuß: was die Knöpfe wirklich tun
        double fy = y + H - 50;
        u.rr(x + 26, fy - 10, W - 52, 1, 0, c(0xffffff, 0.07f));
        Font fb = Fonts.inter(Fonts.SEMIBOLD, 11.5f), fr = Fonts.inter(Fonts.REGULAR, 11.5f);
        String[][] notes = {{"Hide chat", " · only for you, on this server"}, {"Block", " · everywhere, with your Microsoft account"},
                {"Report", " · sends chat messages to Mojang"}};
        double fx = x + 26;
        for (String[] n : notes) {
            u.text(n[0], fx, fy + 4, fb, c(0xc9d1d9));
            fx += u.width(n[0], fb);
            u.text(n[1], fx, fy + 4, fr, c(0x8b949e));
            fx += u.width(n[1], fr) + 22;
        }
    }

    private static String tabLabel(Tab t) {
        return switch (t) {
            case ALL -> "All";
            case HIDDEN -> "Chat hidden";
            case BLOCKED -> "Blocked";
        };
    }

    private int filteredCount(List<Player> all, Tab t, PlayerSocialManager sm) {
        int n = 0;
        for (Player p : all) {
            if (t == Tab.HIDDEN && !sm.isHidden(p.id)) continue;
            if (t == Tab.BLOCKED && !sm.isBlocked(p.id)) continue;
            n++;
        }
        return n;
    }

    private double tabsWidth(Ui u, List<Player> all, PlayerSocialManager sm) {
        double w = 0;
        for (Tab t : Tab.values()) {
            w += u.width(tabLabel(t), Fonts.inter(Fonts.SEMIBOLD, 13)) + 14 + u.width(Integer.toString(filteredCount(all, t, sm)), Fonts.inter(Fonts.BOLD, 11)) + 14 + 28 + 4;
        }
        return w - 4;
    }

    private void row(Ui u, Player p, int i, double x, double y, double w, PlayerSocialManager sm, String hv, Rectangle2D view, int acc) {
        boolean me = isMe(p);
        boolean hidden = sm.isHidden(p.id), blocked = sm.isBlocked(p.id);
        String key = p.id.toString();
        boolean rowHover = hv != null && hv.endsWith(":" + key);
        float dim = p.online ? 1f : 0.62f;
        if (rowHover) {
            u.rr(x, y, w, ROW, 12, c(0xffffff, 0.07f));
            u.strokeRr(x, y, w, ROW, 12, c(0xffffff, 0.08f));
        } else if (me) u.rr(x, y, w, ROW, 12, c(0xffffff, 0.03f));
        hitIn(u, "passive:soc:row:" + key, x, y, w, ROW, 12, view);
        // Kopf des Spielers zeichnet Minecraft darüber
        u.rr(x + 12, y + 11, 36, 36, 8, c(0xffffff, 0.06f));
        faces.add(new Face(p.skin, x + 12, y + 11, 36));
        Font nf = Fonts.inter(Fonts.SEMIBOLD, 14);
        double nx = x + 60;
        boolean twoLines = true;
        u.text(p.name, nx, y + (twoLines ? 11 : 20), nf, c(hidden || blocked ? 0x9aa4ae : TEXT_BRIGHT, dim));
        double after = nx + u.width(p.name, nf) + 8;
        if (me) badge(u, "YOU", after, y + 12, acc);
        Font sf = Fonts.inter(Fonts.REGULAR, 11.5f);
        String status;
        double stx = nx;
        if (blocked) {
            stx += badge(u, "BLOCKED", nx, y + 33, 0xfca5a5) + 6;
            status = "you can't see their chat anywhere";
        } else if (hidden) {
            stx += badge(u, "CHAT HIDDEN", nx, y + 33, 0xc9d1d9) + 6;
            status = "you won't see their messages here";
        } else status = me ? "That's you" : p.online ? "On this server" : "Left this session";
        u.text(status, stx, y + 32, sf, c(0x8b949e, dim));
        if (me) return;
        // Knöpfe rechts; in der Zeile unter der Maus mit Namen
        boolean canChat = minecraft.player != null && minecraft.player.chatAbilities().canReceivePlayerMessages() && !blocked;
        boolean reportOn = minecraft.getReportingContext().sender().isEnabled();
        List<String[]> btns = new ArrayList<>(); // {id, icon, label, color}
        if (canChat) {
            if (hidden) btns.add(new String[]{"soc:show:" + key, null, "Show chat", "accent"});
            else btns.add(new String[]{"soc:hide:" + key, "chat-off", "Hide chat", ""});
        }
        btns.add(new String[]{"soc:block:" + key, "ban", "Block", ""});
        if (reportOn) btns.add(new String[]{"soc:report:" + key, "flag", "Report", "red"});
        double bx = x + w - 12;
        Font bf = Fonts.inter(Fonts.SEMIBOLD, 12);
        for (int k = btns.size() - 1; k >= 0; k--) {
            String[] b = btns.get(k);
            boolean labeled = rowHover || b[1] == null;
            double bw = labeled ? (b[1] == null ? 0 : 22) + u.width(b[2], bf) + 22 : 34;
            bx -= bw;
            double by = y + (ROW - 34) / 2;
            float hp = u.hp(b[0]);
            boolean red = b[3].equals("red"), accent = b[3].equals("accent");
            int ink = red ? 0xfca5a5 : accent ? acc : labeled ? TEXT_BRIGHT : 0x9aa4ae;
            u.rr(bx, by, bw, 34, 10, c(0xffffff, (rowHover ? 0.08f : 0.05f) + 0.06f * hp));
            u.strokeRr(bx, by, bw, 34, 10, red ? c(0xf87171, 0.3f + 0.3f * hp) : accent ? c(acc, 0.4f + 0.3f * hp) : c(0xffffff, 0.08f + 0.1f * hp));
            if (b[1] != null) u.drawIcon(b[1], labeled ? bx + 11 : bx + 9.5, by + 9.5, 15, c(ink), 2f);
            if (labeled) u.textMid(b[2], bx + (b[1] == null ? 11 : 33), by + 17, bf, c(ink));
            hitIn(u, b[0], bx, by, bw, 34, 10, view);
            bx -= 6;
        }
    }

    private static double badge(Ui u, String t, double x, double y, int col) {
        Font f = Fonts.inter(Fonts.BOLD, 10);
        double w = u.width(t, f) + 12;
        u.rr(x, y, w, 16, 6, c(col, 0.16f));
        u.textMid(t, x + 6, y + 8, f, c(col));
        return w;
    }

    private static void iconBtn(Ui u, String id, String icon, double x, double y) {
        float hp = u.hp(id);
        u.rr(x, y, 34, 34, 10, c(0xffffff, 0.05f + 0.07f * hp));
        u.strokeRr(x, y, 34, 34, 10, c(0xffffff, 0.08f + 0.08f * hp));
        u.drawIcon(icon, x + 10, y + 10, 14, c(hp > 0 ? TEXT_BRIGHT : 0xc9d1d9), 2.2f);
        u.hit(id, x, y, 34, 34, 10);
    }

    private static void hitIn(Ui u, String id, double x, double y, double w, double h, double r, Rectangle2D view) {
        Rectangle2D a = new Rectangle2D.Double(x, y, w, h).createIntersection(view);
        if (a.getWidth() > 0 && a.getHeight() > 0) u.hit(id, a.getX(), a.getY(), a.getWidth(), a.getHeight(), r);
    }

    // ------------------------------------------------------------------ Köpfe (zeichnet Minecraft über das Bild)

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (listClip == null || faces.isEmpty() || frame.vw <= 0) return;
        double k = width / frame.vw;
        g.enableScissor((int) Math.round(listClip[0] * k), (int) Math.round(listClip[1] * k), (int) Math.round((listClip[0] + listClip[2]) * k),
                (int) Math.round((listClip[1] + listClip[3]) * k));
        // genau an die Stelle der Zeile, ohne auf ganze GUI-Pixel zu runden – sonst springen die Köpfe beim Scrollen
        // gegenüber dem Text (bei GUI-Größe 2 um bis zu 2 echte Pixel)
        for (Face f : new ArrayList<>(faces)) {
            float px = (float) (f.x * k), py = (float) (f.y * k), sz = (float) (f.size * k);
            try {
                g.pose().pushMatrix();
                g.pose().translate(px, py);
                g.pose().scale(sz / 64f, sz / 64f);
                PlayerFaceExtractor.extractRenderState(g, f.skin.get(), 0, 0, 64);
            } catch (Throwable ignored) {
            } finally {
                g.pose().popMatrix();
            }
        }
        g.disableScissor();
    }

    // ------------------------------------------------------------------ Eingaben

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        scroll -= amount * 60;
        markDirty();
        return true;
    }

    @Override
    protected void onAction(String id) {
        if (id.equals("soc:close") || id.equals("soc:backdrop")) {
            onClose();
            return;
        }
        if (id.startsWith("soc:tab:")) {
            tab = Tab.valueOf(id.substring(8));
            scroll = 0;
            markDirty();
            return;
        }
        String[] p = id.split(":", 3);
        if (p.length < 3) return;
        UUID uid;
        try {
            uid = UUID.fromString(p[2]);
        } catch (IllegalArgumentException e) {
            return;
        }
        PlayerSocialManager sm = minecraft.getPlayerSocialManager();
        switch (p[1]) {
            case "hide" -> sm.hidePlayer(uid);
            case "show" -> sm.showPlayer(uid);
            case "block" -> ConfirmLinkScreen.confirmLinkNow(this, net.minecraft.util.CommonLinks.BLOCKING_HELP);
            case "report" -> report(uid);
            default -> {
            }
        }
        markDirty();
    }

    /** Melden wie in Vanilla: Entwurf prüfen, dann der Melde-Bildschirm */
    private void report(UUID uid) {
        Player pl = null;
        for (Player x : players()) if (x.id.equals(uid)) pl = x;
        if (pl == null) return;
        var ctx = minecraft.getReportingContext();
        if (!ctx.sender().isEnabled()) return;
        boolean chat = pl.chatReportable;
        // Vanilla braucht einen Listeneintrag des alten Menüs – den bauen wir nur dafür
        PlayerEntry entry = new PlayerEntry(minecraft, new SocialInteractionsScreen(this), pl.id, pl.name, pl.skin, chat);
        ctx.draftReportHandled(minecraft, this, () -> minecraft.gui.setScreen(new net.minecraft.client.gui.screens.reporting.ReportPlayerScreen(this, ctx, entry, chat)), false);
    }

    @Override
    protected boolean clickSound(Frame.Hit hit) {
        return hit != null && !hit.id().startsWith("passive:") && !hit.id().equals("soc:panel");
    }
}
