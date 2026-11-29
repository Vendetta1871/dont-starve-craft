package net.celestiald.dontstarve.hive;

import net.celestiald.dontstarve.DSRefs;
import net.celestiald.dontstarve.clock.DSClock;
import net.celestiald.dontstarve.clock.RunClock;
import net.minecraft.world.level.Level;

/** World-state queries of the childspawner owners (TheWorld.state.isday / iswinter / isspring). */
public final class HiveTime {

    /** TUNING.SPRING_COMBAT_MOD. */
    public static final double SPRING_COMBAT_MOD = 1.33;

    public static boolean isDay(Level level) {
        return RunClock.isDay(level);
    }

    public static DSClock.Season season(Level level) {
        if (level.dimension().equals(DSRefs.ISLANDS) && level.getServer() != null) {
            return RunClock.state(level.getServer()).day().season();
        }
        return DSClock.Season.AUTUMN;
    }

    public static boolean isWinter(Level level) {
        return season(level) == DSClock.Season.WINTER;
    }

    public static boolean isSpring(Level level) {
        return season(level) == DSClock.Season.SPRING;
    }

    /** SpringCombatMod (util.lua): combat numbers grow by 1.33 in spring. */
    public static double springCombatMod(Level level, double amount) {
        return isSpring(level) ? amount * SPRING_COMBAT_MOD : amount;
    }

    private HiveTime() {
    }
}
