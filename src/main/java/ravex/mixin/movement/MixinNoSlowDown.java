package ravex.mixin.movement;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import ravex.utility.player.PlayerUtility;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ravex.modules.movement.NoSlow;
import ravex.modules.Modules;

@Mixin(LocalPlayer.class)
public abstract class MixinNoSlowDown {

    private int grimStrictTicks = 0;
    @Inject(method = "isSlowDueToUsingItem", at = @At("HEAD"), cancellable = true)
    private void onIsSlowDueToUsingItem(CallbackInfoReturnable<Boolean> cir) {
        NoSlow ns = Modules.get(NoSlow.class);
        if (!Modules.enabled(NoSlow.class) || !ns.items) return;
        String mode = ns.mode;
        if ("GrimStrict".equals(mode) && PlayerUtility.isPlayerInWorld() && !PlayerUtility.isUsingItem(PlayerUtility.getPlayer())) {
            cir.setReturnValue(false);
            return;
        }
        if ("GrimAlternative".equals(mode)) {
            cir.setReturnValue(false);
            return;
        }
        if ("GrimSlow".equals(mode)) {
            return;
        }
        if ("GrimV3".equals(mode)) {
            if (ns.isInGrace()) return;
            cir.setReturnValue(false);
            return;
        }
        /*
        if ("ReallyWorld".equals(mode)) {
            if (ns.isRWGrace() || ns.isRWResetPhase()) return;
            cir.setReturnValue(false);
            return;
        }
        */
        cir.setReturnValue(false);
    }

    @ModifyExpressionValue(method = "modifyInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
    private boolean redirectUsingItem(boolean isUsingItem) {
        NoSlow ns = Modules.get(NoSlow.class);
        if (!Modules.enabled(NoSlow.class) || !ns.items) return isUsingItem;
        String mode = ns.mode;
        if ("GrimStrict".equals(mode)) {
            if (!isUsingItem) return false;
            grimStrictTicks++;
            if (grimStrictTicks >= 3) {
                grimStrictTicks = 0;
                return false;
            }
            return true;
        }
        if ("GrimAlternative".equals(mode)) return ns.isSlowPhase();
        if ("GrimSlow".equals(mode)) {
            return isUsingItem;
        }
        if ("GrimV3".equals(mode)) return false;
        /*
        if ("ReallyWorld".equals(mode)) {
            if (ns.isRWGrace() || ns.isRWResetPhase()) return true;
            return false;
        }
        */
        return false;
    }

    @ModifyExpressionValue(method = "modifyInput", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;itemUseSpeedMultiplier()F"))
    private float modifyItemUseSpeedMultiplier(float original) {
        NoSlow ns = Modules.get(NoSlow.class);
        if (!Modules.enabled(NoSlow.class) || !ns.items) return original;
        if ("GrimSlow".equals(ns.mode)) {
            if (ns.isGrimSlowVanillaTick()) return original;
            return Math.max(original, ns.getGrimSlowSpeed());
        }
        return original;
    }

    @Inject(method = "isMovingSlowly", at = @At("HEAD"), cancellable = true)
    private void onIsMovingSlowly(CallbackInfoReturnable<Boolean> cir) {
        if (Modules.enabled(NoSlow.class) && Modules.get(NoSlow.class).sneaking) {
            cir.setReturnValue(false);
        }
    }
}
