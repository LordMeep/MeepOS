package de.lordmeep.meep.ui;

import java.util.ArrayList;
import java.util.List;

import de.lordmeep.meep.console.ConsoleEngine;

/** Inhalt der Konsolen-Anleitung (Console › Guide): Abschnitte mit Einträgen – Name, Argumente, Erklärung, Beispiel. */
public final class ConsoleGuide {

    private ConsoleGuide() {
    }

    public record Entry(String name, String args, String desc, String example) {}

    public record Section(String title, String intro, List<Entry> entries) {}

    private static List<Section> cache;

    public static List<Section> sections() {
        if (cache != null) return cache;
        List<Section> out = new ArrayList<>();

        out.add(new Section("The basics",
                "Open the console with Ctrl + K – in a world or in any menu. Type a line and press Enter: it runs right away and the result shows below. "
                        + "Up and Down bring back earlier lines, Tab completes, Ctrl + Space shows suggestions, Ctrl + C stops running scripts.",
                List.of(
                        new Entry("Math", "", "Any calculation, with + - * / % ^ and brackets. The result appears right below – click it to copy.", "2 * 64 + 12"),
                        new Entry("Variables", "name = value", "Store a value under a name and use the name later. Variables are saved and stay after a restart.", "stacks = 27 * 64"),
                        new Entry("Only this world", "_name = value", "A name that starts with _ only exists in the world or on the server you're in right now.", "_home = here"),
                        new Entry("Change a value", "+=  -=  *=  /=", "Add to, subtract from, multiply or divide a variable in place.", "stacks += 64"),
                        new Entry("Units", "items · stacks · sb · dc", "Minecraft amounts: stacks are 64, sb is a shulker box (1728), dc a double chest (3456). "
                                + "Big item counts are split into boxes, stacks and the rest.", "20 stacks + 12"),
                        new Entry("Convert", "… -> stacks", "Turn an amount into stacks, sb or dc – or a position into the Nether or Overworld.", "3000 items -> sb"),
                        new Entry("Text", "\"text\"", "Text goes in quotes.", "print(\"Home:\", _home)"),
                        new Entry("Lists", "[a, b, c]", "Several values in one. Loop over them with for, count them with len.", "spots = [_home, _farm]"),
                        new Entry("True / False / None", "", "Results of comparisons, and \"nothing\".", "x > 100"),
                        new Entry("Comments", "# …", "Everything after # is ignored – handy in macros.", "timer 5m \"Bread\"  # oven")
                )));

        out.add(new Section("Coordinates",
                "Positions know their dimension. Many functions take a position and use where you are if you leave it out.",
                List.of(
                        new Entry("here", "", "Your position right now (x, y, z and dimension). x, y, z and dim alone give the parts.", "here"),
                        new Entry("target", "", "The block you're looking at.", "getBlock(target)"),
                        new Entry("pos", "(x, y, z)  or  (x, z)", "Make a position from numbers.", "pos(120, 64, -300)"),
                        new Entry("nether", "(x z)", "Overworld coordinates → Nether (÷ 8).", "nether(800 1600)"),
                        new Entry("overworld", "(x z)", "Nether coordinates → Overworld (× 8).", "overworld(100 200)"),
                        new Entry("-> nether / -> overworld", "", "Convert any position, also variables.", "_home -> nether"),
                        new Entry("dist", "(a, b)", "Distance between two positions, in blocks.", "dist(here, _home)"),
                        new Entry("offset", "(pos, dx, dy, dz)", "A position moved by some blocks. Also written as pos.offset(dx, dy, dz).", "here.offset(0, 0, 16)")
                )));

        out.add(new Section("Blocks and loops",
                "Works like Python: end the first line with a colon, indent the lines below with 4 spaces, and press Enter on an empty line to run the whole block.",
                List.of(
                        new Entry("if / elif / else", "if condition:", "Only run the indented lines when the condition is true.", "if getFood() < 10:\n    alert(\"Eat something\")"),
                        new Entry("for", "for name in …:", "Repeat for every number in range(…) or every item of a list.", "for i in range(3):\n    print(i)"),
                        new Entry("while", "while condition:", "Repeat as long as the condition is true. break leaves the loop, continue skips to the next round.", "while x < 100:\n    me.forward(1)"),
                        new Entry("Compare", "== != < > <= >=", "Compare two values – gives True or False. Combine with and, or, not.", "getHealth() < 6 and not has(\"totem_of_undying\")"),
                        new Entry("when", "when condition:", "Runs in the background and fires every time the condition becomes true, until you stop it.", "when me.hp < 6:\n    alert(\"Low health!\")"),
                        new Entry("pass", "", "A line that does nothing (for an empty block).", "")
                )));

        out.add(new Section("Scripts",
                "Every input runs as its own script in the background – the game and the console keep running while it waits.",
                List.of(
                        new Entry("wait", "(seconds)", "Pause this script. Only the script waits, not the game.", "wait(2)"),
                        new Entry("print", "(a, b, color=\"…\")", "Show values. Colors: red, green, yellow, blue, purple, pink, cyan, gray, white, orange.", "print(\"Done!\", color=\"green\")"),
                        new Entry("alert", "(\"text\")", "A sound and a message above the hotbar.", "alert(\"Furnace is done\")"),
                        new Entry("stop()", "", "End the script from inside.", "stop()"),
                        new Entry("jobs · stop", "[number]", "List running scripts, stop one or all of them. Ctrl + C stops all.", "stop 2"),
                        new Entry("now · uptime · clock", "()", "Seconds since 1970, seconds since the game started, and the real time as HH:MM.", "clock()"),
                        new Entry("timeLeft", "(\"label\")", "Seconds left on a timer, or None.", "timeLeft(\"Smelting\")")
                )));

        out.add(new Section("Macros",
                "A macro is a saved script you run by its name. Typing the name puts it on a card at the top right – press ▶ there to play it. "
                        + "It waits until you close the menu, then runs. Afterwards you can restart, close or delete it right on the card.",
                List.of(
                        new Entry("macro", "name:", "Save the indented lines below as a macro. Empty line saves it.", "macro farm_wheat:\n    me.select(1)\n    me.use(30)"),
                        new Entry("Run a macro", "name", "Type its name – it appears top right, ready to start.", "farm_wheat"),
                        new Entry("macros", "", "List all macros. macro show <name> and macro del <name> show or delete one.", "macros")
                )));

        out.add(new Section("You (me)",
                "me, my and player all mean you. Reading works everywhere – actions only in singleplayer, and they wait until no menu is open.",
                List.of(
                        new Entry("me.hp · me.food · me.pos", "", "Also .level, .held, .slot, .free, .yaw, .pitch, .facing and .name.", "me.hp"),
                        new Entry("me.attack · me.use", "(seconds)", "Click once, or hold for some seconds.", "me.attack(2)"),
                        new Entry("me.forward · back · left · right", "(seconds)", "Walk for some seconds. Also me.jump(), me.sneak(s), me.sprint(s), me.drop().", "me.forward(1.5)"),
                        new Entry("me.look", "(\"north\")  or  (yaw, pitch)", "Turn to a direction or an exact angle.", "me.look(\"east\")"),
                        new Entry("me.lookAt", "(pos)", "Look at a position.", "me.lookAt(_home)"),
                        new Entry("me.select", "(slot)", "Pick a hotbar slot 1–9.", "me.select(3)"),
                        new Entry("me.has · me.count", "(\"item\")", "Whether you carry an item, and how many.", "me.count(\"torch\")")
                )));

        List<Entry> cmds = new ArrayList<>();
        for (ConsoleEngine.Command c : ConsoleEngine.COMMANDS) cmds.add(new Entry(c.name(), c.args(), c.summary() + ".", c.example()));
        out.add(new Section("Commands", "Typed at the start of a line, without brackets.", cmds));

        List<Entry> gets = new ArrayList<>();
        for (String[] g : ConsoleEngine.GETTERS) {
            String a = g[1].isEmpty() ? "()" : "(" + g[1] + ")";
            String ex = g[1].contains("\"item\"") ? g[0] + "(\"diamond\")" : g[1].equals("<pos>") ? g[0] + "(_home)" : g[0] + "()";
            gets.add(new Entry(g[0], a, cap(g[2]) + ".", ex));
        }
        out.add(new Section("Get info", "Ask the game. [pos] means optional – without it, your own position is used.", gets));

        out.add(new Section("Functions", "Small helpers that work like in Python.",
                List.of(
                        new Entry("has", "(\"item\")", "True if you carry this item.", "has(\"diamond_pickaxe\")"),
                        new Entry("range", "(n)  ·  (from, to)", "Numbers to loop over.", "for i in range(5):"),
                        new Entry("len", "(list or text)", "How many items or letters.", "len(getPlayers())"),
                        new Entry("str · int · float", "(value)", "Turn a value into text, a whole number or a decimal.", "int(3.7)"),
                        new Entry("round", "(x, digits)", "Round, optionally to some decimal places.", "round(pi, 2)"),
                        new Entry("floor · ceil · abs · sqrt", "(x)", "Round down, round up, without sign, square root.", "sqrt(2)"),
                        new Entry("min · max · sum", "(a, b, …)  or  (list)", "Smallest, biggest, total.", "max(3, 9, 4)"),
                        new Entry("pi", "", "3.14159…", "pi * 2")
                )));

        cache = out;
        return out;
    }

    private static String cap(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
