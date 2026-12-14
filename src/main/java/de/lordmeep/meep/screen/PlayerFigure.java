package de.lordmeep.meep.screen;

import java.util.function.Supplier;

import de.lordmeep.meep.data.Wardrobe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

/**
 * Ein Skin als 3D-Figur (Hauptmenü, Kleiderschrank). Kopf (und leicht der Körper) folgen der Maus, die Arme schwingen
 * leicht. Mit der Maus gezogen dreht sich die Figur ganz herum – dann sieht man auch das Cape.
 */
public final class PlayerFigure {

    private static final float MAX_YAW = 65f, MAX_PITCH = 38f, BODY_SHARE = 0.3f;

    /** Was gezeichnet wird: Skin-Textur, schmale Arme?, Cape-Textur (oder null). */
    public record Look(Identifier skin, boolean slim, Identifier cape) {}

    private final Supplier<Look> look;
    private final Posed wide, slim;
    private final Model.Simple cape;
    private final ModelPart capeRoot, capePart;
    private float yaw, pitch, spin;
    private boolean held;
    private long last, releasedAt;
    private final long start = System.currentTimeMillis();
    /** Im Kleiderschrank: Figur dreht nicht von selbst zurück. */
    public boolean keepSpin;

    /** Der eigene Skin (mit Vorschau nach einem Wechsel im Kleiderschrank). */
    PlayerFigure(Minecraft mc) {
        this(mc, ownLook(mc));
    }

    // ---------- Flug zwischen Hauptmenü und Kleiderschrank

    public static final long FLY_MS = 560;
    private static double[] flyFrom;
    private static String flyTo;
    private static long flyAt, flySet;

    /** Beim Verlassen eines Screens: die Figur soll im nächsten Screen von hier (virtuelle Koordinaten) loslaufen. */
    public static void flyFrom(double[] box, String to) {
        if (de.lordmeep.meep.ui.Theme.reducedMotion) return;
        flyFrom = box.clone();
        flyTo = to;
        flyAt = 0;
        flySet = System.currentTimeMillis();
    }

    /** true, wenn für diesen Screen gerade ein Flug ansteht oder läuft. */
    public static boolean flying(String screen) {
        if (flyFrom != null && flyAt == 0 && System.currentTimeMillis() - flySet > 1500) flyFrom = null; // nie abgeholt
        return flyFrom != null && screen.equals(flyTo);
    }

    /** Fortschritt 0..1 des Flugs (1 = angekommen). */
    public static float flyProgress(String screen) {
        if (!flying(screen)) return 1f;
        if (flyAt == 0) flyAt = System.currentTimeMillis();
        float t = (System.currentTimeMillis() - flyAt) / (float) FLY_MS;
        if (t >= 1f) {
            flyFrom = null;
            return 1f;
        }
        return t;
    }

    /** Rechteck der Figur in diesem Bild: vom Start weich zum Ziel. */
    public static double[] flyBox(String screen, double[] target) {
        if (!flying(screen)) return target;
        double[] from = flyFrom;
        float t = flyProgress(screen);
        if (t >= 1f || from == null) return target;
        // weiche S-Kurve, am Ende etwas länger auslaufend
        float e = t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
        double[] r = new double[4];
        for (int i = 0; i < 4; i++) r[i] = from[i] + (target[i] - from[i]) * e;
        return r;
    }

    public PlayerFigure(Minecraft mc, Supplier<Look> look) {
        this.look = look;
        this.wide = new Posed(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER));
        this.slim = new Posed(mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM));
        ModelPart c = mc.getEntityModels().bakeLayer(ModelLayers.PLAYER_CAPE);
        this.capeRoot = c;
        ModelPart cp = null;
        try {
            cp = c.getChild("body").getChild("cape");
        } catch (Exception ignored) {
        }
        this.capePart = cp;
        this.cape = new Model.Simple(c, RenderTypes::entitySolid);
    }

    static Look ownLookNow(Minecraft mc) {
        return ownLook(mc).get();
    }

    private static Supplier<Look> ownLook(Minecraft mc) {
        Supplier<PlayerSkin> skin = mc.getSkinManager().createLookup(mc.getGameProfile(), false);
        return () -> {
            PlayerSkin s = skin.get();
            Identifier body = Wardrobe.overrideSkin != null ? Wardrobe.overrideSkin : s.body().texturePath();
            boolean sl = Wardrobe.overrideSkin != null ? Wardrobe.overrideSlim : s.model() == PlayerModelType.SLIM;
            Identifier cape = Wardrobe.overrideNoCape ? null : Wardrobe.overrideCape != null ? Wardrobe.overrideCape
                    : s.cape() == null ? null : s.cape().texturePath();
            return new Look(body, sl, cape);
        };
    }

    // ---------- Drehen mit der Maus

    public void drag(double dxGui, double boxH) {
        held = true;
        spin -= (float) (dxGui / Math.max(40, boxH) * 300f);
    }

    public void release() {
        held = false;
        releasedAt = System.currentTimeMillis();
    }

    public boolean spinning() {
        return held || Math.abs(norm(spin)) > 0.5f;
    }

    /** Zeichnet die Figur in das Rechteck (GUI-Koordinaten), Blick Richtung Maus. */
    public void render(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, double mouseX, double mouseY) {
        Look l = look.get();
        if (l == null || l.skin() == null) return;
        Posed model = l.slim() ? slim : wide;

        int h = y1 - y0;
        double headX = (x0 + x1) / 2.0;
        double headY = y0 + h * 0.13;
        double reach = h * 0.55;
        double screenW = Math.max(x1 + 1, Minecraft.getInstance().getWindow().getGuiScaledWidth());
        double edge = Math.max(1, screenW - headX);
        float maxSide = clamp((float) Math.toDegrees(Math.atan(edge / reach)), MAX_YAW);
        double rel = mouseX >= headX ? (mouseX - headX) / edge : (mouseX - headX) / Math.max(1, headX);
        float targetYaw = clamp((float) (Math.max(-1, Math.min(1, rel)) * maxSide), MAX_YAW);
        float targetPitch = clamp((float) Math.toDegrees(Math.atan((mouseY - headY) / reach)), MAX_PITCH);
        // Beim Drehen schaut die Figur geradeaus, sonst wirkt der Kopf verdreht
        float away = Math.min(1f, Math.abs(norm(spin)) / 60f);
        targetYaw *= 1f - away;
        targetPitch *= 1f - away;

        long now = System.currentTimeMillis();
        float dt = last == 0 ? 16f : Math.min(100f, now - last);
        last = now;
        float k = 1f - (float) Math.exp(-dt / 90f);
        yaw += (targetYaw - yaw) * k;
        pitch += (targetPitch - pitch) * k;
        // Nach dem Loslassen weich zurück nach vorne drehen
        if (!held && !keepSpin && now - releasedAt > 2500) {
            spin = norm(spin);
            spin += (0 - spin) * (1f - (float) Math.exp(-dt / 220f));
        }

        float t = (now - start) / 50f;
        model.pose(yaw, pitch, t, spin);
        float bodyYaw = -yaw * BODY_SHARE + spin;
        capeRoot.yRot = (float) Math.toRadians(bodyYaw);
        if (capePart != null) {
            capePart.xRot = (float) Math.toRadians(6 + 2 * Math.sin(t * 0.05));
        }

        float scale = 0.97f * h / 2.125f;
        boolean back = Math.abs(norm(bodyYaw)) > 90f;
        boolean withCape = l.cape() != null && capePart != null;
        // Ohne gemeinsamen Tiefenpuffer: was hinten ist, zuerst zeichnen
        if (withCape && !back) g.skin(cape, l.cape(), scale, 0f, 0f, -1.0625f, x0, y0, x1, y1);
        g.skin(model, l.skin(), scale, 0f, 0f, -1.0625f, x0, y0, x1, y1);
        if (withCape && back) g.skin(cape, l.cape(), scale, 0f, 0f, -1.0625f, x0, y0, x1, y1);
    }

    private static float norm(float deg) {
        float d = deg % 360f;
        if (d > 180f) d -= 360f;
        if (d < -180f) d += 360f;
        return d;
    }

    private static float clamp(float v, float max) {
        return Math.max(-max, Math.min(max, v));
    }

    /** Spielermodell, dessen Pose wir selbst setzen. */
    private static final class Posed extends Model.Simple {
        private final ModelPart head, rightArm, leftArm;
        private float yaw, pitch, ticks, spin;

        Posed(ModelPart root) {
            super(root, RenderTypes::entityTranslucent);
            this.head = root.getChild("head");
            this.rightArm = root.getChild("right_arm");
            this.leftArm = root.getChild("left_arm");
        }

        void pose(float yaw, float pitch, float ticks, float spin) {
            this.yaw = yaw;
            this.pitch = pitch;
            this.ticks = ticks;
            this.spin = spin;
            apply();
        }

        private void apply() {
            resetPose();
            root().yRot = (float) Math.toRadians(-yaw * BODY_SHARE + spin);
            head.yRot = (float) Math.toRadians(-yaw * (1f - BODY_SHARE));
            head.xRot = (float) Math.toRadians(pitch);
            float z = (float) (Math.cos(ticks * 0.09f) * 0.05f + 0.05f);
            float x = (float) (Math.sin(ticks * 0.067f) * 0.05f);
            rightArm.zRot += z;
            leftArm.zRot -= z;
            rightArm.xRot += x;
            leftArm.xRot -= x;
        }

        @Override
        public void setupAnim(net.minecraft.util.Unit unit) {
            apply();
        }
    }
}
