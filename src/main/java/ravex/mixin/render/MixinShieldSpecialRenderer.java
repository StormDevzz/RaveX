package ravex.mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.special.ShieldSpecialRenderer;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ravex.utility.shaders.ShieldRenderState;

@Mixin(ShieldSpecialRenderer.class)
public class MixinShieldSpecialRenderer {

    @Inject(
        method = "submit(Lnet/minecraft/core/component/DataComponentMap;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IIZI)V",
        at = @At("HEAD")
    )
    private void ravex$shieldHead(DataComponentMap components, ItemDisplayContext context, PoseStack poseStack,
                                  SubmitNodeCollector collector, int light, int overlay, boolean leftHand, int color,
                                  CallbackInfo ci) {
        if (context != null && context.firstPerson()) {
            ShieldRenderState.setActive(true);
        }
    }

    @Inject(
        method = "submit(Lnet/minecraft/core/component/DataComponentMap;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IIZI)V",
        at = @At("RETURN")
    )
    private void ravex$shieldReturn(DataComponentMap components, ItemDisplayContext context, PoseStack poseStack,
                                    SubmitNodeCollector collector, int light, int overlay, boolean leftHand, int color,
                                    CallbackInfo ci) {
        ShieldRenderState.setActive(false);
    }
}
