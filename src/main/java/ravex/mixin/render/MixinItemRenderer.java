package ravex.mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.world.item.ItemDisplayContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ravex.modules.Modules;
import ravex.modules.render.Shaders;
import ravex.utility.render.animate.NativeAnimateVertexConsumerUtility;

import java.util.List;

@Mixin(ItemRenderer.class)
public class MixinItemRenderer {

    // ItemFeatureRenderer invokes ItemRenderer.renderItem AFTER ItemInHandRenderer.renderHandsWithItems
    // has already returned and cleared Shaders.RENDERING_HAND. Track first-person context directly here.
    @Unique
    private static final ThreadLocal<Boolean> RAVEX_FIRST_PERSON_ITEM = ThreadLocal.withInitial(() -> false);

    @Inject(
        method = "renderItem(Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II[ILjava/util/List;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;)V",
        at = @At("HEAD")
    )
    private static void ravex$renderItemHead(ItemDisplayContext displayContext, PoseStack poseStack,
                                             MultiBufferSource bufferSource, int light, int overlay,
                                             int[] tintLayers, List<BakedQuad> quads, RenderType renderType,
                                             ItemStackRenderState.FoilType foilType, CallbackInfo ci) {
        RAVEX_FIRST_PERSON_ITEM.set(displayContext != null && displayContext.firstPerson());
    }

    @Inject(
        method = "renderItem(Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II[ILjava/util/List;Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;)V",
        at = @At("RETURN")
    )
    private static void ravex$renderItemReturn(ItemDisplayContext displayContext, PoseStack poseStack,
                                               MultiBufferSource bufferSource, int light, int overlay,
                                               int[] tintLayers, List<BakedQuad> quads, RenderType renderType,
                                               ItemStackRenderState.FoilType foilType, CallbackInfo ci) {
        RAVEX_FIRST_PERSON_ITEM.set(false);
    }

    // Wrap VertexConsumer for first-person held items (both MainHand and OffHand) at ALL opacities
    // including full opacity (255), so shaders always tint/animate held items and blocks uniformly.
    @ModifyVariable(
        method = "renderQuadList(Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;Ljava/util/List;[III)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 0
    )
    private static VertexConsumer ravex$shadeItemQuads(VertexConsumer consumer) {
        if (consumer == null) return consumer;
        if (!Modules.enabled(Shaders.class)) return consumer;
        if (!RAVEX_FIRST_PERSON_ITEM.get() && !Shaders.RENDERING_HAND.get()) return consumer;
        Shaders shaders = Modules.get(Shaders.class);
        if (shaders == null || !shaders.items) return consumer;
        return new NativeAnimateVertexConsumerUtility(consumer, shaders.appliedColor(), true);
    }
}
