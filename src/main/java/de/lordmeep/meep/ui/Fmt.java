package de.lordmeep.meep.ui;

import java.util.Locale;

/** Zahlen- und Zeitformate (Englisch, wie die Oberfläche). */
public final class Fmt {

    private Fmt() {}

    public static String num(long n) {
        return String.format(Locale.US, "%,d", n);
    }

    public static String duration(long ticks) {
        long minutes = ticks / 20 / 60;
        long h = minutes / 60, m = minutes % 60;
        if (h == 0) return m + " min";
        return num(h) + " h " + String.format("%02d", m) + " min";
    }

    public static String hours(long ticks) {
        long minutes = ticks / 20 / 60;
        return minutes < 60 ? minutes + " min" : num(minutes / 60) + " h";
    }

    public static String km(long cm) {
        double km = cm / 100_000.0;
        if (km < 10) return String.format(Locale.US, "%.1f km", km);
        return String.format(Locale.US, "%,d km", Math.round(km));
    }

    /** "just now", "5 min ago", "2 hours ago", "yesterday", "3 days ago" */
    public static String ago(long millis) {
        long s = Math.max(0, (System.currentTimeMillis() - millis) / 1000);
        if (s < 60) return "just now";
        long m = s / 60;
        if (m < 60) return m + " min ago";
        long h = m / 60;
        if (h < 24) return h + (h == 1 ? " hour ago" : " hours ago");
        long d = h / 24;
        if (d == 1) return "yesterday";
        return d + " days ago";
    }

    public static String greeting(int hour) {
        if (hour < 5) return "Late night session";
        if (hour < 12) return "Good morning";
        if (hour < 18) return "Good afternoon";
        return "Good evening";
    }

    public static String bytes(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024L * 1024) return Math.round(b / 1024.0) + " KB";
        if (b < 1024L * 1024 * 1024) return Math.round(b / (1024.0 * 1024)) + " MB";
        return String.format(java.util.Locale.US, "%.1f GB", b / (1024.0 * 1024 * 1024));
    }
}
