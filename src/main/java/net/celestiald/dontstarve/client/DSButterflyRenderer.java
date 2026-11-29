package net.celestiald.dontstarve.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.celestiald.dontstarve.entity.DSButterfly;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Placeholder look: the vanilla bee mesh and skin at half size. */
public class DSButterflyRenderer extends MobRenderer<DSButterfly, PlaceholderModel<DSButterfly>> {

    private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/bee/bee.png");

    public DSButterflyRenderer(EntityRendererProvider.Context context) {
        super(context, new PlaceholderModel<>(context.bakeLayer(ModelLayers.BEE)), 0.1F);
    }

    @Override
    protected void scale(DSButterfly butterfly, PoseStack poseStack, float partialTick) {
        poseStack.scale(0.5F, 0.5F, 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(DSButterfly butterfly) {
        return TEXTURE;
    }
}
