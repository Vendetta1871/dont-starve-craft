package net.celestiald.dontstarve.herd;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.List;
import java.util.Locale;
import net.celestiald.dontstarve.DSRefs;
import net.celestiald.dontstarve.entity.BabyBeefalo;
import net.celestiald.dontstarve.entity.Beefalo;
import net.celestiald.dontstarve.entity.Pig;
import net.celestiald.dontstarve.entity.PigKing;
import net.celestiald.dontstarve.init.DSEntities;
import net.celestiald.dontstarve.world.IslandChunkGenerator;
import net.celestiald.dontstarve.world.PigHouseBlock;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * Test commands for beefalo, pigs, the Pig King and the island's wildlife. Replies carry no commas (the test
 * runner reads "x, y, z" triples as island coordinates):
 * <ul>
 *   <li>{@code /ds beefalo info <entity>}: {@code beefalo herd N mood B wool N asleep B baby B members N herds N health H}</li>
 *   <li>{@code /ds beefalo heat <on|off>}: {@code beefalo mood on herds N}</li>
 *   <li>{@code /ds beefalo sleep <entity> <true|false>}, {@code poop <entity>}, {@code baby <entity>},
 *       {@code grow <entity>}, {@code shave <player> <entity>}</li>
 *   <li>{@code /ds pig info <entity>}: {@code pig were B asleep B home none|X/Y/Z leader NAME|none loyalty P triggers N health H}</li>
 *   <li>{@code /ds pig feed <player> <entity>}, {@code /ds pig were <entity> <true|false>}, {@code /ds pig sleep <entity> <true|false>}</li>
 *   <li>{@code /ds pighouse info <pos>}: {@code pighouse occupied B child B respawn N lit B burnt B}</li>
 *   <li>{@code /ds pigking trade <player>}: the nearest king takes the main-hand item</li>
 *   <li>{@code /ds wildlife check <island index>}: {@code wildlife island N king K beefalo B pighouses H sites S}</li>
 * </ul>
 */
public final class HerdCommands {

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("ds").requires(s -> s.hasPermission(2))
                .then(Commands.literal("beefalo")
                        .then(Commands.literal("info").then(Commands.argument("target", EntityArgument.entity())
                                .executes(HerdCommands::beefaloInfo)))
                        .then(Commands.literal("heat")
                                .then(Commands.literal("on").executes(ctx -> heat(ctx, true)))
                                .then(Commands.literal("off").executes(ctx -> heat(ctx, false))))
                        .then(Commands.literal("sleep").then(Commands.argument("target", EntityArgument.entity())
                                .then(Commands.argument("on", BoolArgumentType.bool()).executes(HerdCommands::beefaloSleep))))
                        .then(Commands.literal("poop").then(Commands.argument("target", EntityArgument.entity())
                                .executes(HerdCommands::poop)))
                        .then(Commands.literal("baby").then(Commands.argument("target", EntityArgument.entity())
                                .executes(HerdCommands::baby)))
                        .then(Commands.literal("grow").then(Commands.argument("target", EntityArgument.entity())
                                .executes(HerdCommands::grow)))
                        .then(Commands.literal("shave").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("target", EntityArgument.entity()).executes(HerdCommands::shave)))))
                .then(Commands.literal("pig")
                        .then(Commands.literal("info").then(Commands.argument("target", EntityArgument.entity())
                                .executes(HerdCommands::pigInfo)))
                        .then(Commands.literal("feed").then(Commands.argument("player", EntityArgument.player())
                                .then(Commands.argument("target", EntityArgument.entity()).executes(HerdCommands::pigFeed))))
                        .then(Commands.literal("were").then(Commands.argument("target", EntityArgument.entity())
                                .then(Commands.argument("on", BoolArgumentType.bool()).executes(HerdCommands::pigWere))))
                        .then(Commands.literal("sleep").then(Commands.argument("target", EntityArgument.entity())
                                .then(Commands.argument("on", BoolArgumentType.bool()).executes(HerdCommands::pigSleep)))))
                .then(Commands.literal("pighouse")
                        .then(Commands.literal("info").then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(HerdCommands::houseInfo))))
                .then(Commands.literal("pigking")
                        .then(Commands.literal("trade").then(Commands.argument("player", EntityArgument.player())
                                .executes(HerdCommands::kingTrade))))
                .then(Commands.literal("wildlife")
                        .then(Commands.literal("house").then(Commands.argument("island", LongArgumentType.longArg())
                                .executes(HerdCommands::wildlifeHouse)))
                        .then(Commands.literal("check").then(Commands.argument("island", LongArgumentType.longArg())
                                .executes(HerdCommands::wildlifeCheck)))));
    }

    private static ServerLevel level(CommandContext<CommandSourceStack> ctx) {
        ServerLevel islands = ctx.getSource().getServer().getLevel(DSRefs.ISLANDS);
        return islands != null ? islands : ctx.getSource().getLevel();
    }

    private static int reply(CommandContext<CommandSourceStack> ctx, String text, boolean ok) {
        ctx.getSource().sendSuccess(() -> Component.literal(text), false);
        return ok ? 1 : 0;
    }

    private static String targetName(net.minecraft.world.entity.LivingEntity target) {
        if (target == null) {
            return "none";
        }
        return target instanceof net.minecraft.world.entity.player.Player p ? p.getGameProfile().getName()
                : net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getPath();
    }

    private static String f(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }

    private static Beefalo beefalo(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Entity e = EntityArgument.getEntity(ctx, "target");
        return e instanceof Beefalo b ? b : null;
    }

    private static Pig pig(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Entity e = EntityArgument.getEntity(ctx, "target");
        return e instanceof Pig p ? p : null;
    }

    private static int beefaloInfo(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Beefalo b = beefalo(ctx);
        if (b == null) {
            return reply(ctx, "not a beefalo", false);
        }
        ServerLevel level = (ServerLevel) b.level();
        HerdData data = HerdData.get(level);
        HerdData.Herd herd = data.herd(b.herdId());
        int members = herd == null ? 0 : data.members(level, herd).size();
        return reply(ctx, "beefalo herd " + b.herdId() + " mood " + b.isInMood() + " wool " + b.wool() + " asleep " + b.isSleeping()
                + " baby " + b.isBaby() + " stage " + (b instanceof BabyBeefalo baby ? baby.stage() : -1) + " members " + members
                + " herds " + data.all().size() + " target " + targetName(b.getTarget()) + " health " + f(b.getHealth()), true);
    }

    private static int heat(CommandContext<CommandSourceStack> ctx, boolean on) {
        ServerLevel level = level(ctx);
        HerdData data = HerdData.get(level);
        data.forceMood(on);
        return reply(ctx, "beefalo mood " + (on ? "on" : "off") + " herds " + data.all().size(), true);
    }

    private static int beefaloSleep(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Beefalo b = beefalo(ctx);
        if (b == null) {
            return reply(ctx, "not a beefalo", false);
        }
        if (BoolArgumentType.getBool(ctx, "on")) {
            b.fallAsleep();
        } else {
            b.wakeUp();
        }
        return reply(ctx, "beefalo asleep " + b.isSleeping(), true);
    }

    private static int poop(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Beefalo b = beefalo(ctx);
        if (b == null) {
            return reply(ctx, "not a beefalo", false);
        }
        b.dropPoop();
        return reply(ctx, "beefalo dropped poop", true);
    }

    private static int baby(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Beefalo b = beefalo(ctx);
        if (b == null) {
            return reply(ctx, "not a beefalo", false);
        }
        ServerLevel level = (ServerLevel) b.level();
        HerdData data = HerdData.get(level);
        HerdData.Herd herd = data.herd(b.herdId());
        if (herd == null) {
            return reply(ctx, "beefalo has no herd", false);
        }
        BabyBeefalo baby = data.spawnBaby(level, herd, data.members(level, herd));
        return reply(ctx, baby == null ? "no baby spawned herd full" : "baby beefalo born herd " + herd.id, baby != null);
    }

    private static int grow(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Beefalo b = beefalo(ctx);
        if (!(b instanceof BabyBeefalo baby)) {
            return reply(ctx, "not a baby beefalo", false);
        }
        baby.advanceStage();
        return reply(ctx, baby.isAlive() ? "baby stage " + baby.stage() : "baby grew up", true);
    }

    private static int shave(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        Beefalo b = beefalo(ctx);
        if (b == null) {
            return reply(ctx, "not a beefalo", false);
        }
        int before = b.wool();
        b.mobInteract(player, InteractionHand.MAIN_HAND);
        boolean shaved = b.wool() < before;
        return reply(ctx, (shaved ? "shaved " : "not shaved ") + "wool " + b.wool() + " asleep " + b.isSleeping(), shaved);
    }

    private static int pigInfo(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Pig p = pig(ctx);
        if (p == null) {
            return reply(ctx, "not a pig", false);
        }
        BlockPos home = p.home();
        var leader = p.leader();
        return reply(ctx, "pig were " + p.isWere() + " asleep " + p.isSleeping()
                + " home " + (home == null ? "none" : home.getX() + "/" + home.getY() + "/" + home.getZ())
                + " leader " + (leader == null ? "none" : leader.getGameProfile().getName())
                + " loyalty " + f(p.loyaltyPercent()) + " triggers " + p.triggers() + " target " + targetName(p.getTarget())
                + " health " + f(p.getHealth()), true);
    }

    private static int pigFeed(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        Pig p = pig(ctx);
        if (p == null) {
            return reply(ctx, "not a pig", false);
        }
        ItemStack held = player.getMainHandItem();
        String name = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem()).getPath();
        boolean ok = p.trade(player, held);
        var leader = p.leader();
        return reply(ctx, (ok ? "pig accepted " : "pig refused ") + name + " leader " + (leader == null ? "none" : leader.getGameProfile().getName())
                + " loyalty " + f(p.loyaltyPercent()), ok);
    }

    private static int pigWere(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Pig p = pig(ctx);
        if (p == null) {
            return reply(ctx, "not a pig", false);
        }
        p.forceWere(BoolArgumentType.getBool(ctx, "on"));
        return reply(ctx, "pig were " + p.isWere() + " health " + f(p.getHealth()), true);
    }

    private static int pigSleep(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        Pig p = pig(ctx);
        if (p == null) {
            return reply(ctx, "not a pig", false);
        }
        if (BoolArgumentType.getBool(ctx, "on")) {
            p.getEntityData().set(net.celestiald.dontstarve.entity.Pig.sleepingData(), true);
        } else {
            p.wakeUp();
        }
        return reply(ctx, "pig asleep " + p.isSleeping(), true);
    }

    private static int houseInfo(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerLevel level = level(ctx);
        BlockPos pos = BlockPosArgument.getBlockPos(ctx, "pos");
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof PigHouseBlock) || !(level.getBlockEntity(pos) instanceof PigHouseBlock.PigHouseBlockEntity house)) {
            return reply(ctx, "not a pighouse", false);
        }
        return reply(ctx, "pighouse occupied " + house.isOccupied() + " child " + (house.child() != null) + " respawn " + house.respawn()
                + " lit " + state.getValue(PigHouseBlock.LIT) + " burnt " + state.getValue(PigHouseBlock.BURNT), true);
    }

    private static int kingTrade(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        List<PigKing> kings = player.level().getEntitiesOfClass(PigKing.class, player.getBoundingBox().inflate(64.0));
        if (kings.isEmpty()) {
            return reply(ctx, "no pigking near", false);
        }
        PigKing king = kings.get(0);
        for (PigKing k : kings) {
            if (k.distanceToSqr(player) < king.distanceToSqr(player)) {
                king = k;
            }
        }
        ItemStack held = player.getMainHandItem();
        int gold = net.celestiald.dontstarve.trade.Tradable.goldValue(held);
        boolean ok = king.trade(player, held);
        return reply(ctx, (ok ? "pigking accepted gold " : "pigking refused gold ") + gold, ok);
    }

    private static int wildlifeCheck(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = level(ctx);
        long island = LongArgumentType.getLong(ctx, "island");
        BlockPos centre = new BlockPos((int) (island * net.celestiald.dontstarve.world.IslandState.SPACING), 0, 0);
        var box = new net.minecraft.world.phys.AABB(centre).inflate(120.0, 400.0, 120.0);
        int king = level.getEntitiesOfClass(PigKing.class, box).size();
        int beefalo = level.getEntitiesOfClass(Beefalo.class, box, b -> !b.isBaby()).size();
        // Herds are stored per level but belong to the island they roam on (DST herds are per world).
        long herds = HerdData.get(level).all().stream().filter(h -> box.contains(h.pos)).count();
        int houses = 0;
        List<BlockPos> sites = IslandChunkGenerator.pigHouseSites(island);
        for (BlockPos site : sites) {
            for (int y = 60; y < 110; y++) {
                if (level.isLoaded(site) && level.getBlockState(new BlockPos(site.getX(), y, site.getZ())).getBlock() instanceof PigHouseBlock) {
                    houses++;
                    break;
                }
            }
        }
        return reply(ctx, "wildlife island " + island + " herds " + herds + " king " + king + " beefalo " + beefalo + " pighouses " + houses
                + " sites " + sites.size() + " beefalosites " + IslandChunkGenerator.beefaloSites(island).size(), true);
    }

    /** The first pig house site of an island, "[x, y, z]" on purpose: the runner captures it as {X} {Y} {Z}. */
    private static int wildlifeHouse(CommandContext<CommandSourceStack> ctx) {
        ServerLevel level = level(ctx);
        long island = LongArgumentType.getLong(ctx, "island");
        BlockPos site = IslandChunkGenerator.pigHouseSites(island).get(0);
        for (int y = 60; y < 110; y++) {
            BlockPos pos = new BlockPos(site.getX(), y, site.getZ());
            if (level.isLoaded(pos) && level.getBlockState(pos).getBlock() instanceof PigHouseBlock) {
                return reply(ctx, "pighouse at [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "]", true);
            }
        }
        return reply(ctx, "no pighouse at the first site", false);
    }

    private HerdCommands() {
    }
}
