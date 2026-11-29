package net.celestiald.dontstarve.entity;

import net.celestiald.dontstarve.DSScale;

import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.celestiald.dontstarve.DontStarveCraft;
import net.celestiald.dontstarve.fire.DSFire;
import net.celestiald.dontstarve.hive.HiveChild;
import net.celestiald.dontstarve.hive.HiveHome;
import net.celestiald.dontstarve.survive.GhostState;
import net.celestiald.dontstarve.world.SpiderDenBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Spider (DST prefab "spider", prefabs/spider.lua, brains/spiderbrain.lua). Our own mob — model and
 * texture are placeholders until DS art exists.
 *
 * Stats scale DST numbers by the player's health ratio (Wilson 150 HP ->
 * 20 HP, x2/15): health 100 -> 13.3, damage 20 -> 2.7, attack period 3 s
 * (spider.lua:765-768). Runs at SPIDER_RUN_SPEED 5 b/s, wanders at
 * SPIDER_WALK_SPEED 3 (spider.lua:771-772). Retargets players within
 * SPIDER_TARGET_DIST 4 units = 4 blocks, SPIDER_INVESTIGATETARGET_DIST 6 while it investigates
 * (spider.lua:227). A spider without a den sleeps by day (spider.lua:252-263);
 * a den spider goes home at dawn and is stored back in its den (spiderbrain GoHomeAction).
 * A hit spider calls the den within SPIDER_SUMMON_WARRIORS_RADIUS 12 to defend (SummonFriends)
 * and shares its target with spiders within 30 (OnAttacked, ShareTarget 10). Spiders eat the meat
 * lying on the ground (EatFoodAction, SEE_FOOD_DIST 10, SPIDER_EAT_DELAY 1.5 s).
 * Loot: one weighted item — monstermeat 50 %, silk 25 %, spidergland 25 %.
 */
public class DSSpider extends Monster implements net.celestiald.dontstarve.survive.SanityAura, HiveChild {

    /** Meat on the ground that a spider eats: DIET MEAT, HORRIBLE (spider.lua DIET). */
    public static final TagKey<Item> SPIDER_FOOD =
            TagKey.create(Registries.ITEM, DontStarveCraft.rl("spider_food"));

    private static final double TARGET_DIST = DSScale.blocks(4);
    private static final double INVESTIGATE_TARGET_DIST = DSScale.blocks(6);
    private static final double SUMMON_DEN_RADIUS = DSScale.blocks(12);
    private static final double SEE_FOOD_DIST = DSScale.blocks(10);
    private static final int EAT_DELAY_TICKS = 30;
    private static final int SHARE_TARGET_DIST = 30;
    private static final int MAX_TARGET_SHARES = 10;
    private static final double RUN_SPEED = 5;
    /** -SANITYAURA_SMALL (spider.lua:774): 100/(30*8) sanity per DS s at distance 1. */
    private static final float AURA = -100.0F / (30 * 8);
    private static final double WALK_SPEED = 3;

    @Nullable
    private BlockPos home;
    private boolean emergency;
    /** knownlocations "investigate": the spot a den sent this spider to look at. */
    @Nullable
    private Vec3 investigate;
    private int investigateTicks;
    /** The Spider Queen this spider follows (follower component). */
    @Nullable
    private UUID leader;
    /** combat:BlankOutAttacks: no attacks before this game time. */
    private long blankUntil;
    private int eatCooldown;

    public DSSpider(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        xpReward = 3;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, DSScale.stat(100))
                .add(Attributes.ATTACK_DAMAGE, DSScale.stat(20))
                .add(Attributes.MOVEMENT_SPEED, DSScale.mobSpeed(RUN_SPEED))
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    public float sanityAura(Player observer) {
        return AURA;
    }

    // ---- subclass hooks (the warrior differs in these) ----

    /** combat attack period in ticks. */
    protected int attackPeriodTicks() {
        return 60;
    }

    /** SPIDER_TARGET_DIST / SPIDER_WARRIOR_TARGET_DIST. */
    protected double targetDist() {
        return TARGET_DIST;
    }

    protected double walkSpeed() {
        return WALK_SPEED;
    }

    protected double runSpeed() {
        return RUN_SPEED;
    }

    protected void addExtraGoals() {
    }

    // ---- home, leader ----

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

    public void setHome(@Nullable BlockPos home) {
        this.home = home;
    }

    @Nullable
    public BlockPos getHome() {
        return home;
    }

    public void setLeader(@Nullable UUID leader) {
        this.leader = leader;
    }

    @Nullable
    public UUID getLeader() {
        return leader;
    }

    @Nullable
    private Entity leaderEntity() {
        return leader != null && level() instanceof ServerLevel server ? server.getEntity(leader) : null;
    }

    /** knownlocations:RememberLocation("investigate"). */
    public void investigate(Vec3 spot) {
        investigate = spot;
        investigateTicks = 0;
    }

    public boolean isInvestigating() {
        return investigate != null;
    }

    /** combat:BlankOutAttacks(time): the spider may not attack for {@code ticks}. */
    public void blankOutAttacks(int ticks) {
        blankUntil = level().getGameTime() + ticks;
    }

    private boolean blanked() {
        return level().getGameTime() < blankUntil;
    }

    /** DST: homeless spiders sleep through the day unless something wakes them. */
    public boolean isSleepy() {
        return home == null && leader == null && investigate == null
                && net.celestiald.dontstarve.clock.RunClock.isDay(level()) && getTarget() == null && getLastHurtByMob() == null;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new SpiderAttackGoal(this));
        addExtraGoals();
        goalSelector.addGoal(3, new InvestigateGoal(this));
        goalSelector.addGoal(3, new GoHomeGoal(this));
        goalSelector.addGoal(4, new EatMeatGoal(this));
        goalSelector.addGoal(4, new FollowLeaderGoal(this));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, DSScale.speedModifier(walkSpeed(), runSpeed())) {
            @Override
            public boolean canUse() {
                return !isSleepy() && super.canUse();
            }
        });
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 20, false, false,
                entity -> entity instanceof Player player && !GhostState.isGhost(player)) {
            @Override
            protected double getFollowDistance() {
                // acquisition radius; the chase uses FOLLOW_RANGE
                return investigate != null ? INVESTIGATE_TARGET_DIST : targetDist();
            }

            @Override
            public boolean canUse() {
                return !isSleepy() && super.canUse();
            }
        });
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        boolean hurt = super.hurt(source, amount);
        if (hurt && source.getEntity() instanceof LivingEntity attacker && level() instanceof ServerLevel server
                && attacker != this) {
            investigate = null;
            // spider.lua OnAttacked: ShareTarget(attacker, 30, spiders with the same leader, 10)
            int shares = MAX_TARGET_SHARES;
            for (DSSpider other : server.getEntitiesOfClass(DSSpider.class, getBoundingBox().inflate(SHARE_TARGET_DIST))) {
                if (shares <= 0) {
                    break;
                }
                if (other != this && other.isAlive() && other.getTarget() == null
                        && java.util.Objects.equals(other.leader, leader)) {
                    other.setTarget(attacker);
                    other.investigate = null;
                    shares--;
                }
            }
            // spider.lua SummonFriends: the den within SPIDER_SUMMON_WARRIORS_RADIUS 12 defends
            SpiderDenBlock.SpiderDenBlockEntity den = SpiderDenBlock.nearestDen(server, blockPosition(), SUMMON_DEN_RADIUS);
            if (den != null) {
                den.spawnDefenders(server, attacker);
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
        if (leader != null) {
            tag.putUUID("Leader", leader);
        }
        if (investigate != null) {
            tag.putDouble("InvestigateX", investigate.x);
            tag.putDouble("InvestigateY", investigate.y);
            tag.putDouble("InvestigateZ", investigate.z);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        home = NbtUtils.readBlockPos(tag, "Home").orElse(null);
        emergency = tag.getBoolean("Emergency");
        leader = tag.hasUUID("Leader") ? tag.getUUID("Leader") : null;
        investigate = tag.contains("InvestigateX")
                ? new Vec3(tag.getDouble("InvestigateX"), tag.getDouble("InvestigateY"), tag.getDouble("InvestigateZ")) : null;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.SPIDER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SPIDER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SPIDER_DEATH;
    }

    /** Melee with the spider's attack period; a blanked-out spider holds back. */
    private static final class SpiderAttackGoal extends MeleeAttackGoal {

        private final DSSpider spider;

        SpiderAttackGoal(DSSpider spider) {
            super(spider, 1.0, true);
            this.spider = spider;
        }

        @Override
        public boolean canUse() {
            return !spider.blanked() && super.canUse();
        }

        @Override
        public boolean canContinueToUse() {
            return !spider.blanked() && super.canContinueToUse();
        }

        @Override
        protected int getAttackInterval() {
            return adjustedTickDelay(spider.attackPeriodTicks());
        }
    }

    /** spiderbrain InvestigateAction: walk to the spot the den was alerted about. */
    private static final class InvestigateGoal extends Goal {

        private final DSSpider spider;

        InvestigateGoal(DSSpider spider) {
            this.spider = spider;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return spider.investigate != null && spider.getTarget() == null;
        }

        @Override
        public void tick() {
            Vec3 spot = spider.investigate;
            if (spot == null) {
                return;
            }
            // ACTIONS.INVESTIGATE forgets the location once the spider is there (distance 1)
            if (spider.position().distanceToSqr(spot) < 4.0 || ++spider.investigateTicks > 600) {
                spider.investigate = null;
                return;
            }
            if (spider.getNavigation().isDone()) {
                spider.getNavigation().moveTo(spot.x, spot.y, spot.z, 1.0);
            }
        }
    }

    /** At dawn a den spider walks home and is stored back inside its den (spiderbrain "IsDay" GoHomeAction). */
    private static final class GoHomeGoal extends Goal {

        private final DSSpider spider;

        GoHomeGoal(DSSpider spider) {
            this.spider = spider;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            return spider.home != null && spider.leader == null && !DSFire.isBurning(spider.level(), spider.home)
                    && net.celestiald.dontstarve.clock.RunClock.isDay(spider.level()) && spider.getTarget() == null;
        }

        @Override
        public void tick() {
            BlockPos home = spider.home;
            if (home == null || !(spider.level() instanceof ServerLevel server)) {
                return;
            }
            if (!(server.getBlockEntity(home) instanceof HiveHome)) {
                spider.home = null; // the den is gone: a homeless spider now
                return;
            }
            if (spider.blockPosition().closerThan(home, 2.5)) {
                if (server.getBlockEntity(home) instanceof HiveHome den && den.takeIn(server, spider)) {
                    spider.discard();
                }
                return;
            }
            if (spider.getNavigation().isDone()) {
                // the den is a solid block: a path that ends next to it is enough
                spider.getNavigation().moveTo(spider.getNavigation().createPath(home, 1), 1.0);
            }
        }
    }

    /** spiderbrain EatFoodAction: meat that lay on the ground for 1.5 s is eaten, one piece at a time. */
    private static final class EatMeatGoal extends Goal {

        private final DSSpider spider;
        @Nullable
        private ItemEntity food;

        EatMeatGoal(DSSpider spider) {
            this.spider = spider;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            if (spider.isSleepy() || spider.getTarget() != null || spider.eatCooldown-- > 0) {
                return false;
            }
            spider.eatCooldown = 10;
            AABB box = spider.getBoundingBox().inflate(SEE_FOOD_DIST);
            List<ItemEntity> items = spider.level().getEntitiesOfClass(ItemEntity.class, box,
                    item -> item.isAlive() && item.getAge() > EAT_DELAY_TICKS && item.getItem().is(SPIDER_FOOD));
            food = items.stream().min(java.util.Comparator.comparingDouble(spider::distanceToSqr)).orElse(null);
            return food != null;
        }

        @Override
        public boolean canContinueToUse() {
            return food != null && food.isAlive() && spider.getTarget() == null;
        }

        @Override
        public void tick() {
            if (food == null) {
                return;
            }
            if (spider.distanceToSqr(food) < 2.5) {
                food.getItem().shrink(1);
                if (food.getItem().isEmpty()) {
                    food.discard();
                }
                spider.level().playSound(null, spider.blockPosition(), SoundEvents.GENERIC_EAT, SoundSource.HOSTILE, 0.6F, 1.0F);
                spider.eatCooldown = 20;
                food = null;
            } else if (spider.getNavigation().isDone()) {
                spider.getNavigation().moveTo(food, 1.0);
            }
        }

        @Override
        public void stop() {
            food = null;
        }
    }

    /** spiderbrain aggressive Follow of the Spider Queen (SPIDER_AGGRESSIVE_MIN/MED/MAX_FOLLOW 2/3/8). */
    private static final class FollowLeaderGoal extends Goal {

        private final DSSpider spider;

        FollowLeaderGoal(DSSpider spider) {
            this.spider = spider;
            setFlags(EnumSet.of(Flag.MOVE));
        }

        @Override
        public boolean canUse() {
            Entity queen = spider.leaderEntity();
            return queen != null && queen.isAlive() && spider.getTarget() == null && spider.distanceToSqr(queen) > 8.0 * 8.0;
        }

        @Override
        public boolean canContinueToUse() {
            Entity queen = spider.leaderEntity();
            return queen != null && queen.isAlive() && spider.getTarget() == null && spider.distanceToSqr(queen) > 3.0 * 3.0;
        }

        @Override
        public void tick() {
            Entity queen = spider.leaderEntity();
            if (queen != null && spider.getNavigation().isDone()) {
                spider.getNavigation().moveTo(queen, 1.0);
            }
        }
    }

    /** A DS second of real time in ticks (combat timings are not scaled). */
    protected static int ticks(double seconds) {
        return (int) Math.round(seconds * 20.0);
    }
}
