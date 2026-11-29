package net.celestiald.dontstarve.client;

import net.celestiald.dontstarve.entity.DSBee;
import net.minecraft.client.model.AgeableListModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Placeholder look of bees: the vanilla bee mesh (its own copy: vanilla's model only takes vanilla bees) and skins. */
public class DSBeeRenderer extends MobRenderer<DSBee, DSBeeRenderer.Model> {

    private static final ResourceLocation BEE =
            ResourceLocation.withDefaultNamespace("textures/entity/bee/bee.png");
    private static final ResourceLocation ANGRY =
            ResourceLocation.withDefaultNamespace("textures/entity/bee/bee_angry.png");

    public DSBeeRenderer(EntityRendererProvider.Context context) {
        super(context, new Model(context.bakeLayer(ModelLayers.BEE)), 0.4F);
    }

    @Override
    public ResourceLocation getTextureLocation(DSBee bee) {
        return bee.isKiller() ? ANGRY : BEE;
    }

    /** The vanilla BeeModel's parts and wing flapping for a DSBee. */
    public static class Model extends AgeableListModel<DSBee> {

        private final ModelPart bone;
        private final ModelPart rightWing;
        private final ModelPart leftWing;

        public Model(ModelPart root) {
            super(false, 24.0F, 0.0F);
            this.bone = root.getChild("bone");
            this.rightWing = bone.getChild("right_wing");
            this.leftWing = bone.getChild("left_wing");
        }

        @Override
        protected Iterable<ModelPart> headParts() {
            return java.util.List.of();
        }

        @Override
        protected Iterable<ModelPart> bodyParts() {
            return java.util.List.of(bone);
        }

        @Override
        public void setupAnim(DSBee bee, float limbSwing, float limbSwingAmount, float ageInTicks,
                              float netHeadYaw, float headPitch) {
            float flap = ageInTicks * 2.1F;
            rightWing.xRot = 0.0F;
            rightWing.yRot = -0.2618F;
            rightWing.zRot = Mth.cos(flap) * (float) Math.PI * 0.15F;
            leftWing.xRot = rightWing.xRot;
            leftWing.yRot = -rightWing.yRot;
            leftWing.zRot = -rightWing.zRot;
            bone.xRot = 0.0F;
            bone.y = 19.0F + Mth.cos(ageInTicks * 0.18F) * 0.9F;
        }
    }
}
