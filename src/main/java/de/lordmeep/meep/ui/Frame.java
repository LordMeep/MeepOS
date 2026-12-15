package de.lordmeep.meep.ui;

import java.awt.geom.Rectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Zustand eines gezeichneten Bildes: Hover, Animationen, Klickflächen. Reines Java (testbar ohne Minecraft). */
public final class Frame {

    public record Hit(Rectangle2D rect, String id, double radius) {}

    public record Ripple(double x, double y, long start, Hit clip) {}

    public static final long RIPPLE_MS = 520;

    public long now;
    public double vw = 1280, vh = 720;   // virtuelle Größe (Höhe immer 720)

    public String hover;                  // Button/Element unter der Maus
    public String focusCard;              // Karte unter der Maus
    public final Map<String, Float> hoverProg = new HashMap<>();
    public final Map<String, Float> focusProg = new HashMap<>();
    public float focusMax;
    /** Hat sich im letzten animate() eine Karten-Hervorhebung bewegt? (betrifft alle Karten → ganz neu zeichnen) */
    public boolean focusChanged;

    public final List<Hit> hits = new ArrayList<>();
    /** Bereiche, die sich beim Hovern eines Elements zusätzlich ändern (z. B. sein Tooltip) – für das Teil-Neuzeichnen. */
    public final Map<String, java.awt.geom.Rectangle2D> hoverExtents = new HashMap<>();
    public final List<Hit> cards = new ArrayList<>();
    /** Pro Karte: Anzahl der Klickflächen, als die Karte fertig gezeichnet war (alles danach liegt darüber). */
    public final List<Integer> cardHitsEnd = new ArrayList<>();
    public final List<Ripple> ripples = new ArrayList<>();

    // Scrollleisten: Geometrie pro Leiste {top, viewH, barH, max, scroll, invertiert(0/1)}, gesetzte Werte beim Ziehen
    public final Map<String, double[]> bars = new HashMap<>();
    public final Map<String, Double> barSet = new HashMap<>();
    public String barDrag;
    public double barGrab;

    /** Minecraft-Items, die nach der Oberfläche obendrauf gezeichnet werden (Icons in Notizen). */
    public record ItemIcon(String id, double x, double y, double size, Rectangle2D clip, int seq, String count) {}

    public final List<ItemIcon> items = new ArrayList<>();
    /** Flächen, die über früher gezeichneten Items liegen (Menüs, Dialoge …) – dort werden diese Items ausgelassen. */
    public final List<Object[]> occluders = new ArrayList<>(); // {Rectangle2D, seq}
    private int seq;

    public void item(String id, double x, double y, double size, Rectangle2D clip) {
        items.add(new ItemIcon(id, x, y, size, clip, seq++, null));
    }

    /** Mit Anzahl unten rechts (wie im Inventar); die Zahl zeichnet Minecraft über das Item, damit nichts sie verdeckt. */
    public void item(String id, double x, double y, double size, Rectangle2D clip, String count) {
        items.add(new ItemIcon(id, x, y, size, clip, seq++, count));
    }

    public void occlude(double x, double y, double w, double h) {
        occluders.add(new Object[]{new Rectangle2D.Double(x, y, w, h), seq++});
    }

    public boolean itemVisible(ItemIcon it) {
        Rectangle2D r = new Rectangle2D.Double(it.x(), it.y(), it.size(), it.size());
        for (Object[] o : occluders) if ((int) o[1] > it.seq() && ((Rectangle2D) o[0]).intersects(r)) return false;
        return true;
    }

    public void resetItems() {
        items.clear();
        occluders.clear();
        seq = 0;
    }

    public Hit hitAt(double x, double y) {
        for (int i = hits.size() - 1; i >= 0; i--) if (hits.get(i).rect().contains(x, y)) return hits.get(i);
        return null;
    }

    /** Karte unter der Maus – aber nicht, wenn etwas darüber liegt (Dialog, Menü, Tooltip …). */
    public Hit cardAt(double x, double y) {
        int top = -1;
        for (int i = hits.size() - 1; i >= 0; i--) {
            if (hits.get(i).rect().contains(x, y)) {
                top = i;
                break;
            }
        }
        for (int i = cards.size() - 1; i >= 0; i--) {
            if (!cards.get(i).rect().contains(x, y)) continue;
            int end = i < cardHitsEnd.size() ? cardHitsEnd.get(i) : Integer.MAX_VALUE;
            return top >= end ? null : cards.get(i);
        }
        return null;
    }

    /**
     * Bewegt alle Hover-/Fokus-Werte in Richtung ihres Ziels.
     * @return true, wenn sich etwas verändert hat (dann neu zeichnen)
     */
    public boolean animate(float dtMs, float durationMs) {
        boolean changed = step(hoverProg, hover, dtMs, durationMs);
        focusChanged = step(focusProg, focusCard, dtMs, durationMs);
        changed |= focusChanged;
        float max = 0f;
        for (float v : focusProg.values()) max = Math.max(max, v);
        focusMax = max;
        return changed;
    }

    private static boolean step(Map<String, Float> map, String target, float dt, float dur) {
        boolean changed = false;
        if (target != null && !map.containsKey(target)) map.put(target, 0f);
        var it = map.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            float goal = e.getKey().equals(target) ? 1f : 0f;
            float v = e.getValue();
            float s = dur <= 0 ? 1f : dt / dur;
            float nv = goal > v ? Math.min(goal, v + s) : Math.max(goal, v - s);
            if (nv != v) {
                e.setValue(nv);
                changed = true;
            }
            if (nv <= 0f && goal == 0f) it.remove();
        }
        return changed;
    }
}
