package de.lordmeep.meep.ui;

import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.Paint;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Strich-Icons im 24×24-Raster (wie im Mockup). Pfade im SVG-Format (M L H V C S Q Z, absolut und relativ),
 * dazu Kreise ("c:cx,cy,r") und abgerundete Rechtecke ("r:x,y,w,h,rx").
 */
public final class Icons {

    private Icons() {}

    private static final Map<String, String[]> DEFS = new HashMap<>();
    private static final Map<String, List<Shape>> CACHE = new HashMap<>();

    static {
        DEFS.put("person", new String[]{"c:12,8,4", "M4 21c0-4 3.6-7 8-7s8 3 8 7"});
        DEFS.put("people", new String[]{"c:9,8,3.5", "c:17,9,2.5", "M2.5 20c0-3.6 2.9-6 6.5-6s6.5 2.4 6.5 6", "M16 14.2c2.9.2 5.5 2.2 5.5 5.8"});
        DEFS.put("chart", new String[]{"M4 20V10M10 20V4M16 20v-7M22 20H2"});
        DEFS.put("grid", new String[]{"r:3,3,7,7,2", "r:14,3,7,7,2", "r:3,14,7,7,2", "r:14,14,7,7,2"});
        DEFS.put("gear", new String[]{"c:12,12,3", "M12 2v3M12 19v3M2 12h3M19 12h3M4.9 4.9l2.1 2.1M17 17l2.1 2.1M4.9 19.1L7 17M17 7l2.1-2.1"});
        DEFS.put("power", new String[]{"M12 3v9", "M6.3 6.3C3.2 9.4 3.2 14.6 6.3 17.7C9.4 20.8 14.6 20.8 17.7 17.7C20.8 14.6 20.8 9.4 17.7 6.3"});
        DEFS.put("chevron-right", new String[]{"M9 6l6 6-6 6"});
        DEFS.put("chevron-left", new String[]{"M15 6l-6 6 6 6"});
        DEFS.put("chevron-updown", new String[]{"M7 15l5 5 5-5M7 9l5-5 5 5"});
        DEFS.put("trophy", new String[]{"M8 21h8M12 17v4M7 4h10v5C17 11.8 14.8 14 12 14S7 11.8 7 9z", "M17 5h3v2c0 1.7-1.3 3-3 3M7 5H4v2c0 1.7 1.3 3 3 3"});
        DEFS.put("pulse", new String[]{"M3 12h4l3-8 4 16 3-8h4"});
        DEFS.put("globe", new String[]{"c:12,12,9", "M3 12h18M12 3c3 3.5 3 14.5 0 18M12 3c-3 3.5-3 14.5 0 18"});
        DEFS.put("logout", new String[]{"M15 4h4c.6 0 1 .4 1 1v14c0 .6-.4 1-1 1h-4", "M10 16l-4-4 4-4M6 12h10"});
        DEFS.put("edit", new String[]{"M4 20h4L19 9l-4-4L4 16v4", "M13 7l4 4"});
        DEFS.put("check", new String[]{"M5 12l5 5 9-10"});
        DEFS.put("close", new String[]{"M6 6l12 12M18 6L6 18"});
        DEFS.put("music", new String[]{"M9 18V6l11-2v12", "c:6,18,3", "c:17,16,3"});
        DEFS.put("headphones", new String[]{"M4 15v-3C4 7.6 7.6 4 12 4C16.4 4 20 7.6 20 12v3", "r:3,14,4,6,1.5", "r:17,14,4,6,1.5"});
        DEFS.put("monitor", new String[]{"r:3,4,18,12,2", "M8 20h8M12 16v4"});
        DEFS.put("chat", new String[]{"M4 5h16v11H9l-5 4z"});
        DEFS.put("eye", new String[]{"M2 12Q7 5 12 5Q17 5 22 12Q17 19 12 19Q7 19 2 12z", "c:12,12,3"});
        DEFS.put("eye-off", new String[]{"M2 12Q7 5 12 5Q17 5 22 12Q17 19 12 19Q7 19 2 12z", "c:12,12,3", "M4 4l16 16"});
        DEFS.put("cloud", new String[]{"M7 18Q3 18 3 14Q3 10 7 10Q8 6 12 6Q17 6 17 11Q21 11 21 14.5Q21 18 17 18z"});
        DEFS.put("lock", new String[]{"r:5,11,14,10,2", "M8 11V7Q8 3 12 3Q16 3 16 7v4"});
        DEFS.put("unlock", new String[]{"r:5,11,14,10,2", "M8 11V7Q8 3 12 3Q15 3 15.8 5.5"});
        DEFS.put("shield", new String[]{"M12 3l8 3v6Q20 18 12 21Q4 18 4 12V6z"});
        DEFS.put("external", new String[]{"M14 4h6v6M20 4l-9 9M18 14v5Q18 20 17 20H5Q4 20 4 19V7Q4 6 5 6h5"});
        DEFS.put("mouse", new String[]{"r:7,3,10,18,5", "M12 7v3"});
        DEFS.put("bolt", new String[]{"M13 3L5 14h6l-1 7 8-11h-6z"});
        DEFS.put("type", new String[]{"M5 6V4h14v2M12 4v16M9 20h6"});
        DEFS.put("ban", new String[]{"c:12,12,9", "M5.6 5.6l12.8 12.8"});
        DEFS.put("diff", new String[]{"M12 3v6M9 6h6M8 17h8", "r:4,13,16,8,2"});
        DEFS.put("minus", new String[]{"M5 12h14"});
        DEFS.put("chevron-up", new String[]{"M6 15l6-6 6 6"});
        DEFS.put("chevron-down", new String[]{"M6 9l6 6 6-6"});
        DEFS.put("flask", new String[]{"M9 3h6M10 3v6L5 18Q4 21 7 21h10Q20 21 19 18L14 9V3M7.5 14h9"});
        DEFS.put("layers", new String[]{"M12 3l9 5-9 5-9-5 9-5z", "M3 13l9 5 9-5"});
        DEFS.put("sliders", new String[]{"M4 7h10M18 7h2M4 17h4M12 17h8", "c:16,7,2", "c:10,17,2"});
        DEFS.put("folder", new String[]{"M3 7Q3 5 5 5h4l2 2h8Q21 7 21 9v8Q21 19 19 19H5Q3 19 3 17z"});
        DEFS.put("plus", new String[]{"M12 5v14M5 12h14"});
        DEFS.put("palette", new String[]{"c:13.5,6.5,1.5", "c:17.5,10.5,1.5", "c:8.5,7.5,1.5", "c:6.5,12.5,1.5",
                "M12 2C6.5 2 2 6.5 2 12s4.5 10 10 10c1 0 1.7-.8 1.7-1.7 0-.5-.2-.9-.5-1.2-.3-.3-.5-.7-.5-1.2 0-.9.8-1.7 1.7-1.7H16c3.3 0 6-2.7 6-6C22 5.8 17.5 2 12 2z"});
        DEFS.put("box", new String[]{"M12 2l9 5v10l-9 5-9-5V7z", "M12 12l9-5M12 12v10M12 12L3 7"});
        DEFS.put("keyboard", new String[]{"r:2,6,20,12,2", "M6 10h.01M10 10h.01M14 10h.01M18 10h.01M7 14h10"});
        DEFS.put("info", new String[]{"c:12,12,9", "M12 8h.01M11 12h1v5h1"});
        DEFS.put("search", new String[]{"c:11,11,7", "M20 20l-4-4"});
        DEFS.put("home", new String[]{"M4 11l8-7 8 7M6 9.5V20h12V9.5M10 20v-5h4v5"});
        DEFS.put("trash", new String[]{"M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"});
        DEFS.put("copy", new String[]{"M8 8h12v12H8zM16 8V4H4v12h4"});
        DEFS.put("hanger", new String[]{"M10 5C10 3.9 10.9 3 12 3C13.1 3 14 3.9 14 5C14 6.1 13.1 6.5 12 7.2V8.5",
                "M12 8.5L3.5 15.2C2.8 15.8 3.2 17 4.1 17H19.9C20.8 17 21.2 15.8 20.5 15.2Z"});
        DEFS.put("heart", new String[]{"M12 20C12 20 4 15 4 9.5C4 6.5 6.2 4.5 8.6 4.5C10.1 4.5 11.3 5.3 12 6.5C12.7 5.3 13.9 4.5 15.4 4.5C17.8 4.5 20 6.5 20 9.5C20 15 12 20 12 20Z"});
        DEFS.put("coffee", new String[]{"M4 9h12v4C16 16.3 13.3 19 10 19C6.7 19 4 16.3 4 13Z", "M16 10.5h1.5C18.9 10.5 20 11.6 20 13C20 14.4 18.9 15.5 17.5 15.5H15.5", "M8 3v3", "M12 3v3"});
        DEFS.put("star", new String[]{"M12 3l2.7 5.6 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.9 1-6.1-4.4-4.3 6.1-.9z"});
        DEFS.put("plug", new String[]{"M9 3v5M15 3v5M6 8h12v3Q18 17 12 17Q6 17 6 11zM12 17v4"});
        DEFS.put("refresh", new String[]{"M20 11Q19 4 12 4Q7 4 5 8M4 4v4h4M4 13Q5 20 12 20Q17 20 19 16M20 20v-4h-4"});
        DEFS.put("wifi-off", new String[]{"M3 3l18 18M8.5 16.5Q12 14 15.5 16.5M5 13Q7 11 10 10.2M19 13Q18 12 16.6 11.2M2 9Q4 7 6.2 6.4M22 9Q18 5 12.5 5.1", "M12 20h.01"});
        DEFS.put("arrow-left", new String[]{"M19 12H5M11 6l-6 6 6 6"});
        DEFS.put("notes", new String[]{"M6 3h12v18H6zM9 7h6M9 11h6M9 15h4"});
        DEFS.put("image", new String[]{"M4 5h16v14H4zM4 16l5-5 4 4 3-3 4 4M15 9h.01"});
        DEFS.put("pin", new String[]{"M12 21Q5 14 5 9Q5 3 12 3Q19 3 19 9Q19 14 12 21zM12 7.5v3"});
        DEFS.put("calendar", new String[]{"M4 6h16v14H4zM4 10h16M8 3v5M16 3v5"});
        DEFS.put("bell", new String[]{"M6 16V11Q6 5 12 5Q18 5 18 11v5l2 2H4zM10 20Q12 22 14 20M12 3v2"});
        DEFS.put("zoom-in", new String[]{"M11 4Q18 4 18 11Q18 18 11 18Q4 18 4 11Q4 4 11 4zM16 16l4 4M8 11h6M11 8v6"});
        DEFS.put("zoom-out", new String[]{"M11 4Q18 4 18 11Q18 18 11 18Q4 18 4 11Q4 4 11 4zM16 16l4 4M8 11h6"});
        DEFS.put("cursor", new String[]{"M6 3l12 9-5 1-2 6z"});
        DEFS.put("console", new String[]{"M5 7l5 5-5 5M12 18h7"});
        DEFS.put("code", new String[]{"M8 6l-6 6 6 6M16 6l6 6-6 6"});
        DEFS.put("bug", new String[]{"M9 9h6v7Q15 20 12 20Q9 20 9 16zM12 10v10M9 13H5M15 13h4M9 17l-3 2M15 17l3 2M9 10L6 7M15 10l3-3M10 9Q10 6 12 6Q14 6 14 9"});
        DEFS.put("download", new String[]{"M12 4v11M7 10l5 5 5-5M5 20h14"});
        DEFS.put("jump", new String[]{"M5 4v7Q5 15 9 15h11M15 10l5 5-5 5"});
        DEFS.put("arrow-right", new String[]{"M5 12h14M13 6l6 6-6 6"});
        DEFS.put("link", new String[]{"M10 14Q12 16 15 14l3-3Q20 8 17 6Q15 5 13 6l-1 1M14 10Q12 8 9 10l-3 3Q4 16 7 18Q9 19 11 18l1-1"});
        DEFS.put("lan", new String[]{"M4 4h16v10H4zM9 18h6M12 14v4"});
        DEFS.put("alert", new String[]{"M12 3l10 18H2z", "M12 10v5M12 18h.01"});
        DEFS.put("vibe-none", new String[]{"c:12,12,9", "M7.5 12h9"});
        DEFS.put("rain", new String[]{"M7 14Q3 14 3 10.5Q3 7 7 7Q8 3 12 3Q17 3 17 8Q21 8 21 11Q21 14 17 14z", "M8 17l-1 3M12 17l-1 3M16 17l-1 3"});
        DEFS.put("flame", new String[]{"M12 21Q6 21 6 15Q6 11 9 8Q9 11 11 12Q11 7 14 3Q15 8 17 10Q18 12 18 15Q18 21 12 21z", "M12 21Q9.5 21 9.5 18Q9.5 16 12 14Q14.5 16 14.5 18Q14.5 21 12 21z"});
        DEFS.put("tree", new String[]{"M12 3L6 11h3l-4 6h14l-4-6h3z", "M12 17v4"});
        DEFS.put("waves", new String[]{"M3 9Q6 6 9 9Q12 12 15 9Q18 6 21 9", "M3 15Q6 12 9 15Q12 18 15 15Q18 12 21 15"});
        DEFS.put("moon", new String[]{"M20 14Q18 20 12 20Q5 20 5 12Q5 6 11 4Q8 9 11 13Q14 16 20 14z"});
        DEFS.put("snow", new String[]{"M12 3v18M4.2 7.5l15.6 9M4.2 16.5l15.6-9", "M9.5 4.5l2.5 2 2.5-2M9.5 19.5l2.5-2 2.5 2"});
        DEFS.put("speaker", new String[]{"M4 9h4l5-4v14l-5-4H4z", "M16.5 9Q18 12 16.5 15", "M19 6.5Q22.5 12 19 17.5"});
        DEFS.put("speaker-off", new String[]{"M4 9h4l5-4v14l-5-4H4z", "M16.5 9.5l5 5M21.5 9.5l-5 5"});
        DEFS.put("folder-plus", new String[]{"M3 7Q3 5 5 5h4l2 2h8Q21 7 21 9v8Q21 19 19 19H5Q3 19 3 17z", "M12 10v6M9 13h6"});
        DEFS.put("message", new String[]{"M4 5h16v11H9l-5 4z"});
        DEFS.put("chat-off", new String[]{"M4 5h16v11H9l-5 4z", "M3 3l18 18"});
        DEFS.put("flag", new String[]{"M5 21V4h12l-2 4 2 4H5"});
        DEFS.put("pin-note", new String[]{"M12 17v5M8 3h8l-1 6 3 3H6l3-3z"});
        DEFS.put("pencil", new String[]{"M4 20h4L19 9l-4-4L4 16v4"});
        DEFS.put("mail", new String[]{"r:3,5,18,14,2.5", "M4 7.5l8 5.5 8-5.5"});
        DEFS.put("send", new String[]{"M4 12l16-8-6 16-2-6z"});
        DEFS.put("heading", new String[]{"M6 4v16M18 4v16M6 12h12"});
        DEFS.put("clock", new String[]{"c:12,12,9", "M12 7v5l3 2"});
        DEFS.put("hierarchy", new String[]{"c:12,5,2.5", "c:6,19,2.5", "c:18,19,2.5", "M12 7.5v4M12 11.5H6v5M12 11.5h6v5"});
        DEFS.put("list", new String[]{"M9 6h11M9 12h11M9 18h11", "c:4.5,6,1", "c:4.5,12,1", "c:4.5,18,1"});
        DEFS.put("route", new String[]{"c:6,18,2", "c:18,6,2", "M8 18h7Q18 18 18 15Q18 12 15 12H9Q6 12 6 9Q6 6 9 6h7"});
        DEFS.put("pickaxe", new String[]{"M4 9Q12 2 20 9", "M12 5.5L5 20"});
        DEFS.put("sword", new String[]{"M14 4h6v6L9 21l-6-6z", "M6 12l6 6", "M4 20l3-3"});
        DEFS.put("skull", new String[]{"M12 3Q4 3 5 11Q5.5 14 8 16v4h8v-4Q18.5 14 19 11Q20 3 12 3z", "c:9,10.5,1.5", "c:15,10.5,1.5", "M12 17v3"});
        DEFS.put("marker", new String[]{"M9 15l7-7 3 3-7 7H9z", "M16 8l2-2 3 3-2 2", "M4 21h8"});
        DEFS.put("line", new String[]{"M5 19L19 5"});
        DEFS.put("arrow-ur", new String[]{"M5 19L19 5", "M10 5h9v9"});
        DEFS.put("square", new String[]{"r:4,4,16,16,2"});
        DEFS.put("circle", new String[]{"c:12,12,8"});
        DEFS.put("eraser", new String[]{"M4 15l9-9 6 6-9 9H7z", "M8.5 10.5l6 6", "M11 21h9"});
        DEFS.put("undo", new String[]{"M9 14L4 9l5-5", "M4 9h10c3.3 0 6 2.7 6 6s-2.7 6-6 6H9"});
        DEFS.put("redo", new String[]{"M15 14l5-5-5-5", "M20 9H10c-3.3 0-6 2.7-6 6s2.7 6 6 6h5"});
        DEFS.put("sketch", new String[]{"r:3,4,18,16,3", "M7 15c2-4 4-5 5-2s3 2 5-3"});
        DEFS.put("book", new String[]{"M4 5Q4 3 6 3H19V19H6Q4 19 4 21", "M4 21Q4 19 6 19H19", "M4 5V21", "M9 7h6"});
        DEFS.put("braces", new String[]{"M8 4Q5 4 5 7V9Q5 11.5 3 12Q5 12.5 5 15V17Q5 20 8 20", "M16 4Q19 4 19 7V9Q19 11.5 21 12Q19 12.5 19 15V17Q19 20 16 20", "M10 9l4 6M14 9l-4 6"});
        DEFS.put("macros", new String[]{"M4 6h11M4 12h8M4 18h6", "M15 13l6 3.5-6 3.5z"});
        DEFS.put("stop-square", new String[]{"M6 6h12v12H6z"});
    }

    /** Gefüllte Icons (Logo-Würfel, Play, Pause) zeichnet {@link #fill}. */
    public static void stroke(Graphics2D g, String name, double x, double y, double size, Paint paint, float width) {
        List<Shape> shapes = shapes(name);
        AffineTransform keep = g.getTransform();
        g.translate(x, y);
        g.scale(size / 24.0, size / 24.0);
        g.setPaint(paint);
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)); // Breite im 24er-Raster
        for (Shape s : shapes) g.draw(s);
        g.setTransform(keep);
    }

    public static void play(Graphics2D g, double x, double y, double size, Paint paint) {
        Path2D p = new Path2D.Double();
        p.moveTo(x + size * 8 / 24, y + size * 5 / 24);
        p.lineTo(x + size * 19 / 24, y + size * 12 / 24);
        p.lineTo(x + size * 8 / 24, y + size * 19 / 24);
        p.closePath();
        g.setPaint(paint);
        g.fill(p);
        // leicht abgerundete Ecken
        java.awt.Stroke old = g.getStroke();
        g.setStroke(new BasicStroke((float) (size * 0.07), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(p);
        g.setStroke(old);
    }

    public static void pause(Graphics2D g, double x, double y, double size, Paint paint) {
        g.setPaint(paint);
        g.setStroke(new BasicStroke((float) (size / 8), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.Line2D.Double(x + size / 3, y + size * 5 / 24, x + size / 3, y + size * 19 / 24));
        g.draw(new java.awt.geom.Line2D.Double(x + size * 2 / 3, y + size * 5 / 24, x + size * 2 / 3, y + size * 19 / 24));
    }

    /** Das Meep-Logo: isometrischer Würfel in drei Helligkeiten. */
    /** MeepOS-Zeichen: drei gestapelte Ebenen (isometrisch). x, y, size = die ganze Kachel. */
    public static void meepOS(Graphics2D g, double x, double y, double size) {
        double cx = x + size / 2, hw = size * 0.30, t = size * 0.075, gap = size * 0.13, y0 = y + size * 0.19;
        vband(g, cx, y0, hw, 2 * gap, t, 170);
        vband(g, cx, y0, hw, gap, t, 215);
        double hh = hw * 0.5625;
        Path2D top = new Path2D.Double();
        top.moveTo(cx, y0); top.lineTo(cx + hw, y0 + hh); top.lineTo(cx, y0 + 2 * hh); top.lineTo(cx - hw, y0 + hh); top.closePath();
        g.setPaint(new java.awt.Color(255, 255, 255, 255));
        g.fill(top);
        vband(g, cx, y0, hw, 0, t, 255);
    }

    /** Sichtbare Unterkante (V-Form) einer Ebene. */
    private static void vband(Graphics2D g, double cx, double y, double hw, double d, double t, int a) {
        double hh = hw * 0.5625;
        Path2D l = new Path2D.Double();
        l.moveTo(cx - hw, y + hh + d); l.lineTo(cx, y + 2 * hh + d); l.lineTo(cx, y + 2 * hh + d + t); l.lineTo(cx - hw, y + hh + d + t); l.closePath();
        Path2D r = new Path2D.Double();
        r.moveTo(cx + hw, y + hh + d); r.lineTo(cx, y + 2 * hh + d); r.lineTo(cx, y + 2 * hh + d + t); r.lineTo(cx + hw, y + hh + d + t); r.closePath();
        g.setPaint(new java.awt.Color(255, 255, 255, (int) (a * 0.8)));
        g.fill(l);
        g.setPaint(new java.awt.Color(255, 255, 255, (int) (a * 0.55)));
        g.fill(r);
    }

    public static void cube(Graphics2D g, double x, double y, double size) {
        double s = size / 24.0;
        Path2D top = new Path2D.Double();
        top.moveTo(x + 12 * s, y + 3 * s); top.lineTo(x + 20 * s, y + 7.5 * s); top.lineTo(x + 12 * s, y + 12 * s); top.lineTo(x + 4 * s, y + 7.5 * s); top.closePath();
        Path2D left = new Path2D.Double();
        left.moveTo(x + 4 * s, y + 7.5 * s); left.lineTo(x + 12 * s, y + 12 * s); left.lineTo(x + 12 * s, y + 21 * s); left.lineTo(x + 4 * s, y + 16.5 * s); left.closePath();
        Path2D right = new Path2D.Double();
        right.moveTo(x + 20 * s, y + 7.5 * s); right.lineTo(x + 12 * s, y + 12 * s); right.lineTo(x + 12 * s, y + 21 * s); right.lineTo(x + 20 * s, y + 16.5 * s); right.closePath();
        g.setPaint(new java.awt.Color(255, 255, 255, 255));
        g.fill(top);
        g.setPaint(new java.awt.Color(255, 255, 255, 178));
        g.fill(left);
        g.setPaint(new java.awt.Color(255, 255, 255, 115));
        g.fill(right);
    }

    private static List<Shape> shapes(String name) {
        return CACHE.computeIfAbsent(name, n -> {
            String[] defs = DEFS.get(n);
            List<Shape> list = new ArrayList<>();
            if (defs == null) return list;
            for (String d : defs) {
                if (d.startsWith("c:")) {
                    double[] v = nums(d.substring(2));
                    list.add(new Ellipse2D.Double(v[0] - v[2], v[1] - v[2], v[2] * 2, v[2] * 2));
                } else if (d.startsWith("r:")) {
                    double[] v = nums(d.substring(2));
                    list.add(new RoundRectangle2D.Double(v[0], v[1], v[2], v[3], v[4] * 2, v[4] * 2));
                } else {
                    list.add(parsePath(d));
                }
            }
            return list;
        });
    }

    private static double[] nums(String s) {
        String[] parts = s.split(",");
        double[] v = new double[parts.length];
        for (int i = 0; i < parts.length; i++) v[i] = Double.parseDouble(parts[i].trim());
        return v;
    }

    // ---------- SVG-Pfad-Parser (M L H V C S Q Z, absolut/relativ) ----------

    static Path2D parsePath(String d) {
        Path2D p = new Path2D.Double();
        Tokenizer t = new Tokenizer(d);
        double cx = 0, cy = 0, sx = 0, sy = 0, lcx = 0, lcy = 0;
        char cmd = 0, prev = 0;
        while (t.hasMore()) {
            if (t.peekCommand()) cmd = t.command();
            boolean rel = Character.isLowerCase(cmd);
            switch (Character.toUpperCase(cmd)) {
                case 'M' -> {
                    double x = t.num() + (rel ? cx : 0), y = t.num() + (rel ? cy : 0);
                    p.moveTo(x, y);
                    cx = sx = x;
                    cy = sy = y;
                    cmd = rel ? 'l' : 'L'; // weitere Paare sind Linien
                }
                case 'L' -> {
                    double x = t.num() + (rel ? cx : 0), y = t.num() + (rel ? cy : 0);
                    p.lineTo(x, y);
                    cx = x;
                    cy = y;
                }
                case 'H' -> {
                    double x = t.num() + (rel ? cx : 0);
                    p.lineTo(x, cy);
                    cx = x;
                }
                case 'V' -> {
                    double y = t.num() + (rel ? cy : 0);
                    p.lineTo(cx, y);
                    cy = y;
                }
                case 'C' -> {
                    double x1 = t.num() + (rel ? cx : 0), y1 = t.num() + (rel ? cy : 0);
                    double x2 = t.num() + (rel ? cx : 0), y2 = t.num() + (rel ? cy : 0);
                    double x = t.num() + (rel ? cx : 0), y = t.num() + (rel ? cy : 0);
                    p.curveTo(x1, y1, x2, y2, x, y);
                    lcx = x2;
                    lcy = y2;
                    cx = x;
                    cy = y;
                }
                case 'S' -> {
                    boolean smooth = Character.toUpperCase(prev) == 'C' || Character.toUpperCase(prev) == 'S';
                    double x1 = smooth ? 2 * cx - lcx : cx, y1 = smooth ? 2 * cy - lcy : cy;
                    double x2 = t.num() + (rel ? cx : 0), y2 = t.num() + (rel ? cy : 0);
                    double x = t.num() + (rel ? cx : 0), y = t.num() + (rel ? cy : 0);
                    p.curveTo(x1, y1, x2, y2, x, y);
                    lcx = x2;
                    lcy = y2;
                    cx = x;
                    cy = y;
                }
                case 'Q' -> {
                    double x1 = t.num() + (rel ? cx : 0), y1 = t.num() + (rel ? cy : 0);
                    double x = t.num() + (rel ? cx : 0), y = t.num() + (rel ? cy : 0);
                    p.quadTo(x1, y1, x, y);
                    cx = x;
                    cy = y;
                }
                case 'Z' -> {
                    p.closePath();
                    cx = sx;
                    cy = sy;
                }
                default -> throw new IllegalArgumentException("SVG-Befehl nicht unterstützt: " + cmd);
            }
            prev = cmd;
        }
        return p;
    }

    private static final class Tokenizer {
        final String s;
        int i;

        Tokenizer(String s) { this.s = s; }

        void skip() {
            while (i < s.length() && (s.charAt(i) == ' ' || s.charAt(i) == ',')) i++;
        }

        boolean hasMore() {
            skip();
            return i < s.length();
        }

        boolean peekCommand() {
            skip();
            return i < s.length() && Character.isLetter(s.charAt(i));
        }

        char command() {
            skip();
            return s.charAt(i++);
        }

        double num() {
            skip();
            int start = i;
            if (i < s.length() && (s.charAt(i) == '-' || s.charAt(i) == '+')) i++;
            boolean dot = false;
            while (i < s.length()) {
                char c = s.charAt(i);
                if (Character.isDigit(c)) i++;
                else if (c == '.' && !dot) { dot = true; i++; }
                else break;
            }
            return Double.parseDouble(s.substring(start, i));
        }
    }
}
