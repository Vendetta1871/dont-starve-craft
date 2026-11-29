package net.celestiald.dontstarve.entity;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.celestiald.dontstarve.DSScale;
import net.celestiald.dontstarve.DontStarveCraft;
import net.celestiald.dontstarve.fire.DSFire;
import net.celestiald.dontstarve.init.DSItems;
import net.celestiald.dontstarve.item.DSFoodItem;
import net.celestiald.dontstarve.item.Perishable;
import net.celestiald.dontstarve.survive.GhostState;
import net.celestiald.dontstarve.world.PigHouseBlock;
import net.celestiald.dontstarve.world.WorldPhase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.entity.ai.util.DefaultRandomPos;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;

/**
 * Pig Man (DST "pigman", prefabs/pigman.lua, brains/pigbrain.lua): a village pig that turns into a
 * werepig under the full moon. Our own mob; the villager model is a placeholder.
 *
 * <ul>
 *   <li>PIG_HEALTH 250, PIG_DAMAGE 33 (x2/15 scaled), attack period PIG_ATTACK_PERIOD 3 s, runs at
 *       PIG_RUN_SPEED 5, wanders at PIG_WALK_SPEED 3. Loot: one of meat (3) or pig skin (1).</li>
 *   <li>Peaceful: it only fights what hits it (and shares that target with up to 5 other non-were pigs within
 *       30) and the "monster" creatures (spiders, hounds) within PIG_TARGET_DIST 16 that stand in light. After
 *       hitting it hops back out of reach while the attack recharges (RunAway from its target).</li>
 *   <li>Day: eats food lying within 10 (veggies make manure), follows its leader, stays within 30 of its
 *       house, backs away from players within 3, otherwise wanders around the house (20).
 *       Night: runs from spiders, goes home and into its house; a house-less pig sleeps.</li>
 *   <li>Meat (or any food it likes) given by a player makes a friend: the leader follows the player for
 *       hunger x PIG_LOYALTY_PER_HUNGER DS seconds (at most PIG_LOYALTY_MAXTIME 2.5 days). Four harmful
 *       meats turn it into a werepig (werebeast TriggerLimit 4).</li>
 *   <li>Under the full moon at night (and after harmful meat) it becomes a werepig: WEREPIG_HEALTH 525,
 *       WEREPIG_DAMAGE 40, period 2 s, run speed 7; it attacks everything but werepigs (including
 *       players), does not sleep or trade, and loot is meat, meat, pig skin. It turns back when the moon
 *       night ends (components/werebeast.lua).</li>
 * </ul>
 * Chopping for the leader, hats, the pig token and the pig king minigame are not ported.
 */
public class Pig extends PathfinderMob implements net.celestiald.dontstarve.survive.SanityAura {

    public static final double RUN_SPEED = 5.0;
    public static final double WALK_SPEED = 3.0;
    public static final double WERE_RUN_SPEED = 7.0;
    private static final double TARGET_DIST = 16.0;
    private static final int SHARE_DIST = 30;
    private static final int MAX_SHARES = 5;
    /** PIG_MIN_POOP_PERIOD seg_time * .5 = 15 DS s. */
    private static final int MIN_POOP_PERIOD = DSScale.ticks(15);
    public static final int LOYALTY_MAX_TICKS = DSScale.ticks(2.5 * 480);
    private static final double FULL_LOYALTY_PERCENT = 0.9;
    private static final int TRIGGER_LIMIT = 4;
    /** werebeast weretime = seg_time * 4. */
    private static final int WERE_TICKS = DSScale.ticks(120);

    private static final EntityDataAccessor<Boolean> DATA_WERE = SynchedEntityData.defineId(Pig.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> DATA_SLEEPING = SynchedEntityData.defineId(Pig.class, EntityDataSerializers.BOOLEAN);

    @Nullable
    private BlockPos home;
    @Nullable
    private UUID leaderId;
    private int loyaltyTicks;
    private long lastEat = Long.MIN_VALUE / 2;
    private int triggers;
    private int wereTicks = -1;
    /** The werepig state came from the full moon (it ends with the moon night). */
    private boolean moonWere;
    private long attackReadyAt;

    public Pig(EntityType<? extends Pig> type, Level level) {
        super(type, level);
        xpReward = 3;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, DSScale.stat(250))
                .add(Attributes.ATTACK_DAMAGE, DSScale.stat(33))
                .add(Attributes.MOVEMENT_SPEED, DSScale.mobSpeed(RUN_SPEED))
                .add(Attributes.FOLLOW_RANGE, 30.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_WERE, false);
        builder.define(DATA_SLEEPING, false);
    }

    // ---- state ----

    public boolean isWere() {
        return entityData.get(DATA_WERE);
    }

    public boolean isSleeping() {
        return entityData.get(DATA_SLEEPING);
    }

    /** The synced "asleep" flag (test commands). */
    public static EntityDataAccessor<Boolean> sleepingData() {
        return DATA_SLEEPING;
    }

    @Nullable
    public BlockPos home() {
        return home;
    }

    public void setHome(@Nullable BlockPos home) {
        this.home = home;
    }

    /** followers: the leader player, or null. */
    @Nullable
    public Player leader() {
        if (leaderId == null) {
            return null;
        }
        Player p = level().getPlayerByUUID(leaderId);
        return p != null && p.isAlive() ? p : null;
    }

    /** follower:GetLoyaltyPercent. */
    public float loyaltyPercent() {
        return leaderId == null ? 0.0F : Math.min(1.0F, loyaltyTicks / (float) LOYALTY_MAX_TICKS);
    }

    public int loyaltyTicks() {
        return loyaltyTicks;
    }

    public int triggers() {
        return triggers;
    }

    public void setLeader(@Nullable Player leader, int ticksAdded) {
        if (leader == null) {
            leaderId = null;
            loyaltyTicks = 0;
            return;
        }
        if (!leader.getUUID().equals(leaderId)) {
            loyaltyTicks = 0;
        }
        leaderId = leader.getUUID();
        loyaltyTicks = Math.max(0, Math.min(LOYALTY_MAX_TICKS, loyaltyTicks + ticksAdded));
    }

    private boolean homeValid() {
        if (home == null || !level().isLoaded(home)) {
            return home != null;
        }
        var state = level().getBlockState(home);
        return state.getBlock() instanceof PigHouseBlock && !state.getValue(PigHouseBlock.BURNT) && !DSFire.isBurning(level(), home);
    }

    /** IsInLight: day, or near a light source. */
    private boolean inLight(LivingEntity e) {
        return !WorldPhase.isNight(level()) || level().getBrightness(LightLayer.BLOCK, e.blockPosition()) >= 4;
    }

    private boolean isDay() {
        return net.celestiald.dontstarve.clock.RunClock.isDay(level());
    }

    private double wereRunSpeed() {
        return isWere() ? WERE_RUN_SPEED : RUN_SPEED;
    }

    // ---- brain ----

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new PanicGoal(this, 1.3) {
            @Override
            protected boolean shouldPanic() {
                return isOnFire();
            }
        });
        goalSelector.addGoal(2, new DodgeGoal(this));
        goalSelector.addGoal(3, new PigAttackGoal(this));
        goalSelector.addGoal(4, new EatFoodGoal(this));
        goalSelector.addGoal(5, new FollowLeaderGoal(this));
        goalSelector.addGoal(6, new AvoidEntityGoal<>(this, DSSpider.class, 4.0F, 1.0, 1.2) {
            @Override
            public boolean canUse() {
                return !isWere() && !isSleeping() && !isDay() && super.canUse();
            }
        });
        goalSelector.addGoal(7, new GoHomeGoal(this));
        goalSelector.addGoal(8, new LeashGoal(this));
        goalSelector.addGoal(9, new AvoidEntityGoal<>(this, Player.class, 3.0F, 1.0, 1.0,
                e -> e instanceof Player p && !p.isCreative() && !p.isSpectator() && !GhostState.isGhost(p)
                        && leaderId == null) {
            @Override
            public boolean canUse() {
                return !isWere() && !isSleeping() && super.canUse();
            }
        });
        goalSelector.addGoal(10, new LookAtPlayerGoal(this, Player.class, 4.0F) {
            @Override
            public boolean canUse() {
                return !isSleeping() && super.canUse();
            }
        });
        goalSelector.addGoal(11, new AnchoredWanderGoal(this, this::wanderAnchor, () -> 20.0,
                () -> DSScale.speedModifier(WALK_SPEED, wereRunSpeed()),
                () -> !isSleeping() && getTarget() == null && !leaderIsFar()
                        && (isDay() || isWere() || home == null || leaderId != null)));
    }

    private boolean leaderIsFar() {
        Player leader = leader();
        return leader != null && distanceToSqr(leader) > 9.0 * 9.0;
    }

    @Nullable
    private Vec3 wanderAnchor() {
        Player leader = leader();
        if (leader != null) {
            return leader.position();
        }
        return home != null ? Vec3.atCenterOf(home) : null;
    }

    /** NormalKeepTargetFn / WerepigKeepTargetFn. */
    private boolean keepTarget(LivingEntity target) {
        if (!target.isAlive() || !canAttack(target)) {
            return false;
        }
        if (isWere()) {
            return !(target instanceof Pig p && p.isWere());
        }
        return inLight(target);
    }

    @Nullable
    private LivingEntity normalTarget() {
        Player leader = leader();
        if (leader != null) {
            LivingEntity hitMe = leader.getLastHurtByMob();
            if (hitMe != null && hitMe.isAlive() && leader.tickCount - leader.getLastHurtByMobTimestamp() < 100 && canAttack(hitMe)) {
                return hitMe;
            }
            LivingEntity hit = leader.getLastHurtMob();
            if (hit != null && hit.isAlive() && leader.tickCount - leader.getLastHurtMobTimestamp() < 100 && canAttack(hit)
                    && !(hit instanceof Pig)) {
                return hit;
            }
        }
        LivingEntity best = null;
        double bestDist = TARGET_DIST * TARGET_DIST;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(TARGET_DIST),
                x -> x.isAlive() && (x instanceof DSSpider || x instanceof Hound) && inLight(x) && canAttack(x))) {
            double d = distanceToSqr(e);
            if (d < bestDist) {
                best = e;
                bestDist = d;
            }
        }
        return best;
    }

    @Nullable
    private LivingEntity wereTarget() {
        LivingEntity best = null;
        double bestDist = TARGET_DIST * TARGET_DIST;
        for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(TARGET_DIST),
                x -> x != this && x.isAlive() && !(x instanceof Pig p && p.isWere()) && !(x instanceof PigKing) && canAttack(x)
                        && (!(x instanceof Player p) || !p.isCreative() && !p.isSpectator() && !GhostState.isGhost(p)))) {
            double d = distanceToSqr(e);
            if (d < bestDist) {
                best = e;
                bestDist = d;
            }
        }
        return best;
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return super.canAttack(target) && !(target instanceof PigKing)
                && !(target instanceof Player p && GhostState.isGhost(p));
    }

    /** ChaseAndAttack(MAX_CHASE_TIME 10, MAX_CHASE_DIST 30) with the PIG_ATTACK_PERIOD 3 s (werepig 2 s). */
    private static final class PigAttackGoal extends MeleeAttackGoal {
        private final Pig pig;
        private int chased;

        PigAttackGoal(Pig pig) {
            super(pig, 1.0, true);
            this.pig = pig;
        }

        @Override
        public boolean canUse() {
            return !pig.isSleeping() && !(pig.dodging()) && super.canUse();
        }

        @Override
        public void start() {
            super.start();
            chased = 0;
        }

        @Override
        public void tick() {
            super.tick();
            LivingEntity target = pig.getTarget();
            if (target != null && (++chased > 200 || pig.distanceToSqr(target) > 30.0 * 30.0)) {
                pig.setTarget(null);
            }
        }

        @Override
        protected int getAttackInterval() {
            return adjustedTickDelay(pig.isWere() ? 40 : 60);
        }

        @Override
        protected void resetAttackCooldown() {
            super.resetAttackCooldown();
            pig.attackReadyAt = pig.level().getGameTime() + getAttackInterval();
        }
    }

    /** pigbrain "Dodge": while the attack recharges the pig runs from its target (RUN_AWAY_DIST 5, STOP 8). */
    private boolean dodging() {
        LivingEntity target = getTarget();
        return !isWere() && target != null && level().getGameTime() < attackReadyAt && distanceToSqr(target) < 8.0 * 8.0;
    }

    private static final class DodgeGoal extends Goal {
        private final Pig pig;

        DodgeGoal(Pig pig) {
            this.pig = pig;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            LivingEntity target = pig.getTarget();
            return pig.dodging() && target != null && pig.distanceToSqr(target) < 5.0 * 5.0;
        }

        @Override
        public boolean canContinueToUse() {
            return pig.dodging() && pig.getTarget() != null && !pig.getNavigation().isDone();
        }

        @Override
        public void start() {
            LivingEntity target = pig.getTarget();
            Vec3 away = DefaultRandomPos.getPosAway(pig, 10, 5, target.position());
            if (away != null) {
                pig.getNavigation().moveTo(away.x, away.y, away.z, 1.0);
            }
        }
    }

    /** pigbrain FindFoodAction: food that lay on the ground for 8 s, within 10 blocks, when the pig has not eaten lately. */
    private static final class EatFoodGoal extends Goal {
        private final Pig pig;
        @Nullable
        private ItemEntity food;

        EatFoodGoal(Pig pig) {
            this.pig = pig;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (pig.isSleeping() || pig.getTarget() != null || pig.tickCount % 20 != 0) {
                return false;
            }
            long since = pig.level().getGameTime() - pig.lastEat;
            if (since <= MIN_POOP_PERIOD * 2L) {
                return false;
            }
            boolean noVeggie = since < MIN_POOP_PERIOD * 4L;
            double best = Double.MAX_VALUE;
            food = null;
            for (ItemEntity item : pig.level().getEntitiesOfClass(ItemEntity.class, pig.getBoundingBox().inflate(10.0),
                    i -> i.getAge() >= 160 && pig.canEat(i.getItem(), noVeggie))) {
                double d = pig.distanceToSqr(item);
                if (d < best) {
                    best = d;
                    food = item;
                }
            }
            return food != null;
        }

        @Override
        public boolean canContinueToUse() {
            return food != null && food.isAlive() && !pig.isSleeping() && pig.getTarget() == null;
        }

        @Override
        public void tick() {
            if (pig.distanceToSqr(food) < 2.0 * 2.0) {
                ItemStack stack = food.getItem();
                pig.eat(stack.copyWithCount(1));
                stack.shrink(1);
                if (stack.isEmpty()) {
                    food.discard();
                } else {
                    food.setItem(stack);
                }
                food = null;
            } else if (pig.getNavigation().isDone() || pig.tickCount % 10 == 0) {
                pig.getNavigation().moveTo(food, 1.0);
            }
        }

        @Override
        public void stop() {
            food = null;
        }
    }

    /** Follow(leader, MIN 2, TARGET 5, MAX 9): keeps up with the player it follows. */
    private static final class FollowLeaderGoal extends Goal {
        private final Pig pig;

        FollowLeaderGoal(Pig pig) {
            this.pig = pig;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            Player leader = pig.leader();
            return leader != null && !pig.isSleeping() && pig.getTarget() == null && pig.distanceToSqr(leader) > 9.0 * 9.0;
        }

        @Override
        public boolean canContinueToUse() {
            Player leader = pig.leader();
            return leader != null && !pig.isSleeping() && pig.getTarget() == null && pig.distanceToSqr(leader) > 5.0 * 5.0;
        }

        @Override
        public void tick() {
            Player leader = pig.leader();
            if (leader != null && (pig.getNavigation().isDone() || pig.tickCount % 10 == 0)) {
                pig.getNavigation().moveTo(leader, 1.0);
            }
        }

        @Override
        public void stop() {
            pig.getNavigation().stop();
        }
    }

    /** GoHomeAction: at night a pig without leader or target walks into its house. */
    private static final class GoHomeGoal extends Goal {
        private final Pig pig;

        GoHomeGoal(Pig pig) {
            this.pig = pig;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return !pig.isWere() && !pig.isDay() && pig.home != null && pig.leaderId == null && pig.getTarget() == null
                    && pig.homeValid();
        }

        @Override
        public boolean canContinueToUse() {
            return canUse();
        }

        @Override
        public void tick() {
            BlockPos home = pig.home;
            if (pig.level() instanceof ServerLevel server && pig.distanceToSqr(Vec3.atCenterOf(home)) < 2.5 * 2.5) {
                if (PigHouseBlock.takeIn(server, home, pig)) {
                    return;
                }
            }
            if (pig.getNavigation().isDone() || pig.tickCount % 20 == 0) {
                pig.getNavigation().moveTo(home.getX() + 0.5, home.getY(), home.getZ() + 0.5, 1.0);
            }
        }
    }

    /** Leash(home, LEASH_MAX_DIST 30, LEASH_RETURN_DIST 10): a pig far from home returns. */
    private static final class LeashGoal extends Goal {
        private final Pig pig;

        LeashGoal(Pig pig) {
            this.pig = pig;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return pig.home != null && pig.leaderId == null && pig.getTarget() == null && !pig.isSleeping() && pig.isDay()
                    && pig.distanceToSqr(Vec3.atCenterOf(pig.home)) > 30.0 * 30.0;
        }

        @Override
        public boolean canContinueToUse() {
            return pig.home != null && pig.leaderId == null && pig.getTarget() == null
                    && pig.distanceToSqr(Vec3.atCenterOf(pig.home)) > 10.0 * 10.0;
        }

        @Override
        public void tick() {
            if (pig.getNavigation().isDone()) {
                pig.getNavigation().moveTo(pig.home.getX() + 0.5, pig.home.getY(), pig.home.getZ() + 0.5, 1.0);
            }
        }
    }

    // ---- ticking ----

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel server) || !isAlive()) {
            return;
        }
        if (leaderId != null) {
            Player leader = leader();
            if (leader == null || leader.level() != level() || --loyaltyTicks <= 0) {
                setLeader(null, 0); // follower:StopFollowing
            }
        }
        if (wereTicks >= 0 && --wereTicks < 0 && isWere()) {
            setWere(false);
        }
        LivingEntity target = getTarget();
        if (target != null && tickCount % 10 == 0 && !keepTarget(target)) {
            setTarget(null);
        } else if (target == null && !isSleeping() && tickCount % 60 == 0) { // SetRetargetFunction(3, ...)
            LivingEntity found = isWere() ? wereTarget() : normalTarget();
            if (found != null) {
                setTarget(found);
            }
        }
        if (tickCount % 20 == 0) {
            moonTick(server);
        }
        if (tickCount % 80 == 0) {
            sleeperTest(server);
        }
    }

    /** werebeast OnIsFullmoon: the pig turns at night under the full moon (after a 0..3 s delay) and back when it ends. */
    private void moonTick(ServerLevel level) {
        boolean full = WorldPhase.isFullMoonNight(level);
        if (full && !isWere() && random.nextInt(3) == 0) {
            setWere(true);
            moonWere = true;
            wereTicks = Math.max(WERE_TICKS, WorldPhase.ticksLeftInDay(level) + random.nextInt(40));
        } else if (!full && isWere() && moonWere) {
            setWere(false); // DoTransform(false): the moon night is over
        }
    }

    /** sleeper.lua with NormalShouldSleep: only at night, only without a house near and (leader) at a campfire. */
    private void sleeperTest(ServerLevel level) {
        boolean night = WorldPhase.isNight(level);
        boolean wake = getTarget() != null || isOnFire() || !night || isWere();
        if (isSleeping()) {
            if (wake) {
                wakeUp();
            }
            return;
        }
        if (wake || isWere()) {
            return;
        }
        boolean nearHome = home != null && homeValid() && distanceToSqr(Vec3.atCenterOf(home)) < 40.0 * 40.0;
        if (nearHome || (leaderId != null && !(inLight(this)))) {
            return;
        }
        if (leaderId != null && !nearCampfire(level)) {
            return;
        }
        entityData.set(DATA_SLEEPING, true);
        getNavigation().stop();
    }

    private boolean nearCampfire(ServerLevel level) {
        BlockPos p = blockPosition();
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-6, -2, -6), p.offset(6, 2, 6))) {
            if (level.getBlockState(q).getBlock() instanceof net.celestiald.dontstarve.fire.FueledFireBlock
                    && net.celestiald.dontstarve.fire.Cooking.fireBurning(level, q)) {
                return true;
            }
        }
        return false;
    }

    public void wakeUp() {
        entityData.set(DATA_SLEEPING, false);
    }

    // ---- werebeast ----

    /** werebeast:SetWere / SetNormal: stats of werepig.lua SetWerePig / SetNormalPig; health is set to the maximum. */
    public void setWere(boolean were) {
        entityData.set(DATA_WERE, were);
        wakeUp();
        setTarget(null);
        if (were) {
            setLeader(null, 0);
        } else {
            wereTicks = -1;
        }
        triggers = 0;
        moonWere = false;
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(DSScale.stat(were ? 350 * 1.5 : 250));
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(DSScale.stat(were ? 40 : 33));
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(DSScale.mobSpeed(were ? WERE_RUN_SPEED : RUN_SPEED));
        setHealth(getMaxHealth());
    }

    /** Test switch: werepig for ticks (default the weretime). */
    public void forceWere(boolean were) {
        setWere(were);
        wereTicks = were ? WERE_TICKS : -1;
    }

    /** House vacate (pighouse.lua onvacate): a fresh pig with full health and no were trigger. */
    public void onVacate() {
        triggers = 0;
        setHealth(getMaxHealth());
        wakeUp();
    }

    // ---- eating and trading ----

    private boolean canEat(ItemStack stack, boolean noVeggie) {
        if (stack.is(DSItems.PIGSKIN.get())) {
            return !noVeggie;
        }
        if (stack.getItem() instanceof DSFoodItem food && food.foodType() != DSFoodItem.FoodType.ROUGHAGE) {
            return !noVeggie || food.foodType() == DSFoodItem.FoodType.MEAT;
        }
        return false;
    }

    /** eater:Eat + pigman OnEat: veggies make manure, harmful meat counts towards the werepig trigger. */
    private void eat(ItemStack stack) {
        lastEat = level().getGameTime();
        if (stack.getItem() instanceof DSFoodItem food) {
            if (food.foodType() == DSFoodItem.FoodType.VEGGIE) {
                ItemEntity poop = new ItemEntity(level(), getX(), getY(), getZ(), new ItemStack(DSItems.POOP.get()));
                poop.setUnlimitedLifetime();
                level().addFreshEntity(poop);
            } else if (food.foodType() == DSFoodItem.FoodType.MEAT && !isWere()
                    && Perishable.effective(stack, food.edible()).health() < 0.0F) {
                if (++triggers >= TRIGGER_LIMIT) {
                    setWere(true);
                    wereTicks = WERE_TICKS;
                }
            }
        }
    }

    /** trader ShouldAcceptItem: whether a pig takes this food from a player. */
    public boolean wantsToAccept(ItemStack stack) {
        if (isWere() || isSleeping() || !isAlive()) {
            return false;
        }
        boolean horrible = stack.is(DSItems.PIGSKIN.get());
        if (horrible || (stack.getItem() instanceof DSFoodItem f && f.foodType() == DSFoodItem.FoodType.MEAT)) {
            return leaderId == null || loyaltyPercent() <= FULL_LOYALTY_PERCENT;
        }
        if (stack.getItem() instanceof DSFoodItem f && f.foodType() == DSFoodItem.FoodType.VEGGIE) {
            return level().getGameTime() - lastEat >= MIN_POOP_PERIOD;
        }
        return false;
    }

    /** OnGetItemFromPlayer: the pig eats the item; meat makes the giver its leader. Returns whether it was accepted. */
    public boolean trade(Player giver, ItemStack stack) {
        if (stack.isEmpty() || !wantsToAccept(stack)) {
            return false;
        }
        ItemStack one = stack.copyWithCount(1);
        if (!giver.getAbilities().instabuild) {
            stack.shrink(1);
        }
        boolean horrible = one.is(DSItems.PIGSKIN.get());
        boolean meat = horrible || (one.getItem() instanceof DSFoodItem f && f.foodType() == DSFoodItem.FoodType.MEAT);
        if (meat) { // the pig makes friends first, then eats (harmful meat may turn it into a werepig and end the friendship)
            if (getTarget() == giver) {
                setTarget(null);
            } else if (!GhostState.isGhost(giver)) {
                float hunger = horrible ? 0.0F : Perishable.effective(one, ((DSFoodItem) one.getItem()).edible()).hunger();
                setLeader(giver, DSScale.ticks(hunger * 480.0 / 25.0)); // PIG_LOYALTY_PER_HUNGER total_day_time / 25
            }
        }
        eat(one);
        wakeUp();
        playSound(SoundEvents.PIG_AMBIENT, 1.0F, 1.0F);
        return true;
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!held.isEmpty() && !isWere()) {
            if (level().isClientSide) {
                return wantsToAccept(held) ? InteractionResult.SUCCESS : InteractionResult.PASS;
            }
            if (trade(player, held)) {
                return InteractionResult.CONSUME;
            }
        }
        return super.mobInteract(player, hand);
    }

    // ---- combat ----

    /** pigman.lua OnAttacked: the pig retaliates and shares the target with up to 5 other pigs within 30 blocks. */
    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && !level().isClientSide) {
            wakeUp();
            if (source.getEntity() instanceof LivingEntity attacker && attacker != this) {
                if (attacker instanceof Player p && p.getUUID().equals(leaderId)) {
                    setLeader(null, 0); // follower.lua onattacked
                }
                setTarget(attacker);
                shareTarget(attacker);
            }
        }
        return hurt;
    }

    private void shareTarget(LivingEntity attacker) {
        List<Pig> pigs = level().getEntitiesOfClass(Pig.class, getBoundingBox().inflate(SHARE_DIST), p -> p != this && p.isAlive()
                && p.isWere() == isWere() && p.getTarget() == null);
        int n = 0;
        for (Pig p : pigs) {
            if (n++ >= MAX_SHARES) {
                break;
            }
            p.setTarget(attacker);
            p.wakeUp();
        }
    }

    @Override
    public void setTarget(@Nullable LivingEntity target) {
        boolean fresh = target != null && target != getTarget();
        super.setTarget(target);
        if (fresh && isWere() && !level().isClientSide) {
            shareTarget(target); // pigman.lua OnNewTarget: werepigs share new targets
        }
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (home != null && level() instanceof ServerLevel server) {
            PigHouseBlock.childKilled(server, home, getUUID());
        }
    }

    @Override
    protected ResourceKey<LootTable> getDefaultLootTable() {
        return isWere() ? ResourceKey.create(Registries.LOOT_TABLE, DontStarveCraft.rl("entities/werepig")) : super.getDefaultLootTable();
    }

    @Override
    public float sanityAura(Player observer) {
        if (isWere()) {
            return -100.0F / (30 * 2); // -SANITYAURA_LARGE
        }
        return observer.getUUID().equals(leaderId) ? 100.0F / (30 * 8) : 0.0F; // SANITYAURA_SMALL
    }

    // ---- misc ----

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return isSleeping() ? null : SoundEvents.PIG_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.PIG_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.PIG_DEATH;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (home != null) {
            tag.put("Home", NbtUtils.writeBlockPos(home));
        }
        if (leaderId != null) {
            tag.putUUID("Leader", leaderId);
            tag.putInt("Loyalty", loyaltyTicks);
        }
        tag.putBoolean("Were", isWere());
        tag.putInt("WereTicks", wereTicks);
        tag.putBoolean("MoonWere", moonWere);
        tag.putInt("Triggers", triggers);
        tag.putBoolean("Sleeping", isSleeping());
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        home = NbtUtils.readBlockPos(tag, "Home").orElse(null);
        leaderId = tag.hasUUID("Leader") ? tag.getUUID("Leader") : null;
        loyaltyTicks = tag.getInt("Loyalty");
        wereTicks = tag.contains("WereTicks") ? tag.getInt("WereTicks") : -1;
        triggers = tag.getInt("Triggers");
        entityData.set(DATA_SLEEPING, tag.getBoolean("Sleeping"));
        moonWere = tag.getBoolean("MoonWere");
        if (tag.getBoolean("Were")) {
            setWereSilently();
        }
    }

    private void setWereSilently() {
        entityData.set(DATA_WERE, true);
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(DSScale.stat(350 * 1.5));
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(DSScale.stat(40));
        getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(DSScale.mobSpeed(WERE_RUN_SPEED));
    }
}
