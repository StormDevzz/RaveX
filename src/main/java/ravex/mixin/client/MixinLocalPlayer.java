package ravex.mixin.client;

import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ravex.modules.render.NoRender;
import ravex.modules.combat.AutoCrystal;
import ravex.modules.combat.Trap;
import ravex.modules.combat.SelfTrap;
import ravex.modules.combat.BasePlace;
import ravex.modules.combat.AnchorAura;
import ravex.modules.combat.KillAura;
import ravex.modules.combat.AutoCart;
import ravex.modules.combat.Breaker;
import ravex.modules.player.PacketMine;
import ravex.modules.player.AntiAim;
import ravex.modules.combat.BowAim;
import ravex.modules.combat.Quiver;
import ravex.modules.world.Scaffold;
import ravex.modules.world.nuker.Nuker;
import ravex.modules.movement.NoFall;
import ravex.modules.movement.HighJump;
import ravex.modules.Modules;

@Mixin(LocalPlayer.class)
public class MixinLocalPlayer {
    @Shadow public float portalEffectIntensity;
    @Shadow public float oPortalEffectIntensity;

    private float ravexSavedYaw;
    private float ravexSavedPitch;
    private boolean ravexSpoofed;

    @Inject(method = "handlePortalTransitionEffect", at = @At("RETURN"))
    private void onHandlePortalTransitionEffect(boolean inPortal, CallbackInfo ci) {
        if (        Modules.enabled(NoRender.class) && Modules.get(NoRender.class).portal) {
            this.portalEffectIntensity = 0.0f;
            this.oPortalEffectIntensity = 0.0f;
        }
    }

    @Inject(method = "sendPosition", at = @At("HEAD"))
    private void onSendPositionHead(CallbackInfo ci) {
        LocalPlayer player = (LocalPlayer) (Object) this;
        ravexSpoofed = false;
        float preYaw = player.getYRot();
        float prePitch = player.getXRot();
        if (Modules.enabled(KillAura.class) && Modules.get(KillAura.class).freeLook && KillAura.hasSilentRotations()) {
            ravexSavedYaw = preYaw;
            ravexSavedPitch = prePitch;
            player.setYRot(KillAura.silentRotation.yaw);
            player.setXRot(KillAura.silentRotation.pitch);
        } else if (Modules.enabled(Breaker.class) && Modules.get(Breaker.class).rotate.equals("Silent") && Breaker.silentRotation.hasRotation) {
            ravexSavedYaw = player.getYRot();
            ravexSavedPitch = player.getXRot();
            player.setYRot(PacketMine.silentRotation.yaw);
            player.setXRot(PacketMine.silentRotation.pitch);
        } else if (Modules.enabled(AutoCrystal.class) && !Modules.get(AutoCrystal.class).rotate.equals("None") && AutoCrystal.hasSilentRotations()) {
            ravexSavedYaw = player.getYRot();
            ravexSavedPitch = player.getXRot();
            player.setYRot(AutoCrystal.silentRotation.yaw);
            player.setXRot(AutoCrystal.silentRotation.pitch);
        } else if (Modules.enabled(Trap.class) && Modules.get(Trap.class).rotate.equals("Silent") && Trap.hasSilentRotations()) {
            ravexSavedYaw = player.getYRot();
            ravexSavedPitch = player.getXRot();
            player.setYRot(Trap.silentRotation.yaw);
            player.setXRot(Trap.silentRotation.pitch);
        } else if (Modules.enabled(SelfTrap.class) && Modules.get(SelfTrap.class).rotate.equals("Silent") && SelfTrap.hasSilentRotations()) {
            ravexSavedYaw = player.getYRot();
            ravexSavedPitch = player.getXRot();
            player.setYRot(SelfTrap.getSilentYaw());
            player.setXRot(SelfTrap.getSilentPitch());
        } else if (Modules.enabled(BasePlace.class) && !Modules.get(BasePlace.class).rotate.equals("None") && BasePlace.hasSilentRotations()) {
            ravexSavedYaw = player.getYRot();
            ravexSavedPitch = player.getXRot();
            player.setYRot(BasePlace.getSilentYaw());
            player.setXRot(BasePlace.getSilentPitch());
        } else if (Modules.enabled(AnchorAura.class) && Modules.get(AnchorAura.class).rotate.equals("Silent") && AnchorAura.hasSilentRotations()) {
            ravexSavedYaw = player.getYRot();
            ravexSavedPitch = player.getXRot();
            player.setYRot(AnchorAura.getSilentYaw());
            player.setXRot(AnchorAura.getSilentPitch());
        } else if (Modules.enabled(AntiAim.class) && Modules.get(AntiAim.class).silent) {
            ravexSavedYaw = player.getYRot();
            ravexSavedPitch = player.getXRot();
            player.setYRot(AntiAim.getSilentYaw());
            player.setXRot(AntiAim.getSilentPitch());
        } else if (Modules.enabled(BowAim.class) && Modules.get(BowAim.class).rotate.equals("Silent") && BowAim.hasSilentRotations()) {
            ravexSavedYaw = player.getYRot();
            ravexSavedPitch = player.getXRot();
            player.setYRot(BowAim.silentRotation.yaw);
            player.setXRot(BowAim.silentRotation.pitch);
        } else if (Modules.enabled(Quiver.class) && Quiver.hasSilentRotations()) {
            ravexSavedYaw = player.getYRot();
            ravexSavedPitch = player.getXRot();
            player.setYRot(Quiver.silentRotation.yaw);
            player.setXRot(Quiver.silentRotation.pitch);
        } else if (Modules.enabled(AutoCart.class) && Modules.get(AutoCart.class).bypass.equals("NCP") && AutoCart.hasSilentRotations()) {
            ravexSavedYaw = player.getYRot();
            ravexSavedPitch = player.getXRot();
            player.setYRot(AutoCart.silentRotation.yaw);
            player.setXRot(AutoCart.silentRotation.pitch);
        } else if (Modules.enabled(Scaffold.class) && Scaffold.silentRotation.hasRotation) {
            ravexSavedYaw = player.getYRot();
            ravexSavedPitch = player.getXRot();
            player.setYRot(Scaffold.silentRotation.yaw);
            player.setXRot(Scaffold.silentRotation.pitch);
        } else if (Modules.enabled(PacketMine.class) && PacketMine.silentRotation.hasRotation) {
            ravexSavedYaw = player.getYRot();
            ravexSavedPitch = player.getXRot();
            player.setYRot(PacketMine.silentRotation.yaw);
            player.setXRot(PacketMine.silentRotation.pitch);
        } else if (Modules.enabled(NoFall.class) && NoFall.hasSilentRotations()) {
            ravexSavedYaw = player.getYRot();
            ravexSavedPitch = player.getXRot();
            player.setYRot(NoFall.silentRotation.yaw);
            player.setXRot(NoFall.silentRotation.pitch);
        } else if (Modules.enabled(HighJump.class) && HighJump.hasSilentRotations()) {
            ravexSavedYaw = player.getYRot();
            ravexSavedPitch = player.getXRot();
            player.setYRot(HighJump.silentRotation.yaw);
            player.setXRot(HighJump.silentRotation.pitch);
        } else if (Modules.enabled(Nuker.class) && Nuker.silentRotation.hasRotation) {
            ravexSavedYaw = player.getYRot();
            ravexSavedPitch = player.getXRot();
            player.setYRot(Nuker.silentRotation.yaw);
            player.setXRot(Nuker.silentRotation.pitch);
        }
        ravexSpoofed = player.getYRot() != preYaw || player.getXRot() != prePitch;
    }

    @Inject(method = "sendPosition", at = @At("TAIL"))
    private void onSendPositionTail(CallbackInfo ci) {
        if (!ravexSpoofed) return;
        ravexSpoofed = false;
        LocalPlayer player = (LocalPlayer) (Object) this;
        player.setYRot(ravexSavedYaw);
        player.setXRot(ravexSavedPitch);
    }

    @Inject(method = "canStartSprinting", at = @At("HEAD"), cancellable = true)
    private void onCanStartSprinting(CallbackInfoReturnable<Boolean> cir) {
        if (KillAura.shouldBlockSprint() || Scaffold.shouldBlockSprint()) {
            cir.setReturnValue(false);
        }
    }

    @Inject(method = "crit", at = @At("HEAD"))
    private void onCrit(net.minecraft.world.entity.Entity entity, CallbackInfo ci) {
        KillAura.onCritSound(System.currentTimeMillis());
    }
}
