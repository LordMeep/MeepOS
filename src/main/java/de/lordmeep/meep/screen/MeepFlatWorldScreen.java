package de.lordmeep.meep.screen;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import de.lordmeep.meep.mixin.CreateFlatWorldAccessor;
import de.lordmeep.meep.mixin.PresetFlatWorldInvoker;
import de.lordmeep.meep.ui.FlatWorldView;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.gui.screens.CreateFlatWorldScreen;
import net.minecraft.client.gui.screens.PresetFlatWorldScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FlatLevelGeneratorPresetTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorPreset;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;

/**
 * Superflat anpassen im Meep-Stil, mit den Vorlagen als zweiter Seite. Arbeitet direkt auf den Einstellungen des
 * Vanilla-Screens (settings()/setConfig()); „Done“ übernimmt sie wie Vanilla in „Create world“.
 */
public class MeepFlatWorldScreen extends MeepScreen {

    private final CreateFlatWorldScreen vanilla;
    private final CreateWorldScreen parent;
    private final TextField code = new TextField("", "Paste a preset code", 4096);
    private final FlatWorldView.LayersModel lm = new FlatWorldView.LayersModel();
    private final FlatWorldView.PresetsModel pm = new FlatWorldView.PresetsModel();
    private final List<Holder<FlatLevelGeneratorPreset>> presets = new ArrayList<>();
    private boolean presetPage;
    private int selected = -1;
    private int presetSel = -1;
    private String codeNote = "";
    private boolean codeError;

    public MeepFlatWorldScreen(CreateFlatWorldScreen vanilla) {
        super("Superflat");
        this.vanilla = vanilla;
        this.parent = ((CreateFlatWorldAccessor) vanilla).meep$parent();
        fields.put("f:code", code);
        refreshCode();
        try {
            RegistryAccess ra = registries();
            for (Holder<FlatLevelGeneratorPreset> h : ra.lookupOrThrow(Registries.FLAT_LEVEL_GENERATOR_PRESET).getTagOrEmpty(FlatLevelGeneratorPresetTags.VISIBLE))
                presets.add(h);
        } catch (Throwable t) {
            System.err.println("[Meep] Superflat-Vorlagen: " + t);
        }
    }

    private RegistryAccess registries() {
        return parent.getUiState().getSettings().worldgenLoadContext();
    }

    private FlatLevelGeneratorSettings settings() {
        return vanilla.settings();
    }

    private void refreshCode() {
        try {
            code.setText(PresetFlatWorldInvoker.meep$save(settings()));
        } catch (Throwable t) {
            code.setText("");
        }
    }

    @Override
    protected Collection<TextField> visibleFields() {
        return presetPage ? List.of() : List.of(code);
    }

    @Override
    protected String transitionKey() {
        return String.valueOf(presetPage);
    }

    @Override
    protected void draw(Ui u) {
        if (presetPage) {
            pm.presets.clear();
            for (Holder<FlatLevelGeneratorPreset> h : presets) {
                FlatWorldView.Preset p = new FlatWorldView.Preset();
                p.name = h.unwrapKey().map(k -> Component.translatable(k.identifier().toLanguageKey("flat_world_preset")).getString()).orElse("Preset");
                try {
                    p.icon = BuiltInRegistries.ITEM.getKey(h.value().displayItem().value()).toString();
                } catch (Throwable t) {
                    p.icon = null;
                }
                p.summary = summary(h.value().settings());
                pm.presets.add(p);
            }
            pm.selected = presetSel;
            FlatWorldView.presets(u, pm);
            return;
        }
        FlatLevelGeneratorSettings s = settings();
        lm.layers.clear();
        List<FlatLayerInfo> info = s.getLayersInfo();
        int minY = -64; // Superflat-Oberwelt beginnt wie die normale Welt bei Y -64
        // Von unten nach oben aufbauen, dann umdrehen
        List<FlatWorldView.Layer> up = new ArrayList<>();
        int y = minY;
        for (FlatLayerInfo li : info) {
            FlatWorldView.Layer l = new FlatWorldView.Layer();
            Block b = li.getBlockState().getBlock();
            l.block = BuiltInRegistries.BLOCK.getKey(b).toString();
            l.name = b.getName().getString();
            l.height = li.getHeight();
            l.from = y;
            l.to = y + li.getHeight() - 1;
            y += li.getHeight();
            up.add(l);
        }
        for (int i = up.size() - 1; i >= 0; i--) lm.layers.add(up.get(i));
        lm.selected = selected;
        lm.biome = biomeName(s.getBiome());
        lm.code = code;
        lm.codeNote = codeNote;
        lm.codeError = codeError;
        FlatWorldView.layers(u, lm);
    }

    static String biomeName(Holder<?> h) {
        return h.unwrapKey().map(k -> Component.translatable(k.identifier().toLanguageKey("biome")).getString()).orElse("Unknown");
    }

    private static String summary(FlatLevelGeneratorSettings s) {
        List<FlatLayerInfo> info = s.getLayersInfo();
        if (info.isEmpty()) return "Empty void";
        StringBuilder sb = new StringBuilder();
        for (int i = info.size() - 1; i >= 0; i--) {
            FlatLayerInfo li = info.get(i);
            if (!sb.isEmpty()) sb.append(" · ");
            if (li.getHeight() > 1) sb.append(li.getHeight()).append("× ");
            sb.append(li.getBlockState().getBlock().getName().getString());
        }
        return sb.toString();
    }

    /** Listen-Index (oben → unten) in den Index der Vanilla-Liste (unten → oben). */
    private int infoIndex(int displayIndex) {
        return settings().getLayersInfo().size() - 1 - displayIndex;
    }

    private void changed() {
        settings().updateLayers();
        vanilla.setConfig(settings());
        refreshCode();
        codeNote = "";
        codeError = false;
        markDirty();
    }

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        if (presetPage) pm.scroll -= amount * 60;
        else lm.scroll -= amount * 60;
        markDirty();
        return true;
    }

    @Override
    protected void onClick(de.lordmeep.meep.ui.Frame.Hit hit, double vx, double vy, boolean doubleClick) {
        if (hit != null && doubleClick && hit.id().startsWith("preset:")) {
            presetSel = Integer.parseInt(hit.id().substring(7));
            usePreset();
            return;
        }
        super.onClick(hit, vx, vy, doubleClick);
    }

    @Override
    public void onClose() {
        if (presetPage) {
            presetPage = false;
            markDirty();
            return;
        }
        vanilla.onClose();
    }

    private void usePreset() {
        if (presetSel < 0 || presetSel >= presets.size()) {
            presetPage = false;
            markDirty();
            return;
        }
        // Über den Code kopieren (wie Vanilla), damit spätere Änderungen nicht die Vorlage selbst verändern
        try {
            code.setText(PresetFlatWorldInvoker.meep$save(presets.get(presetSel).value().settings()));
        } catch (Throwable t) {
            presetPage = false;
            markDirty();
            return;
        }
        presetPage = false;
        applyCode();
        if (!codeError) codeNote = "Preset applied.";
    }

    private void applyCode() {
        try {
            RegistryAccess ra = registries();
            var flags = parent.getUiState().getSettings().dataConfiguration().enabledFeatures();
            FlatLevelGeneratorSettings before = settings();
            FlatLevelGeneratorSettings s = PresetFlatWorldScreen.fromString(ra.lookupOrThrow(Registries.BLOCK).filterFeatures(flags),
                    ra.lookupOrThrow(Registries.BIOME), ra.lookupOrThrow(Registries.STRUCTURE_SET), ra.lookupOrThrow(Registries.PLACED_FEATURE),
                    code.text.strip(), before);
            if (s == before) {
                codeNote = "That code doesn't look right – nothing changed.";
                codeError = true;
            } else {
                vanilla.setConfig(s);
                selected = -1;
                refreshCode();
                codeNote = "Code applied.";
                codeError = false;
            }
        } catch (Throwable t) {
            codeNote = "That code doesn't look right – nothing changed.";
            codeError = true;
        }
        markDirty();
    }

    @Override
    protected void onSubmit(TextField tf) {
        if (tf == code) applyCode();
    }

    @Override
    protected void onAction(String id) {
        if (presetPage) {
            if (id.startsWith("preset:")) {
                int i = Integer.parseInt(id.substring(7));
                presetSel = presetSel == i ? -1 : i;
                markDirty();
                return;
            }
            switch (id) {
                case "done" -> usePreset();
                case "cancel", "back", "back:crumb" -> onClose();
                default -> {
                }
            }
            return;
        }
        if (id.startsWith("layer:")) {
            String[] p = id.split(":");
            int d = Integer.parseInt(p[1]);
            List<FlatLayerInfo> info = settings().getLayersInfo();
            int i = infoIndex(d);
            if (i < 0 || i >= info.size()) return;
            if (p.length == 2) {
                selected = selected == d ? -1 : d;
                markDirty();
                return;
            }
            FlatLayerInfo li = info.get(i);
            switch (p[2]) {
                case "del" -> {
                    info.remove(i);
                    if (selected == d) selected = -1;
                    else if (selected > d) selected--;
                }
                case "up" -> {
                    int total = 0;
                    for (FlatLayerInfo x : info) total += x.getHeight();
                    if (total >= 384) {
                        codeNote = "The world can't get any taller.";
                        codeError = true;
                        markDirty();
                        return;
                    }
                    info.set(i, new FlatLayerInfo(li.getHeight() + 1, li.getBlockState().getBlock()));
                }
                case "down" -> {
                    if (li.getHeight() <= 1) return;
                    info.set(i, new FlatLayerInfo(li.getHeight() - 1, li.getBlockState().getBlock()));
                }
                default -> {
                    return;
                }
            }
            changed();
            return;
        }
        switch (id) {
            case "presets" -> {
                presetPage = true;
                presetSel = -1;
                pm.scroll = 0;
                markDirty();
            }
            case "code:copy" -> {
                minecraft.keyboardHandler.setClipboard(code.text);
                MeepToast.show("copy", "Preset code copied", "Paste it anywhere to share this world");
            }
            case "code:apply" -> applyCode();
            case "done" -> {
                ((CreateFlatWorldAccessor) vanilla).meep$apply().accept(settings());
                minecraft.gui.setScreen(parent);
            }
            case "cancel", "back", "back:crumb" -> vanilla.onClose();
            default -> {
            }
        }
    }

    @SuppressWarnings("unused")
    private static String lower(String s) {
        return s.toLowerCase(Locale.ROOT);
    }
}
