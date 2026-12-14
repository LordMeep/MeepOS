package de.lordmeep.meep.data;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.imageio.ImageIO;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.CustomValue;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.api.metadata.ModEnvironment;
import net.fabricmc.loader.api.metadata.ModMetadata;
import net.fabricmc.loader.api.metadata.ModOrigin;
import net.fabricmc.loader.api.metadata.Person;

/**
 * Alle geladenen Mods mit den Infos für den Mods-Screen. Nutzt Mod Menu (falls installiert, per Reflection) für
 * Abzeichen, Eltern-Mod, übersetzte Beschreibungen, Config-Screens und Update-Infos.
 */
public final class ModCatalog {

    public static final Set<String> MEEP = Set.of("meepos", "meepedia", "blockwrapped", "itemwaypoints", "autofish", "wesequencer");
    private static final Set<String> SYSTEM = Set.of("minecraft", "java", "fabricloader", "mixinextras");

    public static final class Mod {
        public String id, name, version, description = "", website, issues, source;
        public List<String> authors = new ArrayList<>(), contributors = new ArrayList<>(), licenses = new ArrayList<>();
        public Set<String> badges = new LinkedHashSet<>();
        public String parent;
        public List<String> children = new ArrayList<>();
        public List<String> requires = new ArrayList<>(), requiredBy = new ArrayList<>();
        public ModEnvironment environment = ModEnvironment.UNIVERSAL;
        public Path file;
        public long fileSize = -1;
        public boolean library, system, meep, configurable, update;
        public String updateLink;
        ModContainer container;

        public String sortName() {
            return name.toLowerCase(Locale.ROOT);
        }
    }

    private static final Map<String, Optional<BufferedImage>> ICONS = new ConcurrentHashMap<>();
    private static final Set<String> LOADING = ConcurrentHashMap.newKeySet();

    private final Map<String, Mod> mods = new LinkedHashMap<>();

    public ModCatalog() {
        Map<String, Object> mm = modMenuMods();
        for (ModContainer c : FabricLoader.getInstance().getAllMods()) {
            ModMetadata md = c.getMetadata();
            Mod m = new Mod();
            m.container = c;
            m.id = md.getId();
            m.name = md.getName() == null || md.getName().isBlank() ? m.id : md.getName();
            m.version = md.getVersion().getFriendlyString();
            m.description = md.getDescription() == null ? "" : md.getDescription();
            for (Person p : md.getAuthors()) m.authors.add(p.getName());
            for (Person p : md.getContributors()) m.contributors.add(p.getName());
            m.licenses.addAll(md.getLicense());
            md.getContact().get("homepage").ifPresent(s -> m.website = s);
            md.getContact().get("issues").ifPresent(s -> m.issues = s);
            md.getContact().get("sources").ifPresent(s -> m.source = s);
            m.environment = md.getEnvironment();
            m.parent = c.getContainingMod().map(p -> p.getMetadata().getId()).orElse(null);
            for (ModDependency dep : md.getDependencies()) {
                if (dep.getKind() == ModDependency.Kind.DEPENDS && !dep.getModId().equals(m.id) && !m.requires.contains(dep.getModId()))
                    m.requires.add(dep.getModId());
            }
            m.system = SYSTEM.contains(m.id) || "builtin".equals(md.getType());
            m.meep = MEEP.contains(m.id);
            // Abzeichen aus fabric.mod.json (custom.modmenu)
            CustomValue cv = md.getCustomValue("modmenu");
            if (cv != null && cv.getType() == CustomValue.CvType.OBJECT) {
                CustomValue badges = cv.getAsObject().get("badges");
                if (badges != null && badges.getType() == CustomValue.CvType.ARRAY)
                    for (CustomValue b : badges.getAsArray()) if (b.getType() == CustomValue.CvType.STRING) m.badges.add(b.getAsString());
                CustomValue parent = cv.getAsObject().get("parent");
                if (parent != null && parent.getType() == CustomValue.CvType.STRING) m.parent = parent.getAsString();
                else if (parent != null && parent.getType() == CustomValue.CvType.OBJECT && parent.getAsObject().get("id") != null)
                    m.parent = parent.getAsObject().get("id").getAsString();
            }
            // Mod Menu weiß es genauer (übersetzte Texte, generierte Eltern wie bei Fabric API)
            Object mmMod = mm.get(m.id);
            if (mmMod != null) {
                String desc = call(mmMod, "getTranslatedDescription");
                if (desc != null && !desc.isBlank()) m.description = desc;
                String parent = call(mmMod, "getParent");
                if (parent != null && !parent.isBlank()) m.parent = parent;
                Object badges = call(mmMod, "getBadges");
                if (badges instanceof Collection<?> col) for (Object b : col) m.badges.add(((Enum<?>) b).name().toLowerCase(Locale.ROOT));
                Boolean up = call(mmMod, "hasUpdate");
                m.update = up != null && up;
                if (m.update) {
                    Object info = call(mmMod, "getUpdateInfo");
                    if (info != null) m.updateLink = call(info, "getDownloadLink");
                }
            }
            if (m.environment == ModEnvironment.CLIENT) m.badges.add("client");
            m.badges.remove("deprecated");
            m.library = m.badges.contains("library") || m.system;
            m.configurable = hasConfigScreen(m.id);
            // Datei
            try {
                ModContainer root = c;
                while (root.getContainingMod().isPresent()) root = root.getContainingMod().get();
                if (root.getOrigin().getKind() == ModOrigin.Kind.PATH && !root.getOrigin().getPaths().isEmpty()) {
                    Path p = root.getOrigin().getPaths().get(0);
                    if (Files.isRegularFile(p)) {
                        m.file = p;
                        m.fileSize = Files.size(p);
                    }
                }
            } catch (Throwable ignored) {
            }
            mods.put(m.id, m);
        }
        // Eltern, die gar nicht geladen sind, ignorieren; Kinder + „Required by“ eintragen
        for (Mod m : mods.values()) {
            if (m.parent != null && (!mods.containsKey(m.parent) || m.parent.equals(m.id))) m.parent = null;
            if (m.parent != null) mods.get(m.parent).children.add(m.id);
            for (String r : m.requires) {
                Mod dep = mods.get(r);
                if (dep != null && !dep.requiredBy.contains(m.id)) dep.requiredBy.add(m.id);
            }
        }
        for (Mod m : mods.values()) {
            m.children.sort((a, b) -> get(a).sortName().compareTo(get(b).sortName()));
            m.requiredBy.sort((a, b) -> get(a).sortName().compareTo(get(b).sortName()));
        }
    }

    public Collection<Mod> all() {
        return mods.values();
    }

    public Mod get(String id) {
        return mods.get(id);
    }

    /** Das Icon (asynchron geladen); null solange nicht da oder keins vorhanden. onLoaded läuft nach dem Laden. */
    public BufferedImage icon(Mod m, Runnable onLoaded) {
        Optional<BufferedImage> img = ICONS.get(m.id);
        if (img != null) return img.orElse(null);
        if (LOADING.add(m.id)) {
            Thread t = new Thread(() -> {
                BufferedImage out = null;
                try {
                    Optional<String> path = m.container.getMetadata().getIconPath(64);
                    if (path.isPresent()) {
                        Optional<Path> p = m.container.findPath(path.get());
                        if (p.isPresent()) try (InputStream in = Files.newInputStream(p.get())) {
                            out = ImageIO.read(in);
                        }
                    }
                } catch (Throwable ignored) {
                }
                ICONS.put(m.id, Optional.ofNullable(out));
                LOADING.remove(m.id);
                if (onLoaded != null) onLoaded.run();
            }, "Meep mod icon");
            t.setDaemon(true);
            t.start();
        }
        return null;
    }

    // ------------------------------------------------------------------ Mod Menu (optional, Reflection)

    private static Class<?> modMenu() {
        if (!FabricLoader.getInstance().isModLoaded("modmenu")) return null;
        try {
            return Class.forName("com.terraformersmc.modmenu.ModMenu");
        } catch (Throwable t) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> modMenuMods() {
        Class<?> mm = modMenu();
        if (mm == null) return Map.of();
        try {
            return (Map<String, Object>) mm.getField("MODS").get(null);
        } catch (Throwable t) {
            return Map.of();
        }
    }

    public static boolean hasConfigScreen(String id) {
        Class<?> mm = modMenu();
        if (mm == null) return false;
        try {
            return (Boolean) mm.getMethod("hasConfigScreen", String.class).invoke(null, id);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Config-Screen über Mod Menu (null, wenn keiner oder Fehler). */
    public static net.minecraft.client.gui.screens.Screen configScreen(String id, net.minecraft.client.gui.screens.Screen parent) {
        Class<?> mm = modMenu();
        if (mm == null) return null;
        try {
            return (net.minecraft.client.gui.screens.Screen) mm.getMethod("getConfigScreen", String.class, net.minecraft.client.gui.screens.Screen.class)
                    .invoke(null, id, parent);
        } catch (Throwable t) {
            System.err.println("[Meep] Config-Screen von " + id + " fehlgeschlagen: " + t);
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T call(Object o, String method) {
        try {
            Method m = o.getClass().getMethod(method);
            m.setAccessible(true);
            return (T) m.invoke(o);
        } catch (Throwable t) {
            return null;
        }
    }
}
