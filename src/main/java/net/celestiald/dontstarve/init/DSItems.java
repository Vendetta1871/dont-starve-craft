package net.celestiald.dontstarve.init;

import net.celestiald.dontstarve.DontStarveCraft;
import net.celestiald.dontstarve.item.DSToolItem;
import net.celestiald.dontstarve.item.MonsterMeatItem;
import net.celestiald.dontstarve.work.DSAction;
import net.celestiald.dontstarve.portal.CodexUmbraItem;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class DSItems {

    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(DontStarveCraft.MODID);

    public static final DeferredItem<BlockItem> MARBLE = ITEMS.registerSimpleBlockItem(DSBlocks.MARBLE);
    public static final DeferredItem<BlockItem> POLISHED_MARBLE = ITEMS.registerSimpleBlockItem(DSBlocks.POLISHED_MARBLE);
    public static final DeferredItem<BlockItem> MARBLE_BRICKS = ITEMS.registerSimpleBlockItem(DSBlocks.MARBLE_BRICKS);
    public static final DeferredItem<BlockItem> GRAVE = ITEMS.registerSimpleBlockItem(DSBlocks.GRAVE);
    public static final DeferredItem<BlockItem> RESURRECTION_STATUE =
            ITEMS.registerSimpleBlockItem(DSBlocks.RESURRECTION_STATUE);

    // DS material items — canonical DST prefab ids (docs/dont-starve/09).
    // Textures are vanilla placeholders until real art exists.
    public static final DeferredItem<Item> CUTGRASS = ITEMS.registerItem("cutgrass",
            Item::new, new Item.Properties().stacksTo(20));
    public static final DeferredItem<Item> TWIGS = ITEMS.registerItem("twigs",
            Item::new, new Item.Properties().stacksTo(20));
    public static final DeferredItem<Item> BOARDS = ITEMS.registerItem("boards",
            Item::new, new Item.Properties().stacksTo(10));
    public static final DeferredItem<Item> SPIDERGLAND = ITEMS.registerItem("spidergland",
            Item::new, new Item.Properties().stacksTo(20));
    /** Spider loot (spider.lua:645-650); the rope/tent material. */
    public static final DeferredItem<Item> SILK = ITEMS.registerItem("silk",
            Item::new, new Item.Properties().stacksTo(40));
    public static final DeferredItem<Item> BEARDHAIR = ITEMS.registerItem("beardhair",
            Item::new, new Item.Properties().stacksTo(20));
    /** Hound loot (hound.lua:110-113); STACK_SIZE_SMALLITEM = 40. */
    public static final DeferredItem<Item> HOUNDSTOOTH = ITEMS.registerItem("houndstooth",
            Item::new, new Item.Properties().stacksTo(40));
    /** Hound loot; edible with a health penalty, see MonsterMeatItem. */
    /** Rot (DST "spoiled_food", prefabs/spoiledfood.lua): what perished food becomes; SPOILED_HEALTH -1, SPOILED_HUNGER -10. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> SPOILED_FOOD = ITEMS.registerItem("spoiled_food",
            p -> new net.celestiald.dontstarve.item.DSFoodItem(p, new net.celestiald.dontstarve.item.DSFoodItem.Edible(-10.0F, -1.0F, 0.0F))
                    .foodType(net.celestiald.dontstarve.item.DSFoodItem.FoodType.ROUGHAGE),
            new Item.Properties().stacksTo(40)
                    .food(new FoodProperties.Builder().nutrition(0).saturationModifier(0.0F).alwaysEdible().build()));

    public static final DeferredItem<MonsterMeatItem> MONSTERMEAT = ITEMS.registerItem("monstermeat",
            p -> {
                MonsterMeatItem meat = new MonsterMeatItem(p);
                // meats.lua:284: cookable -> cookedmonstermeat, dryable -> monstermeat_dried in DRY_FAST (1 day).
                meat.cookInto(() -> DSItems.COOKEDMONSTERMEAT.get()).dryInto(() -> DSItems.MONSTERMEAT_DRIED.get(), 480.0F);
                return meat;
            }, new Item.Properties().stacksTo(40)
                    .food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.2F).build()));

    /** Cooked Monster Meat (meats.lua:306-321): hunger 18.75, health -HEALING_SMALL 3, sanity -SANITY_SMALL 10, PERISH_SLOW 15 days. */
    public static final DeferredItem<MonsterMeatItem> COOKEDMONSTERMEAT = ITEMS.registerItem("cookedmonstermeat",
            p -> new MonsterMeatItem(p, new net.celestiald.dontstarve.item.DSFoodItem.Edible(18.75F, -3.0F, -10.0F), 15 * 480.0F),
            new Item.Properties().stacksTo(40)
                    .food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.2F).build()));

    /** Monster Jerky (meats.lua:323-337): hunger 18.75, health -3, sanity -SANITY_TINY 5, PERISH_PRESERVED 20 days. */
    public static final DeferredItem<MonsterMeatItem> MONSTERMEAT_DRIED = ITEMS.registerItem("monstermeat_dried",
            p -> new MonsterMeatItem(p, new net.celestiald.dontstarve.item.DSFoodItem.Edible(18.75F, -3.0F, -5.0F), 20 * 480.0F),
            new Item.Properties().stacksTo(40)
                    .food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.2F).build()));

    /** Telltale Heart: a living player revives a ghost with it at 25 % HP. */
    public static final DeferredItem<Item> REVIVER = ITEMS.registerItem("reviver",
            Item::new, new Item.Properties().stacksTo(20));

    // Moon escape line: Moon Rock (canonical DST id) -> Moon Rock Idol (key)
    // -> Sky Portal (our escape structure).
    public static final DeferredItem<Item> MOONROCKNUGGET = ITEMS.registerItem("moonrocknugget",
            Item::new, new Item.Properties().stacksTo(20));
    public static final DeferredItem<Item> MOONROCKIDOL = ITEMS.registerItem("moonrockidol",
            Item::new, new Item.Properties().stacksTo(20));
    public static final DeferredItem<BlockItem> SKY_PORTAL =
            ITEMS.registerSimpleBlockItem(DSBlocks.SKY_PORTAL);
    /** Dug grass tuft / sapling: replant them (DST "dug_grass", "dug_sapling"). */
    public static final DeferredItem<BlockItem> DUG_GRASS = ITEMS.registerItem("dug_grass",
            properties -> new net.celestiald.dontstarve.item.DugPlantItem(DSBlocks.GRASS.get(), properties), new Item.Properties().stacksTo(10));
    public static final DeferredItem<BlockItem> DUG_SAPLING = ITEMS.registerItem("dug_sapling",
            properties -> new net.celestiald.dontstarve.item.DugPlantItem(DSBlocks.SAPLING.get(), properties), new Item.Properties().stacksTo(10));
    public static final DeferredItem<BlockItem> ROCK1 = ITEMS.registerSimpleBlockItem(DSBlocks.ROCK1);
    public static final DeferredItem<BlockItem> ROCK2 = ITEMS.registerSimpleBlockItem(DSBlocks.ROCK2);
    public static final DeferredItem<BlockItem> ROCK_MOON = ITEMS.registerSimpleBlockItem(DSBlocks.ROCK_MOON);
    /** Boulder loot; STACK_SIZE_SMALLITEM = 40 (inv_rocks.lua:55, nitre.lua:39). */
    public static final DeferredItem<Item> ROCKS = ITEMS.registerItem("rocks",
            Item::new, new Item.Properties().stacksTo(40));
    public static final DeferredItem<Item> NITRE = ITEMS.registerItem("nitre",
            Item::new, new Item.Properties().stacksTo(40));
    public static final DeferredItem<BlockItem> SPIDER_DEN =
            ITEMS.registerSimpleBlockItem(DSBlocks.SPIDER_DEN);

    public static final DeferredItem<BlockItem> BEEHIVE = ITEMS.registerSimpleBlockItem(DSBlocks.BEEHIVE);
    public static final DeferredItem<BlockItem> WASPHIVE = ITEMS.registerSimpleBlockItem(DSBlocks.WASPHIVE);
    /** Built through the crafting menu's placer (beebox recipe). */
    public static final DeferredItem<BlockItem> BEEBOX = ITEMS.registerSimpleBlockItem(DSBlocks.BEEBOX);

    /** Spider Eggs (spidereggsack.lua): plant one to get a new small den; STACK_SIZE_LARGEITEM 10. */
    public static final DeferredItem<BlockItem> SPIDEREGGSACK = ITEMS.registerItem("spidereggsack",
            properties -> new net.celestiald.dontstarve.item.DugPlantItem(DSBlocks.SPIDER_DEN.get(), properties),
            new Item.Properties().stacksTo(10));
    /** Honeycomb (honeycomb.lua): the default stackable size STACK_SIZE_MEDITEM 20. */
    public static final DeferredItem<Item> HONEYCOMB = ITEMS.registerItem("honeycomb",
            Item::new, new Item.Properties().stacksTo(20));
    /** Stinger (stinger.lua): STACK_SIZE_SMALLITEM 40. */
    public static final DeferredItem<Item> STINGER = ITEMS.registerItem("stinger",
            Item::new, new Item.Properties().stacksTo(40));
    /** Honey (honey.lua): hunger CALORIES_TINY, health HEALING_SMALL 3, PERISH_SUPERSLOW 40 days. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> HONEY = food("honey", 9.375F, 3.0F, 40 * 480.0F);
    /** A bee as an inventory item (bee.lua: inventoryitem, stackable 20): put it down to let it fly. */
    public static final DeferredItem<net.celestiald.dontstarve.item.BeeItem> BEE = ITEMS.registerItem("bee",
            net.celestiald.dontstarve.item.BeeItem::new, new Item.Properties().stacksTo(20));

    // Prototyper structures: built through the crafting menu's placer, never carried in survival.
    public static final DeferredItem<BlockItem> RESEARCHLAB = ITEMS.registerSimpleBlockItem(DSBlocks.RESEARCHLAB);
    public static final DeferredItem<BlockItem> RESEARCHLAB2 = ITEMS.registerSimpleBlockItem(DSBlocks.RESEARCHLAB2);
    public static final DeferredItem<BlockItem> RESEARCHLAB4 = ITEMS.registerSimpleBlockItem(DSBlocks.RESEARCHLAB4);
    public static final DeferredItem<BlockItem> RESEARCHLAB3 = ITEMS.registerSimpleBlockItem(DSBlocks.RESEARCHLAB3);

    // Fueled fires: built through the crafting menu's placer (campfire, firepit recipes).
    public static final DeferredItem<BlockItem> CAMPFIRE = ITEMS.registerSimpleBlockItem(DSBlocks.CAMPFIRE);
    public static final DeferredItem<BlockItem> FIREPIT = ITEMS.registerSimpleBlockItem(DSBlocks.FIREPIT);

    // Food structures: built through the crafting menu's placer (meatrack; the icebox needs gears).
    public static final DeferredItem<BlockItem> MEATRACK = ITEMS.registerSimpleBlockItem(DSBlocks.MEATRACK);
    public static final DeferredItem<BlockItem> ICEBOX = ITEMS.registerSimpleBlockItem(DSBlocks.ICEBOX);

    // Refined materials (REFINE tab). Stack sizes: cutstone/transistor STACK_SIZE_LARGEITEM 10,
    // rope the stackable default STACK_SIZE_MEDITEM 20.
    public static final DeferredItem<Item> CUTSTONE = ITEMS.registerItem("cutstone",
            Item::new, new Item.Properties().stacksTo(10));
    public static final DeferredItem<Item> ROPE = ITEMS.registerItem("rope",
            Item::new, new Item.Properties().stacksTo(20));
    public static final DeferredItem<Item> TRANSISTOR = ITEMS.registerItem("transistor",
            Item::new, new Item.Properties().stacksTo(10));

    /** What burnt objects leave behind (DefaultBurntFn); STACK_SIZE_SMALLITEM 40. */
    public static final DeferredItem<Item> ASH = ITEMS.registerItem("ash",
            Item::new, new Item.Properties().stacksTo(40));

    /** DST pinecone: plant it on the ground to grow an evergreen (pinecone.lua deployable PLANT); STACK_SIZE_SMALLITEM 40. */
    public static final DeferredItem<BlockItem> PINECONE = ITEMS.registerItem("pinecone",
            properties -> new net.celestiald.dontstarve.item.DugPlantItem(DSBlocks.PINECONE_SAPLING.get(), properties), new Item.Properties().stacksTo(40));
    /** DST charcoal (burnt trees, campfires); STACK_SIZE_SMALLITEM 40. */
    public static final DeferredItem<Item> CHARCOAL = ITEMS.registerItem("charcoal",
            Item::new, new Item.Properties().stacksTo(40));

    // DST tools (prefabs/axe.lua, pickaxe.lua, shovel.lua, hammer.lua, razor.lua, pitchfork.lua).
    // TUNING: AXE_USES 100, PICKAXE_USES 33, SHOVEL_USES 25, HAMMER_USES 75, PITCHFORK_USES 25;
    // golden tools wear 1/GOLDENTOOLFACTOR (4) per action and per attack; pitchfork 1/8 per turf.
    // Damage: AXE/PICK_DAMAGE wilson_attack * .8 = 27.2, HAMMER/SHOVEL/PITCHFORK_DAMAGE * .5 = 17.
    public static final DeferredItem<DSToolItem> AXE = tool("axe", DSAction.CHOP, 100, 1, 1, 27.2);
    public static final DeferredItem<DSToolItem> GOLDENAXE = tool("goldenaxe", DSAction.CHOP, 100, 0.25, 0.25, 27.2);
    public static final DeferredItem<DSToolItem> PICKAXE = tool("pickaxe", DSAction.MINE, 33, 1, 1, 27.2);
    public static final DeferredItem<DSToolItem> GOLDENPICKAXE = tool("goldenpickaxe", DSAction.MINE, 33, 0.25, 0.25, 27.2);
    public static final DeferredItem<DSToolItem> SHOVEL = tool("shovel", DSAction.DIG, 25, 1, 1, 17);
    public static final DeferredItem<DSToolItem> GOLDENSHOVEL = tool("goldenshovel", DSAction.DIG, 25, 0.25, 0.25, 17);
    public static final DeferredItem<DSToolItem> HAMMER = tool("hammer", DSAction.HAMMER, 75, 1, 1, 17);
    public static final DeferredItem<DSToolItem> PITCHFORK = tool("pitchfork", DSAction.TERRAFORM, 25, 0.125, 1, 17);
    public static final DeferredItem<DSToolItem> GOLDENPITCHFORK = tool("goldenpitchfork", DSAction.TERRAFORM, 25, 0.125 / 4, 0.25, 17);
    /** The razor has no finiteuses and no weapon component. */
    public static final DeferredItem<DSToolItem> RAZOR = tool("razor", DSAction.SHAVE, 0, 1, 0, 0);

    private static DeferredItem<DSToolItem> tool(String id, DSAction action, double uses, double consumption,
                                                 double attackWear, double damage) {
        return ITEMS.registerItem(id, p -> new DSToolItem(p, action, uses, consumption, attackWear, damage),
                new Item.Properties());
    }

    /** Codex Umbra (DST "waxwelljournal"): read it to travel to the islands. */
    public static final DeferredItem<CodexUmbraItem> WAXWELLJOURNAL = ITEMS.registerItem("waxwelljournal",
            CodexUmbraItem::new, new Item.Properties().stacksTo(1));

    // DS-3 forest flora (berrybush.lua, carrot.lua, flower.lua, reeds.lua, veggies.lua, petals.lua).
    // Foods perish into rot; PERISH_FAST 6 days = 2880 s, PERISH_MED 10 days = 4800 s (day 480 s);
    // calories: TINY 9.375, SMALL 12.5; HEALING_TINY 1. Textures are vanilla placeholders.
    /** Berries (veggies.lua:85): hunger CALORIES_TINY, no health, PERISH_FAST. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> BERRIES = food("berries", 9.375F, 0.0F, 2880.0F,
            f -> f.cookInto(() -> DSItems.BERRIES_COOKED.get()));
    /** Roasted Berries (veggies.lua:85 cooked values): hunger CALORIES_SMALL, health HEALING_TINY, PERISH_SUPERFAST 3 days. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> BERRIES_COOKED = food("berries_cooked", 12.5F, 1.0F, 1440.0F);
    /** Roasted Carrot (veggies.lua:45 cooked values): hunger CALORIES_SMALL, health HEALING_SMALL 3, PERISH_FAST 6 days. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> CARROT_COOKED = food("carrot_cooked", 12.5F, 3.0F, 2880.0F);
    /** Carrot (veggies.lua:45): hunger CALORIES_SMALL, health HEALING_TINY, PERISH_MED. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> CARROT = food("carrot", 12.5F, 1.0F, 4800.0F,
            f -> f.cookInto(() -> DSItems.CARROT_COOKED.get()));
    /** Petals (petals.lua:96-118): health HEALING_TINY, no hunger, PERISH_FAST. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> PETALS = food("petals", 0.0F, 1.0F, 2880.0F);
    /** Cut reeds (cutreeds.lua): STACK_SIZE_SMALLITEM 40; roughage, not edible by players. */
    public static final DeferredItem<Item> CUTREEDS = ITEMS.registerItem("cutreeds",
            Item::new, new Item.Properties().stacksTo(40));
    /** Dug berry bushes: planting transplants them (STACK_SIZE_LARGEITEM 10, plantables.lua:85). */
    public static final DeferredItem<BlockItem> DUG_BERRYBUSH = ITEMS.registerItem("dug_berrybush",
            properties -> new net.celestiald.dontstarve.item.DugPlantItem(DSBlocks.BERRYBUSH.get(), properties),
            new Item.Properties().stacksTo(10));
    public static final DeferredItem<BlockItem> DUG_BERRYBUSH2 = ITEMS.registerItem("dug_berrybush2",
            properties -> new net.celestiald.dontstarve.item.DugPlantItem(DSBlocks.BERRYBUSH2.get(), properties),
            new Item.Properties().stacksTo(10));
    public static final DeferredItem<BlockItem> BERRYBUSH = ITEMS.registerSimpleBlockItem(DSBlocks.BERRYBUSH);
    public static final DeferredItem<BlockItem> BERRYBUSH2 = ITEMS.registerSimpleBlockItem(DSBlocks.BERRYBUSH2);
    public static final DeferredItem<BlockItem> CARROT_PLANTED = ITEMS.registerSimpleBlockItem(DSBlocks.CARROT_PLANTED);
    public static final DeferredItem<BlockItem> FLOWER = ITEMS.registerSimpleBlockItem(DSBlocks.FLOWER);
    public static final DeferredItem<BlockItem> REEDS = ITEMS.registerSimpleBlockItem(DSBlocks.REEDS);

    // ---- Herd drops (prefabs/meats.lua raw/cooked/driedmeat, poop.lua, beefalowool.lua, horn.lua, pigskin.lua) ----
    /** Meat (meats.lua:371-387): hunger CALORIES_MED 25, health HEALING_TINY 1, sanity -SANITY_SMALL 10, PERISH_FAST 6 days; cookable, dryable in DRY_MED (2 days); stackable default 20. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> MEAT = meat("meat", 25.0F, 1.0F, -10.0F, 6 * 480.0F,
            f -> f.cookInto(() -> DSItems.COOKEDMEAT.get()).dryInto(() -> DSItems.MEAT_DRIED.get(), 2 * 480.0F));
    /** Cooked Meat (meats.lua:343-364): hunger 25, health HEALING_SMALL 3, no sanity, PERISH_MED 10 days. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> COOKEDMEAT = meat("cookedmeat", 25.0F, 3.0F, 0.0F, 10 * 480.0F, f -> { });
    /** Jerky (meats.lua:366-380): hunger 25, health HEALING_MED 20, sanity SANITY_MED 15, PERISH_PRESERVED 20 days. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> MEAT_DRIED = meat("meat_dried", 25.0F, 20.0F, 15.0F, 20 * 480.0F, f -> { });
    /** Manure (poop.lua): a fertilizer and MED_FUEL (FuelValues); stackable default 20. */
    public static final DeferredItem<Item> POOP = ITEMS.registerItem("poop", Item::new, new Item.Properties().stacksTo(20));
    /** Beefalo Wool (beefalowool.lua): STACK_SIZE_SMALLITEM 40, MED_FUEL (FuelValues). */
    public static final DeferredItem<Item> BEEFALOWOOL = ITEMS.registerItem("beefalowool", Item::new, new Item.Properties().stacksTo(40));
    /** Beefalo Horn (horn.lua): not stackable; the PLAY instrument action (HORN_USES 10) is not ported. */
    public static final DeferredItem<Item> HORN = ITEMS.registerItem("horn", Item::new, new Item.Properties().stacksTo(1));
    /** Pig Skin (pigskin.lua): STACK_SIZE_SMALLITEM 40, burnable, HORRIBLE food for pigs only. */
    public static final DeferredItem<Item> PIGSKIN = ITEMS.registerItem("pigskin", Item::new, new Item.Properties().stacksTo(40));
    public static final DeferredItem<BlockItem> PIGHOUSE = ITEMS.registerSimpleBlockItem(DSBlocks.PIGHOUSE);

    private static DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> meat(String id, float hunger, float health, float sanity,
                                                                                float perishDsSeconds,
                                                                                java.util.function.Consumer<net.celestiald.dontstarve.item.DSFoodItem> setup) {
        return ITEMS.registerItem(id,
                p -> {
                    net.celestiald.dontstarve.item.DSFoodItem item = new net.celestiald.dontstarve.item.DSFoodItem(p,
                            new net.celestiald.dontstarve.item.DSFoodItem.Edible(hunger, health, sanity),
                            perishDsSeconds, () -> SPOILED_FOOD.get());
                    item.foodType(net.celestiald.dontstarve.item.DSFoodItem.FoodType.MEAT);
                    setup.accept(item);
                    return item;
                },
                new Item.Properties().stacksTo(20)
                        .food(new FoodProperties.Builder().nutrition(0).saturationModifier(0.0F).alwaysEdible().build()));
    }

    // DS-4 critters: loot of rabbits, birds and butterflies (meats.lua, seeds.lua, feathers.lua,
    // butterflywings.lua, butter.lua, nightmarefuel.lua). Textures are vanilla placeholders.
    /** Morsel (meats.lua:407-425): hunger CALORIES_SMALL 12.5, sanity -SANITY_SMALL 10, PERISH_FAST 6 days; cooks to Cooked Morsel, dries (DRY_FAST 1 day) to Small Jerky. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> SMALLMEAT = food("smallmeat", 12.5F, 0.0F, -10.0F, 2880.0F,
            f -> f.cookInto(() -> DSItems.COOKEDSMALLMEAT.get()).dryInto(() -> DSItems.SMALLMEAT_DRIED.get(), 480.0F));
    /** Cooked Morsel (meats.lua:427-445): hunger 12.5, health HEALING_TINY 1, PERISH_MED 10 days. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> COOKEDSMALLMEAT = food("cookedsmallmeat", 12.5F, 1.0F, 0.0F, 4800.0F, f -> { });
    /** Small Jerky (meats.lua:447-463): hunger 12.5, health HEALING_MEDSMALL 8, sanity SANITY_SMALL 10, PERISH_PRESERVED 20 days. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> SMALLMEAT_DRIED = food("smallmeat_dried", 12.5F, 8.0F, 10.0F, 9600.0F, f -> { });
    /** Seeds (seeds.lua:147-148): hunger CALORIES_TINY / 2, PERISH_SUPERSLOW 40 days; cookable to Toasted Seeds. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> SEEDS = food("seeds", 4.6875F, 0.0F, 19200.0F,
            f -> f.cookInto(() -> DSItems.SEEDS_COOKED.get()));
    /** Toasted Seeds (seeds.lua:183-193): hunger CALORIES_TINY / 2, health HEALING_TINY 1, PERISH_MED 10 days. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> SEEDS_COOKED = food("seeds_cooked", 4.6875F, 1.0F, 4800.0F);
    /** Butterfly Wings (butterflywings.lua:35-49): hunger CALORIES_TINY 9.375, health HEALING_MEDSMALL 8, PERISH_FAST 6 days. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> BUTTERFLYWINGS = food("butterflywings", 9.375F, 8.0F, 2880.0F);
    /** Butter (butter.lua:32-47): hunger CALORIES_MED 25, health HEALING_LARGE 40, PERISH_SUPERSLOW 40 days. */
    public static final DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> BUTTER = food("butter", 25.0F, 40.0F, 19200.0F);
    /** Bird feathers (feathers.lua): STACK_SIZE_SMALLITEM 40, TINY_FUEL. */
    public static final DeferredItem<Item> FEATHER_CROW = ITEMS.registerItem("feather_crow",
            Item::new, new Item.Properties().stacksTo(40));
    public static final DeferredItem<Item> FEATHER_ROBIN = ITEMS.registerItem("feather_robin",
            Item::new, new Item.Properties().stacksTo(40));
    public static final DeferredItem<Item> FEATHER_ROBIN_WINTER = ITEMS.registerItem("feather_robin_winter",
            Item::new, new Item.Properties().stacksTo(40));
    /** Nightmare Fuel (nightmarefuel.lua:78-83): STACK_SIZE_SMALLITEM 40, LARGE_FUEL of the nightmare fuel type. */
    public static final DeferredItem<Item> NIGHTMAREFUEL = ITEMS.registerItem("nightmarefuel",
            Item::new, new Item.Properties().stacksTo(40));
    public static final DeferredItem<BlockItem> RABBIT_HOLE = ITEMS.registerSimpleBlockItem(DSBlocks.RABBIT_HOLE);

    private static DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> food(String id, float hunger, float health,
                                                                                float perishDsSeconds) {
        return food(id, hunger, health, perishDsSeconds, f -> { });
    }

    private static DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> food(String id, float hunger, float health,
                                                                                float perishDsSeconds,
                                                                                java.util.function.Consumer<net.celestiald.dontstarve.item.DSFoodItem> setup) {
        return food(id, hunger, health, 0.0F, perishDsSeconds, setup);
    }

    private static DeferredItem<net.celestiald.dontstarve.item.DSFoodItem> food(String id, float hunger, float health,
                                                                                float sanity, float perishDsSeconds,
                                                                                java.util.function.Consumer<net.celestiald.dontstarve.item.DSFoodItem> setup) {
        return ITEMS.registerItem(id,
                p -> {
                    net.celestiald.dontstarve.item.DSFoodItem item = new net.celestiald.dontstarve.item.DSFoodItem(p,
                            new net.celestiald.dontstarve.item.DSFoodItem.Edible(hunger, health, sanity),
                            perishDsSeconds, () -> SPOILED_FOOD.get());
                    setup.accept(item);
                    return item;
                },
                new Item.Properties().stacksTo(40)
                        .food(new FoodProperties.Builder().nutrition(0).saturationModifier(0.0F).alwaysEdible().build()));
    }

    private DSItems() {
    }
}
