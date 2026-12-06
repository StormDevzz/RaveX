package ravex.mixin.render;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ravex.modules.render.Animations;

@Mixin(RecipeBookComponent.class)
public abstract class MixinRecipeBookComponent {

    @Shadow private boolean visible;
    @Shadow private int width;
    @Shadow private int height;
    @Shadow private int xOffset;

    @Unique private long ravex$bookOpenNs = 0L;
    @Unique private boolean ravex$bookClosing = false;
    @Unique private long ravex$bookCloseNs = 0L;
    @Unique private boolean ravex$bookPushed = false;

    @Inject(method = "setVisible", at = @At("HEAD"))
    private void ravex$onSetVisible(boolean newVisible, CallbackInfo ci) {
        if (!Animations.smoothInvEnabled()) {
            ravex$bookClosing = false;
            return;
        }
        if (newVisible && !this.visible) {
            ravex$bookOpenNs = System.nanoTime();
            ravex$bookClosing = false;
        } else if (!newVisible && this.visible) {
            ravex$bookCloseNs = System.nanoTime();
            ravex$bookClosing = true;
        }
    }

    @ModifyExpressionValue(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/recipebook/RecipeBookComponent;isVisible()Z"
        )
    )
    private boolean ravex$keepVisibleWhileClosing(boolean original) {
        if (original) {
            ravex$bookClosing = false;
            return true;
        }
        if (Animations.smoothInvEnabled() && ravex$bookClosing) {
            if ((System.nanoTime() - ravex$bookCloseNs) < 165_000_000L) {
                return true;
            }
            ravex$bookClosing = false;
        }
        return false;
    }

    @Inject(
        method = "render",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/recipebook/RecipeBookComponent;getXOrigin()I",
            shift = At.Shift.BEFORE
        )
    )
    private void ravex$beforeRenderBook(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        ravex$bookPushed = false;
        if (!Animations.smoothInvEnabled()) return;

        long now = System.nanoTime();
        float bookScale = 1.0f;
        float bookSlideX = 0.0f;

        if (ravex$bookClosing) {
            float t = Math.max(0f, Math.min(1f, (now - ravex$bookCloseNs) / 165_000_000f));
            float ease = t * t;
            bookScale = Math.max(0.05f, 1.0f - 0.22f * ease);
            bookSlideX = 28.0f * ease;
        } else if (ravex$bookOpenNs != 0L) {
            float t = (now - ravex$bookOpenNs) / 210_000_000f;
            if (t < 1.0f) {
                float u = 1.0f - Math.max(0f, t);
                float ease = 1.0f - u * u * u;
                bookScale = 0.84f + 0.16f * ease;
                bookSlideX = (1.0f - ease) * 28.0f;
            }
        }

        // Also follow overall inventory open/close transform if active
        float invScale = 1.0f;
        float invSlideY = 0.0f;
        if (Animations.invAnimClosing) {
            float t = Math.max(0f, Math.min(1f, (now - Animations.invAnimCloseNs) / 175_000_000f));
            float ease = t * t;
            invScale = 1.0f - 0.50f * ease;
            invSlideY = ease * 18.0f;
        } else if (Animations.invAnimOpenNs != 0L) {
            float t = (now - Animations.invAnimOpenNs) / 205_000_000f;
            if (t < 1.0f) {
                float u = 1.0f - Math.max(0f, t);
                float ease = 1.0f - u * u * u;
                invScale = 0.62f + 0.38f * ease;
                invSlideY = (1.0f - ease) * 14.0f;
            }
        }

        boolean hasBookAnim = Math.abs(bookScale - 1.0f) > 0.001f || Math.abs(bookSlideX) > 0.05f;
        boolean hasInvAnim = Math.abs(invScale - 1.0f) > 0.001f || Math.abs(invSlideY) > 0.05f;
        if (!hasBookAnim && !hasInvAnim) return;

        float screenCx = this.width * 0.5f;
        float screenCy = this.height * 0.5f;
        float bookCx = (this.width - 147) * 0.5f - this.xOffset + 73.5f;
        float bookCy = (this.height - 166) * 0.5f + 83.0f;

        var pose = graphics.pose();
        pose.pushMatrix();
        if (hasInvAnim) {
            pose.translate(screenCx, screenCy + invSlideY);
            pose.scale(invScale, invScale);
            pose.translate(-screenCx, -screenCy);
        }
        if (hasBookAnim) {
            pose.translate(bookCx + bookSlideX, bookCy);
            pose.scale(bookScale, bookScale);
            pose.translate(-bookCx, -bookCy);
        }
        ravex$bookPushed = true;
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void ravex$afterRenderBook(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (ravex$bookPushed) {
            graphics.pose().popMatrix();
            ravex$bookPushed = false;
        }
    }
}
