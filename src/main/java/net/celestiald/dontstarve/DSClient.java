package net.celestiald.dontstarve;

import net.celestiald.dontstarve.client.HoundModel;
import net.celestiald.dontstarve.client.DSSpiderRenderer;
import net.celestiald.dontstarve.client.HoundRenderer;
import net.celestiald.dontstarve.client.ScreenshotTaker;
import net.celestiald.dontstarve.init.DSEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@Mod(value = DontStarveCraft.MODID, dist = Dist.CLIENT)
public final class DSClient {

    public DSClient(IEventBus modBus) {
        modBus.addListener(this::onRegisterRenderers);
        modBus.addListener(this::onRegisterLayers);
        NeoForge.EVENT_BUS.addListener(ScreenshotTaker::onRenderFrame);
        NeoForge.EVENT_BUS.addListener(net.celestiald.dontstarve.client.ClientClock::onClientTick);
        NeoForge.EVENT_BUS.addListener(net.celestiald.dontstarve.client.StatsHud::onRenderLayer);
        modBus.addListener(DSClient::onRegisterDimensionEffects);
        modBus.addListener(DSClient::onRegisterGuiLayers);
        modBus.addListener(DSClient::onRegisterMenuScreens);
        modBus.addListener(DSClient::onRegisterBlockColors);
        modBus.addListener(net.celestiald.dontstarve.client.FreshnessDisplay::onRegisterDecorations);
        NeoForge.EVENT_BUS.addListener(net.celestiald.dontstarve.client.FreshnessDisplay::onTooltip);
        NeoForge.EVENT_BUS.addListener(net.celestiald.dontstarve.client.CraftingScreen::onScreenOpening);
        NeoForge.EVENT_BUS.addListener(net.celestiald.dontstarve.client.CraftingScreen::onToast);
        NeoForge.EVENT_BUS.addListener(net.celestiald.dontstarve.client.Placement::onClientTick);
        NeoForge.EVENT_BUS.addListener(net.celestiald.dontstarve.client.Placement::onInteraction);
        NeoForge.EVENT_BUS.addListener(net.celestiald.dontstarve.client.Placement::onRenderLevel);
    }

    private void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(DSEntities.HOUND.get(), HoundRenderer::new);
        event.registerEntityRenderer(DSEntities.SPIDER.get(), DSSpiderRenderer::spider);
        event.registerEntityRenderer(DSEntities.SPIDER_WARRIOR.get(), DSSpiderRenderer::warrior);
        event.registerEntityRenderer(DSEntities.SPIDER_QUEEN.get(), DSSpiderRenderer::queen);
        event.registerEntityRenderer(DSEntities.BEE.get(), net.celestiald.dontstarve.client.DSBeeRenderer::new);
        event.registerEntityRenderer(DSEntities.KILLERBEE.get(), net.celestiald.dontstarve.client.DSBeeRenderer::new);
        event.registerEntityRenderer(DSEntities.BEEFALO.get(), net.celestiald.dontstarve.client.BeefaloRenderer::new);
        event.registerEntityRenderer(DSEntities.BABYBEEFALO.get(), net.celestiald.dontstarve.client.BeefaloRenderer::new);
        event.registerEntityRenderer(DSEntities.PIGMAN.get(), net.celestiald.dontstarve.client.PigRenderer::new);
        event.registerEntityRenderer(DSEntities.PIGKING.get(), net.celestiald.dontstarve.client.PigKingRenderer::new);
        event.registerEntityRenderer(DSEntities.RABBIT.get(), net.celestiald.dontstarve.client.DSRabbitRenderer::new);
        event.registerEntityRenderer(DSEntities.CROW.get(), net.celestiald.dontstarve.client.DSBirdRenderer::new);
        event.registerEntityRenderer(DSEntities.ROBIN.get(), net.celestiald.dontstarve.client.DSBirdRenderer::new);
        event.registerEntityRenderer(DSEntities.ROBIN_WINTER.get(), net.celestiald.dontstarve.client.DSBirdRenderer::new);
        event.registerEntityRenderer(DSEntities.BUTTERFLY.get(), net.celestiald.dontstarve.client.DSButterflyRenderer::new);
    }

    private static void onRegisterDimensionEffects(
            net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent event) {
        event.register(DontStarveCraft.rl("islands"), new net.celestiald.dontstarve.client.IslandsEffects());
    }

    /** Placeholder spruce_leaves art is grayscale: tint the evergreen crowns (spruce green; the lumpy build a bit yellower). */
    private static void onRegisterBlockColors(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, tint) -> 0x619961, net.celestiald.dontstarve.init.DSBlocks.EVERGREEN_CROWN.get());
        event.register((state, level, pos, tint) -> 0x7a9a4e, net.celestiald.dontstarve.init.DSBlocks.EVERGREEN_SPARSE_CROWN.get());
    }

    private static void onRegisterMenuScreens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        event.register(net.celestiald.dontstarve.cook.CookInit.COOKPOT_MENU.get(), net.celestiald.dontstarve.client.CookpotScreen::new);
    }

    private static void onRegisterGuiLayers(net.neoforged.neoforge.client.event.RegisterGuiLayersEvent event) {
        event.registerAboveAll(DontStarveCraft.rl("clock"), net.celestiald.dontstarve.client.ClockHud::render);
        event.registerAboveAll(DontStarveCraft.rl("stats"), net.celestiald.dontstarve.client.StatsHud::render);
        event.registerAboveAll(DontStarveCraft.rl("placement"), net.celestiald.dontstarve.client.Placement::renderHud);
        event.registerAbove(net.neoforged.neoforge.client.gui.VanillaGuiLayers.CAMERA_OVERLAYS, DontStarveCraft.rl("frost"),
                net.celestiald.dontstarve.client.StatsHud::renderFrost);
    }

    private void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(HoundModel.LAYER, HoundModel::createLayer);
    }
}
