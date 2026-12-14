package de.lordmeep.meep.screen;

import java.util.ArrayList;
import java.util.List;

import de.lordmeep.meep.mixin.AbstractWidgetAccessor;
import de.lordmeep.meep.mixin.CycleButtonAccessor;
import de.lordmeep.meep.mixin.TooltipAccessor;

import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** Hilfen, um einen (unsichtbaren) Vanilla-Screen über seine Widgets zu bedienen – so bleibt seine ganze Logik erhalten. */
final class VanillaWidgets {

    private VanillaWidgets() {
    }

    /** Alle Widgets eines Screens, auch in Containern (Scroll-Bereiche). */
    static List<AbstractWidget> all(Screen s) {
        List<AbstractWidget> out = new ArrayList<>();
        collect(s.children(), out, 0);
        return out;
    }

    private static void collect(List<? extends GuiEventListener> list, List<AbstractWidget> out, int depth) {
        if (depth > 6) return;
        for (GuiEventListener l : list) {
            if (l instanceof AbstractWidget w && !(l instanceof ContainerEventHandler)) out.add(w);
            else if (l instanceof ContainerEventHandler c) {
                if (l instanceof AbstractWidget w) out.add(w);
                collect(c.children(), out, depth + 1);
            }
        }
    }

    static String key(Component c) {
        return c != null && c.getContents() instanceof TranslatableContents tc ? tc.getKey() : "";
    }

    /** Übersetzungs-Schlüssel eines Widgets: bei CycleButtons der Name, sonst die Beschriftung. */
    static String key(AbstractWidget w) {
        if (w instanceof CycleButton<?> cb) {
            try {
                return key(((CycleButtonAccessor) cb).meep$name());
            } catch (Throwable ignored) {
            }
        }
        return key(w.getMessage());
    }

    static String name(AbstractWidget w) {
        if (w instanceof CycleButton<?> cb) {
            try {
                return strip(((CycleButtonAccessor) cb).meep$name().getString());
            } catch (Throwable ignored) {
            }
        }
        return strip(w.getMessage().getString());
    }

    static String tooltip(AbstractWidget w) {
        try {
            Tooltip t = ((AbstractWidgetAccessor) w).meep$tooltip().get();
            return t == null ? null : strip(((TooltipAccessor) t).meep$message().getString());
        } catch (Throwable e) {
            return null;
        }
    }

    static String strip(String s) {
        return s == null ? "" : s.replaceAll("§.", "").trim();
    }

    /** Klickt das Widget, als hätte man es angeklickt (nur wenn aktiv). */
    static boolean click(AbstractWidget w) {
        if (w == null || !w.isActive()) return false;
        MouseButtonEvent ev = new MouseButtonEvent(w.getX() + w.getWidth() / 2.0, w.getY() + w.getHeight() / 2.0, new MouseButtonInfo(0, 0));
        w.onClick(ev, false);
        return true;
    }

    /** Cycle-Button so oft weiterschalten, bis der gewünschte Wert erreicht ist. */
    static <T> void cycleTo(CycleButton<T> cb, Object target) {
        if (cb == null || !cb.isActive()) return;
        for (int i = 0; i < 12 && !target.equals(cb.getValue()); i++) {
            MouseButtonEvent ev = new MouseButtonEvent(cb.getX() + 1, cb.getY() + 1, new MouseButtonInfo(0, 0));
            cb.onClick(ev, false);
        }
    }
}
