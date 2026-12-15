package de.lordmeep.meep.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

import net.minecraft.client.gui.screens.Screen;

/** Begleit-Mods, die sich bei MeepOS angemeldet haben: sie bekommen einen Eintrag im Hauptmenü und im Pausemenü. */
public final class MeepCompanions {

    /**
     * @param id     eindeutige id (meist die Mod-id)
     * @param name   Name im Menü
     * @param icon   Name eines MeepOS-Icons (z. B. "book")
     * @param open   baut den Screen; bekommt den Screen, zu dem „Zurück“ führen soll
     */
    public record Companion(String id, String name, String icon, Function<Screen, Screen> open) {}

    private static final List<Companion> LIST = new ArrayList<>();

    private MeepCompanions() {}

    static final MeepCompanions INSTANCE = new MeepCompanions();

    public static MeepCompanions instance() {
        return INSTANCE;
    }

    public void add(String id, String name, String icon, Function<Screen, Screen> open) {
        LIST.removeIf(c -> c.id().equals(id));
        LIST.add(new Companion(id, name, icon, open));
    }

    /** Wiki-Seiten für Items (z. B. Meepedia): baut den Screen für ein Item; section z. B. "@recipe" oder null. */
    public interface ItemPages {
        Screen open(Screen parent, String itemId, String section);
    }

    private static ItemPages itemPages;

    public void itemPages(ItemPages pages) {
        itemPages = pages;
    }

    public static boolean hasItemPages() {
        return itemPages != null;
    }

    /** Öffnet die Wiki-Seite eines Items (false = keine Begleit-Mod dafür oder Fehler). */
    public static boolean openItem(Screen parent, String itemId, String section) {
        if (itemPages == null) return false;
        try {
            Screen s = itemPages.open(parent, itemId, section);
            if (s == null) return false;
            net.minecraft.client.Minecraft.getInstance().gui.setScreen(s);
            return true;
        } catch (Throwable t) {
            System.err.println("[MeepOS] Item-Seite konnte nicht geöffnet werden: " + t);
            return false;
        }
    }

    public static List<Companion> all() {
        return Collections.unmodifiableList(LIST);
    }

    public static Companion get(String id) {
        for (Companion c : LIST) if (c.id().equals(id)) return c;
        return null;
    }

    /** Öffnet eine Begleit-Mod; Fehler landen im Log statt das Spiel abstürzen zu lassen. */
    public static boolean open(String id, Screen parent) {
        Companion c = get(id);
        if (c == null) return false;
        try {
            net.minecraft.client.Minecraft.getInstance().gui.setScreen(c.open().apply(parent));
            return true;
        } catch (Throwable t) {
            System.err.println("[MeepOS] " + c.name() + " konnte nicht geöffnet werden: " + t);
            return false;
        }
    }
}
