package net.celestiald.dontstarve.client;

import net.celestiald.dontstarve.entity.DSRabbit;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;

/** Placeholder look: the vanilla rabbit mesh; brown, white in winter, black for the beardling. */
public class DSRabbitRenderer extends MobRenderer<DSRabbit, PlaceholderModel<DSRabbit>> {

    private static final ResourceLocation BROWN = ResourceLocation.withDefaultNamespace("textures/entity/rabbit/brown.png");
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/entity/rabbit/white.png");
    private static final ResourceLocation BLACK = ResourceLocation.withDefaultNamespace("textures/entity/rabbit/black.png");

    public DSRabbitRenderer(EntityRendererProvider.Context context) {
        super(context, new PlaceholderModel<>(context.bakeLayer(ModelLayers.RABBIT)), 0.3F);
    }

    @Override
    public ResourceLocation getTextureLocation(DSRabbit rabbit) {
        return switch (rabbit.look()) {
            case DSRabbit.LOOK_WINTER -> WHITE;
            case DSRabbit.LOOK_BEARDLING -> BLACK;
            default -> BROWN;
        };
    }
}
