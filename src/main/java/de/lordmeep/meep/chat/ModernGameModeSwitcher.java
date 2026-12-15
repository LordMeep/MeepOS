package de.lordmeep.meep.chat;

import java.lang.reflect.Field;

import de.lordmeep.meep.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

/**
 * Kleiner Spielmodus-Wechsler (F3 + F4): vier runde Felder an genau den Stellen der Vanilla-Felder (Maus und Tasten
 * funktionieren unverändert), darüber Name und ein Satz, was der Modus macht.
 */
public final class ModernGameModeSwitcher {
    private ModernGameModeSwitcher() {}

    private static Field hoveredF, nameF, modeF, stackF;

    private static Object get(Field f, Object o) throws Exception {
        f.setAccessible(true);
        return f.get(o);
    }

    private static String describe(GameType t) {
        return switch (t) {
            case CREATIVE -> "Every block, flying, no damage";
            case SURVIVAL -> "Gather, craft, build and survive";
            case ADVENTURE -> "Play maps, you can't break blocks";
            case SPECTATOR -> "Fly through walls and just watch";
        };
    }

    /** true = gezeichnet */
    private static Field fmxF, fmyF, fsetF;

    /** Feld unter der Maus (an den Vanilla-Stellen), sonst -1 */
    public static int slotAt(Screen screen, double mx, double my, int count) {
        int slotsY = screen.height / 2 - 31, slotsX = screen.width / 2 - 59;
        for (int i = 0; i < count; i++) {
            int sx = slotsX + i * 31;
            if (mx >= sx && mx < sx + 26 && my >= slotsY && my < slotsY + 26) return i;
        }
        return -1;
    }

    /** Wie Vanilla: sobald sich die Maus bewegt hat, wählt Darüberfahren den Modus aus */
    public static void hover(Screen screen, java.util.List<? extends net.minecraft.client.gui.components.AbstractWidget> slots, int mx, int my) throws Exception {
        Class<?> sc = screen.getClass();
        if (fmxF == null) {
            fmxF = sc.getDeclaredField("firstMouseX");
            fmyF = sc.getDeclaredField("firstMouseY");
            fsetF = sc.getDeclaredField("setFirstMousePos");
            fmxF.setAccessible(true);
            fmyF.setAccessible(true);
            fsetF.setAccessible(true);
        }
        if (!fsetF.getBoolean(screen)) {
            fmxF.setInt(screen, mx);
            fmyF.setInt(screen, my);
            fsetF.setBoolean(screen, true);
        }
        boolean still = fmxF.getInt(screen) == mx && fmyF.getInt(screen) == my;
        if (still) return;
        int i = slotAt(screen, mx, my, slots.size());
        if (i >= 0) select(screen, slots.get(i));
    }

    public static void select(Screen screen, Object slot) throws Exception {
        if (hoveredF == null) hoveredF = screen.getClass().getDeclaredField("currentlyHovered");
        hoveredF.setAccessible(true);
        hoveredF.set(screen, slotIcon(slot));
    }

    public static boolean render(Screen screen, GuiGraphicsExtractor g, java.util.List<? extends net.minecraft.client.gui.components.AbstractWidget> slots, int mx, int my) throws Exception {
        hover(screen, slots, mx, my);
        if (hoveredF == null) hoveredF = screen.getClass().getDeclaredField("currentlyHovered");
        Object hov = get(hoveredF, screen);
        if (hov == null) return false;
        Class<?> ic = hov.getClass();
        if (nameF == null) {
            nameF = ic.getDeclaredField("name");
            modeF = ic.getDeclaredField("mode");
            stackF = ic.getDeclaredField("renderStack");
        }
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int w = screen.width, h = screen.height;
        Component name = (Component) get(nameF, hov);
        GameType target = (GameType) get(modeF, hov);
        GameType current = mc.gameMode == null ? null : mc.gameMode.getPlayerMode();
        String desc = describe(target);
        String hint = "F4 or mouse to pick · click or let go of F3";
        int slotsY = h / 2 - 31, slotsX = w / 2 - 59;
        // feste Breite: so breit wie der längste Text aller Modi, damit das Fenster beim Wechseln nicht springt
        int textW = font.width(hint);
        for (GameType gt : GameType.values()) textW = Math.max(textW, Math.max(font.width(gt.getLongDisplayName()), font.width(describe(gt))));
        textW = Math.max(textW, font.width(name));
        int panelW = Math.max(119 + 20, textW + 20);
        int x0 = w / 2 - panelW / 2, y0 = slotsY - 30, y1 = slotsY + 26 + 20;
        ModernChat.round(g, ModernChat.ROUND, x0, y0, x0 + panelW, y1, ModernTab.argb(0x0a0d13, 0.84f));
        g.text(font, name, w / 2 - font.width(name) / 2, y0 + 6, 0xfff0f6fc, false);
        g.text(font, desc, w / 2 - font.width(desc) / 2, y0 + 17, 0xff9aa4ae, false);
        Theme.Accent a = Theme.accent();
        for (int i = 0; i < slots.size(); i++) {
            var s = slots.get(i);
            int sx = slotsX + i * 31, sy = slotsY;
            Object icon = slotIcon(s);
            boolean sel = icon == hov;
            if (sel) {
                ModernChat.round(g, ModernChat.ROUND, sx - 1, sy - 1, sx + 27, sy + 27, ModernTab.argb(a.c1(), 0.35f));
                ModernChat.round(g, ModernChat.ROUND, sx, sy, sx + 26, sy + 26, ModernTab.argb(a.c1(), 0.55f));
            } else ModernChat.round(g, ModernChat.ROUND, sx, sy, sx + 26, sy + 26, ModernTab.argb(0xffffff, 0.08f));
            if (icon != null) {
                g.item((ItemStack) get(stackF, icon), sx + 5, sy + 5);
                if (current != null && get(modeF, icon) == current) g.fill(sx + 11, sy + 28, sx + 15, sy + 30, 0xffc9d1d9);
            }
        }
        g.text(font, hint, w / 2 - font.width(hint) / 2, slotsY + 26 + 7, 0xff8b949e, false);
        return true;
    }

    private static Field slotIconF;

    private static Object slotIcon(Object slot) throws Exception {
        if (slotIconF == null) slotIconF = slot.getClass().getDeclaredField("icon");
        return get(slotIconF, slot);
    }
}
