package de.lordmeep.meep.screen;

import com.mojang.blaze3d.platform.InputConstants;

import de.lordmeep.meep.ui.Ui;
import de.lordmeep.meep.ui.WelcomeView;

import net.minecraft.client.Minecraft;
import net.minecraft.client.NarratorStatus;
import net.minecraft.client.input.KeyEvent;

/** Erster Start (ersetzt den Vanilla-„Welcome to Minecraft“-Bildschirm). */
public class MeepWelcomeScreen extends MeepScreen {

    private final Runnable onDone;
    private boolean done;

    public MeepWelcomeScreen(Runnable onDone) {
        super("Welcome");
        this.onDone = onDone;
    }

    @Override
    protected void draw(Ui u) {
        Minecraft mc = Minecraft.getInstance();
        WelcomeView.Model m = new WelcomeView.Model();
        try {
            m.language = mc.getLanguageManager().getLanguage(mc.getLanguageManager().getSelected()).toComponent().getString();
        } catch (Exception ignored) {
        }
        m.narratorAvailable = mc.getNarrator().isActive();
        m.narrator = mc.options.narrator().get().getName().getString();
        WelcomeView.draw(u, m);
    }

    @Override
    protected String redrawKey() {
        Minecraft mc = Minecraft.getInstance();
        return mc.options.narrator().get() + "|" + mc.getLanguageManager().getSelected();
    }

    private void finish() {
        if (done) return;
        done = true;
        Minecraft mc = Minecraft.getInstance();
        mc.options.onboardingAccessibilityFinished();
        onDone.run();
    }

    @Override
    public void onClose() {
        finish();
    }

    @Override
    public boolean keyPressed(KeyEvent e) {
        if (e.key() == InputConstants.KEY_RETURN || e.key() == InputConstants.KEY_NUMPADENTER) {
            finish();
            return true;
        }
        return super.keyPressed(e);
    }

    @Override
    protected void onAction(String id) {
        Minecraft mc = Minecraft.getInstance();
        switch (id) {
            case "wl:continue" -> finish();
            case "wl:language" -> MeepSettingsScreen.open(this, "language");
            case "wl:audio" -> MeepSettingsScreen.open(this, "audio");
            case "wl:access" -> MeepSettingsScreen.open(this, "access");
            case "wl:narrator" -> {
                if (!mc.getNarrator().isActive()) return;
                NarratorStatus[] all = NarratorStatus.values();
                NarratorStatus next = all[(mc.options.narrator().get().ordinal() + 1) % all.length];
                mc.options.narrator().set(next);
                mc.options.save();
            }
            default -> {
            }
        }
    }
}
