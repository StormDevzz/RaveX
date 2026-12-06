package ravex.mixin.render;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ravex.modules.Modules;
import ravex.modules.render.Shaders;

@Mixin(AvatarRenderer.class)
public class MixinAvatarRenderer {

    @ModifyVariable(
        method = "renderHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;Lnet/minecraft/client/model/geom/ModelPart;Z)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 0
    )
    private boolean ravex$hideSleeveForUniformAlpha(boolean showSleeve) {
        if (!Modules.enabled(Shaders.class)) return showSleeve;
        if (!Shaders.RENDERING_HAND.get()) return showSleeve;
        Shaders shaders = Modules.get(Shaders.class);
        if (shaders == null || !shaders.hand) return showSleeve;
        // FlatHandType replaces the skin with solid white; hiding the outer sleeve prevents
        // two nested translucent cubes from stacking double alpha compared to the other hand.
        return false;
    }

    @Inject(
        method = "renderHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;Lnet/minecraft/client/model/geom/ModelPart;Z)V",
        at = @At("HEAD")
    )
    private void ravex$bareHandHead(PoseStack poseStack, SubmitNodeCollector collector, int light,
                                    Identifier skin, ModelPart arm, boolean showSleeve, CallbackInfo ci) {
        Shaders.RENDERING_BARE_HAND.set(true);
    }

    @Inject(
        method = "renderHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;Lnet/minecraft/client/model/geom/ModelPart;Z)V",
        at = @At("RETURN")
    )
    private void ravex$bareHandReturn(PoseStack poseStack, SubmitNodeCollector collector, int light,
                                      Identifier skin, ModelPart arm, boolean showSleeve, CallbackInfo ci) {
        Shaders.RENDERING_BARE_HAND.set(false);
    }
}
