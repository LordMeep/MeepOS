package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;

/** Erster Start: Begrüßung mit Sprache, Ton, Bedienungshilfen und Sprachausgabe. */
public final class WelcomeView {

    public static final class Model {
        public String language = "English", narrator = "Off";
        public boolean narratorAvailable = true;
    }

    private WelcomeView() {
    }

    public static void draw(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        Theme.Accent a = Theme.accent();
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.55f));
        double w = Math.min(720, vw - 60), h = 520, x = (vw - w) / 2, y = Math.max(20, (vh - h) / 2 - 10);
        u.glass(x, y, w, h, 24);
        // Kopf
        u.logoTile(x + w / 2 - 36, y + 34, 72);
        Font tf = Fonts.display(30);
        String t1 = "Welcome to ";
        double tw = u.width(t1, tf) + u.width("MeepOS", tf);
        double tx = x + w / 2 - tw / 2;
        tx += u.text(t1, tx, y + 124, tf, c(TEXT_BRIGHT));
        u.wordmark(tx, y + 124, tf);
        Font sf = Fonts.inter(Fonts.REGULAR, 14);
        String sub = "Calm by design. A few quick settings before you start – you can change all of them later.";
        for (String line : NotebookView.wrap(u, sub, sf, w - 120)) {
            u.text(line, x + w / 2 - u.width(line, sf) / 2, y + 170, sf, c(MUTED));
            y += 20;
        }
        y -= 20 * (NotebookView.wrap(u, sub, sf, w - 120).size());
        // Kacheln 2 × 2
        double gx = x + 36, gy = y + 222, gap = 14, cw = (w - 72 - gap) / 2, ch = 86;
        tile(u, "wl:language", gx, gy, cw, ch, "globe", 0x67e8f9, "Language", m.language);
        tile(u, "wl:audio", gx + cw + gap, gy, cw, ch, "music", 0xf472b6, "Music & Sounds", "Volume and sound mix");
        tile(u, "wl:access", gx, gy + ch + gap, cw, ch, "eye", 0x4ade80, "Accessibility", "Text, contrast and motion");
        tile(u, "wl:narrator", gx + cw + gap, gy + ch + gap, cw, ch, "speaker", 0xfbbf24, "Narrator",
                m.narratorAvailable ? m.narrator + " · click to change" : "Not available on this system");
        // Weiter
        double by = gy + 2 * ch + gap + 30;
        u.button("wl:continue", x + w / 2 - 110, by, 220, 46, "Let's go", Ui.Style.PRIMARY, "arrow-right");
        Font hf = Fonts.inter(Fonts.MEDIUM, 11.5f);
        String hint = "Enter to continue";
        u.text(hint, x + w / 2 - u.width(hint, hf) / 2, by + 58, hf, c(DIM));
    }

    private static void tile(Ui u, String id, double x, double y, double w, double h, String icon, int col, String title, String sub) {
        float p = u.hp(id);
        Theme.Accent a = Theme.accent();
        u.rr(x, y, w, h, 16, c(0xffffff, 0.04f + 0.05f * p));
        u.strokeRr(x, y, w, h, 16, p > 0 ? c(lighten(a.c1()), 0.25f + 0.45f * p) : c(0xffffff, 0.08f));
        u.rr(x + 18, y + h / 2 - 22, 44, 44, 13, c(col, 0.14f));
        u.drawIcon(icon, x + 29, y + h / 2 - 11, 22, c(col), 2f);
        Font tf = Fonts.inter(Fonts.SEMIBOLD, 15), sf = Fonts.inter(Fonts.REGULAR, 12.5f);
        u.text(title, x + 78, y + h / 2 - 22, tf, c(TEXT_BRIGHT));
        u.text(u.fit(sub, sf, w - 120), x + 78, y + h / 2 + 2, sf, c(MUTED));
        u.drawIcon("chevron-right", x + w - 34, y + h / 2 - 8, 16, c(p > 0 ? SOFT : DIM), 2f);
        u.hit(id, x, y, w, h, 16);
    }
}
