package de.lordmeep.meep.data;

import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/**
 * Skizzen: Vektor-Striche auf einer 1600×900-Fläche, gespeichert als config/meep/notes/.sketches/&lt;id&gt;.json
 * (plus &lt;id&gt;.png als Vorschau für andere Programme).
 */
public final class Sketches {

    public static final int W = 1600, H = 900;
    public static final String[] TOOLS = {"pen", "marker", "line", "arrow", "rect", "ellipse", "text", "eraser"};
    public static final int[] COLORS = {0xf0f3f6, 0xf87171, 0xfbbf24, 0x4ade80, 0x38bdf8, 0xa78bfa, 0xf472b6, 0x8b949e, 0x0d1117};
    public static final float[] WIDTHS = {3f, 6f, 12f};

    public static final class Stroke {
        public String tool = "pen";
        public int color = 0xf0f3f6;
        public float width = 6f;
        public double[] pts = new double[0]; // x0,y0,x1,y1,…
        public String text;

        public Stroke copy() {
            Stroke s = new Stroke();
            s.tool = tool;
            s.color = color;
            s.width = width;
            s.pts = pts.clone();
            s.text = text;
            return s;
        }
    }

    public static final class Sketch {
        public String id, name = "Sketch", bg = "grid";
        public long created, modified;
        public List<Stroke> strokes = new ArrayList<>();
        /** steigt bei jeder Änderung (für Bild-Caches) */
        public int version;
    }

    private static final List<Sketch> ALL = new ArrayList<>();
    private static boolean loaded;

    private Sketches() {
    }

    public static Path dir() {
        return Notebook.root().resolve(".sketches");
    }

    public static synchronized List<Sketch> all() {
        if (!loaded) load();
        return ALL;
    }

    public static synchronized void load() {
        loaded = true;
        ALL.clear();
        Path d = dir();
        if (!Files.isDirectory(d)) return;
        try (Stream<Path> s = Files.list(d)) {
            for (Path p : s.filter(p -> p.toString().endsWith(".json")).toList()) {
                Sketch k = read(p);
                if (k != null) ALL.add(k);
            }
        } catch (Exception e) {
            System.err.println("[Meep] Skizzen konnten nicht gelesen werden: " + e);
        }
        ALL.sort(Comparator.comparingLong((Sketch k) -> -k.modified));
    }

    private static Sketch read(Path p) {
        try {
            if (!(Json.parse(Files.readString(p, StandardCharsets.UTF_8)) instanceof Map<?, ?> m)) return null;
            Sketch k = new Sketch();
            String fn = p.getFileName().toString();
            k.id = fn.substring(0, fn.length() - 5);
            if (m.get("name") instanceof String n) k.name = n;
            if (m.get("bg") instanceof String b) k.bg = b;
            k.created = m.get("created") instanceof Number n ? n.longValue() : Files.getLastModifiedTime(p).toMillis();
            k.modified = m.get("modified") instanceof Number n ? n.longValue() : k.created;
            if (m.get("strokes") instanceof List<?> l) {
                for (Object o : l) {
                    if (!(o instanceof Map<?, ?> sm)) continue;
                    Stroke s = new Stroke();
                    if (sm.get("t") instanceof String t) s.tool = t;
                    if (sm.get("c") instanceof Number c) s.color = c.intValue();
                    if (sm.get("w") instanceof Number w) s.width = w.floatValue();
                    if (sm.get("text") instanceof String t) s.text = t;
                    if (sm.get("p") instanceof List<?> pl) {
                        s.pts = new double[pl.size()];
                        for (int i = 0; i < pl.size(); i++) s.pts[i] = pl.get(i) instanceof Number n ? n.doubleValue() : 0;
                    }
                    k.strokes.add(s);
                }
            }
            return k;
        } catch (Exception e) {
            System.err.println("[Meep] Skizze defekt: " + p + " – " + e);
            return null;
        }
    }

    public static Sketch byId(String id) {
        if (id == null) return null;
        for (Sketch k : all()) if (k.id.equals(id)) return k;
        return null;
    }

    public static Sketch create(String name) {
        Sketch k = new Sketch();
        k.id = Long.toString(System.currentTimeMillis(), 36);
        k.name = name;
        k.created = k.modified = System.currentTimeMillis();
        all().add(0, k);
        save(k);
        return k;
    }

    public static void save(Sketch k) {
        k.modified = System.currentTimeMillis();
        k.version++;
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("name", k.name);
        m.put("bg", k.bg);
        m.put("created", k.created);
        m.put("modified", k.modified);
        List<Object> l = new ArrayList<>();
        for (Stroke s : k.strokes) {
            Map<String, Object> sm = new LinkedHashMap<>();
            sm.put("t", s.tool);
            sm.put("c", s.color);
            sm.put("w", s.width);
            if (s.text != null) sm.put("text", s.text);
            List<Object> pl = new ArrayList<>();
            for (double v : s.pts) pl.add(Math.round(v * 10) / 10.0);
            sm.put("p", pl);
            l.add(sm);
        }
        m.put("strokes", l);
        try {
            Files.createDirectories(dir());
            Files.writeString(dir().resolve(k.id + ".json"), Json.write(m), StandardCharsets.UTF_8);
            BufferedImage img = render(k, 800, 450, true);
            javax.imageio.ImageIO.write(img, "png", dir().resolve(k.id + ".png").toFile());
        } catch (Exception e) {
            System.err.println("[Meep] Skizze konnte nicht gespeichert werden: " + e);
        }
        THUMBS.remove(k.id);
    }

    /** In den Papierkorb (notes/.trash/sketches). */
    public static void trash(Sketch k) {
        try {
            Path t = Notebook.root().resolve(".trash").resolve("sketches");
            Files.createDirectories(t);
            for (String ext : new String[]{".json", ".png"}) {
                Path p = dir().resolve(k.id + ext);
                if (Files.exists(p)) Files.move(p, t.resolve(k.id + ext), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (Exception ignored) {
        }
        all().remove(k);
    }

    // ------------------------------------------------------------------ Zeichnen

    private static final Map<String, BufferedImage> THUMBS = new LinkedHashMap<>();

    /** Vorschaubild 320×180 (zwischengespeichert). */
    public static BufferedImage thumb(Sketch k) {
        String key = k.id;
        BufferedImage img = THUMBS.get(key);
        if (img == null) {
            img = render(k, 480, 270, true);
            THUMBS.put(key, img);
        }
        return img;
    }

    public static BufferedImage render(Sketch k, int w, int h, boolean withBackground) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        if (withBackground) background(g, k.bg, w, h, w / (double) W);
        g.scale(w / (double) W, h / (double) H);
        for (Stroke s : k.strokes) paint(g, s);
        g.dispose();
        return img;
    }

    /** Untergrund (in Pixeln des Ziels). */
    public static void background(Graphics2D g, String bg, double w, double h, double scale) {
        g.setColor(new Color(0x10151d));
        g.fill(new Rectangle2D.Double(0, 0, w, h));
        double step = 50 * scale;
        if (bg.equals("grid")) {
            g.setColor(new Color(255, 255, 255, 16));
            g.setStroke(new BasicStroke((float) Math.max(1, scale)));
            for (double x = step; x < w; x += step) g.draw(new Line2D.Double(x, 0, x, h));
            for (double y = step; y < h; y += step) g.draw(new Line2D.Double(0, y, w, y));
        } else if (bg.equals("dots")) {
            g.setColor(new Color(255, 255, 255, 40));
            double r = Math.max(1.2, 2.2 * scale);
            for (double x = step; x < w; x += step)
                for (double y = step; y < h; y += step) g.fill(new Ellipse2D.Double(x - r / 2, y - r / 2, r, r));
        }
    }

    /** Einen Strich zeichnen (Koordinaten der 1600×900-Fläche). */
    public static void paint(Graphics2D g, Stroke s) {
        if (s.tool.equals("eraser") || s.pts.length < 2) return;
        Color col = new Color(s.color);
        boolean marker = s.tool.equals("marker");
        java.awt.Composite oc = g.getComposite();
        if (marker) g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.38f));
        g.setColor(col);
        float w = marker ? s.width * 2.6f : s.width;
        g.setStroke(new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        double x0 = s.pts[0], y0 = s.pts[1], x1 = s.pts[s.pts.length - 2], y1 = s.pts[s.pts.length - 1];
        switch (s.tool) {
            case "line" -> g.draw(new Line2D.Double(x0, y0, x1, y1));
            case "arrow" -> {
                g.draw(new Line2D.Double(x0, y0, x1, y1));
                double ang = Math.atan2(y1 - y0, x1 - x0), len = Math.max(14, w * 3.2);
                Path2D head = new Path2D.Double();
                head.moveTo(x1 - len * Math.cos(ang - 0.45), y1 - len * Math.sin(ang - 0.45));
                head.lineTo(x1, y1);
                head.lineTo(x1 - len * Math.cos(ang + 0.45), y1 - len * Math.sin(ang + 0.45));
                g.draw(head);
            }
            case "rect" -> g.draw(new Rectangle2D.Double(Math.min(x0, x1), Math.min(y0, y1), Math.abs(x1 - x0), Math.abs(y1 - y0)));
            case "ellipse" -> g.draw(new Ellipse2D.Double(Math.min(x0, x1), Math.min(y0, y1), Math.abs(x1 - x0), Math.abs(y1 - y0)));
            case "text" -> {
                if (s.text == null || s.text.isEmpty()) break;
                Font f = de.lordmeep.meep.ui.Fonts.inter(de.lordmeep.meep.ui.Fonts.SEMIBOLD, 14 + s.width * 3);
                g.setFont(f);
                double ty = y0 + f.getSize2D();
                for (String line : s.text.split("\n")) {
                    g.drawString(line, (float) x0, (float) ty);
                    ty += f.getSize2D() * 1.25;
                }
            }
            default -> { // Stift / Marker: geglättete Linie
                Path2D p = new Path2D.Double();
                p.moveTo(x0, y0);
                if (s.pts.length == 2) p.lineTo(x0 + 0.01, y0);
                for (int i = 2; i + 3 < s.pts.length; i += 2) {
                    double mx = (s.pts[i] + s.pts[i + 2]) / 2, my = (s.pts[i + 1] + s.pts[i + 3]) / 2;
                    p.quadTo(s.pts[i], s.pts[i + 1], mx, my);
                }
                if (s.pts.length >= 4) p.lineTo(x1, y1);
                g.draw(p);
            }
        }
        g.setComposite(oc);
    }

    /** Trifft ein Radierer-Punkt diesen Strich? */
    public static boolean hits(Stroke s, double x, double y, double r) {
        double pad = r + s.width / 2;
        if (s.tool.equals("text")) {
            double fs = 14 + s.width * 3;
            int lines = s.text == null ? 1 : s.text.split("\n").length;
            double w = (s.text == null ? 10 : s.text.length()) * fs * 0.55;
            return x >= s.pts[0] - pad && x <= s.pts[0] + w + pad && y >= s.pts[1] - pad && y <= s.pts[1] + lines * fs * 1.25 + pad;
        }
        if (s.tool.equals("rect") || s.tool.equals("ellipse") || s.tool.equals("line") || s.tool.equals("arrow")) {
            double x0 = s.pts[0], y0 = s.pts[1], x1 = s.pts[s.pts.length - 2], y1 = s.pts[s.pts.length - 1];
            if (s.tool.equals("line") || s.tool.equals("arrow")) return Line2D.ptSegDist(x0, y0, x1, y1, x, y) <= pad;
            double lx = Math.min(x0, x1), rx = Math.max(x0, x1), ty = Math.min(y0, y1), by = Math.max(y0, y1);
            if (s.tool.equals("rect")) {
                return (Line2D.ptSegDist(lx, ty, rx, ty, x, y) <= pad || Line2D.ptSegDist(lx, by, rx, by, x, y) <= pad
                        || Line2D.ptSegDist(lx, ty, lx, by, x, y) <= pad || Line2D.ptSegDist(rx, ty, rx, by, x, y) <= pad);
            }
            double cx = (lx + rx) / 2, cy = (ty + by) / 2, ax = Math.max(1, (rx - lx) / 2), ay = Math.max(1, (by - ty) / 2);
            double d = Math.hypot((x - cx) / ax, (y - cy) / ay);
            return Math.abs(d - 1) * Math.min(ax, ay) <= pad;
        }
        for (int i = 0; i + 3 < s.pts.length; i += 2) if (Line2D.ptSegDist(s.pts[i], s.pts[i + 1], s.pts[i + 2], s.pts[i + 3], x, y) <= pad * (s.tool.equals("marker") ? 2.6 : 1)) return true;
        return s.pts.length >= 2 && Math.hypot(s.pts[0] - x, s.pts[1] - y) <= pad;
    }
}
