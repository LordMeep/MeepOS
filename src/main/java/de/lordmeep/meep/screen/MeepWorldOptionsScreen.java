package de.lordmeep.meep.screen;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import de.lordmeep.meep.mixin.WorldOptionsAccessor;
import de.lordmeep.meep.ui.SettingsView;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.LockIconButton;
import net.minecraft.client.gui.components.AbstractStringWidget;
import net.minecraft.client.gui.screens.WorldOptionsScreen;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameType;

/**
 * World options (Pause → World) im Meep-Stil. Der Vanilla-Screen läuft unsichtbar mit; jede Meep-Aktion bedient
 * dessen Widgets, damit Rechte, Hardcore-Sperren, LAN-Port und „Apply changes“ genau wie in Vanilla funktionieren.
 * Unbekannte Widgets (z. B. von Mods) erscheinen unter „More“.
 */
public class MeepWorldOptionsScreen extends MeepScreen {

    private static final GameType[] MODES = {GameType.SURVIVAL, GameType.CREATIVE, GameType.ADVENTURE, GameType.SPECTATOR};
    private static final String[] MODE_NAMES = {"Survival", "Creative", "Adventure", "Spectator"};
    private static final Difficulty[] DIFFS = {Difficulty.PEACEFUL, Difficulty.EASY, Difficulty.NORMAL, Difficulty.HARD};
    private static final String[] DIFF_NAMES = {"Peaceful", "Easy", "Normal", "Hard"};

    private final WorldOptionsScreen vanilla;
    private boolean ready;
    private CycleButton<?> defaultMode, personalMode, allowCommands, difficulty, lan, guestCommands, forceMode;
    private LockIconButton lock;
    private EditBox port;
    private Button gameRules, restrictions, apply;
    private final List<AbstractWidget> extras = new ArrayList<>();
    private final TextField portField = new TextField("", "Port", 5);
    private double scroll;

    public MeepWorldOptionsScreen(WorldOptionsScreen vanilla) {
        super("World options");
        this.vanilla = vanilla;
    }

    @Override
    protected void init() {
        super.init();
        if (!ready) {
            ready = true;
            try {
                vanilla.added();
                vanilla.init(width, height);
            } catch (Throwable t) {
                System.err.println("[Meep] WorldOptionsScreen init: " + t);
            }
            scan();
        }
        fields.put("f:port", portField);
    }

    private void scan() {
        extras.clear();
        for (AbstractWidget w : VanillaWidgets.all(vanilla)) {
            if (w instanceof AbstractStringWidget) continue;
            String k = VanillaWidgets.key(w);
            if (w instanceof LockIconButton l) lock = l;
            else if (w instanceof EditBox e) port = e;
            else if (w instanceof CycleButton<?> cb) {
                switch (k) {
                    case "options.worldOptions.game_mode" -> defaultMode = cb;
                    case "options.worldOptions.personal_game_mode" -> personalMode = cb;
                    case "selectWorld.allowCommands" -> allowCommands = cb;
                    case "options.difficulty" -> difficulty = cb;
                    case "menu.multiplayerOptions.lan" -> lan = cb;
                    case "options.worldOptions.guest.command_access" -> guestCommands = cb;
                    case "options.worldOptions.guest.force_game_mode" -> forceMode = cb;
                    default -> extras.add(cb);
                }
            } else if (w instanceof Button b) {
                switch (k) {
                    case "editGamerule.inGame.button" -> gameRules = b;
                    case "restrictions_screen.button" -> restrictions = b;
                    case "menu.multiplayerOptions.applyChanges" -> apply = b;
                    case "gui.cancel" -> {
                    }
                    default -> extras.add(b);
                }
            } else if (w instanceof net.minecraft.client.gui.components.AbstractButton) {
                extras.add(w);
            }
        }
        if (port != null) portField.setText(port.getValue());
    }

    @Override
    protected Collection<TextField> visibleFields() {
        return port != null && port.isActive() ? List.of(portField) : List.of();
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        if (tf == portField && port != null) port.setValue(portField.text);
    }

    // ---------- Model ----------

    private static int indexOf(Object[] arr, Object v) {
        for (int i = 0; i < arr.length; i++) if (arr[i].equals(v)) return i;
        return -1;
    }

    private SettingsView.Row segment(String id, String title, String sub, CycleButton<?> cb, Object[] values, String[] names) {
        SettingsView.Row r = new SettingsView.Row();
        r.kind = SettingsView.Kind.SEGMENT;
        r.id = id;
        r.title = title;
        r.sub = sub;
        r.options = names;
        r.selected = indexOf(values, cb.getValue());
        r.enabled = cb.isActive();
        if (!r.enabled) r.hint = VanillaWidgets.tooltip(cb);
        return r;
    }

    private SettingsView.Row toggle(String id, String title, String sub, CycleButton<?> cb) {
        SettingsView.Row r = new SettingsView.Row();
        r.kind = SettingsView.Kind.TOGGLE;
        r.id = id;
        r.title = title;
        r.sub = sub;
        r.on = Boolean.TRUE.equals(cb.getValue());
        r.enabled = cb.isActive();
        if (!r.enabled) r.hint = VanillaWidgets.tooltip(cb);
        return r;
    }

    private SettingsView.Row link(String id, String title, String sub, AbstractWidget w) {
        SettingsView.Row r = new SettingsView.Row();
        r.kind = SettingsView.Kind.LINK;
        r.id = id;
        r.title = title;
        r.sub = sub;
        r.enabled = w.isActive();
        if (!r.enabled) r.hint = VanillaWidgets.tooltip(w);
        return r;
    }

    @Override
    protected void draw(Ui u) {
        SettingsView.WorldModel m = new SettingsView.WorldModel();
        SettingsView.Section general = new SettingsView.Section();
        general.title = "General";
        if (defaultMode != null) general.rows.add(segment("default", "Default game mode", "For new players joining this world", defaultMode, MODES, MODE_NAMES));
        if (personalMode != null) general.rows.add(segment("personal", "Your game mode", "Only changes your own game mode", personalMode, MODES, MODE_NAMES));
        if (difficulty != null) {
            SettingsView.Row r = segment("difficulty", "Difficulty", "", difficulty, DIFFS, DIFF_NAMES);
            if (lock != null) {
                r.lock = true;
                r.locked = lock.isLocked();
                r.lockEnabled = lock.isActive();
                r.sub = r.locked ? "Locked – can't be changed anymore" : "Locking is permanent for this world";
                if (!r.enabled && r.locked) r.hint = null;
            }
            general.rows.add(r);
        }
        if (allowCommands != null) general.rows.add(toggle("commands", "Allow commands", "Cheats like /gamemode and /tp", allowCommands));
        if (gameRules != null) general.rows.add(link("rules", "Game rules", "Keep inventory, daylight cycle, mob griefing …", gameRules));
        if (restrictions != null) general.rows.add(link("restrictions", "Restrictions", "Chat and other limits for this world", restrictions));
        m.sections.add(general);

        SettingsView.Section mp = new SettingsView.Section();
        mp.title = "Multiplayer";
        if (lan != null) mp.rows.add(toggle("lan", "Open to LAN", "Let players on your network join", lan));
        if (port != null) {
            SettingsView.Row r = new SettingsView.Row();
            r.kind = SettingsView.Kind.PORT;
            r.id = "port";
            r.title = "Port";
            r.sub = "Leave empty for a random port";
            r.field = portField;
            r.enabled = port.isActive();
            if (r.enabled && !portField.text.isBlank()) {
                boolean valid = true;
                try {
                    valid = ((WorldOptionsAccessor) vanilla).meep$portValid();
                } catch (Throwable ignored) {
                }
                if (!valid) {
                    String tip = VanillaWidgets.tooltip(port);
                    r.error = tip == null || tip.isBlank() ? "This port can't be used." : tip;
                }
            }
            mp.rows.add(r);
        }
        if (guestCommands != null) mp.rows.add(toggle("guestcmd", "Command access for guests", "Players who join can use commands", guestCommands));
        if (forceMode != null) mp.rows.add(toggle("forcemode", "Force game mode", "Guests always use the default game mode", forceMode));
        if (!mp.rows.isEmpty()) m.sections.add(mp);

        if (!extras.isEmpty()) {
            SettingsView.Section more = new SettingsView.Section();
            more.title = "More";
            for (int i = 0; i < extras.size(); i++) {
                AbstractWidget w = extras.get(i);
                SettingsView.Row r = new SettingsView.Row();
                r.id = "extra" + i;
                String msg = VanillaWidgets.strip(w.getMessage().getString());
                if (w instanceof CycleButton<?>) {
                    r.kind = SettingsView.Kind.VALUE;
                    String name = VanillaWidgets.name(w);
                    r.title = name.isBlank() ? msg : name;
                    int c = msg.lastIndexOf(':');
                    r.value = c >= 0 ? msg.substring(c + 1).trim() : msg;
                } else {
                    int c = msg.lastIndexOf(':');
                    if (c > 0 && c < msg.length() - 1) {
                        r.kind = SettingsView.Kind.VALUE;
                        r.title = msg.substring(0, c).trim();
                        r.value = msg.substring(c + 1).trim();
                    } else {
                        r.kind = SettingsView.Kind.LINK;
                        r.title = msg.replaceAll("\\.\\.\\.$|…$", "");
                    }
                }
                String tip = VanillaWidgets.tooltip(w);
                r.sub = tip == null ? "Added by a mod" : tip;
                r.enabled = w.isActive();
                more.rows.add(r);
            }
            m.sections.add(more);
        }
        // Hardcore: was dort ohnehin nicht geht, komplett ausgrauen (wie beim Erstellen einer Hardcore-Welt)
        if (minecraft.level != null && minecraft.level.getLevelData().isHardcore()) {
            java.util.Set<String> off = java.util.Set.of("commands", "guestcmd", "forcemode", "default", "personal");
            for (SettingsView.Section sec : m.sections)
                for (SettingsView.Row r : sec.rows)
                    if (off.contains(r.id)) {
                        r.enabled = false;
                        r.on = false;
                        r.hint = "Not available in Hardcore";
                    }
        }
        m.canApply = apply != null && apply.isActive();
        m.crumb = "Game menu";
        m.scroll = scroll;
        SettingsView.world(u, m);
        scroll = m.scroll;
    }

    // ---------- Eingabe ----------

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        scroll -= amount * 60;
        return true;
    }

    @Override
    public void onClose() {
        vanilla.onClose();
    }

    @Override
    protected void onAction(String id) {
        if (id.startsWith("seg:")) {
            String[] p = id.split(":");
            int i = Integer.parseInt(p[2]);
            switch (p[1]) {
                case "default" -> VanillaWidgets.cycleTo(defaultMode, MODES[i]);
                case "personal" -> VanillaWidgets.cycleTo(personalMode, MODES[i]);
                case "difficulty" -> VanillaWidgets.cycleTo(difficulty, DIFFS[i]);
                default -> {
                }
            }
            return;
        }
        if (id.startsWith("lock:")) {
            VanillaWidgets.click(lock);
            return;
        }
        if (id.startsWith("row:")) {
            String r = id.substring(4);
            switch (r) {
                case "commands" -> VanillaWidgets.click(allowCommands);
                case "lan" -> {
                    VanillaWidgets.click(lan);
                    if (port != null) portField.setText(port.getValue());
                }
                case "guestcmd" -> VanillaWidgets.click(guestCommands);
                case "forcemode" -> VanillaWidgets.click(forceMode);
                case "rules" -> VanillaWidgets.click(gameRules);
                case "restrictions" -> VanillaWidgets.click(restrictions);
                default -> {
                    if (r.startsWith("extra")) {
                        int i = Integer.parseInt(r.substring(5));
                        if (i >= 0 && i < extras.size()) VanillaWidgets.click(extras.get(i));
                    }
                }
            }
            return;
        }
        switch (id) {
            case "apply" -> {
                focus(null);
                VanillaWidgets.click(apply);
            }
            case "cancel", "back", "back:crumb" -> onClose();
            default -> {
            }
        }
    }
}
