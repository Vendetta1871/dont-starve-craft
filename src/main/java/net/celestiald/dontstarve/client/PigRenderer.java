package net.celestiald.dontstarve.client;

import net.celestiald.dontstarve.entity.Pig;
import net.minecraft.client.model.VillagerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Placeholder look: the vanilla villager mesh; the zombie villager skin stands for the werepig. */
public class PigRenderer extends MobRenderer<Pig, VillagerModel<Pig>> {

    private static final ResourceLocation NORMAL = ResourceLocation.withDefaultNamespace("textures/entity/villager/villager.png");
    private static final ResourceLocation WERE = ResourceLocation.withDefaultNamespace("textures/entity/zombie_villager/zombie_villager.png");

    public PigRenderer(EntityRendererProvider.Context context) {
        super(context, new VillagerModel<>(context.bakeLayer(ModelLayers.VILLAGER)), 0.5F);
    }

    @Override
    public ResourceLocation getTextureLocation(Pig pig) {
        return pig.isWere() ? WERE : NORMAL;
    }
}
