package net.celestiald.dontstarve.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.SpiderModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.monster.Monster;

/**
 * Placeholder look of the spider, the spider warrior and the spider queen: the vanilla spider mesh and
 * skin (scaled for the bigger ones) until DS art exists.
 */
public class DSSpiderRenderer<T extends Monster> extends MobRenderer<T, SpiderModel<T>> {

    private static final ResourceLocation SPIDER =
            ResourceLocation.withDefaultNamespace("textures/entity/spider/spider.png");
    private static final ResourceLocation CAVE_SPIDER =
            ResourceLocation.withDefaultNamespace("textures/entity/spider/cave_spider.png");

    private final ResourceLocation texture;
    private final float scale;

    private DSSpiderRenderer(EntityRendererProvider.Context context, ResourceLocation texture, float scale) {
        super(context, new SpiderModel<>(context.bakeLayer(ModelLayers.SPIDER)), 0.8F * scale);
        this.texture = texture;
        this.scale = scale;
    }

    public static <T extends Monster> DSSpiderRenderer<T> spider(EntityRendererProvider.Context context) {
        return new DSSpiderRenderer<>(context, SPIDER, 1.0F);
    }

    /** Spider warriors are bigger and darker. */
    public static <T extends Monster> DSSpiderRenderer<T> warrior(EntityRendererProvider.Context context) {
        return new DSSpiderRenderer<>(context, CAVE_SPIDER, 1.3F);
    }

    /** The queen is the spider model blown up. */
    public static <T extends Monster> DSSpiderRenderer<T> queen(EntityRendererProvider.Context context) {
        return new DSSpiderRenderer<>(context, SPIDER, 2.5F);
    }

    @Override
    protected void scale(T spider, PoseStack poseStack, float partialTick) {
        poseStack.scale(scale, scale, scale);
    }

    @Override
    protected float getFlipDegrees(T spider) {
        return 180.0F;
    }

    @Override
    public ResourceLocation getTextureLocation(T spider) {
        return texture;
    }
}
