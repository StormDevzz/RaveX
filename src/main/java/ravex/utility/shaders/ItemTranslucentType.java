package ravex.utility.shaders;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.textures.GpuSampler;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import ravex.mixin.render.AccessorRenderSetup;
import ravex.mixin.render.AccessorRenderType;

import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;

// Unified culled translucent pipeline and RenderType cloner for first-person hands & held items.
// Uses entity.fsh (which checks texture.a < 0.1 BEFORE multiplying by vertexColor.a so items never
// disappear at low opacity) with backface culling enabled so both MainHand and OffHand (bare arm,
// 2D items, 3D block items like grass block, shields, and special models) render with uniform opacity.
public final class ItemTranslucentType {

    private static final Map<RenderType, RenderType> CACHE = new IdentityHashMap<>();
    private static final Map<RenderType, RenderType> REVERSE = new IdentityHashMap<>();
    private static volatile RenderPipeline handTranslucentPipeline;
    private static boolean warned;
    private static boolean loggedReady;

    private ItemTranslucentType() {}

    public static RenderPipeline handTranslucentPipeline() {
        RenderPipeline p = handTranslucentPipeline;
        if (p != null) return p;
        synchronized (ItemTranslucentType.class) {
            if (handTranslucentPipeline != null) return handTranslucentPipeline;
            try {
                RenderPipeline src = RenderPipelines.ENTITY_TRANSLUCENT;
                RenderPipeline.Builder b = RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath("ravex", "pipeline/hand_translucent_cull"))
                    .withVertexShader(src.getVertexShader())
                    .withFragmentShader(src.getFragmentShader())
                    .withDepthTestFunction(src.getDepthTestFunction())
                    .withPolygonMode(src.getPolygonMode())
                    .withCull(true)
                    .withColorWrite(src.isWriteColor(), src.isWriteAlpha())
                    .withDepthWrite(src.isWriteDepth())
                    .withColorLogic(src.getColorLogic())
                    .withVertexFormat(src.getVertexFormat(), src.getVertexFormatMode());
                src.getBlendFunction().ifPresent(b::withBlend);
                for (String sampler : src.getSamplers()) {
                    b.withSampler(sampler);
                }
                for (RenderPipeline.UniformDescription u : src.getUniforms()) {
                    if (u.textureFormat() != null) {
                        b.withUniform(u.name(), u.type(), u.textureFormat());
                    } else {
                        b.withUniform(u.name(), u.type());
                    }
                }
                for (String flag : src.getShaderDefines().flags()) {
                    b.withShaderDefine(flag);
                }
                for (Map.Entry<String, String> entry : src.getShaderDefines().values().entrySet()) {
                    String val = entry.getValue();
                    try {
                        b.withShaderDefine(entry.getKey(), Float.parseFloat(val));
                    } catch (NumberFormatException ignored) {
                        b.withShaderDefine(entry.getKey());
                    }
                }
                handTranslucentPipeline = b.build();
            } catch (Throwable t) {
                ravex.RaveX.LOGGER.warn("[Shaders] Failed to build culled hand translucent pipeline, falling back: {}", t.toString());
                handTranslucentPipeline = RenderPipelines.ENTITY_TRANSLUCENT;
            }
            return handTranslucentPipeline;
        }
    }

    public static RenderType original(RenderType current) {
        RenderType original = REVERSE.get(current);
        return original != null ? original : current;
    }

    @SuppressWarnings("unchecked")
    public static RenderType get(RenderType original) {
        if (original == null) return null;
        if (REVERSE.containsKey(original)) return original;
        RenderType cached = CACHE.get(original);
        if (cached != null) return cached;
        try {
            RenderSetup setup = ((AccessorRenderType) original).ravex$getSetup();
            if (setup == null) return original;
            RenderSetup.RenderSetupBuilder builder = RenderSetup.builder(handTranslucentPipeline());
            Map<String, ?> textures = ((AccessorRenderSetup) (Object) setup).ravex$getTextures();
            if (textures != null) {
                for (Map.Entry<String, ?> entry : textures.entrySet()) {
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
                            builder.withTexture(entry.getKey(), id, sampler);
                        } else {
                            builder.withTexture(entry.getKey(), id);
                        }
                    }
                }
            }
            builder.useLightmap().useOverlay().sortOnUpload();
            // keep outline support, otherwise foil (enchanted) items crash in OutlineBufferSource
            builder.setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE);
            RenderSetup translucent = builder.createRenderSetup();
            RenderType type = AccessorRenderType.invokeCreate("ravex_item_translucent", translucent);
            CACHE.put(original, type);
            REVERSE.put(type, original);
            if (!loggedReady) {
                loggedReady = true;
                ravex.RaveX.LOGGER.info("[Shaders] Translucent item clone ready");
            }
            return type;
        } catch (Throwable t) {
            if (!warned) {
                warned = true;
                ravex.RaveX.LOGGER.warn("[Shaders] Translucent item clone failed: {}", t.toString());
            }
            return original;
        }
    }
}
