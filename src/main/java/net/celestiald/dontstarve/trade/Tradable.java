package net.celestiald.dontstarve.trade;

import java.util.HashMap;
import java.util.Map;
import net.celestiald.dontstarve.DontStarveCraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The tradable component (components/tradable.lua) goldvalue of DST items, what the Pig King pays in gold
 * nuggets: TUNING.GOLD_VALUES.MEAT 1 (every raw, cooked and dried meat except monster and human meat), pig
 * skin 1, gold nugget 1, eggs 1, ... Keyed by prefab id and resolved lazily against the item registry, so items
 * that other parts of the mod add later count as soon as they exist. DST {@code goldnugget} is the vanilla nugget.
 */
public final class Tradable {

    private static final Map<String, Integer> BY_PREFAB = new HashMap<>();

    static {
        // meats.lua common(): tradable.goldvalue = GOLD_VALUES.MEAT (monster/human meat set it to 0)
        for (String meat : new String[] {"meat", "cookedmeat", "meat_dried", "smallmeat", "cookedsmallmeat", "smallmeat_dried",
                "drumstick", "drumstick_cooked", "batwing", "batwing_cooked", "plantmeat", "plantmeat_cooked"}) {
            BY_PREFAB.put(meat, 1);
        }
        BY_PREFAB.put("pigskin", 1);        // pigskin.lua:37
        BY_PREFAB.put("egg", 1);            // egg.lua:78
        BY_PREFAB.put("manrabbit_tail", 2); // manrabbit_tail.lua:41 MEAT * 2
        BY_PREFAB.put("trunk_summer", 1);   // trunk.lua
        BY_PREFAB.put("trunk_winter", 1);
        BY_PREFAB.put("trunk_cooked", 1);
        BY_PREFAB.put("slurperpelt", 1);    // slurperpelt.lua:36
        BY_PREFAB.put("fish", 1);           // fish.lua:94
        BY_PREFAB.put("eel", 5);            // eel.lua:87 RAREMEAT
    }

    /** The goldvalue of one item of the stack (0: not tradable for gold). */
    public static int goldValue(ItemStack stack) {
        if (stack.isEmpty()) {
            return 0;
        }
        if (stack.is(Items.GOLD_NUGGET)) {
            return 1; // goldnugget.lua:148
        }
        for (Map.Entry<String, Integer> e : BY_PREFAB.entrySet()) {
            Item item = BuiltInRegistries.ITEM.getOptional(DontStarveCraft.rl(e.getKey())).orElse(null);
            if (item != null && stack.is(item)) {
                return e.getValue();
            }
        }
        return 0;
    }

    private Tradable() {
    }
}
