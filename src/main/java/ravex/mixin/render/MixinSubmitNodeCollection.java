package ravex.mixin.render;

import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import ravex.modules.Modules;
import ravex.modules.render.Shaders;
import ravex.utility.shaders.FlatHandType;
import ravex.utility.shaders.GlassHandType;
import ravex.utility.shaders.ItemTranslucentType;
import ravex.utility.shaders.ShaderFx;
import ravex.utility.shaders.ShieldRenderState;

@Mixin(SubmitNodeCollection.class)
public class MixinSubmitNodeCollection {

    @ModifyVariable(
        method = "submitModelPart(Lnet/minecraft/client/model/geom/ModelPart;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ZZILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;I)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 0
    )
    private RenderType ravex$modelPartRenderType(RenderType renderType) {
        if (renderType == null || !Modules.enabled(Shaders.class)) return renderType;
        Shaders shaders = Modules.get(Shaders.class);
        if (shaders == null) return renderType;

        boolean bareHand = Shaders.RENDERING_BARE_HAND.get();
        if (bareHand) {
            if (!shaders.hand) return renderType;
            if (shaders.isGlassMode() && GlassHandType.isReady()) {
                return GlassHandType.bareHand(renderType);
            }
            return FlatHandType.flatten(renderType);
        }

        boolean heldSpecial = Shaders.RENDERING_HAND.get() || ShieldRenderState.isActive();
        if (heldSpecial && shaders.items) {
            if (shaders.isGlassMode() && GlassHandType.isReady()) {
                return GlassHandType.forItem(renderType);
            }
            if (shaders.appliedAlpha() >= 255) return renderType;
            return ItemTranslucentType.get(renderType);
        }
        return renderType;
    }

    @ModifyVariable(
        method = "submitModelPart(Lnet/minecraft/client/model/geom/ModelPart;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ZZILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;I)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 2
    )
    private int ravex$modelPartTint(int tintedColor) {
        if (!Modules.enabled(Shaders.class)) return tintedColor;
        Shaders shaders = Modules.get(Shaders.class);
        if (shaders == null) return tintedColor;

        boolean bareHand = Shaders.RENDERING_BARE_HAND.get();
        if (bareHand) {
            if (!shaders.hand) return tintedColor;
            return shaders.isGlassMode() ? 0xFFFFFFFF : ravexShadedTint(shaders);
        }

        boolean heldSpecial = Shaders.RENDERING_HAND.get() || ShieldRenderState.isActive();
        if (heldSpecial) {
            if (!shaders.items) return tintedColor;
            return shaders.isGlassMode() ? 0xFFFFFFFF : ravexShadedTint(shaders);
        }

        if (Shaders.RENDERING_PLAYER.get() && shaders.players && !shaders.isGlassMode()) {
            return ravexShadedTint(shaders);
        }
        return tintedColor;
    }

    // Also handle submitModel (used by BannerRenderer for patterned shields, Trident, Chest, Bed, Shulker, etc.)
    @ModifyVariable(
        method = "submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 0
    )
    private RenderType ravex$modelRenderType(RenderType renderType) {
        if (renderType == null || !Modules.enabled(Shaders.class)) return renderType;
        if (Shaders.RENDERING_BARE_HAND.get()) return renderType;
        Shaders shaders = Modules.get(Shaders.class);
        if (shaders == null) return renderType;

        boolean heldSpecial = Shaders.RENDERING_HAND.get() || ShieldRenderState.isActive();
        if (heldSpecial && shaders.items) {
            if (shaders.isGlassMode() && GlassHandType.isReady()) {
                return GlassHandType.forItem(renderType);
            }
            if (shaders.appliedAlpha() >= 255) return renderType;
            return ItemTranslucentType.get(renderType);
        }
        return renderType;
    }

    @ModifyVariable(
        method = "submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/minecraft/client/renderer/texture/TextureAtlasSprite;ILnet/minecraft/client/renderer/feature/ModelFeatureRenderer$CrumblingOverlay;)V",
        at = @At("HEAD"),
        argsOnly = true,
        ordinal = 2
    )
    private int ravex$modelTint(int tintedColor) {
        if (!Modules.enabled(Shaders.class)) return tintedColor;
        if (Shaders.RENDERING_BARE_HAND.get()) return tintedColor;
        Shaders shaders = Modules.get(Shaders.class);
        if (shaders == null) return tintedColor;

        boolean heldSpecial = Shaders.RENDERING_HAND.get() || ShieldRenderState.isActive();
        if (heldSpecial && shaders.items) {
            return shaders.isGlassMode() ? 0xFFFFFFFF : ravexShadedTint(shaders);
        }
        if (Shaders.RENDERING_PLAYER.get() && shaders.players && !shaders.isGlassMode()) {
            return ravexShadedTint(shaders);
        }
        return tintedColor;
    }

    private static int ravexShadedTint(Shaders shaders) {
        int base = shaders.appliedColor();
        int alpha = shaders.appliedAlpha();
        int fx = shaders.fx();
        if (fx == ShaderFx.STATIC || !ShaderFx.available()) {
            return (alpha << 24) | (base & 0x00FFFFFF);
        }
        return ShaderFx.tint(fx, Shaders.tickTime(), base, alpha, 0f, 0f, 0f);
    }
}
