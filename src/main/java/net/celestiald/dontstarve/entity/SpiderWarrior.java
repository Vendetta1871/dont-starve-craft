package net.celestiald.dontstarve.entity;

import net.celestiald.dontstarve.DSScale;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LeapAtTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;

/**
 * Spider Warrior (DST prefab "spider_warrior", prefabs/spider.lua create_warrior): the tough spider
 * dens of tier 2+ send out to defend. SPIDER_WARRIOR_HEALTH 400 -> 53.3, damage 20 -> 2.7, attack
 * period 4 s + 0-2 s (picked per spider), target distance 10, walks at 4 and runs at 5. It attacks from
 * a leap (attack range 6, hit range 3, the "jump" of SGspider's warrior attack). Same loot as the spider.
 */
public class SpiderWarrior extends DSSpider {

    private static final double TARGET_DIST = DSScale.blocks(10);
    private static final double WALK_SPEED = 4;
    private static final double RUN_SPEED = 5;

    private final int attackPeriod;

    public SpiderWarrior(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        xpReward = 5;
        attackPeriod = ticks(4 + random.nextDouble() * 2);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return DSSpider.createAttributes()
                .add(Attributes.MAX_HEALTH, DSScale.stat(400))
                .add(Attributes.ATTACK_DAMAGE, DSScale.stat(20))
                .add(Attributes.MOVEMENT_SPEED, DSScale.mobSpeed(RUN_SPEED));
    }

    @Override
    protected int attackPeriodTicks() {
        return attackPeriod;
    }

    @Override
    protected double targetDist() {
        return TARGET_DIST;
    }

    @Override
    protected double walkSpeed() {
        return WALK_SPEED;
    }

    @Override
    protected double runSpeed() {
        return RUN_SPEED;
    }

    @Override
    protected void addExtraGoals() {
        goalSelector.addGoal(2, new LeapAtTargetGoal(this, 0.4F));
    }
}
