package net.celestiald.dontstarve.entity;

import net.celestiald.dontstarve.DSScale;
import net.celestiald.dontstarve.init.DSEntities;
import net.celestiald.dontstarve.init.DSItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Baby beefalo (DST "babybeefalo", prefabs/babybeefalo.lua): born in the herd during the mating season. It
 * has BABYBEEFALO_HEALTH 300 and no attack (it does not fight back, it flees), grows through baby,
 * toddler and teen stages (scale 0.5/0.7/0.9) each lasting GetRandomWithVariance(3 days, 2 days) and then
 * becomes a beefalo in the same herd. Loot by stage: baby 3 small meat + 1 wool, toddler 4 small meat + 2 wool,
 * teen 3 meat + 2 wool (small meat is dropped once that item exists in the mod).
 */
public class BabyBeefalo extends Beefalo {

    private static final double[] SCALES = {0.5, 0.7, 0.9};
    private static final double ADULT_SCALE = 1.4;
    private static final double RUN_SPEED = 9.0;

    private int stage;
    private int stageTicks = -1;

    public BabyBeefalo(EntityType<? extends BabyBeefalo> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createBabyAttributes() {
        return net.minecraft.world.entity.Mob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, DSScale.stat(300))
                .add(Attributes.ATTACK_DAMAGE, 0.0)
                .add(Attributes.MOVEMENT_SPEED, DSScale.mobSpeed(RUN_SPEED))
                .add(Attributes.FOLLOW_RANGE, 16.0)
                .add(Attributes.SCALE, SCALES[0] * ADULT_SCALE);
    }

    public int stage() {
        return stage;
    }

    @Override
    public boolean isBaby() {
        return true;
    }

    @Override
    protected double wanderSpeed() {
        return DSScale.speedModifier(2.0, RUN_SPEED); // babybeefalo locomotor walkspeed 2, runspeed 9
    }

    @Override
    protected boolean hasBeard() {
        return false;
    }

    @Override
    protected void registerGoals() {
        super.registerGoals();
        goalSelector.addGoal(1, new PanicGoal(this, 1.0) {
            @Override
            public boolean canUse() {
                return !isSleeping() && super.canUse();
            }
        });
    }

    @Override
    protected boolean onAttackedBy(LivingEntity attacker) {
        return false;
    }

    /** growable.lua: the stage lasts GetGrowTime(); advancing to stage 4 replaces the baby by a beefalo. */
    private int growTime() {
        return DSScale.ticks(3 * 480.0 + (random.nextDouble() * 2.0 - 1.0) * 2 * 480.0);
    }

    @Override
    public void tick() {
        super.tick();
        if (level() instanceof ServerLevel && isAlive()) {
            if (stageTicks < 0) {
                stageTicks = growTime();
            }
            if (--stageTicks <= 0) {
                advanceStage();
            }
        }
    }

    /** Test command: the baby grows into its next stage now. */
    public void advanceStage() {
        stage++;
        if (stage >= SCALES.length) {
            grownUp();
            return;
        }
        stageTicks = growTime();
        getAttribute(Attributes.SCALE).setBaseValue(SCALES[stage] * ADULT_SCALE);
        refreshDimensions();
    }

    /** SetFullyGrown: a beefalo takes the baby's place and joins its herd. */
    private void grownUp() {
        if (!(level() instanceof ServerLevel server)) {
            return;
        }
        Beefalo grown = DSEntities.BEEFALO.get().create(server);
        if (grown != null) {
            grown.moveTo(getX(), getY(), getZ(), getYRot(), 0.0F);
            grown.setHerd(herdId(), position());
            server.addFreshEntity(grown);
        }
        discard();
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean recentlyHit) {
        super.dropCustomDeathLoot(level, source, recentlyHit);
        int small = stage == 0 ? 3 : stage == 1 ? 4 : 0;
        int meat = stage == 2 ? 3 : 0;
        int wool = stage == 0 ? 1 : 2;
        Item smallmeat = BuiltInRegistries.ITEM.getOptional(net.celestiald.dontstarve.DontStarveCraft.rl("smallmeat")).orElse(null);
        for (int i = 0; i < small && smallmeat != null; i++) {
            spawnAtLocation(new ItemStack(smallmeat));
        }
        for (int i = 0; i < meat; i++) {
            spawnAtLocation(new ItemStack(DSItems.MEAT.get()));
        }
        for (int i = 0; i < wool; i++) {
            spawnAtLocation(new ItemStack(DSItems.BEEFALOWOOL.get()));
        }
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Stage", stage);
        tag.putInt("StageTicks", stageTicks);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        stage = Math.min(tag.getInt("Stage"), SCALES.length - 1);
        stageTicks = tag.contains("StageTicks") ? tag.getInt("StageTicks") : -1;
        getAttribute(Attributes.SCALE).setBaseValue(SCALES[stage] * ADULT_SCALE);
    }
}
