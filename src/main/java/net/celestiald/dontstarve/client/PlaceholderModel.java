package net.celestiald.dontstarve.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.Entity;

/**
 * Placeholder art: renders the baked root of a vanilla model layer (rabbit, bee) in its rest
 * pose, for mobs that are not of the vanilla entity class the model expects.
 */
public class PlaceholderModel<T extends Entity> extends EntityModel<T> {

    private final ModelPart root;

    public PlaceholderModel(ModelPart root) {
        this.root = root;
    }

    @Override
    public void setupAnim(T entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
    }

    @Override
    public void renderToBuffer(PoseStack poseStack, VertexConsumer buffer, int packedLight, int packedOverlay, int color) {
        root.render(poseStack, buffer, packedLight, packedOverlay, color);
    }
}
