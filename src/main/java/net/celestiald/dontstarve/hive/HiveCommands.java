package net.celestiald.dontstarve.hive;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.celestiald.dontstarve.DSRefs;
import net.celestiald.dontstarve.DSScale;
import net.celestiald.dontstarve.entity.DSBee;
import net.celestiald.dontstarve.world.SpiderDenBlock;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Test commands for the childspawner homes, on the islands level (replies carry no commas):
 * <ul>
 *   <li>{@code /ds den <pos> info} ("den stage S inside I emergency E health H grow T creep R"),
 *       {@code grow} (next stage, or the queen at stage 3: "den stage S" / "den queen new stage S" /
 *       "den queen den gone"), {@code advance <ds seconds>} (growth time, same replies or "den stage S"),
 *       {@code release} ("den released N"), {@code hit <damage> [player]} ("den health H" / "den destroyed"; the player is the attacker),
 *       {@code creep <player>} ("den investigators N").</li>
 *   <li>{@code /ds hive <pos> info} ("hive killer B inside I emergency E health H"), {@code release}
 *       ("hive released N" as the hit does: killer bees), {@code hit <damage>} ("hive health H" /
 *       "hive destroyed").</li>
 *   <li>{@code /ds beebox <pos> info} ("beebox honey H level L bees I burnt B"), {@code advance <ds seconds>}
 *       (the sleep growth: "beebox honey H"), {@code harvest <player>} ("beebox harvested N").</li>
 * </ul>
 */
public final class HiveCommands {

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ds").requires(s -> s.hasPermission(2))
                .then(Commands.literal("den").then(pos()
                        .then(Commands.literal("info").executes(HiveCommands::denInfo))
                        .then(Commands.literal("grow").executes(HiveCommands::denGrow))
                        .then(Commands.literal("advance").then(Commands.argument("ds", DoubleArgumentType.doubleArg(0))
                                .executes(HiveCommands::denAdvance)))
                        .then(Commands.literal("release").executes(HiveCommands::denRelease))
                        .then(Commands.literal("hit").then(Commands.argument("damage", DoubleArgumentType.doubleArg(0))
                                .executes(HiveCommands::denHit).then(player().executes(HiveCommands::denHit))))
                        .then(Commands.literal("creep").then(player().executes(HiveCommands::denCreep)))))
                .then(Commands.literal("hive").then(pos()
                        .then(Commands.literal("info").executes(HiveCommands::hiveInfo))
                        .then(Commands.literal("release").executes(HiveCommands::hiveRelease))
                        .then(Commands.literal("hit").then(Commands.argument("damage", DoubleArgumentType.doubleArg(0))
                                .executes(HiveCommands::hiveHit).then(player().executes(HiveCommands::hiveHit))))))
                .then(Commands.literal("useon").then(player().then(pos().executes(HiveCommands::useOn))))
                .then(Commands.literal("bee").then(pos().then(Commands.literal("info").executes(HiveCommands::beeInfo))))
                .then(Commands.literal("beebox").then(pos()
                        .then(Commands.literal("info").executes(HiveCommands::boxInfo))
                        .then(Commands.literal("advance").then(Commands.argument("ds", DoubleArgumentType.doubleArg(0))
                                .executes(HiveCommands::boxAdvance)))
                        .then(Commands.literal("harvest").then(player().executes(HiveCommands::boxHarvest))))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ?> pos() {
        return Commands.argument("pos", BlockPosArgument.blockPos());
    }

    private static RequiredArgumentBuilder<CommandSourceStack, ?> player() {
        return Commands.argument("player", EntityArgument.player());
    }

    private static ServerLevel level(CommandContext<CommandSourceStack> ctx) {
        ServerLevel islands = ctx.getSource().getServer().getLevel(DSRefs.ISLANDS);
        return islands != null ? islands : ctx.getSource().getLevel();
    }

    private static BlockPos pos(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        return BlockPosArgument.getBlockPos(ctx, "pos");
    }

    private static int reply(CommandContext<CommandSourceStack> ctx, String text, boolean ok) {
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return ok ? 1 : 0;
    }

    /** The optional {@code <player>} of a hit command: the attacker the defenders are set on. */
    private static ServerPlayer attacker(CommandContext<CommandSourceStack> ctx) {
        try {
            return EntityArgument.getPlayer(ctx, "player");
        } catch (IllegalArgumentException | CommandSyntaxException e) {
            return null;
        }
    }

    // ---- den ----

    private static SpiderDenBlock.SpiderDenBlockEntity den(CommandContext<CommandSourceStack> ctx, BlockPos pos) {
        return level(ctx).getBlockEntity(pos) instanceof SpiderDenBlock.SpiderDenBlockEntity den ? den : null;
    }

    private static int denInfo(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = pos(ctx);
        SpiderDenBlock.SpiderDenBlockEntity den = den(ctx, pos);
        if (den == null) {
            return reply(ctx, "no den", false);
        }
        return reply(ctx, "den stage " + den.stage() + " inside " + den.inside() + " emergency " + den.emergencyInside()
                + " health " + Math.round(den.health()) + " grow " + den.growTicks() + " creep " + den.creepRadius(), true);
    }

    private static String grownReply(ServerLevel level, BlockPos pos, int before) {
        if (!(level.getBlockState(pos).getBlock() instanceof SpiderDenBlock)) {
            return "den queen den gone";
        }
        int stage = level.getBlockState(pos).getValue(SpiderDenBlock.STAGE);
        return before == 3 ? "den queen new stage " + stage : "den stage " + stage;
    }

    private static int denGrow(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = pos(ctx);
        SpiderDenBlock.SpiderDenBlockEntity den = den(ctx, pos);
        if (den == null) {
            return reply(ctx, "no den", false);
        }
        int before = den.stage();
        den.grow(level(ctx), pos, true);
        return reply(ctx, grownReply(level(ctx), pos, before), true);
    }

    private static int denAdvance(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = pos(ctx);
        SpiderDenBlock.SpiderDenBlockEntity den = den(ctx, pos);
        if (den == null) {
            return reply(ctx, "no den", false);
        }
        int before = den.stage();
        den.advance(level(ctx), pos, DSScale.ticks(DoubleArgumentType.getDouble(ctx, "ds")));
        return reply(ctx, grownReply(level(ctx), pos, before), true);
    }

    private static int denRelease(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = pos(ctx);
        SpiderDenBlock.SpiderDenBlockEntity den = den(ctx, pos);
        if (den == null) {
            return reply(ctx, "no den", false);
        }
        return reply(ctx, "den released " + den.releaseAll(level(ctx)), true);
    }

    private static int denHit(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = pos(ctx);
        SpiderDenBlock.SpiderDenBlockEntity den = den(ctx, pos);
        if (den == null) {
            return reply(ctx, "no den", false);
        }
        den.hit(level(ctx), pos, attacker(ctx), DoubleArgumentType.getDouble(ctx, "damage"));
        return level(ctx).getBlockState(pos).getBlock() instanceof SpiderDenBlock
                ? reply(ctx, "den health " + Math.round(den.health()), true) : reply(ctx, "den destroyed", true);
    }

    private static int denCreep(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = pos(ctx);
        SpiderDenBlock.SpiderDenBlockEntity den = den(ctx, pos);
        if (den == null) {
            return reply(ctx, "no den", false);
        }
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        int before = ChildSpawner.outside(level(ctx), pos, false);
        den.creepActivate(level(ctx), player);
        return reply(ctx, "den investigators " + (ChildSpawner.outside(level(ctx), pos, false) - before), true);
    }

    // ---- hives ----

    private static BeeHiveBlock.BeeHiveBlockEntity hive(CommandContext<CommandSourceStack> ctx, BlockPos pos) {
        return level(ctx).getBlockEntity(pos) instanceof BeeHiveBlock.BeeHiveBlockEntity hive ? hive : null;
    }

    private static int hiveInfo(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = pos(ctx);
        BeeHiveBlock.BeeHiveBlockEntity hive = hive(ctx, pos);
        if (hive == null) {
            return reply(ctx, "no hive", false);
        }
        return reply(ctx, "hive killer " + hive.isKillerHive() + " inside " + hive.inside() + " emergency "
                + hive.emergencyInside() + " health " + Math.round(hive.health()), true);
    }

    private static int hiveRelease(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = pos(ctx);
        BeeHiveBlock.BeeHiveBlockEntity hive = hive(ctx, pos);
        if (hive == null) {
            return reply(ctx, "no hive", false);
        }
        int before = ChildSpawner.outside(level(ctx), pos, false) + ChildSpawner.outside(level(ctx), pos, true);
        hive.childAttacked(level(ctx), null);
        int after = ChildSpawner.outside(level(ctx), pos, false) + ChildSpawner.outside(level(ctx), pos, true);
        return reply(ctx, "hive released " + (after - before), true);
    }

    private static int hiveHit(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = pos(ctx);
        BeeHiveBlock.BeeHiveBlockEntity hive = hive(ctx, pos);
        if (hive == null) {
            return reply(ctx, "no hive", false);
        }
        hive.hit(level(ctx), pos, attacker(ctx), DoubleArgumentType.getDouble(ctx, "damage"));
        return level(ctx).getBlockState(pos).getBlock() instanceof BeeHiveBlock
                ? reply(ctx, "hive health " + Math.round(hive.health()), true) : reply(ctx, "hive destroyed", true);
    }

    // ---- bee box ----

    private static BeeBoxBlock.BeeBoxBlockEntity box(CommandContext<CommandSourceStack> ctx, BlockPos pos) {
        return level(ctx).getBlockEntity(pos) instanceof BeeBoxBlock.BeeBoxBlockEntity box ? box : null;
    }

    private static int boxInfo(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = pos(ctx);
        BeeBoxBlock.BeeBoxBlockEntity box = box(ctx, pos);
        if (box == null) {
            return reply(ctx, "no beebox", false);
        }
        var state = level(ctx).getBlockState(pos);
        return reply(ctx, "beebox honey " + box.honey() + " level " + state.getValue(BeeBoxBlock.HONEY) + " bees "
                + box.inside() + " burnt " + state.getValue(BeeBoxBlock.BURNT), true);
    }

    private static int boxAdvance(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = pos(ctx);
        BeeBoxBlock.BeeBoxBlockEntity box = box(ctx, pos);
        if (box == null) {
            return reply(ctx, "no beebox", false);
        }
        box.sleepGrow(level(ctx), pos, DSScale.ticks(DoubleArgumentType.getDouble(ctx, "ds")));
        return reply(ctx, "beebox honey " + box.honey(), true);
    }

    private static int boxHarvest(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = pos(ctx);
        BeeBoxBlock.BeeBoxBlockEntity box = box(ctx, pos);
        if (box == null) {
            return reply(ctx, "no beebox", false);
        }
        int honey = box.harvest(level(ctx), pos, EntityArgument.getPlayer(ctx, "player"));
        return reply(ctx, honey > 0 ? "beebox harvested " + honey : "beebox nothing to harvest", honey > 0);
    }

    /** Uses the main-hand item on the top of the block (planting an eggsack, letting a bee go). */
    private static int useOn(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        BlockPos pos = pos(ctx);
        ItemStack stack = player.getMainHandItem();
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, 0.5, 0), Direction.UP, pos, false);
        InteractionResult result = stack.useOn(new UseOnContext(player.serverLevel(), player, InteractionHand.MAIN_HAND, stack, hit));
        return reply(ctx, "useon " + id + " " + (result.consumesAction() ? "used" : "refused"), result.consumesAction());
    }

    /** The bee nearest to the position: "bee flowers N killer B home X Y Z" (home none when homeless). */
    private static int beeInfo(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos pos = pos(ctx);
        DSBee bee = level(ctx).getEntitiesOfClass(DSBee.class, new AABB(pos).inflate(40)).stream()
                .min(java.util.Comparator.comparingDouble(b -> b.distanceToSqr(Vec3.atCenterOf(pos)))).orElse(null);
        if (bee == null) {
            return reply(ctx, "no bee", false);
        }
        BlockPos home = bee.hiveHome();
        return reply(ctx, "bee flowers " + bee.flowers().size() + " killer " + bee.isKiller() + " home "
                + (home == null ? "none" : home.getX() + " " + home.getY() + " " + home.getZ()), true);
    }

    private HiveCommands() {
    }
}
