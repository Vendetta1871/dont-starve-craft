package net.celestiald.dontstarve.world;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.celestiald.dontstarve.DSRefs;
import net.celestiald.dontstarve.DontStarveCraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The spider den's creep (GroundCreepEntity, TUNING.SPIDERDEN_CREEP_RADIUS 5/9/9): there is no
 * creep ground texture, but the zone around a den works as in DST: a player in it moves at the
 * locomotor's slowmultiplier 0.6 (ghosts are unaffected) and stepping onto it first
 * (locomotor "creepactivate") makes the den send investigators.
 */
public final class SpiderCreep {

    private static final net.minecraft.resources.ResourceLocation SLOW_ID = DontStarveCraft.rl("creep");
    /** locomotor.slowmultiplier. */
    private static final double SLOW = 0.6 - 1.0;
    private static final Map<UUID, Boolean> ON_CREEP = new HashMap<>();

    public static void onServerTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 4 != 0) {
            return;
        }
        ServerLevel islands = event.getServer().getLevel(DSRefs.ISLANDS);
        if (islands == null) {
            return;
        }
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            boolean here = player.level() == islands && SpiderDenBlock.triggersCreep(player);
            boolean was = ON_CREEP.getOrDefault(player.getUUID(), false);
            boolean on = false;
            if (here) {
                for (SpiderDenBlock.SpiderDenBlockEntity den : SpiderDenBlock.dens(islands)) {
                    double dx = player.getX() - (den.getBlockPos().getX() + 0.5);
                    double dz = player.getZ() - (den.getBlockPos().getZ() + 0.5);
                    int radius = den.creepRadius();
                    if (dx * dx + dz * dz <= (double) radius * radius && Math.abs(player.getY() - den.getBlockPos().getY()) <= 6) {
                        on = true;
                        if (!was) {
                            den.creepActivate(islands, player);
                        }
                    }
                }
            }
            if (on != was) {
                ON_CREEP.put(player.getUUID(), on);
            }
            AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) {
                boolean slowed = speed.getModifier(SLOW_ID) != null;
                if (on && !slowed) {
                    speed.addTransientModifier(new AttributeModifier(SLOW_ID, SLOW, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                } else if (!on && slowed) {
                    speed.removeModifier(SLOW_ID);
                }
            }
        }
    }

    private SpiderCreep() {
    }
}
