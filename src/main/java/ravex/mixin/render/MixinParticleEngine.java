package ravex.mixin.render;

import ravex.mcwrapper.MinecraftWrapper;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleEngine;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.particle.ParticleGroup;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ravex.modules.render.NoRender;

import java.util.Map;
import ravex.modules.Modules;

@Mixin(ParticleEngine.class)
public class MixinParticleEngine {
    @Shadow private java.util.Map<ParticleRenderType, ParticleGroup<?>> particles;

    @Inject(method = "createParticle", at = @At("HEAD"), cancellable = true)
    private void onCreateParticle(ParticleOptions options, double x, double y, double z, double dx, double dy, double dz, CallbackInfoReturnable<Particle> cir) {
        if (options.getType() == ParticleTypes.FIREWORK) {
            return;
        }
        if (Modules.enabled(NoRender.class)) {
            net.minecraft.client.Minecraft mc = MinecraftWrapper.getInstance();
            net.minecraft.world.entity.Entity cam = mc.getCameraEntity();
            if (cam != null) {
                double camX = cam.getX();
                double camY = cam.getY();
                double camZ = cam.getZ();
                if (NoRender.shouldCull(x, y, z, camX, camY, camZ, 16.0)) {
                    cir.setReturnValue(null);
                    return;
                }
            }

            if (Modules.get(NoRender.class).blockParticles && (
                options.getType() == ParticleTypes.BLOCK ||
                options.getType() == ParticleTypes.BLOCK_MARKER ||
                options.getType() == ParticleTypes.BLOCK_CRUMBLE ||
                options.getType() == ParticleTypes.FALLING_DUST
            )) {
                cir.setReturnValue(null);
            } else if (Modules.get(NoRender.class).explosions && (
                options.getType() == ParticleTypes.EXPLOSION ||
                options.getType() == ParticleTypes.EXPLOSION_EMITTER ||
                options.getType() == ParticleTypes.SONIC_BOOM ||
                options.getType() == ParticleTypes.POOF ||
                options.getType() == ParticleTypes.SMOKE ||
                options.getType() == ParticleTypes.LARGE_SMOKE ||
                options.getType() == ParticleTypes.WHITE_SMOKE ||
                options.getType() == ParticleTypes.FLAME ||
                options.getType() == ParticleTypes.SMALL_FLAME ||
                options.getType() == ParticleTypes.FLASH ||
                options.getType() == ParticleTypes.DRAGON_BREATH ||
                options.getType() == ParticleTypes.GUST ||
                options.getType() == ParticleTypes.GUST_EMITTER_LARGE ||
                options.getType() == ParticleTypes.GUST_EMITTER_SMALL
            )) {
                cir.setReturnValue(null);
            } else if (Modules.get(NoRender.class).sprint && options.getType() == ParticleTypes.CLOUD) {
                cir.setReturnValue(null);
            } else if (Modules.get(NoRender.class).hitParticles && (
                options.getType() == ParticleTypes.CRIT ||
                options.getType() == ParticleTypes.ENCHANTED_HIT ||
                options.getType() == ParticleTypes.DAMAGE_INDICATOR ||
                options.getType() == ParticleTypes.SWEEP_ATTACK
            )) {
                cir.setReturnValue(null);
            }
        }
    }

    private int ravex$getActiveParticles() {
        int sum = 0;
        if (this.particles != null) {
            for (ParticleGroup<?> group : this.particles.values()) {
                if (group != null) {
                    sum += group.size();
                }
            }
        }
        return sum;
    }

    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void onAdd(Particle particle, CallbackInfo ci) {
        if (Modules.enabled(NoRender.class)) {
            if (Modules.get(NoRender.class).explosions
                    && particle.getClass().getEnclosingClass() == net.minecraft.client.particle.FireworkParticles.class) {
                ci.cancel();
                return;
            }
            if (Modules.get(NoRender.class).blockParticles && particle instanceof net.minecraft.client.particle.TerrainParticle) {
                ci.cancel();
                return;
            }

            net.minecraft.client.Minecraft mc = MinecraftWrapper.getInstance();
            int currentFps = mc.getFps();
            int active = ravex$getActiveParticles();
            int allowed = NoRender.optimizeBudget(active, currentFps, 60);
            if (active >= allowed && allowed < active) {
                ci.cancel();
            }
        }
    }
}
