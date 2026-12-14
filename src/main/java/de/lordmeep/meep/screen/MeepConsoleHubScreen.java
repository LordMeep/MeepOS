package de.lordmeep.meep.screen;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

import com.mojang.blaze3d.platform.InputConstants;

import de.lordmeep.meep.console.ConsoleEngine;
import de.lordmeep.meep.ui.ConsoleHubView;
import de.lordmeep.meep.ui.SettingsListView;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;

/**
 * Konsolen-Seiten (Guide, Variables, Macros) als richtiger Screen – erreichbar über die Knöpfe in der Konsole
 * und über Settings › Console.
 */
public class MeepConsoleHubScreen extends MeepScreen {

    private final Screen parent;
    private String tab;
    private final TextField settingsSearch = new TextField("", "Search all settings", 48);
    private final TextField search = new TextField("", "Search", 48);
    private final TextField varField = new TextField("", "Type a value", 256);
    private final TextField newName = new TextField("", "name", 40);
    private final TextField newValue = new TextField("", "value", 256);
    private final TextField nameField = new TextField("", "macro_name", 40);
    private final TextField codeField = new TextField("", "me.select(1)\nme.use(30)", 8000);
    private final java.util.Map<String, Double> scrolls = new java.util.HashMap<>();
    private final java.util.Set<String> expanded = new java.util.HashSet<>();
    private static String lastTab = "guide";

    private List<ConsoleEngine.VarRow> shownVars = List.of();
    private List<String> shownMacros = List.of();
    private double[] sectionY = new double[0];
    private String filter = "all";
    private int editVar = -1, confirmVar = -1, confirmMacro = -1;
    private ConsoleEngine.Preview preview, newPreview;
    private boolean newVar;
    private String newError, macroError, liveError;
    /** Wird bearbeitet: Name, "" = neues Makro, null = keins. */
    private String editing;
    private long confirmUntil;

    public MeepConsoleHubScreen(Screen parent, String tab) {
        super("Console");
        this.parent = parent;
        this.tab = tab == null ? lastTab : tab;
        lastTab = this.tab;
        codeField.multiline = true;
    }

    private static ConsoleEngine engine() {
        return MeepConsoleScreen.engine();
    }

    @Override
    protected void init() {
        super.init();
        fields.put("f:search", settingsSearch);
        fields.put("f:hsearch", search);
        fields.put("f:var", varField);
        fields.put("f:vnewname", newName);
        fields.put("f:vnewvalue", newValue);
        fields.put("f:mname", nameField);
        fields.put("f:mcode", codeField);
    }

    @Override
    protected Collection<TextField> visibleFields() {
        List<TextField> l = new ArrayList<>(List.of(settingsSearch, search));
        if (editVar >= 0) l.add(varField);
        if (newVar) {
            l.add(newName);
            l.add(newValue);
        }
        if (editing != null) {
            l.add(nameField);
            l.add(codeField);
        }
        return l;
    }

    @Override
    public void onClose() {
        Screen back = parent;
        if (back != null && !(back instanceof MeepScreen)) de.lordmeep.meep.MeepOS.showVanillaOnce();
        minecraft.gui.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return parent == null || parent.isPauseScreen();
    }

    // ------------------------------------------------------------------ Zeichnen

    @Override
    protected String redrawKey() {
        StringBuilder k = new StringBuilder().append(engine().version.get()).append('|').append(tab).append('|').append(search.text)
                .append('|').append(System.currentTimeMillis() < confirmUntil);
        for (var c : engine().cards) k.append(c.name).append(c.state);
        return k.toString();
    }

    @Override
    protected String transitionKey() {
        return String.valueOf(tab);
    }

    @Override
    protected void draw(Ui u) {
        if (System.currentTimeMillis() >= confirmUntil) {
            confirmVar = -1;
            confirmMacro = -1;
        }
        ConsoleEngine e = engine();
        ConsoleHubView.Model m = new ConsoleHubView.Model();
        SettingsListView.Model side = new SettingsListView.Model();
        side.search = settingsSearch;
        MeepSettingsScreen.fillTabs(side, minecraft);
        side.active = "console";
        side.infoTitle = switch (tab) {
            case "vars" -> "Variables";
            case "macros" -> "Macros";
            default -> "Guide";
        };
        side.infoText = switch (tab) {
            case "vars" -> "Names starting with _ belong to the world or server you're on. Values are checked before they're saved.";
            case "macros" -> "Run puts the macro on a card at the top right. It starts when you press play there.";
            default -> "Syntax, commands, getters and functions. Everything here also works in macros. Open the console with Ctrl + K.";
        };
        m.side = side;
        m.tab = tab;
        m.search = search;
        m.query = search.text.strip().toLowerCase(Locale.ROOT);
        m.scroll = scrolls.getOrDefault(tab, 0.0);
        shownVars = e.varRows();
        m.vars = shownVars;
        m.hereScope = MeepConsoleScreen.currentScope();
        for (var r : shownVars) if (r.scopeKey() != null && r.scopeKey().equals(m.hereScope) && r.scopeName() != null) m.hereName = r.scopeName();
        if (m.hereScope == null && filter.equals("here")) filter = "all";
        m.filter = filter;
        m.editVar = editVar;
        m.varField = varField;
        m.preview = preview;
        m.confirmVar = confirmVar;
        m.newVar = newVar;
        m.newName = newName;
        m.newValue = newValue;
        m.newPreview = newPreview;
        m.newError = newError;
        shownMacros = new ArrayList<>(e.macros.keySet());
        m.macroNames = shownMacros;
        for (String n : shownMacros) m.macroCode.put(n, e.macros.get(n));
        for (var c : e.cards) m.macroState.put(c.name, switch (c.state) {
            case READY -> "Ready";
            case RUNNING -> "Running";
            case DONE -> "Done";
            case STOPPED -> "Stopped";
            case FAILED -> "Failed";
        });
        m.expanded = expanded;
        m.editing = editing;
        m.nameField = nameField;
        m.codeField = codeField;
        m.macroError = macroError;
        m.liveError = liveError;
        m.confirmMacro = confirmMacro;
        ConsoleHubView.draw(u, m);
        scrolls.put(tab, m.scroll);
        sectionY = m.sectionY;
    }

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        if (vx < ConsoleHubView.SIDEBAR || vy < ConsoleHubView.viewTop) return false;
        scrolls.put(tab, scrolls.getOrDefault(tab, 0.0) - amount * 60);
        return true;
    }

    // ------------------------------------------------------------------ Aktionen

    @Override
    protected void onAction(String id) {
        ConsoleEngine e = engine();
        if (id.equals("back")) {
            onClose();
            return;
        }
        if (id.startsWith("tab:")) {
            // andere Settings-Seite
            String rid = id.substring(4);
            if (rid.equals("console")) return;
            if (parent instanceof MeepSettingsScreen) {
                MeepSettingsScreen.rememberTab(rid);
                MeepSettingsScreen.pendingTab = rid;
                minecraft.gui.setScreen(parent);
            } else MeepSettingsScreen.open(parent, rid);
            return;
        }
        if (id.startsWith("ct:")) {
            tab = id.substring(3);
            lastTab = tab;
            cancelEdits();
            markDirty();
            return;
        }
        if (id.startsWith("g:sec:")) {
            int i = Integer.parseInt(id.substring(6));
            if (!search.text.isEmpty()) {
                search.setText("");
                focus(null);
            }
            if (i < sectionY.length) scrolls.put("guide", sectionY[i]);
            markDirty();
            return;
        }
        if (id.startsWith("g:try:")) {
            MeepConsoleScreen.openWith(parent instanceof MeepConsoleScreen ? parent : this, id.substring(6));
            return;
        }
        if (id.startsWith("g:copy:")) {
            minecraft.keyboardHandler.setClipboard(id.substring(7));
            MeepToast.show("check", "Copied", "Paste it into the console with Ctrl + V");
            return;
        }
        // ---- Variablen
        if (id.startsWith("v:filter:")) {
            filter = id.substring(9);
            scrolls.put("vars", 0.0);
            markDirty();
            return;
        }
        if (id.startsWith("v:edit:")) {
            int i = Integer.parseInt(id.substring(7));
            if (i >= shownVars.size()) return;
            newVar = false;
            editVar = i;
            varField.setText(shownVars.get(i).edit());
            varField.selectAll();
            preview = e.preview(varField.text);
            focus(varField);
            markDirty();
            return;
        }
        if (id.startsWith("v:copy:")) {
            int i = Integer.parseInt(id.substring(7));
            if (i >= shownVars.size()) return;
            minecraft.keyboardHandler.setClipboard(shownVars.get(i).edit());
            MeepToast.show("check", "Copied", shownVars.get(i).name());
            return;
        }
        if (id.startsWith("v:del:")) {
            int i = Integer.parseInt(id.substring(6));
            if (i >= shownVars.size()) return;
            if (confirmVar == i && System.currentTimeMillis() < confirmUntil) {
                ConsoleEngine.VarRow r = shownVars.get(i);
                e.deleteVar(r.scopeKey(), r.name());
                confirmVar = -1;
                editVar = -1;
            } else {
                confirmVar = i;
                confirmUntil = System.currentTimeMillis() + 3000;
            }
            markDirty();
            return;
        }
        if (id.equals("v:save")) {
            onSubmit(varField);
            return;
        }
        if (id.equals("v:cancel")) {
            editVar = -1;
            preview = null;
            focus(null);
            markDirty();
            return;
        }
        if (id.equals("v:new")) {
            editVar = -1;
            newVar = true;
            newError = null;
            newPreview = null;
            newName.setText("");
            newValue.setText("");
            focus(newName);
            scrolls.put("vars", 0.0);
            markDirty();
            return;
        }
        if (id.equals("v:newsave")) {
            saveNewVar();
            return;
        }
        if (id.equals("v:newcancel")) {
            newVar = false;
            focus(null);
            markDirty();
            return;
        }
        // ---- Makros
        if (id.equals("m:new")) {
            editing = "";
            macroError = null;
            liveError = null;
            nameField.setText("");
            codeField.setText("");
            focus(nameField);
            scrolls.put("macros", 0.0);
            markDirty();
            return;
        }
        if (id.equals("m:save")) {
            saveMacro();
            return;
        }
        if (id.equals("m:cancel")) {
            editing = null;
            macroError = null;
            liveError = null;
            focus(null);
            markDirty();
            return;
        }
        String[] p = id.split(":");
        if (p.length == 3 && p[0].equals("m")) {
            int i = Integer.parseInt(p[2]);
            if (i >= shownMacros.size()) return;
            String name = shownMacros.get(i);
            switch (p[1]) {
                case "toggle" -> {
                    if (!expanded.remove(name)) expanded.add(name);
                }
                case "run" -> {
                    e.queueMacro(name);
                    MeepToast.show("play", name + " is ready", "Press ▶ on its card at the top right");
                }
                case "edit" -> {
                    editing = name;
                    macroError = null;
                    nameField.setText(name);
                    codeField.setText(String.join("\n", e.macros.getOrDefault(name, List.of())));
                    codeField.caret = codeField.anchor = codeField.text.length();
                    liveError = e.checkMacro(codeField.text);
                    focus(codeField);
                }
                case "del" -> {
                    if (confirmMacro == i && System.currentTimeMillis() < confirmUntil) {
                        e.deleteMacro(name);
                        expanded.remove(name);
                        confirmMacro = -1;
                        editing = null;
                        focus(null);
                    } else {
                        confirmMacro = i;
                        confirmUntil = System.currentTimeMillis() + 3000;
                    }
                }
                default -> {
                }
            }
            markDirty();
        }
    }

    private void cancelEdits() {
        editVar = -1;
        preview = null;
        newVar = false;
        editing = null;
        macroError = null;
        liveError = null;
        if (focusedField != search) focus(null);
    }

    private void saveNewVar() {
        String err = engine().newVar(newName.text, newValue.text);
        if (err != null) newError = err;
        else {
            MeepToast.show("check", "Variable saved", newName.text.strip());
            newVar = false;
            newError = null;
            focus(null);
        }
        markDirty();
    }

    private void saveMacro() {
        String old = editing == null || editing.isEmpty() ? null : editing;
        String err = engine().saveMacro(old, nameField.text, codeField.text);
        if (err != null) {
            macroError = err;
        } else {
            expanded.add(nameField.text.strip());
            editing = null;
            macroError = null;
            liveError = null;
            focus(null);
            MeepToast.show("check", "Macro saved", nameField.text.strip());
        }
        markDirty();
    }

    @Override
    protected void onSubmit(TextField tf) {
        if (tf == varField && editVar >= 0 && editVar < shownVars.size()) {
            ConsoleEngine.VarRow r = shownVars.get(editVar);
            String err = engine().editVar(r.scopeKey(), r.name(), varField.text);
            if (err != null) preview = new ConsoleEngine.Preview(false, err);
            else {
                editVar = -1;
                preview = null;
                focus(null);
            }
            markDirty();
        } else if (tf == newName) {
            focus(newValue);
        } else if (tf == newValue) {
            saveNewVar();
        } else if (tf == nameField) {
            focus(codeField);
        }
    }

    @Override
    protected boolean onFieldEscape(TextField tf) {
        if (tf == varField) {
            editVar = -1;
            preview = null;
        } else if (tf == newName || tf == newValue) {
            newVar = false;
        } else if (tf == nameField || tf == codeField) {
            editing = null;
            macroError = null;
            liveError = null;
        } else if (tf == search && !search.text.isEmpty()) {
            search.setText("");
            onFieldChanged(search);
        } else if (tf == settingsSearch) {
            settingsSearch.setText("");
        }
        focus(null);
        markDirty();
        return true;
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        if (tf == settingsSearch) {
            // Suche gehört zur Settings-Seite: dorthin wechseln
            if (!tf.text.isEmpty()) {
                MeepSettingsScreen.pendingSearch = tf.text;
                if (parent instanceof MeepSettingsScreen) minecraft.gui.setScreen(parent);
                else MeepSettingsScreen.open(parent, MeepSettingsScreen.lastTabOr("video"));
            }
            return;
        }
        if (tf == search) scrolls.put(tab, 0.0);
        if (tf == varField) preview = engine().preview(varField.text);
        if (tf == newValue) newPreview = newValue.text.isBlank() ? null : engine().preview(newValue.text);
        if (tf == newName || tf == newValue) newError = null;
        if (tf == codeField) liveError = codeField.text.isBlank() ? null : engine().checkMacro(codeField.text);
        if (tf == codeField || tf == nameField) macroError = null;
        markDirty();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == InputConstants.KEY_TAB && focusedField == newName) {
            focus(newValue);
            return true;
        }
        if (focusedField == codeField) {
            boolean enter = key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER;
            if ((enter && event.hasControlDown()) || (key == InputConstants.KEY_S && event.hasControlDown())) {
                saveMacro();
                return true;
            }
            if (enter) {
                // neue Zeile mit gleicher Einrückung, nach einem : eine Stufe tiefer
                String t = codeField.text;
                int ls = t.lastIndexOf('\n', Math.max(0, codeField.caret - 1)) + 1;
                if (codeField.caret == 0) ls = 0;
                String line = t.substring(ls, codeField.caret);
                int ind = 0;
                while (ind < line.length() && line.charAt(ind) == ' ') ind++;
                if (line.strip().endsWith(":")) ind += 4;
                codeField.insert("\n" + " ".repeat(ind));
                onFieldChanged(codeField);
                return true;
            }
            if (key == InputConstants.KEY_TAB) {
                String t = codeField.text;
                int ls = t.lastIndexOf('\n', Math.max(0, codeField.caret - 1)) + 1;
                if (codeField.caret == 0) ls = 0;
                if (event.hasShiftDown()) {
                    int n = 0;
                    while (n < 4 && ls + n < t.length() && t.charAt(ls + n) == ' ') n++;
                    if (n > 0) {
                        codeField.text = t.substring(0, ls) + t.substring(ls + n);
                        codeField.caret = Math.max(ls, codeField.caret - n);
                        codeField.anchor = codeField.caret;
                    }
                } else codeField.insert("    ");
                onFieldChanged(codeField);
                return true;
            }
        }
        if (focusedField == null && key == InputConstants.KEY_F && event.hasControlDown()) {
            focus(search);
            return true;
        }
        if (focusedField == null && key == InputConstants.KEY_ESCAPE && (editing != null || newVar || editVar >= 0)) {
            cancelEdits();
            markDirty();
            return true;
        }
        return super.keyPressed(event);
    }
}
