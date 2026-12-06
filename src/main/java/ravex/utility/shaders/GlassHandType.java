package ravex.utility.shaders;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import ravex.RaveX;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.mixin.render.AccessorRenderSetup;
import ravex.mixin.render.AccessorRenderType;
import ravex.utility.render.KawaseBlur;

import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Frosted Acrylic Glass material RenderType for first-person hands & held items
 * in the Shaders module's "Glass" mode.
 *
 * Captures the live 3D scene via KawaseBlur right before GameRenderer.renderItemInHand,
 * exposes KawaseBlur's Acrylic texture as Sampler3, and keeps Sampler0 for alpha cutout
 * (1x1 white for bare hands, item atlas for held items).
 */
public final class GlassHandType {

    private static final Identifier GLASS_SHADER = Identifier.fromNamespaceAndPath("ravex", "core/ravex_glass_hand");
    private static final Identifier ACRYLIC_TEX_ID = Identifier.fromNamespaceAndPath("ravex", "hand_glass_acrylic");
    private static final Identifier WHITE_TEX_ID = Identifier.fromNamespaceAndPath("ravex", "hand_glass_white");

    private static volatile RenderPipeline glassPipeline;
    private static AcrylicBackdropTexture backdropTexture;
    private static boolean texturesRegistered;
    private static boolean failed;
    private static boolean frameReady;

    private static RenderType bareHandType;
    private static final Map<RenderType, RenderType> ITEM_CACHE = new IdentityHashMap<>();

    private GlassHandType() {}

    public static void prepareFrame() {
        frameReady = false;
        if (failed) return;
        if (!KawaseBlur.captureWorldNow()) return;
        if (!ensureTexturesRegistered()) return;
        backdropTexture.sync();
        frameReady = backdropTexture.hasValidView();
    }

    public static boolean isReady() {
        return frameReady && !failed && backdropTexture != null && backdropTexture.hasValidView();
    }

    public static RenderType bareHand(RenderType original) {
        if (!isReady()) return original;
        if (bareHandType == null) {
            try {
                RenderPipeline pipeline = glassPipeline();
                if (pipeline == null) return original;
                Supplier<GpuSampler> linear = () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
                RenderSetup setup = RenderSetup.builder(pipeline)
                    .withTexture("Sampler0", WHITE_TEX_ID, linear)
                    .withTexture("Sampler3", ACRYLIC_TEX_ID, linear)
                    .useOverlay()
                    .sortOnUpload()
                    .setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE)
                    .createRenderSetup();
                bareHandType = AccessorRenderType.invokeCreate("ravex_hand_glass_bare", setup);
            } catch (Throwable t) {
                RaveX.LOGGER.warn("[Shaders] Failed to create bare glass hand RenderType: {}", t.toString());
                failed = true;
                return original;
            }
        }
        return bareHandType;
    }

    @SuppressWarnings("unchecked")
    public static RenderType forItem(RenderType original) {
        if (original == null || !isReady()) return original;
        RenderType cached = ITEM_CACHE.get(original);
        if (cached != null) return cached;
        try {
            RenderPipeline pipeline = glassPipeline();
            if (pipeline == null) return original;
            RenderSetup setup = ((AccessorRenderType) original).ravex$getSetup();
            if (setup == null) return original;

            RenderSetup.RenderSetupBuilder builder = RenderSetup.builder(pipeline);
            Map<String, ?> textures = ((AccessorRenderSetup) (Object) setup).ravex$getTextures();
            boolean hasSampler0 = false;
            if (textures != null) {
                for (Map.Entry<String, ?> entry : textures.entrySet()) {
                    if (!"Sampler0".equals(entry.getKey())) continue;
                    Object binding = entry.getValue();
                    if (binding == null) continue;
                    Method locationMethod = binding.getClass().getMethod("location");
                    locationMethod.setAccessible(true);
                    Object location = locationMethod.invoke(binding);
                    if (location instanceof Identifier id) {
                        Supplier<GpuSampler> sampler = null;
                        try {
                            Method samplerMethod = binding.getClass().getMethod("sampler");
                            samplerMethod.setAccessible(true);
                            Object s = samplerMethod.invoke(binding);
                            if (s instanceof Supplier<?>) {
                                sampler = (Supplier<GpuSampler>) s;
                            }
                        } catch (Throwable ignored) {}
                        if (sampler != null) {
                            builder.withTexture("Sampler0", id, sampler);
                        } else {
                            builder.withTexture("Sampler0", id);
                        }
                        hasSampler0 = true;
                    }
                }
            }
            Supplier<GpuSampler> linear = () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            if (!hasSampler0) {
                builder.withTexture("Sampler0", WHITE_TEX_ID, linear);
            }
            builder.withTexture("Sampler3", ACRYLIC_TEX_ID, linear);
            builder.useOverlay().sortOnUpload();
            builder.setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE);

            RenderType type = AccessorRenderType.invokeCreate("ravex_item_glass", builder.createRenderSetup());
            ITEM_CACHE.put(original, type);
            return type;
        } catch (Throwable t) {
            RaveX.LOGGER.warn("[Shaders] Failed to create glass item RenderType: {}", t.toString());
            return original;
        }
    }

    private static boolean ensureTexturesRegistered() {
        if (texturesRegistered) return true;
        try {
            var texManager = MinecraftWrapper.getWrapper().getTextureManager();
            if (texManager == null) return false;

            NativeImage whiteImg = new NativeImage(1, 1, false);
            whiteImg.setPixel(0, 0, 0xFFFFFFFF);
            DynamicTexture whiteTex = new DynamicTexture(() -> "hand_glass_white", whiteImg);
            texManager.register(WHITE_TEX_ID, whiteTex);

            backdropTexture = new AcrylicBackdropTexture();
            texManager.register(ACRYLIC_TEX_ID, backdropTexture);

            texturesRegistered = true;
            return true;
        } catch (Throwable t) {
            RaveX.LOGGER.warn("[Shaders] Failed to register glass hand textures: {}", t.toString());
            failed = true;
            return false;
        }
    }

    private static RenderPipeline glassPipeline() {
        RenderPipeline p = glassPipeline;
        if (p != null) return p;
        synchronized (GlassHandType.class) {
            if (glassPipeline != null) return glassPipeline;
            try {
                RenderPipeline src = RenderPipelines.ENTITY_TRANSLUCENT;
                RenderPipeline.Builder b = RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath("ravex", "pipeline/hand_glass_acrylic"))
                    .withVertexShader(GLASS_SHADER)
                    .withFragmentShader(GLASS_SHADER)
                    .withDepthTestFunction(src.getDepthTestFunction())
                    .withPolygonMode(src.getPolygonMode())
                    .withCull(true)
                    .withColorWrite(src.isWriteColor(), src.isWriteAlpha())
                    .withDepthWrite(src.isWriteDepth())
                    .withColorLogic(src.getColorLogic())
                    .withVertexFormat(src.getVertexFormat(), src.getVertexFormatMode());
                src.getBlendFunction().ifPresent(b::withBlend);
                for (String sampler : src.getSamplers()) {
                    if ("Sampler2".equals(sampler)) continue;
                    b.withSampler(sampler);
                }
                b.withSampler("Sampler3");
                for (RenderPipeline.UniformDescription u : src.getUniforms()) {
                    if (u.textureFormat() != null) {
                        b.withUniform(u.name(), u.type(), u.textureFormat());
                    } else {
                        b.withUniform(u.name(), u.type());
                    }
                }
                glassPipeline = b.build();
                return glassPipeline;
            } catch (Throwable t) {
                RaveX.LOGGER.warn("[Shaders] Failed to build glass hand pipeline: {}", t.toString());
                failed = true;
                return null;
            }
        }
    }

    private static final class AcrylicBackdropTexture extends AbstractTexture {
        void sync() {
            this.texture = KawaseBlur.getAcrylicTexture();
            this.textureView = KawaseBlur.getAcrylicTextureView();
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }

        boolean hasValidView() {
            GpuTextureView view = KawaseBlur.getAcrylicTextureView();
            return view != null && !view.isClosed();
        }

        @Override
        public GpuTexture getTexture() {
            GpuTexture tex = KawaseBlur.getAcrylicTexture();
            this.texture = tex;
            return tex;
        }

        @Override
        public GpuTextureView getTextureView() {
            GpuTextureView view = KawaseBlur.getAcrylicTextureView();
            this.textureView = view;
            return view;
        }

        @Override
        public GpuSampler getSampler() {
            GpuSampler s = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            this.sampler = s;
            return s;
        }

        @Override
        public void close() {
            // Owned by KawaseBlur; do not close here
            this.texture = null;
            this.textureView = null;
        }
    }
}
