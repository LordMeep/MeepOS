package de.lordmeep.meep.screen;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import de.lordmeep.meep.mixin.CreateBuffetWorldAccessor;
import de.lordmeep.meep.ui.FlatWorldView;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.gui.screens.CreateBuffetWorldScreen;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;

/** „Single biome“ anpassen im Meep-Stil: Suche + Kacheln, Done übernimmt das Biom wie Vanilla. */
public class MeepBiomeScreen extends MeepScreen {

    private final CreateBuffetWorldScreen vanilla;
    private final List<Holder.Reference<Biome>> all = new ArrayList<>();
    private final List<Holder.Reference<Biome>> shown = new ArrayList<>();
    private final TextField search = new TextField("", "Search biomes", 64);
    private final FlatWorldView.BiomesModel m = new FlatWorldView.BiomesModel();
    private Holder<Biome> biome;

    public MeepBiomeScreen(CreateBuffetWorldScreen vanilla) {
        super("Single biome");
        this.vanilla = vanilla;
        var acc = (CreateBuffetWorldAccessor) vanilla;
        biome = acc.meep$biome();
        acc.meep$biomes().listElements().forEach(all::add);
        all.sort((a, b) -> name(a).compareToIgnoreCase(name(b)));
        fields.put("f:search", search);
        filter();
    }

    private static String name(Holder<Biome> h) {
        return MeepFlatWorldScreen.biomeName(h);
    }

    private void filter() {
        shown.clear();
        String q = search.text.strip().toLowerCase(Locale.ROOT);
        for (var h : all) {
            String id = h.key().identifier().toString();
            if (q.isEmpty() || name(h).toLowerCase(Locale.ROOT).contains(q) || id.contains(q)) shown.add(h);
        }
        m.scroll = 0;
    }

    @Override
    protected Collection<TextField> visibleFields() {
        return List.of(search);
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        filter();
        markDirty();
    }

    @Override
    protected void draw(Ui u) {
        m.biomes.clear();
        m.selected = -1;
        for (int i = 0; i < shown.size(); i++) {
            var h = shown.get(i);
            FlatWorldView.Biome b = new FlatWorldView.Biome();
            b.name = name(h);
            b.id = h.key().identifier().toString();
            m.biomes.add(b);
            if (biome != null && h.is(biome)) m.selected = i;
        }
        m.selectedName = biome == null ? "" : name(biome);
        m.search = search;
        FlatWorldView.biomes(u, m);
    }

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        m.scroll -= amount * 60;
        markDirty();
        return true;
    }

    @Override
    protected void onClick(de.lordmeep.meep.ui.Frame.Hit hit, double vx, double vy, boolean doubleClick) {
        super.onClick(hit, vx, vy, doubleClick);
        if (hit != null && doubleClick && hit.id().startsWith("biome:")) onAction("done");
    }

    @Override
    public void onClose() {
        vanilla.onClose();
    }

    @Override
    protected void onAction(String id) {
        if (id.startsWith("biome:")) {
            int i = Integer.parseInt(id.substring(6));
            if (i >= 0 && i < shown.size()) biome = shown.get(i);
            markDirty();
            return;
        }
        switch (id) {
            case "done" -> {
                if (biome != null) {
                    var acc = (CreateBuffetWorldAccessor) vanilla;
                    acc.meep$apply().accept(biome);
                    minecraft.gui.setScreen(acc.meep$parent());
                }
            }
            case "cancel", "back", "back:crumb" -> onClose();
            default -> {
            }
        }
    }
}
