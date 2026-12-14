package de.lordmeep.meep.ui;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.Font;
import java.util.ArrayList;
import java.util.List;

/** Allgemeiner Meep-Dialog (Bestätigungen, Warnungen). Aktionen: btn:<id>, check. */
public final class PromptView {

    public enum Tone { INFO, WARN, DANGER }

    public record Button(String id, String label, Ui.Style style, String icon) {}

    public static final class Model {
        public Tone tone = Tone.INFO;
        public String icon = "info", title = "", message = "";
        public String detailsLabel;
        public List<String> details = new ArrayList<>();
        public String checkLabel;
        public boolean checked;
        public List<Button> buttons = new ArrayList<>();
    }

    private PromptView() {
    }

    public static void draw(Ui u, Model m) {
        double vw = u.f.vw, vh = u.f.vh;
        u.rr(0, 0, vw, vh, 0, c(0x05070b, 0.66f));
        u.hit("dlg:backdrop", 0, 0, vw, vh, 0);

        int tc = m.tone == Tone.DANGER ? BAD : m.tone == Tone.WARN ? WARN : lighten(Theme.accent().c1());
        double pad = 30;
        Font bf0 = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
        double need = pad * 2 + (m.buttons.size() >= 3 ? 40 : 0);
        for (Button b : m.buttons) need += Math.max(110, u.width(b.label(), bf0) + (b.icon() != null ? 64 : 40)) + 10;
        double w = Math.min(vw - 40, Math.max(580, need)), x = (vw - w) / 2;
        Font tf = Fonts.display(22), mf = Fonts.inter(Fonts.REGULAR, 13.5f), df = Fonts.inter(Fonts.MEDIUM, 13);
        List<String> title = DisconnectedView.wrap(u, m.title, tf, w - pad * 2, 3);
        List<String> msg = DisconnectedView.wrap(u, m.message, mf, w - pad * 2, 10);
        List<String> details = m.details.size() > 8 ? new ArrayList<>(m.details.subList(0, 7)) : m.details;
        if (m.details.size() > 8) details.add("+ " + (m.details.size() - 7) + " more");

        // Höhe berechnen
        double h = pad + 52 + 18 + title.size() * 30;
        if (!msg.isEmpty()) h += 10 + msg.size() * 21;
        if (!details.isEmpty()) h += 22 + (m.detailsLabel != null ? 22 : 0) + details.size() * 30;
        if (m.checkLabel != null) h += 18 + 44;
        h += 30 + 44 + pad;
        double y = (vh - h) / 2;

        u.shadow(x, y + 16, w, h, 24, 0.55f, 0x000000);
        u.rr(x, y, w, h, 22, c(Theme.DIALOG, 0.98f));
        u.rr(x, y, w, 90, 22, Ui.lg(0, y, 0, y + 90, Ui.alpha(tc, 0.10f), Ui.alpha(tc, 0f)));
        u.strokeRr(x, y, w, h, 22, c(0xffffff, 0.10f));
        u.hit("dlg:panel", x, y, w, h, 22);

        double cy = y + pad;
        u.rr(x + pad, cy, 52, 52, 16, c(tc, 0.14f));
        u.strokeRr(x + pad, cy, 52, 52, 16, c(tc, 0.35f));
        u.drawIcon(m.icon, x + pad + 13, cy + 13, 26, c(tc), 2.2f);
        cy += 52 + 18;
        for (String l : title) {
            u.text(l, x + pad, cy, tf, c(TEXT_BRIGHT));
            cy += 30;
        }
        if (!msg.isEmpty()) {
            cy += 10;
            for (String l : msg) {
                u.text(l, x + pad, cy, mf, c(SOFT));
                cy += 21;
            }
        }
        if (!details.isEmpty()) {
            cy += 22;
            if (m.detailsLabel != null) {
                u.text(m.detailsLabel.toUpperCase(), x + pad, cy, Fonts.inter(Fonts.BOLD, 11), c(MUTED));
                cy += 22;
            }
            for (String d : details) {
                u.rr(x + pad, cy, w - pad * 2, 26, 8, c(0xffffff, 0.04f));
                u.rr(x + pad + 12, cy + 10, 6, 6, 3, c(tc));
                u.text(u.fit(d, df, w - pad * 2 - 40), x + pad + 28, cy + 5, df, c(TEXT));
                cy += 30;
            }
        }
        if (m.checkLabel != null) {
            cy += 18;
            float p = u.hp("check");
            u.rr(x + pad, cy, w - pad * 2, 44, 12, c(0xffffff, 0.035f + 0.03f * p));
            u.strokeRr(x + pad, cy, w - pad * 2, 44, 12, c(0xffffff, 0.07f));
            u.text(m.checkLabel, x + pad + 16, cy + 13, Fonts.inter(Fonts.SEMIBOLD, 13.5f), c(TEXT));
            u.toggle("check", x + w - pad - 16 - 42, cy + 10, m.checked);
            u.hit("check", x + pad, cy, w - pad * 2, 44, 12);
            cy += 44;
        }

        // Buttons: rechtsbündig, der erste links falls 3+
        double by = y + h - pad - 44, bx = x + w - pad;
        Font bf = Fonts.inter(Fonts.SEMIBOLD, 13.5f);
        List<Button> bs = m.buttons;
        int start = bs.size() >= 3 ? 1 : 0;
        for (int i = bs.size() - 1; i >= start; i--) {
            Button b = bs.get(i);
            double bw = Math.max(110, u.width(b.label(), bf) + (b.icon() != null ? 64 : 40));
            bx -= bw;
            u.button("btn:" + b.id(), bx, by, bw, 44, b.label(), b.style(), b.icon());
            bx -= 10;
        }
        if (start == 1) {
            Button b = bs.get(0);
            double bw = Math.max(110, u.width(b.label(), bf) + 40);
            u.button("btn:" + b.id(), x + pad, by, bw, 44, b.label(), b.style(), b.icon());
        }
    }
}
