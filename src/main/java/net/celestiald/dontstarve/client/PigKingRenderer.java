package net.celestiald.dontstarve.client;

import net.celestiald.dontstarve.entity.PigKing;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Placeholder look: a large vanilla villager (the entity scale attribute enlarges it). */
public class PigKingRenderer extends MobRenderer<PigKing, VillagerModel<PigKing>> {

    private static final ResourceLocation TEXTURE = ResourceLocation.withDefaultNamespace("textures/entity/villager/villager.png");

    public PigKingRenderer(EntityRendererProvider.Context context) {
        super(context, new VillagerModel<>(context.bakeLayer(ModelLayers.VILLAGER)), 1.0F);
    }

    @Override
    public ResourceLocation getTextureLocation(PigKing king) {
        return TEXTURE;
    }
}
