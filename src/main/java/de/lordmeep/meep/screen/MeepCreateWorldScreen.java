package de.lordmeep.meep.screen;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import de.lordmeep.meep.MeepOS;
import de.lordmeep.meep.integration.BlockwrappedBridge;
import de.lordmeep.meep.mixin.CreateWorldScreenInvoker;
import de.lordmeep.meep.ui.CreateWorldView;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.gamerules.GameRule;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * „Create world“ im Meep-Stil. Arbeitet direkt auf dem Zustand des Vanilla-CreateWorldScreen (der die Welt
 * tatsächlich erstellt) – „Open advanced settings“ zeigt genau diesen Vanilla-Screen mit allen gewählten Werten.
 */
public class MeepCreateWorldScreen extends MeepScreen {

    private final CreateWorldScreen vanilla;
    private final WorldCreationUiState ui;
    private final TextField name, seed;
    private String tab = "game";
    private boolean notes = true, busy;

    // Zustand über Vanilla-Unterseiten hinweg (Experiments / Data packs kehren zum Vanilla-Screen zurück)
    private static CreateWorldScreen lastVanilla;
    private static String lastTab = "game";
    private static boolean lastNotes = true;

    public MeepCreateWorldScreen(CreateWorldScreen vanilla) {
        super("Create world");
        this.vanilla = vanilla;
        this.ui = vanilla.getUiState();
        this.name = new TextField(ui.getName(), "New World", 64);
        this.seed = new TextField(ui.getSeed(), "Random", 64);
        if (vanilla == lastVanilla) {
            tab = lastTab;
            notes = lastNotes;
        }
        lastVanilla = vanilla;
    }

    private void remember() {
        lastVanilla = vanilla;
        lastTab = tab;
        lastNotes = notes;
    }

    @Override
    protected void init() {
        super.init();
        fields.put("f:name", name);
        fields.put("f:seed", seed);
        if (focusedField == null && "game".equals(tab)) focus(name);
    }

    @Override
    protected Collection<TextField> visibleFields() {
        return "world".equals(tab) ? List.of(seed) : "game".equals(tab) ? List.of(name) : List.of();
    }

    @Override
    public void onClose() {
        vanilla.popScreen();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (focusedField == null && event.key() == InputConstants.KEY_RETURN) {
            create();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    protected boolean onFieldEscape(TextField tf) {
        focus(null);
        onClose();
        return true;
    }

    @Override
    protected void onSubmit(TextField tf) {
        create();
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        if (tf == name) ui.setName(name.text);
        else if (tf == seed) ui.setSeed(seed.text);
    }

    private int modeIndex() {
        return switch (ui.getGameMode()) {
            case HARDCORE -> 1;
            case CREATIVE -> 2;
            default -> 0;
        };
    }

    @Override
    protected boolean shellSidebar() {
        return true;
    }

    @Override
    protected String transitionKey() {
        return tab;
    }

    @Override
    protected void draw(Ui u) {
        CreateWorldView.Model m = new CreateWorldView.Model();
        m.account = minecraft.getUser().getName();
        m.wrapped = BlockwrappedBridge.installed();
        m.tab = tab;
        m.name = name;
        m.seed = seed;
        String folder = ui.getTargetFolder();
        m.folder = folder != null && !folder.equals(name.text.trim()) ? folder : "";
        m.mode = modeIndex();
        m.difficulty = ui.getDifficulty().getId();
        m.cheats = ui.isAllowCommands();
        m.notes = notes;
        m.structures = ui.isGenerateStructures();
        m.bonus = ui.isBonusChest();
        List<WorldCreationUiState.WorldTypeEntry> types = ui.getNormalPresetList();
        for (WorldCreationUiState.WorldTypeEntry t : types) m.types.add(t.describePreset().getString());
        m.type = Math.max(0, types.indexOf(ui.getWorldType()));
        m.busy = busy;
        m.customizable = ui.getPresetEditor() != null;
        var cfg = ui.getSettings().dataConfiguration();
        m.dataPacks = cfg.dataPacks().getEnabled().size();
        m.experiments = Math.max(0, FeatureFlags.REGISTRY.toNames(cfg.enabledFeatures()).size()
                - FeatureFlags.REGISTRY.toNames(FeatureFlags.DEFAULT_FLAGS).size());
        GameRules rules = ui.getGameRules();
        int changed = 0;
        for (GameRule<?> r : (Iterable<GameRule<?>>) rules.availableRules()::iterator) {
            if (!rules.getAsString(r).equals(String.valueOf(r.defaultValue()))) changed++;
        }
        m.rulesChanged = changed;
        CreateWorldView.draw(u, m);
    }

    @Override
    protected void onAction(String id) {
        if (id.startsWith("tab:")) {
            tab = id.substring(4);
            lastTab = tab;
            focus(null);
            return;
        }
        if (id.startsWith("mode:")) {
            int i = Integer.parseInt(id.substring(5));
            ui.setGameMode(i == 1 ? WorldCreationUiState.SelectedGameMode.HARDCORE
                    : i == 2 ? WorldCreationUiState.SelectedGameMode.CREATIVE : WorldCreationUiState.SelectedGameMode.SURVIVAL);
            if (i == 1 && ui.isBonusChest()) ui.setBonusChest(false); // gibt es in Hardcore nicht
            return;
        }
        if (id.startsWith("diff:")) {
            ui.setDifficulty(Difficulty.byId(Integer.parseInt(id.substring(5))));
            return;
        }
        if (id.startsWith("type:")) {
            int i = Integer.parseInt(id.substring(5));
            List<WorldCreationUiState.WorldTypeEntry> types = ui.getNormalPresetList();
            if (i >= 0 && i < types.size()) ui.setWorldType(types.get(i));
            return;
        }
        switch (id) {
            case "cheats" -> {
                if (ui.getGameMode() != WorldCreationUiState.SelectedGameMode.HARDCORE) ui.setAllowCommands(!ui.isAllowCommands());
            }
            case "notes" -> {
                notes = !notes;
                lastNotes = notes;
            }
            case "structures" -> ui.setGenerateStructures(!ui.isGenerateStructures());
            case "bonus" -> {
                if (!ui.isHardcore()) ui.setBonusChest(!ui.isBonusChest());
            }
            case "create" -> create();
            case "open:rules" -> {
                remember();
                minecraft.gui.setScreen(new MeepGameRulesScreen(this, ui));
            }
            case "open:experiments" -> {
                remember();
                ((CreateWorldScreenInvoker) vanilla).meep$openExperiments(ui.getSettings().dataConfiguration());
            }
            case "open:datapacks" -> {
                remember();
                ((CreateWorldScreenInvoker) vanilla).meep$openDataPacks(ui.getSettings().dataConfiguration());
            }
            case "customize" -> {
                var editor = ui.getPresetEditor();
                if (editor != null) {
                    remember();
                    // Superflat und Single biome haben eigene Meep-Screens (MeepFlatWorldScreen, MeepBiomeScreen);
                    // andere Editoren (z. B. von Mods) bleiben Vanilla, weil MeepOS sie nicht ersetzt
                    minecraft.gui.setScreen(editor.createEditScreen(vanilla, ui.getSettings()));
                }
            }
            case "advanced" -> {
                remember();
                MeepOS.showVanillaOnce();
                minecraft.gui.setScreen(vanilla);
            }
            case "crumb", "nav:singleplayer" -> onClose();
            case "nav:home" -> {
                vanilla.popScreen();
                minecraft.gui.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
            }
            case "nav:multiplayer" -> {
                vanilla.popScreen();
                minecraft.gui.setScreen(new net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen(new net.minecraft.client.gui.screens.TitleScreen()));
            }
            case "nav:notes" -> minecraft.gui.setScreen(new MeepNotesScreen(this));
            case "nav:settings" -> minecraft.gui.setScreen(new OptionsScreen(this, minecraft.options));
            case "logo" -> MeepSettingsScreen.open(this, "meep");
            default -> {
            }
        }
    }

    private void create() {
        if (busy) return;
        busy = true;
        ui.setName(name.text);
        ui.setSeed(seed.text);
        if (notes) createNotesFolder(name.text.isBlank() ? "New World" : name.text.trim(), ui.getTargetFolder());
        markDirty();
        try {
            ((CreateWorldScreenInvoker) vanilla).meep$create();
        } catch (Throwable t) {
            busy = false;
            System.err.println("[Meep] Welt erstellen fehlgeschlagen: " + t);
        }
    }

    /** Legt einen Meep-Notes-Ordner für die Welt an (config/meep/notes/<Name>), markiert für diese Welt. */
    static void createNotesFolder(String worldName, String levelId) {
        try {
            String safe = worldName.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
            if (safe.isEmpty()) safe = "World";
            Path dir = FabricLoader.getInstance().getConfigDir().resolve("meep").resolve("notes").resolve(safe);
            Files.createDirectories(dir);
            Path meta = dir.resolve(".meep-folder.json");
            if (!Files.exists(meta)) {
                String id = levelId == null ? "" : levelId.replace("\\", "\\\\").replace("\"", "\\\"");
                Files.writeString(meta, "{\"scope\":\"world\",\"world\":\"" + id + "\"}\n", StandardCharsets.UTF_8);
            }
        } catch (Exception e) {
            System.err.println("[Meep] Notes-Ordner konnte nicht angelegt werden: " + e);
        }
    }
}
