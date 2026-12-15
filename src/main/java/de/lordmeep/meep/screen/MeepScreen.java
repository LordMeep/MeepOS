package de.lordmeep.meep.screen;

import java.awt.AlphaComposite;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.concurrent.atomic.AtomicInteger;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;

import de.lordmeep.meep.ui.Frame;
import de.lordmeep.meep.ui.Theme;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Basis aller Meep-Screens: zeichnet die Oberfläche mit Java2D in voller Fensterauflösung ({@link Ui}),
 * lädt sie als Textur hoch und legt sie über den Minecraft-Hintergrund (Panorama bzw. unscharfe Welt).
 * Kümmert sich um Hover, Fokus-Animationen, Klickwellen, Einblenden und Neuzeichnen nur bei Bedarf.
 */
public abstract class MeepScreen extends Screen {

    private static final AtomicInteger IDS = new AtomicInteger();
    private static final long FADE_MS = 200, FRAME_MS = 16;
    private static final float HOVER_MS = 140f;

    protected final Frame frame = new Frame();
    private final Identifier textureId = Identifier.fromNamespaceAndPath("meepos", "screen_" + IDS.incrementAndGet());

    private DynamicTexture texture;
    private BufferedImage image, base;
    private int texW, texH;
    private double pxPerUnit;
    private boolean dirty = true, overlayDirty, hoverDirty, caretDirty;
    /** Bereiche (Pixel) des letzten Teil-Neuzeichnens – damit auch der letzte Schritt einer Animation sauber landet. */
    private java.awt.Rectangle lastHoverRegion, lastRippleRegion;
    /** Gleitender Mittelwert, wie lange ein komplettes Neuzeichnen dauert (ms) – bestimmt die Animations-Bildrate. */
    private float drawCostMs = 8f;
    private String lastCaretKey = "";
    private boolean hoverPartial;
    private long openedAt, lastFrame, lastRender;
    private String lastKey = "";

    /** Der Vanilla-Screen, den dieser Meep-Screen ersetzt (für die Absturzsicherung); null = unbekannt. */
    public Screen vanillaFallback;
    /** Ist schon einmal abgestürzt: keine weiteren Aufrufe, der Vanilla-Screen kommt gleich. */
    public boolean guardFailed;

    // ---------- Übergänge zwischen Screens
    private Transition.Taken xfade;
    private long lastFullRender;
    private int headVersion;
    private java.awt.Rectangle xfadeBox;
    private boolean xfadeUploaded;
    private String lastTransitionKey;
    private long xfadeStart;
    private boolean crossfaded;
    private int[] blendBuf, lastUploaded;
    private float lastShownAlpha = 1f;
    private double sideFrom = Double.NaN;
    private long sideStart, shownAt;
    private static final long SIDE_MS = 300;

    /** true = was unter der Maus ist, ändert auch Stellen außerhalb des Elements (z. B. die Infozeile der Settings). */
    /**
     * Ändert sich dieser Schlüssel (z. B. der offene Tab), blendet der Screen vom alten Bild zum neuen über,
     * statt hart umzuspringen. null = kein Überblenden.
     */
    protected String transitionKey() {
        return null;
    }

    /** Vom gerade sichtbaren Bild zum nächsten überblenden (pixelgenau wie beim Screenwechsel). */
    protected void crossfade() {
        if (Theme.reducedMotion || de.lordmeep.meep.data.MeepConfig.lightweight) return;
        int[] shown = xfade != null && blendBuf != null ? blendBuf : lastUploaded;
        if (shown == null || shown.length != texW * texH) return;
        xfade = new Transition.Taken(shown.clone(), 1f, Double.NaN);
        xfadeStart = 0;
        xfadeBox = null;
        xfadeUploaded = false;
        dirty = true;
    }

    protected boolean redrawAllOnHover() {
        return false;
    }

    /** Breite der Seitenleiste dieses Screens (virtuelle Einheiten), damit der nächste Screen sie weich übernehmen kann; NaN = keine. */
    protected double sidebarWidth() {
        return shellSidebar() ? lastShellW : Double.NaN;
    }

    private double lastShellW = de.lordmeep.meep.ui.ShellView.FULL;

    // ---------- Gemeinsame Seitenleiste (Multiplayer, Singleplayer …): klappt wie im Hauptmenü auf und zu
    private float shellLin = de.lordmeep.meep.data.MeepConfig.compactSidebar ? 0f : 1f, shellP = shellLin;
    private boolean shellOpen = !de.lordmeep.meep.data.MeepConfig.compactSidebar, shellMoving;
    private long shellHoverStart = -1, shellLeaveStart = -1, shellLast;

    private static float smoothstep(float t) {
        return t * t * (3 - 2 * t);
    }

    private void tickShell(long now, double vx) {
        float dt = shellLast == 0 ? 0f : Math.min(0.05f, (now - shellLast) / 1000f);
        shellLast = now;
        if (!de.lordmeep.meep.data.MeepConfig.compactSidebar) shellOpen = true;
        else {
            boolean inside = vx >= 0 && vx < de.lordmeep.meep.ui.ShellView.width(shellP);
            if (inside) {
                shellLeaveStart = -1;
                if (shellHoverStart < 0) shellHoverStart = now;
                if (!shellOpen && now - shellHoverStart >= 150) shellOpen = true;
            } else {
                shellHoverStart = -1;
                if (shellLeaveStart < 0) shellLeaveStart = now;
                if (shellOpen && now - shellLeaveStart >= 90) shellOpen = false; // schnell zu, damit man die Liste gleich sieht
            }
        }
        float target = shellOpen ? 1f : 0f;
        shellLin = Theme.reducedMotion ? target : shellLin < target ? Math.min(target, shellLin + dt / 0.28f) : Math.max(target, shellLin - dt / 0.18f);
        float np = smoothstep(shellLin);
        shellMoving = np != shellP;
        shellP = np;
    }

    /** true = dieser Screen zeichnet die gemeinsame Seitenleiste ({@link de.lordmeep.meep.ui.ShellView}). */
    protected boolean shellSidebar() {
        return false;
    }

    /** Seitenleisten-Breite, die vom vorherigen Screen weich zu {@code target} wandert. */
    protected double sideMorph(double target) {
        if (Double.isNaN(sideFrom)) return target;
        long now = System.currentTimeMillis();
        if (sideStart == 0) sideStart = now;
        float t = Transition.ease((now - sideStart) / (float) SIDE_MS);
        if (t >= 1f) {
            sideFrom = Double.NaN;
            return target;
        }
        return sideFrom + (target - sideFrom) * t;
    }

    /** Breite, mit der die Seitenleiste des vorherigen Screens zuletzt zu sehen war (NaN = keine/schon übernommen). */
    protected double takeSidebarFrom() {
        double v = sideFrom;
        sideFrom = Double.NaN;
        return v;
    }

    protected MeepScreen(String title) {
        super(Component.literal(title));
    }

    /** Oberfläche zeichnen (Koordinaten: virtuelle Pixel, Höhe 720). */
    protected abstract void draw(Ui u);

    /** Klick auf ein Element mit dieser id. */
    protected abstract void onAction(String id);

    /** Eigene Animationen eines Screens (z. B. einblendende Kacheln): solange true, wird laufend neu gezeichnet. */
    protected boolean extraAnimating(long now) {
        return false;
    }

    /** Zusätzliche Deckkraft des Meep-Overlays (z. B. für Einblendungen). */
    protected float overlayAlpha() {
        return 1f;
    }

    /** Ändert sich dieser Wert (z. B. Uhrzeit, Ping), wird neu gezeichnet. */
    protected String redrawKey() {
        return "";
    }

    // ---------- Textfelder ----------

    /** Textfelder dieses Screens, nach der id, unter der sie gezeichnet werden. */
    protected final java.util.Map<String, de.lordmeep.meep.ui.TextField> fields = new java.util.LinkedHashMap<>();
    protected de.lordmeep.meep.ui.TextField focusedField;
    private boolean draggingField;

    protected void focus(de.lordmeep.meep.ui.TextField tf) {
        if (focusedField == tf) return;
        if (focusedField != null && isSearch(focusedField) && !focusedField.text.isBlank())
            de.lordmeep.meep.data.SearchHistory.add(searchKey(focusedField), focusedField.text);
        if (focusedField != null) focusedField.focused = false;
        focusedField = tf;
        if (tf != null) {
            tf.focused = true;
            tf.touch();
        }
        if (minecraft != null) minecraft.onTextInputFocusChange(this, tf != null);
        dirty = true;
    }

    /** Enter in einem Textfeld. */
    protected void onSubmit(de.lordmeep.meep.ui.TextField tf) {
    }

    /** Text in einem Feld wurde geändert. */
    protected void onFieldChanged(de.lordmeep.meep.ui.TextField tf) {
    }

    /** Escape, während ein Feld fokussiert ist: true = verbraucht. */
    protected boolean onFieldEscape(de.lordmeep.meep.ui.TextField tf) {
        focus(null);
        return true;
    }

    /** Tab: zum nächsten Feld (in Reihenfolge von {@link #fields}). */
    protected void cycleFocus(boolean back) {
        java.util.List<de.lordmeep.meep.ui.TextField> list = new java.util.ArrayList<>(visibleFields());
        if (list.isEmpty()) return;
        int i = list.indexOf(focusedField);
        i = i < 0 ? 0 : Math.floorMod(i + (back ? -1 : 1), list.size());
        focus(list.get(i));
        list.get(i).selectAll();
    }

    /** Felder, die gerade sichtbar sind (für Tab). Standard: alle. */
    protected java.util.Collection<de.lordmeep.meep.ui.TextField> visibleFields() {
        return fields.values();
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        // Strg+F: immer direkt ins Suchfeld des Screens springen
        if (event.hasControlDown() && event.key() == InputConstants.KEY_F) {
            de.lordmeep.meep.ui.TextField search = fields.get("f:search");
            if (search == null) search = fields.get("search");
            if (search != null && visibleFields().contains(search)) {
                focus(search);
                search.selectAll();
                dirty = true;
                return true;
            }
        }
        de.lordmeep.meep.ui.TextField tf = focusedField;
        if (tf == null) return super.keyPressed(event);
        int key = event.key();
        boolean ctrl = event.hasControlDown(), shift = event.hasShiftDown();
        String before = tf.text;
        if (key == InputConstants.KEY_ESCAPE) {
            if (onFieldEscape(tf)) {
                dirty = true;
                return true;
            }
            return super.keyPressed(event);
        } else if ((key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) && (shift || tf.enterNewline) && tf.multiline) {
            tf.newline();
        } else if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
            if (isSearch(tf) && !tf.text.isBlank()) de.lordmeep.meep.data.SearchHistory.add(searchKey(tf), tf.text);
            onSubmit(tf);
        } else if ((key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN) && tf.multiline && tf.lineMove(Ui.measurer(), key == InputConstants.KEY_UP ? -1 : 1, shift)) {
            // Cursor eine Zeile hoch/runter
        } else if (key == InputConstants.KEY_TAB) {
            cycleFocus(shift);
        } else if (key == InputConstants.KEY_BACKSPACE) {
            tf.backspace(ctrl);
        } else if (key == InputConstants.KEY_DELETE) {
            tf.delete(ctrl);
        } else if (key == InputConstants.KEY_LEFT) {
            tf.left(ctrl, shift);
        } else if (key == InputConstants.KEY_RIGHT) {
            tf.right(ctrl, shift);
        } else if (key == InputConstants.KEY_HOME) {
            tf.home(shift);
        } else if (key == InputConstants.KEY_END) {
            tf.end(shift);
        } else if (event.isSelectAll()) {
            tf.selectAll();
        } else if (event.isCopy()) {
            if (tf.hasSelection()) minecraft.keyboardHandler.setClipboard(tf.selected());
        } else if (event.isCut()) {
            if (tf.hasSelection()) {
                minecraft.keyboardHandler.setClipboard(tf.selected());
                tf.insert("");
            }
        } else if (event.isPaste()) {
            tf.insert(minecraft.keyboardHandler.getClipboard());
        } else {
            return true; // andere Tasten nicht ins Spiel durchreichen
        }
        if (!before.equals(tf.text)) onFieldChanged(tf);
        dirty = true;
        return true;
    }

    @Override
    public boolean charTyped(net.minecraft.client.input.CharacterEvent event) {
        if (focusedField == null) return super.charTyped(event);
        // Strg + Taste ist ein Kürzel (z. B. Strg + Leertaste), kein Text – AltGr (Strg + Alt) tippt aber Zeichen wie @
        boolean ctrl = com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_LCONTROL)
                || com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_RCONTROL);
        boolean alt = com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_LALT)
                || com.mojang.blaze3d.platform.InputConstants.isKeyDown(com.mojang.blaze3d.platform.InputConstants.KEY_RALT);
        if (ctrl && !alt) return true;
        if (event.isAllowedChatCharacter()) {
            String before = focusedField.text;
            focusedField.insert(event.codepointAsString());
            if (!before.equals(focusedField.text)) onFieldChanged(focusedField);
            dirty = true;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (TimerOverlay.drag(this, event)) return true;
        if (frame.barDrag != null) {
            dragBar(event.y() * (frame.vh / height));
            return true;
        }
        if (draggingField && focusedField != null) {
            focusedField.dragTo(Ui.measurer(), event.x() * (frame.vw / width), event.y() * (frame.vh / height));
            dirty = true;
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (TimerOverlay.release()) return true;
        if (frame.barDrag != null) {
            frame.barDrag = null;
            dirty = true;
            return true;
        }
        draggingField = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        double vx = x * (frame.vw / width), vy = y * (frame.vh / height);
        boolean smooth = de.lordmeep.meep.data.MeepConfig.smoothScroll && !de.lordmeep.meep.ui.Theme.reducedMotion;
        if (smooth) {
            // nur prüfen, ob hier gescrollt werden kann; der Weg wird über die nächsten Frames verteilt
            if (onScroll(vx, vy, 0)) {
                // Richtungswechsel oder andere Stelle: Rest verwerfen, damit es sofort reagiert
                if (Math.signum(scrollY) != Math.signum(scrollPending) || Math.abs(vx - scrollVX) > 40 || Math.abs(vy - scrollVY) > 40) scrollPending = 0;
                scrollPending += scrollY;
                scrollVX = vx;
                scrollVY = vy;
                dirty = true;
                return true;
            }
        } else if (onScroll(vx, vy, scrollY)) {
            dirty = true;
            return true;
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    private double scrollPending, scrollVX, scrollVY;
    private int lastMouseX = Integer.MIN_VALUE, lastMouseY;

    private void dragBar(double vy) {
        double[] b = frame.bars.get(frame.barDrag);
        if (b == null) return;
        double range = b[1] - b[2];
        double t = range <= 0 ? 0 : Math.max(0, Math.min(1, (vy - frame.barGrab - b[0]) / range));
        if (b[5] == 1) t = 1 - t;
        frame.barSet.put(frame.barDrag.substring("scrollbar:".length()), t * b[3]);
        dirty = true;
    }

    /** Weiches Scrollen: pro Frame einen Teil des offenen Wegs anwenden. */
    private void stepSmoothScroll(float dtMs) {
        if (scrollPending == 0) return;
        double tau = 40 + de.lordmeep.meep.data.MeepConfig.smoothScrollStrength * 2.6; // 66–300 ms
        double k = 1 - Math.exp(-dtMs / tau);
        double step = scrollPending * k;
        if (Math.abs(scrollPending - step) < 0.003) step = scrollPending;
        scrollPending -= step;
        onScroll(scrollVX, scrollVY, step);
        dirty = true;
    }

    /** Mausrad (virtuelle Koordinaten). */
    protected boolean onScroll(double vx, double vy, double amount) {
        return false;
    }

    /** Klick (nach Textfeld-Behandlung). Standard: {@link #onAction} für getroffene Elemente. */
    protected void onClick(Frame.Hit hit, double vx, double vy, boolean doubleClick) {
        if (hit != null) onAction(hit.id());
    }

    protected void markDirty() {
        dirty = true;
    }

    @Override
    protected void init() {
        texW = Math.max(1, minecraft.getWindow().getWidth());
        texH = Math.max(1, minecraft.getWindow().getHeight());
        pxPerUnit = texH / 720.0;
        frame.vw = texW / pxPerUnit;
        frame.vh = 720;
        if (openedAt == 0) openedAt = System.currentTimeMillis();
        shownAt = System.currentTimeMillis();
        Transition.Taken t = Transition.take(texW, texH);
        if (t != null && t.pixels().length == 0) {
            crossfaded = true; // direkter Wechsel ohne Überblenden
            sideFrom = t.sidebar(); // die Seitenleiste darf trotzdem weich wandern
            sideStart = 0;
        } else if (t != null) {
            xfade = t;
            xfadeStart = 0;
            xfadeBox = null;
            xfadeUploaded = false;
            crossfaded = true;
            sideFrom = t.sidebar();
            sideStart = 0;
        }
        if (shellSidebar() && de.lordmeep.meep.data.MeepConfig.compactSidebar && !Double.isNaN(sideFrom)) {
            // Leiste des vorherigen Screens übernehmen: mit genau dieser Breite starten und von dort weich auf/zu
            float p = (float) Math.max(0, Math.min(1, (sideFrom - de.lordmeep.meep.ui.ShellView.RAIL) / (de.lordmeep.meep.ui.ShellView.FULL - de.lordmeep.meep.ui.ShellView.RAIL)));
            float lo = 0f, hi = 1f;
            for (int i = 0; i < 20; i++) {
                float mid = (lo + hi) / 2;
                if (smoothstep(mid) < p) lo = mid;
                else hi = mid;
            }
            shellLin = (lo + hi) / 2;
            shellP = p;
            shellOpen = p > 0.5f;
            sideFrom = Double.NaN;
        }
        shellLast = 0;
        // (Wieder-)Öffnen: kein Überblenden innerhalb des Screens vom alten, längst veralteten Bild (z. B. Settings zeigte
        // vor dem Abstecher in die Console noch „MeepOS“) – den Wechsel deckt schon die Überblendung zwischen den Screens ab
        lastTransitionKey = null;
        dirty = true;
    }

    // ---------- Zeichnen ----------

    /** Überschreiben: true = Vanilla-/Mod-Knöpfe unter der Maus sollen nicht hovern (eigenes Menü liegt darüber). */
    protected boolean blocksHoverBelow(double vx, double vy) {
        return false;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        // liegt ein eigenes Menü über Knöpfen anderer Mods/Vanilla, sollen diese nicht auf die Maus reagieren
        boolean block = blocksHoverBelow(mouseX * (frame.vw / width), mouseY * (frame.vh / height));
        super.extractRenderState(g, block ? -10000 : mouseX, block ? -10000 : mouseY, delta);
        VibeFx.render(g); // Vibe-Partikel zwischen Hintergrund und Oberfläche
        long now = System.currentTimeMillis();
        frame.now = now;

        double vx = mouseX * (frame.vw / width), vy = mouseY * (frame.vh / height);
        Frame.Hit hit = frame.hitAt(vx, vy);
        String newHover = hit == null ? null : hit.id();
        // Hover-Geräusch nur, wenn die Maus selbst auf ein neues Element kommt (nicht beim Scrollen darunter)
        boolean moved = mouseX != lastMouseX || mouseY != lastMouseY;
        lastMouseX = mouseX;
        lastMouseY = mouseY;
        if (moved && newHover != null && !newHover.equals(frame.hover) && openedAt > 0 && now - openedAt > 250 && UiSounds.hoverable(newHover)
                && MeepSplash.menuAlpha() > 0.85f)
            UiSounds.hover();
        if (!java.util.Objects.equals(newHover, frame.hover) && redrawAllOnHover()) dirty = true;
        frame.hover = newHover;
        Frame.Hit card = frame.cardAt(vx, vy);
        frame.focusCard = card == null ? null : card.id();

        if (shellSidebar()) tickShell(now, vx);
        float dt = lastFrame == 0 ? 16f : Math.min(100f, now - lastFrame);
        lastFrame = now;
        stepSmoothScroll(dt);
        boolean animating = frame.animate(dt, Theme.reducedMotion ? 1f : HOVER_MS);

        if (de.lordmeep.meep.data.HeadCache.version != headVersion) {
            headVersion = de.lordmeep.meep.data.HeadCache.version;
            dirty = true; // ein Skin-Kopf ist fertig geladen
        }
        String tk = transitionKey();
        if (tk != null && lastTransitionKey != null && !tk.equals(lastTransitionKey)) crossfade();
        lastTransitionKey = tk;
        String key = redrawKey();
        if (focusedField != null) key += "|field" + System.identityHashCode(focusedField);
        if (!key.equals(lastKey)) {
            lastKey = key;
            dirty = true;
        }
        // Blinkender Cursor: nur das Feld selbst neu zeichnen
        String caretKey = focusedField == null ? "" : Boolean.toString(focusedField.caretVisible(now));
        if (!caretKey.equals(lastCaretKey)) {
            lastCaretKey = caretKey;
            caretDirty = true;
        }

        boolean hadRipples = !frame.ripples.isEmpty();
        frame.ripples.removeIf(r -> now - r.start() > Frame.RIPPLE_MS);
        boolean rippling = !frame.ripples.isEmpty();
        // Schwache Rechner: Animationen dürfen seltener neu zeichnen, damit das Spiel selbst flüssig bleibt
        long frameMs = de.lordmeep.meep.data.MeepConfig.highQuality
                ? Math.min(20, Math.round(drawCostMs)) // High quality: jedes Bild neu, solange es nicht zu teuer wird
                : Math.max(de.lordmeep.meep.data.MeepConfig.lightweight ? 33 : FRAME_MS, Math.min(40, Math.round(drawCostMs * 1.3f)));
        boolean due = now - lastFullRender >= frameMs;
        // Hover-Übergänge, Klickwellen und Überblenden laden nur kleine Bereiche hoch: die dürfen unabhängig davon,
        // wie teuer ein komplettes Neuzeichnen ist, mit (fast) voller Bildrate laufen – so fühlt sich Klicken weich an
        long partialMs = de.lordmeep.meep.data.MeepConfig.highQuality ? 0 : de.lordmeep.meep.data.MeepConfig.lightweight ? 33 : FRAME_MS;
        boolean dueP = now - lastRender >= partialMs;
        if (due && (!Double.isNaN(sideFrom) || shellMoving || frame.focusChanged || extraAnimating(now))) dirty = true;
        else if (dueP && animating) {
            hoverDirty = true; // nur Hover-Übergänge: nur diese Elemente neu zeichnen
            hoverPartial = true;
        } else if (!animating && hoverPartial && due) {
            dirty = true; // Hover fertig: einmal komplett, falls ein Element außerhalb seiner Fläche etwas gezeigt hat
            hoverPartial = false;
        }
        if (xfade != null && dueP) overlayDirty = true;
        if ((rippling && dueP) || (hadRipples && !rippling)) overlayDirty = true;

        if (dirty || overlayDirty || hoverDirty || caretDirty || texture == null) {
            // Während des Überblendens nicht jedes Bild neu zeichnen: die Grundebene bleibt, nur die Mischung ändert sich
            boolean full = dirty || base == null || texture == null;
            java.awt.Rectangle region = null;
            if (!full) {
                if (hoverDirty) region = union(region, hoverRegion());
                if (caretDirty) region = union(region, fieldRegion());
                if ((hoverDirty || caretDirty) && region == null) full = true; // nichts gefunden: sicherheitshalber alles
            }
            if (!full && rippling || !full && hadRipples) region = union(region, rippleRegion());
            boolean drawBase = full || hoverDirty || caretDirty;
            if (full) {
                long t0 = System.nanoTime();
                redraw(true, null);
                lastFullRender = now;
                float ms = (System.nanoTime() - t0) / 1e6f;
                drawCostMs = drawCostMs * 0.8f + ms * 0.2f;
                lastHoverRegion = null;
                lastRippleRegion = null;
            } else if (region != null) {
                redraw(drawBase, region);
            } else if (overlayDirty) {
                redraw(false, null);
            }
            lastRender = now;
            dirty = false;
            overlayDirty = false;
            hoverDirty = false;
            caretDirty = false;
        }

        float fade = Theme.reducedMotion || crossfaded ? 1f : Math.min(1f, (now - openedAt) / (float) FADE_MS);
        fade *= overlayAlpha();
        lastShownAlpha = fade;
        int color = (Math.round(fade * 255) << 24) | 0xffffff;
        g.blit(RenderPipelines.GUI_TEXTURED, textureId, 0, 0, 0f, 0f, width, height, texW, texH, texW, texH, color);
        if (fade > 0.6f && (xfade == null || now - xfadeStart > Transition.ms() * 0.6)) renderItems(g);
    }

    // ---------- Item-Icons (von Minecraft gezeichnet, über der Oberfläche)

    private static final java.util.Map<String, net.minecraft.world.item.ItemStack> STACKS = new java.util.HashMap<>();

    /** Eigenen Stack unter einem Schlüssel hinterlegen (z. B. Advancement-Icons mit Komponenten vom Server). */
    public static void registerStack(String key, net.minecraft.world.item.ItemStack stack) {
        if (net.minecraft.client.Minecraft.getInstance().level != null && stack != null) STACKS.put(key, stack);
    }

    /**
     * Hat ein Begleit-Mod (Meepedia) die Item-Daten fürs Hauptmenü gebunden? Dann gehen dort echte Item-Icons statt
     * flacher Texturen. Wird beim Betreten einer Welt zurückgesetzt.
     */
    /** Gerade wird ein vergrößertes Item gezeichnet (siehe ItemOversizeMixin) */
    public static float sharpScale;

    private static volatile Object menuItemsToken;
    private static boolean menuStacks;

    /** Sind die Item-Daten gerade die, die ein Begleit-Mod fürs Hauptmenü gebunden hat? (Nach einer Welt nicht mehr.) */
    public static boolean menuItemsReady() {
        try {
            var h = net.minecraft.world.item.Items.STONE.builtInRegistryHolder();
            return menuItemsToken != null && h.areComponentsBound() && h.components() == menuItemsToken;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Nach dem Binden aufrufen: ab jetzt dürfen im Hauptmenü echte Item-Stacks gebaut werden. */
    public static void markMenuItemsBound() {
        try {
            menuItemsToken = net.minecraft.world.item.Items.STONE.builtInRegistryHolder().components();
        } catch (Throwable t) {
            menuItemsToken = null;
        }
        STACKS.clear();
    }

    public static net.minecraft.world.item.ItemStack stackFor(String id) {
        // Ohne Welt sind die Item-Daten nicht (mehr) gebunden – auch keine Stacks aus einer früheren Welt benutzen,
        // sonst stürzt das Zeichnen ab (z. B. :diamond_sword im Hauptmenü, nachdem man in einer Welt war)
        boolean world = net.minecraft.client.Minecraft.getInstance().level != null;
        if (world == menuStacks) { // Wechsel Welt ↔ Hauptmenü: alte Stacks nie weiterbenutzen
            STACKS.clear();
            menuStacks = !world;
        }
        if (!world && !menuItemsReady()) {
            STACKS.clear();
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
        net.minecraft.world.item.ItemStack cached = STACKS.get(id);
        if (cached != null) return cached;
        try {
            // „minecraft:potion#minecraft:strength“: Flasche mit Trank (eigene Farbe)
            int hash = id.indexOf('#');
            String itemId = hash < 0 ? id : id.substring(0, hash);
            var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.Identifier.parse(itemId));
            net.minecraft.world.item.ItemStack st = item.map(net.minecraft.world.item.ItemStack::new).orElse(net.minecraft.world.item.ItemStack.EMPTY);
            if (hash >= 0 && !st.isEmpty()) {
                var potion = net.minecraft.core.registries.BuiltInRegistries.POTION.get(net.minecraft.resources.Identifier.parse(id.substring(hash + 1)));
                if (potion.isPresent()) st.set(net.minecraft.core.component.DataComponents.POTION_CONTENTS, new net.minecraft.world.item.alchemy.PotionContents(potion.get()));
            }
            STACKS.put(id, st);
            return st;
        } catch (Exception e) {
            // „Components not bound yet“ (Hauptmenü): nicht merken, später erneut versuchen
            return net.minecraft.world.item.ItemStack.EMPTY;
        }
    }

    private static final java.util.Map<String, java.util.Optional<Identifier>> FLAT = new java.util.HashMap<>();

    /** Flache Textur eines Items/Blocks (für das Hauptmenü, wo Item-Modelle noch nicht gehen). */
    private static Identifier flatTexture(String id) {
        int hash = id.indexOf('#');
        if (hash >= 0) id = id.substring(0, hash);
        return FLAT.computeIfAbsent(id, k -> {
            try {
                Identifier i = Identifier.parse(k);
                var rm = net.minecraft.client.Minecraft.getInstance().getResourceManager();
                for (String p : new String[]{"textures/item/" + i.getPath() + ".png", "textures/block/" + i.getPath() + ".png", "textures/block/" + i.getPath() + "_side.png",
                        "textures/block/" + i.getPath() + "_top.png", "textures/block/" + i.getPath() + "_front.png"}) {
                    Identifier t = Identifier.fromNamespaceAndPath(i.getNamespace(), p);
                    if (rm.getResource(t).isPresent()) return java.util.Optional.of(t);
                }
            } catch (Exception ignored) {
            }
            return java.util.Optional.empty();
        }).orElse(null);
    }

    private void renderItems(GuiGraphicsExtractor g) {
        if (frame.items.isEmpty()) return;
        double s = width / frame.vw;
        for (Frame.ItemIcon it : frame.items) {
            if (!frame.itemVisible(it)) continue;
            net.minecraft.world.item.ItemStack st = stackFor(it.id());
            Identifier flat = st.isEmpty() ? flatTexture(it.id()) : null; // Hauptmenü: Items noch nicht ladbar → Textur zeigen
            if (st.isEmpty() && flat == null) continue;
            java.awt.geom.Rectangle2D r = new java.awt.geom.Rectangle2D.Double(it.x(), it.y(), it.size(), it.size());
            boolean scissor = false;
            if (it.clip() != null && !it.clip().intersects(r)) continue;
            float kk = (float) (it.size() * s / 16.0);
            // jedes nicht genau 16 GUI-Einheiten große Icon selbst rendern lassen: vergrößert UND verkleinert. Sonst skaliert
            // das Spiel sein vorgerendertes 16er-Bild – unscharf, und am Rand blutet manchmal das Nachbar-Icon als Linie hinein
            boolean big = flat == null && Math.abs(kk - 1f) > 0.03f;
            if (big || it.clip() != null && !it.clip().contains(r)) {
                // vergrößerte Items immer auf ihr eigenes Feld begrenzen: das Spiel rendert sie in ein eigenes Bild, dessen
                // Rand sonst manchmal eine feine farbige Linie (Reste eines anderen Items) zeigt
                java.awt.geom.Rectangle2D c = big ? r : it.clip();
                if (big && it.clip() != null) c = r.createIntersection(it.clip());
                g.enableScissor((int) Math.floor(c.getX() * s), (int) Math.floor(c.getY() * s), (int) Math.ceil(c.getMaxX() * s), (int) Math.ceil(c.getMaxY() * s));
                scissor = true;
            }
            g.pose().pushMatrix();
            float k = (float) (it.size() * s / 16.0);
            // vergrößerte echte Items: nicht hochskalieren, sondern in Icongröße rendern lassen (gerade Breite, damit es mittig sitzt)
            int sharpW = big ? Math.max(8, Math.round(16 * k / 2f) * 2) : 0;
            // auf ganze Bildschirm-Pixel runden (nicht auf GUI-Einheiten): so bleibt das Icon beim langsamen Scrollen
            // fest an seiner Karte, die ebenfalls pixelgenau gezeichnet wird
            double gs = Math.max(1, minecraft.getWindow().getGuiScale());
            if (sharpW > 0) g.pose().translate((float) (Math.round((it.x() + it.size() / 2) * s * gs) / gs) - 8f, (float) (Math.round((it.y() + it.size() / 2) * s * gs) / gs) - 8f);
            else if (flat == null) g.pose().translate((float) (Math.round(it.x() * s * gs) / gs), (float) (Math.round(it.y() * s * gs) / gs));
            else {
                g.pose().translate((float) (it.x() * s), (float) (it.y() * s));
                g.pose().scale(k, k);
            }
            try {
                if (flat != null) g.blit(RenderPipelines.GUI_TEXTURED, flat, 0, 0, 0f, 0f, 16, 16, 16, 16, 16, 16, 0xffffffff);
                else {
                    // vergrößert: als „übergroß“ rendern lassen, sonst wird das vorgerenderte 16-px-Bild unscharf hochskaliert
                    sharpScale = sharpW / 16f;
                    try {
                        g.item(st, 0, 0);
                    } finally {
                        sharpScale = 0;
                    }
                }
            } catch (Throwable t) {
                STACKS.remove(it.id()); // dieses Item nicht nochmal versuchen, der Rest der Oberfläche bleibt
            }
            g.pose().popMatrix();
            if (scissor) g.disableScissor();
            if (it.count() != null && !it.count().isEmpty() && (it.clip() == null || it.clip().contains(r))) {
                // Anzahl wie im Inventar: weiß mit Schatten, unten rechts, über dem Item
                net.minecraft.client.gui.Font font = minecraft.font;
                float f = (float) Math.max(1, it.size() * s / 16.0 * 0.62);
                g.pose().pushMatrix();
                g.pose().translate((float) ((it.x() + it.size()) * s) + f, (float) ((it.y() + it.size()) * s) + f);
                g.pose().scale(f, f);
                g.text(font, it.count(), -font.width(it.count()), -8, 0xffffffff, true);
                g.pose().popMatrix();
            }
        }
    }

    // ---------- Suchverlauf (für alle Suchleisten)

    private boolean isSearch(de.lordmeep.meep.ui.TextField tf) {
        return tf != null && searchKey(tf) != null;
    }

    private String searchKey(de.lordmeep.meep.ui.TextField tf) {
        for (var e : fields.entrySet()) if (e.getValue() == tf && e.getKey().toLowerCase().contains("search")) return getClass().getSimpleName() + ":" + e.getKey();
        return null;
    }

    private String searchFieldId(de.lordmeep.meep.ui.TextField tf) {
        for (var e : fields.entrySet()) if (e.getValue() == tf) return e.getKey();
        return null;
    }

    private java.util.List<String> shownHistory = java.util.List.of();

    private void drawSearchHistory(Ui u) {
        shownHistory = java.util.List.of();
        de.lordmeep.meep.ui.TextField tf = focusedField;
        if (tf == null || !tf.text.isEmpty() || !isSearch(tf)) return;
        java.util.List<String> h = de.lordmeep.meep.data.SearchHistory.get(searchKey(tf));
        if (h.isEmpty()) return;
        String fid = searchFieldId(tf);
        Frame.Hit at = null;
        for (Frame.Hit hit : frame.hits) if (hit.id().equals(fid)) at = hit;
        if (at == null) return;
        shownHistory = new java.util.ArrayList<>(h.subList(0, Math.min(6, h.size())));
        java.awt.geom.Rectangle2D r = at.rect();
        double w = Math.max(240, r.getWidth()), x = Math.min(r.getX(), frame.vw - w - 8), y = r.getMaxY() + 6;
        double rowH = 32, hh = 30 + shownHistory.size() * rowH + 6;
        Theme.Accent a = Theme.accent();
        u.shadow(x, y + 6, w, hh, 14, 0.5f, 0x000000);
        u.rr(x, y, w, hh, 14, Ui.c(0x151b24, 0.98f));
        u.strokeRr(x, y, w, hh, 14, Ui.c(0xffffff, 0.12f));
        frame.occlude(x, y, w, hh);
        u.hit("passive:sh:panel", x, y, w, hh, 14);
        u.text("RECENT", x + 16, y + 11, de.lordmeep.meep.ui.Fonts.inter(de.lordmeep.meep.ui.Fonts.BOLD, 10.5f), Ui.c(Theme.DIM));
        double ry = y + 28;
        java.awt.Font f = de.lordmeep.meep.ui.Fonts.inter(de.lordmeep.meep.ui.Fonts.MEDIUM, 13);
        for (int i = 0; i < shownHistory.size(); i++) {
            String id = "sh:" + i, did = "sh:del:" + i;
            float p = Math.max(u.hp(id), u.hp(did));
            if (p > 0) u.rr(x + 6, ry, w - 12, rowH - 2, 9, Ui.c(0xffffff, 0.06f * p));
            u.drawIcon("refresh", x + 16, ry + 8, 14, Ui.c(Theme.MUTED), 2f);
            u.textMid(u.fit(shownHistory.get(i), f, w - 90), x + 40, ry + rowH / 2 - 1, f, Ui.c(Theme.SOFT));
            u.hit(id, x + 6, ry, w - 12, rowH - 2, 9);
            if (p > 0.05f) {
                float dp = u.hp(did);
                u.drawIcon("close", x + w - 30, ry + 10, 11, Ui.c(dp > 0 ? 0xfca5a5 : Theme.MUTED, Math.max(p, dp)), 2.2f);
                u.hit(did, x + w - 38, ry + 3, 26, 24, 7);
            }
            ry += rowH;
        }
    }

    /** Klick in den Suchverlauf; true = verbraucht. */
    private boolean searchHistoryClick(String id) {
        if (!id.startsWith("sh:") || focusedField == null) return false;
        de.lordmeep.meep.ui.TextField tf = focusedField;
        String key = searchKey(tf);
        if (id.startsWith("sh:del:")) {
            int i = Integer.parseInt(id.substring(7));
            if (i < shownHistory.size()) de.lordmeep.meep.data.SearchHistory.remove(key, shownHistory.get(i));
        } else {
            int i = Integer.parseInt(id.substring(3));
            if (i < shownHistory.size()) {
                tf.setText(shownHistory.get(i));
                tf.caret = tf.anchor = tf.text.length();
                onFieldChanged(tf);
            }
        }
        dirty = true;
        return true;
    }

    private static java.awt.Rectangle union(java.awt.Rectangle a, java.awt.Rectangle b) {
        if (a == null) return b;
        if (b == null) return a;
        return a.union(b);
    }

    /** Virtuelles Rechteck → Pixel (mit Rand für Schatten, Leuchten, Kantenglättung), aufs Bild begrenzt. */
    private java.awt.Rectangle toPixels(java.awt.geom.Rectangle2D r, double margin) {
        int x0 = (int) Math.floor((r.getMinX() - margin) * pxPerUnit), y0 = (int) Math.floor((r.getMinY() - margin) * pxPerUnit);
        int x1 = (int) Math.ceil((r.getMaxX() + margin) * pxPerUnit), y1 = (int) Math.ceil((r.getMaxY() + margin) * pxPerUnit);
        x0 = Math.max(0, x0);
        y0 = Math.max(0, y0);
        x1 = Math.min(texW, x1);
        y1 = Math.min(texH, y1);
        return x1 > x0 && y1 > y0 ? new java.awt.Rectangle(x0, y0, x1 - x0, y1 - y0) : null;
    }

    /** Alles, was gerade einen Hover-Übergang hat (plus der Bereich vom letzten Mal, damit es sauber ausklingt). */
    private java.awt.Rectangle hoverRegion() {
        java.awt.Rectangle r = null;
        for (String id : frame.hoverProg.keySet()) {
            for (Frame.Hit h : frame.hits) if (h.id().equals(id)) r = union(r, toPixels(h.rect(), 22)); // Rand: Schatten reichen bis ~19 Einheiten
            java.awt.geom.Rectangle2D ext = frame.hoverExtents.get(id);
            if (ext != null) r = union(r, toPixels(ext, 12));
        }
        // auch das Element, das die Maus gerade verlassen hat (Wert schon bei 0 und aus der Liste)
        java.awt.Rectangle now = r;
        r = union(r, lastHoverRegion);
        lastHoverRegion = now;
        if (r != null && (long) r.width * r.height > (long) texW * texH * 6 / 10) return null; // fast alles: lieber komplett
        return r;
    }

    private java.awt.Rectangle fieldRegion() {
        if (focusedField == null) return null;
        String id = searchFieldId(focusedField);
        java.awt.Rectangle r = null;
        for (Frame.Hit h : frame.hits) if (h.id().equals(id)) r = union(r, toPixels(h.rect(), 4));
        return r;
    }

    private java.awt.Rectangle rippleRegion() {
        java.awt.Rectangle r = null;
        for (Frame.Ripple rp : frame.ripples) {
            java.awt.geom.Rectangle2D b = null;
            if (rp.clip() != null) {
                for (int i = frame.hits.size() - 1; i >= 0 && b == null; i--)
                    if (frame.hits.get(i).id().equals(rp.clip().id())) b = frame.hits.get(i).rect();
                if (b == null) b = rp.clip().rect();
            } else b = new java.awt.geom.Rectangle2D.Double(rp.x() - 56, rp.y() - 56, 112, 112);
            r = union(r, toPixels(b, 4));
        }
        java.awt.Rectangle now = r;
        r = union(r, lastRippleRegion);
        lastRippleRegion = now;
        return r;
    }

    private void redraw(boolean full) {
        redraw(full, null);
    }

    /**
     * Neu zeichnen und hochladen. {@code region} (Pixel) = nur dieser Ausschnitt: Java2D zeichnet nur darin,
     * und nur er wandert auf die Grafikkarte – bei Hover und Klickwellen ein Bruchteil der Arbeit.
     */
    private void redraw(boolean full, java.awt.Rectangle region) {
        if (image == null || image.getWidth() != texW || image.getHeight() != texH) {
            image = new BufferedImage(texW, texH, BufferedImage.TYPE_INT_ARGB);
            base = new BufferedImage(texW, texH, BufferedImage.TYPE_INT_ARGB);
            full = true;
        }
        if (image.getWidth() != texW) region = null;
        if (full) {
            Graphics2D g2 = base.createGraphics();
            if (region != null) g2.setClip(region);
            g2.setComposite(AlphaComposite.Clear);
            if (region != null) g2.fillRect(region.x, region.y, region.width, region.height);
            else g2.fillRect(0, 0, texW, texH);
            g2.setComposite(AlphaComposite.SrcOver);
            g2.scale(pxPerUnit, pxPerUnit);
            frame.hits.clear();
            frame.hoverExtents.clear();
            frame.cards.clear();
            frame.cardHitsEnd.clear();
            frame.bars.clear();
            frame.resetItems();
            if (shellSidebar()) {
                de.lordmeep.meep.ui.ShellView.P = shellP;
                de.lordmeep.meep.ui.ShellView.WIDTH = lastShellW = sideMorph(de.lordmeep.meep.ui.ShellView.width(shellP));
            }
            try {
                Ui ui = new Ui(g2, frame);
                draw(ui);
                drawSearchHistory(ui);
            } catch (Throwable t) {
                System.err.println("[Meep] Fehler beim Zeichnen: " + t);
                t.printStackTrace();
            } finally {
                de.lordmeep.meep.ui.ShellView.WIDTH = de.lordmeep.meep.ui.ShellView.FULL;
            }
            g2.dispose();
        }
        int[] src = ((DataBufferInt) base.getRaster().getDataBuffer()).getData();
        int[] dst = src; // ohne Klickwellen direkt aus der Grundebene hochladen
        if (!frame.ripples.isEmpty()) {
            dst = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
            if (region == null || xfade != null) System.arraycopy(src, 0, dst, 0, src.length); // beim Überblenden wird alles gemischt
            else for (int y = region.y; y < region.y + region.height; y++) System.arraycopy(src, y * texW + region.x, dst, y * texW + region.x, region.width);
            Graphics2D g3 = image.createGraphics();
            if (region != null) g3.setClip(region);
            g3.scale(pxPerUnit, pxPerUnit);
            new Ui(g3, frame).drawRipples();
            g3.dispose();
        }
        if (xfade != null) {
            // Übergang: letztes Bild des vorherigen Screens pixelgenau überblenden
            long now = System.currentTimeMillis();
            if (xfadeStart == 0) xfadeStart = now;
            float t = Transition.easeOut((now - xfadeStart) / (float) Transition.ms());
            if (t >= 1f || xfade.pixels().length != dst.length) {
                // fertig: nur der Bereich, der sich unterschieden hat, bekommt sein endgültiges Bild
                if (xfade.pixels().length == dst.length && xfadeBox != null && !full) region = union(region, xfadeBox);
                else if (region != null) region = null;
                xfade = null;
                xfadeBox = null;
                xfadeUploaded = false;
            } else {
                if (blendBuf == null || blendBuf.length != dst.length) blendBuf = new int[dst.length];
                int[] box = Transition.blend(xfade.pixels(), xfade.alpha(), dst, t, blendBuf, texW);
                java.awt.Rectangle b = box == null ? null : new java.awt.Rectangle(box[0], box[1], box[2] - box[0] + 1, box[3] - box[1] + 1);
                xfadeBox = union(xfadeBox, b);
                dst = blendBuf;
                // Erstes Bild und nach einem kompletten Neuzeichnen alles hochladen, sonst nur den Bereich, der sich mischt
                if (full || !xfadeUploaded) region = null;
                else if (xfadeBox != null) region = union(region, xfadeBox);
                xfadeUploaded = true;
                if (region == null) full = true;
            }
        }
        lastUploaded = region != null ? src : dst; // Teil-Upload: die Grundebene ist überall aktuell
        if (region != null && texture != null && texture.getPixels() != null && texture.getPixels().getWidth() == texW && texture.getPixels().getHeight() == texH
                && Pixels.uploadRegion(texture, dst, texW, region)) return;

        if (texture == null || texture.getPixels() == null
                || texture.getPixels().getWidth() != texW || texture.getPixels().getHeight() != texH) {
            if (texture != null) minecraft.getTextureManager().release(textureId);
            texture = new DynamicTexture(textureId::toString, texW, texH, false);
            minecraft.getTextureManager().register(textureId, texture);
        }
        NativeImage pixels = texture.getPixels();
        Pixels.upload(pixels, dst, texW, texH);
        texture.upload();
    }

    // ---------- Eingabe ----------

    /** Flächen, die nur Klicks abfangen (Hintergrund, Dialog-Fläche) – kein Flächen-Flash. */
    /** Klick-Geräusch für dieses Element? Screens können es abschalten (z. B. Knöpfe, die selbst einen Sound abspielen). */
    protected boolean clickSound(Frame.Hit hit) {
        return true;
    }

    protected static boolean passive(Frame.Hit hit) {
        if (hit == null) return true;
        String id = hit.id();
        return id.startsWith("scrollbar:") || id.equals("menu:close") || id.equals("kf:close") || id.endsWith(":backdrop") || id.endsWith(":panel") || id.startsWith("passive:");
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        // Timer-Karten liegen über allem
        if (ShotToast.click(this, event) || TimerOverlay.click(this, event) || MeepConsoleScreen.dockClick(this, event)) return true;
        double vx = event.x() * (frame.vw / width), vy = event.y() * (frame.vh / height);
        Frame.Hit hit = frame.hitAt(vx, vy);
        if (hit != null && hit.id().startsWith("sh:") && searchHistoryClick(hit.id())) {
            UiSounds.click();
            return true;
        }
        if (hit != null && hit.id().equals("passive:sh:panel")) return true;
        if (hit != null && hit.id().startsWith("scrollbar:") && frame.bars.containsKey(hit.id())) {
            // Scrollleiste: am Balken greifen oder in die Spur klicken (springt dorthin)
            double[] b = frame.bars.get(hit.id());
            double t = Math.max(0, Math.min(1, b[4] / b[3]));
            if (b[5] == 1) t = 1 - t;
            double barY = b[0] + (b[1] - b[2]) * t;
            frame.barDrag = hit.id();
            frame.barGrab = vy >= barY && vy <= barY + b[2] ? vy - barY : b[2] / 2;
            scrollPending = 0;
            dragBar(vy);
            if (focusedField != null) focus(null);
            dirty = true;
            return true;
        }
        if (Theme.ripples) {
            frame.ripples.add(new Frame.Ripple(vx, vy, System.currentTimeMillis(), passive(hit) ? null : hit));
            overlayDirty = true;
        }
        de.lordmeep.meep.ui.TextField tf = hit == null ? null : fields.get(hit.id());
        if (hit != null && tf == null && !passive(hit) && clickSound(hit)) UiSounds.click();
        if (tf != null) {
            focus(tf);
            if (doubleClick) {
                tf.clickAt(Ui.measurer(), vx, vy, false);
                tf.selectWord();
            } else {
                tf.clickAt(Ui.measurer(), vx, vy, event.hasShiftDown());
                draggingField = true;
            }
        } else if (focusedField != null) {
            focus(null);
        }
        onClick(tf != null ? null : hit, vx, vy, doubleClick);
        dirty = true;
        return true;
    }

    @Override
    public void removed() {
        if (focusedField != null) focus(null);
        // gerade erst geöffnet oder noch mitten im Überblenden: direkt wechseln statt Überblendungen zu stapeln
        boolean rapid = xfade != null || System.currentTimeMillis() - shownAt < Transition.ms() + 120;
        Transition.leave(lastUploaded, texW, texH, lastShownAlpha, sidebarWidth(), rapid);
        xfade = null;
        blendBuf = null;
        if (texture != null) {
            minecraft.getTextureManager().release(textureId);
            texture = null;
        }
        super.removed();
    }
}
