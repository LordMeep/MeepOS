package de.lordmeep.meep.screen;

import java.util.Collection;
import java.util.function.Consumer;

import de.lordmeep.meep.mixin.BackupConfirmScreenAccessor;
import de.lordmeep.meep.mixin.ConfirmExperimentalAccessor;
import de.lordmeep.meep.mixin.ConfirmScreenAccessor;
import de.lordmeep.meep.mixin.ExperimentsScreenAccessor;
import de.lordmeep.meep.ui.PromptView;
import de.lordmeep.meep.ui.Ui;

import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.screens.BackupConfirmScreen;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.worldselection.ConfirmExperimentalFeaturesScreen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.packs.repository.Pack;

/** Meep-Version der Vanilla-Bestätigungsdialoge (ConfirmScreen, Backup-Abfrage, Experimental-Warnung). */
public class MeepPromptScreen extends MeepScreen {

    private final PromptView.Model model;
    private final Consumer<String> onButton;
    private final String escapeId;
    private boolean done;

    private MeepPromptScreen(Component title, PromptView.Model model, String escapeId, Consumer<String> onButton) {
        super(title.getString());
        this.model = model;
        this.escapeId = escapeId;
        this.onButton = onButton;
    }

    private static String key(Component c) {
        return c != null && c.getContents() instanceof TranslatableContents tc ? tc.getKey() : "";
    }

    private static String str(Component c) {
        return c == null ? "" : c.getString().replaceAll("§.", "");
    }

    // ---------- Fabriken ----------

    public static MeepPromptScreen of(ConfirmScreen vanilla) {
        ConfirmScreenAccessor acc = (ConfirmScreenAccessor) vanilla;
        BooleanConsumer cb = acc.meep$callback();
        PromptView.Model m = new PromptView.Model();
        m.title = str(vanilla.getTitle());
        m.message = str(acc.meep$message());
        String k = key(vanilla.getTitle());
        if (k.equals("dataPack.validation.failed")) {
            m.tone = PromptView.Tone.DANGER;
            m.icon = "alert";
            m.title = "Data pack couldn't be loaded";
            if (m.message.isBlank()) m.message = "One of the selected data packs failed to load. It may be made for a different Minecraft version "
                    + "or contain broken files. Go back to change your selection, or reset to the default packs.";
        } else if (k.contains("delete") || k.contains("Delete")) {
            m.tone = PromptView.Tone.DANGER;
            m.icon = "trash";
        } else if (k.contains("warning") || k.contains("Warning") || k.contains("unsafe")) {
            m.tone = PromptView.Tone.WARN;
            m.icon = "alert";
        } else {
            m.icon = "info";
        }
        String yes = str(acc.meep$yes()), no = str(acc.meep$no());
        boolean danger = m.tone == PromptView.Tone.DANGER && !k.equals("dataPack.validation.failed");
        m.buttons.add(new PromptView.Button("no", no.isBlank() ? "No" : no, Ui.Style.SECONDARY, null));
        m.buttons.add(new PromptView.Button("yes", yes.isBlank() ? "Yes" : yes, danger ? Ui.Style.DANGER : Ui.Style.PRIMARY, null));
        return new MeepPromptScreen(vanilla.getTitle(), m, "no", id -> cb.accept("yes".equals(id)));
    }

    public static MeepPromptScreen of(BackupConfirmScreen vanilla) {
        BackupConfirmScreenAccessor acc = (BackupConfirmScreenAccessor) vanilla;
        PromptView.Model m = new PromptView.Model();
        String k = key(vanilla.getTitle());
        m.tone = k.contains("experimental") || k.contains("downgrade") ? PromptView.Tone.WARN : PromptView.Tone.INFO;
        m.icon = k.contains("experimental") ? "flask" : "alert";
        m.title = str(vanilla.getTitle());
        m.message = str(acc.meep$description());
        if (acc.meep$promptForCacheErase()) m.checkLabel = I18n.get("selectWorld.backupEraseCache");
        m.buttons.add(new PromptView.Button("cancel", "Cancel", Ui.Style.SECONDARY, null));
        m.buttons.add(new PromptView.Button("skip", I18n.get("selectWorld.backupJoinSkipButton"), Ui.Style.SECONDARY, null));
        Component conf = acc.meep$confirmation();
        m.buttons.add(new PromptView.Button("backup", conf == null ? I18n.get("selectWorld.backupJoinConfirmButton") : str(conf),
                Ui.Style.PRIMARY, "copy"));
        return new MeepPromptScreen(vanilla.getTitle(), m, "cancel", id -> {
            switch (id) {
                case "backup" -> acc.meep$onProceed().proceed(true, m.checked);
                case "skip" -> acc.meep$onProceed().proceed(false, m.checked);
                default -> acc.meep$onCancel().run();
            }
        });
    }

    public static MeepPromptScreen of(ConfirmExperimentalFeaturesScreen vanilla) {
        ConfirmExperimentalAccessor acc = (ConfirmExperimentalAccessor) vanilla;
        BooleanConsumer cb = acc.meep$callback();
        PromptView.Model m = new PromptView.Model();
        m.tone = PromptView.Tone.WARN;
        m.icon = "flask";
        m.title = "Experimental features enabled";
        m.message = "This world will use features that are still in development. It might crash, break, or not work with "
                + "future updates. Make backups and keep it separate from worlds you care about.";
        Collection<Pack> packs = acc.meep$packs();
        m.detailsLabel = "Required by";
        for (Pack p : packs) {
            String t;
            try {
                t = ExperimentsScreenAccessor.meep$title(p).getString();
            } catch (Throwable ex) {
                t = p.getTitle().getString();
            }
            m.details.add(MeepExperimentsScreen.strip(t));
        }
        m.buttons.add(new PromptView.Button("back", "Back", Ui.Style.SECONDARY, null));
        m.buttons.add(new PromptView.Button("proceed", "Proceed", Ui.Style.PRIMARY, "arrow-right"));
        return new MeepPromptScreen(vanilla.getTitle(), m, "back", id -> cb.accept("proceed".equals(id)));
    }

    /** Link öffnen? (Chat-Links, Links aus Menüs) */
    public static MeepPromptScreen of(net.minecraft.client.gui.screens.ConfirmLinkScreen vanilla) {
        de.lordmeep.meep.mixin.ConfirmLinkScreenAccessor acc = (de.lordmeep.meep.mixin.ConfirmLinkScreenAccessor) vanilla;
        BooleanConsumer cb = ((ConfirmScreenAccessor) vanilla).meep$callback();
        String url = String.valueOf(acc.meep$url());
        String host;
        try {
            host = acc.meep$url().getHost();
        } catch (Exception e) {
            host = null;
        }
        PromptView.Model m = new PromptView.Model();
        m.tone = acc.meep$showWarning() ? PromptView.Tone.WARN : PromptView.Tone.INFO;
        m.icon = "external";
        m.title = host == null || host.isBlank() ? "Open this link?" : "Open " + host + "?";
        m.message = acc.meep$showWarning()
                ? "This opens the website in your browser. Only open links from people you trust."
                : "This opens the website in your browser.";
        m.detailsLabel = "Link";
        m.details.add(url);
        m.buttons.add(new PromptView.Button("no", "Cancel", Ui.Style.SECONDARY, null));
        m.buttons.add(new PromptView.Button("copy", "Copy link", Ui.Style.SECONDARY, "copy"));
        m.buttons.add(new PromptView.Button("yes", "Open in browser", Ui.Style.PRIMARY, "external"));
        return new MeepPromptScreen(vanilla.getTitle(), m, "no", id -> {
            if (id.equals("copy")) {
                net.minecraft.client.Minecraft.getInstance().keyboardHandler.setClipboard(url);
                MeepToast.show("copy", "Link copied", url.length() > 60 ? url.substring(0, 57) + "…" : url);
                cb.accept(false);
            } else cb.accept("yes".equals(id));
        });
    }

    /** Hinweis vor dem ersten Multiplayer-Besuch („Third-Party Online Play“). */
    public static MeepPromptScreen of(net.minecraft.client.gui.screens.multiplayer.SafetyScreen vanilla) {
        net.minecraft.client.gui.screens.Screen previous = ((de.lordmeep.meep.mixin.SafetyScreenAccessor) vanilla).meep$previous();
        PromptView.Model m = new PromptView.Model();
        m.tone = PromptView.Tone.INFO;
        m.icon = "globe";
        m.title = "Playing online";
        m.message = "Servers are run by other people – not by Mojang or Microsoft. Chat and other content there isn't moderated "
                + "by them, so you might come across things that aren't for everyone.";
        m.checkLabel = "Don't show this again";
        m.buttons.add(new PromptView.Button("back", "Back", Ui.Style.SECONDARY, null));
        m.buttons.add(new PromptView.Button("proceed", "Continue", Ui.Style.PRIMARY, "arrow-right"));
        return new MeepPromptScreen(vanilla.getTitle(), m, "back", id -> {
            net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
            if (id.equals("proceed")) {
                if (m.checked) {
                    mc.options.skipMultiplayerWarning = true;
                    mc.options.save();
                }
                mc.gui.setScreen(new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(previous));
            } else mc.gui.setScreen(previous);
        });
    }

    // ---------- Ablauf ----------

    private void fire(String id) {
        if (done) return;
        done = true;
        onButton.accept(id);
    }

    @Override
    protected void draw(Ui u) {
        PromptView.draw(u, model);
    }

    @Override
    public void onClose() {
        fire(escapeId);
    }

    @Override
    protected void onAction(String id) {
        if (id.equals("check")) {
            model.checked = !model.checked;
        } else if (id.startsWith("btn:")) {
            fire(id.substring(4));
        }
    }
}
