package de.lordmeep.meep.screen;

import static de.lordmeep.meep.ui.Theme.*;
import static de.lordmeep.meep.ui.Ui.c;
import static de.lordmeep.meep.ui.Ui.lighten;

import java.awt.AlphaComposite;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import com.mojang.blaze3d.platform.NativeImage;

import de.lordmeep.meep.ui.Fonts;
import de.lordmeep.meep.ui.Frame;
import de.lordmeep.meep.ui.Theme;
import de.lordmeep.meep.ui.Ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * Zeichnet Vanilla-Toasts (Erfolge, Rezepte, Systemmeldungen, Tutorial) im Meep-Stil. Die Logik der Toasts
 * (Anzeigedauer, Stapeln, Hereingleiten, Geräusche) bleibt Vanilla – nur das Aussehen wird ersetzt.
 * Jeder Toast bekommt eine eigene kleine Textur, die nur neu gezeichnet wird, wenn sich sein Inhalt ändert.
 */
public final class ToastPainter {

    /** Inhalt eines Toasts. */
    public static final class Content {
        public String icon;          // Meep-Icon (wenn kein Item)
        public ItemStack item;       // Item-Icon (von Minecraft gezeichnet)
        public String kicker;        // kleine farbige Zeile oben
        public int kickerColor = -1; // -1 = Akzentfarbe
        public String title;
        public List<String> lines = List.of();
        public float progress = -1f; // Fortschrittsbalken (0..1), -1 = keiner
        public boolean warn;         // Warnung (Rand und Icon in Warnfarbe)
    }

    private static final class Entry {
        Identifier id;
        DynamicTexture tex;
        String key;
        long used;
        int w, h;
    }

    private static final Map<Object, Entry> CACHE = new IdentityHashMap<>();
    private static final AtomicInteger IDS = new AtomicInteger();

    private ToastPainter() {
    }

    public static boolean enabled() {
        return de.lordmeep.meep.data.MeepConfig.replaceMenus;
    }

    public static String text(FormattedCharSequence seq) {
        if (seq == null) return "";
        StringBuilder sb = new StringBuilder();
        seq.accept((i, style, cp) -> {
            sb.appendCodePoint(cp);
            return true;
        });
        return sb.toString();
    }

    /** Zeichnet den Toast an (0,0) mit Größe w×h (GUI-Einheiten). */
    public static void paint(GuiGraphicsExtractor g, Object toast, int w, int h, Content ct) {
        Minecraft mc = Minecraft.getInstance();
        cleanup();
        int guiH = Math.max(1, g.guiHeight()), guiW = Math.max(1, g.guiWidth());
        double pxPerGui = Math.max(1, mc.getWindow().getHeight()) / (double) guiH;
        int tw = Math.max(1, (int) Math.round(w * pxPerGui)), th = Math.max(1, (int) Math.round(h * pxPerGui));
        String key = tw + "x" + th + "|" + Theme.accentIndex + "|" + ct.icon + "|" + (ct.item == null ? "" : ct.item.getItem()) + "|" + ct.kicker + "|"
                + ct.title + "|" + String.join("\n", ct.lines) + "|" + Math.round(ct.progress * 200) + "|" + ct.warn;
        Entry e = CACHE.get(toast);
        if (e == null) {
            e = new Entry();
            e.id = Identifier.fromNamespaceAndPath("meepos", "toast_" + IDS.incrementAndGet());
            CACHE.put(toast, e);
        }
        e.used = System.currentTimeMillis();
        if (!key.equals(e.key) || e.tex == null || e.w != tw || e.h != th) {
            e.key = key;
            draw(mc, e, tw, th, w, h, guiH, ct);
        }
        g.blit(RenderPipelines.GUI_TEXTURED, e.id, 0, 0, 0f, 0f, w, h, tw, th, tw, th, 0xffffffff);
        if (ct.item != null && !ct.item.isEmpty()) {
            double v = 720.0 / guiH; // virtuelle Einheiten pro GUI-Einheit
            double tile = tile(h * v);
            int cx = (int) Math.round((PAD + tile / 2) / v), cy = (int) Math.round((h * v / 2) / v);
            try {
                g.item(ct.item, cx - 8, cy - 8);
            } catch (Throwable ignored) {
            }
        }
    }

    private static final double PAD = 10;

    private static double tile(double hv) {
        return Math.min(44, hv - 2 * PAD);
    }

    private static void draw(Minecraft mc, Entry e, int tw, int th, int w, int h, int guiH, Content ct) {
        BufferedImage img = new BufferedImage(tw, th, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = img.createGraphics();
        g2.setComposite(AlphaComposite.SrcOver);
        double v = 720.0 / guiH;
        double W = w * v, H = h * v;
        g2.scale(tw / W, th / H);
        Frame f = new Frame();
        f.vw = W;
        f.vh = H;
        f.now = System.currentTimeMillis();
        Ui u = new Ui(g2, f);
        Theme.Accent a = Theme.accent();
        int edge = ct.warn ? WARN : lighten(a.c1());
        double r = Math.min(16, H / 2 - 1);
        u.rr(0.5, 0.5, W - 1, H - 1, r, c(0x0c1017, 0.94f));
        u.rr(0.5, 0.5, W - 1, H - 1, r, Ui.lg(0, 0, W, 0, Ui.alpha(ct.warn ? WARN : a.c1(), 0.10f), Ui.alpha(ct.warn ? WARN : a.c2(), 0.02f)));
        u.strokeRr(0.5, 0.5, W - 1, H - 1, r, c(ct.warn ? WARN : 0xffffff, ct.warn ? 0.35f : 0.10f));

        // Icon-Kachel links
        double tile = tile(H), ty = (H - tile) / 2;
        if (ct.item != null) {
            u.rr(PAD, ty, tile, tile, 12, c(0xffffff, 0.07f));
        } else {
            if (ct.warn) u.rr(PAD, ty, tile, tile, 12, c(WARN, 0.16f));
            else u.rr(PAD, ty, tile, tile, 12, Ui.lg(PAD, ty, PAD + tile, ty + tile, a.c1(), a.c2()));
            double is = tile * 0.46;
            u.drawIcon(ct.icon == null ? "info" : ct.icon, PAD + (tile - is) / 2, ty + (tile - is) / 2, is, c(ct.warn ? WARN : a.onAccent()), 2f);
        }

        // Text
        double tx = PAD + tile + 12, maxW = W - tx - 12;
        Font kf = Fonts.inter(Fonts.SEMIBOLD, 11.5f), tf = Fonts.inter(Fonts.SEMIBOLD, 14), lf = Fonts.inter(Fonts.REGULAR, 12);
        int n = (ct.kicker != null ? 1 : 0) + (ct.title != null ? 1 : 0) + ct.lines.size();
        double lineH = 17, textH = (ct.kicker != null ? 16 : 0) + (ct.title != null ? 19 : 0) + ct.lines.size() * lineH;
        double y = Math.max(6, (H - textH - (ct.progress >= 0 ? 8 : 0)) / 2);
        if (n == 0) y = H / 2;
        if (ct.kicker != null) {
            u.text(u.fit(ct.kicker, kf, maxW), tx, y, kf, c(ct.kickerColor == -1 ? edge : ct.kickerColor));
            y += 16;
        }
        if (ct.title != null) {
            u.text(u.fit(ct.title, tf, maxW), tx, y, tf, c(TEXT_BRIGHT));
            y += 19;
        }
        for (String l : ct.lines) {
            if (y + 14 > H - 4) break;
            u.text(u.fit(l, lf, maxW), tx, y, lf, c(MUTED));
            y += lineH;
        }
        if (ct.progress >= 0) {
            double bw = maxW, by = H - 12;
            u.rr(tx, by, bw, 4, 2, c(0xffffff, 0.10f));
            u.rr(tx, by, Math.max(4, bw * Math.min(1, ct.progress)), 4, 2, Ui.lg(tx, by, tx + bw, by, a.c1(), a.c2()));
        }
        g2.dispose();

        if (e.tex == null || e.w != tw || e.h != th) {
            if (e.tex != null) mc.getTextureManager().release(e.id);
            e.tex = new DynamicTexture(e.id::toString, tw, th, false);
            mc.getTextureManager().register(e.id, e.tex);
            e.w = tw;
            e.h = th;
        }
        NativeImage px = e.tex.getPixels();
        int[] data = ((DataBufferInt) img.getRaster().getDataBuffer()).getData();
        Pixels.upload(px, data, tw, th);
        e.tex.upload();
    }

    /** Texturen von Toasts freigeben, die nicht mehr gezeichnet werden. */
    private static void cleanup() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<Object, Entry>> it = CACHE.entrySet().iterator();
        while (it.hasNext()) {
            Entry e = it.next().getValue();
            if (now - e.used > 3000) {
                if (e.tex != null) Minecraft.getInstance().getTextureManager().release(e.id);
                it.remove();
            }
        }
    }
}
