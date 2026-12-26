package dev.robotpig.mixin;

import dev.robotpig.RobotPigEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Stretches the view while boosting. */
@Mixin(GameRenderer.class)
public abstract class BoostFovMixin {
    @Inject(method = "getFov", require = 0, at = @At("RETURN"), cancellable = true)
    private void robotPig$fov(Camera camera, float tickDelta, boolean changingFov, CallbackInfoReturnable<Double> cir) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (changingFov && client.player != null && client.player.getVehicle() instanceof RobotPigEntity pig) {
            double extra = pig.boost * (pig.hasTurbo() ? 45 : 25);
            cir.setReturnValue(Math.min(160, cir.getReturnValueD() + extra));
        }
    }
}
