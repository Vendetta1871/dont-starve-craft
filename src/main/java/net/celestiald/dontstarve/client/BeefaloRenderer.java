package net.celestiald.dontstarve.client;

import net.celestiald.dontstarve.entity.Beefalo;
import net.minecraft.client.model.CowModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Placeholder look: the vanilla cow mesh; the skin shows the state (red in mating season, bare after shaving). */
public class BeefaloRenderer extends MobRenderer<Beefalo, CowModel<Beefalo>> {

    private static final ResourceLocation NORMAL = ResourceLocation.withDefaultNamespace("textures/entity/cow/cow.png");
    private static final ResourceLocation MOOD = ResourceLocation.withDefaultNamespace("textures/entity/cow/red_mooshroom.png");
    private static final ResourceLocation SHAVED = ResourceLocation.withDefaultNamespace("textures/entity/cow/brown_mooshroom.png");

    public BeefaloRenderer(EntityRendererProvider.Context context) {
        super(context, new CowModel<>(context.bakeLayer(ModelLayers.COW)), 0.9F);
    }

    @Override
    public ResourceLocation getTextureLocation(Beefalo beefalo) {
        return beefalo.isInMood() ? MOOD : beefalo.wool() == 0 && !beefalo.isBaby() ? SHAVED : NORMAL;
    }
}
