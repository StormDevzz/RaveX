package ravex.mixin.render;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ravex.modules.render.Animations;

@Mixin(InventoryScreen.class)
public class MixinInventoryScreen {

    private static final String TARGET =
        "renderEntityInInventoryFollowsMouse(Lnet/minecraft/client/gui/GuiGraphics;IIIIIFFFLnet/minecraft/world/entity/LivingEntity;)V";

    @Unique private boolean ravex$labelPushed = false;

    @Inject(method = "renderLabels", at = @At("HEAD"), cancellable = true)
    private void ravex$beforeRenderLabels(GuiGraphics graphics, int mouseX, int mouseY, CallbackInfo ci) {
        ravex$labelPushed = false;
        if (!Animations.smoothInvEnabled()) return;
        long now = System.nanoTime();
        if (Animations.invAnimClosing) {
            float t = (now - Animations.invAnimCloseNs) / 135_000_000f;
            if (t >= 1.0f) {
                ci.cancel();
                return;
            }
            float cl = Math.max(0f, t);
            float ease = cl * cl;
            float scale = Math.max(0.01f, 1.0f - 0.55f * ease);
            float slideY = -6.0f * ease;
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(120f, 12f + slideY);
            pose.scale(scale, scale);
            pose.translate(-120f, -12f);
            ravex$labelPushed = true;
            return;
        }
        if (Animations.invAnimOpenNs == 0L) return;
        float elapsedMs = (now - Animations.invAnimOpenNs) / 1_000_000f;
        float delayMs = 45f;
        float durMs = 195f;
        if (elapsedMs >= delayMs + durMs) return;
        float rawT = (elapsedMs - delayMs) / durMs;
        if (rawT <= 0.005f) {
            ci.cancel();
            return;
        }
        float u = 1.0f - rawT;
        float ease = 1.0f - u * u * u;
        float scale = 0.72f + 0.28f * ease;
        float slideY = (1.0f - ease) * -6.0f;
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(120f, 12f + slideY);
        pose.scale(scale, scale);
        pose.translate(-120f, -12f);
        ravex$labelPushed = true;
    }

    @Inject(method = "renderLabels", at = @At("RETURN"))
    private void ravex$afterRenderLabels(GuiGraphics graphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (ravex$labelPushed) {
            graphics.pose().popMatrix();
            ravex$labelPushed = false;
        }
    }

    @ModifyVariable(method = TARGET, at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static int ravex$animX1(int x1) {
        if (!Animations.invAnimActive) return x1;
        return Math.round(Animations.invAnimCenterX + (x1 - Animations.invAnimCenterX) * Animations.invAnimScale);
    }

    @ModifyVariable(method = TARGET, at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private static int ravex$animY1(int y1) {
        if (!Animations.invAnimActive) return y1;
        return Math.round(Animations.invAnimCenterY + Animations.invAnimSlideY + (y1 - Animations.invAnimCenterY) * Animations.invAnimScale);
    }

    @ModifyVariable(method = TARGET, at = @At("HEAD"), argsOnly = true, ordinal = 2)
    private static int ravex$animX2(int x2) {
        if (!Animations.invAnimActive) return x2;
        return Math.round(Animations.invAnimCenterX + (x2 - Animations.invAnimCenterX) * Animations.invAnimScale);
    }

    @ModifyVariable(method = TARGET, at = @At("HEAD"), argsOnly = true, ordinal = 3)
    private static int ravex$animY2(int y2) {
        if (!Animations.invAnimActive) return y2;
        return Math.round(Animations.invAnimCenterY + Animations.invAnimSlideY + (y2 - Animations.invAnimCenterY) * Animations.invAnimScale);
    }

    @ModifyVariable(method = TARGET, at = @At("HEAD"), argsOnly = true, ordinal = 4)
    private static int ravex$animSize(int size) {
        if (!Animations.invAnimActive) return size;
        return Math.max(1, Math.round(size * Animations.invAnimScale));
    }
}
