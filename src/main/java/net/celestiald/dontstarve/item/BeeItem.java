package net.celestiald.dontstarve.item;

import net.celestiald.dontstarve.entity.DSBee;
import net.celestiald.dontstarve.init.DSEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/**
 * A bee in the inventory (DST "bee", prefabs/bee.lua: inventoryitem with canbepickedupalive). Dropped
 * it is a live, homeless bee again, which is what using the item on a block does here.
 */
public class BeeItem extends Item {

    public BeeItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)) {
            return InteractionResult.SUCCESS;
        }
        DSBee bee = DSEntities.BEE.get().create(level);
        if (bee == null) {
            return InteractionResult.FAIL;
        }
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        bee.moveTo(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, context.getRotation(), 0.0F);
        bee.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), MobSpawnType.SPAWN_EGG, null);
        level.addFreshEntity(bee);
        if (context.getPlayer() == null || !context.getPlayer().getAbilities().instabuild) {
            context.getItemInHand().shrink(1);
        }
        return InteractionResult.CONSUME;
    }
}
