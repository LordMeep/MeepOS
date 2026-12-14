package de.lordmeep.meep.screen;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.imageio.ImageIO;

import de.lordmeep.meep.data.MeepConfig;
import de.lordmeep.meep.data.MeepData;
import de.lordmeep.meep.integration.BlockwrappedBridge;
import de.lordmeep.meep.ui.Fmt;
import de.lordmeep.meep.ui.Frame;
import de.lordmeep.meep.ui.MultiplayerView;
import de.lordmeep.meep.ui.MultiplayerView.Dialog;
import de.lordmeep.meep.ui.MultiplayerView.Run;
import de.lordmeep.meep.ui.MultiplayerView.Tile;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Theme;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.SharedConstants;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.SelectWorldScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.client.multiplayer.ServerStatusPinger;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.server.LanServer;
import net.minecraft.client.server.LanServerDetection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.server.network.EventLoopGroupHolder;

/** Multiplayer als Kachelraster – ersetzt den Vanilla-JoinMultiplayerScreen. */
public class MeepMultiplayerScreen extends MeepScreen {

    private static final ExecutorService POOL = Executors.newFixedThreadPool(5, r -> {
        Thread t = new Thread(r, "Meep-Pinger");
        t.setDaemon(true);
        return t;
    });
    private static final int[][] GRADIENTS = {
            {0xfde047, 0xf59e0b}, {0x67e8f9, 0x6366f1}, {0x86efac, 0x16a34a}, {0xf9a8d4, 0xa855f7},
            {0xfca5a5, 0xef4444}, {0x93c5fd, 0x2563eb}, {0xfdba74, 0xea580c}, {0x5eead4, 0x0d9488}};
    private static final String[] SORTS = {"played", "recent", "name", "custom"};

    final Screen parent;
    private ServerList servers;
    private final ServerStatusPinger pinger = new ServerStatusPinger();
    private final Set<ServerData> pinged = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<byte[], BufferedImage> icons = new IdentityHashMap<>();
    private Map<String, Long> placeTicks = Map.of();

    private LanServerDetection.LanServerList lanList;
    private LanServerDetection.LanServerDetector lanDetector;
    private final List<LanServer> lan = new ArrayList<>();

    private final TextField search = new TextField("", "Search servers", 64);
    private String filter = "all";
    private double scroll;
    private int menuFor = -1;
    private final List<Object> shown = new ArrayList<>(); // ServerData oder LanServer pro Kachel

    // Dialog
    private Dialog dialog;
    private ServerData editing;
    private ServerData preview;
    private long previewDue;

    public MeepMultiplayerScreen(Screen parent) {
        super("Multiplayer");
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        if (servers == null) {
            servers = new ServerList(minecraft);
            servers.load();
            placeTicks = BlockwrappedBridge.placeTicks(minecraft, true);
        }
        fields.put("search", search);
        if (lanDetector == null) {
            lanList = new LanServerDetection.LanServerList();
            try {
                lanDetector = new LanServerDetection.LanServerDetector(lanList);
                lanDetector.start();
            } catch (Exception e) {
                lanDetector = null;
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (lanList != null) {
            List<LanServer> dirty = lanList.takeDirtyServers();
            if (dirty != null) {
                lan.clear();
                lan.addAll(dirty);
                markDirty();
            }
        }
        pinger.tick();
        if (dialog != null && previewDue > 0 && System.currentTimeMillis() >= previewDue) {
            previewDue = 0;
            startPreview();
        }
    }

    @Override
    public void removed() {
        pinger.removeAll();
        pinged.clear();
        if (lanDetector != null) {
            lanDetector.interrupt();
            lanDetector = null;
        }
        super.removed();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    // =====================================================================================
    // Ping
    // =====================================================================================

    private void ping(ServerData d, boolean persistent) {
        if (!pinged.add(d)) return;
        d.setState(ServerData.State.PINGING);
        d.motd = Component.empty();
        d.ping = -1;
        POOL.submit(() -> {
            try {
                pinger.pingServer(d,
                        () -> minecraft.execute(() -> {
                            if (persistent) servers.save();
                            markDirty();
                        }),
                        () -> {
                            d.setState(d.protocol == SharedConstants.getCurrentVersion().protocolVersion()
                                    ? ServerData.State.SUCCESSFUL : ServerData.State.INCOMPATIBLE);
                            minecraft.execute(this::markDirty);
                        },
                        EventLoopGroupHolder.remote(minecraft.options.useNativeTransport()));
            } catch (UnknownHostException e) {
                d.setState(ServerData.State.UNREACHABLE);
                d.motd = Component.literal("Can't resolve this address.");
                minecraft.execute(this::markDirty);
            } catch (Exception e) {
                d.setState(ServerData.State.UNREACHABLE);
                d.motd = Component.literal("Can't reach this server right now.");
                minecraft.execute(this::markDirty);
            }
        });
    }

    private void refresh(ServerData d) {
        pinged.remove(d);
        ping(d, true);
    }

    @Override
    protected boolean extraAnimating(long now) {
        for (Object o : shown) if (o instanceof ServerData d && d.state() == ServerData.State.PINGING) return true;
        return preview != null && preview.state() == ServerData.State.PINGING;
    }

    // =====================================================================================
    // Modell
    // =====================================================================================

    private Tile tile(ServerData d) {
        Tile t = new Tile();
        t.name = d.name == null || d.name.isBlank() ? "Minecraft Server" : d.name;
        t.address = d.ip == null ? "" : d.ip;
        t.letter = letter(t.name);
        int[] gr = GRADIENTS[Math.floorMod(t.name.toLowerCase(Locale.ROOT).hashCode(), GRADIENTS.length)];
        t.gradient1 = gr[0];
        t.gradient2 = gr[1];
        t.icon = icon(d.getIconBytes());
        t.state = switch (d.state()) {
            case SUCCESSFUL -> MultiplayerView.ONLINE;
            case INCOMPATIBLE -> MultiplayerView.INCOMPATIBLE;
            case UNREACHABLE -> MultiplayerView.OFFLINE;
            default -> MultiplayerView.PINGING;
        };
        t.ping = d.ping;
        if (d.motd != null && t.state != MultiplayerView.PINGING) t.motd = runs(d.motd);
        if (t.state == MultiplayerView.OFFLINE) {
            t.motd = new ArrayList<>();
            String msg = d.motd == null ? "" : d.motd.getString().trim();
            if (!msg.isEmpty()) t.motd.add(List.of(new Run(msg, Theme.MUTED, false)));
        }
        if (d.players != null && t.state != MultiplayerView.OFFLINE) {
            t.online = d.players.online();
            t.max = d.players.max();
        }
        t.version = d.version == null ? "" : strip(d.version.getString());
        String key = t.address.toLowerCase(Locale.ROOT);
        long ticks = Math.max(placeTicks.getOrDefault(key, 0L), MeepData.serverTicks(t.address));
        t.yourTime = ticks <= 0 ? null : ticks < 20L * 3600 ? Fmt.duration(ticks) : Fmt.hours(ticks);
        long at = MeepData.playedAt(t.address);
        t.lastPlayed = at <= 0 ? null : Fmt.ago(at);
        t.favorite = MeepConfig.favorites.contains(key);
        return t;
    }

    private Tile tile(LanServer s) {
        Tile t = new Tile();
        t.lan = true;
        t.name = strip(s.getMotd());
        t.address = s.getAddress();
        t.letter = letter(t.name);
        t.state = MultiplayerView.ONLINE;
        t.version = "Open to LAN";
        t.motd = new ArrayList<>();
        t.motd.add(List.of(new Run("A world on your network", 0x7ee787, true)));
        t.motd.add(List.of(new Run("Join to play together", Theme.SOFT, false)));
        t.yourTime = null;
        t.lastPlayed = "now";
        return t;
    }

    private static String letter(String name) {
        for (char ch : name.toCharArray()) if (Character.isLetterOrDigit(ch)) return String.valueOf(Character.toUpperCase(ch));
        return "?";
    }

    private static String strip(String s) {
        return s == null ? "" : s.replaceAll("§.", "");
    }

    private BufferedImage icon(byte[] bytes) {
        if (bytes == null) return null;
        return icons.computeIfAbsent(bytes, b -> {
            try {
                return ImageIO.read(new ByteArrayInputStream(b));
            } catch (Exception e) {
                return null;
            }
        });
    }

    /** MOTD in farbige Abschnitte zerlegen, Zeilen an \n trennen. */
    private static List<List<Run>> runs(Component c) {
        List<List<Run>> lines = new ArrayList<>();
        lines.add(new ArrayList<>());
        c.visit((Style style, String text) -> {
            int color = style.getColor() == null ? Theme.SOFT : style.getColor().getValue();
            if (luminance(color) < 70) color = Theme.MUTED; // zu dunkel für den dunklen Hintergrund
            String[] parts = strip(text).split("\n", -1);
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) lines.add(new ArrayList<>());
                if (!parts[i].isEmpty()) lines.get(lines.size() - 1).add(new Run(parts[i], color, style.isBold()));
            }
            return Optional.empty();
        }, Style.EMPTY);
        // Führende Leerzeichen (zentrierte MOTDs) entfernen
        for (List<Run> line : lines) {
            if (!line.isEmpty()) {
                Run r = line.get(0);
                line.set(0, new Run(r.text().stripLeading(), r.color(), r.bold()));
            }
        }
        lines.removeIf(l -> l.stream().allMatch(r -> r.text().isBlank()));
        return lines;
    }

    private static int luminance(int rgb) {
        return (int) (0.299 * ((rgb >> 16) & 0xff) + 0.587 * ((rgb >> 8) & 0xff) + 0.114 * (rgb & 0xff));
    }

    private String sortLabel() {
        return switch (MeepConfig.serverSort) {
            case "recent" -> "Recently played";
            case "name" -> "Name";
            case "custom" -> "Custom order";
            default -> "Most played";
        };
    }

    // =====================================================================================
    // Zeichnen
    // =====================================================================================

    @Override
    protected boolean shellSidebar() {
        return true;
    }

    @Override
    protected void draw(Ui u) {
        MultiplayerView.Model m = new MultiplayerView.Model();
        m.account = minecraft.getUser().getName();
        m.wrapped = BlockwrappedBridge.installed();
        m.search = search;
        m.filter = filter;
        m.sort = sortLabel();

        List<ServerData> all = new ArrayList<>();
        for (int i = 0; i < servers.size(); i++) all.add(servers.get(i));
        m.saved = all.size();
        int online = 0;
        for (ServerData d : all) {
            ping(d, true);
            if (d.state() == ServerData.State.SUCCESSFUL) online++;
        }
        m.onlineCount = online;

        String q = search.text.trim().toLowerCase(Locale.ROOT);
        List<ServerData> list = new ArrayList<>();
        for (ServerData d : all) {
            String key = (d.ip == null ? "" : d.ip).toLowerCase(Locale.ROOT);
            if (!q.isEmpty() && !(d.name != null && d.name.toLowerCase(Locale.ROOT).contains(q)) && !key.contains(q)) continue;
            switch (filter) {
                case "online" -> {
                    if (d.state() != ServerData.State.SUCCESSFUL) continue;
                }
                case "fav" -> {
                    if (!MeepConfig.favorites.contains(key)) continue;
                }
                case "recent" -> {
                    if (MeepData.playedAt(d.ip) <= 0) continue;
                }
                default -> {
                }
            }
            list.add(d);
        }
        Comparator<ServerData> cmp = switch ("recent".equals(filter) ? "recent" : MeepConfig.serverSort) {
            case "recent" -> Comparator.comparingLong((ServerData d) -> -MeepData.playedAt(d.ip));
            case "name" -> Comparator.comparing((ServerData d) -> d.name == null ? "" : d.name.toLowerCase(Locale.ROOT));
            case "custom" -> null;
            default -> Comparator.comparingLong((ServerData d) -> -Math.max(placeTicks.getOrDefault((d.ip == null ? "" : d.ip).toLowerCase(Locale.ROOT), 0L), MeepData.serverTicks(d.ip)));
        };
        if (cmp != null) list.sort(cmp);
        // Favoriten zuerst (außer bei eigener Reihenfolge)
        if (!"custom".equals(MeepConfig.serverSort)) {
            list.sort(Comparator.comparing((ServerData d) -> !MeepConfig.favorites.contains((d.ip == null ? "" : d.ip).toLowerCase(Locale.ROOT))));
        }

        shown.clear();
        for (ServerData d : list) {
            shown.add(d);
            m.tiles.add(tile(d));
        }
        if (("all".equals(filter) || "online".equals(filter)) && q.isEmpty()) {
            for (LanServer s : lan) {
                shown.add(s);
                m.tiles.add(tile(s));
            }
        }

        m.scroll = scroll;
        m.menuFor = menuFor;
        m.dialog = dialog;
        if (dialog != null) updateDialogModel();
        MultiplayerView.draw(u, m);
        scroll = m.scroll;
    }

    @Override
    protected Collection<TextField> visibleFields() {
        if (dialog == null) return List.of(search);
        List<TextField> l = new ArrayList<>();
        if (dialog.name != null) l.add(dialog.name);
        if (dialog.address != null) l.add(dialog.address);
        return l;
    }

    // =====================================================================================
    // Eingabe
    // =====================================================================================

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        if (dialog != null || menuFor >= 0) return false;
        scroll -= amount * 70;
        return true;
    }

    @Override
    protected void onClick(Frame.Hit hit, double vx, double vy, boolean doubleClick) {
        if (hit != null && doubleClick && hit.id().startsWith("tile:")) {
            join(index(hit.id()));
            return;
        }
        super.onClick(hit, vx, vy, doubleClick);
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (focusedField == null && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE) {
            if (dialog != null) {
                closeDialog();
                return true;
            }
            if (menuFor >= 0) {
                menuFor = -1;
                markDirty();
                return true;
            }
        }
        if (focusedField == null && dialog == null && event.isSelectAll() == false && event.hasControlDown()
                && event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_F) {
            focus(search);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    protected boolean onFieldEscape(TextField tf) {
        if (dialog != null) {
            closeDialog();
            return true;
        }
        if (!tf.text.isEmpty()) {
            tf.setText("");
            onFieldChanged(tf);
        }
        focus(null);
        return true;
    }

    @Override
    protected void onSubmit(TextField tf) {
        if (dialog != null) {
            confirmDialog();
        } else if (tf == search && shown.size() == 1) {
            join(0);
        } else {
            focus(null);
        }
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        if (tf == search) {
            scroll = 0;
            menuFor = -1;
        } else if (dialog != null && tf == dialog.address) {
            previewDue = System.currentTimeMillis() + 550;
        }
    }

    private static int index(String id) {
        try {
            return Integer.parseInt(id.substring(id.indexOf(':') + 1));
        } catch (Exception e) {
            return -1;
        }
    }

    @Override
    protected void onAction(String id) {
        if (dialog != null) {
            dialogAction(id);
            return;
        }
        if (menuFor >= 0) {
            menuAction(id);
            return;
        }
        if (id.startsWith("filter:")) {
            filter = id.substring(7);
            scroll = 0;
            return;
        }
        if (id.startsWith("refresh:")) {
            int i = index(id);
            if (i >= 0 && i < shown.size() && shown.get(i) instanceof ServerData d) refresh(d);
            return;
        }
        if (id.startsWith("join:")) {
            join(index(id));
            return;
        }
        if (id.startsWith("edit:")) {
            int i = index(id);
            if (i >= 0 && i < shown.size()) {
                if (shown.get(i) instanceof ServerData d) openEdit(d);
                else if (shown.get(i) instanceof LanServer s) {
                    ServerData d = new ServerData(strip(s.getMotd()), s.getAddress(), ServerData.Type.OTHER);
                    servers.add(d, false);
                    servers.save();
                }
            }
            return;
        }
        if (id.startsWith("more:")) {
            menuFor = index(id);
            for (Frame.Hit h : frame.hits) {
                if (h.id().equals(id)) {
                    MultiplayerView.menuX = h.rect().getX() + h.rect().getWidth() - 220;
                    MultiplayerView.menuY = h.rect().getMaxY() + 6;
                }
            }
            return;
        }
        switch (id) {
            case "add", "add-tile" -> openAdd();
            case "direct" -> openDirect();
            case "sort" -> {
                int i = java.util.Arrays.asList(SORTS).indexOf(MeepConfig.serverSort);
                MeepConfig.serverSort = SORTS[(i + 1) % SORTS.length];
                MeepConfig.save();
            }
            // im Spiel (aus dem Pausenmenü geöffnet): „Home“ führt zurück ins Pausenmenü
            case "nav:home" -> minecraft.gui.setScreen(Switcher.inGame() ? homeInGame() : parent instanceof MeepTitleScreen ? parent : new net.minecraft.client.gui.screens.TitleScreen());
            case "nav:singleplayer" -> minecraft.gui.setScreen(new net.minecraft.client.gui.screens.worldselection.SelectWorldScreen(this));
            case "nav:wrapped" -> BlockwrappedBridge.open(minecraft, this);
            case "nav:notes" -> minecraft.gui.setScreen(new MeepNotesScreen(this));
            case "nav:mods" -> MeepTitleScreen.openMods(this);
            case "nav:settings" -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options));
            case "logo" -> MeepSettingsScreen.open(this, "meep");
            default -> {
            }
        }
    }

    private void menuAction(String id) {
        int i = menuFor;
        menuFor = -1;
        if (i < 0 || i >= shown.size()) return;
        Object o = shown.get(i);
        if (id.equals("menu:copy")) {
            minecraft.keyboardHandler.setClipboard(o instanceof ServerData d ? d.ip : ((LanServer) o).getAddress());
            return;
        }
        if (!(o instanceof ServerData d)) return;
        String key = d.ip.toLowerCase(Locale.ROOT);
        switch (id) {
            case "menu:fav" -> {
                if (!MeepConfig.favorites.remove(key)) MeepConfig.favorites.add(key);
                MeepConfig.save();
            }
            case "menu:refresh" -> refresh(d);
            case "menu:left", "menu:right" -> {
                int pos = indexInList(d);
                int to = pos + (id.equals("menu:left") ? -1 : 1);
                if (pos >= 0 && to >= 0 && to < servers.size()) {
                    servers.swap(pos, to);
                    servers.save();
                }
                if (!"custom".equals(MeepConfig.serverSort)) {
                    MeepConfig.serverSort = "custom";
                    MeepConfig.save();
                }
            }
            case "menu:delete" -> {
                dialog = new Dialog();
                dialog.type = Dialog.CONFIRM;
                dialog.title = "Delete " + d.name + "?";
                dialog.text = "This removes it from your list. You can add it again any time.";
                editing = d;
            }
            default -> {
            }
        }
    }

    private int indexInList(ServerData d) {
        for (int i = 0; i < servers.size(); i++) if (servers.get(i) == d) return i;
        return -1;
    }

    private void join(int i) {
        if (i < 0 || i >= shown.size()) return;
        Object o = shown.get(i);
        if (o instanceof ServerData d) {
            Switcher.connect(this, ServerAddress.parseString(d.ip), d);
        } else if (o instanceof LanServer s) {
            ServerData d = new ServerData(strip(s.getMotd()), s.getAddress(), ServerData.Type.LAN);
            Switcher.connect(this, ServerAddress.parseString(s.getAddress()), d);
        }
    }

    // =====================================================================================
    // Dialoge
    // =====================================================================================

    private void openAdd() {
        dialog = new Dialog();
        dialog.type = Dialog.ADD;
        dialog.name = new TextField("", "Minecraft Server", 64);
        dialog.address = new TextField("", "play.example.net", 256);
        dialog.pack = 0;
        editing = null;
        preview = null;
        bindDialogFields();
        focus(dialog.address);
    }

    private void openEdit(ServerData d) {
        dialog = new Dialog();
        dialog.type = Dialog.EDIT;
        dialog.name = new TextField(d.name, "Minecraft Server", 64);
        dialog.address = new TextField(d.ip, "play.example.net", 256);
        dialog.pack = switch (d.getResourcePackStatus()) {
            case ENABLED -> 1;
            case DISABLED -> 2;
            default -> 0;
        };
        editing = d;
        preview = d;
        bindDialogFields();
        focus(dialog.name);
    }

    private void openDirect() {
        dialog = new Dialog();
        dialog.type = Dialog.DIRECT;
        dialog.address = new TextField(minecraft.options.lastMpIp == null ? "" : minecraft.options.lastMpIp, "play.example.net", 256);
        dialog.address.selectAll();
        for (Object[] e : MeepData.recentDirect()) dialog.recent.add(new String[]{(String) e[0], when((Long) e[1])});
        editing = null;
        preview = null;
        bindDialogFields();
        focus(dialog.address);
        if (!dialog.address.text.isBlank()) previewDue = System.currentTimeMillis() + 100;
    }

    private static String when(long ms) {
        java.time.LocalDate d = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate();
        java.time.LocalDate today = java.time.LocalDate.now();
        if (d.equals(today)) return "Today";
        if (d.equals(today.minusDays(1))) return "Yesterday";
        return d.format(java.time.format.DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH));
    }

    private void bindDialogFields() {
        fields.remove("f:name");
        fields.remove("f:address");
        fields.remove("f:direct");
        if (dialog == null) return;
        if (dialog.type == Dialog.DIRECT) fields.put("f:direct", dialog.address);
        else if (dialog.type != Dialog.CONFIRM) {
            fields.put("f:name", dialog.name);
            fields.put("f:address", dialog.address);
        }
    }

    private void closeDialog() {
        dialog = null;
        editing = null;
        preview = null;
        previewDue = 0;
        bindDialogFields();
        focus(null);
        markDirty();
    }

    private void startPreview() {
        if (dialog == null || dialog.address == null) return;
        String ip = dialog.address.text.trim();
        if (ip.isEmpty() || !ServerAddress.isValidAddress(ip)) {
            preview = null;
            markDirty();
            return;
        }
        ServerData d = new ServerData(dialog.name == null ? ip : dialog.name.text, ip, ServerData.Type.OTHER);
        if (editing != null) d.setIconBytes(editing.getIconBytes());
        preview = d;
        ping(d, false);
    }

    private void updateDialogModel() {
        Dialog d = dialog;
        if (d.type == Dialog.CONFIRM) return;
        String ip = d.address.text.trim();
        Tile t = preview == null ? new Tile() : tile(preview);
        if (d.name != null) {
            t.name = d.name.text.isBlank() ? "Minecraft Server" : d.name.text;
            t.letter = letter(t.name);
        }
        t.address = ip;
        d.preview = t;
        boolean stale = preview == null || !ip.equalsIgnoreCase(preview.ip) || previewDue > 0;
        if (ip.isEmpty()) {
            d.status = "Enter an address to see a live preview";
            d.statusColor = Theme.DIM;
            d.trailing = "";
        } else if (!ServerAddress.isValidAddress(ip)) {
            d.status = "That doesn't look like a server address";
            d.statusColor = Theme.WARN;
            d.trailing = "invalid";
        } else if (stale || preview.state() == ServerData.State.PINGING || preview.state() == ServerData.State.INITIAL) {
            d.status = "Pinging…";
            d.statusColor = Theme.MUTED;
            d.trailing = "…";
        } else if (preview.state() == ServerData.State.SUCCESSFUL) {
            d.status = "Reachable · " + preview.ping + " ms · compatible";
            d.statusColor = Theme.GOOD;
            d.trailing = preview.ping + " ms";
        } else if (preview.state() == ServerData.State.INCOMPATIBLE) {
            d.status = "Reachable · needs " + strip(preview.version == null ? "another version" : preview.version.getString());
            d.statusColor = Theme.WARN;
            d.trailing = "version";
        } else {
            d.status = "Can't reach this address";
            d.statusColor = Theme.BAD;
            d.trailing = "offline";
        }
    }

    private void dialogAction(String id) {
        Dialog d = dialog;
        if (id.startsWith("dlg:pack:")) {
            d.pack = index(id.replace("dlg:pack:", "x:"));
            return;
        }
        if (id.startsWith("dlg:recent:")) {
            int i = index(id.replace("dlg:recent:", "x:"));
            if (i >= 0 && i < d.recent.size()) {
                d.address.setText(d.recent.get(i)[0]);
                focus(d.address);
                previewDue = System.currentTimeMillis() + 50;
            }
            return;
        }
        switch (id) {
            case "dlg:cancel", "dlg:cancel-x" -> closeDialog();
            case "dlg:ok" -> confirmDialog();
            case "dlg:save" -> d.saveAfter = !d.saveAfter;
            default -> {
            }
        }
    }

    private void confirmDialog() {
        Dialog d = dialog;
        if (d == null) return;
        switch (d.type) {
            case Dialog.CONFIRM -> {
                if (editing != null) {
                    servers.remove(editing);
                    servers.save();
                    MeepConfig.favorites.remove(editing.ip.toLowerCase(Locale.ROOT));
                }
                closeDialog();
            }
            case Dialog.DIRECT -> {
                String ip = d.address.text.trim();
                if (!ServerAddress.isValidAddress(ip)) return;
                minecraft.options.lastMpIp = ip;
                minecraft.options.save();
                MeepData.addRecentDirect(ip);
                ServerData data = new ServerData("Minecraft Server", ip, ServerData.Type.OTHER);
                if (d.saveAfter) {
                    data.name = ip;
                    servers.add(data, false);
                    servers.save();
                }
                closeDialog();
                Switcher.connect(this, ServerAddress.parseString(ip), data);
            }
            default -> {
                String ip = d.address.text.trim();
                if (!ServerAddress.isValidAddress(ip)) {
                    focus(d.address);
                    return;
                }
                String name = d.name.text.isBlank() ? "Minecraft Server" : d.name.text.trim();
                ServerData.ServerPackStatus pack = d.pack == 1 ? ServerData.ServerPackStatus.ENABLED
                        : d.pack == 2 ? ServerData.ServerPackStatus.DISABLED : ServerData.ServerPackStatus.PROMPT;
                if (d.type == Dialog.EDIT && editing != null) {
                    boolean ipChanged = !ip.equalsIgnoreCase(editing.ip);
                    editing.name = name;
                    editing.ip = ip;
                    editing.setResourcePackStatus(pack);
                    if (ipChanged && preview != null && preview != editing) editing.setIconBytes(preview.getIconBytes());
                    servers.save();
                    if (ipChanged) refresh(editing);
                } else {
                    ServerData data = new ServerData(name, ip, ServerData.Type.OTHER);
                    data.setResourcePackStatus(pack);
                    if (preview != null) data.setIconBytes(preview.getIconBytes());
                    servers.add(data, false);
                    servers.save();
                }
                closeDialog();
            }
        }
    }

    private Screen homeInGame() {
        Screen p = parent;
        while (p instanceof MeepSingleplayerScreen || p instanceof MeepMultiplayerScreen)
            p = p instanceof MeepSingleplayerScreen sp ? sp.parent : ((MeepMultiplayerScreen) p).parent;
        return p;
    }
}
