package de.lordmeep.meep.screen;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import de.lordmeep.meep.ui.AdvancementsView;
import de.lordmeep.meep.ui.Frame;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.AdvancementType;
import net.minecraft.advancements.CriterionProgress;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientAdvancements;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Advancements im Meep-Stil: Baum oder Liste, Details mit den fehlenden Bedingungen. */
public class MeepAdvancementsScreen extends MeepScreen implements ClientAdvancements.Listener {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final Map<Identifier, Optional<BufferedImage>> BACKGROUNDS = new HashMap<>();
    private static boolean lastList;
    private static Identifier lastCat;

    private final Screen parent;
    private final ClientAdvancements adv;
    private final AdvancementsView.Model m = new AdvancementsView.Model();
    private final TextField search = new TextField("", "Search advancements", 64);
    private final List<AdvancementNode> roots = new ArrayList<>();
    private final List<AdvancementNode> shown = new ArrayList<>();
    private boolean rebuild = true, fitPending = true, panning;
    private double panLastX, panLastY, panMoved;
    private String pressNode;
    private String lastQuery = "";

    public MeepAdvancementsScreen(Screen parent) {
        super("Advancements");
        this.parent = parent;
        var mc = net.minecraft.client.Minecraft.getInstance();
        this.adv = mc.player == null ? null : mc.player.connection.getAdvancements();
        m.list = lastList;
        m.search = search;
        fields.put("f:search", search);
    }

    @Override
    protected void init() {
        super.init();
        Progress.lastStats = false;
        if (adv != null) adv.setListener(this);
        rebuild = true;
    }

    @Override
    public void removed() {
        if (adv != null) adv.setListener(null);
        super.removed();
    }

    // ------------------------------------------------------------------ ClientAdvancements.Listener

    @Override
    public void onAdvancementsUpdated() {
        rebuild = true;
        markDirty();
    }

    @Override
    public void onAdvancementsCleared() {
        rebuild = true;
        markDirty();
    }

    @Override
    public void onSelectedTabChanged(AdvancementHolder holder) {
        if (holder == null) return;
        for (int i = 0; i < roots.size(); i++)
            if (roots.get(i).holder().equals(holder) && i != m.cat) {
                selectCat(i, false);
                return;
            }
    }

    // ------------------------------------------------------------------ Daten

    @Override
    protected Collection<TextField> visibleFields() {
        return m.list ? List.of(search) : List.of();
    }

    @Override
    protected String transitionKey() {
        return (m.list ? "list" : "tree") + "|" + m.cat;
    }

    @Override
    protected boolean redrawAllOnHover() {
        return true;
    }

    @Override
    protected void draw(Ui u) {
        if (rebuild || !search.text.equals(lastQuery)) {
            build();
            rebuild = false;
            lastQuery = search.text;
        }
        if (fitPending && !m.list) {
            fit();
            fitPending = false;
        }
        AdvancementsView.draw(u, m);
    }

    private static boolean hasDisplay(AdvancementNode n) {
        return n.advancement().display().isPresent();
    }

    private void build() {
        roots.clear();
        m.cats.clear();
        m.doneAll = 0;
        m.totalAll = 0;
        if (adv == null) return;
        Map<AdvancementHolder, AdvancementProgress> prog = adv.progress();
        List<AdvancementNode> vanilla = new ArrayList<>(), server = new ArrayList<>();
        for (AdvancementNode r : adv.tree().roots()) {
            if (!hasDisplay(r)) continue;
            (r.holder().id().getNamespace().equals("minecraft") ? vanilla : server).add(r);
        }
        roots.addAll(vanilla);
        roots.addAll(server);
        for (AdvancementNode r : roots) {
            AdvancementsView.Cat ct = new AdvancementsView.Cat();
            DisplayInfo d = r.advancement().display().get();
            ct.title = d.title().getString();
            ct.icon = icon(r.holder(), d);
            ct.server = !r.holder().id().getNamespace().equals("minecraft");
            int[] cnt = new int[2];
            count(r, prog, cnt);
            ct.done = cnt[0];
            ct.total = cnt[1];
            m.doneAll += cnt[0];
            m.totalAll += cnt[1];
            m.cats.add(ct);
        }
        if (lastCat != null) for (int i = 0; i < roots.size(); i++) if (roots.get(i).holder().id().equals(lastCat)) m.cat = i;
        if (m.cat >= roots.size()) m.cat = 0;
        buildNodes(prog);
    }

    private static void count(AdvancementNode n, Map<AdvancementHolder, AdvancementProgress> prog, int[] cnt) {
        if (hasDisplay(n)) {
            cnt[1]++;
            AdvancementProgress p = prog.get(n.holder());
            if (p != null && p.isDone()) cnt[0]++;
        }
        for (AdvancementNode c : n.children()) count(c, prog, cnt);
    }

    private void buildNodes(Map<AdvancementHolder, AdvancementProgress> prog) {
        AdvancementHolder keepSel = m.selected >= 0 && m.selected < shown.size() ? shown.get(m.selected).holder() : null;
        m.nodes.clear();
        shown.clear();
        m.selected = -1;
        m.background = null;
        m.empty = roots.isEmpty() ? "No advancements yet – this server doesn't send any." : "No advancements here.";
        if (roots.isEmpty()) {
            buildList();
            return;
        }
        AdvancementNode root = roots.get(m.cat);
        DisplayInfo rd = root.advancement().display().get();
        m.background = rd.background().map(t -> background(t.texturePath())).orElse(null);
        Map<AdvancementNode, Integer> index = new IdentityHashMap<>();
        collect(root, -1, prog, index);
        if (keepSel != null) for (int i = 0; i < shown.size(); i++) if (shown.get(i).holder().equals(keepSel)) m.selected = i;
        // Fast fertig
        m.almost.clear();
        List<Integer> cand = new ArrayList<>();
        for (int i = 0; i < m.nodes.size(); i++) {
            AdvancementsView.Node n = m.nodes.get(i);
            if (n.state != AdvancementsView.DONE && n.progressText != null && n.progress > 0) cand.add(i);
        }
        cand.sort((a, b) -> Float.compare(m.nodes.get(b).progress, m.nodes.get(a).progress));
        for (int i = 0; i < Math.min(4, cand.size()); i++) m.almost.add(cand.get(i));
        buildList();
    }

    private void collect(AdvancementNode n, int parent, Map<AdvancementHolder, AdvancementProgress> prog, Map<AdvancementNode, Integer> index) {
        int me = parent;
        if (hasDisplay(n)) {
            DisplayInfo d = n.advancement().display().get();
            AdvancementsView.Node v = new AdvancementsView.Node();
            v.title = d.title().getString();
            v.desc = d.description().getString();
            v.icon = icon(n.holder(), d);
            v.type = d.type() == AdvancementType.CHALLENGE ? AdvancementsView.CHALLENGE : d.type() == AdvancementType.GOAL ? AdvancementsView.GOAL : AdvancementsView.TASK;
            v.gx = n.x();
            v.gy = n.y();
            v.parent = parent;
            AdvancementProgress p = prog.get(n.holder());
            boolean parentDone = parent < 0 || m.nodes.get(parent).state == AdvancementsView.DONE;
            if (p != null && p.isDone()) v.state = AdvancementsView.DONE;
            else if ((p == null || !p.hasProgress()) && !parentDone) v.state = AdvancementsView.LOCKED;
            else v.state = AdvancementsView.OPEN;
            if (parent >= 0) v.parentTitle = m.nodes.get(parent).title;
            if (p != null) {
                v.progress = p.getPercent();
                int reqs = n.advancement().requirements().size();
                if (reqs > 1) {
                    int done = Math.round(v.progress * reqs);
                    v.progressText = done + " / " + reqs;
                }
                if (v.state == AdvancementsView.DONE) v.doneDate = doneDate(p);
                List<String> missing = new ArrayList<>();
                int named = 0, total = 0;
                for (String crit : p.getRemainingCriteria()) {
                    total++;
                    String pretty = pretty(crit);
                    if (pretty != null) named++;
                    missing.add(pretty != null ? pretty : humanize(crit));
                }
                missing.sort(String.CASE_INSENSITIVE_ORDER);
                v.missing = missing;
                v.missingCount = total;
                // nur echte Namen zeigen – technische wie „req_1“ nicht
                v.namedCriteria = total > 0 && (named * 2 >= total || allReadable(p));
            }
            m.nodes.add(v);
            shown.add(n);
            me = m.nodes.size() - 1;
            index.put(n, me);
        }
        for (AdvancementNode c : n.children()) collect(c, me, prog, index);
    }

    private static boolean allReadable(AdvancementProgress p) {
        int c = 0;
        for (String s : p.getRemainingCriteria()) {
            String k = s.toLowerCase(Locale.ROOT);
            if (k.matches(".*\\d.*") || k.startsWith("req") || k.startsWith("step") || k.startsWith("crit") || k.length() < 3) return false;
            c++;
        }
        return c > 0;
    }

    private static String doneDate(AdvancementProgress p) {
        Instant last = null;
        for (String c : p.getCompletedCriteria()) {
            CriterionProgress cp = p.getCriterion(c);
            if (cp != null && cp.getObtained() != null && (last == null || cp.getObtained().isAfter(last))) last = cp.getObtained();
        }
        return last == null ? null : DATE.format(last.atZone(ZoneId.systemDefault()));
    }

    private static final String[] PREFIXES = {"biome", "entity", "item", "block", "effect", "enchantment"};

    /** Bedingungsname → lesbarer Name (Biom, Mob, Item …) oder null. */
    private static String pretty(String crit) {
        Identifier id = Identifier.tryParse(crit.contains(":") ? crit : "minecraft:" + crit);
        if (id == null) return null;
        Language lang = Language.getInstance();
        for (String pre : PREFIXES) {
            String key = pre + "." + id.getNamespace() + "." + id.getPath().replace('/', '.');
            if (lang.has(key)) return Component.translatable(key).getString();
        }
        return null;
    }

    private static String humanize(String crit) {
        String s = crit.contains(":") ? crit.substring(crit.indexOf(':') + 1) : crit;
        s = s.replace('_', ' ').replace('/', ' ').trim();
        return s.isEmpty() ? crit : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private String icon(AdvancementHolder h, DisplayInfo d) {
        String key = "adv:" + h.id();
        try {
            MeepScreen.registerStack(key, d.icon().create());
        } catch (Throwable ignored) {
        }
        return key;
    }

    private BufferedImage background(Identifier tex) {
        return BACKGROUNDS.computeIfAbsent(tex, t -> {
            try {
                var res = minecraft.getResourceManager().getResource(t);
                if (res.isEmpty()) return Optional.empty();
                try (InputStream in = res.get().open()) {
                    return Optional.ofNullable(javax.imageio.ImageIO.read(in));
                }
            } catch (Throwable e) {
                return Optional.empty();
            }
        }).orElse(null);
    }

    private void buildList() {
        AdvancementsView.GROUPS.clear();
        int[] counts = new int[4];
        String q = search.text.strip().toLowerCase(Locale.ROOT);
        AdvancementsView.Group almost = new AdvancementsView.Group(), open = new AdvancementsView.Group(), done = new AdvancementsView.Group();
        almost.title = "ALMOST DONE";
        open.title = "OPEN";
        done.title = "DONE";
        for (int i = 0; i < m.nodes.size(); i++) {
            AdvancementsView.Node n = m.nodes.get(i);
            if (!q.isEmpty() && !(n.title + " " + n.desc).toLowerCase(Locale.ROOT).contains(q)) continue;
            counts[0]++;
            if (n.state == AdvancementsView.DONE) {
                counts[3]++;
                done.items.add(i);
            } else {
                counts[2]++;
                if (n.progressText != null && n.progress >= 0.5f) {
                    counts[1]++;
                    almost.items.add(i);
                } else open.items.add(i);
            }
        }
        almost.items.sort((a, b) -> Float.compare(m.nodes.get(b).progress, m.nodes.get(a).progress));
        open.items.sort((a, b) -> Integer.compare(m.nodes.get(b).state, m.nodes.get(a).state));
        AdvancementsView.filterCounts = counts;
        switch (m.filter) {
            case 1 -> AdvancementsView.GROUPS.add(almost);
            case 2 -> {
                AdvancementsView.GROUPS.add(almost);
                AdvancementsView.GROUPS.add(open);
            }
            case 3 -> AdvancementsView.GROUPS.add(done);
            default -> {
                AdvancementsView.GROUPS.add(almost);
                AdvancementsView.GROUPS.add(open);
                AdvancementsView.GROUPS.add(done);
            }
        }
        AdvancementsView.GROUPS.removeIf(g -> g.items.isEmpty());
        m.empty = m.nodes.isEmpty() ? m.empty : "Nothing matches.";
    }

    // ------------------------------------------------------------------ Baum bewegen

    private double[] canvasRect() {
        double x = 48 + 232 + 16, y = 96, w = frame.vw - 96 - 232 - 16 - 300 - 16, h = frame.vh - 28 - 96;
        return new double[]{x, y, w, h};
    }

    private void fit() {
        if (m.nodes.isEmpty()) return;
        double[] c = canvasRect();
        double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minY = Double.MAX_VALUE, maxY = -Double.MAX_VALUE;
        for (AdvancementsView.Node n : m.nodes) {
            minX = Math.min(minX, n.gx);
            maxX = Math.max(maxX, n.gx);
            minY = Math.min(minY, n.gy);
            maxY = Math.max(maxY, n.gy);
        }
        double cw = (maxX - minX) * AdvancementsView.SX + AdvancementsView.SX + 40;
        double ch = (maxY - minY) * AdvancementsView.SY + AdvancementsView.SY + 60;
        double z = Math.max(0.45, Math.min(1.15, Math.min(c[2] / cw, (c[3] - 50) / ch)));
        if (z < 0.7) z = 0.8; // großer Baum: lesbar bleiben und vom Anfang aus zeigen
        m.zoom = z;
        double contentW = (maxX - minX) * AdvancementsView.SX * z, contentH = (maxY - minY) * AdvancementsView.SY * z;
        m.panX = contentW + 120 < c[2] ? (c[2] - contentW) / 2 - 60 - minX * AdvancementsView.SX * z : -minX * AdvancementsView.SX * z;
        m.panY = contentH + 120 < c[3] ? (c[3] - 40 - contentH) / 2 - 50 - minY * AdvancementsView.SY * z : -minY * AdvancementsView.SY * z;
    }

    private void zoomAt(double vx, double vy, double factor) {
        double[] c = canvasRect();
        double z0 = m.zoom, z1 = Math.max(0.4, Math.min(1.6, z0 * factor));
        if (z1 == z0) return;
        // Punkt unter der Maus bleibt stehen
        double ox = c[0] + 60 + m.panX, oy = c[1] + 50 + m.panY;
        double gx = (vx - ox) / z0, gy = (vy - oy) / z0;
        m.zoom = z1;
        m.panX = vx - c[0] - 60 - gx * z1;
        m.panY = vy - c[1] - 50 - gy * z1;
        markDirty();
    }

    private void center(int i) {
        if (i < 0 || i >= m.nodes.size()) return;
        double[] c = canvasRect();
        AdvancementsView.Node n = m.nodes.get(i);
        m.panX = c[2] / 2 - 60 - n.gx * AdvancementsView.SX * m.zoom;
        m.panY = c[3] / 2 - 50 - n.gy * AdvancementsView.SY * m.zoom;
    }

    private boolean inCanvas(double vx, double vy) {
        double[] c = canvasRect();
        return !m.list && vx >= c[0] && vx <= c[0] + c[2] && vy >= c[1] && vy <= c[1] + c[3];
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double vx = event.x() * (frame.vw / width), vy = event.y() * (frame.vh / height);
        if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && inCanvas(vx, vy)) {
            Frame.Hit h = frame.hitAt(vx, vy);
            boolean onNode = h != null && h.id().startsWith("node:");
            if (h == null || h.id().startsWith("passive:") || onNode) {
                // Hintergrund (oder ein Knoten) greifen: Ziehen verschiebt den Baum
                panning = true;
                panMoved = 0;
                panLastX = vx;
                panLastY = vy;
                pressNode = onNode ? h.id() : null;
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void panTo(double mx, double my) {
        double vx = mx * (frame.vw / width), vy = my * (frame.vh / height);
        double dx = vx - panLastX, dy = vy - panLastY;
        if (dx == 0 && dy == 0) return;
        panMoved += Math.abs(dx) + Math.abs(dy);
        m.panX += dx;
        m.panY += dy;
        panLastX = vx;
        panLastY = vy;
        markDirty();
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (panning) {
            panTo(event.x(), event.y());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public void mouseMoved(double mx, double my) {
        // Zusätzlich hier: falls Minecraft das Ziehen nicht meldet, folgt der Baum trotzdem der Maus
        if (panning) {
            boolean down = minecraft.mouseHandler.isLeftPressed();
            if (down) panTo(mx, my);
            else endPan();
        }
        super.mouseMoved(mx, my);
    }

    private void endPan() {
        panning = false;
        // Kurzer Klick ohne Ziehen auf einen Knoten: auswählen
        if (pressNode != null && panMoved < 4) onAction(pressNode);
        pressNode = null;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (panning) {
            endPan();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        if (inCanvas(vx, vy)) {
            // Weiches Scrollen ruft das in vielen kleinen Teilschritten auf (und einmal mit 0 zum Prüfen):
            // der Faktor wächst deshalb mit dem Betrag, statt pro Aufruf ein fester Schritt zu sein
            if (amount != 0) zoomAt(vx, vy, Math.pow(1.12, amount));
            return true;
        }
        if (vx < 48 + 232) m.sideScroll -= amount * 52;
        else if (m.list) m.listScroll -= amount * 60;
        else m.detailScroll -= amount * 50;
        markDirty();
        return true;
    }

    // ------------------------------------------------------------------ Aktionen

    private void selectCat(int i, boolean tellServer) {
        if (i < 0 || i >= roots.size()) return;
        m.cat = i;
        lastCat = roots.get(i).holder().id();
        m.selected = -1;
        m.detailScroll = 0;
        m.listScroll = 0;
        fitPending = true;
        if (tellServer && adv != null) adv.setSelectedTab(roots.get(i).holder(), true);
        rebuild = true;
        markDirty();
    }

    @Override
    protected void onAction(String id) {
        if (id.startsWith("cat:")) {
            selectCat(Integer.parseInt(id.substring(4)), true);
            return;
        }
        if (id.startsWith("node:")) {
            int i = Integer.parseInt(id.substring(5));
            if (m.list) {
                // aus der Liste: im Baum zeigen
                m.list = lastList = false;
                m.selected = i;
                center(i);
            } else m.selected = m.selected == i ? -1 : i;
            m.detailScroll = 0;
            markDirty();
            return;
        }
        if (id.startsWith("almost:")) {
            int k = Integer.parseInt(id.substring(7));
            if (k < m.almost.size()) {
                m.selected = m.almost.get(k);
                center(m.selected);
                m.detailScroll = 0;
            }
            markDirty();
            return;
        }
        if (id.startsWith("filter:")) {
            m.filter = Integer.parseInt(id.substring(7));
            m.listScroll = 0;
            rebuild = true;
            markDirty();
            return;
        }
        switch (id) {
            case "view:tree" -> {
                m.list = lastList = false;
                focus(null);
                markDirty();
            }
            case "view:list" -> {
                m.list = lastList = true;
                markDirty();
            }
            case "fit" -> {
                fit();
                markDirty();
            }
            case "zoom:in", "zoom:out" -> {
                double[] c = canvasRect();
                zoomAt(c[0] + c[2] / 2, c[1] + c[3] / 2, id.endsWith("in") ? 1.2 : 1 / 1.2);
            }
            case "prog:stats" -> Progress.show(parent, true);
            case "back", "back:crumb" -> {
                m.selected = -1;
                onClose();
            }
            default -> {
            }
        }
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        m.listScroll = 0;
        markDirty();
    }

    @Override
    public void onClose() {
        if (m.selected >= 0 && !m.list) {
            m.selected = -1;
            markDirty();
            return;
        }
        minecraft.gui.setScreen(parent);
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (event.hasControlDown() && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_F) {
            m.list = lastList = true;
            focus(search);
            markDirty();
            return true;
        }
        // Wie Vanilla: die Advancements-Taste schließt wieder
        if (focusedField == null && minecraft.options.keyAdvancements.matches(event)) {
            minecraft.gui.setScreen(parent);
            return true;
        }
        return super.keyPressed(event);
    }
}
