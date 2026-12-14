package de.lordmeep.meep.screen;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import de.lordmeep.meep.data.Wardrobe;
import de.lordmeep.meep.ui.Frame;
import de.lordmeep.meep.ui.TextField;
import de.lordmeep.meep.ui.Ui;
import de.lordmeep.meep.ui.WardrobeView;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.resources.Identifier;

/**
 * Kleiderschrank: Skins sammeln (Datei, Spielername), ansehen und anlegen; Capes des Kontos wechseln.
 * Die Figur links lässt sich mit der Maus drehen, damit man auch das Cape sieht.
 */
public class MeepWardrobeScreen extends MeepScreen {

    private final Screen parent;
    private final WardrobeView.Model model = new WardrobeView.Model();
    private final TextField player = new TextField();
    private final TextField search = new TextField();
    private final TextField rename = new TextField();
    private boolean renaming;
    /** Gerade angezeigte Skin-Karten (gefiltert und sortiert); Karten-ids zeigen hier hinein. */
    private final List<Wardrobe.Skin> shown = new ArrayList<>();
    /** Ausgewählter Skin (null = der getragene). */
    private Wardrobe.Skin skinPick;
    private PlayerFigure figure;
    private String tab = "skins";
    /** Capes: -2 = getragenes, -1 = kein Cape, sonst Index. */
    private int capeSel = -2;
    private boolean busy, figDrag;
    private int lastVersion = -1;

    public MeepWardrobeScreen(Screen parent) {
        super("Wardrobe");
        this.parent = parent;
        player.placeholder = "Player name, e.g. Notch";
        player.maxLength = 16;
        fields.put("f:player", player);
        search.placeholder = "Search your skins";
        search.maxLength = 40;
        fields.put("f:search", search);
        rename.maxLength = 32;
        fields.put("f:rename", rename);
        Wardrobe.loadLibrary();
        if (!Wardrobe.profileLoaded) Wardrobe.loadProfile();
        introFly = PlayerFigure.flying("wardrobe");
    }

    private boolean introFly;
    private long introStart;

    /** Erst fliegt die Figur nach links, dann blendet der Kleiderschrank auf. */
    private float intro() {
        if (!introFly) return 1f;
        long now = System.currentTimeMillis();
        if (introStart == 0) introStart = now;
        float t = (now - introStart) / (float) (PlayerFigure.FLY_MS + 180);
        float k = Math.max(0f, Math.min(1f, (t - 0.32f) / 0.68f));
        if (t >= 1f) introFly = false;
        return k * k * (3 - 2 * k);
    }

    @Override
    protected boolean extraAnimating(long now) {
        return introFly || PlayerFigure.flying("wardrobe") || super.extraAnimating(now);
    }

    @Override
    protected void init() {
        super.init();
        if (figure == null) {
            try {
                figure = new PlayerFigure(minecraft, this::look);
                figure.keepSpin = true;
            } catch (Throwable t) {
                figure = null;
            }
        }
    }

    // ---------- Auswahl

    /** Aktueller Skin des Kontos als eigene Karte – nur wenn er nicht schon in der Sammlung liegt. */
    private Wardrobe.Skin looseCurrent() {
        Wardrobe.Skin c = Wardrobe.currentSkin;
        return c != null && Wardrobe.wornSaved() == null ? c : null;
    }

    /** Karten: getragener Skin (falls nicht gespeichert), dann Hauptskin, Favoriten, Rest – gefiltert nach der Suche. */
    private void buildShown() {
        shown.clear();
        String q = search.text.trim().toLowerCase(java.util.Locale.ROOT);
        Wardrobe.Skin loose = looseCurrent();
        if (loose != null && (q.isEmpty() || "current skin".contains(q))) shown.add(loose);
        List<Wardrobe.Skin> rest = new ArrayList<>();
        for (Wardrobe.Skin s : Wardrobe.skins) if (q.isEmpty() || s.name.toLowerCase(java.util.Locale.ROOT).contains(q)) rest.add(s);
        Wardrobe.Skin worn = Wardrobe.wornSaved();
        rest.sort(java.util.Comparator.comparingInt((Wardrobe.Skin s) -> s == worn ? 0 : s.main ? 1 : s.favorite ? 2 : 3));
        shown.addAll(rest);
    }

    private Wardrobe.Skin selectedSkin() {
        if (skinPick != null && (skinPick == Wardrobe.currentSkin ? looseCurrent() != null : Wardrobe.skins.contains(skinPick))) return skinPick;
        Wardrobe.Skin w = Wardrobe.wornSaved();
        if (w != null) return w;
        if (Wardrobe.currentSkin != null) return Wardrobe.currentSkin;
        return Wardrobe.skins.isEmpty() ? null : Wardrobe.skins.get(0);
    }

    private Wardrobe.Cape activeCape() {
        for (Wardrobe.Cape c : Wardrobe.capes) if (c.active) return c;
        return null;
    }

    private Wardrobe.Cape selectedCape() {
        if (capeSel == -2) return activeCape();
        if (capeSel < 0 || capeSel >= Wardrobe.capes.size()) return null;
        return Wardrobe.capes.get(capeSel);
    }

    private PlayerFigure.Look look() {
        Wardrobe.Skin s = tab.equals("skins") ? selectedSkin() : (Wardrobe.currentSkin != null ? Wardrobe.currentSkin : selectedSkin());
        // Profil noch nicht geladen und nichts gewählt: nicht den ersten gespeicherten Skin zeigen, sondern den getragenen
        if (Wardrobe.currentSkin == null && (skinPick == null || !tab.equals("skins"))) s = null;
        if (s == null) {
            // genau das, was das Hauptmenü zeigt (inkl. Cape); auf dem Capes-Reiter das gewählte Cape
            PlayerFigure.Look own = PlayerFigure.ownLookNow(minecraft);
            if (tab.equals("capes") && Wardrobe.profileLoaded) {
                Wardrobe.Cape c0 = selectedCape();
                return new PlayerFigure.Look(own.skin(), own.slim(), c0 == null ? null : Wardrobe.textureFor(c0));
            }
            return own;
        }
        Identifier skinTex = Wardrobe.textureFor(s);
        if (skinTex == null) {
            var own = minecraft.getSkinManager().createLookup(minecraft.getGameProfile(), false).get();
            skinTex = own.body().texturePath();
        }
        Wardrobe.Cape c = selectedCape();
        Identifier capeTex = c == null ? null : Wardrobe.textureFor(c);
        return new PlayerFigure.Look(skinTex, s != null && s.slim, capeTex);
    }

    // ---------- Zeichnen

    @Override
    protected String redrawKey() {
        return tab + "|" + System.identityHashCode(skinPick) + "|" + renaming + "|" + search.text + "|" + capeSel + "|" + Wardrobe.version + "|" + busy + "|" + Math.round(model.scroll);
    }

    @Override
    protected void draw(Ui u) {
        WardrobeView.Model m = model;
        m.intro = intro();
        m.tab = tab;
        m.player = player;
        m.busy = busy;
        m.skins.clear();
        m.capes.clear();
        String err = Wardrobe.profileError;
        m.subtitle = err != null ? err : Wardrobe.profileLoading ? "Loading your profile…" : "Signed in as " + minecraft.getUser().getName();

        buildShown();
        Wardrobe.Skin sel = selectedSkin();
        Wardrobe.Skin worn = Wardrobe.wornSaved();
        for (Wardrobe.Skin s : shown) {
            WardrobeView.Item it = new WardrobeView.Item();
            it.name = s.current ? "Current skin" : s.name;
            it.image = s.image;
            it.slim = s.slim;
            it.selected = s == sel;
            it.wearing = s.current || s == worn;
            it.favorite = s.favorite;
            it.main = s.main;
            it.saved = !s.current;
            it.badge = s.current ? null : (s.main ? "Main · " : "Saved · ") + (s.slim ? "slim" : "classic");
            m.skins.add(it);
        }
        m.search = search;
        m.rename = rename;
        m.renaming = renaming;
        WardrobeView.Item none = new WardrobeView.Item();
        none.name = "No cape";
        none.badge = "none";
        Wardrobe.Cape cs = selectedCape();
        none.selected = cs == null;
        none.wearing = activeCape() == null && Wardrobe.profileLoaded;
        m.capes.add(none);
        for (Wardrobe.Cape c : Wardrobe.capes) {
            WardrobeView.Item it = new WardrobeView.Item();
            it.name = c.alias == null || c.alias.equals("null") ? "Cape" : c.alias;
            it.image = c.image;
            it.selected = c == cs;
            it.wearing = c.active;
            m.capes.add(it);
        }
        if (tab.equals("skins")) {
            m.note = Wardrobe.profileLoading ? "Loading…" : !search.text.isBlank() ? "No skins match \"" + search.text.trim() + "\"."
                    : "No skins yet – add one with a player name or drop a PNG here.";
            m.selIsSkin = true;
            if (sel != null) {
                m.selName = sel.current ? "Current skin" : sel.name;
                m.selSub = sel.current ? "What other players see right now" : (sel.slim ? "Slim arms" : "Classic arms") + " · saved in your wardrobe";
                m.selSlim = sel.slim;
                boolean wearing = sel.current || sel == worn;
                if (sel == worn) m.selSub = (sel.main ? "Your main skin" : sel.slim ? "Slim arms" : "Classic arms") + " · wearing it right now";
                else if (sel.main) m.selSub = "Your main skin · " + (sel.slim ? "slim arms" : "classic arms");
                m.selWearing = wearing;
                m.selCurrent = sel.current;
                m.selSaved = !sel.current;
                m.selMain = sel.main;
            } else {
                m.selName = minecraft.getUser().getName();
                m.selSub = Wardrobe.profileLoading ? "Loading…" : "";
                m.selWearing = false;
                m.selCurrent = false;
                m.selSaved = false;
                m.selMain = false;
            }
            m.canApply = sel != null && !sel.current && sel != worn;
            m.applyLabel = "Wear this skin";
        } else {
            m.note = Wardrobe.profileLoading ? "Loading…" : "Your account has no capes yet.";
            m.selIsSkin = false;
            m.selCurrent = false;
            m.selSaved = false;
            m.selMain = false;
            m.selName = cs == null ? "No cape" : none.name.equals("") ? "" : (cs.alias == null ? "Cape" : cs.alias);
            m.selSub = cs == null ? "Your back stays empty" : "One of your capes";
            boolean wearing = cs == null ? activeCape() == null : cs.active;
            m.selWearing = wearing && Wardrobe.profileLoaded;
            m.canApply = Wardrobe.profileLoaded;
            m.applyLabel = cs == null ? "Take off cape" : "Wear this cape";
        }
        WardrobeView.draw(u, m);
    }

    private long lastScan;
    private String folderSig = "";

    /** Ordner beobachten: Skins, die man von außen hineinlegt, erscheinen von selbst. */
    private void scanFolder() {
        long now = System.currentTimeMillis();
        if (now - lastScan < 1500) return;
        lastScan = now;
        try (var s = java.nio.file.Files.list(Wardrobe.dir())) {
            StringBuilder sig = new StringBuilder();
            s.filter(p -> p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png")).sorted().forEach(p -> {
                try {
                    sig.append(p.getFileName()).append(java.nio.file.Files.getLastModifiedTime(p).toMillis()).append(';');
                } catch (Exception ignored) {
                }
            });
            String n = sig.toString();
            if (!n.equals(folderSig)) {
                boolean first = folderSig.isEmpty() && lastVersion < 0;
                folderSig = n;
                if (!first) Wardrobe.loadLibrary();
            }
        } catch (Exception ignored) {
        }
    }

    /** Dateiauswahl des Systems. 26.3 liefert kein tinyfd mehr, daher nativ über das Betriebssystem. */
    private void chooseFiles() {
        Thread t = new Thread(() -> {
            String res;
            try {
                res = pickFiles();
            } catch (Throwable e) {
                de.lordmeep.meep.MeepOS.debug("File picker failed: " + e);
                res = null;
                minecraft.execute(() -> {
                    MeepToast.show("folder", "File picker not available", "Opened the skins folder instead");
                    try {
                        java.nio.file.Files.createDirectories(Wardrobe.dir());
                        com.mojang.blaze3d.Blaze3D.openPath(Wardrobe.dir());
                    } catch (Exception ignored) {
                    }
                });
                return;
            }
            if (res == null || res.isBlank()) return;
            List<Path> files = new ArrayList<>();
            for (String part : res.split("[|\\r\\n]+")) if (!part.isBlank()) files.add(Path.of(part.trim()));
            minecraft.execute(() -> onFilesDrop(files));
        }, "Meep file picker");
        t.setDaemon(true);
        t.start();
    }

    private static String pickFiles() throws Exception {
        java.nio.file.Files.createDirectories(Wardrobe.dir());
        String dir = Wardrobe.dir().toAbsolutePath().toString();
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        List<String> cmd = new ArrayList<>();
        if (os.contains("win")) {
            String ps = "[Console]::OutputEncoding=[Text.Encoding]::UTF8;"
                    + "Add-Type -AssemblyName System.Windows.Forms;"
                    + "$o=New-Object System.Windows.Forms.Form -Property @{TopMost=$true;ShowInTaskbar=$false};"
                    + "$d=New-Object System.Windows.Forms.OpenFileDialog;"
                    + "$d.Title='Choose skin files (PNG)';$d.Filter='PNG images (*.png)|*.png';$d.Multiselect=$true;"
                    + "$d.InitialDirectory='" + dir.replace("'", "''") + "';"
                    + "if($d.ShowDialog($o) -eq 'OK'){$d.FileNames -join '|'}";
            String enc = java.util.Base64.getEncoder().encodeToString(ps.getBytes(java.nio.charset.StandardCharsets.UTF_16LE));
            cmd.addAll(List.of("powershell.exe", "-NoProfile", "-STA", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", enc));
        } else if (os.contains("mac")) {
            cmd.addAll(List.of("osascript", "-e",
                    "set fs to choose file with prompt \"Choose skin files (PNG)\" of type {\"png\"} default location (POSIX file \"" + dir + "\") with multiple selections allowed",
                    "-e", "set out to \"\"",
                    "-e", "repeat with f in fs", "-e", "set out to out & POSIX path of f & \"|\"", "-e", "end repeat", "-e", "return out"));
        } else {
            cmd.addAll(List.of("zenity", "--file-selection", "--multiple", "--separator=|", "--title=Choose skin files (PNG)",
                    "--file-filter=*.png", "--filename=" + dir + "/"));
        }
        Process p = new ProcessBuilder(cmd).redirectErrorStream(false).start();
        p.getOutputStream().close();
        String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim();
        int code = p.waitFor();
        if (code != 0 && out.isEmpty() && !os.contains("mac") && !os.contains("win") && code != 1) throw new IllegalStateException("exit " + code);
        return out;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        scanFolder();
        if (Wardrobe.version != lastVersion) {
            lastVersion = Wardrobe.version;
            markDirty();
        }
        super.extractRenderState(g, mouseX, mouseY, delta);
        if (figure == null) return;
        double[] b = PlayerFigure.flyBox("wardrobe", WardrobeView.previewBox(frame.vw, frame.vh));
        double sx = width / frame.vw, sy = height / frame.vh;
        try {
            figure.render(g, (int) Math.round(b[0] * sx), (int) Math.round(b[1] * sy), (int) Math.round((b[0] + b[2]) * sx),
                    (int) Math.round((b[1] + b[3]) * sy), mouseX, mouseY);
        } catch (Throwable t) {
            System.err.println("[Meep] Kleiderschrank-Figur: " + t);
            figure = null;
        }
    }

    // ---------- Eingaben

    @Override
    protected void onClick(Frame.Hit hit, double vx, double vy, boolean doubleClick) {
        if (hit != null && hit.id().equals("figure") && figure != null) {
            figDrag = true;
            return;
        }
        super.onClick(hit, vx, vy, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (figDrag && figure != null) {
            double[] b = WardrobeView.previewBox(frame.vw, frame.vh);
            figure.drag(dx, b[3] * height / frame.vh);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (figDrag) {
            figDrag = false;
            if (figure != null) figure.release();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    protected boolean onScroll(double vx, double vy, double amount) {
        model.scroll = Math.max(0, Math.min(model.maxScroll, model.scroll - amount * 48));
        markDirty();
        return true;
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        int ok = 0;
        String err = null;
        for (Path p : files) {
            if (p.getParent() != null && p.toAbsolutePath().getParent().equals(Wardrobe.dir().toAbsolutePath())) continue; // liegt schon drin
            String e = Wardrobe.addFile(p);
            if (e == null) ok++;
            else err = e;
        }
        if (ok > 0) {
            tab = "skins";
            skinPick = Wardrobe.skins.get(Wardrobe.skins.size() - 1);
            search.setText("");
            MeepToast.show("hanger", ok == 1 ? "Skin added" : ok + " skins added", "Saved in your wardrobe");
        } else if (err != null) MeepToast.show("alert", "Couldn't add the skin", err);
        markDirty();
    }

    @Override
    protected void onSubmit(TextField tf) {
        if (tf == player) addPlayer();
        else if (tf == rename) commitRename();
        else if (tf == search) focus(null);
    }

    @Override
    protected boolean onFieldEscape(TextField tf) {
        if (tf == rename) renaming = false;
        focus(null);
        markDirty();
        return true;
    }

    @Override
    protected void onFieldChanged(TextField tf) {
        if (tf == search) {
            model.scroll = 0;
            markDirty();
        }
    }

    @Override
    protected java.util.Collection<TextField> visibleFields() {
        List<TextField> l = new ArrayList<>();
        if (tab.equals("skins")) {
            if (renaming) l.add(rename);
            l.add(search);
            l.add(player);
        }
        return l;
    }

    private void startRename() {
        Wardrobe.Skin s = selectedSkin();
        if (s == null || s.current) return;
        renaming = true;
        rename.setText(s.name);
        focus(rename);
        rename.selectAll();
    }

    private void commitRename() {
        if (!renaming) return;
        renaming = false;
        Wardrobe.Skin s = selectedSkin();
        String n = rename.text.trim();
        if (s != null && !s.current && !n.isEmpty() && !n.equals(s.name)) Wardrobe.rename(s, n);
        if (focusedField == rename) focus(null);
        markDirty();
    }

    private void addPlayer() {
        String name = player.text.trim();
        if (name.isEmpty()) {
            focus(player);
            return;
        }
        busy = true;
        Wardrobe.addFromPlayer(name).thenAccept(err -> minecraft.execute(() -> {
            busy = false;
            if (err == null) {
                player.setText("");
                tab = "skins";
                if (!Wardrobe.skins.isEmpty()) skinPick = Wardrobe.skins.get(Wardrobe.skins.size() - 1);
                search.setText("");
                MeepToast.show("hanger", "Skin added", name + "'s skin is now in your wardrobe");
            } else MeepToast.show("alert", "Couldn't add the skin", err);
            markDirty();
        }));
        markDirty();
    }

    @Override
    protected void onAction(String id) {
        if (renaming && !id.equals("rename") && !id.equals("f:rename")) commitRename();
        if (id.startsWith("skin:")) {
            int i = Integer.parseInt(id.substring(5));
            if (i >= 0 && i < shown.size()) skinPick = shown.get(i);
        } else if (id.startsWith("fav:")) {
            int i = Integer.parseInt(id.substring(4));
            if (i >= 0 && i < shown.size() && !shown.get(i).current) Wardrobe.toggleFavorite(shown.get(i));
        } else if (id.startsWith("cape:")) {
            int i = Integer.parseInt(id.substring(5));
            capeSel = i - 1; // 0 = kein Cape
        } else if (id.startsWith("del:")) {
            int i = Integer.parseInt(id.substring(4));
            if (i >= 0 && i < shown.size() && !shown.get(i).current && !shown.get(i).main) {
                Wardrobe.Skin s = shown.get(i);
                boolean wasWorn = s == Wardrobe.wornSaved();
                Wardrobe.remove(s);
                if (skinPick == s) skinPick = null;
                Wardrobe.Skin main = Wardrobe.mainSkin();
                if (wasWorn && main != null) {
                    // Den getragenen Skin gelöscht: automatisch zurück zum Hauptskin
                    skinPick = main;
                    wearSkin(main, "Switched to your main skin", "You deleted the skin you were wearing");
                } else MeepToast.show("trash", "Skin removed", s.name);
            }
        } else {
            switch (id) {
                case "back", "back:crumb" -> onClose();
                case "tab:skins" -> {
                    tab = "skins";
                    model.scroll = 0;
                }
                case "tab:capes" -> {
                    tab = "capes";
                    if (focusedField != null) focus(null);
                    model.scroll = 0;
                    if (!Wardrobe.profileLoaded) Wardrobe.loadProfile();
                }
                case "model:classic", "model:slim" -> {
                    Wardrobe.Skin s = selectedSkin();
                    if (s != null) Wardrobe.setSlim(s, id.endsWith("slim"));
                }
                case "addplayer" -> addPlayer();
                case "rename" -> startRename();
                case "setmain" -> {
                    Wardrobe.Skin s = selectedSkin();
                    if (s != null && !s.current) {
                        Wardrobe.setMain(s);
                        MeepToast.show("home", "Main skin set", s.name + " can't be deleted now");
                    }
                }
                case "choose" -> chooseFiles();
                case "folder" -> {
                    try {
                        java.nio.file.Files.createDirectories(Wardrobe.dir());
                        com.mojang.blaze3d.Blaze3D.openPath(Wardrobe.dir());
                    } catch (Exception ignored) {
                    }
                }
                case "savecurrent" -> {
                    Wardrobe.Skin c = Wardrobe.currentSkin;
                    if (c != null) {
                        String err = Wardrobe.addBytes(c.png, minecraft.getUser().getName(), c.slim);
                        if (err == null) MeepToast.show("download", "Saved to your skins", "You can switch back to it any time");
                        else MeepToast.show("alert", "Couldn't save", err);
                    }
                }
                case "apply" -> apply();
                default -> {
                }
            }
        }
        markDirty();
    }

    private void apply() {
        if (busy) return;
        if (tab.equals("skins")) {
            Wardrobe.Skin s = selectedSkin();
            if (s == null || s.current) return;
            wearSkin(s, "Skin changed", "Others see it after you join a world or server again");
        } else {
            Wardrobe.Cape c = selectedCape();
            busy = true;
            Wardrobe.setCape(c).thenAccept(err -> minecraft.execute(() -> {
                busy = false;
                if (err == null) {
                    capeSel = -2;
                    MeepToast.show("hanger", c == null ? "Cape taken off" : "Cape changed", "Others see it after you join a world or server again");
                } else MeepToast.show("alert", "Couldn't change the cape", err);
                markDirty();
            }));
        }
        markDirty();
    }

    private void wearSkin(Wardrobe.Skin s, String title, String sub) {
        busy = true;
        Wardrobe.apply(s).thenAccept(err -> minecraft.execute(() -> {
            busy = false;
            if (err == null) MeepToast.show("hanger", title, sub);
            else MeepToast.show("alert", "Couldn't change the skin", err);
            markDirty();
        }));
        markDirty();
    }

    @Override
    public void onClose() {
        if (parent instanceof MeepTitleScreen ts && ts.showsFigure() && figure != null)
            PlayerFigure.flyFrom(WardrobeView.previewBox(frame.vw, frame.vh), "title");
        minecraft.gui.setScreen(parent);
    }
}
