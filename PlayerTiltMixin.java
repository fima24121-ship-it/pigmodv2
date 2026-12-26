package dev.robotpig.mixin;

import dev.robotpig.RobotPigEntity;
import dev.robotpig.client.RobotPigRenderer;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The rider tilts and flips together with the pig (third person). */
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerTiltMixin {
    @Inject(method = "setupTransforms(Lnet/minecraft/client/network/AbstractClientPlayerEntity;Lnet/minecraft/client/util/math/MatrixStack;FFF)V", at = @At("TAIL"))
    private void robotPig$tilt(AbstractClientPlayerEntity player, MatrixStack matrices, float age, float bodyYaw,
                               float tickDelta, CallbackInfo ci) {
        if (player.getVehicle() instanceof RobotPigEntity pig) {
            RobotPigRenderer.tilt(pig, matrices, tickDelta, 0.28);
        }
    }
}
