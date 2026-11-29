package net.celestiald.dontstarve.client;

import net.celestiald.dontstarve.DontStarveCraft;
import net.celestiald.dontstarve.entity.DSBird;
import net.celestiald.dontstarve.init.DSEntities;
import net.minecraft.client.model.ChickenModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Placeholder look: the vanilla chicken mesh, a tinted skin per species; wings flap in the air. */
public class DSBirdRenderer extends MobRenderer<DSBird, ChickenModel<DSBird>> {

    private static final ResourceLocation CROW = DontStarveCraft.rl("textures/entity/crow.png");
    private static final ResourceLocation ROBIN = DontStarveCraft.rl("textures/entity/robin.png");
    private static final ResourceLocation ROBIN_WINTER = DontStarveCraft.rl("textures/entity/robin_winter.png");

    public DSBirdRenderer(EntityRendererProvider.Context context) {
        super(context, new ChickenModel<>(context.bakeLayer(ModelLayers.CHICKEN)), 0.2F);
    }

    @Override
    public ResourceLocation getTextureLocation(DSBird bird) {
        if (bird.getType() == DSEntities.ROBIN.get()) {
            return ROBIN;
        }
        return bird.getType() == DSEntities.ROBIN_WINTER.get() ? ROBIN_WINTER : CROW;
    }

    /** The chicken model spreads its wings by the "bob" value. */
    @Override
    protected float getBob(DSBird bird, float partialTick) {
        return bird.isAirborne() ? 1.0F + Mth.sin((bird.tickCount + partialTick) * 1.4F) : 0.0F;
    }
}
