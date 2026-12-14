package de.lordmeep.meep.screen;

import java.util.ArrayList;
import java.util.List;

import de.lordmeep.meep.mixin.ExperimentsScreenAccessor;
import de.lordmeep.meep.ui.AdvancedView;
import de.lordmeep.meep.ui.Ui;

import it.unimi.dsi.fastutil.objects.Object2BooleanMap;
import net.minecraft.client.gui.screens.worldselection.ExperimentsScreen;
import net.minecraft.server.packs.repository.Pack;

/** Experiments im Meep-Stil. Nutzt die Daten und das „Done“ des Vanilla-Screens (der die Packs anwendet). */
public class MeepExperimentsScreen extends MeepScreen {

    private final ExperimentsScreen vanilla;
    private final Object2BooleanMap<Pack> packs;
    private final List<Pack> order = new ArrayList<>();

    public MeepExperimentsScreen(ExperimentsScreen vanilla) {
        super("Experiments");
        this.vanilla = vanilla;
        this.packs = ((ExperimentsScreenAccessor) vanilla).meep$packs();
        order.addAll(packs.keySet());
    }

    @Override
    protected void draw(Ui u) {
        AdvancedView.ExperimentsModel m = new AdvancedView.ExperimentsModel();
        for (Pack p : order) {
            AdvancedView.Experiment e = new AdvancedView.Experiment();
            String title;
            try {
                title = ExperimentsScreenAccessor.meep$title(p).getString();
            } catch (Throwable t) {
                title = p.getTitle().getString();
            }
            e.title = strip(title);
            e.desc = strip(p.getDescription().getString());
            e.on = packs.getBoolean(p);
            m.items.add(e);
        }
        AdvancedView.experiments(u, m);
    }

    static String strip(String s) {
        return s == null ? "" : s.replaceAll("§.", "").replace('\n', ' ').trim();
    }

    @Override
    public void onClose() {
        vanilla.onClose();
    }

    @Override
    protected void onAction(String id) {
        if (id.startsWith("exp:")) {
            int i = Integer.parseInt(id.substring(4));
            if (i >= 0 && i < order.size()) {
                Pack p = order.get(i);
                packs.put(p, !packs.getBoolean(p));
            }
            return;
        }
        switch (id) {
            case "done" -> ((ExperimentsScreenAccessor) vanilla).meep$done();
            case "cancel", "back", "back:crumb" -> onClose();
            default -> {
            }
        }
    }
}
