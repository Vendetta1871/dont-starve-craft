package net.celestiald.dontstarve.entity;

import net.celestiald.dontstarve.DSScale;

import java.util.List;
import net.celestiald.dontstarve.init.DSBlocks;
import net.celestiald.dontstarve.init.DSEntities;
import net.celestiald.dontstarve.survive.GhostState;
import net.celestiald.dontstarve.world.SpiderDenBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * Spider Queen (DST prefab "spiderqueen", prefabs/spiderqueen.lua, brains/spiderqueenbrain.lua):
 * the boss a large den bursts into. Our own mob — the spider model scaled up is a placeholder.
 *
 * SPIDERQUEEN_HEALTH 2500 -> 333, damage 80 -> 10.7, attack period 3 s, walks at 1.75; retargets
 * players within 10. Its sanity aura is -SANITYAURA_HUGE. Every SPIDERQUEEN_GIVEBIRTH 10 s it gives
 * birth to a spider that follows it, up to RoundBiasedDown((20 * players within 20) ^ (1 / 1.4))
 * babies (incrementalproducer; the healer spider of the better-spider roll is not ported, so that
 * share stays a plain spider). A queen alive for SPIDERQUEEN_MINWANDERTIME 1.5 days with no den or
 * queen within SPIDERQUEEN_MINDENSPACING 20 turns back into a (small) den (makenest).
 * Loot (loot list): 4 monstermeat, 4 silk, spidereggsack; the spiderhat is not ported yet.
 */
public class SpiderQueen extends Monster implements net.celestiald.dontstarve.survive.SanityAura {

    /** -SANITYAURA_HUGE: 100/(30 * .5) sanity per DS s at distance 1. */
    private static final float AURA = -100.0F / (30 * 0.5F);
    private static final double WALK_SPEED = 1.75;
    private static final double TARGET_DIST = DSScale.blocks(10);
    private static final int NEARBY_PLAYERS_DIST = 20;
    private static final int MIN_DEN_SPACING = 20;
    /** SPIDERQUEEN_MINWANDERTIME total_day_time * 1.5, in ticks. */
    private static final int MIN_WANDER_TICKS = DSScale.ticks(480 * 1.5);
    private static final int GIVE_BIRTH_TICKS = 10 * 20;
    private static final double BETTER_SPIDER_CHANCE = 0.45;
    private static final double WARRIOR_SHARE = 0.5;

    /** incrementalproducer starts with lastproduction 0: the first birth comes once she is 5 s old. */
    private int birthTimer = 0;

    public SpiderQueen(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        xpReward = 50;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, DSScale.stat(2500))
                .add(Attributes.ATTACK_DAMAGE, DSScale.stat(80))
                .add(Attributes.MOVEMENT_SPEED, DSScale.mobSpeed(WALK_SPEED))
                .add(Attributes.FOLLOW_RANGE, 32.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0);
    }

    @Override
    public float sanityAura(Player observer) {
        return AURA;
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, true) {
            @Override
            protected int getAttackInterval() {
                return adjustedTickDelay(60);
            }
        });
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 16.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 20, false, false,
                entity -> entity instanceof Player player && !GhostState.isGhost(player)) {
            @Override
            protected double getFollowDistance() {
                return TARGET_DIST;
            }
        });
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        if (!(level() instanceof ServerLevel server) || !isAlive()) {
            return;
        }
        if (tickCount > MIN_WANDER_TICKS && tickCount % 20 == 0 && canPlantNest(server)) {
            makeNest(server);
            return;
        }
        if (tickCount > 100 && --birthTimer <= 0) {
            birthTimer = GIVE_BIRTH_TICKS;
            if (babies(server).size() < maxBabies(server)) {
                makeBaby(server);
            }
        }
    }

    // ---- brain: makenest ----

    /** SpiderQueenBrain:CanPlantNest: no den or queen within the minimum den spacing. */
    private boolean canPlantNest(ServerLevel level) {
        for (SpiderDenBlock.SpiderDenBlockEntity den : SpiderDenBlock.dens(level)) {
            if (den.getBlockPos().distSqr(blockPosition()) <= MIN_DEN_SPACING * MIN_DEN_SPACING) {
                return false;
            }
        }
        for (SpiderQueen other : level.getEntitiesOfClass(SpiderQueen.class, getBoundingBox().inflate(MIN_DEN_SPACING))) {
            if (other != this && other.isAlive()) {
                return false;
            }
        }
        BlockPos pos = blockPosition();
        return level.getBlockState(pos).canBeReplaced() && level.getBlockState(pos.below()).isSolidRender(level, pos.below());
    }

    /** SGspiderqueen makenest: the queen curls up into a small den where she stands. */
    private void makeNest(ServerLevel level) {
        level.setBlock(blockPosition(), DSBlocks.SPIDER_DEN.get().defaultBlockState(), Block.UPDATE_ALL);
        discard();
    }

    // ---- incrementalproducer ----

    /** The spiders this queen leads. */
    public List<DSSpider> babies(ServerLevel level) {
        return level.getEntitiesOfClass(DSSpider.class, getBoundingBox().inflate(96),
                spider -> spider.isAlive() && getUUID().equals(spider.getLeader()));
    }

    private int playersNearby(ServerLevel level) {
        return level.getEntitiesOfClass(Player.class, getBoundingBox().inflate(NEARBY_PLAYERS_DIST),
                p -> p.isAlive() && !GhostState.isGhost(p) && p.distanceToSqr(this) <= NEARBY_PLAYERS_DIST * NEARBY_PLAYERS_DIST).size();
    }

    /** MaxBabies: RoundBiasedDown(math.pow(#players * 20, 1 / 1.4)). */
    public int maxBabies(ServerLevel level) {
        int players = playersNearby(level);
        return players == 0 ? 0 : (int) Math.round(Math.pow(players * 20.0, 1.0 / 1.4) - 0.0001);
    }

    /** MakeBaby: a spider (more rarely a warrior) steps out behind the queen, taunts and follows her. */
    public void makeBaby(ServerLevel level) {
        LivingEntity target = getTarget();
        boolean better = target != null && random.nextDouble() < BETTER_SPIDER_CHANCE;
        boolean warrior = better && random.nextDouble() <= WARRIOR_SHARE;
        EntityType<? extends Monster> type = warrior ? DSEntities.SPIDER_WARRIOR.get() : DSEntities.SPIDER.get();
        Monster mob = type.create(level);
        if (!(mob instanceof DSSpider spider)) {
            return;
        }
        double angle = Math.toRadians(getYRot() + 180.0F);
        double rad = 0.7 + getBbWidth() / 2.0;
        spider.moveTo(getX() + rad * -Math.sin(angle), getY(), getZ() + rad * Math.cos(angle), random.nextFloat() * 360.0F, 0.0F);
        spider.finalizeSpawn(level, level.getCurrentDifficultyAt(blockPosition()), MobSpawnType.MOB_SUMMONED, null);
        spider.setLeader(getUUID());
        if (target != null) {
            spider.setTarget(target);
        }
        level.addFreshEntity(spider);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("BirthTimer", birthTimer);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        birthTimer = tag.contains("BirthTimer") ? tag.getInt("BirthTimer") : 0;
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
}
