package ravex.mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ravex.modules.Modules;
import ravex.modules.render.Shaders;
import ravex.utility.shaders.GlassHandType;
import ravex.utility.shaders.ItemTranslucentType;

@Mixin(ItemStackRenderState.LayerRenderState.class)
public class MixinLayerRenderState {

    @Shadow
    private RenderType renderType;

    @Unique
    private RenderType ravex$original;

    @Inject(method = "submit", at = @At("HEAD"))
    private void ravex$translucentItems(PoseStack poseStack, SubmitNodeCollector collector,
                                        int light, int overlay, int color, CallbackInfo ci) {
        if (!Modules.enabled(Shaders.class)) {
            ravex$restoreOriginal();
            return;
        }
        Shaders shaders = Modules.get(Shaders.class);
        if (shaders == null || this.renderType == null) {
            ravex$restoreOriginal();
            return;
        }

        if (!Shaders.RENDERING_HAND.get() || !shaders.items) {
            ravex$restoreOriginal();
            return;
        }

        if (shaders.isGlassMode()) {
            if (!GlassHandType.isReady()) {
                ravex$restoreOriginal();
                return;
            }
            if (ravex$original == null) {
                ravex$original = this.renderType;
            }
            this.renderType = GlassHandType.forItem(ravex$original);
            return;
        }

        if (shaders.appliedAlpha() >= 255) {
            ravex$restoreOriginal();
            return;
        }

        // Preserve each item's exact atlas (LOCATION_BLOCKS for block items like grass block,
        // LOCATION_ITEMS for 2D items) using the unified culled translucent pipeline.
        if (ravex$original == null) {
            ravex$original = this.renderType;
        }
        this.renderType = ItemTranslucentType.get(ravex$original);
    }

    @Inject(method = "submit", at = @At("RETURN"))
    private void ravex$afterSubmit(PoseStack poseStack, SubmitNodeCollector collector,
                                   int light, int overlay, int color, CallbackInfo ci) {
        ravex$restoreOriginal();
    }

    @Unique
    private void ravex$restoreOriginal() {
        if (ravex$original != null) {
            this.renderType = ravex$original;
            ravex$original = null;
        }
    }
}
