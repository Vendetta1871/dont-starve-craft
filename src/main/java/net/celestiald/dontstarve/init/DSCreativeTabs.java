package net.celestiald.dontstarve.init;

import net.celestiald.dontstarve.DontStarveCraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class DSCreativeTabs {

    public static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, DontStarveCraft.MODID);

    public static final net.neoforged.neoforge.registries.DeferredHolder<CreativeModeTab, CreativeModeTab> TAB =
            TABS.register("main", () -> CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.dontstarve"))
                    .icon(() -> new ItemStack(DSBlocks.MARBLE.get()))
                    .displayItems((params, output) -> {
                        output.accept(DSBlocks.MARBLE.get());
                        output.accept(DSBlocks.POLISHED_MARBLE.get());
                        output.accept(DSBlocks.MARBLE_BRICKS.get());
                        output.accept(DSItems.WAXWELLJOURNAL.get());
                        output.accept(DSBlocks.GRAVE.get());
                        output.accept(DSBlocks.RESURRECTION_STATUE.get());
                        output.accept(DSItems.CUTGRASS.get());
                        output.accept(DSItems.TWIGS.get());
                        output.accept(DSItems.BOARDS.get());
                        output.accept(DSItems.SPIDERGLAND.get());
                        output.accept(DSItems.SILK.get());
                        output.accept(DSItems.BEARDHAIR.get());
                        output.accept(DSItems.NIGHTMAREFUEL.get());
                        output.accept(DSItems.SMALLMEAT.get());
                        output.accept(DSItems.COOKEDSMALLMEAT.get());
                        output.accept(DSItems.SMALLMEAT_DRIED.get());
                        output.accept(DSItems.SEEDS.get());
                        output.accept(DSItems.SEEDS_COOKED.get());
                        output.accept(DSItems.FEATHER_CROW.get());
                        output.accept(DSItems.FEATHER_ROBIN.get());
                        output.accept(DSItems.FEATHER_ROBIN_WINTER.get());
                        output.accept(DSItems.BUTTERFLYWINGS.get());
                        output.accept(DSItems.BUTTER.get());
                        output.accept(DSBlocks.RABBIT_HOLE.get());
                        output.accept(DSItems.HOUNDSTOOTH.get());
                        output.accept(DSItems.MONSTERMEAT.get());
                        output.accept(DSItems.SPOILED_FOOD.get());
                        output.accept(DSItems.REVIVER.get());
                        output.accept(DSItems.MOONROCKNUGGET.get());
                        output.accept(DSItems.MOONROCKIDOL.get());
                        output.accept(DSBlocks.SKY_PORTAL.get());
                        output.accept(DSItems.DUG_GRASS.get());
                        output.accept(DSItems.DUG_SAPLING.get());
                        output.accept(DSBlocks.ROCK1.get());
                        output.accept(DSBlocks.ROCK2.get());
                        output.accept(DSBlocks.ROCK_MOON.get());
                        output.accept(DSItems.ASH.get());
                        output.accept(DSItems.PINECONE.get());
                        output.accept(DSItems.CHARCOAL.get());
                        for (var tool : java.util.List.of(DSItems.AXE, DSItems.GOLDENAXE, DSItems.PICKAXE,
                                DSItems.GOLDENPICKAXE, DSItems.SHOVEL, DSItems.GOLDENSHOVEL, DSItems.HAMMER,
                                DSItems.PITCHFORK, DSItems.GOLDENPITCHFORK, DSItems.RAZOR)) {
                            output.accept(tool.get());
                        }
                        output.accept(DSItems.ROCKS.get());
                        output.accept(DSItems.NITRE.get());
                        output.accept(DSBlocks.SPIDER_DEN.get());
                        output.accept(DSItems.SPIDEREGGSACK.get());
                        output.accept(DSBlocks.BEEHIVE.get());
                        output.accept(DSBlocks.WASPHIVE.get());
                        output.accept(DSBlocks.BEEBOX.get());
                        output.accept(DSItems.HONEY.get());
                        output.accept(DSItems.HONEYCOMB.get());
                        output.accept(DSItems.STINGER.get());
                        output.accept(DSItems.BEE.get());
                        output.accept(DSItems.CUTSTONE.get());
                        output.accept(DSItems.ROPE.get());
                        output.accept(DSItems.TRANSISTOR.get());
                        output.accept(DSBlocks.RESEARCHLAB.get());
                        output.accept(DSBlocks.RESEARCHLAB2.get());
                        output.accept(DSBlocks.RESEARCHLAB4.get());
                        output.accept(DSBlocks.RESEARCHLAB3.get());
                        output.accept(DSItems.BERRYBUSH.get());
                        output.accept(DSItems.BERRYBUSH2.get());
                        output.accept(DSItems.DUG_BERRYBUSH.get());
                        output.accept(DSItems.DUG_BERRYBUSH2.get());
                        output.accept(DSItems.BERRIES.get());
                        output.accept(DSItems.CARROT_PLANTED.get());
                        output.accept(DSItems.CARROT.get());
                        output.accept(DSItems.FLOWER.get());
                        output.accept(DSItems.PETALS.get());
                        output.accept(DSItems.REEDS.get());
                        output.accept(DSItems.CUTREEDS.get());
                        output.accept(DSBlocks.CAMPFIRE.get());
                        output.accept(DSBlocks.FIREPIT.get());
                        output.accept(DSItems.BERRIES_COOKED.get());
                        output.accept(DSItems.CARROT_COOKED.get());
                        output.accept(DSItems.COOKEDMONSTERMEAT.get());
                        output.accept(DSItems.MONSTERMEAT_DRIED.get());
                        output.accept(DSItems.MEAT.get());
                        output.accept(DSItems.COOKEDMEAT.get());
                        output.accept(DSItems.MEAT_DRIED.get());
                        output.accept(DSItems.POOP.get());
                        output.accept(DSItems.BEEFALOWOOL.get());
                        output.accept(DSItems.HORN.get());
                        output.accept(DSItems.PIGSKIN.get());
                        output.accept(DSBlocks.PIGHOUSE.get());
                        output.accept(DSBlocks.MEATRACK.get());
                        output.accept(DSBlocks.ICEBOX.get());
                        output.accept(net.celestiald.dontstarve.cook.CookInit.COOKPOT_ITEM.get());
                        net.celestiald.dontstarve.cook.CookInit.FOODS.values().forEach(food -> output.accept(food.get()));
                    })
                    .build());

    private DSCreativeTabs() {
    }
}
