package de.lordmeep.meep.screen;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;

import java.awt.Font;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import de.lordmeep.meep.data.Json;
import de.lordmeep.meep.ui.Fonts;
import de.lordmeep.meep.ui.Theme;
import de.lordmeep.meep.ui.Ui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

/**
 * Abspann von Minecraft im Meep-Stil: läuft langsam von selbst, Mausrad scrollt, Leertaste spult schneller.
 * (Der Vanilla-Abspann blieb aus dem Hauptmenü heraus leer.)
 */
public class MeepCreditsScreen extends MeepScreen {

    private record Line(String text, int kind) {} // 0 Abschnitt, 1 Bereich, 2 Rolle, 3 Name, 4 Text, 5 Abstand

    private final Screen parent;
    private final List<Line> lines = new ArrayList<>();
    private double scroll = -560, contentH;
    private long last;
    private boolean fast, userScrolled;

    public MeepCreditsScreen(Screen parent) {
        super("Credits");
        this.parent = parent;
    }

    @Override
    protected void init() {
        super.init();
        if (lines.isEmpty()) load();
    }

    private void load() {
        try {
            var res = minecraft.getResourceManager().getResource(Identifier.withDefaultNamespace("texts/credits.json"));
            if (res.isPresent()) {
                try (Reader r = res.get().openAsReader()) {
                    StringBuilder sb = new StringBuilder();
                    char[] buf = new char[8192];
                    for (int n; (n = r.read(buf)) > 0; ) sb.append(buf, 0, n);
                    if (Json.parse(sb.toString()) instanceof List<?> sections) {
                        for (Object so : sections) {
                            if (!(so instanceof Map<?, ?> sec)) continue;
                            lines.add(new Line(String.valueOf(sec.get("section")), 0));
                            if (sec.get("disciplines") instanceof List<?> ds) for (Object dobj : ds) {
                                if (!(dobj instanceof Map<?, ?> d)) continue;
                                Object dn = d.get("discipline");
                                if (dn != null && !String.valueOf(dn).isBlank()) lines.add(new Line(String.valueOf(dn), 1));
                                if (d.get("titles") instanceof List<?> ts) for (Object tobj : ts) {
                                    if (!(tobj instanceof Map<?, ?> t)) continue;
                                    Object tn = t.get("title");
                                    if (tn != null && !String.valueOf(tn).isBlank()) lines.add(new Line(String.valueOf(tn), 2));
                                    if (t.get("names") instanceof List<?> ns) for (Object n : ns) lines.add(new Line(String.valueOf(n), 3));
                                    lines.add(new Line("", 5));
                                }
                            }
                            lines.add(new Line("", 5));
                            lines.add(new Line("", 5));
                        }
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("[Meep] Abspann nicht lesbar: " + e);
        }
        if (lines.isEmpty()) lines.add(new Line("The credits couldn't be loaded.", 4));
        lines.add(new Line("", 5));
        lines.add(new Line("Thank you for playing.", 4));
        contentH = 0;
        for (Line l : lines) contentH += height(l);
    }

    private static double height(Line l) {
        return switch (l.kind) {
            case 0 -> 96;
            case 1 -> 52;
            case 2 -> 30;
            case 3 -> 26;
            case 4 -> 40;
            default -> 18;
        };
    }

    @Override
    protected boolean extraAnimating(long now) {
        return true;
    }

    @Override
    protected String redrawKey() {
        return Long.toString(Math.round(scroll));
    }

    @Override
    protected void draw(Ui u) {
        long now = System.currentTimeMillis();
        double dt = last == 0 ? 0 : Math.min(0.1, (now - last) / 1000.0);
        last = now;
        if (!userScrolled || fast) scroll += dt * (fast ? 260 : 38);
        double vw = u.f.vw, vh = u.f.vh;
        double max = contentH - vh * 0.4;
        if (scroll > max) scroll = max;

        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.82f));
        Theme.Accent a = Theme.accent();
        double y = 120 - scroll;
        // Kopf
        if (y > -200) {
            Font tf = Fonts.display(46);
            String t = "Minecraft";
            u.text(t, (vw - u.width(t, tf)) / 2, y - 60, tf, c(TEXT_BRIGHT));
            String s = "The people who made it";
            Font sf = Fonts.inter(Fonts.MEDIUM, 15);
            u.text(s, (vw - u.width(s, sf)) / 2, y + 2, sf, c(MUTED));
        }
        y += 120;
        for (Line l : lines) {
            double h = height(l);
            if (y + h > -40 && y < vh + 40 && !l.text.isEmpty()) {
                Font f;
                int col;
                switch (l.kind) {
                    case 0 -> {
                        f = Fonts.display(26);
                        col = Ui.lighten(a.c1());
                    }
                    case 1 -> {
                        f = Fonts.inter(Fonts.BOLD, 12);
                        col = MUTED;
                    }
                    case 2 -> {
                        f = Fonts.inter(Fonts.SEMIBOLD, 14);
                        col = SOFT;
                    }
                    case 3 -> {
                        f = Fonts.inter(Fonts.MEDIUM, 15);
                        col = TEXT_BRIGHT;
                    }
                    default -> {
                        f = Fonts.inter(Fonts.MEDIUM, 16);
                        col = SOFT;
                    }
                }
                String txt = l.kind == 1 ? l.text.toUpperCase() : l.text;
                double tw = u.width(txt, f);
                // weich ein- und ausblenden an den Rändern
                double edge = Math.min(y - 70, vh - 60 - y);
                float alpha = (float) Math.max(0, Math.min(1, edge / 90.0));
                u.text(txt, (vw - tw) / 2, y + (l.kind == 0 ? 30 : l.kind == 1 ? 18 : 0), f, c(col, alpha));
            }
            y += h;
        }
        // Kopfleiste
        float bp = u.hp("back");
        u.rr(40, 28, 40, 40, 20, c(0xffffff, 0.06f + 0.06f * bp));
        u.strokeRr(40, 28, 40, 40, 20, c(0xffffff, 0.10f));
        u.drawIcon("arrow-left", 50, 38, 20, c(TEXT), 2f);
        u.hit("back", 40, 28, 40, 40, 20);
        String hint = "Scroll with the mouse wheel · hold Space to speed up · Esc to leave";
        Font hf = Fonts.inter(Fonts.MEDIUM, 12);
        u.text(hint, (vw - u.width(hint, hf)) / 2, vh - 34, hf, c(DIM));
    }

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        userScrolled = true;
        scroll = Math.max(-560, scroll - amount * 60);
        markDirty();
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_SPACE) {
            fast = true;
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(net.minecraft.client.input.KeyEvent event) {
        if (event.key() == com.mojang.blaze3d.platform.InputConstants.KEY_SPACE) {
            fast = false;
            return true;
        }
        return super.keyReleased(event);
    }

    @Override
    protected void onAction(String id) {
        if (id.equals("back")) onClose();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
