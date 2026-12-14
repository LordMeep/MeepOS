package de.lordmeep.meep.data;

import java.util.Map;

/** Eigene Erklärungen und Performance-Einschätzung für Vanilla-Optionen (nach Übersetzungs-Schlüssel). */
public final class OptionHelp {

    public enum Impact {
        NONE("No performance impact", 0x8b949e), LOW("Low performance impact", 0x56d364), MEDIUM("Medium performance impact", 0xfbbf24),
        HIGH("High performance impact", 0xf87171), RESTART("Needs a restart", 0x7dd3fc);

        public final String label;
        public final int color;

        Impact(String label, int color) {
            this.label = label;
            this.color = color;
        }
    }

    public record Help(Impact impact, String text) {}

    private static final Map<String, Help> HELP = Map.ofEntries(
            // Display
            Map.entry("options.fov", new Help(Impact.LOW, "How wide your view is. Higher values show more of the world at once, which means a bit more to draw.")),
            Map.entry("options.framerateLimit", new Help(Impact.NONE, "Caps the frame rate. A limit around your monitor's refresh rate saves power and keeps the GPU cooler.")),
            Map.entry("options.vsync", new Help(Impact.LOW, "Syncs frames to your monitor to stop screen tearing. Can add a little input delay.")),
            Map.entry("options.inactivityFpsLimit", new Help(Impact.NONE, "Lowers the frame rate while the game is minimized or you're AFK, to save power.")),
            Map.entry("options.guiScale", new Help(Impact.NONE, "Size of menus, the hotbar and text. Applied when you let go of the slider.")),
            Map.entry("options.fullscreen", new Help(Impact.LOW, "Fills the whole screen. Fullscreen can run slightly smoother than a window.")),
            Map.entry("options.gamma", new Help(Impact.NONE, "Makes dark areas brighter. Only changes how things look.")),
            Map.entry("options.graphicsApi", new Help(Impact.RESTART, "Which graphics backend Minecraft uses. Only applies after a restart.")),
            // Quality
            Map.entry("options.graphics.preset", new Help(Impact.HIGH, "Sets many quality options at once. Fast is quickest, Fabulous looks best but is the heaviest.")),
            Map.entry("options.renderDistance", new Help(Impact.HIGH, "How many chunks around you are drawn. The biggest single effect on FPS and memory.")),
            Map.entry("options.simulationDistance", new Help(Impact.HIGH, "How far away mobs move, crops grow and redstone runs. Mostly costs CPU.")),
            Map.entry("options.prioritizeChunkUpdates", new Help(Impact.MEDIUM, "When block changes show up. Nearby updates are instant but can cause small stutters.")),
            Map.entry("options.biomeBlendRadius", new Help(Impact.MEDIUM, "How smoothly grass, water and leaf colors blend between biomes. Bigger values make chunks load slower.")),
            Map.entry("options.ao", new Help(Impact.LOW, "Soft shadows in corners and under blocks. Looks much nicer for very little cost.")),
            Map.entry("options.renderClouds", new Help(Impact.LOW, "Off, flat (fast) or 3D (fancy) clouds.")),
            Map.entry("options.renderCloudsDistance", new Help(Impact.MEDIUM, "How far clouds are drawn. Large values cost GPU time.")),
            Map.entry("options.particles", new Help(Impact.MEDIUM, "How many particles you see (smoke, potions, explosions). Lower helps a lot in busy fights and farms.")),
            Map.entry("options.mipmapLevels", new Help(Impact.LOW, "Smooths distant textures so they don't flicker. Changing it reloads textures.")),
            Map.entry("options.entityShadows", new Help(Impact.LOW, "Small round shadows under mobs and items.")),
            Map.entry("options.entityDistanceScaling", new Help(Impact.MEDIUM, "How far away mobs and items are drawn. Lower helps in areas with many entities.")),
            Map.entry("options.accessibility.menu_background_blurriness", new Help(Impact.LOW, "How much the background is blurred behind menus. Only matters while a menu is open.")),
            Map.entry("options.cutoutLeaves", new Help(Impact.MEDIUM, "See-through leaves look nicer, solid leaves are faster in big forests.")),
            Map.entry("options.improvedTransparency", new Help(Impact.HIGH, "Correctly layers glass, water, clouds and particles. Looks best, costs a lot of GPU.")),
            Map.entry("options.textureFiltering", new Help(Impact.LOW, "How textures are smoothed at an angle. Anisotropic is sharpest but costs a little GPU.")),
            Map.entry("options.maxAnisotropy", new Help(Impact.MEDIUM, "Strength of anisotropic filtering. Only active when texture filtering is set to Anisotropic.")),
            Map.entry("options.weatherRadius", new Help(Impact.LOW, "How far around you rain and snow are drawn.")),
            // Meep
            Map.entry("meep.options.smoothScroll", new Help(Impact.NONE, "Glides menu lists smoothly instead of jumping a fixed step per mouse wheel notch. Works in all Meep menus.")),
            Map.entry("meep.options.smoothScrollStrength", new Help(Impact.NONE, "How long the glide takes. Low feels snappy, high feels soft and floaty.")),
            // Preferences
            Map.entry("options.autosaveIndicator", new Help(Impact.NONE, "Shows a small icon while the world is saving.")),
            Map.entry("options.vignette", new Help(Impact.NONE, "Darkens the edges of the screen slightly.")),
            Map.entry("options.attackIndicator", new Help(Impact.NONE, "Shows your attack cooldown at the crosshair or next to the hotbar.")),
            Map.entry("options.chunkFade", new Help(Impact.NONE, "How long new chunks take to fade in. Off makes them appear instantly.")));

    private OptionHelp() {
    }

    public static Help get(String key) {
        return key == null ? null : HELP.get(key);
    }
}
