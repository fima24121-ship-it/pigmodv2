package dev.robotpig.mixin;

import dev.robotpig.RobotPigEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** In the air, Shift means "descend", not "dismount". */
@Mixin(PlayerEntity.class)
public abstract class PlayerDismountMixin {
    @Inject(method = "shouldDismount", at = @At("HEAD"), cancellable = true)
    private void robotPig$keepSeat(CallbackInfoReturnable<Boolean> cir) {
        PlayerEntity player = (PlayerEntity) (Object) this;
        if (player.getVehicle() instanceof RobotPigEntity pig && (pig.isHighAboveGround() || pig.isMovingFast())) {
            cir.setReturnValue(false);
        }
    }
}
