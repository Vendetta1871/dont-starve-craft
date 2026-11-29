package net.celestiald.dontstarve.hive;

import java.util.function.BiConsumer;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/**
 * DST components/childspawner.lua: a home that keeps children inside, lets them out one per
 * spawn period while it is spawning, regrows one per regen period, calls everybody out on
 * demand (ReleaseAllChildren) and has an "emergency" stock of extra children that come out in
 * numbers of the players nearby (TrySpawnEmergencyChild). Children outside are the entities that
 * carry this home's position; periods are in ticks and carry the childspawner's 10 % variance.
 */
public final class ChildSpawner {

    public int inside;
    public int emergencyInside;
    public int max;
    public int maxEmergency;
    /** In ticks. */
    public int regenPeriod;
    public int spawnPeriod;
    public boolean spawning;
    public boolean regening = true;
    /** emergencydetectionradius in blocks; 0 disables emergency spawns. */
    public int emergencyRadius;
    /** Children are flying: they need no floor below the spawn spot. */
    public boolean flying;

    private final Supplier<EntityType<? extends Mob>> childType;
    @Nullable
    private final Supplier<EntityType<? extends Mob>> emergencyType;
    /** Called for every spawned child after it was added to the level (onspawned). */
    @Nullable
    public BiConsumer<ServerLevel, Mob> onSpawned;
    private int regenTimer;
    private int spawnTimer;

    public ChildSpawner(Supplier<EntityType<? extends Mob>> childType,
                        @Nullable Supplier<EntityType<? extends Mob>> emergencyType) {
        this.childType = childType;
        this.emergencyType = emergencyType;
    }

    // ---- configuration (SetMaxChildren & co) ----

    /** SetMaxChildren: the stock refills to the new maximum minus the children outside. */
    public void setMaxChildren(ServerLevel level, BlockPos pos, int newMax) {
        max = newMax;
        inside = Math.max(0, newMax - outside(level, pos, false));
    }

    public void setMaxEmergencyChildren(ServerLevel level, BlockPos pos, int newMax) {
        maxEmergency = newMax;
        emergencyInside = Math.max(0, newMax - outside(level, pos, true));
    }

    public void setPeriods(int regenTicks, int spawnTicks) {
        regenPeriod = regenTicks;
        spawnPeriod = spawnTicks;
    }

    /** StartSpawning: the next child may come out at once. */
    public void startSpawning() {
        if (!spawning) {
            spawning = true;
            spawnTimer = 0;
        }
    }

    public void stopSpawning() {
        spawning = false;
    }

    // ---- counting ----

    /** The children of this home that are out in the world (childrenoutside / emergencychildrenoutside). */
    public static java.util.List<Mob> children(ServerLevel level, BlockPos pos, boolean emergency) {
        return level.getEntitiesOfClass(Mob.class, new AABB(pos).inflate(96),
                mob -> mob.isAlive() && mob instanceof HiveChild child && pos.equals(child.hiveHome())
                        && child.isEmergencyChild() == emergency);
    }

    public static int outside(ServerLevel level, BlockPos pos, boolean emergency) {
        return children(level, pos, emergency).size();
    }

    public boolean isFull(ServerLevel level, BlockPos pos) {
        return inside + outside(level, pos, false) >= max;
    }

    /** NumChildren: inside plus outside. */
    public int numChildren(ServerLevel level, BlockPos pos) {
        return inside + outside(level, pos, false);
    }

    // ---- time ----

    private int next(int period, RandomSource random) {
        int variance = Math.max(1, period / 10);
        return Math.max(1, period + random.nextInt(2 * variance + 1) - variance);
    }

    /** One tick: the regen timer, and the spawn timer while spawning. */
    public void tick(ServerLevel level, BlockPos pos) {
        if (regening && --regenTimer <= 0) {
            regenTimer = next(regenPeriod, level.random);
            boolean full = inside + outside(level, pos, false) >= max;
            boolean emergencyFull = emergencyInside + outside(level, pos, true) >= maxEmergency;
            if (!full) {
                inside++;
            }
            if (!emergencyFull) {
                emergencyInside++;
            }
        }
        if (spawning && inside > 0 && --spawnTimer <= 0) {
            spawnTimer = next(spawnPeriod, level.random);
            spawnChild(level, pos, null, null, false);
        }
    }

    // ---- spawning ----

    /**
     * SpawnChild / SpawnEmergencyChild: lets one child out, set on {@code target}. {@code override}
     * replaces the default child type (ReleaseAllChildren(target, "killerbee")). Null when none is left.
     */
    @Nullable
    public Mob spawnChild(ServerLevel level, BlockPos pos, @Nullable LivingEntity target,
                          @Nullable EntityType<? extends Mob> override, boolean emergency) {
        if (emergency ? emergencyInside <= 0 : inside <= 0) {
            return null;
        }
        if (target != null && (target.isInvulnerable() || (target instanceof Player p && p.getAbilities().invulnerable))) {
            return null;
        }
        EntityType<? extends Mob> type = override != null ? override
                : emergency && emergencyType != null ? emergencyType.get() : childType.get();
        BlockPos spot = findSpot(level, pos);
        Mob child = type.create(level);
        if (spot == null || child == null) {
            return null;
        }
        child.moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, level.random.nextFloat() * 360.0F, 0.0F);
        child.finalizeSpawn(level, level.getCurrentDifficultyAt(spot), MobSpawnType.SPAWNER, null);
        if (child instanceof HiveChild hiveChild) {
            hiveChild.setHiveHome(pos.immutable(), emergency);
        }
        if (target != null) {
            child.setTarget(target);
        }
        level.addFreshEntity(child);
        if (emergency) {
            emergencyInside--;
        } else {
            inside--;
        }
        if (onSpawned != null) {
            onSpawned.accept(level, child);
        }
        return child;
    }

    /**
     * ReleaseAllChildren: everybody inside comes out, optionally as another type and set on a
     * target; then the emergency children up to the number of players nearby.
     */
    public int releaseAll(ServerLevel level, BlockPos pos, @Nullable LivingEntity target,
                          @Nullable EntityType<? extends Mob> override) {
        int released = 0;
        for (int guard = inside; guard > 0 && inside > 0; guard--) {
            if (spawnChild(level, pos, target, override, false) != null) {
                released++;
            }
        }
        int commit = emergencyCommit(level, pos);
        for (int guard = emergencyInside; guard > 0 && emergencyInside > 0 && outside(level, pos, true) < commit; guard--) {
            if (spawnChild(level, pos, target, override, true) != null) {
                released++;
            }
        }
        return released;
    }

    /** UpdateMaxEmergencyCommit: RoundBiasedDown(#players within the emergency radius * 1). */
    private int emergencyCommit(ServerLevel level, BlockPos pos) {
        if (emergencyRadius <= 0) {
            return 0;
        }
        return level.getEntitiesOfClass(Player.class, new AABB(pos).inflate(emergencyRadius),
                p -> p.isAlive() && !p.isSpectator() && !net.celestiald.dontstarve.survive.GhostState.isGhost(p)
                        && p.distanceToSqr(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5) <= (double) emergencyRadius * emergencyRadius).size();
    }

    /** TrySpawnEmergencyChild: one extra child per player within the emergency radius at most. */
    @Nullable
    public Mob trySpawnEmergencyChild(ServerLevel level, BlockPos pos, @Nullable LivingEntity target) {
        if (outside(level, pos, true) >= emergencyCommit(level, pos)) {
            return null;
        }
        return spawnChild(level, pos, target, null, true);
    }

    /** TakeInChild / AddChildrenInside: a child walked home. */
    public void takeIn(boolean emergency) {
        if (emergency) {
            emergencyInside = Math.min(maxEmergency, emergencyInside + 1);
        } else {
            inside = Math.min(max, inside + 1);
        }
    }

    /**
     * FindWalkableOffset-like: a random horizontal offset around the home, then the floor is searched
     * vertically at that column (so uneven ground does not make most random picks fail).
     */
    @Nullable
    private BlockPos findSpot(ServerLevel level, BlockPos home) {
        RandomSource random = level.random;
        for (int attempt = 0; attempt < 24; attempt++) {
            int dx = random.nextInt(5) - 2;
            int dz = random.nextInt(5) - 2;
            for (int dy = 1; dy >= -2; dy--) {
                BlockPos candidate = home.offset(dx, dy, dz);
                if (candidate.equals(home)) {
                    continue;
                }
                boolean floor = flying || level.getBlockState(candidate.below()).isSolidRender(level, candidate.below());
                if (floor && level.getBlockState(candidate).getCollisionShape(level, candidate).isEmpty()
                        && level.getBlockState(candidate.above()).getCollisionShape(level, candidate.above()).isEmpty()) {
                    return candidate;
                }
            }
        }
        return null;
    }

    // ---- persistence (childspawner OnSave / OnLoad) ----

    public void save(CompoundTag tag) {
        tag.putInt("Inside", inside);
        tag.putInt("EmergencyInside", emergencyInside);
        tag.putInt("Max", max);
        tag.putInt("MaxEmergency", maxEmergency);
        tag.putInt("RegenTimer", regenTimer);
        tag.putInt("SpawnTimer", spawnTimer);
        tag.putBoolean("Spawning", spawning);
    }

    public void load(CompoundTag tag) {
        if (tag.contains("Inside")) {
            inside = tag.getInt("Inside");
            emergencyInside = tag.getInt("EmergencyInside");
            max = tag.getInt("Max");
            maxEmergency = tag.getInt("MaxEmergency");
            regenTimer = tag.getInt("RegenTimer");
            spawnTimer = tag.getInt("SpawnTimer");
            spawning = tag.getBoolean("Spawning");
        }
    }
}
