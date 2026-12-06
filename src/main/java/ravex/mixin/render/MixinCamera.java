package ravex.mixin.render;

import net.minecraft.client.Camera;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ravex.event.EventBusHolder;
import ravex.event.render.CameraEvent;
import ravex.modules.render.FreeLook;
import ravex.modules.render.FreeCam;
import ravex.modules.render.ViewClip;
import ravex.modules.Modules;

@Mixin(Camera.class)
public abstract class MixinCamera {

    @Shadow private float yRot;
    @Shadow private float xRot;
    @Shadow private net.minecraft.world.phys.Vec3 position;
    @Shadow private float eyeHeight;
    @Shadow private float eyeHeightOld;

    @Shadow protected abstract float getMaxZoom(float startingDistance);
    @Shadow protected abstract void setRotation(float yRot, float xRot);
    @Shadow protected abstract void setPosition(net.minecraft.world.phys.Vec3 pos);


    @Inject(method = "setup", at = @At("HEAD"), cancellable = true)
    private void onSetupCamera(Level area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickDelta, CallbackInfo ci) {
        CameraEvent event = new CameraEvent(CameraEvent.CameraMode.NORMAL, position.x, position.y, position.z, yRot, xRot);
        EventBusHolder.get().post(event);
        if (event.isCancelled()) { ci.cancel(); return; }
    }

    @Inject(method = "setup", at = @At("RETURN"))
    private void onSetup(Level area, Entity focusedEntity, boolean thirdPerson, boolean inverseView, float tickDelta, CallbackInfo ci) {
        if (Modules.enabled(FreeCam.class)) {
            double[] coords = Modules.get(FreeCam.class).getCorrectedRenderCoordinates(tickDelta);
            net.minecraft.world.phys.Vec3 targetPos = new net.minecraft.world.phys.Vec3(coords[0], coords[1], coords[2]);
            this.setPosition(targetPos);
            this.setRotation((float) coords[3], (float) coords[4]);
        } else if (Modules.enabled(FreeLook.class)) {
            float yaw = Modules.get(FreeLook.class).getLookYaw();
            float pitch = Modules.get(FreeLook.class).getLookPitch();


            double renderX = focusedEntity.xo + (focusedEntity.getX() - focusedEntity.xo) * tickDelta;
            double renderY = focusedEntity.yo + (focusedEntity.getY() - focusedEntity.yo) * tickDelta;
            double renderZ = focusedEntity.zo + (focusedEntity.getZ() - focusedEntity.zo) * tickDelta;
            double eyeHeight = focusedEntity.getEyeHeight();
            net.minecraft.world.phys.Vec3 eyePos = new net.minecraft.world.phys.Vec3(renderX, renderY + eyeHeight, renderZ);

            float f = yaw * ((float)Math.PI / 180F);
            float g = pitch * ((float)Math.PI / 180F);
            float cosPitch = (float) Math.cos(g);
            float sinPitch = (float) Math.sin(g);
            float cosYaw = (float) Math.cos(f);
            float sinYaw = (float) Math.sin(f);

            net.minecraft.world.phys.Vec3 dirVec = new net.minecraft.world.phys.Vec3(
                -sinYaw * cosPitch,
                -sinPitch,
                cosYaw * cosPitch
            );


            FreeLook flMod = Modules.get(FreeLook.class);
            float startingDist;
            if (flMod != null && flMod.zoom) {
                startingDist = flMod.getCameraDistance();
            } else if (Modules.enabled(ViewClip.class)) {
                startingDist = (float) Modules.get(ViewClip.class).cameraDistance;
            } else {
                startingDist = 4.0f;
            }
            float zoom = getMaxZoom(startingDist);
            net.minecraft.world.phys.Vec3 targetPos = eyePos.subtract(dirVec.scale(zoom));
            this.setPosition(targetPos);
            this.setRotation(yaw, pitch);
        } else if (Modules.enabled(ravex.modules.world.Scaffold.class)
                && ravex.modules.world.Scaffold.noRotateView()
                && ravex.modules.world.Scaffold.capturingView) {
            this.setRotation(ravex.modules.world.Scaffold.viewYaw, ravex.modules.world.Scaffold.viewPitch);
        } else if (Modules.enabled(ravex.modules.world.ECFarmer.class)
                && ravex.modules.world.ECFarmer.capturingView) {
            this.setRotation(ravex.modules.world.ECFarmer.viewYaw, ravex.modules.world.ECFarmer.viewPitch);
        }

        // custom sneak camera animation + smooth camera glide on teleports
        boolean scriptOwned = Modules.enabled(FreeCam.class) || Modules.enabled(FreeLook.class)
                || (Modules.enabled(ravex.modules.world.Scaffold.class)
                    && ravex.modules.world.Scaffold.noRotateView()
                    && ravex.modules.world.Scaffold.capturingView)
                || (Modules.enabled(ravex.modules.world.ECFarmer.class)
                    && ravex.modules.world.ECFarmer.capturingView);

        long camNow = System.nanoTime();
        float camDt = Math.min(0.05f, Math.max(0.0001f, (camNow - smoothLastNanos) / 1_000_000_000f));
        smoothLastNanos = camNow;

        double vanillaEyeH = this.eyeHeightOld + (this.eyeHeight - this.eyeHeightOld) * tickDelta;
        double effectiveEyeH = vanillaEyeH;

        if (!scriptOwned && focusedEntity != null && ravex.modules.render.Animations.sneakEnabled()) {
            ravex.modules.render.Animations anim = Modules.get(ravex.modules.render.Animations.class);
            double standingEye = focusedEntity.getDimensions(net.minecraft.world.entity.Pose.STANDING).eyeHeight();
            double targetEye = focusedEntity.isCrouching()
                ? Math.max(0.2, standingEye - anim.sneakDepth)
                : focusedEntity.getEyeHeight();

            if (Double.isNaN(customSneakEye) || sneakDim == null || !sneakDim.equals(area.dimension())) {
                customSneakEye = vanillaEyeH;
                customSneakVel = 0.0;
                sneakDim = area.dimension();
            } else {
                String mode = anim.sneakMode != null ? anim.sneakMode : "Smooth";
                double spd = Math.max(1.0, anim.sneakSpeed);
                switch (mode) {
                    case "Instant" -> {
                        customSneakEye = targetEye;
                        customSneakVel = 0.0;
                    }
                    case "Linear" -> {
                        double maxStep = camDt * spd * 0.14;
                        double diff = targetEye - customSneakEye;
                        if (Math.abs(diff) <= maxStep) {
                            customSneakEye = targetEye;
                        } else {
                            customSneakEye += Math.copySign(maxStep, diff);
                        }
                        customSneakVel = 0.0;
                    }
                    case "Spring" -> {
                        double omega = spd * 1.45;
                        double zeta = 0.68;
                        double acc = omega * omega * (targetEye - customSneakEye) - 2.0 * zeta * omega * customSneakVel;
                        customSneakVel += acc * camDt;
                        customSneakEye += customSneakVel * camDt;
                        if (Math.abs(targetEye - customSneakEye) < 0.0004 && Math.abs(customSneakVel) < 0.001) {
                            customSneakEye = targetEye;
                            customSneakVel = 0.0;
                        }
                    }
                    default -> {
                        double alpha = 1.0 - Math.exp(-camDt * spd);
                        customSneakEye += (targetEye - customSneakEye) * alpha;
                        if (Math.abs(targetEye - customSneakEye) < 0.0004) {
                            customSneakEye = targetEye;
                        }
                        customSneakVel = 0.0;
                    }
                }
            }

            double deltaY = customSneakEye - vanillaEyeH;
            if (Math.abs(deltaY) > 1e-6) {
                this.setPosition(this.position.add(0.0, deltaY, 0.0));
            }
            effectiveEyeH = customSneakEye;
        } else {
            customSneakEye = Double.NaN;
            customSneakVel = 0.0;
            sneakDim = null;
        }

        if (!scriptOwned && ravex.modules.render.Animations.smoothCamera() && focusedEntity != null) {
            net.minecraft.world.phys.Vec3 desired = this.position;
            double baseX = focusedEntity.xo + (focusedEntity.getX() - focusedEntity.xo) * tickDelta;
            double baseY = focusedEntity.yo + (focusedEntity.getY() - focusedEntity.yo) * tickDelta;
            double baseZ = focusedEntity.zo + (focusedEntity.getZ() - focusedEntity.zo) * tickDelta;
            net.minecraft.world.phys.Vec3 basePos = new net.minecraft.world.phys.Vec3(baseX, baseY, baseZ);
            // Use the exact smoothed camera eye height (vanilla or custom Sneak) so crouching never causes a vertical jump/jitter,
            // and separate the 3rd-person orbit arm so rotating the camera never lags.
            net.minecraft.world.phys.Vec3 eyePos = new net.minecraft.world.phys.Vec3(baseX, baseY + effectiveEyeH, baseZ);
            net.minecraft.world.phys.Vec3 orbitOffset = desired.subtract(eyePos);

            if (smoothCamPos == null || smoothDim == null || !smoothDim.equals(area.dimension())) {
                smoothCamPos = basePos;
                smoothDim = area.dimension();
            } else {
                double dist = smoothCamPos.distanceTo(basePos);
                if (dist > 48.0 || dist < 0.0005) {
                    smoothCamPos = basePos;
                } else {
                    double speed = dist > 2.0 ? Math.max(8.0, 26.0 / (1.0 + dist * 0.35)) : 24.0;
                    double alpha = 1.0 - Math.exp(-camDt * speed);
                    smoothCamPos = smoothCamPos.lerp(basePos, alpha);
                }
                this.setPosition(smoothCamPos.add(0.0, effectiveEyeH, 0.0).add(orbitOffset));
            }
        } else {
            smoothCamPos = null;
            smoothDim = null;
        }
    }

    @Inject(method = "isDetached", at = @At("HEAD"), cancellable = true)
    private void onIsDetached(CallbackInfoReturnable<Boolean> cir) {

        if (Modules.enabled(FreeCam.class)) {
            cir.setReturnValue(true);
        }
    }

    private boolean inGetMaxZoom = false;
    private net.minecraft.world.phys.Vec3 smoothCamPos;
    private net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> smoothDim = null;
    private long smoothLastNanos = System.nanoTime();
    private double customSneakEye = Double.NaN;
    private double customSneakVel = 0.0;
    private net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> sneakDim = null;

    @Inject(method = "getMaxZoom", at = @At("HEAD"), cancellable = true)
    private void onGetMaxZoom(float startingDistance, CallbackInfoReturnable<Float> cir) {
        if (inGetMaxZoom) return;
        // free look owns distance while zooming
        FreeLook fl = Modules.get(FreeLook.class);
        if (fl != null && Modules.enabled(FreeLook.class) && fl.zoom) {
            cir.setReturnValue(startingDistance);
            return;
        }
        if (Modules.enabled(ViewClip.class)) {
            float dist = (float) Modules.get(ViewClip.class).cameraDistance;
            if (Modules.get(ViewClip.class).bypassWalls) {
                cir.setReturnValue(dist);
            } else {
                inGetMaxZoom = true;
                try {
                    cir.setReturnValue(this.getMaxZoom(dist));
                } finally {
                    inGetMaxZoom = false;
                }
            }
        }
    }
}
