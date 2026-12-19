package ravex.mixin.entity;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.FishingHook;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Modules;
import ravex.modules.movement.NoPush;

@Mixin(FishingHook.class)
public abstract class MixinFishingHook {
    @Shadow
    public abstract Entity getHookedIn();

    @Inject(method = "pullEntity", at = @At("HEAD"), cancellable = true)
    private void onPullEntity(Entity entity, CallbackInfo ci) {
        if (!Modules.enabled(NoPush.class) || !Modules.get(NoPush.class).fishingRod) return;
        var player = MinecraftWrapper.getWrapper().getPlayer();
        if (player != null && entity == player) {
            ci.cancel();
        }
    }

    @Inject(method = "handleEntityEvent", at = @At("HEAD"), cancellable = true)
    private void onHandleEntityEvent(byte id, CallbackInfo ci) {
        if (id != 31) return;
        if (!Modules.enabled(NoPush.class) || !Modules.get(NoPush.class).fishingRod) return;
        var player = MinecraftWrapper.getWrapper().getPlayer();
        if (player != null && this.getHookedIn() == player) {
            ci.cancel();
        }
    }
}
