package de.lordmeep.meep.console;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Kern der Meep-Konsole (reines Java, ohne Minecraft): Ausdrücke mit Variablen, Minecraft-Einheiten und
 * Koordinaten, dazu eigene Befehle. Alles, was das Spiel braucht (Position, Screens öffnen …), kommt über {@link Env}.
 */
public final class ConsoleEngine {

    // ------------------------------------------------------------------ Ausgabe

    /** INPUT = Eingabe mit >>>, MORE = Fortsetzungszeile mit ..., TEXT = Ausgabe von print. */
    public enum Kind { INPUT, MORE, RESULT, TEXT, INFO, ERROR, HEAD, ROW, BLANK }

    /** Eine Zeile im Verlauf. note = gedimmter Zusatz hinter dem Text; copy = was ein Klick kopiert. */
    public record Line(Kind kind, String text, String note, String copy, int color) {
        public Line(Kind kind, String text, String note, String copy) {
            this(kind, text, note, copy, 0);
        }

        public static Line of(Kind k, String t) {
            return new Line(k, t, null, null);
        }
    }

    /** Farben für print(…, color="…"). */
    public static final Map<String, Integer> COLORS = Map.of("red", 0xff7b72, "green", 0x86efac, "yellow", 0xfbbf24, "blue", 0x93c5fd,
            "purple", 0xc4b5fd, "pink", 0xf472b6, "cyan", 0x67e8f9, "gray", 0x8b949e, "white", 0xf0f6fc, "orange", 0xfb923c);

    /** Was die Konsole vom Spiel braucht. */
    public interface Env {
        /** x, y, z oder null (nicht in einer Welt). */
        double[] position();

        /** "overworld", "nether", "end" oder ein anderer Name; null ohne Welt. */
        String dimension();

        List<String> worlds();

        List<String> servers();

        List<String> modIds();

        List<String> settingsTabs();

        /** Screen öffnen; Fehlermeldung oder null. */
        String open(String target, String arg);

        String loadWorld(String name);

        String joinServer(String name);

        TimerManager timers();

        /** Aktuelle Welt bzw. aktueller Server als Schlüssel (z. B. "server:play.x.net"), null im Menü. */
        String scope();

        /** Anzeigename dazu ("SwordMages"). */
        String scopeName();

        /** Gespeicherte Variablen (JSON) lesen / schreiben. */
        String loadVars();

        void saveVars(String json);

        /**
         * Spielinfos für die get…-Funktionen: Double, String, List&lt;String&gt; oder null (nicht verfügbar, z. B. Chunk nicht
         * geladen). pos = Blockposition (für biome, block), arg = Text (für count).
         */
        Object query(String key, double[] pos, String arg);

        /**
         * Spieler-Aktion (nur Einzelspieler): click/down/up:&lt;attack|use|jump|sneak|forward|back|left|right|drop&gt;, look,
         * select, release. Fehlermeldung oder null. Läuft auf dem Spiel-Thread.
         */
        String action(String what, double[] args);

        /** Ist gerade ein Menü offen (Tasten kommen dann nicht im Spiel an)? */
        boolean screenOpen();

        /** Kurzer Hinweis über der Hotbar + Ton (alert). */
        void alert(String text);

        /** Datei in config/meep lesen (null, wenn es sie nicht gibt). */
        String readFile(String name);

        /** Datei in config/meep schreiben; liefert den vollen Pfad. */
        String writeFile(String name, String text);
    }

    // ------------------------------------------------------------------ Werte

    sealed interface Value permits Num, Point, Bool, Str, ListV, NoneV, PlayerV {}

    /** me / my / player: du selbst (Attribute wie me.hp, Aktionen wie me.attack()). */
    enum PlayerV implements Value { ME }

    record Bool(boolean b) implements Value {}

    record Str(String s) implements Value {}

    record ListV(List<Value> items) implements Value {}

    enum NoneV implements Value { NONE }

    record Num(double v, boolean items) implements Value {}

    /** Koordinate; y darf NaN sein (nur x/z), dim darf null sein (unbekannt). */
    record Point(double x, double y, double z, String dim) implements Value {
        boolean hasY() {
            return !Double.isNaN(y);
        }
    }

    public static final class ConsoleError extends RuntimeException {
        public ConsoleError(String msg) {
            super(msg);
        }
    }

    static final Map<String, Double> UNITS = new LinkedHashMap<>();
    static {
        UNITS.put("items", 1.0);
        UNITS.put("item", 1.0);
        UNITS.put("stacks", 64.0);
        UNITS.put("stack", 64.0);
        UNITS.put("sb", 1728.0);
        UNITS.put("shulkers", 1728.0);
        UNITS.put("shulker", 1728.0);
        UNITS.put("dc", 3456.0);
        UNITS.put("chests", 1728.0);
        UNITS.put("chest", 1728.0);
    }

    /** get…-Funktionen: Anzeigename, Argumente, Beschreibung (aufgerufen ohne Rücksicht auf Groß/klein). */
    public static final String[][] GETTERS = {
            {"getX", "[pos]", "x of a position (default: here)"}, {"getY", "[pos]", "y of a position"}, {"getZ", "[pos]", "z of a position"},
            {"getDim", "[pos]", "dimension of a position: overworld, nether, end"},
            {"getChunk", "[pos]", "chunk coordinates"}, {"getRegion", "[pos]", "region file, e.g. r.2.-1.mca"},
            {"getDirection", "<pos>", "direction and distance from you"},
            {"getBiome", "[pos]", "biome there (chunk must be loaded)"}, {"getBlock", "[pos]", "block there (chunk must be loaded)"},
            {"getFacing", "", "where you look: north, east, south, west"}, {"getYaw", "", "look direction in degrees"},
            {"getPitch", "", "look up/down in degrees"},
            {"getHealth", "", "your health (20 = full)"}, {"getFood", "", "your hunger (20 = full)"}, {"getLevel", "", "your XP level"},
            {"getHeld", "", "item in your hand"}, {"getCount", "<\"item\">", "how many of an item you carry"},
            {"getTime", "", "time of day, e.g. 18:30"}, {"getDay", "", "day number"}, {"getWeather", "", "clear, rain or thunder"},
            {"getWorld", "", "name of this world / server"}, {"getPlayers", "", "players online (list)"}, {"getPing", "", "your ping in ms"},
            {"getLight", "[pos]", "block light 0–15 (mobs spawn at 0)"}, {"getSkyLight", "[pos]", "sky light 0–15"},
            {"getFreeSlots", "", "empty inventory slots"}, {"getSlot", "", "selected hotbar slot 1–9"},
            {"getEntities", "[radius] [, \"type\"]", "mobs/entities around you (max 24 blocks)"},
            {"getFPS", "", "frames per second"}, {"getMemory", "", "memory used in MB"}, {"getMods", "", "installed mod ids (list)"},
            {"getShaders", "", "True if a shader pack is on"}};

    public static final List<String> FUNCTIONS;
    static {
        List<String> f = new ArrayList<>(List.of("nether", "overworld", "dist", "pos", "offset", "print", "range", "len", "str", "int", "float",
                "sqrt", "round", "floor", "ceil", "abs", "min", "max", "sum", "wait", "stop", "alert", "has", "now", "uptime", "clock", "timeleft"));
        for (String[] g : GETTERS) f.add(g[0].toLowerCase(Locale.ROOT));
        FUNCTIONS = List.copyOf(f);
    }

    /** Schreibweise für Anzeige/Vorschläge (getDim statt getdim). */
    public static String displayName(String fn) {
        for (String[] g : GETTERS) if (g[0].equalsIgnoreCase(fn)) return g[0];
        return fn.equals("timeleft") ? "timeLeft" : fn;
    }
    /** Python-Schlüsselwörter, die die Konsole kennt. */
    public static final List<String> KEYWORDS = List.of("if", "elif", "else", "for", "in", "while", "and", "or", "not", "break", "continue", "pass",
            "True", "False", "None");
    public static final List<String> BUILTINS = List.of("here", "target", "me", "my", "player", "x", "y", "z", "dim", "pi");

    // ------------------------------------------------------------------ Befehle (für help + Vorschläge)

    public record Command(String name, String args, String summary, String icon, String example) {}

    public static final List<Command> COMMANDS = List.of(
            new Command("help", "[command]", "List all commands or explain one", "info", "help timer"),
            new Command("clear", "", "Empty the console", "trash", "clear"),
            new Command("vars", "", "Show your variables (global + _this world)", "type", "vars"),
            new Command("del", "<name>", "Delete a variable", "trash", "del stacks"),
            new Command("calc", "<expression>", "Calculate (the word calc is optional)", "chart", "calc 20 stacks + 12"),
            new Command("macro", "<name>:", "Save lines as a macro, run it by its name", "code", "macro check_mats:"),
            new Command("macros", "", "List your macros · macro show/del <name>", "code", "macros"),
            new Command("jobs", "", "Scripts running in the background", "play", "jobs"),
            new Command("stop", "[number]", "Stop running scripts (all, or one)", "close", "stop"),
            new Command("export", "", "Save the console text to a file", "download", "export"),
            new Command("shot", "[last|name]", "Open a screenshot in Meep Notes", "image", "shot last"),
            new Command("timer", "<time> [\"label\"]", "Start a timer", "clock", "timer 10m \"Smelting\""),
            new Command("timers", "", "List running timers", "clock", "timers"),
            new Command("timer stop", "[label|all]", "Stop a timer", "close", "timer stop Smelting"),
            new Command("timer pause", "[label]", "Pause or resume a timer", "clock", "timer pause"),
            new Command("reminder", "<every> \"text\"", "Repeat a reminder toast", "clock", "reminder 20m \"Drink some water\""),
            new Command("reminders", "", "List your reminders", "clock", "reminders"),
            new Command("reminder remove", "<text|all>", "Remove a reminder", "close", "reminder remove water"),
            new Command("open", "<screen> [what]", "Open a Meep screen", "external", "open settings video"),
            new Command("world", "[name]", "Load a singleplayer world (no name: list them)", "globe", "world Survival"),
            new Command("server", "[name]", "Join a server from your list (no name: list them)", "globe", "server SwordMages"));

    public static final List<String> OPEN_TARGETS = List.of("notes", "screenshots", "settings", "keys", "mods", "worlds", "servers", "folder", "wrapped");

    // ------------------------------------------------------------------ Zustand

    private final Env env;
    /** Globale Variablen; lokale je Welt/Server (Schlüssel aus {@link Env#scope()}). Beide werden gespeichert. */
    public final Map<String, Value> vars = new java.util.concurrent.ConcurrentSkipListMap<>();
    public final Map<String, Map<String, Value>> locals = new java.util.concurrent.ConcurrentHashMap<>();
    /** Lesbare Namen der Welten/Server zu den Schlüsseln. */
    public final Map<String, String> scopeNames = new java.util.concurrent.ConcurrentHashMap<>();
    /** Gespeicherte Makros: Name → Zeilen. */
    public final Map<String, List<String>> macros = new java.util.concurrent.ConcurrentSkipListMap<>();
    /** Verlauf; Skripte schreiben aus eigenen Threads, darum synchronisiert. Zum Zeichnen {@link #snapshot()}. */
    public final List<Line> lines = java.util.Collections.synchronizedList(new ArrayList<>());
    /** Zählt jede Änderung am Verlauf (zum Neuzeichnen). */
    public final java.util.concurrent.atomic.AtomicInteger version = new java.util.concurrent.atomic.AtomicInteger();

    public List<Line> snapshot() {
        synchronized (lines) {
            return new ArrayList<>(lines);
        }
    }

    private void add(Line l) {
        lines.add(l);
        version.incrementAndGet();
    }

    public void clearLines() {
        lines.clear();
        version.incrementAndGet();
    }

    public ConsoleEngine(Env env) {
        this.env = env;
        loadVars();
        loadMacros();
        add(new Line(Kind.INFO, "Meep Console · type help for all commands · Tab completes · Ctrl+Space suggests", null, null));
    }

    // ------------------------------------------------------------------ Ausführen

    // ---------- Blöcke (if/for/while über mehrere Zeilen) ----------

    private final List<String> block = new ArrayList<>();
    private static final int MAX_LOOPS = 10_000, MAX_OUT = 1_000;
    private static final java.util.regex.Pattern HEADER = java.util.regex.Pattern.compile("^(if|elif|else|for|while|when|macro)\\b.*");
    private static final java.util.regex.Pattern ASSIGN = java.util.regex.Pattern.compile("^([A-Za-z_][A-Za-z0-9_]*)\\s*(\\+|-|\\*|//|/|%)?=(?!=)(.*)$");

    /** Ein laufendes Skript (jede Eingabe läuft als eigener Job im Hintergrund). */
    public static final class Job {
        public final int id;
        public final String name;
        public final long started = System.currentTimeMillis();
        public volatile boolean stop, detached, trigger, waitingForScreen;
        /** Gestartet über eine Makro-Karte (dann zeigt die Karte den Fortschritt, keine eigene Job-Karte). */
        public volatile MacroCard card;
        final java.util.concurrent.CountDownLatch settled = new java.util.concurrent.CountDownLatch(1);
        Thread thread;

        Job(int id, String name) {
            this.id = id;
            this.name = name;
        }

        public Thread thread() {
            return thread;
        }

        /** Für die Anzeige: läuft schon länger bzw. wartet (wait, when). */
        public boolean visible() {
            return detached || trigger || System.currentTimeMillis() - started > 1500;
        }
    }

    /** Pro Thread: Zähler und Zustand des laufenden Skripts. */
    private static final class Ctx {
        final Job job;
        int loopBudget, outCount, depth;
        boolean varsDirty, warnedScreen, acted;
        Parser lastParser;

        Ctx(Job job) {
            this.job = job;
        }
    }

    private static final class StopSignal extends RuntimeException {
        StopSignal() {
            super(null, null, false, false);
        }
    }

    private final ThreadLocal<Ctx> ctx = new ThreadLocal<>();
    public final List<Job> jobs = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final java.util.concurrent.atomic.AtomicInteger jobIds = new java.util.concurrent.atomic.AtomicInteger();
    private Job lastJob;

    private Ctx ctx() {
        Ctx c = ctx.get();
        if (c == null) {
            c = new Ctx(null);
            ctx.set(c);
        }
        return c;
    }

    /** Wartet die Konsole auf weitere Zeilen eines Blocks (Prompt „...“)? */
    public boolean inBlock() {
        return !block.isEmpty();
    }

    /** Einrückung für die nächste Zeile im Block. */
    public String nextIndent() {
        if (block.isEmpty()) return "";
        String last = block.get(block.size() - 1);
        int ind = indentOf(last);
        if (endsWithColon(stripComment(last).strip())) ind += 4;
        return " ".repeat(ind);
    }

    public void cancelBlock() {
        if (block.isEmpty()) return;
        block.clear();
        add(Line.of(Kind.INFO, "Block cancelled."));
    }

    /** Eingabe aus der Konsole (UI-Thread). Fertige Eingaben laufen als Job im Hintergrund. */
    public void run(String raw) {
        boolean cont = !block.isEmpty();
        add(new Line(cont ? Kind.MORE : Kind.INPUT, raw, null, null));
        String clean = stripComment(raw.replace("\t", "    ")).stripTrailing();
        if (cont) {
            if (clean.isBlank()) {
                List<String> b = new ArrayList<>(block);
                block.clear();
                submitBlock(b);
            } else {
                block.add(clean);
            }
            return;
        }
        String in = clean.strip();
        if (in.isEmpty()) return;
        // stop/jobs sofort (nicht hinter einem laufenden Skript anstellen)
        String lower = in.toLowerCase(Locale.ROOT);
        if (lower.equals("stop") || lower.startsWith("stop ") || lower.equals("jobs")) {
            try {
                if (lower.equals("jobs")) listJobs();
                else stopCommand(in.substring(4).strip());
            } catch (ConsoleError e) {
                add(Line.of(Kind.ERROR, e.getMessage()));
            }
            return;
        }
        if (HEADER.matcher(in).matches() && endsWithColon(in)) {
            block.add(in);
            return;
        }
        submitBlock(List.of(in));
    }

    private void submitBlock(List<String> b) {
        String first = b.get(0).strip();
        // Makro-Name allein: nicht sofort ausführen, sondern als Karte oben rechts bereitlegen (▶ startet es)
        // Nur Makros, die im Spiel etwas tun (me./my./player.…), warten auf ▶ – reine Logik läuft gleich hier
        if (b.size() == 1 && macros.containsKey(first)) {
            if (macroActs(first, new java.util.HashSet<>())) {
                queueMacro(first);
                return;
            }
            String mn = first;
            startJob(mn, false, () -> runMacro(mn));
            return;
        }
        // Makro-Definition: nicht ausführen, speichern
        // nur „macro name:“ ist eine Definition; „macro del x“, „macro show x“ sind Befehle
        if (first.matches("^macro\\s+[A-Za-z_][A-Za-z0-9_]*\\s*:.*")) {
            try {
                defineMacro(b);
            } catch (ConsoleError e) {
                add(Line.of(Kind.ERROR, e.getMessage()));
            }
            return;
        }
        List<Stmt> code;
        try {
            code = parseBlock(b, new int[]{0}, indentOf(b.get(0)));
        } catch (ConsoleError e) {
            add(Line.of(Kind.ERROR, e.getMessage()));
            return;
        }
        boolean trigger = code.size() == 1 && code.get(0) instanceof WhenStmt;
        String name = first.length() > 40 ? first.substring(0, 39) + "…" : first;
        startJob(name, trigger, () -> execAll(code));
    }

    /** Job starten. Läuft erst los, wenn der vorige fertig ist oder wartet (Reihenfolge bleibt wie getippt). */
    private Job startJob(String name, boolean trigger, Runnable body) {
        Job job = new Job(jobIds.incrementAndGet(), name);
        job.trigger = trigger;
        Job prev = trigger ? null : lastJob;
        if (!trigger) lastJob = job;
        jobs.add(job);
        Thread t = new Thread(() -> {
            try {
                if (prev != null) prev.settled.await(4, java.util.concurrent.TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
            }
            Ctx c = new Ctx(job);
            ctx.set(c);
            if (trigger) job.settled.countDown();
            try {
                if (!job.stop) body.run();
            } catch (StopSignal e) {
                if (job.detached || job.trigger) add(Line.of(Kind.INFO, "Stopped: " + job.name));
            } catch (ConsoleError e) {
                add(Line.of(Kind.ERROR, e.getMessage()));
            } catch (LoopSignal e) {
                add(Line.of(Kind.ERROR, "'" + e.word + "' only works inside a loop."));
            } catch (StackOverflowError e) {
                add(Line.of(Kind.ERROR, "That's nested too deep."));
            } catch (RuntimeException e) {
                add(Line.of(Kind.ERROR, "Something went wrong: " + e.getMessage()));
            } finally {
                if (c.acted) try {
                    env.action("release", new double[0]);
                } catch (RuntimeException ignored) {
                }
                job.settled.countDown();
                jobs.remove(job);
                ctx.remove();
                if (c.varsDirty) saveVars();
                version.incrementAndGet();
            }
        }, "Meep console #" + job.id);
        t.setDaemon(true);
        job.thread = t;
        t.start();
        return job;
    }

    /** Läuft das aktuelle Skript noch? Sonst abbrechen (stop, Strg+C). */
    private void checkStop() {
        Job j = ctx().job;
        if (j != null && j.stop) throw new StopSignal();
    }

    public int stopAll() {
        int n = 0;
        for (Job j : jobs) {
            if (!j.stop) {
                j.stop = true;
                n++;
                if (j.thread != null) j.thread.interrupt();
            }
        }
        return n;
    }

    private void stopCommand(String what) {
        if (what.isEmpty() || what.equalsIgnoreCase("all")) {
            int n = stopAll();
            add(Line.of(Kind.INFO, n == 0 ? "Nothing is running." : n == 1 ? "Stopped 1 script." : "Stopped " + n + " scripts."));
            return;
        }
        for (Job j : jobs) {
            if (String.valueOf(j.id).equals(what) || j.name.toLowerCase(Locale.ROOT).contains(what.toLowerCase(Locale.ROOT))) {
                j.stop = true;
                if (j.thread != null) j.thread.interrupt();
                add(Line.of(Kind.INFO, "Stopped #" + j.id + " " + j.name));
                return;
            }
        }
        throw new ConsoleError("No running script matches '" + what + "'. jobs lists them.");
    }

    private void listJobs() {
        if (jobs.isEmpty()) {
            add(Line.of(Kind.INFO, "Nothing is running."));
            return;
        }
        for (Job j : jobs)
            add(new Line(Kind.ROW, pad("#" + j.id + (j.trigger ? " when" : ""), 10), j.name + "  · " + TimerManager.clock(System.currentTimeMillis() - j.started), "stop " + j.id));
        add(Line.of(Kind.INFO, "stop <number> stops one, stop stops all · Ctrl+C in the console too"));
    }

    /** wait(s): nur dieses Skript pausiert; das Spiel und die Konsole laufen weiter. */
    private void sleep(double seconds) {
        Ctx c = ctx();
        if (c.job != null && !c.job.detached) {
            c.job.detached = true;
            c.job.settled.countDown();
        }
        c.loopBudget = 0;
        long until = System.currentTimeMillis() + (long) (Math.max(0, seconds) * 1000);
        do {
            checkStop();
            try {
                Thread.sleep(Math.max(1, Math.min(50, until - System.currentTimeMillis())));
            } catch (InterruptedException e) {
                checkStop();
            }
        } while (System.currentTimeMillis() < until);
        checkStop();
    }

    // ------------------------------------------------------------------ Spieler-Aktionen (nur Einzelspieler)

    private void singleplayerOnly() {
        if (!Boolean.TRUE.equals(env.query("singleplayer", null, null)))
            throw new ConsoleError("Player actions only work in singleplayer – macros are off on servers.");
    }

    /** Wartet, bis kein Menü mehr offen ist (Tasten kommen sonst nicht im Spiel an). */
    private void waitForPlay() {
        Ctx c = ctx();
        while (env.screenOpen()) {
            if (!c.warnedScreen) {
                c.warnedScreen = true;
                add(Line.of(Kind.INFO, "Waiting until you close the console – then the actions start."));
                if (c.job != null) c.job.waitingForScreen = true;
            }
            sleep(0.1);
        }
        if (c.job != null) c.job.waitingForScreen = false;
    }

    private void act(String what, double secs) {
        singleplayerOnly();
        ctx().acted = true;
        waitForPlay();
        if (secs <= 0) {
            String err = env.action("click:" + what, new double[0]);
            if (err != null) throw new ConsoleError(err);
            sleep(0.05);
            return;
        }
        String err = env.action("down:" + what, new double[0]);
        if (err != null) throw new ConsoleError(err);
        try {
            sleep(secs);
        } finally {
            env.action("up:" + what, new double[0]);
        }
    }

    private void look(double yaw, double pitch) {
        singleplayerOnly();
        String err = env.action("look", new double[]{yaw, Math.max(-90, Math.min(90, pitch))});
        if (err != null) throw new ConsoleError(err);
    }

    /** # Kommentar entfernen (nicht in Texten). */
    static String stripComment(String s) {
        int i = indexOutsideQuotes(s, "#");
        return i < 0 ? s : s.substring(0, i);
    }

    /** Ausgabezeile mit Obergrenze (Schleifen können sonst den Verlauf fluten). */
    private void out(Line l) {
        Ctx c = ctx();
        if (++c.outCount > MAX_OUT) throw new ConsoleError("Too much output – stopped after " + MAX_OUT + " lines.");
        add(l);
    }

    private static int indentOf(String line) {
        int n = 0;
        for (char c : line.toCharArray()) {
            if (c == ' ') n++;
            else if (c == '\t') n += 4;
            else break;
        }
        return n;
    }

    /** Endet die Zeile (außerhalb von Texten) mit ':'? */
    private static boolean endsWithColon(String s) {
        int i = colonIndex(s);
        return i >= 0 && s.substring(i + 1).isBlank();
    }

    /** Erster Doppelpunkt außerhalb von Texten und Klammern. */
    private static int colonIndex(String s) {
        int depth = 0;
        char quote = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') quote = c;
            else if (c == '(' || c == '[') depth++;
            else if (c == ')' || c == ']') depth--;
            else if (c == ':' && depth == 0) return i;
        }
        return -1;
    }

    private sealed interface Stmt permits Simple, IfStmt, ForStmt, WhileStmt, WhenStmt {}

    private record WhenStmt(String cond, List<Stmt> body) implements Stmt {}

    private record Simple(String code) implements Stmt {}

    private record IfStmt(List<String> conds, List<List<Stmt>> bodies, List<Stmt> elseBody) implements Stmt {}

    private record ForStmt(String var, String iter, List<Stmt> body) implements Stmt {}

    private record WhileStmt(String cond, List<Stmt> body) implements Stmt {}

    private static final class LoopSignal extends RuntimeException {
        final String word;

        LoopSignal(String word) {
            super(null, null, false, false);
            this.word = word;
        }
    }

    /** Zeilen ab idx[0] mit genau dieser Einrückung lesen (tiefere gehören zu Blöcken). */
    private List<Stmt> parseBlock(List<String> ls, int[] idx, int indent) {
        List<Stmt> out = new ArrayList<>();
        while (idx[0] < ls.size()) {
            String line = ls.get(idx[0]);
            if (line.isBlank()) {
                idx[0]++;
                continue;
            }
            int ind = indentOf(line);
            if (ind < indent) break;
            if (ind > indent) throw new ConsoleError("Unexpected indent: " + line.strip());
            String t = line.strip();
            String kw = t.split("[\\s:(]", 2)[0];
            switch (kw) {
                case "if" -> {
                    List<String> conds = new ArrayList<>();
                    List<List<Stmt>> bodies = new ArrayList<>();
                    List<Stmt> elseBody = null;
                    String[] h = header(t, "if");
                    conds.add(h[0]);
                    bodies.add(body(ls, idx, indent, h[1]));
                    while (idx[0] < ls.size() && indentOf(ls.get(idx[0])) == indent) {
                        String n = ls.get(idx[0]).strip();
                        String nk = n.split("[\\s:(]", 2)[0];
                        if (nk.equals("elif")) {
                            String[] e = header(n, "elif");
                            conds.add(e[0]);
                            bodies.add(body(ls, idx, indent, e[1]));
                        } else if (nk.equals("else")) {
                            String[] e = header(n, "else");
                            if (!e[0].isBlank()) throw new ConsoleError("'else' doesn't take a condition – write else:");
                            elseBody = body(ls, idx, indent, e[1]);
                            break;
                        } else break;
                    }
                    out.add(new IfStmt(conds, bodies, elseBody == null ? List.of() : elseBody));
                }
                case "elif", "else" -> throw new ConsoleError("'" + kw + "' needs an 'if' right above it.");
                case "while" -> {
                    String[] h = header(t, "while");
                    out.add(new WhileStmt(h[0], body(ls, idx, indent, h[1])));
                }
                case "when" -> {
                    String[] h = header(t, "when");
                    out.add(new WhenStmt(h[0], body(ls, idx, indent, h[1])));
                }
                case "macro" -> {
                    if (t.matches("^macro\\s+[A-Za-z_][A-Za-z0-9_]*\\s*:.*"))
                        throw new ConsoleError("Macros are defined on their own, not inside other code.");
                    out.add(new Simple(t)); // macro del/show …
                    idx[0]++;
                }
                case "for" -> {
                    String[] h = header(t, "for");
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("^([A-Za-z_][A-Za-z0-9_]*)\\s+in\\s+(.+)$").matcher(h[0].strip());
                    if (!m.matches()) throw new ConsoleError("Write it like: for i in range(10):");
                    out.add(new ForStmt(m.group(1), m.group(2), body(ls, idx, indent, h[1])));
                }
                default -> {
                    out.add(new Simple(t));
                    idx[0]++;
                }
            }
        }
        return out;
    }

    /** "if x > 2: print(x)" → {"x > 2", "print(x)"}. */
    private static String[] header(String t, String kw) {
        String rest = t.substring(kw.length());
        int c = colonIndex(rest);
        if (c < 0) throw new ConsoleError("A ':' is missing after '" + kw + "'.");
        return new String[]{rest.substring(0, c).strip(), rest.substring(c + 1).strip()};
    }

    /** Rumpf: entweder in derselben Zeile hinter ':' oder die eingerückten Zeilen darunter. */
    private List<Stmt> body(List<String> ls, int[] idx, int indent, String inline) {
        idx[0]++;
        if (!inline.isEmpty()) return parseBlock(List.of(inline), new int[]{0}, 0);
        while (idx[0] < ls.size() && ls.get(idx[0]).isBlank()) idx[0]++;
        if (idx[0] >= ls.size() || indentOf(ls.get(idx[0])) <= indent) throw new ConsoleError("Expected an indented line after ':'.");
        return parseBlock(ls, idx, indentOf(ls.get(idx[0])));
    }

    private void execAll(List<Stmt> ss) {
        for (Stmt s : ss) execStmt(s);
    }

    private void tickLoop() {
        checkStop();
        if (++ctx().loopBudget > MAX_LOOPS)
            throw new ConsoleError("Stopped after " + MAX_LOOPS + " loop rounds without wait(…) – is it an endless loop?");
    }

    private void execStmt(Stmt s) {
        checkStop();
        switch (s) {
            case Simple sm -> {
                switch (sm.code()) {
                    case "break", "continue" -> throw new LoopSignal(sm.code());
                    case "pass" -> {
                    }
                    default -> exec(sm.code());
                }
            }
            case IfStmt is -> {
                for (int i = 0; i < is.conds().size(); i++) {
                    if (truthy(evaluate(is.conds().get(i)))) {
                        execAll(is.bodies().get(i));
                        return;
                    }
                }
                execAll(is.elseBody());
            }
            case ForStmt fs -> {
                Value it = evaluate(fs.iter());
                List<Value> items;
                if (it instanceof ListV l) items = l.items();
                else if (it instanceof Str st) {
                    items = new ArrayList<>();
                    for (char ch : st.s().toCharArray()) items.add(new Str(String.valueOf(ch)));
                } else throw new ConsoleError("for … in needs a list or range(…), not " + typeName(it) + ".");
                for (Value v : items) {
                    tickLoop();
                    assign(fs.var(), v);
                    try {
                        execAll(fs.body());
                    } catch (LoopSignal sig) {
                        if (sig.word.equals("break")) break;
                    }
                }
            }
            case WhenStmt wh -> {
                // läuft im Hintergrund weiter und reagiert jedes Mal, wenn die Bedingung wahr wird
                if (!ctx().job.trigger) throw new ConsoleError("'when' has to stand on its own, not inside other code.");
                add(new Line(Kind.INFO, "Watching: " + wh.cond() + " · stop to end it", null, null));
                boolean was = false;
                while (true) {
                    boolean now = truthy(evaluate(wh.cond()));
                    if (now && !was) {
                        ctx().loopBudget = 0;
                        execAll(wh.body());
                    }
                    was = now;
                    sleep(0.25);
                }
            }
            case WhileStmt ws -> {
                while (truthy(evaluate(ws.cond()))) {
                    tickLoop();
                    try {
                        execAll(ws.body());
                    } catch (LoopSignal sig) {
                        if (sig.word.equals("break")) break;
                    }
                }
            }
        }
    }

    private void exec(String in) {
        java.util.regex.Matcher am = ASSIGN.matcher(in);
        if (am.matches()) {
            String name = am.group(1), op = am.group(2), rhs = am.group(3);
            String ln = name.toLowerCase(Locale.ROOT);
            if (KEYWORDS.contains(name) || FUNCTIONS.contains(ln) || isCommand(ln))
                throw new ConsoleError("'" + name + "' is already taken by the console.");
            Value v = evaluate(rhs);
            if (op != null) {
                Value old = lookup(name);
                if (old == null) throw new ConsoleError("'" + name + "' doesn't exist yet – write " + name + " = … first.");
                if (op.equals("//")) {
                    Value q = arith(old, v, '/');
                    v = q instanceof Num n ? new Num(Math.floor(n.v()), n.items()) : q;
                } else v = arith(old, v, op.charAt(0));
            }
            assign(name, v);
            return;
        }
        String lower = in.toLowerCase(Locale.ROOT);
        String first = lower.split("\\s+", 2)[0];
        String rest = in.length() > first.length() ? in.substring(first.length()).strip() : "";
        switch (first) {
            case "help" -> help(rest.toLowerCase(Locale.ROOT));
            case "clear", "cls" -> clearLines();
            case "vars" -> listVars();
            case "del" -> {
                Map<String, Value> loc = local();
                boolean removed = isLocal(rest) ? loc != null && loc.remove(rest) != null : vars.remove(rest) != null;
                if (!removed && macros.remove(rest) != null) {
                    saveMacros();
                    info("Deleted macro " + rest + ".");
                    return;
                }
                if (!removed) throw new ConsoleError("There is no variable called '" + rest + "'" + (isLocal(rest) && loc == null ? " (local variables need a world)" : "") + ".");
                info("Deleted " + rest + ".");
                saveVars();
            }
            case "timer" -> timer(rest);
            case "timers" -> listTimers();
            case "reminder" -> reminder(rest);
            case "reminders" -> listReminders();
            case "open" -> {
                if (rest.isEmpty()) throw new ConsoleError("Open what? Try: " + String.join(", ", OPEN_TARGETS));
                String[] p = rest.split("\\s+", 2);
                String err = env.open(p[0].toLowerCase(Locale.ROOT), p.length > 1 ? p[1] : null);
                if (err != null) throw new ConsoleError(err);
            }
            case "world", "worlds" -> {
                if (rest.isEmpty()) {
                    listNames(env.worlds(), "world", "No singleplayer worlds yet.");
                    return;
                }
                String err = env.loadWorld(rest);
                if (err != null) throw new ConsoleError(err);
            }
            case "server", "servers", "join" -> {
                if (rest.isEmpty()) {
                    listNames(env.servers(), "server", "Your server list is empty.");
                    return;
                }
                String err = env.joinServer(rest);
                if (err != null) throw new ConsoleError(err);
            }
            case "calc" -> evaluateAndPrint(rest);
            case "macro", "macros" -> macroCommand(rest);
            case "shot" -> {
                String err = env.open("shot", rest.isEmpty() ? "last" : rest);
                if (err != null) throw new ConsoleError(err);
            }
            case "export" -> {
                StringBuilder b = new StringBuilder();
                for (Line l : snapshot()) {
                    String pre = l.kind() == Kind.INPUT ? ">>> " : l.kind() == Kind.MORE ? "... " : "";
                    b.append(pre).append(l.text()).append(l.note() != null ? "  " + l.note() : "").append('\n');
                }
                String path = env.writeFile("logs/console-" + java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + ".txt", b.toString());
                out(new Line(Kind.RESULT, "Saved the console to " + path, null, path));
            }
            default -> {
                if (macros.containsKey(in)) runMacro(in);
                else evaluateAndPrint(in);
            }
        }
    }

    private void listNames(List<String> names, String cmd, String empty) {
        if (names.isEmpty()) {
            info(empty);
            return;
        }
        for (String n : names) add(new Line(Kind.ROW, "  " + n, null, cmd + " " + n));
        info("Type " + cmd + " <name> to " + (cmd.equals("world") ? "load one" : "join one") + " · Tab completes names");
    }

    // ------------------------------------------------------------------ Makros

    private void defineMacro(List<String> b) {
        String head = b.get(0).strip();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^macro\\s+([A-Za-z_][A-Za-z0-9_]*)\\s*:(.*)$").matcher(head);
        if (!m.matches()) throw new ConsoleError("Write it like: macro check_mats:   (then the lines, indented)");
        String name = m.group(1), inline = m.group(2).strip();
        String ln = name.toLowerCase(Locale.ROOT);
        if (KEYWORDS.contains(name) || FUNCTIONS.contains(ln) || isCommand(ln)) throw new ConsoleError("'" + name + "' is already taken by the console.");
        List<String> body = new ArrayList<>();
        if (!inline.isEmpty()) body.add(inline);
        else {
            if (b.size() < 2) throw new ConsoleError("The macro is empty – indent the lines under macro " + name + ":");
            int base = indentOf(b.get(1));
            for (int i = 1; i < b.size(); i++) {
                String l = b.get(i);
                body.add(l.length() >= base && l.substring(0, base).isBlank() ? l.substring(base) : l.strip());
            }
        }
        parseBlock(body, new int[]{0}, 0); // prüfen, bevor gespeichert wird
        boolean existed = macros.containsKey(name);
        macros.put(name, body);
        saveMacros();
        add(new Line(Kind.RESULT, "Macro " + name + (existed ? " updated" : " saved") + " · run it by typing " + name, null, name));
    }

    private void runMacro(String name) {
        Ctx c = ctx();
        if (++c.depth > 20) throw new ConsoleError("Macros call each other too deep.");
        try {
            execAll(parseBlock(macros.get(name), new int[]{0}, 0));
        } finally {
            c.depth--;
        }
    }

    private void macroCommand(String rest) {
        String[] p = rest.split("\\s+", 2);
        String sub = p[0].toLowerCase(Locale.ROOT);
        if (rest.isEmpty()) {
            if (macros.isEmpty()) {
                add(Line.of(Kind.INFO, "No macros yet. Make one with  macro name:  and indented lines below, then an empty line."));
                return;
            }
            for (Map.Entry<String, List<String>> e : macros.entrySet())
                add(new Line(Kind.ROW, pad(e.getKey(), 18), e.getValue().size() + (e.getValue().size() == 1 ? " line" : " lines") + " · " + e.getValue().get(0).strip(), e.getKey()));
            add(Line.of(Kind.INFO, "Type the name to run one · macro show <name> · macro del <name>"));
            return;
        }
        if (p.length < 2) throw new ConsoleError("To make one: macro " + rest + ":   – or macro show/del <name>");
        String name = p[1].strip();
        if (!macros.containsKey(name)) throw new ConsoleError("There's no macro called '" + name + "'.");
        switch (sub) {
            case "show" -> {
                add(new Line(Kind.MORE, "macro " + name + ":", null, null));
                for (String l : macros.get(name)) add(new Line(Kind.MORE, "    " + l, null, null));
            }
            case "del", "delete" -> {
                macros.remove(name);
                saveMacros();
                add(Line.of(Kind.INFO, "Deleted macro " + name + "."));
            }
            default -> throw new ConsoleError("macro show <name> or macro del <name>");
        }
    }

    private void saveMacros() {
        Map<String, Object> m = new LinkedHashMap<>();
        macros.forEach((k, v) -> m.put(k, new ArrayList<>(v)));
        try {
            env.writeFile("console_macros.json", de.lordmeep.meep.data.Json.write(m));
        } catch (RuntimeException ignored) {
        }
    }

    private void loadMacros() {
        try {
            String t = env.readFile("console_macros.json");
            if (t == null || t.isBlank()) return;
            if (!(de.lordmeep.meep.data.Json.parse(t) instanceof Map<?, ?> m)) return;
            m.forEach((k, v) -> {
                if (v instanceof List<?> l) {
                    List<String> ls = new ArrayList<>();
                    for (Object o : l) ls.add(String.valueOf(o));
                    macros.put(String.valueOf(k), ls);
                }
            });
        } catch (RuntimeException e) {
            add(Line.of(Kind.ERROR, "Couldn't read your macros: " + e.getMessage()));
        }
    }

    // ------------------------------------------------------------------ Makro-Karten (oben rechts, wie die Timer)

    /** Ein bereitgelegtes Makro: wartet auf ▶, läuft, ist fertig – bleibt stehen, bis man es schließt. */
    public static final class MacroCard {
        public enum State { READY, RUNNING, DONE, STOPPED, FAILED }

        public final int id;
        public final String name;
        public volatile State state = State.READY;
        public volatile Job job;
        public volatile long started, ended;
        public volatile String error;
        /** Löschen braucht einen zweiten Klick (bis zu diesem Zeitpunkt). */
        public volatile long confirmDeleteUntil;

        MacroCard(int id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    public final List<MacroCard> cards = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final java.util.concurrent.atomic.AtomicInteger cardIds = new java.util.concurrent.atomic.AtomicInteger();

    /** Makro als Karte bereitlegen (gibt es schon eine, wird sie wieder auf „bereit“ gesetzt). */
    public MacroCard queueMacro(String name) {
        if (!macros.containsKey(name)) throw new ConsoleError("There's no macro called '" + name + "'.");
        MacroCard card = null;
        for (MacroCard c : cards) if (c.name.equals(name)) card = c;
        if (card != null && card.state == MacroCard.State.RUNNING) {
            add(Line.of(Kind.INFO, "Macro " + name + " is already running – see its card top right."));
            return card;
        }
        if (card == null) {
            card = new MacroCard(cardIds.incrementAndGet(), name);
            cards.add(card);
        }
        card.state = MacroCard.State.READY;
        card.error = null;
        card.confirmDeleteUntil = 0;
        add(new Line(Kind.RESULT, "Macro " + name + " is ready", "· press ▶ on its card top right", null));
        return card;
    }

    /** ▶ auf der Karte: Makro starten (Aktionen warten, bis kein Menü mehr offen ist). */
    public void playCard(MacroCard card) {
        if (card.state == MacroCard.State.RUNNING) return;
        if (!macros.containsKey(card.name)) {
            card.state = MacroCard.State.FAILED;
            card.error = "This macro was deleted.";
            version.incrementAndGet();
            return;
        }
        card.state = MacroCard.State.RUNNING;
        card.error = null;
        card.started = System.currentTimeMillis();
        card.confirmDeleteUntil = 0;
        Job job = startJob("macro " + card.name, true, () -> {
            try {
                runMacro(card.name);
                card.state = MacroCard.State.DONE;
            } catch (StopSignal e) {
                card.state = MacroCard.State.STOPPED;
                throw e;
            } catch (LoopSignal e) {
                card.state = MacroCard.State.FAILED;
                card.error = "'" + e.word + "' only works inside a loop.";
                throw e;
            } catch (ConsoleError e) {
                card.state = MacroCard.State.FAILED;
                card.error = e.getMessage();
                throw e;
            } catch (RuntimeException | StackOverflowError e) {
                card.state = MacroCard.State.FAILED;
                card.error = e instanceof StackOverflowError ? "That's nested too deep." : "Something went wrong: " + e.getMessage();
                throw e;
            } finally {
                card.ended = System.currentTimeMillis();
                version.incrementAndGet();
            }
        });
        job.trigger = false; // unabhängig von anderen Eingaben gestartet, aber kein „when“
        job.card = card;
        card.job = job;
        version.incrementAndGet();
    }

    public void stopCard(MacroCard card) {
        Job j = card.job;
        if (j != null && card.state == MacroCard.State.RUNNING) {
            j.stop = true;
            if (j.thread != null) j.thread.interrupt();
        }
    }

    public void closeCard(MacroCard card) {
        stopCard(card);
        cards.remove(card);
        version.incrementAndGet();
    }

    // ------------------------------------------------------------------ Für die Konsolen-Seiten (Variablen, Makros)

    /** Eine Variable für die Liste: Anzeige, Text zum Bearbeiten, Art, Welt (null = global). */
    public record VarRow(String name, String value, String edit, String type, String scopeKey, String scopeName) {}

    public List<VarRow> varRows() {
        List<VarRow> out = new ArrayList<>();
        vars.forEach((k, v) -> out.add(varRow(k, v, null)));
        String here = env.scope();
        List<String> keys = new ArrayList<>(locals.keySet());
        keys.sort((a, b) -> a.equals(here) ? -1 : b.equals(here) ? 1 : scopeNames.getOrDefault(a, a).compareToIgnoreCase(scopeNames.getOrDefault(b, b)));
        for (String k : keys) {
            Map<String, Value> m = locals.get(k);
            if (m != null) new java.util.TreeMap<>(m).forEach((n, v) -> out.add(varRow(n, v, k)));
        }
        return out;
    }

    private VarRow varRow(String name, Value v, String scope) {
        String shown = v instanceof Point p ? fmtPoint(p) + (p.dim() != null ? "  · " + p.dim() : "")
                : v instanceof Num n && n.items() ? fmt(n.v()) + " items" : v instanceof Str st ? "\"" + st.s() + "\"" : text(v);
        return new VarRow(name, shown, editText(v), typeName(v), scope, scope == null ? null : scopeNames.getOrDefault(scope, scope));
    }

    /** Wert so, wie man ihn eintippen würde (zum Bearbeiten). */
    private String editText(Value v) {
        if (v instanceof Num n) return fmt(n.v()).replace(",", "") + (n.items() ? " items" : "");
        if (v instanceof Point p) return p.hasY() ? "pos(" + fmt(p.x()) + ", " + fmt(p.y()) + ", " + fmt(p.z()) + ")" : "pos(" + fmt(p.x()) + ", " + fmt(p.z()) + ")";
        if (v instanceof Str st) return "\"" + st.s() + "\"";
        return text(v);
    }

    /** Neuen Wert aus der Liste übernehmen; Fehlermeldung oder null. */
    /** Ergebnis der Live-Vorschau beim Bearbeiten: gültig + Anzeige, oder Fehlermeldung. */
    public record Preview(boolean ok, String text) {}

    private static final java.util.regex.Pattern ACTIONS =
            java.util.regex.Pattern.compile("(?i)\\b(wait|stop|alert|print)\\s*\\(|\\b(me|my|player)\\s*\\.\\s*\\w+\\s*\\(");
    /** Ein einzelnes = (nicht ==, <=, >=, !=): Zuweisung – die darf die Vorschau nie ausführen. */
    private static final java.util.regex.Pattern SINGLE_EQ = java.util.regex.Pattern.compile("(?<![=!<>])=(?!=)");

    /** Wert ausrechnen, ohne etwas zu speichern oder im Spiel zu tun. Wirft ConsoleError mit lesbarer Meldung. */
    private Value storableValue(String expr) {
        if (expr == null || expr.isBlank()) throw new ConsoleError("Type a value, e.g. 64, \"text\", pos(100, 64, -20) or here.");
        // nur Werte – nichts, was wartet oder etwas im Spiel tut (läuft hier auf dem Spiel-Thread)
        if (ACTIONS.matcher(expr).find()) throw new ConsoleError("Only values here – actions, wait() and print() belong in the console.");
        if (SINGLE_EQ.matcher(expr.replaceAll("\"[^\"]*\"", "")).find()) throw new ConsoleError("Just the value – without  name = .");
        Value v;
        try {
            v = evaluate(expr.strip());
        } catch (ConsoleError e) {
            throw e;
        } catch (RuntimeException e) {
            throw new ConsoleError("That isn't a valid value.");
        } finally {
            ctx.remove();
        }
        if (v == null || v instanceof NoneV || v instanceof PlayerV) throw new ConsoleError("That doesn't give a value you can store.");
        return v;
    }

    /** Live-Vorschau für die Variablen-Liste (läuft bei jedem Tastendruck, ändert nichts). */
    public Preview preview(String expr) {
        try {
            Value v = storableValue(expr);
            String shown = v instanceof Point p ? fmtPoint(p) + (p.dim() != null ? "  · " + p.dim() : "")
                    : v instanceof Num n && n.items() ? fmt(n.v()) + " items" : v instanceof Str st ? "\"" + st.s() + "\"" : text(v);
            return new Preview(true, shown + "  (" + typeName(v) + ")");
        } catch (ConsoleError e) {
            return new Preview(false, e.getMessage());
        } catch (RuntimeException e) {
            return new Preview(false, "That isn't a valid value.");
        }
    }

    /** Neue Variable aus der Liste: Name (mit _ vorne nur für diese Welt) + Wert; Fehlermeldung oder null. */
    public String newVar(String name, String expr) {
        name = name == null ? "" : name.strip();
        if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) return "Names use letters, digits and _ (no spaces), e.g. stacks or _home.";
        String ln = name.toLowerCase(Locale.ROOT);
        if (KEYWORDS.contains(name) || FUNCTIONS.contains(ln) || isCommand(ln)) return "'" + name + "' is already taken by the console.";
        Map<String, Value> target = isLocal(name) ? local() : vars;
        if (target == null) return "Names starting with _ belong to a world or server – you're in a menu.";
        if (target.containsKey(name)) return "There's already a variable called " + name + ".";
        Value v;
        try {
            v = storableValue(expr);
        } catch (ConsoleError e) {
            return e.getMessage();
        }
        target.put(name, v);
        saveVars();
        version.incrementAndGet();
        return null;
    }

    /** Makro-Code prüfen, ohne zu speichern; Fehlermeldung oder null. */
    public String checkMacro(String code) {
        List<String> body = new ArrayList<>();
        for (String l : code.replace("\t", "    ").split("\n", -1)) body.add(l.stripTrailing());
        while (!body.isEmpty() && body.get(body.size() - 1).isBlank()) body.remove(body.size() - 1);
        while (!body.isEmpty() && body.get(0).isBlank()) body.remove(0);
        if (body.isEmpty()) return "The macro is empty.";
        try {
            parseBlock(body, new int[]{0}, 0);
            return null;
        } catch (ConsoleError e) {
            return e.getMessage();
        } catch (RuntimeException e) {
            return "The code has a mistake: " + e.getMessage();
        }
    }

    /** Tut dieses Makro – oder ein Makro, das es aufruft – etwas im Spiel? */
    private boolean macroActs(String name, java.util.Set<String> seen) {
        List<String> code = macros.get(name);
        if (code == null || !seen.add(name)) return false;
        if (usesActions(code)) return true;
        for (String l : code)
            for (String other : macros.keySet())
                if (!seen.contains(other) && java.util.regex.Pattern.compile("(?<![\\w.])" + java.util.regex.Pattern.quote(other) + "(?![\\w])").matcher(l).find()
                        && macroActs(other, seen)) return true;
        return false;
    }

    /** Tut das Makro etwas im Spiel (me./my./player.…)? Dann geht es nur im Singleplayer. */
    public static boolean usesActions(List<String> code) {
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("\\b(me|my|player)\\s*\\.\\s*\\w+\\s*\\(");
        for (String l : code) if (p.matcher(l).find()) return true;
        return false;
    }

    public String editVar(String scopeKey, String name, String expr) {
        Value v;
        try {
            v = storableValue(expr);
        } catch (ConsoleError e) {
            return e.getMessage();
        }
        Map<String, Value> target = scopeKey == null ? vars : locals.get(scopeKey);
        if (target == null) return "That world/server isn't known anymore.";
        Value old = target.get(name);
        // pos(…) setzt die Dimension, in der du gerade bist – beim Bearbeiten die alte behalten
        if (v instanceof Point np && old instanceof Point op && expr.strip().toLowerCase(Locale.ROOT).startsWith("pos("))
            v = new Point(np.x(), np.y(), np.z(), op.dim());
        target.put(name, v);
        saveVars();
        version.incrementAndGet();
        return null;
    }

    public void deleteVar(String scopeKey, String name) {
        Map<String, Value> target = scopeKey == null ? vars : locals.get(scopeKey);
        if (target != null && target.remove(name) != null) {
            saveVars();
            version.incrementAndGet();
        }
    }

    /** Makro speichern (auch umbenennen); Fehlermeldung oder null. */
    public String saveMacro(String oldName, String name, String code) {
        name = name == null ? "" : name.strip();
        if (!name.matches("[A-Za-z_][A-Za-z0-9_]*")) return "Names use letters, digits and _ (no spaces), e.g. check_mats.";
        String ln = name.toLowerCase(Locale.ROOT);
        if (KEYWORDS.contains(name) || FUNCTIONS.contains(ln) || isCommand(ln)) return "'" + name + "' is already taken by the console.";
        if (!name.equals(oldName) && macros.containsKey(name)) return "There's already a macro called " + name + ".";
        List<String> body = new ArrayList<>();
        for (String l : code.replace("\t", "    ").split("\n", -1)) body.add(l.stripTrailing());
        while (!body.isEmpty() && body.get(body.size() - 1).isBlank()) body.remove(body.size() - 1);
        while (!body.isEmpty() && body.get(0).isBlank()) body.remove(0);
        if (body.isEmpty()) return "The macro is empty.";
        try {
            parseBlock(body, new int[]{0}, 0);
        } catch (ConsoleError e) {
            return e.getMessage();
        } catch (RuntimeException e) {
            return "The code has a mistake: " + e.getMessage();
        }
        if (oldName != null && !oldName.equals(name)) {
            macros.remove(oldName);
            for (MacroCard c : cards) if (c.name.equals(oldName) && c.state != MacroCard.State.RUNNING) cards.remove(c);
        }
        macros.put(name, body);
        saveMacros();
        version.incrementAndGet();
        return null;
    }

    public void deleteMacro(String name) {
        if (macros.remove(name) == null) return;
        saveMacros();
        for (MacroCard c : cards) if (c.name.equals(name)) closeCard(c);
        version.incrementAndGet();
    }

    // ------------------------------------------------------------------ Variablen (global + je Welt)

    /** Lokale Variablen der aktuellen Welt (null im Menü). */
    Map<String, Value> local() {
        String sc = env.scope();
        if (sc == null) return null;
        String n = env.scopeName();
        if (n != null) scopeNames.put(sc, n);
        return locals.computeIfAbsent(sc, k -> new LinkedHashMap<>());
    }

    /** Namen mit _ vorne gelten nur in der aktuellen Welt / auf dem aktuellen Server. */
    static boolean isLocal(String name) {
        return name.startsWith("_");
    }

    Value lookup(String name) {
        if (isLocal(name)) {
            Map<String, Value> loc = local();
            if (loc == null) throw new ConsoleError("'" + name + "' is a local variable (starts with _) – those only exist in a world or on a server.");
            return loc.get(name);
        }
        return vars.get(name);
    }

    List<String> varNames() {
        List<String> out = new ArrayList<>();
        Map<String, Value> loc = local();
        if (loc != null) out.addAll(loc.keySet());
        for (String v : vars.keySet()) if (!out.contains(v)) out.add(v);
        return out;
    }

    /** name = Wert: global, oder mit _ vorne nur für diese Welt / diesen Server. */
    private void assign(String name, Value v) {
        if (isLocal(name)) {
            Map<String, Value> loc = local();
            if (loc == null) throw new ConsoleError("Variables starting with _ belong to a world or server – you're in a menu.");
            boolean isNew = !loc.containsKey(name);
            loc.put(name, v);
            if (isNew) info(name + " saved for " + env.scopeName() + " only");
        } else {
            vars.put(name, v);
        }
        saveVars();
    }

    private static Map<String, Object> valueJson(Value v) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (v instanceof Num n) {
            m.put("n", n.v());
            if (n.items()) m.put("items", true);
        } else if (v instanceof Point p) {
            m.put("x", p.x());
            if (p.hasY()) m.put("y", p.y());
            m.put("z", p.z());
            if (p.dim() != null) m.put("dim", p.dim());
        } else if (v instanceof Str st) {
            m.put("s", st.s());
        } else if (v instanceof Bool b) {
            m.put("b", b.b());
        }
        return m;
    }

    private static Value valueFrom(Object o) {
        if (!(o instanceof Map<?, ?> m)) return null;
        if (m.get("s") instanceof String st) return new Str(st);
        if (m.get("b") instanceof Boolean b) return new Bool(b);
        if (m.get("n") instanceof Number n) return new Num(n.doubleValue(), Boolean.TRUE.equals(m.get("items")));
        if (m.get("x") instanceof Number x && m.get("z") instanceof Number z)
            return new Point(x.doubleValue(), m.get("y") instanceof Number y ? y.doubleValue() : Double.NaN, z.doubleValue(),
                    m.get("dim") instanceof String d ? d : null);
        return null;
    }

    private void saveVars() {
        Ctx c = ctx.get();
        if (c != null && c.job != null && Thread.currentThread() == c.job.thread) {
            // im Skript: am Ende einmal speichern statt bei jeder Zuweisung
            c.varsDirty = true;
            return;
        }
        Map<String, Object> root = new LinkedHashMap<>();
        Map<String, Object> g = new LinkedHashMap<>();
        vars.forEach((k, v) -> g.put(k, valueJson(v)));
        root.put("global", g);
        Map<String, Object> sc = new LinkedHashMap<>();
        locals.forEach((scope, map) -> {
            if (map.isEmpty()) return;
            Map<String, Object> e = new LinkedHashMap<>();
            e.put("name", scopeNames.getOrDefault(scope, scope));
            Map<String, Object> vs = new LinkedHashMap<>();
            map.forEach((k, v) -> vs.put(k, valueJson(v)));
            e.put("vars", vs);
            sc.put(scope, e);
        });
        root.put("worlds", sc);
        try {
            env.saveVars(de.lordmeep.meep.data.Json.write(root));
        } catch (RuntimeException ignored) {
        }
    }

    @SuppressWarnings("unchecked")
    private void loadVars() {
        try {
            String json = env.loadVars();
            if (json == null || json.isBlank()) return;
            if (!(de.lordmeep.meep.data.Json.parse(json) instanceof Map<?, ?> root)) return;
            if (root.get("global") instanceof Map<?, ?> g) g.forEach((k, v) -> {
                Value val = valueFrom(v);
                if (val != null) vars.put(String.valueOf(k), val);
            });
            if (root.get("worlds") instanceof Map<?, ?> w) w.forEach((scope, e) -> {
                if (!(e instanceof Map<?, ?> em)) return;
                Map<String, Value> map = new LinkedHashMap<>();
                if (em.get("vars") instanceof Map<?, ?> vs) vs.forEach((k, v) -> {
                    Value val = valueFrom(v);
                    if (val != null) map.put(String.valueOf(k), val);
                });
                // ältere Speicherstände: lokale Namen bekommen das _ davor
                Map<String, Value> fixed = new LinkedHashMap<>();
                map.forEach((k, v) -> fixed.put(isLocal(k) ? k : "_" + k, v));
                locals.put(String.valueOf(scope), fixed);
                if (em.get("name") instanceof String n) scopeNames.put(String.valueOf(scope), n);
            });
        } catch (RuntimeException e) {
            add(Line.of(Kind.ERROR, "Couldn't read your saved variables: " + e.getMessage()));
        }
    }

    private static boolean isCommand(String w) {
        for (Command c : COMMANDS) if (c.name().split(" ")[0].equals(w)) return true;
        return false;
    }


    private void info(String s) {
        add(Line.of(Kind.INFO, s));
    }

    // ------------------------------------------------------------------ Rechnen

    private void evaluateAndPrint(String expr) {
        if (expr.isBlank()) throw new ConsoleError("Nothing to calculate.");
        String target = null;
        int arrow = indexOutsideQuotes(expr, "->");
        if (arrow >= 0) {
            target = expr.substring(arrow + 2).strip().toLowerCase(Locale.ROOT);
            expr = expr.substring(0, arrow);
        }
        Value v = evaluate(expr);
        Parser p = ctx().lastParser;
        if (v == NoneV.NONE && target == null) {
            // wie Python: Aufrufe ohne Rückgabe (print, wait, me.attack() …) zeigen nichts; get…/Attribute zeigen None
            String e = expr.strip();
            if (e.toLowerCase(Locale.ROOT).startsWith("get") || !e.endsWith(")")) out(new Line(Kind.RESULT, "None", null, "None"));
            return;
        }
        if (target != null) {
            print(convert(v, target));
            return;
        }
        // Koordinate aus Zahlen in nether(…)/overworld(…): gleich auch die andere Dimension zeigen
        if (v instanceof Point pt && p.literalDim != null) {
            String other = pt.dim().equals("nether") ? "overworld" : "nether";
            Point o = (Point) convert(pt, other);
            out(new Line(Kind.RESULT, pt.dim() + " " + fmtPoint(pt), "→ " + other + " " + fmtPoint(o), fmtPoint(o)));
            return;
        }
        print(v);
    }

    Value evaluate(String expr) {
        checkStop();
        Parser p = new Parser(expr);
        ctx().lastParser = p;
        Value v = p.parseAll();
        return v;
    }

    private void print(Value v) {
        if (v instanceof Num n) {
            if (n.items() && Math.abs(n.v()) >= 64) {
                out(new Line(Kind.RESULT, fmt(n.v()) + " items", "= " + breakdown(n.v()), fmt(n.v())));
            } else {
                out(new Line(Kind.RESULT, fmt(n.v()) + (n.items() ? " items" : ""), null, fmt(n.v())));
            }
        } else if (v instanceof Point pt) {
            String note = null;
            double[] pos = env.position();
            if (pos != null && pt.dim() != null && !pt.dim().equals(env.dimension())) {
                note = "(you: " + fmt(Math.floor(pos[0])) + " " + fmt(Math.floor(pos[1])) + " " + fmt(Math.floor(pos[2])) + " in the " + cap(env.dimension()) + ")";
            }
            out(new Line(Kind.RESULT, fmtPoint(pt), note, fmtPoint(pt).replace("x ", "").replace("y ", "").replace("z ", "")));
        } else if (v instanceof Str st) {
            out(new Line(Kind.RESULT, "'" + st.s() + "'", null, st.s()));
        } else if (v instanceof Bool || v instanceof ListV) {
            out(new Line(Kind.RESULT, text(v), null, text(v)));
        }
    }

    private Value convert(Value v, String target) {
        switch (target) {
            case "overworld", "ow", "nether", "end" -> {
                if (!(v instanceof Point pt)) throw new ConsoleError("Only coordinates can go to the " + target + ".");
                String to = target.equals("ow") ? "overworld" : target;
                String from = pt.dim() == null ? (env.dimension() == null ? "overworld" : env.dimension()) : pt.dim();
                double f = 1;
                if (from.equals("overworld") && to.equals("nether")) f = 1 / 8.0;
                else if (from.equals("nether") && to.equals("overworld")) f = 8;
                else if (to.equals("end") || from.equals("end")) throw new ConsoleError("The End doesn't scale coordinates.");
                double nx = f < 1 ? Math.floor(pt.x() * f) : pt.x() * f, nz = f < 1 ? Math.floor(pt.z() * f) : pt.z() * f;
                return new Point(nx, pt.y(), nz, to);
            }
            case "items", "stacks", "stack", "sb", "shulkers", "shulker", "dc", "chests", "chest" -> {
                if (!(v instanceof Num n)) throw new ConsoleError("Only amounts can be turned into " + target + ".");
                double per = UNITS.get(target);
                String unit = target.equals("dc") ? "double chests" : target.equals("sb") ? "shulkers" : target.endsWith("s") ? target : target + "s";
                double whole = Math.floor(n.v() / per);
                double rest = n.v() - whole * per;
                String t = fmt(n.v() / per) + " " + unit;
                out(new Line(Kind.RESULT, t, rest > 0 && per > 1 ? "= " + fmt(whole) + " " + unit + " + " + breakdown(rest) : null, fmt(n.v() / per)));
                return null;
            }
            default -> throw new ConsoleError("Can't convert to '" + target + "'. Try overworld, nether, stacks, sb or dc.");
        }
    }

    private void print(Object o) {
        if (o instanceof Value v) print(v);
    }

    /** 5504 → "3 shulkers + 5 stacks"; 1300 → "20 stacks + 20 items". */
    static String breakdown(double total) {
        long n = Math.round(Math.abs(total));
        long sb = n / 1728, st = (n % 1728) / 64, it = n % 64;
        List<String> parts = new ArrayList<>();
        if (sb > 0) parts.add(sb + (sb == 1 ? " shulker" : " shulkers"));
        if (st > 0) parts.add(st + (st == 1 ? " stack" : " stacks"));
        if (it > 0 || parts.isEmpty()) parts.add(it + (it == 1 ? " item" : " items"));
        return String.join(" + ", parts);
    }

    public static String fmt(double v) {
        if (Double.isNaN(v)) return "NaN";
        if (Double.isInfinite(v)) return v > 0 ? "∞" : "-∞";
        if (v == Math.rint(v) && Math.abs(v) < 1e15) return Long.toString((long) v);
        String s = String.format(Locale.ROOT, "%.4f", v);
        s = s.replaceAll("0+$", "").replaceAll("\\.$", "");
        return s;
    }

    static String fmtPoint(Point p) {
        return p.hasY() ? "x " + fmt(p.x()) + "  y " + fmt(p.y()) + "  z " + fmt(p.z()) : fmt(p.x()) + " / " + fmt(p.z());
    }

    private static String cap(String s) {
        return s == null || s.isEmpty() ? "" : s.substring(0, 1).toUpperCase(Locale.ROOT) + s.substring(1);
    }

    // ------------------------------------------------------------------ Parser

    private final class Parser {
        final String src;
        int pos;
        String literalDim;

        Parser(String src) {
            this.src = src;
        }

        Value parseAll() {
            Value v = ternary();
            skip();
            if (pos < src.length()) throw new ConsoleError("I don't understand '" + src.substring(pos).strip() + "'.");
            return v;
        }

        void skip() {
            while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) pos++;
        }

        boolean eat(char c) {
            skip();
            if (pos < src.length() && src.charAt(pos) == c) {
                pos++;
                return true;
            }
            return false;
        }

        boolean eat(String s) {
            skip();
            if (src.startsWith(s, pos)) {
                pos += s.length();
                return true;
            }
            return false;
        }

        char peek() {
            skip();
            return pos < src.length() ? src.charAt(pos) : 0;
        }

        /** Schlüsselwort (ganzes Wort) als Nächstes? Dann verbrauchen. */
        boolean word(String w) {
            skip();
            if (!src.startsWith(w, pos)) return false;
            int e = pos + w.length();
            if (e < src.length() && (Character.isLetterOrDigit(src.charAt(e)) || src.charAt(e) == '_')) return false;
            pos = e;
            return true;
        }

        Value ternary() {
            Value v = orExpr();
            int save = pos;
            if (word("if")) {
                Value cond = orExpr();
                if (!word("else")) {
                    pos = save;
                    throw new ConsoleError("'… if …' needs an 'else' part.");
                }
                Value other = ternary();
                return truthy(cond) ? v : other;
            }
            return v;
        }

        Value orExpr() {
            Value v = andExpr();
            while (word("or")) {
                Value r = andExpr();
                v = truthy(v) ? v : r;
            }
            return v;
        }

        Value andExpr() {
            Value v = notExpr();
            while (word("and")) {
                Value r = notExpr();
                v = truthy(v) ? r : v;
            }
            return v;
        }

        Value notExpr() {
            if (word("not")) return new Bool(!truthy(notExpr()));
            return comparison();
        }

        Value comparison() {
            Value left = sum();
            Value result = null;
            while (true) {
                String op = null;
                int save = pos;
                if (eat("==")) op = "==";
                else if (eat("!=")) op = "!=";
                else if (eat("<=")) op = "<=";
                else if (eat(">=")) op = ">=";
                else if (peek() == '<') {
                    pos++;
                    op = "<";
                } else if (peek() == '>') {
                    pos++;
                    op = ">";
                } else if (word("in")) op = "in";
                else if (word("not")) {
                    if (word("in")) op = "not in";
                    else {
                        pos = save;
                        break;
                    }
                }
                if (op == null) break;
                Value right = sum();
                boolean ok = compare(left, right, op);
                result = result == null ? new Bool(ok) : new Bool(((Bool) result).b() && ok);
                left = right;
            }
            return result == null ? left : result;
        }

        Value sum() {
            Value v = product();
            while (true) {
                char c = peek();
                if (c == '+' || c == '-') {
                    if (c == '-' && pos + 1 < src.length() && src.charAt(pos + 1) == '>') return v; // Pfeil
                    pos++;
                    v = arith(v, product(), c);
                } else return v;
            }
        }

        Value product() {
            Value v = unary();
            while (true) {
                char c = peek();
                if (c == '*' && pos + 1 < src.length() && src.charAt(pos + 1) == '*') return v; // Potenz
                if (c == '/' && pos + 1 < src.length() && src.charAt(pos + 1) == '/') {
                    pos += 2;
                    Value r = unary();
                    Value q = arith(v, r, '/');
                    v = q instanceof Num n ? new Num(Math.floor(n.v()), n.items()) : q;
                } else if (c == '*' || c == '/' || c == '%' || c == '×' || c == '÷') {
                    pos++;
                    v = arith(v, unary(), c == '×' ? '*' : c == '÷' ? '/' : c);
                } else return v;
            }
        }

        Value unary() {
            if (peek() == '-' && !(pos + 1 < src.length() && src.charAt(pos + 1) == '>')) {
                pos++;
                Value v = unary();
                if (v instanceof Num n) return new Num(-n.v(), n.items());
                if (v instanceof Point p) return new Point(-p.x(), -p.y(), -p.z(), p.dim());
                throw new ConsoleError("Can't make " + typeName(v) + " negative.");
            }
            if (eat('+')) return unary();
            return power();
        }

        Value power() {
            Value b = postfix();
            if (eat("**") || eat('^')) {
                Value e = unary();
                return new Num(Math.pow(num(b), num(e)), false);
            }
            return b;
        }

        /** Zahl, gefolgt von einer Einheit: 20 stacks, 3 sb. Dazu Listen-Index: liste[0]. */
        Value postfix() {
            Value v = primary();
            while (true) {
                int save = pos;
                skip();
                if (pos < src.length() && src.charAt(pos) == '[' && v instanceof ListV l) {
                    pos++;
                    int i = (int) num(ternary());
                    if (!eat(']')) throw new ConsoleError("A ']' is missing.");
                    if (i < 0) i += l.items().size();
                    if (i < 0 || i >= l.items().size()) throw new ConsoleError("The list has no element " + i + ".");
                    v = l.items().get(i);
                    continue;
                }
                if (pos + 1 < src.length() && src.charAt(pos) == '.' && (Character.isLetter(src.charAt(pos + 1)) || src.charAt(pos + 1) == '_')
                        && (v instanceof PlayerV || v instanceof Point)) {
                    pos++;
                    String attr = ident().toLowerCase(Locale.ROOT);
                    if (peek() == '(') {
                        pos++;
                        v = method(v, attr, argText().strip());
                    } else v = attribute(v, attr);
                    continue;
                }
                String w = ident();
                if (w != null && UNITS.containsKey(w.toLowerCase(Locale.ROOT)) && v instanceof Num n) {
                    v = new Num(n.v() * UNITS.get(w.toLowerCase(Locale.ROOT)), true);
                } else {
                    pos = save;
                    return v;
                }
            }
        }

        String ident() {
            int s = pos;
            if (pos < src.length() && (Character.isLetter(src.charAt(pos)) || src.charAt(pos) == '_')) {
                pos++;
                while (pos < src.length() && (Character.isLetterOrDigit(src.charAt(pos)) || src.charAt(pos) == '_')) pos++;
                return src.substring(s, pos);
            }
            return null;
        }

        Value primary() {
            skip();
            if (pos >= src.length()) throw new ConsoleError("The calculation ends too early.");
            char c = src.charAt(pos);
            if (c == '(') {
                pos++;
                Value v = ternary();
                if (!eat(')')) throw new ConsoleError("A ')' is missing.");
                return v;
            }
            if (c == '"' || c == '\'') {
                int end = src.indexOf(c, pos + 1);
                if (end < 0) throw new ConsoleError("A closing " + c + " is missing.");
                String t = src.substring(pos + 1, end);
                pos = end + 1;
                return new Str(t);
            }
            if (c == '[') {
                pos++;
                List<Value> items = new ArrayList<>();
                if (!eat(']')) {
                    do {
                        items.add(ternary());
                    } while (eat(','));
                    if (!eat(']')) throw new ConsoleError("A ']' is missing.");
                }
                return new ListV(items);
            }
            if (Character.isDigit(c) || c == '.') return new Num(number(), false);
            String w = ident();
            if (w == null) throw new ConsoleError("Unexpected '" + c + "'.");
            String lw = w.toLowerCase(Locale.ROOT);
            switch (w) {
                case "True" -> {
                    return new Bool(true);
                }
                case "False" -> {
                    return new Bool(false);
                }
                case "None" -> {
                    return NoneV.NONE;
                }
                default -> {
                }
            }
            if (KEYWORDS.contains(w)) throw new ConsoleError("'" + w + "' can't stand here.");
            if (peek() == '(' && FUNCTIONS.contains(lw)) {
                pos++;
                return call(lw);
            }
            Value var = lookup(w);
            if (var != null) return var;
            switch (lw) {
                case "here" -> {
                    double[] p = needPos();
                    return new Point(Math.floor(p[0]), Math.floor(p[1]), Math.floor(p[2]), env.dimension());
                }
                case "x" -> {
                    return new Num(Math.floor(needPos()[0]), false);
                }
                case "y" -> {
                    return new Num(Math.floor(needPos()[1]), false);
                }
                case "z" -> {
                    return new Num(Math.floor(needPos()[2]), false);
                }
                case "me", "my", "player" -> {
                    return PlayerV.ME;
                }
                case "target" -> {
                    Object t = query("target", null, null);
                    if (!(t instanceof double[] d)) return NoneV.NONE;
                    return new Point(d[0], d[1], d[2], env.dimension());
                }
                case "dim" -> {
                    String d = env.dimension();
                    if (d == null) throw new ConsoleError("You're not in a world right now.");
                    return new Str(d);
                }
                case "pi" -> {
                    return new Num(Math.PI, false);
                }
                default -> {
                }
            }
            String best = suggestName(w);
            if (UNITS.containsKey(lw) && best == null) throw new ConsoleError("'" + w + "' needs a number in front, like 3 " + lw + ".");
            throw new ConsoleError("unknown name '" + w + "'" + (best != null ? " – did you mean " + best + "?" : ""));
        }

        double number() {
            int s = pos;
            while (pos < src.length() && (Character.isDigit(src.charAt(pos)) || src.charAt(pos) == '.' || src.charAt(pos) == '_')) pos++;
            if (pos < src.length() && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E') && pos + 1 < src.length()
                    && (Character.isDigit(src.charAt(pos + 1)) || src.charAt(pos + 1) == '-')) {
                pos += 2;
                while (pos < src.length() && Character.isDigit(src.charAt(pos))) pos++;
            }
            String t = src.substring(s, pos).replace("_", "");
            double mul = 1;
            if (pos < src.length() && (src.charAt(pos) == 'k' || src.charAt(pos) == 'K')
                    && (pos + 1 >= src.length() || !Character.isLetterOrDigit(src.charAt(pos + 1)))) {
                pos++;
                mul = 1000;
            }
            try {
                return Double.parseDouble(t) * mul;
            } catch (NumberFormatException e) {
                throw new ConsoleError("'" + t + "' isn't a number.");
            }
        }

        double[] needPos() {
            double[] p = env.position();
            if (p == null) throw new ConsoleError("You're not in a world right now.");
            return p;
        }

        /** Inhalt bis zur passenden ')' (pos steht hinter '('), Texte in Anführungszeichen werden übersprungen. */
        String argText() {
            int depth = 1, s = pos;
            char quote = 0;
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if (quote != 0) {
                    if (c == quote) quote = 0;
                } else if (c == '"' || c == '\'') quote = c;
                else if (c == '(' || c == '[') depth++;
                else if ((c == ')' || c == ']') && --depth == 0) {
                    String t = src.substring(s, pos);
                    pos++;
                    return t;
                }
                pos++;
            }
            throw new ConsoleError("A ')' is missing.");
        }

        List<Value> args(String text) {
            List<Value> out = new ArrayList<>();
            for (String part : splitTop(text, ',')) out.add(sub(part));
            return out;
        }

        Value call(String fn) {
            return callWith(fn, argText());
        }

        Value callWith(String fn, String args) {
            switch (fn) {
                case "nether", "overworld" -> {
                    Point lit = pointLiteral(args);
                    if (lit != null) {
                        literalDim = fn;
                        return new Point(lit.x(), lit.y(), lit.z(), fn);
                    }
                    Value v = sub(args);
                    if (!(v instanceof Point pt)) throw new ConsoleError(fn + "(…) needs coordinates, like " + fn + "(100 / -200) or " + fn + "(here).");
                    return convert(pt, fn);
                }
                case "dist" -> {
                    List<String> parts = splitTop(args, ',');
                    if (parts.size() == 1) {
                        Point b = point(parts.get(0));
                        double[] p = needPos();
                        return new Num(round2(distance(new Point(p[0], p[1], p[2], null), b)), false);
                    }
                    if (parts.size() != 2) throw new ConsoleError("dist needs two points, like dist(here, 100 64 -200).");
                    return new Num(round2(distance(point(parts.get(0)), point(parts.get(1)))), false);
                }
                case "pos" -> {
                    // ohne Angabe: die Dimension, in der du gerade bist
                    String d = env.dimension();
                    Point lit = pointLiteral(args);
                    if (lit != null) return new Point(lit.x(), lit.y(), lit.z(), d);
                    List<Value> a = args(args);
                    if (a.size() == 3) return new Point(num(a.get(0)), num(a.get(1)), num(a.get(2)), d);
                    if (a.size() == 2) return new Point(num(a.get(0)), Double.NaN, num(a.get(1)), d);
                    throw new ConsoleError("pos needs x y z or x z.");
                }
                case "getx", "gety", "getz", "getdim", "getchunk", "getregion", "getdirection", "getbiome", "getblock", "getfacing", "getyaw",
                     "getpitch", "gethealth", "getfood", "getlevel", "getheld", "getcount", "gettime", "getday", "getweather", "getworld",
                     "getplayers", "getping", "getlight", "getskylight", "getfreeslots", "getslot", "getentities", "getfps", "getmemory", "getmods",
                     "getshaders" -> {
                    return getter(fn, args.strip());
                }
                case "wait" -> {
                    List<Value> a = args(args);
                    if (a.size() != 1) throw new ConsoleError("wait needs seconds, e.g. wait(2) or wait(0.5).");
                    sleep(num(a.get(0)));
                    return NoneV.NONE;
                }
                case "stop" -> throw new StopSignal();
                case "alert" -> {
                    StringBuilder b = new StringBuilder();
                    for (Value v : args(args)) {
                        if (!b.isEmpty()) b.append(' ');
                        b.append(text(v));
                    }
                    String t = b.isEmpty() ? "Done!" : b.toString();
                    env.alert(t);
                    out(new Line(Kind.TEXT, "🔔 " + t, null, t, 0xfbbf24));
                    return NoneV.NONE;
                }
                case "offset" -> {
                    List<String> parts = splitTop(args, ',');
                    if (parts.size() != 4 && parts.size() != 3)
                        throw new ConsoleError("offset needs a position and dx, dy, dz – e.g. offset(here, 0, 0, 16).");
                    Point p = point(parts.get(0));
                    double dx = num(sub(parts.get(1))), dy = parts.size() == 4 ? num(sub(parts.get(2))) : 0, dz = num(sub(parts.get(parts.size() - 1)));
                    return new Point(p.x() + dx, p.hasY() ? p.y() + dy : Double.NaN, p.z() + dz, p.dim());
                }
                case "has" -> {
                    Value v = sub(args);
                    if (!(v instanceof Str item)) throw new ConsoleError("Write the item in quotes, e.g. has(\"diamond_pickaxe\").");
                    Object r = query("count", null, item.s().strip().toLowerCase(Locale.ROOT).replace(' ', '_'));
                    return new Bool(r instanceof Number n && n.doubleValue() > 0);
                }
                case "now" -> {
                    return new Num(System.currentTimeMillis() / 1000.0, false);
                }
                case "uptime" -> {
                    return new Num(Math.round(java.lang.management.ManagementFactory.getRuntimeMXBean().getUptime() / 100.0) / 10.0, false);
                }
                case "clock" -> {
                    return new Str(java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")));
                }
                case "timeleft" -> {
                    Value v = args.isBlank() ? new Str("") : sub(args);
                    TimerManager.Timer t = env.timers().find(v instanceof Str st ? st.s() : text(v));
                    if (t == null) return NoneV.NONE;
                    return new Num(Math.ceil(t.remaining() / 1000.0), false);
                }
                case "print" -> {
                    StringBuilder b = new StringBuilder();
                    int color = 0;
                    for (String part : splitTop(args, ',')) {
                        java.util.regex.Matcher cm = java.util.regex.Pattern.compile("^\\s*color\\s*=\\s*(.+)$").matcher(part);
                        if (cm.matches()) {
                            String c = text(sub(cm.group(1))).strip().toLowerCase(Locale.ROOT);
                            Integer col = COLORS.get(c);
                            if (col == null) throw new ConsoleError("Unknown color '" + c + "'. Try: " + String.join(", ", new java.util.TreeSet<>(COLORS.keySet())));
                            color = col;
                            continue;
                        }
                        if (!b.isEmpty()) b.append(' ');
                        b.append(text(sub(part)));
                    }
                    out(new Line(Kind.TEXT, b.toString(), null, b.toString(), color));
                    return NoneV.NONE;
                }
                case "range" -> {
                    List<Value> a = args(args);
                    if (a.isEmpty() || a.size() > 3) throw new ConsoleError("range takes 1 to 3 numbers: range(10), range(0, 64, 8).");
                    double start = a.size() == 1 ? 0 : num(a.get(0)), stop = num(a.get(a.size() == 1 ? 0 : 1)), step = a.size() == 3 ? num(a.get(2)) : 1;
                    if (step == 0) throw new ConsoleError("range can't step by 0.");
                    List<Value> items = new ArrayList<>();
                    for (double d = start; step > 0 ? d < stop : d > stop; d += step) {
                        if (items.size() >= 100_000) throw new ConsoleError("That range is too big (over 100,000 numbers).");
                        items.add(new Num(d, false));
                    }
                    return new ListV(items);
                }
                case "len" -> {
                    Value v = sub(args);
                    if (v instanceof ListV l) return new Num(l.items().size(), false);
                    if (v instanceof Str s) return new Num(s.s().length(), false);
                    throw new ConsoleError("len needs a list or text.");
                }
                case "str" -> {
                    return new Str(text(sub(args)));
                }
                case "int", "float" -> {
                    Value v = sub(args);
                    double d;
                    if (v instanceof Str s) {
                        try {
                            d = Double.parseDouble(s.s().strip());
                        } catch (NumberFormatException e) {
                            throw new ConsoleError("'" + s.s() + "' isn't a number.");
                        }
                    } else d = num(v);
                    return new Num(fn.equals("int") ? (d < 0 ? Math.ceil(d) : Math.floor(d)) : d, false);
                }
                default -> {
                    List<Value> a = args(args);
                    // min/max/sum auch über eine Liste
                    if (a.size() == 1 && a.get(0) instanceof ListV l && (fn.equals("min") || fn.equals("max") || fn.equals("sum"))) a = l.items();
                    if (a.isEmpty()) throw new ConsoleError(fn + "() needs a number.");
                    double[] d = new double[a.size()];
                    for (int i = 0; i < d.length; i++) d[i] = num(a.get(i));
                    double r = switch (fn) {
                        case "sqrt" -> Math.sqrt(d[0]);
                        case "round" -> d.length > 1 ? Math.round(d[0] * Math.pow(10, d[1])) / Math.pow(10, d[1]) : Math.round(d[0]);
                        case "floor" -> Math.floor(d[0]);
                        case "ceil" -> Math.ceil(d[0]);
                        case "abs" -> Math.abs(d[0]);
                        case "min" -> {
                            double m = d[0];
                            for (double x : d) m = Math.min(m, x);
                            yield m;
                        }
                        case "max" -> {
                            double m = d[0];
                            for (double x : d) m = Math.max(m, x);
                            yield m;
                        }
                        case "sum" -> {
                            double m = 0;
                            for (double x : d) m += x;
                            yield m;
                        }
                        default -> throw new ConsoleError("Unknown function " + fn + ".");
                    };
                    return new Num(r, false);
                }
            }
        }

        Value attribute(Value v, String a) {
            if (v instanceof Point p) {
                return switch (a) {
                    case "x" -> new Num(p.x(), false);
                    case "y" -> p.hasY() ? new Num(p.y(), false) : NoneV.NONE;
                    case "z" -> new Num(p.z(), false);
                    case "dim" -> p.dim() == null ? NoneV.NONE : new Str(p.dim());
                    case "chunk" -> new Point(Math.floor(p.x() / 16), Double.NaN, Math.floor(p.z() / 16), null);
                    default -> throw new ConsoleError("Positions have .x .y .z .dim .chunk – not ." + a + ".");
                };
            }
            needPos();
            return switch (a) {
                case "hp", "health" -> getter("gethealth", "");
                case "food", "hunger" -> getter("getfood", "");
                case "level", "xp" -> getter("getlevel", "");
                case "pos", "position" -> posArg("");
                case "x" -> getter("getx", "");
                case "y" -> getter("gety", "");
                case "z" -> getter("getz", "");
                case "dim" -> getter("getdim", "");
                case "yaw" -> getter("getyaw", "");
                case "pitch" -> getter("getpitch", "");
                case "facing" -> getter("getfacing", "");
                case "held", "hand" -> getter("getheld", "");
                case "slot" -> getter("getslot", "");
                case "free", "freeslots" -> getter("getfreeslots", "");
                case "name" -> {
                    Object r = query("name", null, null);
                    yield r == null ? NoneV.NONE : new Str(String.valueOf(r));
                }
                default -> throw new ConsoleError("You don't have ." + a + " – try me.hp, me.food, me.pos, me.held, me.slot, me.free.");
            };
        }

        Value method(Value v, String m, String a) {
            if (v instanceof Point p) {
                if (m.equals("offset")) {
                    List<Value> d = args(a);
                    if (d.size() != 3) throw new ConsoleError(".offset needs dx, dy, dz.");
                    return new Point(p.x() + num(d.get(0)), p.hasY() ? p.y() + num(d.get(1)) : Double.NaN, p.z() + num(d.get(2)), p.dim());
                }
                throw new ConsoleError("Positions only have .offset(dx, dy, dz).");
            }
            switch (m) {
                case "has" -> {
                    return callWith("has", a);
                }
                case "count" -> {
                    return getter("getcount", a);
                }
                case "attack", "use", "jump", "sneak", "forward", "back", "left", "right", "drop", "sprint" -> {
                    double secs = a.isEmpty() ? (m.equals("attack") || m.equals("use") || m.equals("drop") ? 0 : m.equals("jump") ? 0.15 : 1) : num(sub(a));
                    act(m, secs);
                    return NoneV.NONE;
                }
                case "look" -> {
                    List<Value> av = args(a);
                    double yaw, pitch = 0;
                    if (av.size() >= 1 && av.get(0) instanceof Str d) {
                        yaw = switch (d.s().strip().toLowerCase(Locale.ROOT)) {
                            case "south" -> 0;
                            case "west" -> 90;
                            case "north" -> 180;
                            case "east" -> -90;
                            default -> throw new ConsoleError("look(\"north\"), look(\"east\"), … or look(yaw, pitch).");
                        };
                    } else if (!av.isEmpty()) yaw = num(av.get(0));
                    else throw new ConsoleError("look needs a direction: look(\"north\") or look(yaw, pitch).");
                    if (av.size() >= 2) pitch = num(av.get(1));
                    look(yaw, pitch);
                    return NoneV.NONE;
                }
                case "lookat" -> {
                    Point t = point(a);
                    double[] me = needPos();
                    double dx = t.x() + 0.5 - me[0], dz = t.z() + 0.5 - me[2];
                    double dy = (t.hasY() ? t.y() + 0.5 : me[1] + 1.62) - (me[1] + 1.62);
                    double yaw = Math.toDegrees(Math.atan2(-dx, dz));
                    double pitch = -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                    look(yaw, pitch);
                    return NoneV.NONE;
                }
                case "select" -> {
                    int slot = (int) num(sub(a));
                    if (slot < 1 || slot > 9) throw new ConsoleError("select takes a hotbar slot 1–9.");
                    singleplayerOnly();
                    String err = env.action("select", new double[]{slot - 1});
                    if (err != null) throw new ConsoleError(err);
                    return NoneV.NONE;
                }
                default -> throw new ConsoleError("You can't ." + m + "(). Try attack, use, jump, sneak, forward, back, left, right, drop, look, lookAt, select.");
            }
        }

        /** Position aus dem Argument, leer = here. */
        Point posArg(String a) {
            if (a.isEmpty()) {
                double[] p = needPos();
                return new Point(Math.floor(p[0]), Math.floor(p[1]), Math.floor(p[2]), env.dimension());
            }
            return point(a);
        }

        /** Position für Abfragen in der Welt: muss in deiner Dimension liegen. */
        double[] worldPos(Point p, String what) {
            if (p.dim() != null && env.dimension() != null && !p.dim().equals(env.dimension()))
                throw new ConsoleError(what + " only works for positions in the dimension you're in (" + env.dimension() + ").");
            return new double[]{p.x(), p.hasY() ? p.y() : needPos()[1], p.z()};
        }

        Object query(String key, double[] pos, String arg) {
            if (env.position() == null) throw new ConsoleError("You're not in a world right now.");
            return env.query(key, pos, arg);
        }

        Value getter(String fn, String a) {
            switch (fn) {
                case "getx", "gety", "getz" -> {
                    Point p = posArg(a);
                    if (fn.equals("gety") && !p.hasY()) return NoneV.NONE;
                    return new Num(fn.equals("getx") ? p.x() : fn.equals("gety") ? p.y() : p.z(), false);
                }
                case "getdim" -> {
                    Point p = posArg(a);
                    return p.dim() == null ? NoneV.NONE : new Str(p.dim());
                }
                case "getchunk" -> {
                    Point p = posArg(a);
                    return new Point(Math.floor(p.x() / 16), Double.NaN, Math.floor(p.z() / 16), null);
                }
                case "getregion" -> {
                    Point p = posArg(a);
                    return new Str("r." + fmt(Math.floor(p.x() / 512)) + "." + fmt(Math.floor(p.z() / 512)) + ".mca");
                }
                case "getdirection" -> {
                    if (a.isEmpty()) throw new ConsoleError("getDirection needs a target, e.g. getDirection(_home).");
                    Point t = point(a);
                    double[] me = needPos();
                    String myDim = env.dimension();
                    String note = "";
                    if (t.dim() != null && myDim != null && !t.dim().equals(myDim)) {
                        if (t.dim().equals("end") || myDim.equals("end")) throw new ConsoleError("That's in " + t.dim() + " – no direction from here.");
                        t = (Point) convert(t, myDim);
                        note = " (in the " + myDim + ")";
                    }
                    double dx = t.x() + 0.5 - me[0], dz = t.z() + 0.5 - me[2];
                    double dist = Math.sqrt(dx * dx + dz * dz);
                    if (dist < 1.5) return new Str("you're there");
                    double ang = Math.toDegrees(Math.atan2(dx, -dz));
                    String[] dirs = {"north", "north-east", "east", "south-east", "south", "south-west", "west", "north-west"};
                    String dir = dirs[(int) Math.floorMod(Math.round(ang / 45.0), 8)];
                    String up = "";
                    if (t.hasY()) {
                        long dy = Math.round(t.y() - Math.floor(me[1]));
                        if (Math.abs(dy) >= 2) up = ", " + Math.abs(dy) + (dy > 0 ? " up" : " down");
                    }
                    return new Str(dir + ", " + Math.round(dist) + " blocks" + up + note);
                }
                case "getlight", "getskylight" -> {
                    Point p = posArg(a);
                    Object r = query(fn.equals("getlight") ? "light" : "skylight", worldPos(p, displayName(fn)), null);
                    if (r == null) throw new ConsoleError("That spot isn't loaded – get closer to it.");
                    return new Num(((Number) r).doubleValue(), false);
                }
                case "getentities" -> {
                    List<Value> av = a.isEmpty() ? List.of() : args(a);
                    double r = 16;
                    String type = null;
                    for (Value v : av) {
                        if (v instanceof Num n) r = n.v();
                        else if (v instanceof Str st) type = st.s().strip().toLowerCase(Locale.ROOT).replace(' ', '_');
                    }
                    if (r > 24) throw new ConsoleError("getEntities looks at most 24 blocks around you.");
                    Object res = query("entities", new double[]{r}, type);
                    return new Num(res instanceof Number n ? n.doubleValue() : 0, false);
                }
                case "getbiome", "getblock" -> {
                    Point p = posArg(a);
                    Object r = query(fn.substring(3), worldPos(p, displayName(fn)), null);
                    if (r == null) throw new ConsoleError("That spot isn't loaded – get closer to it.");
                    return new Str(String.valueOf(r));
                }
                case "getcount" -> {
                    if (a.isEmpty()) throw new ConsoleError("getCount needs an item, e.g. getCount(\"diamond\").");
                    Value v = sub(a);
                    if (!(v instanceof Str item)) throw new ConsoleError("Write the item in quotes, e.g. getCount(\"iron_ingot\").");
                    Object r = query("count", null, item.s().strip().toLowerCase(Locale.ROOT).replace(' ', '_'));
                    return new Num(r instanceof Number n ? n.doubleValue() : 0, true);
                }
                default -> {
                    if (!a.isEmpty()) throw new ConsoleError(displayName(fn) + "() doesn't take anything in the brackets.");
                    Object r = fn.equals("getmods") || fn.equals("getfps") || fn.equals("getmemory") || fn.equals("getshaders")
                            ? env.query(fn.substring(3), null, null) : query(fn.substring(3), null, null);
                    if (r == null) return NoneV.NONE;
                    if (r instanceof Boolean bo) return new Bool(bo);
                    if (r instanceof Number n) return new Num(n.doubleValue(), false);
                    if (r instanceof List<?> l) {
                        List<Value> items = new ArrayList<>();
                        for (Object o : l) items.add(new Str(String.valueOf(o)));
                        return new ListV(items);
                    }
                    return new Str(String.valueOf(r));
                }
            }
        }

        Value sub(String s) {
            Parser p = new Parser(s);
            Value v = p.parseAll();
            if (p.literalDim != null) literalDim = p.literalDim;
            return v;
        }

        Point point(String s) {
            Point lit = pointLiteral(s);
            if (lit != null) return lit;
            Value v = sub(s);
            if (v instanceof Point p) return p;
            throw new ConsoleError("'" + s.strip() + "' isn't a position.");
        }
    }

    private static double round2(double d) {
        return Math.round(d * 100) / 100.0;
    }

    private static double distance(Point a, Point b) {
        double dx = a.x() - b.x(), dz = a.z() - b.z();
        double dy = a.hasY() && b.hasY() ? a.y() - b.y() : 0;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static double num(Value v) {
        if (v instanceof Num n) return n.v();
        if (v instanceof Bool b) return b.b() ? 1 : 0;
        throw new ConsoleError("Expected a number, got " + typeName(v) + ".");
    }

    static String typeName(Value v) {
        if (v instanceof Num) return "a number";
        if (v instanceof Point) return "coordinates";
        if (v instanceof Bool) return "True/False";
        if (v instanceof Str) return "text";
        if (v instanceof ListV) return "a list";
        if (v instanceof PlayerV) return "the player";
        return "None";
    }

    static boolean truthy(Value v) {
        if (v instanceof Num n) return n.v() != 0;
        if (v instanceof Bool b) return b.b();
        if (v instanceof Str s) return !s.s().isEmpty();
        if (v instanceof ListV l) return !l.items().isEmpty();
        return v instanceof Point || v instanceof PlayerV;
    }

    static boolean same(Value a, Value b) {
        if ((a instanceof Num || a instanceof Bool) && (b instanceof Num || b instanceof Bool)) return num(a) == num(b);
        if (a instanceof Point p && b instanceof Point q) return p.x() == q.x() && p.z() == q.z() && (!p.hasY() || !q.hasY() || p.y() == q.y());
        return a.equals(b);
    }

    static boolean compare(Value a, Value b, String op) {
        switch (op) {
            case "==" -> {
                return same(a, b);
            }
            case "!=" -> {
                return !same(a, b);
            }
            case "in", "not in" -> {
                boolean found;
                if (b instanceof ListV l) found = l.items().stream().anyMatch(x -> same(a, x));
                else if (b instanceof Str s && a instanceof Str t) found = s.s().contains(t.s());
                else throw new ConsoleError("'in' needs a list or text on the right.");
                return op.equals("in") == found;
            }
            default -> {
                int c;
                if (a instanceof Str s && b instanceof Str t) c = s.s().compareTo(t.s());
                else c = Double.compare(num(a), num(b));
                return switch (op) {
                    case "<" -> c < 0;
                    case ">" -> c > 0;
                    case "<=" -> c <= 0;
                    default -> c >= 0;
                };
            }
        }
    }

    /** Wert als Text (wie print). */
    String text(Value v) {
        if (v instanceof Num n) return fmt(n.v());
        if (v instanceof Point p) return fmtPoint(p);
        if (v instanceof Bool b) return b.b() ? "True" : "False";
        if (v instanceof Str s) return s.s();
        if (v instanceof ListV l) {
            StringBuilder b = new StringBuilder("[");
            for (int i = 0; i < l.items().size(); i++) {
                if (i > 0) b.append(", ");
                Value x = l.items().get(i);
                b.append(x instanceof Str s ? "'" + s.s() + "'" : x instanceof Point p ? "(" + fmtPoint(p) + ")" : text(x));
                if (b.length() > 400) {
                    b.append(", … ").append(l.items().size()).append(" items");
                    break;
                }
            }
            return b.append("]").toString();
        }
        if (v instanceof PlayerV) return "<you>";
        return "None";
    }

    private static Value arith(Value a, Value b, char op) {
        if (a instanceof Bool) a = new Num(num(a), false);
        if (b instanceof Bool) b = new Num(num(b), false);
        if (a instanceof Num x && b instanceof Num y) {
            double r = switch (op) {
                case '+' -> x.v() + y.v();
                case '-' -> x.v() - y.v();
                case '*' -> x.v() * y.v();
                case '/' -> {
                    if (y.v() == 0) throw new ConsoleError("Can't divide by zero.");
                    yield x.v() / y.v();
                }
                default -> {
                    if (y.v() == 0) throw new ConsoleError("Can't divide by zero.");
                    yield x.v() - y.v() * Math.floor(x.v() / y.v());
                }
            };
            boolean items = (op == '+' || op == '-') ? x.items() || y.items() : (op == '*' ? x.items() ^ y.items() : x.items() && !y.items());
            return new Num(r, items);
        }
        if (op == '+' && (a instanceof Str || b instanceof Str)) {
            if (a instanceof Str s && b instanceof Str t) return new Str(s.s() + t.s());
            throw new ConsoleError("Can't add text and " + typeName(a instanceof Str ? b : a) + " – use str(…) first.");
        }
        if (op == '*' && a instanceof Str s && b instanceof Num n) return new Str(s.s().repeat((int) Math.max(0, Math.min(1000, n.v()))));
        if (op == '+' && a instanceof ListV l && b instanceof ListV m) {
            List<Value> all = new ArrayList<>(l.items());
            all.addAll(m.items());
            return new ListV(all);
        }
        if (a instanceof Point p && b instanceof Point q && (op == '+' || op == '-')) {
            int s = op == '+' ? 1 : -1;
            return new Point(p.x() + s * q.x(), p.hasY() && q.hasY() ? p.y() + s * q.y() : Double.NaN, p.z() + s * q.z(), p.dim());
        }
        if (a instanceof Point p && b instanceof Num n && (op == '*' || op == '/')) {
            double f = op == '*' ? n.v() : 1 / n.v();
            return new Point(p.x() * f, p.y() * f, p.z() * f, p.dim());
        }
        throw new ConsoleError("Can't use " + op + " with " + typeName(a) + " and " + typeName(b) + ".");
    }

    /** "1204 / -388", "1204, -388", "100 64 -200" → Punkt, sonst null. */
    static Point pointLiteral(String s) {
        String t = s.strip();
        String[] parts;
        if (t.contains(",")) parts = t.split("\\s*,\\s*");
        else if (t.contains("/")) parts = t.split("\\s*/\\s*");
        else parts = t.split("\\s+");
        if (parts.length < 2 || parts.length > 3) return null;
        double[] d = new double[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                d[i] = Double.parseDouble(parts[i].replace("~", ""));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return parts.length == 2 ? new Point(d[0], Double.NaN, d[1], null) : new Point(d[0], d[1], d[2], null);
    }

    static List<String> splitTop(String s, char sep) {
        List<String> out = new ArrayList<>();
        int depth = 0, start = 0;
        char quote = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') quote = c;
            else if (c == '(' || c == '[') depth++;
            else if (c == ')' || c == ']') depth--;
            else if (c == sep && depth == 0) {
                out.add(s.substring(start, i));
                start = i + 1;
            }
        }
        if (!s.substring(start).isBlank() || !out.isEmpty()) out.add(s.substring(start));
        return out;
    }

    /** Position von needle außerhalb von Anführungszeichen, sonst -1. */
    static int indexOutsideQuotes(String s, String needle) {
        char quote = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (quote != 0) {
                if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') quote = c;
            else if (s.startsWith(needle, i)) return i;
        }
        return -1;
    }

    // ------------------------------------------------------------------ Namen vorschlagen

    String suggestName(String w) {
        List<String> names = varNames();
        names.addAll(BUILTINS);
        names.addAll(FUNCTIONS);
        String best = null;
        int bestD = Integer.MAX_VALUE;
        for (String n : names) {
            int d = lev(w.toLowerCase(Locale.ROOT), n.toLowerCase(Locale.ROOT));
            if (d < bestD) {
                bestD = d;
                best = n;
            }
        }
        return bestD <= Math.max(1, w.length() / 3) ? best : null;
    }

    static int lev(String a, String b) {
        int[] prev = new int[b.length() + 1], cur = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) prev[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            cur[0] = i;
            for (int j = 1; j <= b.length(); j++)
                cur[j] = Math.min(Math.min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
            int[] t = prev;
            prev = cur;
            cur = t;
        }
        return prev[b.length()];
    }

    // ------------------------------------------------------------------ help, vars, timer

    private void help(String what) {
        if (!what.isEmpty()) {
            boolean any = false;
            for (Command c : COMMANDS) {
                if (!c.name().startsWith(what)) continue;
                any = true;
                add(new Line(Kind.ROW, pad(c.name() + " " + c.args(), 26), c.summary(), null));
                add(new Line(Kind.ROW, pad("  e.g.", 26), c.example(), c.example()));
            }
            if (what.equals("calc") || what.equals("math") || what.equals("units")) helpMath();
            if (!any && !what.equals("math") && !what.equals("units")) throw new ConsoleError("No command called '" + what + "'. Type help for all.");
            return;
        }
        helpMath();
        add(Line.of(Kind.HEAD, "COORDINATES"));
        row("here · x y z · dim", "your position and dimension");
        row("nether(x z)", "overworld → nether (÷ 8)");
        row("overworld(x z)", "nether → overworld (× 8)");
        row("… -> nether", "convert any position, e.g. here -> nether");
        row("dist(a, b)", "distance between two points");
        add(Line.of(Kind.HEAD, "GET INFO  (position optional, default: here)"));
        row("getX getY getZ getDim", "parts of a position, e.g. getDim(_home)");
        row("getChunk getRegion", "chunk / region file of a position");
        row("getDirection(_home)", "e.g. \"north-east, 340 blocks, 12 up\"");
        row("getBiome getBlock", "what's at a position (must be loaded)");
        row("getFacing getYaw getPitch", "where you look");
        row("getHealth getFood getLevel", "your stats · getHeld() · getCount(\"diamond\")");
        row("getTime getDay getWeather", "the world · getWorld() · getPlayers() · getPing()");
        row("getLight getSkyLight", "light level 0–15 · getBlock(target) = block you look at");
        row("getFreeSlots getSlot", "inventory · has(\"item\") · getEntities(16, \"cow\")");
        row("getFPS getMemory", "client · getMods() · getShaders()");
        row("offset(here, 0, 0, 16)", "move a position · also here.offset(dx, dy, dz)");
        add(Line.of(Kind.HEAD, "YOU  (me = my = player)"));
        row("me.hp me.food me.pos", "also .level .held .slot .free .yaw .facing .name");
        row("me.attack() me.use()", "singleplayer only · me.attack(2) holds for 2 s");
        row("me.forward(1) me.jump()", "also back left right sneak sprint drop · seconds");
        row("me.look(\"north\")", "or look(yaw, pitch) · me.lookAt(_home) · me.select(3)");
        add(Line.of(Kind.HEAD, "SCRIPTS"));
        row("wait(2)", "pause this script – the game keeps running");
        row("macro name:", "save the indented lines below · run with: name");
        row("macros · macro del x", "list / show / delete macros");
        row("when me.hp < 6: …", "runs every time it becomes true, until stop");
        row("jobs · stop", "running scripts · stop all (Ctrl+C) · stop() inside");
        row("alert(\"text\")", "sound + message above the hotbar");
        row("print(x, color=\"red\")", "colors: red green yellow blue purple pink cyan …");
        row("now() uptime() clock()", "seconds · seconds since start · real time HH:MM");
        row("timeLeft(\"Smelting\")", "seconds left on a timer · # comments work");
        row("export", "save the console text to a file");
        add(Line.of(Kind.HEAD, "TIMERS"));
        row("timer 10m \"label\"", "start a timer (s, m, h) · shows as an overlay");
        row("timers · timer stop", "list or stop timers · timer pause");
        row("reminder 20m \"text\"", "a toast that repeats · reminders · reminder remove");
        add(Line.of(Kind.HEAD, "OPEN"));
        row("open settings video", "any Meep screen: " + String.join(", ", OPEN_TARGETS));
        row("world <name>", "load a singleplayer world · world alone lists them");
        row("server <name>", "join a server from your list · server alone lists them");
        add(Line.of(Kind.HEAD, "CONSOLE"));
        row("help <command>", "details and examples");
        row("vars · del <name>", "your variables");
        row("_home = here", "_ in front: only for this world / server");
        row("clear", "empty the console");
    }

    private void helpMath() {
        add(Line.of(Kind.HEAD, "MATH"));
        row("2*64+12", "any calculation, result right below (+ - * / % ^)");
        row("name = value", "store a variable · vars lists them");
        row("20 stacks · 3 sb", "units: items, stacks, sb (shulker), dc (double chest)");
        row("1300 items", "split into shulkers + stacks + rest");
        row("… -> stacks", "convert an amount: -> stacks, sb, dc");
        row("sqrt round floor …", "sqrt, round, floor, ceil, abs, min, max, sum, pi");
        add(Line.of(Kind.HEAD, "LOGIC (LIKE PYTHON)"));
        row("== != < > and or not", "compare → True / False");
        row("if x > 5:", "end the line with : , indent the next lines, empty line runs it");
        row("elif … / else:", "more cases");
        row("for i in range(10):", "repeat · also for p in [home, _farm]:");
        row("while x < 100:", "repeat while true · break / continue");
        row("print(a, b)", "show values · \"text\" · [lists] · len, str, int");
    }

    private void row(String a, String b) {
        add(new Line(Kind.ROW, pad(a, 22), b, null));
    }

    private static String pad(String s, int n) {
        StringBuilder b = new StringBuilder("  ").append(s);
        while (b.length() < n) b.append(' ');
        return b.append(' ').toString();
    }

    private void listVars() {
        Map<String, Value> loc = local();
        boolean any = false;
        if (!vars.isEmpty()) {
            add(Line.of(Kind.HEAD, "GLOBAL"));
            for (Map.Entry<String, Value> e : vars.entrySet()) varRow(e.getKey(), e.getValue());
            any = true;
        }
        if (loc != null && !loc.isEmpty()) {
            add(Line.of(Kind.HEAD, "ONLY HERE · " + env.scopeName().toUpperCase(Locale.ROOT)));
            for (Map.Entry<String, Value> e : loc.entrySet()) varRow(e.getKey(), e.getValue());
            any = true;
        }
        if (!any) info("No variables yet. home = here works everywhere, _home = here only in this world/server");
        else info("Names with _ in front (like _home) only exist in this world/server");
    }

    private void varRow(String name, Value v) {
        String t = v instanceof Num n ? fmt(n.v()) + (n.items() ? " items" : "")
                : fmtPoint((Point) v) + (((Point) v).dim() != null ? "  (" + ((Point) v).dim() + ")" : "");
        add(new Line(Kind.ROW, pad(name, 16), t, null));
    }

    private void timer(String rest) {
        TimerManager tm = env.timers();
        String lower = rest.toLowerCase(Locale.ROOT);
        if (lower.isEmpty()) throw new ConsoleError("How long? e.g. timer 10m \"Smelting\"");
        if (lower.equals("stop") || lower.startsWith("stop ")) {
            String label = rest.length() > 4 ? unquote(rest.substring(4).strip()) : "";
            int n = tm.stop(label);
            if (n == 0) throw new ConsoleError(label.isEmpty() ? "No timer is running." : "No timer called '" + label + "'.");
            info(n == 1 ? "Timer stopped." : n + " timers stopped.");
            return;
        }
        if (lower.equals("pause") || lower.startsWith("pause ") || lower.equals("resume") || lower.startsWith("resume ")) {
            String label = unquote(rest.replaceFirst("(?i)^(pause|resume)", "").strip());
            TimerManager.Timer t = tm.find(label);
            if (t == null) throw new ConsoleError(label.isEmpty() ? "No timer is running." : "No timer called '" + label + "'.");
            tm.togglePause(t);
            info("Timer \"" + t.label + "\" " + (t.paused() ? "paused." : "running again."));
            return;
        }
        // Dauer + optionaler Name
        String durText = rest, label = null;
        int q = rest.indexOf('"');
        if (q >= 0) {
            durText = rest.substring(0, q).strip();
            label = unquote(rest.substring(q));
        } else {
            String[] p = rest.split("\\s+", 2);
            durText = p[0];
            if (p.length > 1) label = p[1].strip();
        }
        long ms = parseDuration(durText);
        if (ms <= 0) throw new ConsoleError("'" + durText + "' isn't a duration. Try 90s, 10m or 1h30m.");
        if (label == null || label.isBlank()) label = "Timer " + (tm.timers().size() + 1);
        tm.start(label, ms);
        out(new Line(Kind.RESULT, "Timer \"" + label + "\" started · " + TimerManager.clock(ms), "· drag it anywhere, it also shows in menus", null));
    }

    private void reminder(String rest) {
        String lower = rest.toLowerCase(Locale.ROOT);
        if (lower.isEmpty()) throw new ConsoleError("How often? e.g. reminder 20m \"Drink some water\"");
        if (lower.startsWith("remove") || lower.startsWith("stop") || lower.startsWith("off")) {
            String key = unquote(rest.replaceFirst("(?i)^(remove|stop|off)", "").strip());
            if (key.equalsIgnoreCase("all")) {
                int n = 0;
                for (var r : new ArrayList<>(de.lordmeep.meep.data.Reminders.all())) if (r.on || !r.builtin) {
                    de.lordmeep.meep.data.Reminders.remove(r);
                    n++;
                }
                info(n == 0 ? "No reminders were on." : n == 1 ? "1 reminder removed." : n + " reminders removed.");
                return;
            }
            var r = de.lordmeep.meep.data.Reminders.find(key);
            if (r == null) throw new ConsoleError("No reminder called '" + key + "'. Type reminders to see them.");
            de.lordmeep.meep.data.Reminders.remove(r);
            info(r.builtin ? "\"" + r.text + "\" is off now." : "Removed \"" + r.text + "\".");
            return;
        }
        if (lower.startsWith("on ")) {
            var r = de.lordmeep.meep.data.Reminders.find(unquote(rest.substring(3)));
            if (r == null) throw new ConsoleError("No reminder called '" + unquote(rest.substring(3)) + "'.");
            de.lordmeep.meep.data.Reminders.setOn(r, true);
            info("\"" + r.text + "\" is on · every " + r.minutes + " min.");
            return;
        }
        String durText, text;
        int q = rest.indexOf('"');
        if (q >= 0) {
            durText = rest.substring(0, q).strip();
            text = unquote(rest.substring(q));
        } else {
            String[] p = rest.split("\\s+", 2);
            durText = p[0];
            text = p.length > 1 ? p[1].strip() : "";
        }
        durText = durText.replaceFirst("(?i)^every\\s*", "");
        long ms = parseDuration(durText);
        if (ms <= 0) throw new ConsoleError("'" + durText + "' isn't a duration. Try 20m or 1h.");
        if (ms < 60_000) throw new ConsoleError("Reminders repeat at most once a minute.");
        if (text.isBlank()) throw new ConsoleError("What should it say? e.g. reminder 20m \"Drink some water\"");
        var res = de.lordmeep.meep.data.Reminders.addOrReuse(text, (int) Math.round(ms / 60_000.0));
        if (!res.ok()) throw new ConsoleError(res.message());
        out(new Line(Kind.RESULT, res.message(), "· turn it off in Settings › MeepOS or with reminder remove", null));
    }

    private void listReminders() {
        boolean any = false;
        for (var r : de.lordmeep.meep.data.Reminders.all()) {
            add(new Line(Kind.ROW, pad(r.text, 34), (r.on ? "every " + r.minutes + " min · next in " + TimerManager.clock(de.lordmeep.meep.data.Reminders.remaining(r)) : "off"), null));
            any = true;
        }
        if (!any) info("No reminders yet.");
        info("New one: reminder 20m \"text\" · turn one on: reminder on water");
    }

    private void listTimers() {
        TimerManager tm = env.timers();
        if (tm.timers().isEmpty()) {
            info("No timers. Start one with timer 10m \"label\"");
            return;
        }
        for (TimerManager.Timer t : tm.timers())
            add(new Line(Kind.ROW, pad(t.label, 20), t.done() ? "done" : TimerManager.clock(t.remaining()) + (t.paused() ? "  (paused)" : ""), null));
    }

    private static String unquote(String s) {
        s = s.strip();
        if (s.startsWith("\"")) s = s.substring(1);
        if (s.endsWith("\"")) s = s.substring(0, s.length() - 1);
        return s.strip();
    }

    /** 90s, 10m, 1h30m, 2m30, 1:30 (min:s), 10 (= Minuten). */
    public static long parseDuration(String s) {
        s = s.strip().toLowerCase(Locale.ROOT);
        if (s.isEmpty()) return -1;
        try {
            if (s.matches("\\d+(\\.\\d+)?")) return Math.round(Double.parseDouble(s) * 60_000);
            if (s.matches("\\d+:\\d{1,2}(:\\d{1,2})?")) {
                String[] p = s.split(":");
                if (p.length == 2) return (Long.parseLong(p[0]) * 60 + Long.parseLong(p[1])) * 1000;
                return (Long.parseLong(p[0]) * 3600 + Long.parseLong(p[1]) * 60 + Long.parseLong(p[2])) * 1000;
            }
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(h|m|s|min|sec)?").matcher(s);
            long total = 0;
            int end = 0;
            String lastUnit = null;
            while (m.find()) {
                if (m.start() != end) return -1;
                end = m.end();
                double v = Double.parseDouble(m.group(1));
                String u = m.group(2);
                if (u == null) u = "h".equals(lastUnit) ? "m" : "m".equals(lastUnit) || "min".equals(lastUnit) ? "s" : "m";
                lastUnit = u;
                total += Math.round(v * switch (u) {
                    case "h" -> 3_600_000;
                    case "s", "sec" -> 1000;
                    default -> 60_000;
                });
            }
            return end == s.length() ? total : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    // ------------------------------------------------------------------ Vorschläge

    /** Vorschlag: ersetzt den Text ab from durch insert. */
    public record Suggestion(String insert, int from, String label, String args, String desc, String icon) {}

    public List<Suggestion> suggest(String text) {
        List<Suggestion> out = new ArrayList<>();
        String lower = text.toLowerCase(Locale.ROOT);
        // Befehl mit Argument?
        int sp = text.indexOf(' ');
        if (sp > 0) {
            String cmd = lower.substring(0, sp);
            String arg = text.substring(sp + 1);
            String argL = arg.toLowerCase(Locale.ROOT);
            int from = sp + 1;
            switch (cmd) {
                case "open" -> {
                    int sp2 = arg.indexOf(' ');
                    if (sp2 < 0) {
                        for (String t : OPEN_TARGETS) if (argFits(t, argL)) out.add(new Suggestion(t, from, t, "", openDesc(t), "external"));
                    } else {
                        String target = argL.substring(0, sp2), p = argL.substring(sp2 + 1);
                        List<String> opts = target.equals("settings") ? env.settingsTabs() : target.equals("mods") ? env.modIds() : List.of();
                        for (String o : opts) if (argFits(o.toLowerCase(Locale.ROOT), p)) out.add(new Suggestion(o, from + sp2 + 1, o, "", "", "external"));
                    }
                    return cap(out);
                }
                case "world" -> {
                    for (String w : env.worlds()) if (w.toLowerCase(Locale.ROOT).contains(argL)) out.add(new Suggestion(w, from, w, "", "Singleplayer world", "globe"));
                    return cap(out);
                }
                case "server", "join" -> {
                    for (String w : env.servers()) if (w.toLowerCase(Locale.ROOT).contains(argL)) out.add(new Suggestion(w, from, w, "", "Server", "globe"));
                    return cap(out);
                }
                case "help" -> {
                    for (Command c : COMMANDS) if (argFits(c.name(), argL) && !c.name().equals(argL)) out.add(new Suggestion(c.name(), from, c.name(), "", c.summary(), c.icon()));
                    return cap(out);
                }
                case "del" -> {
                    for (String v : varNames()) if (argFits(v.toLowerCase(Locale.ROOT), argL)) out.add(new Suggestion(v, from, v, "", "variable", "type"));
                    return cap(out);
                }
                case "timer" -> {
                    if (argL.startsWith("stop ") || argL.startsWith("pause ")) {
                        int sp2 = arg.indexOf(' ');
                        String p = argL.substring(sp2 + 1);
                        for (TimerManager.Timer t : env.timers().timers())
                            if (argFits(t.label.toLowerCase(Locale.ROOT), p)) out.add(new Suggestion(t.label, from + sp2 + 1, t.label, "", TimerManager.clock(t.remaining()), "clock"));
                        return cap(out);
                    }
                    if (!argL.contains(" ")) {
                        for (String s : List.of("stop", "pause")) if (s.startsWith(argL) && (force || !argL.isEmpty())) out.add(new Suggestion(s, from, "timer " + s, "[label]", s.equals("stop") ? "Stop a timer" : "Pause or resume", "clock"));
                    }
                    return cap(out);
                }
                default -> {
                }
            }
        }
        // Wort am Ende (Befehl, Variable, Funktion, Einheit)
        int s = text.length();
        while (s > 0 && (Character.isLetterOrDigit(text.charAt(s - 1)) || text.charAt(s - 1) == '_')) s--;
        String word = text.substring(s);
        if (!word.isEmpty() && Character.isDigit(word.charAt(0))) return out;
        if (word.isEmpty() && !force) return out;
        String wl = word.toLowerCase(Locale.ROOT);
        boolean atStart = text.substring(0, s).isBlank();
        String before = text.substring(0, s).strip();
        boolean afterNumber = !before.isEmpty() && Character.isDigit(before.charAt(before.length() - 1));
        if (afterNumber) {
            for (String u : List.of("items", "stacks", "sb", "dc"))
                if (fits(u, wl)) out.add(new Suggestion(u, s, u, "", "× " + fmt(UNITS.get(u)), "box"));
        }
        if (atStart) {
            for (String k : List.of("if", "for", "while", "elif", "else", "break", "continue", "pass"))
                if (fits(k, wl)) out.add(new Suggestion(k + (k.equals("else") ? ":" : k.startsWith("b") || k.startsWith("c") || k.equals("pass") ? "" : " "), s, k,
                        switch (k) {
                            case "if", "elif", "while" -> "<condition>:";
                            case "for" -> "<name> in <list>:";
                            default -> "";
                        }, switch (k) {
                            case "if" -> "run lines only if something is true";
                            case "for" -> "repeat for every item, e.g. range(10)";
                            case "while" -> "repeat while something is true";
                            case "break" -> "leave the loop";
                            case "continue" -> "skip to the next round";
                            default -> "";
                        }, "code"));
            for (Command c : COMMANDS)
                if (fits(c.name(), wl)) out.add(new Suggestion(c.name() + (c.args().isEmpty() ? "" : " "), s, c.name(), c.args(), c.summary(), c.icon()));
        }
        for (String v : varNames())
            if (fits(v.toLowerCase(Locale.ROOT), wl) && !v.equals(word)) out.add(new Suggestion(v, s, v, "", "variable", "type"));
        for (String f : FUNCTIONS)
            if (fits(f, wl)) {
                String dn = displayName(f);
                String[] g = getterInfo(f);
                out.add(new Suggestion(dn + "(", s, dn, g != null ? "(" + g[1] + ")" : "(…)", g != null ? g[2] : funcDesc(f), g != null ? "info" : "chart"));
            }
        for (String b : BUILTINS)
            if ((b.length() > 1 || force) && fits(b, wl)) out.add(new Suggestion(b, s, b, "", "built in", "person"));
        // Treffer am Wortanfang zuerst, dann „enthält“
        if (!wl.isEmpty()) out.sort(java.util.Comparator.comparingInt(x -> x.label().toLowerCase(Locale.ROOT).startsWith(wl) ? 0 : 1));
        return cap(out);
    }

    private boolean argFits(String name, String typed) {
        return force ? name.contains(typed) : name.startsWith(typed);
    }

    /** Passt ein Name zum angefangenen Wort? Normal: beginnt damit. Mit Strg+Leertaste auch „enthält“ und ganz leer. */
    private boolean fits(String name, String wl) {
        if (wl.isEmpty()) return force;
        if (name.startsWith(wl)) return force || !name.equals(wl);
        return force && wl.length() >= 2 && name.contains(wl);
    }

    private boolean force;

    /** Vorschläge erzwingen (Strg+Leertaste): auch ohne Eingabe, auch Teiltreffer, mehr Einträge. */
    public List<Suggestion> suggest(String text, boolean force) {
        this.force = force;
        try {
            return suggest(text);
        } finally {
            this.force = false;
        }
    }

    private List<Suggestion> cap(List<Suggestion> l) {
        java.util.Set<String> seen = new java.util.HashSet<>();
        l.removeIf(x -> !seen.add(x.insert()));
        int max = force ? 40 : 6;
        return l.size() > max ? new ArrayList<>(l.subList(0, max)) : l;
    }

    private static String openDesc(String t) {
        return switch (t) {
            case "settings" -> "Settings, optionally a tab";
            case "keys" -> "Key binds";
            case "mods" -> "Installed mods, optionally one";
            case "worlds" -> "Singleplayer worlds";
            case "servers" -> "Multiplayer servers";
            case "notes" -> "Meep Notes";
            case "screenshots" -> "Screenshots in Meep Notes";
            case "folder" -> "Game folder";
            case "wrapped" -> "Blockwrapped";
            default -> "";
        };
    }

    private static String[] getterInfo(String fn) {
        for (String[] g : GETTERS) if (g[0].equalsIgnoreCase(fn)) return g;
        return null;
    }

    private static String funcDesc(String f) {
        return switch (f) {
            case "nether" -> "position in / to the Nether";
            case "overworld" -> "position in / to the Overworld";
            case "dist" -> "distance between two points";
            default -> "math";
        };
    }
}
