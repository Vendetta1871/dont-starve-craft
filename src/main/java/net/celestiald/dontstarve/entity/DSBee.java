package net.celestiald.dontstarve.entity;

import net.celestiald.dontstarve.DSScale;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.celestiald.dontstarve.fire.DSFire;
import net.celestiald.dontstarve.hive.HiveChild;
import net.celestiald.dontstarve.hive.HiveHome;
import net.celestiald.dontstarve.hive.HiveTime;
import net.celestiald.dontstarve.init.DSEntities;
import net.celestiald.dontstarve.survive.GhostState;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;

/**
 * Bee and Killer Bee (DST prefabs "bee" and "killerbee", prefabs/bee.lua, brains/beebrain.lua,
 * brains/killerbeebrain.lua, brains/beecommon.lua). Own entity types, vanilla bee model and skin as a
 * placeholder. Both: BEE_HEALTH 100 -> 13.3, BEE_DAMAGE 10 -> 1.33, attack period 2 s.
 *
 * The worker bee leaves its hive by day, flies to flowers within 30 and pollinates them (it remembers
 * the flowers; more than {@link #COLLECT_COUNT} make it full of pollen) and goes home when it is night,
 * winter or when full. It only fights back (in spring it also bites anything within 4). When a bee is
 * attacked it, its hive and the bees within 30 turn on the attacker (OnAttacked): the hive sends out
 * everybody as killer bees. The killer bee attacks players within 8 and goes home when it has no target.
 * Loot: honey or stinger, one random (weights 1 and 5).
 */
public class DSBee extends PathfinderMob implements HiveChild {

    private static final double RUN_SPEED = 6;
    /** pollinator.collectcount. */
    public static final int COLLECT_COUNT = 5;
    private static final int SEE_FLOWER_DIST = 30;
    private static final int SHARE_TARGET_DIST = 30;
    private static final int MAX_TARGET_SHARES = 10;
    private static final int MAX_WANDER_DIST = 32;

    @Nullable
    private BlockPos home;
    private boolean emergency;
    /** Where a homeless bee hangs about. */
    @Nullable
    private Vec3 wanderCenter;
    /** pollinator.flowers: the flowers this bee has pollinated. */
    private final List<BlockPos> flowers = new ArrayList<>();

    public DSBee(EntityType<? extends DSBee> type, Level level) {
        super(type, level);
        this.moveControl = new FlyingMoveControl(this, 20, true);
        setPathfindingMalus(PathType.DANGER_FIRE, -1.0F);
        setPathfindingMalus(PathType.WATER, -1.0F);
        xpReward = 1;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, DSScale.stat(100))
                .add(Attributes.ATTACK_DAMAGE, DSScale.stat(10))
                .add(Attributes.FLYING_SPEED, 0.6)
                .add(Attributes.MOVEMENT_SPEED, 0.3)
                .add(Attributes.FOLLOW_RANGE, 25.0);
    }

    public boolean isKiller() {
        return getType() == DSEntities.KILLERBEE.get();
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation navigation = new FlyingPathNavigation(this, level);
        navigation.setCanOpenDoors(false);
        navigation.setCanFloat(false);
        navigation.setCanPassDoors(true);
        return navigation;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    // ---- home ----

    @Nullable
    @Override
    public BlockPos hiveHome() {
        return home;
    }

    @Override
    public void setHiveHome(@Nullable BlockPos home, boolean emergency) {
        this.home = home;
        this.emergency = emergency;
    }

    @Override
    public boolean isEmergencyChild() {
        return emergency;
    }

    /** The hive this bee can go back to: it exists, is not burning (beecommon.GoHomeAction). */
    @Nullable
    private HiveHome liveHome() {
        if (home != null && level() instanceof ServerLevel server && server.getBlockEntity(home) instanceof HiveHome hive
                && !DSFire.isBurning(server, home)) {
            return hive;
        }
        return null;
    }

    public boolean hasCollectedEnough() {
        return flowers.size() > COLLECT_COUNT;
    }

    public List<BlockPos> flowers() {
        return flowers;
    }

    private Vec3 center() {
        if (home != null) {
            return Vec3.atCenterOf(home);
        }
        if (wanderCenter == null) {
            wanderCenter = position();
        }
        return wanderCenter;
    }

    // ---- brain ----

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new BeeAttackGoal(this));
        goalSelector.addGoal(2, new GoHomeGoal(this));
        goalSelector.addGoal(3, new PollinateGoal(this));
        goalSelector.addGoal(5, new WanderGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 20, false, false,
                entity -> entity instanceof Player player && !GhostState.isGhost(player)) {
            @Override
            protected double getFollowDistance() {
                // KillerRetarget 8, SpringBeeRetarget 4 (spring only)
                return isKiller() ? HiveTime.springCombatMod(mob.level(), 8) : 4;
            }

            @Override
            public boolean canUse() {
                return (isKiller() || HiveTime.isSpring(mob.level())) && super.canUse();
            }
        });
    }

    /** beecommon.OnAttacked: take the attacker as target, call the hive out and share the target. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && source.getEntity() instanceof LivingEntity attacker && attacker != this && level() instanceof ServerLevel server) {
            setTarget(attacker);
            int shares = MAX_TARGET_SHARES;
            HiveHome hive = liveHome();
            if (hive != null) {
                shares -= hive.childrenInside();
                hive.childAttacked(server, attacker);
            }
            for (DSBee other : server.getEntitiesOfClass(DSBee.class, getBoundingBox().inflate(SHARE_TARGET_DIST))) {
                if (shares <= 0) {
                    break;
                }
                // bees of other hives are left alone
                boolean sameHome = home == null || other.home == null || home.equals(other.home);
                if (other != this && other.isAlive() && sameHome && other.getTarget() == null) {
                    other.setTarget(attacker);
                    shares--;
                }
            }
        }
        return hurt;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (home != null) {
            tag.put("Home", NbtUtils.writeBlockPos(home));
        }
        tag.putBoolean("Emergency", emergency);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        home = NbtUtils.readBlockPos(tag, "Home").orElse(null);
        emergency = tag.getBoolean("Emergency");
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.BEE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.BEE_DEATH;
    }

    /** Melee with the 2 s attack period (BEE_ATTACK_PERIOD). */
    private static final class BeeAttackGoal extends MeleeAttackGoal {

        BeeAttackGoal(DSBee bee) {
            super(bee, 1.0, true);
        }

        @Override
        protected int getAttackInterval() {
            return adjustedTickDelay(40);
        }
    }

    /** beecommon.GoHomeAction: killer bees whenever they have no target; workers at night, in winter or full of pollen. */
    private static final class GoHomeGoal extends Goal {

        private final DSBee bee;

        GoHomeGoal(DSBee bee) {
            this.bee = bee;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (bee.getTarget() != null || bee.liveHome() == null) {
                return false;
            }
            if (bee.isKiller()) {
                return true;
            }
            return !HiveTime.isDay(bee.level()) || HiveTime.isWinter(bee.level()) || bee.hasCollectedEnough();
        }

        @Override
        public void tick() {
            HiveHome hive = bee.liveHome();
            BlockPos home = bee.home;
            if (hive == null || home == null || !(bee.level() instanceof ServerLevel server)) {
                return;
            }
            if (bee.position().distanceToSqr(Vec3.atCenterOf(home)) < 2.25) {
                if (hive.takeIn(server, bee)) {
                    bee.discard();
                }
                return;
            }
            if (bee.getNavigation().isDone()) {
                bee.getNavigation().moveTo(home.getX() + 0.5, home.getY() + 0.5, home.getZ() + 0.5, 1.0);
            }
        }
    }

    /** brains/findflower: fly to the nearest flower not yet pollinated, land on it and pollinate it. */
    private static final class PollinateGoal extends Goal {

        private final DSBee bee;
        @Nullable
        private BlockPos flower;
        private int landed;
        private int searchCooldown;

        PollinateGoal(DSBee bee) {
            this.bee = bee;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (bee.isKiller() || bee.getTarget() != null || !HiveTime.isDay(bee.level())
                    || HiveTime.isWinter(bee.level()) || bee.hasCollectedEnough() || searchCooldown-- > 0) {
                return false;
            }
            searchCooldown = 40;
            flower = findFlower();
            return flower != null;
        }

        @Override
        public boolean canContinueToUse() {
            return flower != null && bee.getTarget() == null && bee.level().getBlockState(flower)
                    .getBlock() instanceof net.celestiald.dontstarve.world.FlowerBlock;
        }

        @Override
        public void start() {
            landed = 0;
        }

        @Override
        public void tick() {
            if (flower == null) {
                return;
            }
            Vec3 spot = new Vec3(flower.getX() + 0.5, flower.getY() + 0.4, flower.getZ() + 0.5);
            if (bee.position().distanceToSqr(spot) < 1.5) {
                // pollinate state: land for GetRandomWithVariance(3, 1) s
                bee.getNavigation().stop();
                bee.setDeltaMovement(Vec3.ZERO);
                if (landed == 0) {
                    landed = 1 + (int) ((2 + bee.random.nextDouble() * 2) * 20);
                }
                if (--landed <= 1) {
                    bee.flowers.add(flower.immutable());
                    flower = null;
                    landed = 0;
                }
            } else if (bee.getNavigation().isDone()) {
                bee.getNavigation().moveTo(spot.x, spot.y, spot.z, 1.0);
            }
        }

        @Override
        public void stop() {
            flower = null;
        }

        /** GetClosestInstWithTag("flower", 30) among the flowers not pollinated yet; sampled columns keep it cheap. */
        @Nullable
        private BlockPos findFlower() {
            Level level = bee.level();
            BlockPos best = null;
            double bestDist = Double.MAX_VALUE;
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int i = 0; i < 160; i++) {
                double angle = bee.random.nextDouble() * Math.PI * 2;
                double dist = Math.sqrt(bee.random.nextDouble()) * SEE_FLOWER_DIST;
                int x = (int) Math.floor(bee.getX() + Math.cos(angle) * dist);
                int z = (int) Math.floor(bee.getZ() + Math.sin(angle) * dist);
                for (int dy = -4; dy <= 4; dy++) {
                    cursor.set(x, bee.getBlockY() + dy, z);
                    if (level.getBlockState(cursor).getBlock() instanceof net.celestiald.dontstarve.world.FlowerBlock
                            && !bee.flowers.contains(cursor)) {
                        double d = cursor.distSqr(bee.blockPosition());
                        if (d < bestDist) {
                            bestDist = d;
                            best = cursor.immutable();
                        }
                    }
                }
            }
            return best;
        }
    }

    /** Wander(home, MAX_WANDER_DIST 32): drift around the hive. */
    private static final class WanderGoal extends Goal {

        private final DSBee bee;

        WanderGoal(DSBee bee) {
            this.bee = bee;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return bee.getNavigation().isDone() && bee.random.nextInt(20) == 0;
        }

        @Override
        public boolean canContinueToUse() {
            return !bee.getNavigation().isDone();
        }

        @Override
        public void start() {
            Vec3 center = bee.center();
            double x = bee.getX() + (bee.random.nextDouble() - 0.5) * 16;
            double z = bee.getZ() + (bee.random.nextDouble() - 0.5) * 16;
            double dx = x - center.x;
            double dz = z - center.z;
            if (dx * dx + dz * dz > MAX_WANDER_DIST * MAX_WANDER_DIST) {
                x = center.x + (bee.random.nextDouble() - 0.5) * 8;
                z = center.z + (bee.random.nextDouble() - 0.5) * 8;
            }
            int ground = bee.level().getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
            double y = ground + 1 + bee.random.nextDouble() * 3;
            bee.getNavigation().moveTo(x, y, z, 0.7);
        }
    }
}
