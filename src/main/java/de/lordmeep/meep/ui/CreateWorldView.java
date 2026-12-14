package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.DIM;
import static de.lordmeep.meep.ui.Theme.MUTED;
import static de.lordmeep.meep.ui.Theme.SOFT;
import static de.lordmeep.meep.ui.Theme.TEXT;
import static de.lordmeep.meep.ui.Theme.TEXT_BRIGHT;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.util.ArrayList;
import java.util.List;

/**
 * „Create world“ als eigene Seite mit Tabs Game / World / More und Vorschau rechts. Reines Java.
 * Aktionen: crumb, tab:*, mode:i, diff:i, cheats, notes, type:i, customize, structures, bonus, open:*, advanced, create,
 * plus Seitenleiste.
 */
public final class CreateWorldView {

    public static final String[] MODES = {"Survival", "Hardcore", "Creative"};
    public static final String[] MODE_INFO = {"Gather, craft and survive. You can respawn.", "Hard difficulty and only one life.", "Unlimited blocks, flying, no damage."};
    public static final String[] DIFFS = {"Peaceful", "Easy", "Normal", "Hard"};

    public static final class Model {
        public String account = "Player";
        public boolean wrapped;
        public String tab = "game";
        public TextField name, seed;
        public String folder = "";
        public int mode, difficulty = 2;
        public boolean cheats, notes = true, structures = true, bonus;
        public List<String> types = new ArrayList<>();
        public int type;
        public boolean busy, customizable;
        public int rulesChanged, experiments, dataPacks;
    }

    private CreateWorldView() {
    }

    public static void draw(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.74f));
        ShellView.sidebar(u, "singleplayer", m.account, m.wrapped);
        double x0 = ShellView.contentLeft() + 36, right = vw - 36;

        // Brotkrumen + Titel
        Font bf = Fonts.inter(Fonts.MEDIUM, 12.5f);
        float cp = u.hp("crumb");
        double bw = u.text("Singleplayer", x0, 30, bf, c(Ui.mix(0x7dd3fc, 0xbae6fd, cp)));
        u.hit("crumb", x0 - 4, 26, bw + 8, 22, 6);
        double bx = x0 + bw + u.text("  /  ", x0 + bw, 30, bf, c(DIM));
        u.text("Create world", bx, 30, bf, c(SOFT));
        u.text("Create world", x0, 50, Fonts.display(30), c(TEXT_BRIGHT));

        // Tabs
        String[][] tabs = {{"game", "Game"}, {"world", "World"}, {"more", "More"}};
        double tx = x0, ty = 100;
        Font tf = Fonts.inter(Fonts.SEMIBOLD, 13);
        u.rr(tx - 4, ty - 4, 3 * 96 + 8, 40, 13, c(0xffffff, 0.04f));
        for (String[] t : tabs) {
            boolean on = m.tab.equals(t[0]);
            float p = u.hp("tab:" + t[0]);
            if (on) u.rr(tx, ty, 92, 32, 10, c(0xffffff, 0.1f));
            else if (p > 0) u.rr(tx, ty, 92, 32, 10, c(0xffffff, 0.05f * p));
            u.textMid(t[1], tx + 46 - u.width(t[1], tf) / 2, ty + 16, tf, c(on ? TEXT_BRIGHT : MUTED));
            u.hit("tab:" + t[0], tx, ty, 92, 32, 10);
            tx += 96;
        }

        double pw = 300, lx = x0, lw = right - pw - 28 - x0, top = 160;
        switch (m.tab) {
            case "world" -> worldTab(u, m, lx, top, lw);
            case "more" -> moreTab(u, m, lx, top, lw);
            default -> gameTab(u, m, lx, top, lw);
        }
        preview(u, m, right - pw, top - 60, pw, vh - (top - 60) - 32);
        ShellView.overlay(u);
    }

    private static void label(Ui u, String t, double x, double y) {
        u.text(t, x, y, Fonts.inter(Fonts.SEMIBOLD, 12.5f), c(SOFT));
    }

    private static double segmented(Ui u, String prefix, String[] items, int selected, double x, double y, boolean disabled) {
        Font f = Fonts.inter(Fonts.SEMIBOLD, 13);
        double sx = x;
        Theme.Accent a = Theme.accent();
        for (int i = 0; i < items.length; i++) {
            String id = prefix + i;
            boolean on = selected == i;
            float p = disabled ? 0 : u.hp(id);
            double w = u.width(items[i], f) + 32;
            if (on) {
                u.rr(sx, y, w, 36, 10, Ui.lg(sx, 0, sx + w, 0, Ui.alpha(a.c1(), disabled ? 0.12f : 0.28f), Ui.alpha(a.c2(), disabled ? 0.1f : 0.26f)));
                u.strokeRr(sx, y, w, 36, 10, c(lighten(a.c1()), disabled ? 0.2f : 0.5f));
            } else {
                u.rr(sx, y, w, 36, 10, c(0xffffff, 0.04f + 0.04f * p));
                u.strokeRr(sx, y, w, 36, 10, c(0xffffff, 0.09f));
            }
            u.textMid(items[i], sx + 16, y + 18, f, c(disabled ? DIM : on ? TEXT_BRIGHT : SOFT));
            if (!disabled) u.hit(id, sx, y, w, 36, 10);
            sx += w + 8;
        }
        return sx;
    }

    private static void toggleRow(Ui u, String id, String title, String sub, boolean on, boolean disabled, double x, double y, double w) {
        float p = disabled ? 0 : u.hp(id);
        u.rr(x, y, w, 56, 14, c(0xffffff, 0.035f + 0.03f * p));
        u.strokeRr(x, y, w, 56, 14, c(0xffffff, 0.07f));
        u.text(title, x + 16, y + 11, Fonts.inter(Fonts.SEMIBOLD, 13.5f), c(disabled ? DIM : TEXT));
        u.text(u.fit(sub, Fonts.inter(Fonts.REGULAR, 12), w - 100), x + 16, y + 31, Fonts.inter(Fonts.REGULAR, 12), c(DIM));
        if (disabled) {
            // ausgegraut und nicht anklickbar (auch der Schalter selbst nicht)
            u.withAlpha(0.35f, () -> u.toggle(id, x + w - 16 - 44, y + 15, false));
            u.f.hits.removeIf(h -> h.id().equals(id));
        } else {
            u.toggle(id, x + w - 16 - 44, y + 15, on);
            u.hit(id, x, y, w, 56, 14);
        }
    }

    private static void gameTab(Ui u, Model m, double x, double y, double w) {
        label(u, "World name", x, y);
        u.textField("f:name", x, y + 22, w, 46, m.name, Fonts.inter(Fonts.MEDIUM, 14.5f), m.folder.isEmpty() ? null : "folder: " + m.folder, DIM);
        y += 22 + 46 + 22;
        label(u, "Game mode", x, y);
        double gap = 12, cw = (w - 2 * gap) / 3, ch = 108;
        Theme.Accent a = Theme.accent();
        String[] icons = {"person", "alert", "box"};
        for (int i = 0; i < 3; i++) {
            double cx = x + i * (cw + gap), cy = y + 22;
            String id = "mode:" + i;
            boolean on = m.mode == i;
            float p = u.hp(id);
            if (on) {
                u.rr(cx, cy, cw, ch, 16, Ui.lg(cx, cy, cx + cw, cy + ch, Ui.alpha(a.c1(), 0.20f), Ui.alpha(a.c2(), 0.14f)));
                u.strokeRr(cx, cy, cw, ch, 16, c(lighten(a.c1()), 0.6f));
                u.rr(cx + cw - 34, cy + 12, 22, 22, 11, c(lighten(a.c1())));
                u.drawIcon("check", cx + cw - 30, cy + 16, 14, c(0x0b0f17), 2.6f);
            } else {
                u.rr(cx, cy, cw, ch, 16, c(0xffffff, 0.04f + 0.04f * p));
                u.strokeRr(cx, cy, cw, ch, 16, c(0xffffff, 0.08f + 0.06f * p));
            }
            int ic = i == 1 ? 0xf87171 : i == 2 ? 0xc4b5fd : 0x86efac;
            u.drawIcon(icons[i], cx + 16, cy + 16, 22, c(ic), 2f);
            u.text(MODES[i], cx + 16, cy + 48, Fonts.inter(Fonts.BOLD, 15), c(on ? TEXT_BRIGHT : TEXT));
            List<String> lines = DisconnectedView.wrap(u, MODE_INFO[i], Fonts.inter(Fonts.REGULAR, 12), cw - 32, 2);
            for (int l = 0; l < lines.size(); l++) u.text(lines.get(l), cx + 16, cy + 70 + l * 16, Fonts.inter(Fonts.REGULAR, 12), c(MUTED));
            u.hit(id, cx, cy, cw, ch, 16);
        }
        y += 22 + ch + 22;
        boolean hard = m.mode == 1;
        label(u, "Difficulty", x, y);
        segmented(u, "diff:", DIFFS, hard ? 3 : m.difficulty, x, y + 22, hard);
        y += 22 + 36 + 22;
        double half = (w - 12) / 2;
        toggleRow(u, "cheats", "Allow cheats", hard ? "Not available in Hardcore" : "Commands like /gamemode and /tp", m.cheats && !hard, hard, x, y, half);
        toggleRow(u, "notes", "Meep Notes folder", "Create a notes folder for this world", m.notes, false, x + half + 12, y, half);
    }

    private static void worldTab(Ui u, Model m, double x, double y, double w) {
        label(u, "World type", x, y);
        String[] names = m.types.toArray(new String[0]);
        // Bei vielen Typen umbrechen
        Font f = Fonts.inter(Fonts.SEMIBOLD, 13);
        double sx = x, sy = y + 22;
        Theme.Accent a = Theme.accent();
        for (int i = 0; i < names.length; i++) {
            double bw = u.width(names[i], f) + 32;
            if (sx + bw > x + w) {
                sx = x;
                sy += 44;
            }
            String id = "type:" + i;
            boolean on = m.type == i;
            float p = u.hp(id);
            if (on) {
                u.rr(sx, sy, bw, 36, 10, Ui.lg(sx, 0, sx + bw, 0, Ui.alpha(a.c1(), 0.28f), Ui.alpha(a.c2(), 0.26f)));
                u.strokeRr(sx, sy, bw, 36, 10, c(lighten(a.c1()), 0.5f));
            } else {
                u.rr(sx, sy, bw, 36, 10, c(0xffffff, 0.04f + 0.04f * p));
                u.strokeRr(sx, sy, bw, 36, 10, c(0xffffff, 0.09f));
            }
            u.textMid(names[i], sx + 16, sy + 18, f, c(on ? TEXT_BRIGHT : SOFT));
            u.hit(id, sx, sy, bw, 36, 10);
            sx += bw + 8;
        }
        if (m.customizable) {
            double bw = u.width("Customize", f) + 56;
            if (sx + bw > x + w) {
                sx = x;
                sy += 44;
            }
            u.button("customize", sx, sy, bw, 36, "Customize", Ui.Style.SECONDARY, "sliders");
        }
        y = sy + 36 + 22;
        label(u, "Seed", x, y);
        u.textField("f:seed", x, y + 22, w, 46, m.seed, Fonts.inter(Fonts.MEDIUM, 14.5f), null, 0);
        u.text("Leave empty for a random seed. Words work too.", x, y + 22 + 46 + 8, Fonts.inter(Fonts.REGULAR, 12), c(DIM));
        y += 22 + 46 + 36;
        double half = (w - 12) / 2;
        toggleRow(u, "structures", "Generate structures", "Villages, temples, cities …", m.structures, false, x, y, half);
        boolean hard = m.mode == 1;
        toggleRow(u, "bonus", "Bonus chest", hard ? "Not available in Hardcore" : "A small starter chest at spawn", m.bonus && !hard, hard, x + half + 12, y, half);
    }

    private static void moreTab(Ui u, Model m, double x, double y, double w) {
        String[][] rows = {
                {"open:rules", "sliders", "Game rules", "Keep inventory, daylight cycle, mob griefing …",
                        m.rulesChanged == 0 ? "Defaults" : m.rulesChanged + " changed"},
                {"open:experiments", "flask", "Experiments", "Try upcoming features before they release",
                        m.experiments == 0 ? "Off" : m.experiments + " on"},
                {"open:datapacks", "layers", "Data packs", "Add or reorder data packs for this world",
                        m.dataPacks + " active"}};
        Theme.Accent a = Theme.accent();
        double rh = 76;
        for (String[] r : rows) {
            float p = u.hp(r[0]);
            boolean set = !r[4].equals("Defaults") && !r[4].equals("Off") && !(r[0].equals("open:datapacks") && m.dataPacks <= 1);
            u.rr(x, y, w, rh, 16, c(0xffffff, 0.035f + 0.035f * p));
            u.strokeRr(x, y, w, rh, 16, c(0xffffff, 0.07f + 0.05f * p));
            u.rr(x + 18, y + 18, 40, 40, 12, Ui.lg(x + 18, y + 18, x + 58, y + 58, Ui.alpha(a.c1(), 0.28f), Ui.alpha(a.c2(), 0.22f)));
            u.drawIcon(r[1], x + 27, y + 27, 22, c(lighten(a.c1())), 2f);
            u.text(r[2], x + 74, y + 18, Fonts.inter(Fonts.SEMIBOLD, 15), c(TEXT_BRIGHT));
            u.text(r[3], x + 74, y + 41, Fonts.inter(Fonts.REGULAR, 12.5f), c(MUTED));
            Font cf = Fonts.inter(Fonts.BOLD, 11);
            double cw = u.width(r[4], cf) + 18, cx = x + w - 46 - cw;
            u.rr(cx, y + 26, cw, 24, 8, set ? c(a.c1(), 0.18f) : c(0xffffff, 0.06f));
            u.textMid(r[4], cx + 9, y + 38, cf, c(set ? lighten(a.c1()) : MUTED));
            u.drawIcon("chevron-right", x + w - 36, y + 28, 20, c(p > 0 ? TEXT : MUTED), 2f);
            u.hit(r[0], x, y, w, rh, 16);
            y += rh + 10;
        }
        y += 8;
        Font lf = Fonts.inter(Fonts.MEDIUM, 12.5f);
        float lp = u.hp("advanced");
        String link = "Open the vanilla screen instead";
        double lw = u.text(link, x + 4, y, lf, c(Ui.mix(DIM, SOFT, lp)));
        u.hit("advanced", x, y - 4, lw + 8, 22, 6);
    }

    private static void preview(Ui u, Model m, double x, double y, double w, double h) {
        u.beginCard("preview", x, y, w, h, 20);
        u.glass(x, y, w, h, 20);
        WorldsView.artwork(u, null, m.mode == 1 ? 0xf87171 : m.mode == 2 ? 0xa78bfa : 0x4ade80,
                m.mode == 1 ? 0x7f1d1d : m.mode == 2 ? 0x4338ca : 0x0e7490, x, y, w, 130, 20, false);
        Font cf = Fonts.inter(Fonts.BOLD, 11);
        String mode = MODES[m.mode];
        double cw = u.width(mode, cf) + 16;
        u.rr(x + 14, y + 14, cw, 22, 7, c(0x000000, 0.45f));
        u.textMid(mode, x + 22, y + 25, cf, c(0xffffff));

        double px = x + 22, py = y + 130 + 20;
        String name = m.name.text.isBlank() ? "New World" : m.name.text;
        u.text(u.fit(name, Fonts.display(20), w - 44), px, py, Fonts.display(20), c(TEXT_BRIGHT));
        py += 40;
        String seed = m.seed.text.isBlank() ? "Random" : m.seed.text;
        String[][] rows = {
                {"Difficulty", m.mode == 1 ? "Hard" : DIFFS[m.difficulty]},
                {"Cheats", m.mode == 1 ? "Off" : m.cheats ? "On" : "Off"},
                {"World type", m.types.isEmpty() ? "Default" : m.types.get(Math.min(m.type, m.types.size() - 1))},
                {"Seed", seed},
                {"Structures", m.structures ? "On" : "Off"},
                {"Notes folder", m.notes ? "Yes" : "No"}};
        Font lf = Fonts.inter(Fonts.REGULAR, 12.5f), vf = Fonts.inter(Fonts.SEMIBOLD, 12.5f);
        for (String[] r : rows) {
            u.text(r[0], px, py, lf, c(MUTED));
            u.text(u.fit(r[1], vf, w - 44 - 100), px + 100, py, vf, c(TEXT));
            py += 24;
        }
        u.button("create", x + 22, y + h - 22 - 48, w - 44, 48, m.busy ? "Creating…" : "Create world", Ui.Style.PRIMARY, m.busy ? null : "plus");
        u.endCard();
    }
}
