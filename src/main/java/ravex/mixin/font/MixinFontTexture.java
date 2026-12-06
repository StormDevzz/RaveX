package ravex.mixin.font;

import com.mojang.blaze3d.font.GlyphBitmap;
import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.TextureFormat;
import net.minecraft.client.gui.font.FontTexture;
import net.minecraft.client.gui.font.GlyphRenderTypes;
import net.minecraft.client.gui.font.glyphs.BakedSheetGlyph;
import net.minecraft.client.renderer.texture.AbstractTexture;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ravex.utility.render.FontQualityUtility;

import java.util.function.Supplier;

@Mixin(FontTexture.class)
public abstract class MixinFontTexture extends AbstractTexture {

    @Shadow
    @Final
    private GlyphRenderTypes renderTypes;

    @Shadow
    @Final
    private boolean colored;

    @Unique
    private boolean ravex$hdAtlas;

    @Unique
    private int ravex$curX;

    @Unique
    private int ravex$curY;

    @Unique
    private int ravex$rowH;

    @Inject(method = "<init>", at = @At("TAIL"))
    private void ravex$initHdMipmappedAtlas(Supplier<String> name, GlyphRenderTypes renderTypes, boolean colored, CallbackInfo ci) {
        if (colored || name == null) return;
        String texName = name.get();
        if (texName == null || !texName.startsWith("ravex:")) return;

        try {
            GpuDevice device = RenderSystem.getDevice();
            if (this.textureView != null) {
                this.textureView.close();
                this.textureView = null;
            }
            if (this.texture != null) {
                this.texture.close();
                this.texture = null;
            }

            this.texture = device.createTexture(
                name,
                7,
                TextureFormat.RED8,
                FontQualityUtility.ATLAS_SIZE,
                FontQualityUtility.ATLAS_SIZE,
                1,
                FontQualityUtility.MIP_LEVELS
            );
            try (NativeImage clearImg = new NativeImage(
                NativeImage.Format.LUMINANCE,
                FontQualityUtility.ATLAS_SIZE,
                FontQualityUtility.ATLAS_SIZE,
                true
            )) {
                device.createCommandEncoder().writeToTexture(
                    this.texture, clearImg, 0, 0, 0, 0,
                    FontQualityUtility.ATLAS_SIZE, FontQualityUtility.ATLAS_SIZE, 0, 0
                );
            }
            FontQualityUtility.generateMipmaps(this.texture);
            this.textureView = device.createTextureView(this.texture);
            this.sampler = FontQualityUtility.getFontSampler();
            FontQualityUtility.registerSmoothView(this.textureView);

            this.ravex$hdAtlas = true;
            this.ravex$curX = FontQualityUtility.GLYPH_ALIGN;
            this.ravex$curY = FontQualityUtility.GLYPH_ALIGN;
            this.ravex$rowH = 0;
        } catch (Throwable t) {
            ravex.RaveX.LOGGER.warn("[RaveX/font] Failed to initialize HD mipmapped font atlas for {}", texName, t);
            this.ravex$hdAtlas = false;
        }
    }

    @Inject(method = "add", at = @At("HEAD"), cancellable = true)
    private void ravex$addHdGlyph(GlyphInfo info, GlyphBitmap bitmap, CallbackInfoReturnable<BakedSheetGlyph> cir) {
        if (!this.ravex$hdAtlas) return;
        if (bitmap.isColored() != this.colored) {
            cir.setReturnValue(null);
            return;
        }

        int gw = bitmap.getPixelWidth();
        int gh = bitmap.getPixelHeight();
        if (gw <= 0 || gh <= 0) {
            cir.setReturnValue(null);
            return;
        }

        int pad = FontQualityUtility.GLYPH_ALIGN;
        int stepW = (gw + pad + 7) & ~7;
        int stepH = (gh + pad + 7) & ~7;

        if (this.ravex$curX + gw + pad > FontQualityUtility.ATLAS_SIZE) {
            this.ravex$curX = pad;
            this.ravex$curY += this.ravex$rowH;
            this.ravex$rowH = 0;
        }
        if (this.ravex$curY + gh + pad > FontQualityUtility.ATLAS_SIZE
            || this.ravex$curX + gw + pad > FontQualityUtility.ATLAS_SIZE) {
            cir.setReturnValue(null);
            return;
        }

        int px = this.ravex$curX;
        int py = this.ravex$curY;
        this.ravex$curX += stepW;
        if (stepH > this.ravex$rowH) {
            this.ravex$rowH = stepH;
        }

        bitmap.upload(px, py, this.getTexture());
        FontQualityUtility.generateMipmaps(this.getTexture());

        float invSize = 1.0f / (float) FontQualityUtility.ATLAS_SIZE;
        float uvPad = 1.0f;
        float oversample = Math.max(1.0f, bitmap.getOversample());
        float guiPad = uvPad / oversample;

        float u0 = (px - uvPad) * invSize;
        float u1 = (px + gw + uvPad) * invSize;
        float v0 = (py - uvPad) * invSize;
        float v1 = (py + gh + uvPad) * invSize;

        cir.setReturnValue(new BakedSheetGlyph(
            info,
            this.renderTypes,
            this.getTextureView(),
            u0, u1, v0, v1,
            bitmap.getLeft() - guiPad,
            bitmap.getRight() + guiPad,
            bitmap.getTop() - guiPad,
            bitmap.getBottom() + guiPad
        ));
    }

    @Override
    public void close() {
        if (this.textureView != null) {
            FontQualityUtility.unregisterSmoothView(this.textureView);
        }
        super.close();
    }
}
