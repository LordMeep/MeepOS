package de.lordmeep.meep.screen;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import javax.imageio.ImageIO;

import com.mojang.blaze3d.platform.InputConstants;

import de.lordmeep.meep.integration.BlockwrappedBridge;
import de.lordmeep.meep.ui.Fmt;
import de.lordmeep.meep.ui.Frame;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;
import de.lordmeep.meep.ui.WorldsView;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.EditWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.LevelSummary;

import com.mojang.blaze3d.Blaze3D;

/** Singleplayer als Kachelraster – ersetzt den Vanilla-SelectWorldScreen. */
public class MeepSingleplayerScreen extends MeepScreen {

    private static final int[][] GRADIENTS = {
            {0x4ade80, 0x0e7490}, {0xa78bfa, 0x4338ca}, {0xfbbf24, 0xb45309}, {0x38bdf8, 0x1e40af},
            {0xf472b6, 0x9d174d}, {0x2dd4bf, 0x115e59}};
    private static final String[] SORTS = {"last", "name", "played"};

    final Screen parent;
    private List<LevelSummary> summaries;
    private String error;
    private boolean loading;
    private final Map<Path, BufferedImage> icons = new HashMap<>();
    private Map<String, Long> placeTicks = Map.of();

    private final TextField search = new TextField("", "Search worlds", 64);
    private String filter = "all";
    private String sort = "last";
    private double scroll;
    private int menuFor = -1;
    private final List<LevelSummary> shown = new ArrayList<>();

    // Edit-Dialog
    private WorldsView.Edit edit;
    private LevelStorageSource.LevelStorageAccess access;
    private LevelSummary editing;

    public MeepSingleplayerScreen(Screen parent) {
        super("Singleplayer");
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        fields.put("search", search);
        if (summaries == null && !loading) reload();
    }

    private void reload() {
        loading = true;
        error = null;
        placeTicks = BlockwrappedBridge.placeTicks(minecraft, false);
        try {
            LevelStorageSource source = minecraft.getLevelSource();
            source.loadLevelSummaries(source.findLevelCandidates()).whenCompleteAsync((list, err) -> {
                loading = false;
                if (err != null) {
                    error = "Couldn't read your worlds folder.";
                    summaries = List.of();
                } else {
                    summaries = new ArrayList<>(list);
                }
                markDirty();
            }, minecraft);
        } catch (Exception e) {
            loading = false;
            error = "Couldn't read your worlds folder.";
            summaries = List.of();
        }
    }

    @Override
    public void onClose() {
        closeEdit();
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void removed() {
        closeAccess();
        super.removed();
    }

    // =====================================================================================
    // Modell
    // =====================================================================================

    private BufferedImage icon(LevelSummary s) {
        Path p = s.getIcon();
        if (p == null) return null;
        return icons.computeIfAbsent(p, k -> {
            try {
                return Files.isRegularFile(k) ? ImageIO.read(k.toFile()) : null;
            } catch (Exception e) {
                return null;
            }
        });
    }

    private static String mode(LevelSummary s) {
        GameType t = s.getGameMode();
        return switch (t) {
            case CREATIVE -> "Creative";
            case ADVENTURE -> "Adventure";
            case SPECTATOR -> "Spectator";
            default -> "Survival";
        };
    }

    private WorldsView.World world(LevelSummary s) {
        WorldsView.World w = new WorldsView.World();
        w.name = s.getLevelName();
        w.folder = s.getLevelId();
        w.mode = mode(s);
        w.hardcore = s.isHardcore();
        w.cheats = s.hasCommands();
        w.version = s.getWorldVersionName().getString();
        w.lastPlayed = s.getLastPlayed() > 0 ? Fmt.ago(s.getLastPlayed()) : "never";
        long t = placeTicks.getOrDefault(s.getLevelName(), 0L);
        w.time = t <= 0 ? null : t < 20L * 3600 ? Fmt.duration(t) : Fmt.hours(t);
        w.icon = icon(s);
        int[] g = GRADIENTS[Math.floorMod(s.getLevelId().hashCode(), GRADIENTS.length)];
        w.c1 = g[0];
        w.c2 = g[1];
        w.locked = s.isLocked() || s.isDisabled();
        if (s.isLocked()) {
            w.warn = true;
            w.warning = "Open in another game";
        } else if (s.isDowngrade()) {
            w.warn = true;
            w.warning = "Newer version";
        } else if (s.shouldBackup() || s.requiresManualConversion()) {
            w.warn = true;
            w.warning = "Older version";
        } else if (s.isExperimental()) {
            w.warn = true;
            w.warning = "Experimental";
        }
        return w;
    }

    private String sortLabel() {
        return switch (sort) {
            case "name" -> "Name";
            case "played" -> "Most played";
            default -> "Last played";
        };
    }

    @Override
    protected boolean shellSidebar() {
        return true;
    }

    @Override
    protected void draw(Ui u) {
        WorldsView.Model m = new WorldsView.Model();
        m.account = minecraft.getUser().getName();
        m.wrapped = BlockwrappedBridge.installed();
        m.loading = loading && summaries == null;
        m.error = error;
        m.search = search;
        m.filter = filter;
        m.sort = sortLabel();
        List<LevelSummary> all = summaries == null ? List.of() : summaries;
        m.total = all.size();
        long ticks = 0;
        for (LevelSummary s : all) ticks += placeTicks.getOrDefault(s.getLevelName(), 0L);
        m.played = ticks > 0 ? Fmt.hours(ticks) : "";

        String q = search.text.trim().toLowerCase(Locale.ROOT);
        List<LevelSummary> list = new ArrayList<>();
        for (LevelSummary s : all) {
            if (!q.isEmpty() && !s.getLevelName().toLowerCase(Locale.ROOT).contains(q) && !s.getLevelId().toLowerCase(Locale.ROOT).contains(q)) continue;
            switch (filter) {
                case "survival" -> {
                    if (s.isHardcore() || s.getGameMode() != GameType.SURVIVAL) continue;
                }
                case "creative" -> {
                    if (s.getGameMode() != GameType.CREATIVE) continue;
                }
                case "hardcore" -> {
                    if (!s.isHardcore()) continue;
                }
                default -> {
                }
            }
            list.add(s);
        }
        switch (sort) {
            case "name" -> list.sort(Comparator.comparing(s -> s.getLevelName().toLowerCase(Locale.ROOT)));
            case "played" -> list.sort(Comparator.comparingLong(s -> -placeTicks.getOrDefault(s.getLevelName(), 0L)));
            default -> list.sort(Comparator.comparingLong(s -> -s.getLastPlayed()));
        }
        shown.clear();
        shown.addAll(list);
        for (LevelSummary s : list) m.worlds.add(world(s));
        m.scroll = scroll;
        m.menuFor = menuFor;
        m.edit = edit;
        WorldsView.draw(u, m);
        scroll = m.scroll;
    }

    @Override
    protected Collection<TextField> visibleFields() {
        return edit != null ? List.of(edit.name) : List.of(search);
    }

    // =====================================================================================
    // Eingabe
    // =====================================================================================

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        if (edit != null || menuFor >= 0) return false;
        scroll -= amount * 70;
        return true;
    }

    @Override
    protected void onClick(Frame.Hit hit, double vx, double vy, boolean doubleClick) {
        if (hit != null && doubleClick && hit.id().startsWith("world:") && edit == null) {
            play(index(hit.id()));
            return;
        }
        super.onClick(hit, vx, vy, doubleClick);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (focusedField == null && event.key() == InputConstants.KEY_ESCAPE) {
            if (edit != null) {
                closeEdit();
                return true;
            }
            if (menuFor >= 0) {
                menuFor = -1;
                markDirty();
                return true;
            }
        }
        if (focusedField == null && edit == null && event.hasControlDown() && event.key() == InputConstants.KEY_F) {
            focus(search);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    protected boolean onFieldEscape(TextField tf) {
        if (edit != null) {
            closeEdit();
            return true;
        }
        if (!tf.text.isEmpty()) tf.setText("");
        focus(null);
        return true;
    }

    @Override
    protected void onSubmit(TextField tf) {
        if (edit != null) saveEdit();
        else if (tf == search && shown.size() == 1) play(0);
        else focus(null);
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        if (tf == search) {
            scroll = 0;
            menuFor = -1;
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
        if (edit != null) {
            editAction(id);
            return;
        }
        if (menuFor >= 0) {
            int i = menuFor;
            menuFor = -1;
            menuAction(id, i);
            return;
        }
        if (id.startsWith("filter:")) {
            filter = id.substring(7);
            scroll = 0;
            return;
        }
        if (id.startsWith("play:")) {
            play(index(id));
            return;
        }
        if (id.startsWith("wedit:")) {
            openEdit(index(id), false);
            return;
        }
        if (id.startsWith("wmore:")) {
            menuFor = index(id);
            for (Frame.Hit h : frame.hits) {
                if (h.id().equals(id)) {
                    WorldsView.menuX = h.rect().getMaxX() - 220;
                    WorldsView.menuY = h.rect().getMaxY() + 6;
                }
            }
            return;
        }
        switch (id) {
            case "create", "new-tile" -> {
                Screen back = Switcher.beforeCreate(this);
                CreateWorldScreen.openFresh(minecraft, () -> minecraft.gui.setScreen(back));
            }
            case "sort" -> {
                int i = java.util.Arrays.asList(SORTS).indexOf(sort);
                sort = SORTS[(i + 1) % SORTS.length];
            }
            // im Spiel (aus dem Pausenmenü geöffnet): „Home“ führt zurück ins Pausenmenü
            case "nav:home" -> minecraft.gui.setScreen(Switcher.inGame() ? homeInGame() : parent instanceof MeepTitleScreen ? parent : new net.minecraft.client.gui.screens.TitleScreen());
            case "nav:multiplayer" -> minecraft.gui.setScreen(new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(this));
            case "nav:wrapped" -> BlockwrappedBridge.open(minecraft, this);
            case "nav:notes" -> minecraft.gui.setScreen(new MeepNotesScreen(this));
            case "nav:mods" -> MeepTitleScreen.openMods(this);
            case "nav:settings" -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options));
            case "logo" -> MeepSettingsScreen.open(this, "meep");
            default -> {
            }
        }
    }

    private void menuAction(String id, int i) {
        if (i < 0 || i >= shown.size()) return;
        LevelSummary s = shown.get(i);
        switch (id) {
            case "menu:play" -> play(i);
            case "menu:edit" -> openEdit(i, false);
            case "menu:delete" -> openEdit(i, true);
            case "menu:folder" -> {
                try {
                    Blaze3D.openPath(minecraft.getLevelSource().getLevelPath(s.getLevelId()));
                } catch (Exception ignored) {
                }
            }
            case "menu:backup" -> {
                try {
                    LevelStorageSource.LevelStorageAccess a = minecraft.getLevelSource().validateAndCreateAccess(s.getLevelId());
                    EditWorldScreen.makeBackupAndShowToast(a).whenComplete((ok, err) -> a.safeClose());
                } catch (Exception ignored) {
                }
            }
            default -> {
            }
        }
    }

    private void play(int i) {
        if (i < 0 || i >= shown.size()) return;
        LevelSummary s = shown.get(i);
        if (s.isLocked() || s.isDisabled()) return;
        Switcher.openWorld(s.getLevelId(), this);
    }

    // =====================================================================================
    // Edit world
    // =====================================================================================

    private void openEdit(int i, boolean delete) {
        if (i < 0 || i >= shown.size()) return;
        LevelSummary s = shown.get(i);
        if (s.isLocked()) return;
        closeAccess();
        try {
            access = minecraft.getLevelSource().validateAndCreateAccess(s.getLevelId());
        } catch (Exception e) {
            error = "Couldn't open " + s.getLevelName() + " for editing.";
            return;
        }
        editing = s;
        edit = new WorldsView.Edit();
        edit.name = new TextField(s.getLevelName(), "World name", 64);
        edit.folder = s.getLevelId();
        edit.mode = s.isHardcore() ? "Hardcore" : mode(s);
        edit.icon = icon(s);
        int[] g = GRADIENTS[Math.floorMod(s.getLevelId().hashCode(), GRADIENTS.length)];
        edit.c1 = g[0];
        edit.c2 = g[1];
        edit.confirmDelete = delete;
        fields.put("f:wname", edit.name);
        updateBackupInfo();
        Path dir = access.getLevelPath(LevelResource.ROOT);
        WorldsView.Edit target = edit;
        CompletableFuture.supplyAsync(() -> folderSize(dir)).thenAcceptAsync(size -> {
            target.size = Fmt.bytes(size);
            markDirty();
        }, minecraft);
        if (!delete) focus(edit.name);
    }

    private void updateBackupInfo() {
        if (edit == null) return;
        Path backups = minecraft.getLevelSource().getBackupPath();
        String suffix = "_" + edit.folder + ".zip";
        int count = 0;
        long last = 0;
        File[] files = backups.toFile().listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.getName().endsWith(suffix)) {
                    count++;
                    last = Math.max(last, f.lastModified());
                }
            }
        }
        edit.lastBackup = last > 0 ? "Last: " + Fmt.ago(last) : "No backup yet";
        edit.backups = count == 1 ? "1 backup" : count + " backups";
    }

    private static long folderSize(Path dir) {
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(Files::isRegularFile).mapToLong(p -> {
                try {
                    return Files.size(p);
                } catch (Exception e) {
                    return 0;
                }
            }).sum();
        } catch (Exception e) {
            return 0;
        }
    }

    private void closeAccess() {
        if (access != null) {
            access.safeClose();
            access = null;
        }
    }

    private void closeEdit() {
        edit = null;
        editing = null;
        fields.remove("f:wname");
        focus(null);
        closeAccess();
        markDirty();
    }

    private void saveEdit() {
        if (edit == null || access == null) return;
        String name = edit.name.text.trim();
        if (!name.isEmpty() && !name.equals(editing.getLevelName())) {
            try {
                access.renameLevel(name);
            } catch (Exception e) {
                edit.status = "Couldn't rename the world.";
                return;
            }
        }
        closeEdit();
        reload();
    }

    private void editAction(String id) {
        if (edit == null) return;
        switch (id) {
            case "dlg:cancel", "dlg:cancel-x" -> closeEdit();
            case "dlg:ok" -> saveEdit();
            case "dlg:backup" -> {
                edit.status = "Making backup…";
                WorldsView.Edit target = edit;
                EditWorldScreen.makeBackupAndShowToast(access).thenAcceptAsync(ok -> {
                    target.status = Boolean.TRUE.equals(ok) ? "Backup saved." : "Backup failed.";
                    updateBackupInfo();
                    markDirty();
                }, minecraft);
            }
            case "dlg:folder" -> {
                try {
                    Blaze3D.openPath(access.getLevelPath(LevelResource.ROOT));
                } catch (Exception ignored) {
                }
            }
            case "dlg:backups" -> {
                try {
                    Path p = minecraft.getLevelSource().getBackupPath();
                    Files.createDirectories(p);
                    Blaze3D.openPath(p);
                } catch (Exception ignored) {
                }
            }
            case "dlg:icon" -> {
                access.getIconFile().ifPresent(p -> {
                    try {
                        Files.deleteIfExists(p);
                    } catch (Exception ignored) {
                    }
                });
                icons.clear();
                edit.icon = null;
                edit.status = "Icon reset – the next screenshot of this world becomes the new one.";
            }
            case "dlg:copyseed" -> {
                minecraft.keyboardHandler.setClipboard(edit.folder);
                edit.status = "Folder name copied.";
            }
            case "dlg:more" -> {
                String levelId = edit.folder;
                closeEdit();
                try {
                    LevelStorageSource.LevelStorageAccess a = minecraft.getLevelSource().validateAndCreateAccess(levelId);
                    minecraft.gui.setScreen(EditWorldScreen.create(minecraft, a, ok -> {
                        a.safeClose();
                        reload();
                        minecraft.gui.setScreen(this);
                    }));
                } catch (Exception e) {
                    error = "Couldn't open the advanced editor.";
                }
            }
            case "dlg:delete" -> edit.confirmDelete = true;
            case "dlg:delete-no" -> edit.confirmDelete = false;
            case "dlg:delete-yes" -> {
                try {
                    access.deleteLevel();
                } catch (Exception e) {
                    edit.status = "Couldn't delete the world.";
                    return;
                }
                closeEdit();
                reload();
            }
            default -> {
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
