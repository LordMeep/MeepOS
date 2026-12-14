package de.lordmeep.meep.screen;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import javax.imageio.ImageIO;

import de.lordmeep.meep.mixin.PackEntryAccessor;
import de.lordmeep.meep.mixin.PackSelectionScreenAccessor;
import de.lordmeep.meep.ui.AdvancedView;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.gui.screens.packs.PackSelectionModel;
import net.minecraft.client.gui.screens.packs.PackSelectionScreen;
import net.minecraft.server.packs.PackMetadataResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.resources.IoSupplier;
import com.mojang.blaze3d.Blaze3D;

/**
 * Data packs beim Welt-Erstellen im Meep-Stil. Arbeitet auf dem Modell des Vanilla-Screens; „Done“ ruft dessen
 * onClose (übernimmt die Auswahl, Vanilla lädt die Packs und kommt zurück).
 */
public class MeepDataPacksScreen extends MeepScreen {

    private static final int[][] COLORS = {{0x60a5fa, 0x6366f1}, {0x34d399, 0x0ea5e9}, {0xf472b6, 0xa855f7}, {0xfbbf24, 0xf97316},
            {0x2dd4bf, 0x22c55e}, {0xa78bfa, 0xec4899}, {0x38bdf8, 0x818cf8}};

    private final PackSelectionScreen vanilla;
    private final PackSelectionModel model;
    private final Path packDir;
    private final TextField search = new TextField("", "Search packs", 64);
    private final List<PackSelectionModel.Entry> available = new ArrayList<>(), active = new ArrayList<>();
    private double scrollA, scrollB;
    private String status = "";

    private final boolean resource;

    /** Bereits geladene Pack-Icons (pack.png), nach Pack-Id. Leerer Eintrag = keins vorhanden. */
    private static final Map<String, Optional<BufferedImage>> ICONS = new ConcurrentHashMap<>();
    private static final Set<String> LOADING = ConcurrentHashMap.newKeySet();

    public MeepDataPacksScreen(PackSelectionScreen vanilla) {
        this(vanilla, false);
    }

    public MeepDataPacksScreen(PackSelectionScreen vanilla, boolean resource) {
        super(resource ? "Resource packs" : "Data packs");
        this.resource = resource;
        this.vanilla = vanilla;
        PackSelectionScreenAccessor acc = (PackSelectionScreenAccessor) vanilla;
        this.model = acc.meep$model();
        this.packDir = acc.meep$packDir();
    }

    @Override
    protected void init() {
        super.init();
        fields.put("f:search", search);
    }

    @Override
    protected Collection<TextField> visibleFields() {
        return List.of(search);
    }

    private boolean matches(PackSelectionModel.Entry e, String q) {
        return q.isEmpty() || e.getTitle().getString().toLowerCase(Locale.ROOT).contains(q) || e.getId().toLowerCase(Locale.ROOT).contains(q)
                || e.getDescription().getString().toLowerCase(Locale.ROOT).contains(q);
    }

    private AdvancedView.Pack pack(PackSelectionModel.Entry e, boolean selected) {
        AdvancedView.Pack p = new AdvancedView.Pack();
        p.title = MeepExperimentsScreen.strip(e.getTitle().getString());
        p.desc = MeepExperimentsScreen.strip(e.getDescription().getString());
        p.required = e.isRequired();
        PackCompatibility c = e.getCompatibility();
        if (c == PackCompatibility.TOO_OLD) p.warning = "Old format";
        else if (c == PackCompatibility.TOO_NEW) p.warning = "Newer format";
        p.canToggle = selected ? e.canUnselect() : e.canSelect();
        p.canUp = selected && e.canMoveUp();
        p.canDown = selected && e.canMoveDown();
        p.icon = icon(e);
        int[] col = COLORS[Math.floorMod(e.getId().hashCode(), COLORS.length)];
        p.c1 = col[0];
        p.c2 = col[1];
        return p;
    }

    private BufferedImage icon(PackSelectionModel.Entry e) {
        if (!(e instanceof PackSelectionModel.EntryBase)) return null;
        Pack pack = ((PackEntryAccessor) e).meep$pack();
        String id = pack.getId();
        Optional<BufferedImage> cached = ICONS.get(id);
        if (cached != null) return cached.orElse(null);
        if (LOADING.add(id)) {
            CompletableFuture.runAsync(() -> {
                BufferedImage img = null;
                try (PackMetadataResources res = pack.openMetadata()) {
                    IoSupplier<InputStream> sup = res.getRootResource("pack.png");
                    if (sup != null) {
                        try (InputStream in = sup.get()) {
                            img = ImageIO.read(in);
                        }
                    }
                } catch (Exception ignored) {
                }
                ICONS.put(id, Optional.ofNullable(img));
                LOADING.remove(id);
                markDirty();
            });
        }
        return null;
    }

    @Override
    protected void draw(Ui u) {
        String q = search.text.trim().toLowerCase(Locale.ROOT);
        available.clear();
        active.clear();
        model.getUnselected().filter(e -> matches(e, q)).forEach(available::add);
        model.getSelected().filter(e -> matches(e, q)).forEach(active::add);
        AdvancedView.PacksModel m = new AdvancedView.PacksModel();
        m.search = search;
        m.title = resource ? "Resource packs" : "Data packs";
        m.crumb = resource ? "Settings" : "Create world";
        for (PackSelectionModel.Entry e : available) m.available.add(pack(e, false));
        for (PackSelectionModel.Entry e : active) m.active.add(pack(e, true));
        m.scrollA = scrollA;
        m.scrollB = scrollB;
        m.status = status;
        AdvancedView.dataPacks(u, m);
        scrollA = m.scrollA;
        scrollB = m.scrollB;
    }

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        if (vx < AdvancedView.splitX) scrollA -= amount * 60;
        else scrollB -= amount * 60;
        return true;
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        scrollA = scrollB = 0;
    }

    private long lastCount = -1;

    /** Vanilla-Watcher weiterlaufen lassen: neue Dateien im Ordner erscheinen automatisch. */
    @Override
    public void tick() {
        super.tick();
        vanilla.tick();
        long count = model.getUnselected().count() * 1000 + model.getSelected().count();
        if (count != lastCount) {
            if (lastCount >= 0) status = "Pack list updated.";
            lastCount = count;
            markDirty();
        }
    }

    /** Dateien aufs Fenster ziehen: Vanilla fragt nach und kopiert sie in den Pack-Ordner. */
    @Override
    public void onFilesDrop(List<Path> files) {
        vanilla.onFilesDrop(files);
    }

    @Override
    public void onClose() {
        // Vanilla übernimmt die Auswahl beim Schließen
        vanilla.onClose();
    }

    @Override
    protected void onAction(String id) {
        int c = id.indexOf(':');
        if (c > 0) {
            String kind = id.substring(0, c);
            int i;
            try {
                i = Integer.parseInt(id.substring(c + 1));
            } catch (NumberFormatException ex) {
                i = -1;
            }
            List<PackSelectionModel.Entry> list = "add".equals(kind) || "a".equals(kind) ? available : active;
            if (i >= 0 && i < list.size()) {
                PackSelectionModel.Entry e = list.get(i);
                switch (kind) {
                    case "add", "a" -> {
                        if (e.canSelect()) e.select();
                    }
                    case "remove", "b" -> {
                        if (e.canUnselect()) e.unselect();
                    }
                    case "up" -> {
                        if (e.canMoveUp()) e.moveUp();
                    }
                    case "down" -> {
                        if (e.canMoveDown()) e.moveDown();
                    }
                    default -> {
                    }
                }
                return;
            }
        }
        switch (id) {
            case "done", "back", "back:crumb" -> onClose();
            case "folder" -> {
                try {
                    Blaze3D.openPath(packDir);
                } catch (Exception ex) {
                    status = "Couldn't open the folder.";
                }
            }
            case "refresh" -> {
                ICONS.clear();
                model.findNewPacks();
                status = "Pack list refreshed.";
            }
            default -> {
            }
        }
    }
}
