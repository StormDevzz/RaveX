package ravex.mixin.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import ravex.mcwrapper.MinecraftWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ravex.RaveX;
import ravex.modules.misc.AntiQuit;
import ravex.modules.render.ESP;
import ravex.modules.render.FreeCam;
import ravex.modules.Modules;

@Mixin(Minecraft.class)
public abstract class MixinMinecraftClient {
    @Unique private static double ravexFreeCamSavedX, ravexFreeCamSavedY, ravexFreeCamSavedZ;
    @Unique private static float ravexFreeCamSavedYaw, ravexFreeCamSavedPitch;

    @Inject(method = "tick", at = @At("HEAD"))
    private void onTickHead(CallbackInfo ci) {
        ravex.modules.combat.KillAura.onPreTick();
        ravex.modules.world.Scaffold.onPreTick();
    }

    // multi task, mining and attacking while using an item

    @Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
    private void ravexKillAuraSuppressShieldUse(CallbackInfo ci) {
        if (ravex.modules.combat.KillAura.shouldSuppressShieldUse()) {
            ci.cancel();
        }
    }

    @ModifyExpressionValue(method = "startUseItem", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;isDestroying()Z"))
    private boolean ravexMultiTaskUseWhileBreaking(boolean original) {
        if (!Modules.enabled(ravex.modules.player.MultiTask.class)) return original;
        return false;
    }

    @ModifyExpressionValue(method = "continueAttack", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z"))
    private boolean ravexMultiTaskKeepMining(boolean original) {
        if (!Modules.enabled(ravex.modules.player.MultiTask.class)) return original;
        return false;
    }

    @ModifyExpressionValue(method = "startAttack", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/player/LocalPlayer;isHandsBusy()Z"))
    private boolean ravexMultiTaskAttackHandsBusy(boolean original) {
        if (!Modules.enabled(ravex.modules.player.MultiTask.class)) return original;
        LocalPlayer p = MinecraftWrapper.getWrapper().getPlayer();
        if (p != null && p.isUsingItem() && !p.isPassenger()) {
            return false;
        }
        return original;
    }

    @ModifyExpressionValue(method = "handleKeybinds", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/client/player/LocalPlayer;isUsingItem()Z", ordinal = 0))
    private boolean ravexMultiTaskAttackWhileUsing(boolean original) {
        if (!Modules.enabled(ravex.modules.player.MultiTask.class)) return original;
        if (!original) return false;
        var mc = MinecraftWrapper.getWrapper();
        LocalPlayer p = mc.getPlayer();
        if (p != null) {
            // keep releasing when RMB is let go, and drain extra right-clicks while already eating
            if (!mc.getOptions().keyUse.isDown() && mc.getGameMode() != null) {
                mc.getGameMode().getRaw().releaseUsingItem(p);
            }
            while (mc.getOptions().keyUse.consumeClick()) {
            }
        }
        return false;
    }

    @Inject(method = "continueAttack", at = @At("TAIL"))
    private void ravexMultiTaskContinueAttackEntity(boolean leftClick, CallbackInfo ci) {
        if (!leftClick || !Modules.enabled(ravex.modules.player.MultiTask.class)) return;
        var mc = MinecraftWrapper.getWrapper();
        LocalPlayer p = mc.getPlayer();
        if (p == null || !p.isUsingItem()) return;
        var hit = mc.getHitResult();
        if (hit instanceof net.minecraft.world.phys.EntityHitResult ehr && ehr.getEntity() != null) {
            if (p.getAttackStrengthScale(0.5f) >= 0.99f && mc.getGameMode() != null) {
                mc.getGameMode().getRaw().attack(p, ehr.getEntity());
                p.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            }
        }
    }

    @Inject(method = "tick", at = @At("TAIL"))
    private void onTick(CallbackInfo ci) {
        RaveX.onClientTick();
    }

    @Inject(method = "disconnectFromWorld", at = @At("HEAD"), cancellable = true)
    private void onDisconnectFromWorld(net.minecraft.network.chat.Component component, CallbackInfo ci) {
        if (AntiQuit.handleDisconnect(component)) {
            ci.cancel();
        }
    }

    @Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
    private void onShouldEntityAppearGlowing(net.minecraft.world.entity.Entity entity, CallbackInfoReturnable<Boolean> cir) {
        if (ESP.shouldGlow(entity)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void onStartAttackPre(CallbackInfoReturnable<Boolean> cir) {
        if (!Modules.enabled(FreeCam.class)) return;        if (!Modules.get(FreeCam.class).blockInteract && !Modules.get(FreeCam.class).entityInteract) {
            cir.setReturnValue(false);
            return;
        }
        LocalPlayer player = MinecraftWrapper.getInstance().player;
        if (player == null) return;

        ravexFreeCamSavedX = player.getX();
        ravexFreeCamSavedY = player.getY();
        ravexFreeCamSavedZ = player.getZ();
        ravexFreeCamSavedYaw = player.getYRot();
        ravexFreeCamSavedPitch = player.getXRot();

        player.setPos(Modules.get(FreeCam.class).x, Modules.get(FreeCam.class).y - player.getEyeHeight(), Modules.get(FreeCam.class).z);
        player.setYRot(Modules.get(FreeCam.class).yaw);
        player.setXRot(Modules.get(FreeCam.class).pitch);
    }

    @Inject(method = "startAttack", at = @At("RETURN"))
    private void onStartAttackPost(CallbackInfoReturnable<Boolean> cir) {
        if (!Modules.enabled(FreeCam.class)) return;
        if (!Modules.get(FreeCam.class).blockInteract && !Modules.get(FreeCam.class).entityInteract) return;
        LocalPlayer player = MinecraftWrapper.getInstance().player;
        if (player == null) return;

        player.setPos(ravexFreeCamSavedX, ravexFreeCamSavedY, ravexFreeCamSavedZ);
        player.setYRot(ravexFreeCamSavedYaw);
        player.setXRot(ravexFreeCamSavedPitch);
    }
}
