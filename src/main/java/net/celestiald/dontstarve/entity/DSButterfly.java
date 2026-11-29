package net.celestiald.dontstarve.entity;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import javax.annotation.Nullable;
import net.celestiald.dontstarve.DSScale;
import net.celestiald.dontstarve.critter.Critters;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * Butterfly (DST prefab "butterfly", prefabs/butterfly.lua, brains/butterflybrain.lua,
 * components/pollinator.lua). A flying mob steered directly; the vanilla bee model is the
 * placeholder art.
 *
 * <ul>
 *   <li>Health 1; flies at the locomotor walk speed 4 (runs at 6 when scared).</li>
 *   <li>Brain: RunAway from a threat within 5 (until 10); at dusk and night, or when it has
 *       collected more than {@code collectcount} 5 flowers, it goes home to the nearest
 *       flower within SEE_FLOWER_DIST 30 and is removed there (ACTIONS.GOHOME); otherwise
 *       FindFlower: fly to the closest flower it has not pollinated, land for 3 +- 1 s and
 *       pollinate it; else wander within MAX_WANDER_DIST 20 of the nearest flower.</li>
 *   <li>Loot: butter (weight 0.1) or butterflywings (weight 5), one of them.</li>
 *   <li>Not saved (butterflyspawner StartTrackingFn: persists = false). Catching with a Bug
 *       Net and planting a held butterfly are not ported.</li>
 * </ul>
 */
public class DSButterfly extends PathfinderMob {

    public enum Mode { WANDER, FLEE, TO_FLOWER, LANDED, HOME }

    private static final double WALK_SPEED = 4;
    private static final double RUN_SPEED = 6;
    private static final double RUN_AWAY_DIST = 5;
    private static final double STOP_RUN_AWAY_DIST = 10;
    private static final int SEE_FLOWER_DIST = 30;
    private static final double MAX_WANDER_DIST = 20;
    /** pollinator.collectcount; HasCollectedEnough is #flowers > collectcount. */
    private static final int COLLECT_COUNT = 5;

    private Mode mode = Mode.WANDER;
    private final Set<BlockPos> pollinated = new HashSet<>();
    @Nullable
    private BlockPos flower;
    private BlockPos nearestFlower;
    /** The closest flower to pollinate next, refreshed with {@link #nearestFlower}. */
    @Nullable
    private BlockPos candidate;
    private int flowerScanTicks;
    private int landTicks;
    private Vec3 wanderTarget;
    private int wanderTicks;
    private boolean fleeing;

    public DSButterfly(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        xpReward = 0;
        setNoGravity(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, DSScale.stat(1))
                .add(Attributes.MOVEMENT_SPEED, 0.2);
    }

    public Mode mode() {
        return mode;
    }

    public int pollinatedCount() {
        return pollinated.size();
    }

    /** butterflyspawner: pollinate the flower it comes from first. */
    public void pollinate(BlockPos flower) {
        pollinated.add(flower.immutable());
    }

    /** pollinator:HasCollectedEnough. */
    private boolean collectedEnough() {
        return pollinated.size() > COLLECT_COUNT;
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return true;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected boolean isImmobile() {
        return false;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (tickCount % 5 == 0) {
            LivingEntity threat = Critters.nearestThreat(this, fleeing ? STOP_RUN_AWAY_DIST : RUN_AWAY_DIST);
            if (threat != null && !fleeing) {
                wakeUp();
            }
            fleeing = threat != null;
            if (fleeing) {
                wanderTarget = awayFrom(threat);
            }
        }
        if (flowerScanTicks-- <= 0) {
            flowerScanTicks = 20;
            nearestFlower = nearestFlower(false);
            candidate = nearestFlower(true);
        }
        if (fleeing) {
            mode = Mode.FLEE;
            fly(wanderTarget, RUN_SPEED);
            return;
        }
        if (mode == Mode.LANDED) {
            setDeltaMovement(Vec3.ZERO);
            if (--landTicks <= 0) {
                mode = Mode.WANDER;
            }
            return;
        }
        if (!Critters.isDay(level()) || collectedEnough()) {
            BlockPos home = nearestFlower;
            if (home != null && Critters.isFlower(level(), home)) {
                mode = Mode.HOME;
                if (arrived(home)) {
                    discard(); // ACTIONS.GOHOME: the butterfly lands on the flower and is removed
                } else {
                    fly(Vec3.atBottomCenterOf(home).add(0, 0.2, 0), WALK_SPEED);
                }
                return;
            }
        }
        BlockPos target = pickFlower();
        if (target != null) {
            mode = Mode.TO_FLOWER;
            if (arrived(target)) {
                pollinate(target);
                flower = null;
                mode = Mode.LANDED;
                landTicks = DSScale.ticks(2 + random.nextDouble() * 2); // GetRandomWithVariance(3, 1) DS s
                setPos(target.getX() + 0.5, target.getY() + 0.1, target.getZ() + 0.5);
                setDeltaMovement(Vec3.ZERO);
            } else {
                fly(Vec3.atBottomCenterOf(target).add(0, 0.2, 0), WALK_SPEED);
            }
            return;
        }
        mode = Mode.WANDER;
        wander();
    }

    private void wakeUp() {
        if (mode == Mode.LANDED) {
            mode = Mode.WANDER;
        }
    }

    private boolean arrived(BlockPos flowerPos) {
        return Vec3.atBottomCenterOf(flowerPos).add(0, 0.2, 0).distanceToSqr(position()) <= 0.8 * 0.8;
    }

    /** FindFlower:PickTarget: the closest flower not yet pollinated, not claimed by another butterfly. */
    @Nullable
    private BlockPos pickFlower() {
        if (flower != null && Critters.isFlower(level(), flower) && !pollinated.contains(flower)) {
            return flower;
        }
        flower = null;
        BlockPos closest = candidate;
        if (closest != null && Critters.isFlower(level(), closest) && !pollinated.contains(closest) && !claimed(closest)) {
            flower = closest;
        }
        return flower;
    }

    /**
     * GetClosestInstWithTag("flower", self, SEE_FLOWER_DIST); with {@code forPollination} only flowers
     * the butterfly has not pollinated yet (pollinator:CanPollinate) and no other butterfly has claimed.
     */
    @Nullable
    private BlockPos nearestFlower(boolean forPollination) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        List<BlockPos> flowers = new ArrayList<>(Critters.flowersAround(level(), blockPosition(), SEE_FLOWER_DIST));
        for (BlockPos pos : flowers) {
            double d = Vec3.atCenterOf(pos).distanceToSqr(position());
            if (d > SEE_FLOWER_DIST * (double) SEE_FLOWER_DIST || d >= bestDist) {
                continue;
            }
            if (forPollination && (pollinated.contains(pos) || claimed(pos))) {
                continue;
            }
            bestDist = d;
            best = pos;
        }
        return best;
    }

    private boolean claimed(BlockPos pos) {
        return !level().getEntitiesOfClass(DSButterfly.class, new net.minecraft.world.phys.AABB(pos).inflate(2),
                b -> b != this && pos.equals(b.flower)).isEmpty();
    }

    private Vec3 awayFrom(LivingEntity threat) {
        Vec3 away = position().subtract(threat.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 1.0E-4) {
            away = new Vec3(random.nextDouble() - 0.5, 0, random.nextDouble() - 0.5);
        }
        Vec3 target = position().add(away.normalize().scale(8));
        return new Vec3(target.x, hoverY(target.x, target.z), target.z);
    }

    /** A height 1.5 to 3 blocks above the ground at x, z. */
    private double hoverY(double x, double z) {
        return Critters.surface(level(), Mth.floor(x), Mth.floor(z)).getY() + 1.5 + random.nextDouble() * 1.5;
    }

    /** Wander(nearest flower, MAX_WANDER_DIST) with wander_dist 12. */
    private void wander() {
        if (wanderTarget == null || wanderTicks-- <= 0 || wanderTarget.distanceToSqr(position()) < 1.0) {
            wanderTicks = 40 + random.nextInt(60);
            Vec3 center = nearestFlower != null ? Vec3.atBottomCenterOf(nearestFlower) : position();
            double angle = random.nextDouble() * Math.PI * 2;
            double dist = 3 + random.nextDouble() * 9;
            double x = position().x + Math.cos(angle) * dist;
            double z = position().z + Math.sin(angle) * dist;
            Vec3 flat = new Vec3(x - center.x, 0, z - center.z);
            if (flat.length() > MAX_WANDER_DIST) {
                Vec3 clamped = flat.normalize().scale(MAX_WANDER_DIST);
                x = center.x + clamped.x;
                z = center.z + clamped.z;
            }
            wanderTarget = new Vec3(x, hoverY(x, z), z);
        }
        fly(wanderTarget, WALK_SPEED);
    }

    /** Steers towards {@code target} at {@code speed} blocks per second. */
    private void fly(Vec3 target, double speed) {
        Vec3 to = target.subtract(position());
        double dist = to.length();
        if (dist < 1.0E-3) {
            setDeltaMovement(Vec3.ZERO);
            return;
        }
        Vec3 wanted = to.scale(Math.min(speed / 20.0, dist) / dist);
        Vec3 velocity = getDeltaMovement().scale(0.5).add(wanted.scale(0.5));
        if (horizontalCollision) {
            velocity = velocity.add(0, 0.1, 0);
        }
        setDeltaMovement(velocity);
        if (velocity.horizontalDistanceSqr() > 1.0E-6) {
            float yaw = (float) (Mth.atan2(-velocity.x, velocity.z) * (180.0F / Math.PI));
            setYRot(yaw);
            yBodyRot = yaw;
            yHeadRot = yaw;
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.BEE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.BEE_DEATH;
    }
}
