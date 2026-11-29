package net.celestiald.dontstarve.world;

import net.celestiald.dontstarve.DSRefs;
import net.celestiald.dontstarve.clock.DSClock;
import net.celestiald.dontstarve.clock.RunClock;
import net.minecraft.world.level.Level;

/**
 * The DST world state (TheWorld.state.isnight, isfullmoon, cycles) the herd and pig AI reads: the run
 * clock on the islands, plain Minecraft time elsewhere.
 */
public final class WorldPhase {

    /** TheWorld.state.isnight: the night phase of the day (dusk is not night). */
    public static boolean isNight(Level level) {
        if (level.dimension().equals(DSRefs.ISLANDS) && level.getServer() != null) {
            return RunClock.state(level.getServer()).phase() == DSClock.Phase.NIGHT;
        }
        return level.isNight();
    }

    /** TheWorld.state.isfullmoon (worldstate.lua:77): a night under the full moon. */
    public static boolean isFullMoonNight(Level level) {
        if (level.dimension().equals(DSRefs.ISLANDS) && level.getServer() != null) {
            return RunClock.state(level.getServer()).isFullMoonNight();
        }
        return level.isNight() && level.getMoonPhase() == 0;
    }

    /** TheWorld.state.cycles: days completed. */
    public static int cycles(Level level) {
        if (level.dimension().equals(DSRefs.ISLANDS) && level.getServer() != null) {
            return RunClock.state(level.getServer()).day().cycles();
        }
        return (int) (level.getDayTime() / 24000L);
    }

    /** The current season, or null outside the islands. */
    public static DSClock.Season season(Level level) {
        if (level.dimension().equals(DSRefs.ISLANDS) && level.getServer() != null) {
            return RunClock.state(level.getServer()).day().season();
        }
        return null;
    }

    /** Ticks left until the day ends (TOTAL_DAY_TIME * (1 - time)). */
    public static int ticksLeftInDay(Level level) {
        if (level.dimension().equals(DSRefs.ISLANDS) && level.getServer() != null) {
            return (int) (DSClock.DAY_TICKS * (1.0F - RunClock.state(level.getServer()).dayFraction()));
        }
        return (int) (24000L - level.getDayTime() % 24000L);
    }

    private WorldPhase() {
    }
}
