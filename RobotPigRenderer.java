package dev.robotpig.client;

import dev.robotpig.RobotPigEntity;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.MobEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3f;

public class RobotPigRenderer extends MobEntityRenderer<RobotPigEntity, RobotPigModel> {
    private static final Identifier[] TEXTURES = {id("robot_pig"), id("cyber_pig"), id("pink_pig"), id("gold_pig")};
    private static final Identifier NEON = id("cyber_glow");

    private static Identifier id(String name) {
        return new Identifier("robot_angel_pig", "textures/entity/" + name + ".png");
    }

    public RobotPigRenderer(EntityRendererFactory.Context context) {
        super(context, new RobotPigModel(context.getPart(RobotPigModel.LAYER)), 0.7f);
        addFeature(new FeatureRenderer<RobotPigEntity, RobotPigModel>(this) {
            @Override
            public void render(MatrixStack matrices, VertexConsumerProvider consumers, int light, RobotPigEntity pig,
                               float limbAngle, float limbDistance, float tickDelta, float age, float headYaw, float headPitch) {
                if (pig.getVariant() != 1) return;
                getContextModel().render(matrices, consumers.getBuffer(RenderLayer.getEyes(NEON)), 0xF000F0,
                    OverlayTexture.DEFAULT_UV, 1f, 1f, 1f, 1f);
            }
        });
    }

    @Override
    public Identifier getTexture(RobotPigEntity pig) {
        return TEXTURES[pig.getVariant()];
    }

    @Override
    protected void scale(RobotPigEntity pig, MatrixStack matrices, float tickDelta) {
        float boost = MathHelper.lerp(tickDelta, pig.prevBoost, pig.boost);
        matrices.scale(1 - 0.08f * boost, 1 - 0.08f * boost, 1 + 0.35f * boost); // speed stretch
    }

    @Override
    protected void setupTransforms(RobotPigEntity pig, MatrixStack matrices, float age, float bodyYaw, float tickDelta) {
        super.setupTransforms(pig, matrices, age, bodyYaw, tickDelta);
        tilt(pig, matrices, tickDelta, 0.6);
    }

    /** Rotates around a point pivotY above the entity's feet. */
    public static void tilt(RobotPigEntity pig, MatrixStack matrices, float tickDelta, double pivotY) {
        matrices.translate(0, pivotY, 0);
        matrices.multiply(Vec3f.POSITIVE_X.getDegreesQuaternion(MathHelper.lerpAngleDegrees(tickDelta, pig.prevPose, pig.pose)));
        matrices.multiply(Vec3f.POSITIVE_Z.getDegreesQuaternion(MathHelper.lerpAngleDegrees(tickDelta, pig.prevRoll, pig.roll)));
        matrices.translate(0, -pivotY, 0);
    }
}
