package ravex.utility.render;

import com.mojang.blaze3d.opengl.GlSampler;
import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33C;

import java.util.OptionalDouble;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class FontQualityUtility {
    public static final int ATLAS_SIZE = 1024;
    public static final int MIP_LEVELS = 4;
    public static final int GLYPH_ALIGN = 8;
    private static final float LOD_BIAS = -0.45f;

    private static final Set<GpuTextureView> SMOOTH_VIEWS = ConcurrentHashMap.newKeySet();
    private static GpuSampler fontSampler;

    private FontQualityUtility() {}

    public static void registerSmoothView(GpuTextureView view) {
        if (view != null) {
            SMOOTH_VIEWS.add(view);
        }
    }

    public static void unregisterSmoothView(GpuTextureView view) {
        if (view != null) {
            SMOOTH_VIEWS.remove(view);
        }
    }

    public static boolean isSmoothView(GpuTextureView view) {
        return view != null && SMOOTH_VIEWS.contains(view);
    }

    public static GpuSampler getFontSampler() {
        if (fontSampler != null) {
            return fontSampler;
        }
        GpuDevice device = RenderSystem.getDevice();
        int aniso = Math.min(4, Math.max(1, device.getMaxSupportedAnisotropy()));
        GpuSampler sampler = device.createSampler(
            AddressMode.CLAMP_TO_EDGE,
            AddressMode.CLAMP_TO_EDGE,
            FilterMode.LINEAR,
            FilterMode.LINEAR,
            aniso,
            OptionalDouble.empty()
        );
        if (sampler instanceof GlSampler glSampler) {
            GL33C.glSamplerParameterf(glSampler.getId(), GL14.GL_TEXTURE_LOD_BIAS, LOD_BIAS);
        }
        fontSampler = sampler;
        return fontSampler;
    }

    public static void generateMipmaps(GpuTexture texture) {
        if (!(texture instanceof GlTexture glTex)) return;
        int glId = glTex.glId();
        if (glId <= 0) return;
        int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, glId);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
    }
}
