package net.celestiald.dontstarve.critter;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.celestiald.dontstarve.DSRefs;
import net.celestiald.dontstarve.entity.DSBird;
import net.celestiald.dontstarve.entity.DSButterfly;
import net.celestiald.dontstarve.entity.DSRabbit;
import net.celestiald.dontstarve.init.DSEntities;
import net.celestiald.dontstarve.world.RabbitHoleBlock;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Test commands for the small wildlife (replies carry no commas, see WorkCommands):
 * <ul>
 *   <li>{@code /ds critter spawn birds <player> [crow|robin|robin_winter]}: a bird glides in near the player at once;</li>
 *   <li>{@code /ds critter spawn birdat <pos> [species]}: the same at a given ground position (seeds nearby are used as bait);</li>
 *   <li>{@code /ds critter spawned [reset]}: how many birds and butterflies the natural spawners made since the last reset;</li>
 *   <li>{@code /ds critter spawn butterfly <player>}: a butterfly appears on a flower near the player;</li>
 *   <li>{@code /ds critter info <entities>}: rabbit look and mode, bird state, butterfly mode;</li>
 *   <li>{@code /ds critter spawners on|off}: natural bird and butterfly spawning;</li>
 *   <li>{@code /ds critter calm on|off}: landed birds stop flying away on their own (threats and night still scare them);</li>
 *   <li>{@code /ds rabbithole <pos> release|fire|info}: let the rabbit out, fire the spawner on the next tick, read the state.</li>
 * </ul>
 */
public final class CritterCommands {

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ds").requires(s -> s.hasPermission(2))
                .then(Commands.literal("critter")
                        .then(Commands.literal("spawn")
                                .then(Commands.literal("birds")
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(ctx -> spawnBird(ctx, null))
                                                .then(Commands.argument("species", StringArgumentType.word())
                                                        .executes(ctx -> spawnBird(ctx, StringArgumentType.getString(ctx, "species"))))))
                                .then(Commands.literal("birdat")
                                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                                .executes(ctx -> spawnBirdAt(ctx, null))
                                                .then(Commands.argument("species", StringArgumentType.word())
                                                        .executes(ctx -> spawnBirdAt(ctx, StringArgumentType.getString(ctx, "species"))))))
                                .then(Commands.literal("butterfly")
                                        .then(Commands.argument("player", EntityArgument.player())
                                                .executes(CritterCommands::spawnButterfly))))
                        .then(Commands.literal("info")
                                .then(Commands.argument("targets", EntityArgument.entities())
                                        .executes(CritterCommands::info)))
                        .then(Commands.literal("spawned")
                                .executes(ctx -> spawned(ctx, false))
                                .then(Commands.literal("reset").executes(ctx -> spawned(ctx, true))))
                        .then(Commands.literal("calm")
                                .then(Commands.literal("on").executes(ctx -> calm(ctx, true)))
                                .then(Commands.literal("off").executes(ctx -> calm(ctx, false))))
                        .then(Commands.literal("spawners")
                                .then(Commands.literal("on").executes(ctx -> spawners(ctx, true)))
                                .then(Commands.literal("off").executes(ctx -> spawners(ctx, false)))))
                .then(Commands.literal("rabbithole")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.literal("release").executes(ctx -> hole(ctx, "release")))
                                .then(Commands.literal("fire").executes(ctx -> hole(ctx, "fire")))
                                .then(Commands.literal("info").executes(ctx -> hole(ctx, "info"))))));
    }

    private static int reply(CommandContext<CommandSourceStack> ctx, String text, int result) {
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return result;
    }

    private static EntityType<? extends DSBird> species(String species) {
        return switch (species) {
            case "crow" -> DSEntities.CROW.get();
            case "robin" -> DSEntities.ROBIN.get();
            case "robin_winter" -> DSEntities.ROBIN_WINTER.get();
            default -> null;
        };
    }

    private static int spawnBirdAt(CommandContext<CommandSourceStack> ctx, String species) throws CommandSyntaxException {
        ServerLevel level = ctx.getSource().getServer().getLevel(DSRefs.ISLANDS);
        BlockPos pos = BlockPosArgument.getBlockPos(ctx, "pos");
        EntityType<? extends DSBird> type = species == null ? null : species(species);
        if (species != null && type == null) {
            return reply(ctx, "unknown bird " + species, 0);
        }
        DSBird bird = BirdSpawner.spawnAt(level, pos, level.getBlockState(pos.below()), type);
        return reply(ctx, "bird " + BuiltInRegistries.ENTITY_TYPE.getKey(bird.getType()).getPath() + " gliding", 1);
    }

    private static int spawned(CommandContext<CommandSourceStack> ctx, boolean reset) {
        String text = "spawned birds " + BirdSpawner.spawned + " butterflies " + ButterflySpawner.spawned;
        if (reset) {
            BirdSpawner.spawned = 0;
            ButterflySpawner.spawned = 0;
        }
        return reply(ctx, text, 1);
    }

    private static int spawnBird(CommandContext<CommandSourceStack> ctx, String species) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        ServerLevel level = player.serverLevel();
        EntityType<? extends DSBird> type = species == null ? null : species(species);
        if (species != null && type == null) {
            return reply(ctx, "unknown bird " + species, 0);
        }
        DSBird bird = BirdSpawner.spawnFor(level, player, type);
        return bird == null ? reply(ctx, "no spawn point", 0)
                : reply(ctx, "bird " + BuiltInRegistries.ENTITY_TYPE.getKey(bird.getType()).getPath() + " gliding", 1);
    }

    private static int spawnButterfly(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        DSButterfly butterfly = ButterflySpawner.spawnFor(player.serverLevel(), player, true);
        return butterfly == null ? reply(ctx, "no flower", 0) : reply(ctx, "butterfly spawned", 1);
    }

    private static int calm(CommandContext<CommandSourceStack> ctx, boolean on) {
        DSBird.calm = on;
        return reply(ctx, "birds calm " + (on ? "on" : "off"), 1);
    }

    private static int spawners(CommandContext<CommandSourceStack> ctx, boolean on) {
        BirdSpawner.paused = !on;
        return reply(ctx, "critter spawners " + (on ? "on" : "off"), 1);
    }

    private static int info(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        List<String> lines = new ArrayList<>();
        for (Entity entity : EntityArgument.getEntities(ctx, "targets")) {
            String id = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath();
            if (entity instanceof DSRabbit rabbit) {
                String look = switch (rabbit.look()) {
                    case DSRabbit.LOOK_WINTER -> "winter";
                    case DSRabbit.LOOK_BEARDLING -> "beardling";
                    default -> "normal";
                };
                lines.add(id + " look=" + look + " mode=" + rabbit.mode() + " home=" + (rabbit.getHome() != null ? "yes" : "no"));
            } else if (entity instanceof DSBird bird) {
                lines.add(id + " state=" + bird.state().name().toLowerCase(Locale.ROOT));
            } else if (entity instanceof DSButterfly butterfly) {
                lines.add(id + " mode=" + butterfly.mode().name().toLowerCase(Locale.ROOT) + " flowers=" + butterfly.pollinatedCount());
            }
        }
        return lines.isEmpty() ? reply(ctx, "no critters", 0) : reply(ctx, String.join(" | ", lines), lines.size());
    }

    private static int hole(CommandContext<CommandSourceStack> ctx, String action) throws CommandSyntaxException {
        ServerLevel level = ctx.getSource().getServer().getLevel(DSRefs.ISLANDS);
        BlockPos pos = BlockPosArgument.getBlockPos(ctx, "pos");
        if (!(level.getBlockEntity(pos) instanceof RabbitHoleBlock.RabbitHoleBlockEntity hole)) {
            return reply(ctx, "no rabbit hole", 0);
        }
        switch (action) {
            case "release" -> {
                return hole.release(level, pos) ? reply(ctx, "rabbit released", 1) : reply(ctx, "nobody inside", 0);
            }
            case "fire" -> {
                hole.fireNow();
                return reply(ctx, "spawner fires", 1);
            }
            default -> {
                return reply(ctx, "rabbithole " + hole.occupancy().name().toLowerCase(Locale.ROOT)
                        + " pending=" + (hole.timer() >= 0) + " queued=" + hole.queued(), 1);
            }
        }
    }

    private CritterCommands() {
    }
}
