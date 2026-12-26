package dev.robotpig.client;

import dev.robotpig.RobotPigEntity;
import net.minecraft.client.model.*;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.render.entity.model.PigEntityModel;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

/** The vanilla pig geometry plus suit, pilot helmet, boots and mechanical wings. */
public class RobotPigModel extends PigEntityModel<RobotPigEntity> {
    public static final EntityModelLayer LAYER = new EntityModelLayer(new Identifier("robot_angel_pig", "robot_pig"), "main");
    private static final String[] LEGS = {"right_hind_leg", "left_hind_leg", "right_front_leg", "left_front_leg"};
    private final ModelPart[] legs = new ModelPart[4];
    private final ModelPart rightWing, leftWing, rightTip, leftTip, turbo;

    public RobotPigModel(ModelPart root) {
        super(root);
        for (int i = 0; i < 4; i++) legs[i] = root.getChild(LEGS[i]);
        ModelPart body = root.getChild("body");
        rightWing = body.getChild("right_mount").getChild("wing");
        leftWing = body.getChild("left_mount").getChild("wing");
        rightTip = rightWing.getChild("tip");
        leftTip = leftWing.getChild("tip");
        turbo = root.getChild("head").getChild("turbo");
    }

    public static TexturedModelData getTexturedModelData() {
        ModelData data = new ModelData();
        ModelPartData root = data.getRoot();

        ModelPartData head = root.addChild("head", ModelPartBuilder.create()
            .uv(0, 0).cuboid(-4, -4, -8, 8, 8, 8)
            .uv(16, 16).cuboid(-2, 0, -9, 4, 3, 1), ModelTransform.pivot(0, 12, -6));
        head.addChild("helmet", ModelPartBuilder.create()
            .uv(0, 32).cuboid(-4.5f, -5.5f, -8.5f, 9, 3, 9)
            .uv(90, 48).cuboid(-4.5f, -2.5f, -2.5f, 9, 5, 3)
            .uv(36, 32).cuboid(-5, -2.5f, -6, 1, 4, 4)
            .uv(36, 32).cuboid(4, -2.5f, -6, 1, 4, 4)
            .uv(48, 32).cuboid(-4, -3.5f, -9, 8, 4, 1), ModelTransform.NONE);

        head.addChild("turbo", ModelPartBuilder.create()
            .uv(108, 0).cuboid(-1, -8, -7, 2, 3, 8)
            .uv(100, 12).cuboid(-6, -7, -4, 1, 5, 3)
            .uv(100, 12).cuboid(5, -7, -4, 1, 5, 3), ModelTransform.NONE);

        ModelPartData body = root.addChild("body", ModelPartBuilder.create()
            .uv(28, 8).cuboid(-5, -10, -7, 10, 16, 8),
            ModelTransform.of(0, 11, 2, (float) Math.PI / 2, 0, 0));
        body.addChild("suit", ModelPartBuilder.create()
            .uv(64, 0).cuboid(-5, -10, -7, 10, 16, 8, new Dilation(0.35f)), ModelTransform.NONE);
        body.addChild("pack", ModelPartBuilder.create()
            .uv(86, 32).cuboid(-3, -7, 1, 6, 6, 3), ModelTransform.NONE);

        body.addChild("rockets", ModelPartBuilder.create()
            .uv(100, 0).cuboid(-7.4f, -2, -4, 2, 8, 2)
            .uv(100, 0).cuboid(5.4f, -2, -4, 2, 8, 2), ModelTransform.NONE);

        addWing(body, "right_mount", -1);
        addWing(body, "left_mount", 1);

        float[][] pivots = {{-3, 7}, {3, 7}, {-3, -5}, {3, -5}};
        for (int i = 0; i < 4; i++) {
            ModelPartData leg = root.addChild(LEGS[i], ModelPartBuilder.create()
                .uv(0, 16).cuboid(-2, 0, -2, 4, 6, 4), ModelTransform.pivot(pivots[i][0], 18, pivots[i][1]));
            leg.addChild("boot", ModelPartBuilder.create()
                .uv(68, 32).cuboid(-2, 3, -2, 4, 3, 4, new Dilation(0.3f)), ModelTransform.NONE);
        }
        return TexturedModelData.of(data, 128, 64);
    }

    private static void addWing(ModelPartData body, String name, int side) {
        // The mount cancels the body's 90 degree turn, so wings use normal model axes.
        ModelPartData mount = body.addChild(name, ModelPartBuilder.create(),
            ModelTransform.of(3 * side, -4, 3, (float) -Math.PI / 2, 0, 0));
        ModelPartData wing = mount.addChild("wing", ModelPartBuilder.create()
            .uv(0, 48).cuboid(side < 0 ? -10 : 0, -1, -1, 10, 2, 2)
            .uv(24, 48).cuboid(side < 0 ? -10 : 0, -0.5f, 1, 10, 1, 4)
            .uv(74, 48).cuboid(side < 0 ? -7 : 5, 0.5f, 0, 2, 2, 5), ModelTransform.NONE);
        wing.addChild("tip", ModelPartBuilder.create()
            .uv(52, 48).cuboid(side < 0 ? -8 : 0, -0.5f, 0, 8, 1, 3),
            ModelTransform.pivot(10 * side, 0, 0));
    }

    @Override
    public void setAngles(RobotPigEntity pig, float limbAngle, float limbDistance, float age, float headYaw, float headPitch) {
        super.setAngles(pig, limbAngle, limbDistance, age, headYaw, headPitch);
        float delta = age - pig.age;
        float open = MathHelper.lerp(delta, pig.prevWings, pig.wings);
        float thrust = MathHelper.lerp(delta, pig.prevThrust, pig.thrust);

        // In the air the legs hang loosely; with thrust they stretch backwards.
        for (int i = 0; i < 4; i++) {
            float hover = 0.15f + MathHelper.sin(age * 0.12f + i) * 0.08f;
            float flight = MathHelper.lerp(thrust, hover, 1.45f);
            legs[i].pitch = MathHelper.lerp(open, legs[i].pitch, flight);
        }

        // Rockets on: front legs stretch forward, hind legs back.
        float boost = MathHelper.lerp(delta, pig.prevBoost, pig.boost);
        for (int i = 2; i < 4; i++) legs[i].pitch = MathHelper.lerp(boost, legs[i].pitch, -1.45f);
        for (int i = 0; i < 2; i++) legs[i].pitch = MathHelper.lerp(boost, legs[i].pitch, 1.45f);
        turbo.visible = pig.hasTurbo();

        float flap = MathHelper.sin(age * 0.35f) * (0.35f - 0.25f * thrust);
        float lift = open * (0.2f + flap);      // up/down
        float sweep = MathHelper.lerp(open, 1.4f, 0.1f + 0.45f * thrust); // folded back on the ground
        rightWing.roll = lift;
        leftWing.roll = -lift;
        rightWing.yaw = sweep;
        leftWing.yaw = -sweep;
        rightTip.roll = lift * 0.6f;
        leftTip.roll = -lift * 0.6f;
    }
}
