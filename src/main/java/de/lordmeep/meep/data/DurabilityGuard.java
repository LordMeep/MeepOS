package de.lordmeep.meep.data;

import java.util.Locale;

import de.lordmeep.meep.screen.MeepToast;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * Haltbarkeits-Schutz: Werkzeuge mit wenig Haltbarkeit melden und (einstellbar) nicht mehr benutzen,
 * damit sie nicht kaputtgehen. Welche Werkzeuge geschützt sind, legt der Spieler fest (Material, nur verzaubert).
 */
public final class DurabilityGuard {
    private DurabilityGuard() {}

    private static long lastBlockedToast;
    private static String warnedKey;
    private static final java.util.Set<String> armorWarned = new java.util.HashSet<>();

    /** Fällt dieser Gegenstand unter den Schutz? (unabhängig von der Haltbarkeit) */
    public static boolean covers(ItemStack s) {
        if (!MeepConfig.durabilityGuard || s == null || s.isEmpty() || !s.isDamageableItem()) return false;
        if (MeepConfig.durabilityOnlyEnchanted && !s.isEnchanted()) return false;
        String path = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        if (path.startsWith("netherite_")) return MeepConfig.durabilityNetherite;
        if (path.startsWith("diamond_")) return MeepConfig.durabilityDiamond;
        if (path.startsWith("iron_") || path.startsWith("chainmail_")) return MeepConfig.durabilityIron;
        return MeepConfig.durabilityOther;
    }

    public static int left(ItemStack s) {
        return s.getMaxDamage() - s.getDamageValue();
    }

    /** Geschützt und an der Grenze. */
    public static boolean low(ItemStack s) {
        return covers(s) && left(s) <= MeepConfig.durabilityAt;
    }

    /** Soll die Benutzung verhindert werden? Zeigt dann (gedrosselt) einen Hinweis. */
    public static boolean block(ItemStack s) {
        if (!MeepConfig.durabilityBlock || !low(s)) return false;
        long now = System.currentTimeMillis();
        if (now - lastBlockedToast > 2500) {
            lastBlockedToast = now;
            MeepToast.show("shield", name(s) + " is protected", left(s) + " durability left · repair it or change this in Settings › MeepOS › Tools");
        }
        return true;
    }

    private static String name(ItemStack s) {
        String n = s.getHoverName().getString();
        return n.length() > 28 ? n.substring(0, 26) + "…" : n;
    }

    /** Einmal pro Sekunde: Warnung, sobald ein geschütztes Werkzeug / Rüstungsteil die Grenze erreicht. */
    public static void tick(Player p) {
        if (!MeepConfig.durabilityGuard || p == null) return;
        ItemStack hand = p.getMainHandItem();
        if (low(hand)) {
            String key = BuiltInRegistries.ITEM.getKey(hand.getItem()) + "@" + System.identityHashCode(hand);
            if (!key.equals(warnedKey)) {
                warnedKey = key;
                if (!MeepConfig.durabilityBlock || System.currentTimeMillis() - lastBlockedToast > 2500)
                    MeepToast.show("alert", name(hand) + " is almost broken",
                            left(hand) + " durability left" + (MeepConfig.durabilityBlock ? " · it is locked now so it won't break" : ""));
            }
        } else if (!hand.isEmpty()) {
            warnedKey = null;
        }
        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack a = p.getItemBySlot(slot);
            String key = slot.name().toLowerCase(Locale.ROOT) + "@" + System.identityHashCode(a);
            if (low(a)) {
                if (armorWarned.add(key)) MeepToast.show("shield", name(a) + " is almost broken", left(a) + " durability left – armor can't be locked, take it off to keep it");
            } else {
                armorWarned.remove(key);
            }
        }
    }

    public static boolean blockFor(Minecraft mc) {
        return mc.player != null && block(mc.player.getMainHandItem());
    }
}
