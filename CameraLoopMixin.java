package dev.robotpig.mixin;

import dev.robotpig.RobotPigEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Rotates the first-person view through the loop. */
@Mixin(GameRenderer.class)
public abstract class CameraLoopMixin {
    @Inject(method = "renderWorld", require = 0, at = @At(value = "INVOKE", shift = At.Shift.AFTER,
        target = "Lnet/minecraft/client/render/Camera;update(Lnet/minecraft/world/BlockView;Lnet/minecraft/entity/Entity;ZZF)V"))
    private void robotPig$loop(float tickDelta, long limitTime, MatrixStack matrices, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || !client.options.getPerspective().isFirstPerson()) return;
        if (client.player.getVehicle() instanceof RobotPigEntity pig) {
            float boost = MathHelper.lerp(tickDelta, pig.prevBoost, pig.boost);
            float time = pig.age + tickDelta;
            float shake = boost * (pig.hasTurbo() ? 1.6f : 0.8f);
            matrices.multiply(Vec3f.POSITIVE_Z.getDegreesQuaternion(MathHelper.sin(time * 2.7f) * shake));
            matrices.multiply(Vec3f.POSITIVE_X.getDegreesQuaternion(
                MathHelper.lerp(tickDelta, pig.prevCamPitch, pig.camPitch) + MathHelper.sin(time * 3.9f) * shake * 0.6f));
        }
    }
}
