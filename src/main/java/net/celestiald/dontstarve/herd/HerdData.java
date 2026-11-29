package net.celestiald.dontstarve.herd;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.celestiald.dontstarve.DSScale;
import net.celestiald.dontstarve.clock.DSClock;
import net.celestiald.dontstarve.entity.BabyBeefalo;
import net.celestiald.dontstarve.entity.Beefalo;
import net.celestiald.dontstarve.init.DSEntities;
import net.celestiald.dontstarve.world.WorldPhase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The beefalo herds of one level: DST's "beefaloherd" entities (prefabs/beefaloherd.lua) with their
 * herd (components/herd.lua) and mood (components/mood.lua) components. A herd is a point the
 * members wander around (knownlocations "herd"), a mood (mating season) and a baby timer; members
 * are the beefalo whose {@code herdId} is the herd's id (herdmember.lua). A beefalo without a herd
 * founds one {@link Beefalo#HERD_INIT_TICKS} after it exists and gathers the unowned beefalo around it.
 *
 * <ul>
 *   <li>BEEFALOHERD_RANGE 40: gather range, merge range; BEEFALOHERD_MAX_IN_RANGE 16; herd max size 12.</li>
 *   <li>Position: the average of the members within 20 that have no target (updaterange 20).</li>
 *   <li>Mood: after BEEFALO_MATING_SEASON_WAIT 20 days it lasts BEEFALO_MATING_SEASON_LENGTH 3 days,
 *       then waits again; in spring (mood season) the whole season long.</li>
 *   <li>In mood a baby beefalo is born every 1.5 to 2 days, offscreen only.</li>
 * </ul>
 */
public final class HerdData extends SavedData {

    private static final String NAME = "dontstarve_herds";

    public static final double GATHER_RANGE = 40.0;
    public static final int MAX_SIZE = 12;
    public static final int MAX_IN_RANGE = 16;
    private static final double UPDATE_RANGE = 20.0;
    public static final int MOOD_LENGTH_DAYS = 3;
    public static final int MOOD_WAIT_DAYS = 20;
    /** Distance a herd counts as "asleep" (no player near) for the offscreen baby spawn. */
    private static final double OFFSCREEN = 64.0;

    public static final class Herd {
        public final int id;
        public Vec3 pos;
        public boolean inMood;
        public boolean seasonMood;
        public int daysToChange = MOOD_WAIT_DAYS;
        /** Ticks to the next baby while in mood; -1 stopped. */
        public int babyTicks = -1;

        Herd(int id, Vec3 pos) {
            this.id = id;
            this.pos = pos;
        }
    }

    private final Map<Integer, Herd> herds = new HashMap<>();
    private int nextId = 1;
    private int lastCycle = Integer.MIN_VALUE;
    @Nullable
    private DSClock.Season lastSeason;

    public static HerdData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(HerdData::new, HerdData::load), NAME);
    }

    public Herd herd(int id) {
        return herds.get(id);
    }

    public List<Herd> all() {
        return new ArrayList<>(herds.values());
    }

    // ---- members ----

    public List<Beefalo> members(ServerLevel level, Herd herd) {
        return level.getEntitiesOfClass(Beefalo.class,
                new AABB(herd.pos.x - 96, level.getMinBuildHeight(), herd.pos.z - 96,
                        herd.pos.x + 96, level.getMaxBuildHeight(), herd.pos.z + 96),
                b -> b.herdId() == herd.id && b.isAlive());
    }

    /** herdmember:CreateHerd: a new herd at the beefalo that gathers the herdless beefalo around it. */
    public Herd createHerd(ServerLevel level, Beefalo founder) {
        Herd herd = new Herd(nextId++, founder.position());
        herds.put(herd.id, herd);
        applyMood(level, herd);
        gather(level, herd);
        setDirty();
        return herd;
    }

    /** herd:GatherNearbyMembers: herdless beefalo within the gather range join (the herd holds at most 12). */
    private void gather(ServerLevel level, Herd herd) {
        List<Beefalo> members = members(level, herd);
        int count = members.size();
        if (count >= MAX_SIZE) {
            return;
        }
        for (Beefalo b : level.getEntitiesOfClass(Beefalo.class, new AABB(BlockPos.containing(herd.pos)).inflate(GATHER_RANGE, 64, GATHER_RANGE),
                x -> x.isAlive() && x.position().distanceToSqr(herd.pos.x, x.getY(), herd.pos.z) <= GATHER_RANGE * GATHER_RANGE)) {
            if ((b.herdId() == 0 || herds.get(b.herdId()) == null) && count < MAX_SIZE) {
                b.setHerd(herd.id, herd.pos);
                count++;
            }
        }
    }

    /** herd:MergeNearbyHerds: a herd of fewer than 4 joins a neighbouring one when they fit together. */
    private void merge(ServerLevel level, Herd herd) {
        for (Herd other : all()) {
            if (other == herd || other.pos.distanceToSqr(herd.pos) > GATHER_RANGE * GATHER_RANGE) {
                continue;
            }
            List<Beefalo> mine = members(level, herd);
            List<Beefalo> theirs = members(level, other);
            if (theirs.size() < 4 && mine.size() + theirs.size() <= MAX_SIZE) {
                for (Beefalo b : theirs) {
                    b.setHerd(herd.id, herd.pos);
                }
                herds.remove(other.id);
                setDirty();
            }
        }
    }

    // ---- mood (components/mood.lua) ----

    private void applyMood(ServerLevel level, Herd herd) {
        DSClock.Season season = WorldPhase.season(level);
        if (season == DSClock.Season.SPRING) {
            setInMood(herd, true, true);
        }
    }

    /** mood:SetIsInMood. */
    public void setInMood(Herd herd, boolean inMood, boolean entireSeason) {
        if (herd.inMood != inMood || entireSeason) {
            herd.inMood = inMood;
            if (inMood) {
                herd.seasonMood = entireSeason;
                herd.daysToChange = entireSeason ? DSClock.Season.SPRING.length : MOOD_LENGTH_DAYS;
                // periodicspawner:SafeStart
                if (herd.babyTicks < 0) {
                    herd.babyTicks = babyDelay(null);
                }
            } else {
                if (!entireSeason) {
                    herd.seasonMood = false;
                    herd.daysToChange = MOOD_WAIT_DAYS;
                }
                herd.babyTicks = -1; // periodicspawner:Stop
            }
            setDirty();
        }
    }

    /** Test switch: every herd of the level enters or leaves the mood. */
    public void forceMood(boolean inMood) {
        for (Herd herd : herds.values()) {
            herd.seasonMood = false;
            setInMood(herd, inMood, false);
            herd.daysToChange = inMood ? MOOD_LENGTH_DAYS : MOOD_WAIT_DAYS;
        }
        setDirty();
    }

    /** SetRandomTimes(BEEFALO_MATING_SEASON_BABYDELAY 1.5 days, variance 0.5 day): base + random * variance. */
    private static int babyDelay(@Nullable net.minecraft.util.RandomSource random) {
        double r = random == null ? Math.random() : random.nextDouble();
        return DSScale.ticks(1.5 * 480.0 + r * 0.5 * 480.0);
    }

    private void onDayComplete(ServerLevel level, int days) {
        for (Herd herd : herds.values()) {
            herd.daysToChange -= days;
            if (herd.daysToChange <= 0) { // mood:CheckForMoodChange
                setInMood(herd, !herd.inMood, false);
            }
        }
        setDirty();
    }

    private void onSeasonChange(ServerLevel level, DSClock.Season season) {
        for (Herd herd : herds.values()) {
            if (season == DSClock.Season.SPRING) {
                setInMood(herd, true, true);
            } else if (herd.seasonMood) { // mood:ResetMood
                herd.seasonMood = false;
                herd.inMood = false;
                herd.daysToChange = MOOD_WAIT_DAYS;
                herd.babyTicks = -1;
            }
        }
        setDirty();
    }

    // ---- ticking ----

    public static void onServerTick(ServerTickEvent.Post event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            if (level.getGameTime() % 20 == 0) {
                get(level).tick(level);
            }
        }
    }

    private void tick(ServerLevel level) {
        if (herds.isEmpty()) {
            return;
        }
        int cycle = WorldPhase.cycles(level);
        if (lastCycle == Integer.MIN_VALUE) {
            lastCycle = cycle;
        } else if (cycle != lastCycle) {
            int days = Math.max(0, cycle - lastCycle);
            lastCycle = cycle;
            onDayComplete(level, days);
        }
        DSClock.Season season = WorldPhase.season(level);
        if (season != null && season != lastSeason) {
            if (lastSeason != null) {
                onSeasonChange(level, season);
            } else {
                for (Herd herd : herds.values()) {
                    applyMood(level, herd);
                }
            }
            lastSeason = season;
        }
        boolean slow = level.getGameTime() % 140 == 0;
        for (Herd herd : all()) {
            if (!level.isLoaded(BlockPos.containing(herd.pos))) {
                continue;
            }
            List<Beefalo> members = members(level, herd);
            if (members.isEmpty()) {
                herds.remove(herd.id); // herd:OnEmpty -> inst.Remove
                setDirty();
                continue;
            }
            for (Beefalo b : members) {
                b.setMood(herd.inMood);
            }
            if (slow) {
                gather(level, herd);
                merge(level, herd);
                updatePos(level, herd, members);
            }
            if (herd.babyTicks >= 0) {
                herd.babyTicks -= 20;
                if (herd.babyTicks <= 0) {
                    herd.babyTicks = trySpawnBaby(level, herd, members) ? babyDelay(level.random)
                            : (int) (DSScale.ticks(1.5 * 480.0) * 0.25);
                    setDirty();
                }
            }
        }
    }

    /** herd:OnUpdate position: the average of the members within the update range that are not fighting. */
    private void updatePos(ServerLevel level, Herd herd, List<Beefalo> members) {
        double sx = 0;
        double sz = 0;
        int n = 0;
        for (Beefalo b : members) {
            if (b.getTarget() == null && b.position().distanceToSqr(herd.pos.x, b.getY(), herd.pos.z) <= UPDATE_RANGE * UPDATE_RANGE) {
                sx += b.getX();
                sz += b.getZ();
                n++;
            }
        }
        if (n > 0) {
            herd.pos = new Vec3(sx / n, members.get(0).getY(), sz / n);
        }
        for (Beefalo b : members) {
            b.setHerdAnchor(herd.pos);
        }
        setDirty();
    }

    /**
     * beefaloherd.lua CanSpawn + periodicspawner:TrySpawn: only while no player is near, with room in the herd
     * (fewer than BEEFALOHERD_MAX_IN_RANGE herd members around, fewer than 6 baby beefalo within 20) and a
     * wild parent; the baby appears at the parent and joins the herd.
     */
    private boolean trySpawnBaby(ServerLevel level, Herd herd, List<Beefalo> members) {
        for (var player : level.players()) {
            if (player.position().distanceToSqr(herd.pos.x, player.getY(), herd.pos.z) < OFFSCREEN * OFFSCREEN) {
                return false;
            }
        }
        return spawnBaby(level, herd, members) != null;
    }

    /** The baby spawn itself (also used by the test command). */
    @Nullable
    public BabyBeefalo spawnBaby(ServerLevel level, Herd herd, List<Beefalo> members) {
        if (members.size() >= MAX_SIZE || members.isEmpty()) {
            return null;
        }
        int nearby = level.getEntitiesOfClass(Beefalo.class, new AABB(BlockPos.containing(herd.pos)).inflate(GATHER_RANGE, 64, GATHER_RANGE),
                b -> b.herdId() != 0 && b.isAlive()).size();
        if (nearby >= MAX_IN_RANGE) {
            return null;
        }
        Beefalo parent = members.get(0);
        long babies = level.getEntitiesOfClass(BabyBeefalo.class, parent.getBoundingBox().inflate(20.0), b -> b.isAlive()).size();
        if (babies >= 6) {
            return null;
        }
        BabyBeefalo baby = DSEntities.BABYBEEFALO.get().create(level);
        if (baby == null) {
            return null;
        }
        baby.moveTo(parent.getX(), parent.getY(), parent.getZ(), level.random.nextFloat() * 360.0F, 0.0F);
        baby.finalizeSpawn(level, level.getCurrentDifficultyAt(parent.blockPosition()), MobSpawnType.BREEDING, null);
        baby.setHerd(herd.id, herd.pos);
        level.addFreshEntity(baby);
        return baby;
    }

    // ---- persistence ----

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Herd h : herds.values()) {
            CompoundTag t = new CompoundTag();
            t.putInt("Id", h.id);
            t.putDouble("X", h.pos.x);
            t.putDouble("Y", h.pos.y);
            t.putDouble("Z", h.pos.z);
            t.putBoolean("InMood", h.inMood);
            t.putBoolean("SeasonMood", h.seasonMood);
            t.putInt("Days", h.daysToChange);
            t.putInt("Baby", h.babyTicks);
            list.add(t);
        }
        tag.put("Herds", list);
        tag.putInt("Next", nextId);
        tag.putInt("LastCycle", lastCycle);
        return tag;
    }

    private static HerdData load(CompoundTag tag, HolderLookup.Provider registries) {
        HerdData data = new HerdData();
        data.nextId = Math.max(1, tag.getInt("Next"));
        data.lastCycle = tag.contains("LastCycle") ? tag.getInt("LastCycle") : Integer.MIN_VALUE;
        for (var e : tag.getList("Herds", 10)) {
            CompoundTag t = (CompoundTag) e;
            Herd h = new Herd(t.getInt("Id"), new Vec3(t.getDouble("X"), t.getDouble("Y"), t.getDouble("Z")));
            h.inMood = t.getBoolean("InMood");
            h.seasonMood = t.getBoolean("SeasonMood");
            h.daysToChange = t.getInt("Days");
            h.babyTicks = t.getInt("Baby");
            data.herds.put(h.id, h);
        }
        return data;
    }
}
