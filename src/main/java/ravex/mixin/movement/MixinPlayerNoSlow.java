package ravex.mixin.movement;

import net.minecraft.world.entity.player.Player;
import ravex.mcwrapper.MinecraftWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ravex.modules.movement.NoPush;
import ravex.modules.movement.NoSlow;
import ravex.modules.Modules;

@Mixin(Player.class)
public abstract class MixinPlayerNoSlow {

    @Inject(method = "isPushedByFluid()Z", at = @At("HEAD"), cancellable = true)
    private void onIsPushedByFluid(CallbackInfoReturnable<Boolean> cir) {
        Player self = (Player)(Object)this;
        if (self instanceof net.minecraft.client.player.LocalPlayer
                && Modules.enabled(NoPush.class)
                && Modules.get(NoPush.class).liquid) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "aiStep", at = @At("HEAD"))
    private void onPlayerAiStep(CallbackInfo ci) {
        NoSlow ns = Modules.get(NoSlow.class);
        if (!ns.items) return;

        // grimV3 input scaling
        if (ns.isV3Active()) {
            Player player = (Player)(Object)this;
            if (!player.isUsingItem()) return;
            float forward = ns.getV3Forward();
            float strafe = ns.getV3Strafe();

            if (ns.isInGrace()) {
                player.xxa *= (strafe / 0.2f);
                player.zza *= (forward / 0.2f);
            } else {
                player.xxa *= strafe;
                player.zza *= forward;
            }
            return;
        }

        /*
        // reallyWorld: reduced slowdown with offhand packet desync
        if (ns.isReallyWorldActive()) {
            Player player = (Player)(Object)this;
            if (!ns.isRWGrace() && !ns.isRWResetPhase() && player.isUsingItem()) {
                float forward = ns.getRWForward();
                float strafe = ns.getRWStrafe();
                player.xxa *= strafe;
                player.zza *= forward;
            }
            return;
        }
        */
        // matrix: boost input to offset item use
        if (ns.isMatrixActive() && MinecraftWrapper.getInstance().player != null) {
            Player player = (Player)(Object)this;
            if (!player.isUsingItem()) return;
            float mul = ns.getMatrixInputScale();
            if (mul != 1.0f) {
                player.xxa *= mul;
                player.zza *= mul;
            }
        }
    }
}
