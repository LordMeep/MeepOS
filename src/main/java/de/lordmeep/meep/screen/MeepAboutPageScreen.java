package de.lordmeep.meep.screen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.Blaze3D;

import de.lordmeep.meep.mixin.CreditsScreenAccessor;
import de.lordmeep.meep.mixin.OptionsSubScreenAccessor;
import de.lordmeep.meep.mixin.TelemetryInfoAccessor;
import de.lordmeep.meep.ui.SettingsListView;
import de.lordmeep.meep.ui.SettingsListView.Kind;
import de.lordmeep.meep.ui.SettingsListView.Row;
import de.lordmeep.meep.ui.SettingsListView.Section;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.CreditsAndAttributionScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.WinScreen;
import net.minecraft.client.gui.screens.options.OnlineOptionsScreen;
import net.minecraft.client.gui.screens.telemetry.TelemetryInfoScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.telemetry.TelemetryEventType;
import net.minecraft.client.telemetry.TelemetryProperty;
import net.minecraft.util.CommonLinks;

/**
 * Unterseiten von Settings › About: Online, Telemetry data, Credits &amp; attribution – im Settings-Layout.
 * Online bedient den unsichtbar mitlaufenden Vanilla-Screen (Freundesliste, Bestätigungen …).
 */
public class MeepAboutPageScreen extends MeepScreen {

    public enum Kind2 { ONLINE, TELEMETRY, CREDITS, LICENSES }

    private final Kind2 kind;
    private final Screen vanilla, parent;
    private final TextField search = new TextField("", "Search all settings", 48);
    private boolean ready;
    private final List<AbstractWidget> widgets = new ArrayList<>();
    private final Map<String, Runnable> actions = new HashMap<>();
    private final Map<String, String> info = new HashMap<>(), titles = new HashMap<>();
    private double scroll;

    private MeepAboutPageScreen(Kind2 kind, Screen vanilla, Screen parent, String title) {
        super(title);
        this.kind = kind;
        this.vanilla = vanilla;
        this.parent = parent;
    }

    public static MeepAboutPageScreen online(OnlineOptionsScreen s) {
        return new MeepAboutPageScreen(Kind2.ONLINE, s, ((OptionsSubScreenAccessor) s).meep$lastScreen(), "Online");
    }

    public static MeepAboutPageScreen telemetry(TelemetryInfoScreen s) {
        return new MeepAboutPageScreen(Kind2.TELEMETRY, s, ((TelemetryInfoAccessor) s).meep$lastScreen(), "Telemetry data");
    }

    public static MeepAboutPageScreen credits(CreditsAndAttributionScreen s) {
        return new MeepAboutPageScreen(Kind2.CREDITS, s, ((CreditsScreenAccessor) s).meep$lastScreen(), "Credits & attribution");
    }

    /** MeepOS' eigene Seite: Lizenz, KI-Hinweis, Sounds, Schriften */
    public static MeepAboutPageScreen licenses(Screen parent) {
        return new MeepAboutPageScreen(Kind2.LICENSES, null, parent, "Licenses & credits");
    }

    @Override
    protected void init() {
        super.init();
        fields.put("f:search", search);
        if (kind == Kind2.ONLINE) {
            // Bei jedem Öffnen neu aufbauen (z. B. nach dem Freundesliste-Dialog)
            try {
                vanilla.init(width, height);
            } catch (Throwable t) {
                System.err.println("[Meep] OnlineOptionsScreen init: " + t);
            }
            widgets.clear();
            widgets.addAll(VanillaWidgets.all(vanilla));
            ready = true;
        }
    }

    // ---------- Inhalt ----------

    private Row text(String id, String text, boolean dim) {
        Row r = new Row();
        r.id = id;
        r.kind = Kind.TEXT;
        r.label = text;
        r.dim = dim;
        return r;
    }

    private Row link(String id, String label, String sub, boolean external, String help, Runnable action) {
        Row r = new Row();
        r.id = id;
        r.kind = Kind.LINK;
        r.label = label;
        r.sub = sub;
        r.external = external;
        actions.put(id, action);
        titles.put(id, label);
        info.put(id, help);
        return r;
    }

    private List<Section> online() {
        List<Section> out = new ArrayList<>();
        if (!ready) return out;
        Section cur = null;
        int i = 0;
        for (AbstractWidget w : widgets) {
            if (!w.visible) continue;
            String id = "w" + (i++);
            if (w instanceof AbstractStringWidget) {
                String t = VanillaWidgets.strip(w.getMessage().getString());
                if (t.isBlank() || t.equals(VanillaWidgets.strip(vanilla.getTitle().getString()))) continue;
                cur = new Section(t);
                out.add(cur);
                continue;
            }
            if (!(w instanceof AbstractButton)) continue;
            if (VanillaWidgets.key(w).equals("gui.done")) continue;
            if (cur == null) {
                cur = new Section(null);
                out.add(cur);
            }
            Row r = new Row();
            r.id = id;
            String tip = VanillaWidgets.tooltip(w);
            if (w instanceof CycleButton<?> cb) {
                String name = VanillaWidgets.name(w);
                r.label = name;
                if (cb.getValue() instanceof Boolean b) {
                    r.kind = Kind.TOGGLE;
                    r.on = b;
                } else {
                    r.kind = Kind.CYCLE;
                    String msg = VanillaWidgets.strip(w.getMessage().getString());
                    r.value = msg.startsWith(name + ": ") ? msg.substring(name.length() + 2) : msg;
                }
            } else {
                r.kind = Kind.LINK;
                r.label = VanillaWidgets.strip(w.getMessage().getString()).replaceAll("\\.\\.\\.$|…$", "");
                r.external = true;
            }
            r.enabled = w.isActive();
            if (!r.enabled && tip != null && !tip.isBlank()) r.sub = tip;
            actions.put(id, () -> VanillaWidgets.click(w));
            titles.put(id, r.label);
            info.put(id, tip == null || tip.isBlank() ? r.label : tip);
            cur.rows.add(r);
        }
        return out;
    }

    private List<Section> telemetryPage() {
        List<Section> out = new ArrayList<>();
        Section intro = new Section(null);
        intro.rows.add(text("desc", VanillaWidgets.strip(I18n.get("telemetry_info.screen.description")), false));
        boolean extraAvailable = minecraft.extraTelemetryAvailable();
        if (extraAvailable) {
            Row r = new Row();
            r.id = "optin";
            r.kind = Kind.TOGGLE;
            r.label = VanillaWidgets.strip(I18n.get("telemetry_info.opt_in.description"));
            r.on = minecraft.options.telemetryOptInExtra().get();
            actions.put("optin", () -> {
                minecraft.options.telemetryOptInExtra().set(!minecraft.options.telemetryOptInExtra().get());
                minecraft.options.save();
            });
            titles.put("optin", "Optional data");
            info.put("optin", "Also send the optional data marked below.");
            intro.rows.add(r);
        }
        out.add(intro);

        Section links = new Section(null);
        links.rows.add(link("feedback", I18n.get("telemetry_info.button.give_feedback"), "Opens minecraft.net", true,
                "Tell Mojang what you think.", () -> ConfirmLinkScreen.confirmLinkNow(this, CommonLinks.RELEASE_FEEDBACK)));
        links.rows.add(link("privacy", I18n.get("telemetry_info.button.privacy_statement"), "Opens the Microsoft privacy statement", true,
                "What Microsoft does with this data.", () -> ConfirmLinkScreen.confirmLinkNow(this, CommonLinks.PRIVACY_STATEMENT)));
        links.rows.add(link("data", I18n.get("telemetry_info.button.show_data"), "Opens the folder with the data sent so far", true,
                "Every event Minecraft has sent is saved here.", () -> Blaze3D.openPath(minecraft.getTelemetryManager().getLogDirectory())));
        out.add(links);

        boolean optIn = minecraft.telemetryOptInExtra();
        for (TelemetryEventType type : TelemetryEventType.values()) {
            String title = VanillaWidgets.strip(type.title().getString());
            String key = !type.isOptIn() ? "telemetry.event.required" : optIn ? "telemetry.event.optional" : "telemetry.event.optional.disabled";
            Section s = new Section(VanillaWidgets.strip(I18n.get(key, title)));
            boolean active = !type.isOptIn() || optIn;
            s.rows.add(text("ev." + type.id(), VanillaWidgets.strip(type.description().getString()), !active));
            StringBuilder props = new StringBuilder();
            for (TelemetryProperty<?> p : type.properties()) {
                if (props.length() > 0) props.append("  ·  ");
                props.append(VanillaWidgets.strip(p.title().getString()));
            }
            if (props.length() > 0) s.rows.add(text("props." + type.id(), props.toString(), true));
            out.add(s);
        }
        return out;
    }

    private List<Section> creditsPage() {
        List<Section> out = new ArrayList<>();
        Section s = new Section(null);
        s.rows.add(link("credits", I18n.get("credits_and_attribution.button.credits"), "The end credits with everyone who made Minecraft", false,
                "Plays the end credits. Press Esc to leave them.",
                () -> minecraft.gui.setScreen(new MeepCreditsScreen(this))));
        s.rows.add(link("attribution", I18n.get("credits_and_attribution.button.attribution"), "Third-party content used in Minecraft", true,
                "Opens the attribution page on minecraft.net.", () -> ConfirmLinkScreen.confirmLinkNow(this, CommonLinks.ATTRIBUTION)));
        s.rows.add(link("licenses", I18n.get("credits_and_attribution.button.licenses"), "Open-source licenses", true,
                "Opens the license page on minecraft.net.", () -> ConfirmLinkScreen.confirmLinkNow(this, CommonLinks.LICENSES)));
        out.add(s);
        return out;
    }

    private static final String[] LICENSE_FILES = {"NOTICE.txt", "LGPL-3.0.txt", "GPL-3.0.txt", "OFL-Inter.txt", "OFL-JetBrainsMono.txt", "OFL-SpaceGrotesk.txt"};

    /** Lizenztexte aus der Mod in einen Ordner kopieren und den öffnen */
    private void openLicenseFiles() {
        try {
            java.nio.file.Path dir = net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("meepos-licenses");
            java.nio.file.Files.createDirectories(dir);
            for (String f : LICENSE_FILES)
                try (var in = MeepAboutPageScreen.class.getResourceAsStream("/assets/meepos/licenses/" + f)) {
                    if (in != null) java.nio.file.Files.copy(in, dir.resolve(f), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            Blaze3D.openPath(dir);
        } catch (Exception e) {
            System.err.println("[Meep] Lizenzen: " + e);
        }
    }

    private List<Section> licensesPage() {
        List<Section> out = new ArrayList<>();
        Section made = new Section("Made by LordMeep");
        made.rows.add(text("made", "MeepOS is a passion project by LordMeep: a calm, modern interface for Minecraft that stays fully under your control.", false));
        made.rows.add(text("ai", "Made with help from AI. I'm not a professional programmer, so I write MeepOS together with AI. Every idea, every screen and "
                + "every detail is planned, tested and fine-tuned by me – over 60 builds so far, each one played, broken and fixed again. "
                + "It took a lot of time and love, and it keeps getting better with every update.", false));
        out.add(made);

        Section lic = new Section("License");
        lic.rows.add(text("lgpl", "MeepOS is free software under the GNU Lesser General Public License v3.0 (LGPL-3.0). You may use, study, change and "
                + "share its code, as long as changed versions stay under the same license. Add-ons may use the MeepOS API under any license.", false));
        lic.rows.add(text("brand", "The MeepOS name and logo are not part of the license and may not be used for modified versions.", true));
        lic.rows.add(link("files", "Full license texts", "LGPL-3.0, GPL-3.0 and the font licenses", true,
                "Copies the license texts into your config folder (meepos-licenses) and opens it.", this::openLicenseFiles));
        out.add(lic);

        Section art = new Section("Sounds, music & art");
        art.rows.add(text("sounds", "All sounds and music were generated for MeepOS. The classical pieces are public-domain compositions, synthesized "
                + "for MeepOS – no third-party recordings are used.", false));
        art.rows.add(text("art", "Icons, logo and interface are drawn by MeepOS itself.", false));
        out.add(art);

        Section fonts = new Section("Fonts · SIL Open Font License 1.1");
        fonts.rows.add(text("inter", "Inter – © 2016 The Inter Project Authors", false));
        fonts.rows.add(text("jbmono", "JetBrains Mono – © 2020 The JetBrains Mono Project Authors", false));
        fonts.rows.add(text("grotesk", "Space Grotesk – © 2020 The Space Grotesk Project Authors", false));
        out.add(fonts);

        Section built = new Section("Built with");
        built.rows.add(text("fabric", "Fabric Loader and Fabric API (Apache License 2.0). Thank you to the Fabric team.", false));
        built.rows.add(text("mojang", "Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.", true));
        out.add(built);
        return out;
    }

    // ---------- Zeichnen ----------

    @Override
    protected boolean redrawAllOnHover() {
        return true; // die Infozeile unten erklärt die Zeile unter der Maus
    }

    @Override
    protected void draw(Ui u) {
        actions.clear();
        info.clear();
        titles.clear();
        SettingsListView.Model m = new SettingsListView.Model();
        m.search = search;
        MeepSettingsScreen.fillTabs(m, minecraft);
        m.active = "about";
        m.title = getTitle().getString();
        m.subtitle = switch (kind) {
            case ONLINE -> "About · Realms, servers and friends";
            case TELEMETRY -> "About · What Minecraft sends to Mojang";
            case CREDITS -> "About · The people and projects behind Minecraft";
            case LICENSES -> "About · How MeepOS is made and what you may do with it";
        };
        m.sections = switch (kind) {
            case ONLINE -> online();
            case TELEMETRY -> telemetryPage();
            case CREDITS -> creditsPage();
            case LICENSES -> licensesPage();
        };
        m.scroll = scroll;
        String hov = frame.hover, rid = hov == null || hov.indexOf(':') < 0 ? null : hov.substring(hov.indexOf(':') + 1);
        if (rid != null && titles.containsKey(rid)) {
            m.infoTitle = titles.get(rid);
            m.infoText = info.getOrDefault(rid, "");
        } else {
            m.infoTitle = getTitle().getString();
            m.infoText = "Press Esc or the back arrow to return to About.";
        }
        SettingsListView.draw(u, m);
        scroll = m.scroll;
    }

    @Override
    protected String redrawKey() {
        return kind == Kind2.TELEMETRY ? String.valueOf(minecraft.options.telemetryOptInExtra().get()) : "";
    }

    // ---------- Eingabe ----------

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        if (vx >= SettingsListView.SIDEBAR) scroll -= amount * 60;
        return true;
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        // Suche gehört zur Settings-Seite: dorthin wechseln
        if (!tf.text.isEmpty()) {
            MeepSettingsScreen.rememberTab("about");
            MeepSettingsScreen.pendingSearch = tf.text;
            onClose();
        }
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    protected void onAction(String id) {
        int c = id.indexOf(':');
        String k = c > 0 ? id.substring(0, c) : id, rid = c > 0 ? id.substring(c + 1) : "";
        switch (k) {
            case "back" -> onClose();
            case "tab" -> {
                if (!rid.equals("about")) {
                    MeepSettingsScreen.rememberTab(rid);
                    MeepSettingsScreen.pendingTab = rid;
                }
                onClose();
            }
            case "row", "next", "prev" -> {
                Runnable a = actions.get(rid);
                if (a != null) a.run();
            }
            default -> {
            }
        }
        markDirty();
    }
}
