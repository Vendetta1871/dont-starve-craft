package net.celestiald.dontstarve.entity;

import java.util.EnumSet;
import java.util.List;
import javax.annotation.Nullable;
import net.celestiald.dontstarve.DSScale;
import net.celestiald.dontstarve.DontStarveCraft;
import net.celestiald.dontstarve.critter.Critters;
import net.celestiald.dontstarve.survive.SanityAura;
import net.celestiald.dontstarve.world.RabbitHoleBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/**
 * Rabbit (DST prefab "rabbit", prefabs/rabbit.lua, brains/rabbitbrain.lua). Our own mob; the
 * vanilla rabbit model and skins are placeholders until DS art exists.
 *
 * <ul>
 *   <li>Health RABBIT_HEALTH 25, runs at RABBIT_RUN_SPEED 5, wanders at the locomotor walk
 *       speed 4 within MAX_WANDER_DIST 20 of its hole.</li>
 *   <li>Brain: a threat within AVOID_PLAYER_DIST 3 makes it run away until 6; one within
 *       SEE_PLAYER_DIST 5 makes it run into its hole (RunAway with runhome) or, without a
 *       hole, away until STOP_RUN_DIST 10; at dusk and night, and after a rabbit nearby was
 *       attacked (OnAttacked: up to 5 rabbits within 30 get "gohome"), it goes home.</li>
 *   <li>Look: normal brown, winter white in winter (OnIsWinter), and the beardling when the
 *       nearest player is crazy (IsCrazyGuy: sanity at or below BEARDLING_SANITY 0.4). DST
 *       swaps the build per viewer on the client; the server-side port uses the nearest
 *       player within {@link Critters#BEARDLING_VIEW_RANGE} blocks. The sanity aura
 *       -SANITYAURA_MED, the cooking product and the loot are decided per observer, chef
 *       and killer exactly as in DST (CalcSanityAura, LootSetupFunction).</li>
 *   <li>Loot: smallmeat; a beardling killed by a crazy player drops one of beardhair
 *       (weight .5), monstermeat (1), nightmarefuel (1) (SetBeardlingLoot).</li>
 * </ul>
 */
public class DSRabbit extends PathfinderMob implements SanityAura {

    public static final int LOOK_NORMAL = 0;
    public static final int LOOK_WINTER = 1;
    public static final int LOOK_BEARDLING = 2;

    private static final EntityDataAccessor<Integer> LOOK =
            SynchedEntityData.defineId(DSRabbit.class, EntityDataSerializers.INT);

    /** TUNING.RABBIT_RUN_SPEED. */
    private static final double RUN_SPEED = 5;
    /** The locomotor default walk speed (components/locomotor.lua:300). */
    private static final double WALK_SPEED = 4;
    private static final double AVOID_PLAYER_DIST = 3;
    private static final double AVOID_PLAYER_STOP = 6;
    private static final double SEE_PLAYER_DIST = 5;
    private static final double STOP_RUN_DIST = 10;
    private static final double MAX_WANDER_DIST = 20;
    /** OnAttacked: FindEntities radius 30, at most 5 rabbits. */
    private static final double ALERT_RADIUS = 30;
    private static final int ALERT_MAX = 5;
    /** -SANITYAURA_MED (tuning.lua:2208): 100/(30*5) sanity per DS s at distance 1. */
    private static final float AURA = -100.0F / (30 * 5);
    /** How long a "gohome" order lasts when the hole is out of reach. */
    private static final int GO_HOME_TICKS = 20 * 30;

    private static final ResourceKey<LootTable> BEARDLING_LOOT =
            ResourceKey.create(Registries.LOOT_TABLE, DontStarveCraft.rl("entities/rabbit_beardling"));

    @Nullable
    private BlockPos home;
    private BlockPos anchor;
    private int goHomeTicks;
    /** The killer of this rabbit was crazy: the beardling loot table applies (die). */
    private boolean beardlingLoot;
    private String mode = "idle";

    public DSRabbit(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        xpReward = 0;
        anchor = blockPosition();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, DSScale.stat(25))
                .add(Attributes.MOVEMENT_SPEED, DSScale.mobSpeed(RUN_SPEED))
                .add(Attributes.FOLLOW_RANGE, 24.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LOOK, LOOK_NORMAL);
    }

    public int look() {
        return entityData.get(LOOK);
    }

    public void setHome(@Nullable BlockPos home) {
        this.home = home;
        if (home != null) {
            anchor = home;
        }
    }

    @Nullable
    public BlockPos getHome() {
        return home;
    }

    /** The brain node the rabbit is in right now: idle, fleeing, home (heading to its hole). */
    public String mode() {
        return mode;
    }

    /** The "gohome" event: head for the hole for a while. */
    public void orderHome() {
        goHomeTicks = GO_HOME_TICKS;
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new AvoidGoal());
        goalSelector.addGoal(2, new SeeGoal());
        goalSelector.addGoal(3, new GoHomeGoal());
        goalSelector.addGoal(4, new WanderGoal());
    }

    // --- look (OnWake / OnIsWinter / the crazy observer) ---

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && tickCount % 10 == 0) {
            int target = LOOK_NORMAL;
            if (Critters.isWinter(level())) {
                target = LOOK_WINTER;
            }
            Player viewer = level().getNearestPlayer(this, Critters.BEARDLING_VIEW_RANGE);
            if (viewer != null && Critters.isCrazy(viewer)) {
                target = LOOK_BEARDLING;
            }
            if (target != look()) {
                entityData.set(LOOK, target);
            }
        }
    }

    /** rabbit.lua CalcSanityAura: crazy observers are drained by -SANITYAURA_MED. */
    @Override
    public float sanityAura(Player observer) {
        return Critters.isCrazy(observer) ? AURA : 0.0F;
    }

    // --- loot (LootSetupFunction: the killer decides) ---

    @Override
    public void die(DamageSource source) {
        beardlingLoot = Critters.isCrazy(source.getEntity());
        super.die(source);
    }

    /** The beardling table replaces the rabbit table when a crazy player is the killer (SetBeardlingLoot). */
    @Override
    protected void dropFromLootTable(DamageSource source, boolean hitByPlayer) {
        if (!beardlingLoot || !(level() instanceof ServerLevel server)) {
            super.dropFromLootTable(source, hitByPlayer);
            return;
        }
        LootTable table = server.getServer().reloadableRegistries().getLootTable(BEARDLING_LOOT);
        LootParams.Builder builder = new LootParams.Builder(server)
                .withParameter(LootContextParams.THIS_ENTITY, this)
                .withParameter(LootContextParams.ORIGIN, position())
                .withParameter(LootContextParams.DAMAGE_SOURCE, source)
                .withOptionalParameter(LootContextParams.ATTACKING_ENTITY, source.getEntity())
                .withOptionalParameter(LootContextParams.DIRECT_ATTACKING_ENTITY, source.getDirectEntity());
        table.getRandomItems(builder.create(LootContextParamSets.ENTITY), getLootTableSeed(), this::spawnAtLocation);
    }

    // --- home and alerts ---

    /** rabbit.lua OnAttacked: up to 5 rabbits within 30 blocks are told to go home. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide) {
            List<DSRabbit> near = level().getEntitiesOfClass(DSRabbit.class, getBoundingBox().inflate(ALERT_RADIUS),
                    r -> r.isAlive() && r.distanceToSqr(this) <= ALERT_RADIUS * ALERT_RADIUS);
            for (int i = 0; i < Math.min(near.size(), ALERT_MAX); i++) {
                near.get(i).orderHome();
            }
        }
        return hurt;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (reason == RemovalReason.KILLED && home != null && !level().isClientSide) {
            RabbitHoleBlock.childKilled(level(), home, this);
        }
        super.remove(reason);
    }

    /** spawner:GoHome: the rabbit enters its hole; false (and the home is forgotten) when the hole is gone. */
    private boolean enterHole() {
        if (home != null && RabbitHoleBlock.takeBack(level(), home, this)) {
            discard();
            return true;
        }
        home = null;
        goHomeTicks = 0;
        return false;
    }

    private boolean hasHome() {
        return home != null && level().isLoaded(home) && level().getBlockEntity(home) instanceof RabbitHoleBlock.RabbitHoleBlockEntity;
    }

    private void runTo(Vec3 target) {
        getNavigation().moveTo(target.x, target.y, target.z, 1.0);
    }

    private void runToHome() {
        runTo(Vec3.atBottomCenterOf(home));
    }

    /** Blocks from the rabbit to its hole centre; at most this and it counts as arrived (the hole is flat). */
    private boolean atHome() {
        return home != null && distanceToSqr(Vec3.atBottomCenterOf(home)) <= 1.5 * 1.5;
    }

    private void runAwayFrom(LivingEntity threat) {
        Vec3 away = DefaultRandomPos.getPosAway(this, 14, 6, threat.position());
        if (away != null) {
            runTo(away);
        }
    }

    /** RunAway(AVOID_PLAYER_DIST 3, AVOID_PLAYER_STOP 6): straight away from a close threat. */
    private final class AvoidGoal extends Goal {

        @Nullable
        private LivingEntity threat;

        AvoidGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            threat = Critters.nearestThreat(DSRabbit.this, AVOID_PLAYER_DIST);
            return threat != null;
        }

        @Override
        public boolean canContinueToUse() {
            threat = Critters.nearestThreat(DSRabbit.this, AVOID_PLAYER_STOP);
            return threat != null;
        }

        @Override
        public void start() {
            mode = "fleeing";
        }

        @Override
        public void tick() {
            if (threat != null && (getNavigation().isDone() || tickCount % 10 == 0)) {
                runAwayFrom(threat);
            }
        }

        @Override
        public void stop() {
            mode = "idle";
        }
    }

    /** RunAway(SEE_PLAYER_DIST 5, STOP_RUN_DIST 10, runhome): into the hole, or away without one. */
    private final class SeeGoal extends Goal {

        @Nullable
        private LivingEntity threat;

        SeeGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            threat = Critters.nearestThreat(DSRabbit.this, SEE_PLAYER_DIST);
            return threat != null;
        }

        @Override
        public boolean canContinueToUse() {
            threat = Critters.nearestThreat(DSRabbit.this, STOP_RUN_DIST);
            return threat != null;
        }

        @Override
        public void start() {
            mode = "fleeing";
        }

        @Override
        public void tick() {
            if (hasHome()) {
                if (atHome()) {
                    enterHole();
                } else if (getNavigation().isDone() || tickCount % 10 == 0) {
                    runToHome();
                }
            } else if (threat != null && (getNavigation().isDone() || tickCount % 10 == 0)) {
                runAwayFrom(threat);
            }
        }

        @Override
        public void stop() {
            mode = "idle";
        }
    }

    /** The "gohome" event, and dusk and night: run into the hole (DoAction GoHomeAction, run = true). */
    private final class GoHomeGoal extends Goal {

        GoHomeGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return (goHomeTicks > 0 || !Critters.isDay(level())) && hasHome();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void start() {
            mode = "home";
        }

        @Override
        public void tick() {
            if (goHomeTicks > 0) {
                goHomeTicks--;
            }
            if (atHome()) {
                enterHole();
            } else if (getNavigation().isDone() || tickCount % 20 == 0) {
                runToHome();
            }
        }

        @Override
        public void stop() {
            mode = "idle";
        }
    }

    /** Wander(home, MAX_WANDER_DIST 20) with the default times: walk 2-5 s, wait 1-4 s. */
    private final class WanderGoal extends Goal {

        private int walkTicks;
        private int waitTicks;

        WanderGoal() {
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (waitTicks > 0) {
                waitTicks--;
                return false;
            }
            return true;
        }

        @Override
        public boolean canContinueToUse() {
            return walkTicks > 0 && !getNavigation().isDone();
        }

        @Override
        public void start() {
            walkTicks = (int) ((2 + random.nextDouble() * 3) * 20);
            Vec3 target;
            if (anchor.distSqr(blockPosition()) > MAX_WANDER_DIST * MAX_WANDER_DIST) {
                target = DefaultRandomPos.getPosTowards(DSRabbit.this, 10, 4, Vec3.atBottomCenterOf(anchor), Math.PI / 2);
            } else {
                target = LandRandomPos.getPos(DSRabbit.this, 12, 4);
            }
            if (target != null) {
                getNavigation().moveTo(target.x, target.y, target.z, DSScale.speedModifier(WALK_SPEED, RUN_SPEED));
            }
        }

        @Override
        public void tick() {
            walkTicks--;
        }

        @Override
        public void stop() {
            getNavigation().stop();
            waitTicks = (int) ((1 + random.nextDouble() * 3) * 20);
        }
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.RABBIT_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.RABBIT_DEATH;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (home != null) {
            tag.put("Home", NbtUtils.writeBlockPos(home));
        }
        tag.put("Anchor", NbtUtils.writeBlockPos(anchor));
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        home = NbtUtils.readBlockPos(tag, "Home").orElse(null);
        anchor = NbtUtils.readBlockPos(tag, "Anchor").orElse(blockPosition());
    }
}
