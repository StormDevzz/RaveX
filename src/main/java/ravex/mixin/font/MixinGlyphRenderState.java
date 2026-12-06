package ravex.mixin.font;

import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.gui.font.TextRenderable;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GlyphRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ravex.utility.render.FontQualityUtility;

@Mixin(GlyphRenderState.class)
public abstract class MixinGlyphRenderState {

    @Shadow
    @Final
    private TextRenderable renderable;

    @Inject(method = "textureSetup", at = @At("HEAD"), cancellable = true)
    private void ravex$useSmoothFontSampler(CallbackInfoReturnable<TextureSetup> cir) {
        if (this.renderable == null) return;
        GpuTextureView view = this.renderable.textureView();
        if (FontQualityUtility.isSmoothView(view)) {
            cir.setReturnValue(TextureSetup.singleTextureWithLightmap(view, FontQualityUtility.getFontSampler()));
        }
    }
}
