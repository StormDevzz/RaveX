package ravex.utility.shaders;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.mixin.render.AccessorRenderType;

import java.lang.reflect.Field;

// The bare hand samples the player skin, so a tint only multiplies it.
// Hand the model a white texel using the exact same culled translucent pipeline
// as held items so MainHand and OffHand have uniform opacity.
public final class FlatHandType {

    private static Identifier whiteId;
    private static RenderType flatType;
    private static boolean failed;

    private FlatHandType() {}

    public static RenderType flatten(RenderType original) {
        if (original == null || failed) return original;
        if (whiteId == null) {
            whiteId = registerWhite();
            if (whiteId == null) {
                failed = true;
                return original;
            }
        }
        if (flatType == null) {
            try {
                RenderSetup setup = RenderSetup.builder(ItemTranslucentType.handTranslucentPipeline())
                    .withTexture("Sampler0", whiteId)
                    .useLightmap()
                    .useOverlay()
                    .sortOnUpload()
                    .setOutline(RenderSetup.OutlineProperty.AFFECTS_OUTLINE)
                    .createRenderSetup();
                flatType = AccessorRenderType.invokeCreate("ravex_hand_flat_cull", setup);
            } catch (Throwable t) {
                flatType = RenderTypes.entityTranslucent(whiteId);
            }
        }
        return flatType;
    }

    private static Identifier registerWhite() {
        try {
            NativeImage img = new NativeImage(1, 1, false);
            img.setPixel(0, 0, 0xFFFFFFFF);
            DynamicTexture tex = new DynamicTexture(() -> "hand_flat_white", img);
            setLinearSampler(tex);
            Identifier id = Identifier.fromNamespaceAndPath("ravex", "hand_flat_white");
            MinecraftWrapper.getWrapper().getTextureManager().register(id, tex);
            return id;
        } catch (Throwable t) {
            return null;
        }
    }

    private static Field samplerField;

    private static void setLinearSampler(AbstractTexture tex) {
        try {
            if (samplerField == null) {
                for (Field f : AbstractTexture.class.getDeclaredFields()) {
                    if (GpuSampler.class.isAssignableFrom(f.getType())) {
                        samplerField = f;
                        samplerField.setAccessible(true);
                        break;
                    }
                }
            }
            if (samplerField != null) {
                samplerField.set(tex, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            }
        } catch (Throwable ignored) {}
    }
}
