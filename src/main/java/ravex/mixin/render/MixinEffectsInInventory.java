package ravex.mixin.render;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.EffectsInInventory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ravex.mixin.player.AccessorContainerScreen;
import ravex.modules.render.Animations;

@Mixin(EffectsInInventory.class)
public class MixinEffectsInInventory {

    @Shadow @Final private AbstractContainerScreen<?> screen;

    @Unique private boolean ravex$effectsPushed = false;

    @Inject(method = "render", at = @At("HEAD"), cancellable = true)
    private void ravex$beforeRenderEffects(GuiGraphics graphics, int mouseX, int mouseY, CallbackInfo ci) {
        ravex$effectsPushed = false;
        if (!Animations.smoothInvEnabled() || screen == null) return;

        long now = System.nanoTime();
        float scale = 1.0f;
        float slideX = 0.0f;
        float slideY = 0.0f;

        if (Animations.invAnimClosing) {
            float t = (now - Animations.invAnimCloseNs) / 160_000_000f;
            if (t >= 1.0f) {
                ci.cancel();
                return;
            }
            float cl = Math.max(0f, t);
            float ease = cl * cl;
            scale = Math.max(0.05f, 1.0f - 0.35f * ease);
            slideX = -22.0f * ease;
            slideY = 10.0f * ease;
        } else if (Animations.invAnimOpenNs != 0L) {
            float elapsedMs = (now - Animations.invAnimOpenNs) / 1_000_000f;
            float delayMs = 45f;
            float durMs = 225f;
            if (elapsedMs >= delayMs + durMs) return;
            float rawT = (elapsedMs - delayMs) / durMs;
            if (rawT <= 0.005f) {
                ci.cancel();
                return;
            }
            float u = 1.0f - rawT;
            float ease = 1.0f - u * u * u;
            scale = 0.82f + 0.18f * ease;
            slideX = (1.0f - ease) * -22.0f;
            slideY = (1.0f - ease) * 8.0f;
        } else {
            return;
        }

        AccessorContainerScreen acc = (AccessorContainerScreen) screen;
        float anchorX = acc.getLeftPos() + acc.getImageWidth() + 2.0f;
        float anchorY = acc.getTopPos() + acc.getImageHeight() * 0.5f;

        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(anchorX + slideX, anchorY + slideY);
        pose.scale(scale, scale);
        pose.translate(-anchorX, -anchorY);
        ravex$effectsPushed = true;
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void ravex$afterRenderEffects(GuiGraphics graphics, int mouseX, int mouseY, CallbackInfo ci) {
        if (ravex$effectsPushed) {
            graphics.pose().popMatrix();
            ravex$effectsPushed = false;
        }
    }
}
