package ravex.utility.render;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import ravex.mixin.render.AccessorRenderType;
import ravex.utility.misc.EntityUtility;
import ravex.utility.player.rotation.RotationUtility;

import java.util.function.Consumer;
import java.util.List;

public class Render3DUtility {
    private static final ByteBufferBuilder ALLOCATOR = new ByteBufferBuilder(512 * 1024);
    private static final ByteBufferBuilder FILL_ALLOCATOR = new ByteBufferBuilder(256 * 1024);
    private static final ByteBufferBuilder FILL_SOLID_DEPTH_ALLOCATOR = new ByteBufferBuilder(256 * 1024);
    private static final ByteBufferBuilder FILL_NODEPTH_ALLOCATOR = new ByteBufferBuilder(256 * 1024);
    private static final ByteBufferBuilder LINE_ALLOCATOR = new ByteBufferBuilder(256 * 1024);
    private static final ByteBufferBuilder LINE_NODEPTH_ALLOCATOR = new ByteBufferBuilder(256 * 1024);
    private static final ByteBufferBuilder LINE_ADDITIVE_ALLOCATOR = new ByteBufferBuilder(512 * 1024);
    private static final ByteBufferBuilder LINE_ADDITIVE_NODEPTH_ALLOCATOR = new ByteBufferBuilder(512 * 1024);
    private static final ByteBufferBuilder GLOW_ALLOCATOR = new ByteBufferBuilder(256 * 1024);
    private static final ByteBufferBuilder GLOW_NODEPTH_ALLOCATOR = new ByteBufferBuilder(256 * 1024);

    private static final RenderType FILL_TYPE = RenderTypes.debugFilledBox();
    private static final RenderType LINE_TYPE = RenderTypes.lines();

    private static RenderType FILL_SOLID_DEPTH;
    private static RenderType FILL_NO_DEPTH;
    private static RenderType LINE_NO_DEPTH;
    private static RenderType LINE_ADDITIVE;
    private static RenderType LINE_ADDITIVE_NO_DEPTH;
    private static RenderType GLOW_TYPE;
    private static RenderType GLOW_NO_DEPTH;
    private static RenderType SOULS_ADDITIVE;
    private static RenderType SQUARE_ESP_TYPE;
    private static Identifier SQUARE_ESP_TEX;
    private static long lastCustomTypeRetry = 0;

    private static final ByteBufferBuilder ESP_ALLOCATOR = new ByteBufferBuilder(256 * 1024);

    static {
        ensureCustomTypes();
    }

    public static void ensureCustomTypes() {
        if (FILL_SOLID_DEPTH != null && FILL_NO_DEPTH != null && LINE_NO_DEPTH != null && LINE_ADDITIVE != null && LINE_ADDITIVE_NO_DEPTH != null
                && GLOW_TYPE != null && GLOW_NO_DEPTH != null) return;
        long now = System.currentTimeMillis();
        if (now - lastCustomTypeRetry < 5000) return;
        lastCustomTypeRetry = now;
        if (FILL_SOLID_DEPTH == null) {
            try {
                FILL_SOLID_DEPTH = cloneWithOverride(RenderPipelines.DEBUG_FILLED_BOX, "ravex_fill_solid_depth",
                    b -> b.withDepthWrite(true).withCull(false));
            } catch (Exception ignored) {}
        }
        if (FILL_NO_DEPTH == null) {
            try {
                FILL_NO_DEPTH = buildNoDepthType(RenderPipelines.DEBUG_FILLED_BOX, "ravex_fill_nodepth");
            } catch (Exception ignored) {}
        }
        if (LINE_NO_DEPTH == null) {
            try {
                LINE_NO_DEPTH = buildNoDepthType(RenderPipelines.LINES, "ravex_line_nodepth");
            } catch (Exception ignored) {}
        }
        if (LINE_ADDITIVE == null) {
            try {
                LINE_ADDITIVE = buildAdditiveType(RenderPipelines.LINES, "ravex_line_additive");
            } catch (Exception ignored) {}
        }
        if (LINE_ADDITIVE_NO_DEPTH == null) {
            try {
                LINE_ADDITIVE_NO_DEPTH = buildAdditiveNoDepthType(RenderPipelines.LINES, "ravex_line_additive_nodepth");
            } catch (Exception ignored) {}
        }
        if (GLOW_TYPE == null) {
            try {
                GLOW_TYPE = cloneWithOverride(RenderPipelines.DEBUG_FILLED_BOX, "ravex_glow_additive",
                    b -> b.withBlend(BlendFunction.ADDITIVE).withCull(false));
            } catch (Exception ignored) {}
        }
        if (GLOW_NO_DEPTH == null) {
            try {
                GLOW_NO_DEPTH = cloneWithOverride(RenderPipelines.DEBUG_FILLED_BOX, "ravex_glow_additive_nodepth",
                    b -> b.withBlend(BlendFunction.ADDITIVE).withCull(false)
                          .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                          .withDepthWrite(false));
            } catch (Exception ignored) {}
        }
    }

    private static RenderType buildAdditiveNoDepthType(RenderPipeline source, String name) {
        return cloneWithOverride(source, name,
            b -> b.withBlend(BlendFunction.ADDITIVE)
                  .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                  .withDepthWrite(false));
    }

    private static boolean hasNoDepth() {
        ensureCustomTypes();
        return FILL_NO_DEPTH != null && LINE_NO_DEPTH != null;
    }

    public static RenderType getNoDepthLinesType() {
        ensureCustomTypes();
        return LINE_NO_DEPTH != null ? LINE_NO_DEPTH : RenderTypes.lines();
    }

    private static RenderType buildNoDepthType(RenderPipeline source, String name) {
        return cloneWithOverride(source, name,
            b -> b.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false));
    }

    private static RenderType buildAdditiveType(RenderPipeline source, String name) {
        return cloneWithOverride(source, name,
            b -> b.withBlend(BlendFunction.ADDITIVE));
    }

    private static RenderType getSquareESPType(Identifier tex) {
        if (SQUARE_ESP_TYPE != null && SQUARE_ESP_TEX == tex) return SQUARE_ESP_TYPE;
        try {
            RenderPipeline source = RenderPipelines.ENTITY_TRANSLUCENT;
            RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(Identifier.withDefaultNamespace("ravex_square_esp"))
                .withVertexShader(source.getVertexShader())
                .withFragmentShader(source.getFragmentShader())
                .withVertexFormat(source.getVertexFormat(), source.getVertexFormatMode())
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false)
                .withCull(false)
                .withBlend(BlendFunction.ADDITIVE)
                .withDepthBias(source.getDepthBiasScaleFactor(), source.getDepthBiasConstant())
                .withPolygonMode(source.getPolygonMode())
                .withColorLogic(source.getColorLogic())
                .withColorWrite(source.isWriteColor(), source.isWriteAlpha());
            source.getBlendFunction().ifPresentOrElse(
                b -> {},
                () -> builder.withoutBlend()
            );
            for (String s : source.getSamplers()) {
                builder.withSampler(s);
            }
            for (RenderPipeline.UniformDescription u : source.getUniforms()) {
                builder.withUniform(u.name(), u.type());
            }
            RenderPipeline built = builder.build();
            RenderSetup setup = RenderSetup.builder(built)
                .withTexture("Sampler0", tex)
                .useLightmap()
                .useOverlay()
                .sortOnUpload()
                .createRenderSetup();
            SQUARE_ESP_TYPE = AccessorRenderType.invokeCreate("ravex_square_esp", setup);
            SQUARE_ESP_TEX = tex;
        } catch (Exception e) {
            SQUARE_ESP_TYPE = RenderTypes.entityTranslucent(tex);
            SQUARE_ESP_TEX = tex;
        }
        return SQUARE_ESP_TYPE;
    }

    private static RenderType cloneWithOverride(RenderPipeline source, String name,
                                                  java.util.function.Consumer<RenderPipeline.Builder> overrider) {
        Identifier id = Identifier.withDefaultNamespace(name);
        RenderPipeline.Builder builder = RenderPipeline.builder()
            .withLocation(id)
            .withVertexShader(source.getVertexShader())
            .withFragmentShader(source.getFragmentShader())
            .withVertexFormat(source.getVertexFormat(), source.getVertexFormatMode())
            .withDepthTestFunction(source.getDepthTestFunction())
            .withDepthWrite(source.isWriteDepth())
            .withCull(source.isCull())
            .withDepthBias(source.getDepthBiasScaleFactor(), source.getDepthBiasConstant())
            .withPolygonMode(source.getPolygonMode())
            .withColorLogic(source.getColorLogic())
            .withColorWrite(source.isWriteColor(), source.isWriteAlpha());

        source.getBlendFunction().ifPresentOrElse(
            b -> builder.withBlend(b),
            () -> builder.withoutBlend()
        );

        for (String s : source.getSamplers()) {
            builder.withSampler(s);
        }
        for (RenderPipeline.UniformDescription u : source.getUniforms()) {
            builder.withUniform(u.name(), u.type());
        }

        overrider.accept(builder);

        RenderPipeline newPipe = builder.build();
        RenderSetup setup = RenderSetup.builder(newPipe).createRenderSetup();
        return AccessorRenderType.invokeCreate(name, setup);
    }





    private static BufferBuilder fillBuilder;
    private static BufferBuilder fillSolidDepthBuilder;
    private static BufferBuilder fillNoDepthBuilder;
    private static BufferBuilder lineBuilder;
    private static BufferBuilder lineNoDepthBuilder;
    private static BufferBuilder lineAdditiveBuilder;
    private static BufferBuilder lineAdditiveNoDepthBuilder;
    private static BufferBuilder glowBuilder;
    private static BufferBuilder glowNoDepthBuilder;

    private static boolean fillUsed = false;
    private static boolean fillSolidDepthUsed = false;
    private static boolean fillNoDepthUsed = false;
    private static boolean lineUsed = false;
    private static boolean lineNoDepthUsed = false;
    private static boolean lineAdditiveUsed = false;
    private static boolean lineAdditiveNoDepthUsed = false;
    private static boolean glowUsed = false;
    private static boolean glowNoDepthUsed = false;

    public static void beginFrame() {
        ensureCustomTypes();
        FILL_ALLOCATOR.clear();
        fillBuilder = new BufferBuilder(FILL_ALLOCATOR, FILL_TYPE.mode(), FILL_TYPE.format());
        if (FILL_SOLID_DEPTH != null) {
            FILL_SOLID_DEPTH_ALLOCATOR.clear();
            fillSolidDepthBuilder = new BufferBuilder(FILL_SOLID_DEPTH_ALLOCATOR, FILL_SOLID_DEPTH.mode(), FILL_SOLID_DEPTH.format());
        }
        if (FILL_NO_DEPTH != null) {
            FILL_NODEPTH_ALLOCATOR.clear();
            fillNoDepthBuilder = new BufferBuilder(FILL_NODEPTH_ALLOCATOR, FILL_NO_DEPTH.mode(), FILL_NO_DEPTH.format());
        }
        LINE_ALLOCATOR.clear();
        lineBuilder = new BufferBuilder(LINE_ALLOCATOR, LINE_TYPE.mode(), LINE_TYPE.format());
        if (LINE_NO_DEPTH != null) {
            LINE_NODEPTH_ALLOCATOR.clear();
            lineNoDepthBuilder = new BufferBuilder(LINE_NODEPTH_ALLOCATOR, LINE_NO_DEPTH.mode(), LINE_NO_DEPTH.format());
        }
        if (LINE_ADDITIVE != null) {
            LINE_ADDITIVE_ALLOCATOR.clear();
            lineAdditiveBuilder = new BufferBuilder(LINE_ADDITIVE_ALLOCATOR, LINE_ADDITIVE.mode(), LINE_ADDITIVE.format());
        }
        if (LINE_ADDITIVE_NO_DEPTH != null) {
            LINE_ADDITIVE_NODEPTH_ALLOCATOR.clear();
            lineAdditiveNoDepthBuilder = new BufferBuilder(LINE_ADDITIVE_NODEPTH_ALLOCATOR, LINE_ADDITIVE_NO_DEPTH.mode(), LINE_ADDITIVE_NO_DEPTH.format());
        }
        if (GLOW_TYPE != null) {
            GLOW_ALLOCATOR.clear();
            glowBuilder = new BufferBuilder(GLOW_ALLOCATOR, GLOW_TYPE.mode(), GLOW_TYPE.format());
        }
        if (GLOW_NO_DEPTH != null) {
            GLOW_NODEPTH_ALLOCATOR.clear();
            glowNoDepthBuilder = new BufferBuilder(GLOW_NODEPTH_ALLOCATOR, GLOW_NO_DEPTH.mode(), GLOW_NO_DEPTH.format());
        }
        fillUsed = fillSolidDepthUsed = fillNoDepthUsed = lineUsed = lineNoDepthUsed = lineAdditiveUsed = lineAdditiveNoDepthUsed = false;
        glowUsed = glowNoDepthUsed = false;
    }

    public static void endFrame() {
        if (fillSolidDepthBuilder != null && fillSolidDepthUsed) {
            MeshData mesh = fillSolidDepthBuilder.buildOrThrow();
            FILL_SOLID_DEPTH.draw(mesh);
        }
        fillSolidDepthBuilder = null;
        if (fillBuilder != null && fillUsed) {
            MeshData mesh = fillBuilder.buildOrThrow();
            FILL_TYPE.draw(mesh);
        }
        fillBuilder = null;
        if (fillNoDepthBuilder != null && fillNoDepthUsed) {
            MeshData mesh = fillNoDepthBuilder.buildOrThrow();
            FILL_NO_DEPTH.draw(mesh);
        }
        fillNoDepthBuilder = null;
        if (lineBuilder != null && lineUsed) {
            MeshData mesh = lineBuilder.buildOrThrow();
            LINE_TYPE.draw(mesh);
        }
        lineBuilder = null;
        if (lineNoDepthBuilder != null && lineNoDepthUsed) {
            MeshData mesh = lineNoDepthBuilder.buildOrThrow();
            LINE_NO_DEPTH.draw(mesh);
        }
        lineNoDepthBuilder = null;
        if (lineAdditiveBuilder != null && lineAdditiveUsed) {
            MeshData mesh = lineAdditiveBuilder.buildOrThrow();
            LINE_ADDITIVE.draw(mesh);
        }
        lineAdditiveBuilder = null;
        if (lineAdditiveNoDepthBuilder != null && lineAdditiveNoDepthUsed) {
            MeshData mesh = lineAdditiveNoDepthBuilder.buildOrThrow();
            LINE_ADDITIVE_NO_DEPTH.draw(mesh);
        }
        lineAdditiveNoDepthBuilder = null;
        if (glowBuilder != null && glowUsed) {
            MeshData mesh = glowBuilder.buildOrThrow();
            GLOW_TYPE.draw(mesh);
        }
        glowBuilder = null;
        if (glowNoDepthBuilder != null && glowNoDepthUsed) {
            MeshData mesh = glowNoDepthBuilder.buildOrThrow();
            GLOW_NO_DEPTH.draw(mesh);
        }
        glowNoDepthBuilder = null;
    }




    public static void batchFilledBox(Matrix4f matrix, double size, float r, float g, float b, float a) {
        batchFilledBox(matrix, size, r, g, b, a, false);
    }

    public static void batchFilledBox(Matrix4f matrix, double size, float r, float g, float b, float a, boolean throughWalls) {
        BufferBuilder buf;
        if (throughWalls && fillNoDepthBuilder != null) {
            buf = fillNoDepthBuilder;
            fillNoDepthUsed = true;
        } else {
            buf = fillBuilder;
            fillUsed = true;
        }
        BlockRendererUtility.renderFilledBoxQuads(buf, matrix, size, r, g, b, a);
    }

    public static void batchBox(Matrix4f matrix, float minX, float minY, float minZ, float maxX, float maxY, float maxZ, float r, float g, float b, float a, boolean throughWalls) {
        BufferBuilder buf;
        if (throughWalls && fillNoDepthBuilder != null) {
            buf = fillNoDepthBuilder;
            fillNoDepthUsed = true;
        } else {
            buf = fillBuilder;
            fillUsed = true;
        }
        if (buf == null) return;
        int ir = (int)(r * 255);
        int ig = (int)(g * 255);
        int ib = (int)(b * 255);
        int ia = (int)(a * 255);
        BlockRendererUtility.renderSolidBox(buf, matrix, minX, minY, minZ, maxX, maxY, maxZ, ir, ig, ib, ia);
    }

    public static void batchBoxWireframe(Matrix4f matrix, float minX, float minY, float minZ, float maxX, float maxY, float maxZ, float r, float g, float b, float a, float lineWidth, boolean throughWalls) {
        BufferBuilder buf;
        if (throughWalls && lineNoDepthBuilder != null) {
            buf = lineNoDepthBuilder;
            lineNoDepthUsed = true;
        } else {
            buf = lineBuilder;
            lineUsed = true;
        }
        if (buf == null) return;
        int ir = (int)(r * 255);
        int ig = (int)(g * 255);
        int ib = (int)(b * 255);
        int ia = (int)(a * 255);
        BlockRendererUtility.renderBoxWireframe(buf, matrix, minX, minY, minZ, maxX, maxY, maxZ, ir, ig, ib, ia, lineWidth);
    }

    public static void batchFlatBandQuad(Matrix4f matrix,
            float x1, float y1, float z1, float x2, float y2, float z2,
            float x3, float y3, float z3, float x4, float y4, float z4,
            float r, float g, float b, float a) {
        if (fillBuilder == null) return;
        fillUsed = true;
        int ir = (int) (r * 255f);
        int ig = (int) (g * 255f);
        int ib = (int) (b * 255f);
        int ia = (int) (a * 255f);
        BlockRendererUtility.renderFlatBandQuad(fillBuilder, matrix,
            x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4, ir, ig, ib, ia);
    }

    public static void batchSolidFlatBandQuad(Matrix4f matrix,
            float x1, float y1, float z1, float x2, float y2, float z2,
            float x3, float y3, float z3, float x4, float y4, float z4,
            float r, float g, float b, float a) {
        BufferBuilder target = fillSolidDepthBuilder != null ? fillSolidDepthBuilder : fillBuilder;
        if (target == null) return;
        if (target == fillSolidDepthBuilder) fillSolidDepthUsed = true;
        else fillUsed = true;
        int ir = (int) (r * 255f);
        int ig = (int) (g * 255f);
        int ib = (int) (b * 255f);
        int ia = (int) (a * 255f);
        BlockRendererUtility.renderFlatBandQuad(target, matrix,
            x1, y1, z1, x2, y2, z2, x3, y3, z3, x4, y4, z4, ir, ig, ib, ia);
    }

    public static void batchWireframe(Matrix4f matrix, double size, float r, float g, float b, float a) {
        batchWireframe(matrix, size, r, g, b, a, 1.0f, false);
    }

    public static void batchWireframe(Matrix4f matrix, double size, float r, float g, float b, float a, float lineWidth) {
        batchWireframe(matrix, size, r, g, b, a, lineWidth, false);
    }

    public static void batchWireframe(Matrix4f matrix, double size, float r, float g, float b, float a, float lineWidth, boolean throughWalls) {
        if (lineWidth > 1.0f) {
            BufferBuilder buf;
            if (throughWalls && fillNoDepthBuilder != null) {
                buf = fillNoDepthBuilder;
                fillNoDepthUsed = true;
            } else {
                buf = fillBuilder;
                fillUsed = true;
            }
            BlockRendererUtility.renderThickWireframe(buf, matrix, size, r, g, b, a, lineWidth);
        } else {
            BufferBuilder buf;
            if (throughWalls && lineNoDepthBuilder != null) {
                buf = lineNoDepthBuilder;
                lineNoDepthUsed = true;
            } else {
                buf = lineBuilder;
                lineUsed = true;
            }
            BlockRendererUtility.renderWireframe(buf, matrix, size, r, g, b, a, lineWidth);
        }
    }

    public static void batchAxisLine(Matrix4f matrix, float x1, float y1, float z1, float x2, float y2, float z2, float thickness, float r, float g, float b, float a) {
        batchAxisLine(matrix, x1, y1, z1, x2, y2, z2, thickness, r, g, b, a, false);
    }

    public static void batchAxisLine(Matrix4f matrix, float x1, float y1, float z1, float x2, float y2, float z2, float thickness, float r, float g, float b, float a, boolean throughWalls) {
        float h = thickness * 0.5f;
        float minX, maxX, minY, maxY, minZ, maxZ;
        float dx = Math.abs(x2 - x1), dy = Math.abs(y2 - y1), dz = Math.abs(z2 - z1);
        if (dx >= dy && dx >= dz) {
            minX = Math.min(x1, x2);
            maxX = Math.max(x1, x2);
            minY = Math.min(y1, y2) - h;  maxY = Math.max(y1, y2) + h;
            minZ = Math.min(z1, z2) - h;  maxZ = Math.max(z1, z2) + h;
        } else if (dy >= dz) {
            minX = Math.min(x1, x2) - h;  maxX = Math.max(x1, x2) + h;
            minY = Math.min(y1, y2);
            maxY = Math.max(y1, y2);
            minZ = Math.min(z1, z2) - h;  maxZ = Math.max(z1, z2) + h;
        } else {
            minX = Math.min(x1, x2) - h;  maxX = Math.max(x1, x2) + h;
            minY = Math.min(y1, y2) - h;  maxY = Math.max(y1, y2) + h;
            minZ = Math.min(z1, z2);
            maxZ = Math.max(z1, z2);
        }
        int ir = (int)(r * 255);
        int ig = (int)(g * 255);
        int ib = (int)(b * 255);
        int ia = (int)(a * 255);
        BufferBuilder buf;
        if (throughWalls && fillNoDepthBuilder != null) {
            buf = fillNoDepthBuilder;
            fillNoDepthUsed = true;
        } else {
            buf = fillBuilder;
            fillUsed = true;
        }
        BlockRendererUtility.renderSolidBox(buf, matrix, minX, minY, minZ, maxX, maxY, maxZ, ir, ig, ib, ia);
    }

    public static void batchLineStrip(Matrix4f matrix, List<org.joml.Vector3f> points, float r, float g, float b, float a, float lineWidth) {
        batchLineStrip(matrix, points, r, g, b, a, lineWidth, false);
    }

    public static void batchLineStrip(Matrix4f matrix, List<org.joml.Vector3f> points, float r, float g, float b, float a, float lineWidth, boolean throughWalls) {
        if (points.size() < 2) return;
        BufferBuilder buf;
        if (throughWalls && lineNoDepthBuilder != null) {
            buf = lineNoDepthBuilder;
            lineNoDepthUsed = true;
        } else {
            buf = lineBuilder;
            lineUsed = true;
        }
        int ir = (int)(r * 255);
        int ig = (int)(g * 255);
        int ib = (int)(b * 255);
        int ia = (int)(a * 255);
        for (int i = 1; i < points.size(); i++) {
            org.joml.Vector3f p1 = points.get(i - 1);
            org.joml.Vector3f p2 = points.get(i);
            BlockRendererUtility.renderLine3D(buf, matrix,
                p1.x, p1.y, p1.z,
                p2.x, p2.y, p2.z,
                ir, ig, ib, ia, lineWidth);
        }
    }

    public static void batchLineAdditive(Matrix4f matrix, List<org.joml.Vector3f> points, float r, float g, float b, float a, float lineWidth) {
        batchLineAdditive(matrix, points, r, g, b, a, lineWidth, false);
    }

    public static void batchLineAdditive(Matrix4f matrix, List<org.joml.Vector3f> points, float r, float g, float b, float a, float lineWidth, boolean throughWalls) {
        if (points.size() < 2) return;
        BufferBuilder buf;
        if (throughWalls && lineAdditiveNoDepthBuilder != null) {
            buf = lineAdditiveNoDepthBuilder;
            lineAdditiveNoDepthUsed = true;
        } else if (lineAdditiveBuilder != null) {
            buf = lineAdditiveBuilder;
            lineAdditiveUsed = true;
        } else {
            return;
        }
        int ir = (int)(r * 255);
        int ig = (int)(g * 255);
        int ib = (int)(b * 255);
        int ia = (int)(a * 255);
        for (int i = 1; i < points.size(); i++) {
            org.joml.Vector3f p1 = points.get(i - 1);
            org.joml.Vector3f p2 = points.get(i);
            BlockRendererUtility.renderLine3D(buf, matrix,
                p1.x, p1.y, p1.z,
                p2.x, p2.y, p2.z,
                ir, ig, ib, ia, lineWidth);
        }
    }




    // camera facing ribbon with an alpha gradient across its width, this is a real
    // glow halo instead of a thicker line. Coordinates are camera relative, so the
    // camera sits at the origin of this space.
    public static void batchGlowRibbon(Matrix4f matrix, float x1, float y1, float z1, float x2, float y2, float z2,
                                       float r, float g, float b, float a, float width, boolean throughWalls) {
        BufferBuilder buf;
        if (throughWalls && glowNoDepthBuilder != null) {
            buf = glowNoDepthBuilder;
            glowNoDepthUsed = true;
        } else if (glowBuilder != null) {
            buf = glowBuilder;
            glowUsed = true;
        } else {
            return;
        }

        float dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
        float mx = (x1 + x2) * 0.5f, my = (y1 + y2) * 0.5f, mz = (z1 + z2) * 0.5f;
        float ex = -mx, ey = -my, ez = -mz;
        float rx = dy * ez - dz * ey;
        float ry = dz * ex - dx * ez;
        float rz = dx * ey - dy * ex;
        float len = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        if (len < 1e-5f) return;
        rx /= len;
        ry /= len;
        rz /= len;

        float hw = Math.max(0.012f, width);
        float[] offsets = {-hw, -hw * 0.42f, 0f, hw * 0.42f, hw};
        float[] alphas = {0f, 0.30f, 1f, 0.30f, 0f};
        int ir = (int) (r * 255);
        int ig = (int) (g * 255);
        int ib = (int) (b * 255);

        for (int i = 0; i < offsets.length - 1; i++) {
            float o1 = offsets[i];
            float o2 = offsets[i + 1];
            int a1 = (int) (a * alphas[i] * 255);
            int a2 = (int) (a * alphas[i + 1] * 255);

            float ax1 = x1 + rx * o1, ay1 = y1 + ry * o1, az1 = z1 + rz * o1;
            float bx1 = x2 + rx * o1, by1 = y2 + ry * o1, bz1 = z2 + rz * o1;
            float bx2 = x2 + rx * o2, by2 = y2 + ry * o2, bz2 = z2 + rz * o2;
            float ax2 = x1 + rx * o2, ay2 = y1 + ry * o2, az2 = z1 + rz * o2;

            buf.addVertex(matrix, ax1, ay1, az1).setColor(ir, ig, ib, a1);
            buf.addVertex(matrix, bx1, by1, bz1).setColor(ir, ig, ib, a1);
            buf.addVertex(matrix, bx2, by2, bz2).setColor(ir, ig, ib, a2);
            buf.addVertex(matrix, ax2, ay2, az2).setColor(ir, ig, ib, a2);
        }
    }
    public static void renderFlatRingBand(Matrix4f matrix, double cx, double cy, double cz,
            float rInner, float rOuter, int segs, int[] innerColors, int[] outerColors) {
        if (segs < 3 || rOuter <= 0.001f || rInner < 0f) return;
        if (innerColors == null || outerColors == null || innerColors.length < segs + 1 || outerColors.length < segs + 1) return;
        if (rInner > rOuter) return;
        RenderType type = FILL_TYPE;
        BufferBuilder builder = new BufferBuilder(ALLOCATOR, type.mode(), type.format());
        BlockRendererUtility.renderFlatRingBand(builder, matrix, cx, cy, cz, rInner, rOuter, segs, innerColors, outerColors);
        MeshData mesh = builder.buildOrThrow();
        type.draw(mesh);
    }

    public static void renderFilledBox(Matrix4f matrix, double size, float r, float g, float b, float a) {
        renderFilledBox(matrix, size, r, g, b, a, false);
    }

    public static void renderFilledBox(Matrix4f matrix, double size, float r, float g, float b, float a, boolean throughWalls) {
        RenderType type = (throughWalls && hasNoDepth()) ? FILL_NO_DEPTH : FILL_TYPE;
        BufferBuilder builder = new BufferBuilder(ALLOCATOR, type.mode(), type.format());
        BlockRendererUtility.renderFilledBoxQuads(builder, matrix, size, r, g, b, a);
        MeshData mesh = builder.buildOrThrow();
        type.draw(mesh);
    }

    public static void renderWireframe(Matrix4f matrix, double size, float r, float g, float b, float a) {
        renderWireframe(matrix, size, r, g, b, a, 1.0f, false);
    }

    public static void renderWireframe(Matrix4f matrix, double size, float r, float g, float b, float a, float lineWidth) {
        renderWireframe(matrix, size, r, g, b, a, lineWidth, false);
    }

    public static void renderWireframe(Matrix4f matrix, double size, float r, float g, float b, float a, float lineWidth, boolean throughWalls) {
        RenderType type = (throughWalls && hasNoDepth()) ? LINE_NO_DEPTH : LINE_TYPE;
        if (lineWidth > 1.0f) {
            BufferBuilder builder = new BufferBuilder(ALLOCATOR, type.mode(), type.format());
            BlockRendererUtility.renderThickWireframe(builder, matrix, size, r, g, b, a, lineWidth);
            MeshData mesh = builder.buildOrThrow();
            type.draw(mesh);
        } else {
            BufferBuilder builder = new BufferBuilder(ALLOCATOR, type.mode(), type.format());
            BlockRendererUtility.renderWireframe(builder, matrix, size, r, g, b, a, lineWidth);
            MeshData mesh = builder.buildOrThrow();
            type.draw(mesh);
        }
    }

    public static void renderAxisLine(Matrix4f matrix, float x1, float y1, float z1, float x2, float y2, float z2, float thickness, float r, float g, float b, float a) {
        renderAxisLine(matrix, x1, y1, z1, x2, y2, z2, thickness, r, g, b, a, false);
    }

    public static void renderAxisLine(Matrix4f matrix, float x1, float y1, float z1, float x2, float y2, float z2, float thickness, float r, float g, float b, float a, boolean throughWalls) {
        float h = thickness * 0.5f;
        float minX, maxX, minY, maxY, minZ, maxZ;
        float dx = Math.abs(x2 - x1), dy = Math.abs(y2 - y1), dz = Math.abs(z2 - z1);
        if (dx >= dy && dx >= dz) {
            minX = Math.min(x1, x2);
            maxX = Math.max(x1, x2);
            minY = Math.min(y1, y2) - h;  maxY = Math.max(y1, y2) + h;
            minZ = Math.min(z1, z2) - h;  maxZ = Math.max(z1, z2) + h;
        } else if (dy >= dz) {
            minX = Math.min(x1, x2) - h;  maxX = Math.max(x1, x2) + h;
            minY = Math.min(y1, y2);
            maxY = Math.max(y1, y2);
            minZ = Math.min(z1, z2) - h;  maxZ = Math.max(z1, z2) + h;
        } else {
            minX = Math.min(x1, x2) - h;  maxX = Math.max(x1, x2) + h;
            minY = Math.min(y1, y2) - h;  maxY = Math.max(y1, y2) + h;
            minZ = Math.min(z1, z2);
            maxZ = Math.max(z1, z2);
        }
        int ir = (int)(r * 255);
        int ig = (int)(g * 255);
        int ib = (int)(b * 255);
        int ia = (int)(a * 255);
        RenderType type = (throughWalls && hasNoDepth()) ? FILL_NO_DEPTH : FILL_TYPE;
        BufferBuilder builder = new BufferBuilder(ALLOCATOR, type.mode(), type.format());
        BlockRendererUtility.renderSolidBox(builder, matrix, minX, minY, minZ, maxX, maxY, maxZ, ir, ig, ib, ia);
        MeshData mesh = builder.buildOrThrow();
        type.draw(mesh);
    }

    public static void renderLineStrip(Matrix4f matrix, List<org.joml.Vector3f> points, float r, float g, float b, float a, float lineWidth) {
        if (points.size() < 2) return;
        BufferBuilder builder = new BufferBuilder(ALLOCATOR, LINE_TYPE.mode(), LINE_TYPE.format());
        int ir = (int)(r * 255);
        int ig = (int)(g * 255);
        int ib = (int)(b * 255);
        int ia = (int)(a * 255);
        for (int i = 1; i < points.size(); i++) {
            org.joml.Vector3f p1 = points.get(i - 1);
            org.joml.Vector3f p2 = points.get(i);
            BlockRendererUtility.renderLine3D(builder, matrix,
                p1.x, p1.y, p1.z,
                p2.x, p2.y, p2.z,
                ir, ig, ib, ia, lineWidth);
        }
        MeshData mesh = builder.buildOrThrow();
        LINE_TYPE.draw(mesh);
    }
    public static void renderRaveXESP(Matrix4f modelViewMatrix, Camera camera, Entity target, int color, float scanProgress, float rotation, float tickDelta) {
        renderRaveXESP(modelViewMatrix, camera, target, color, scanProgress, rotation, tickDelta, 1.0f);
    }

    public static void renderRaveXESP(Matrix4f modelViewMatrix, Camera camera, Entity target, int color, float scanProgress, float rotation, float tickDelta, float appear) {
        float clampedAppear = Math.max(0f, Math.min(1f, appear));
        if (clampedAppear <= 0.01f) return;
        double tPosX = target.xo + (target.getX() - target.xo) * tickDelta - camera.position().x;
        double tPosY = target.yo + (target.getY() - target.yo) * tickDelta - camera.position().y;
        double tPosZ = target.zo + (target.getZ() - target.zo) * tickDelta - camera.position().z;

        float height = target.getBbHeight();
        float width = target.getBbWidth();

        RenderType renderType = RenderTypes.entityTranslucent(TextureLoaderUtility.getCircleWhiteTexture());
        RenderType lineType = RenderTypes.lines();

        int overlay = OverlayTexture.NO_OVERLAY;
        int light = 0xF000F0;

        double progress = scanProgress % 2.0;
        if (progress > 1.0) {
            progress = 2.0 - progress;
        }

        double ringY = tPosY + progress * height;
        float alphaFade = (0.3f + 0.7f * (float) Math.sin(progress * Math.PI)) * clampedAppear;
        if (alphaFade > 0.01f) {
            Matrix4f matrix = new Matrix4f(modelViewMatrix);
            matrix.translate((float) tPosX, (float) ringY, (float) tPosZ);

            RotationUtility.rotateY(matrix, rotation);

            float appearScale = 0.65f + 0.35f * clampedAppear;
            float radius = width * (1.1f + 0.12f * (float) Math.sin(rotation * 0.05)) * appearScale;

            ESP_ALLOCATOR.clear();
            BufferBuilder builder = new BufferBuilder(ESP_ALLOCATOR, renderType.mode(), renderType.format());
            int colDisk = ColorUtility.applyAlpha(color, alphaFade * 0.22f);
            builder.addVertex(matrix, -radius, 0.0f, -radius).setColor(colDisk).setUv(0.0f, 0.0f).setOverlay(overlay).setLight(light).setNormal(0, 1, 0);
            builder.addVertex(matrix, -radius, 0.0f, radius).setColor(colDisk).setUv(0.0f, 1.0f).setOverlay(overlay).setLight(light).setNormal(0, 1, 0);
            builder.addVertex(matrix, radius, 0.0f, radius).setColor(colDisk).setUv(1.0f, 1.0f).setOverlay(overlay).setLight(light).setNormal(0, 1, 0);
            builder.addVertex(matrix, radius, 0.0f, -radius).setColor(colDisk).setUv(1.0f, 0.0f).setOverlay(overlay).setLight(light).setNormal(0, 1, 0);
            renderType.draw(builder.buildOrThrow());

            ESP_ALLOCATOR.clear();
            BufferBuilder lineBuilder = new BufferBuilder(ESP_ALLOCATOR, lineType.mode(), lineType.format());
            int colLine = ColorUtility.applyAlpha(color, alphaFade * 0.85f);
            int ir = ColorUtility.getRed(colLine);
            int ig = ColorUtility.getGreen(colLine);
            int ib = ColorUtility.getBlue(colLine);
            int ia = ColorUtility.getAlpha(colLine);

            int segments = 24;
            float step = (float) (2 * Math.PI / segments);
            for (int s = 0; s < segments; s++) {
                float theta1 = s * step;
                float theta2 = (s + 1) * step;

                float x1 = (float) Math.cos(theta1) * radius;
                float z1 = (float) Math.sin(theta1) * radius;
                float x2 = (float) Math.cos(theta2) * radius;
                float z2 = (float) Math.sin(theta2) * radius;

                lineBuilder.addVertex(matrix, x1, 0.0f, z1).setColor(ir, ig, ib, ia).setNormal(x2 - x1, 0, z2 - z1).setLineWidth(3.5f);
                lineBuilder.addVertex(matrix, x2, 0.0f, z2).setColor(ir, ig, ib, ia).setNormal(x2 - x1, 0, z2 - z1).setLineWidth(3.5f);
            }
            lineType.draw(lineBuilder.buildOrThrow());
        }
    }

    public static void renderSoulsESP(Matrix4f modelViewMatrix, Camera camera, Entity target, int color, int length, int factor, float shaking, float amplitude, float tickDelta) {
        double tPosX = target.xo + (target.getX() - target.xo) * tickDelta - camera.position().x;
        double tPosY = target.yo + (target.getY() - target.yo) * tickDelta - camera.position().y;
        double tPosZ = target.zo + (target.getZ() - target.zo) * tickDelta - camera.position().z;

        float iAge = target.tickCount + tickDelta;

        RenderType renderType = SOULS_ADDITIVE;
        if (renderType == null) return;

        ESP_ALLOCATOR.clear();
        BufferBuilder builder = new BufferBuilder(ESP_ALLOCATOR, renderType.mode(), renderType.format());

        int irBase = ColorUtility.getRed(color);
        int igBase = ColorUtility.getGreen(color);
        int ibBase = ColorUtility.getBlue(color);

        for (int j = 0; j < 3; j++) {
            for (int i = 0; i <= length; i++) {
                double radians = Math.toRadians((((float) i / 1.5f + iAge) * factor + (j * 120)) % (factor * 360));
                double sinQuad = Math.sin(Math.toRadians(iAge * 2.5f + i * (j + 1)) * amplitude) / shaking;

                float offset = ((float) i / length);

                Matrix4f matrix = new Matrix4f(modelViewMatrix);

                double ox = Math.cos(radians) * target.getBbWidth();
                double oy = 1.0 + sinQuad;
                double oz = Math.sin(radians) * target.getBbWidth();
                matrix.translate((float)(tPosX + ox), (float)(tPosY + oy), (float)(tPosZ + oz));

                float scale = Math.max(0.35f * offset, 0.28f);
                matrix.m00(scale);
                matrix.m01(0.0f);
                matrix.m02(0.0f);
                matrix.m10(0.0f);
                matrix.m11(scale);
                matrix.m12(0.0f);
                matrix.m20(0.0f);
                matrix.m21(0.0f);
                matrix.m22(scale);

                int ia = Math.round(offset * 220.0f);

                builder.addVertex(matrix, -1.0f, 1.0f, 0.0f).setColor(irBase, igBase, ibBase, ia).setUv(0.0f, 1.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(0, 1, 0);
                builder.addVertex(matrix, 1.0f, 1.0f, 0.0f).setColor(irBase, igBase, ibBase, ia).setUv(1.0f, 1.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(0, 1, 0);
                builder.addVertex(matrix, 1.0f, -1.0f, 0.0f).setColor(irBase, igBase, ibBase, ia).setUv(1.0f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(0, 1, 0);
                builder.addVertex(matrix, -1.0f, -1.0f, 0.0f).setColor(irBase, igBase, ibBase, ia).setUv(0.0f, 0.0f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(0, 1, 0);
            }
        }

        renderType.draw(builder.buildOrThrow());
    }

    public static void renderCircleESP(Matrix4f modelViewMatrix, Camera camera, Entity target, int color, float circleStep, float prevCircleStep, float tickDelta) {
        renderCircleESP(modelViewMatrix, camera, target, color, circleStep, prevCircleStep, tickDelta, 1.0f);
    }

    public static void renderCircleESP(Matrix4f modelViewMatrix, Camera camera, Entity target, int color, float circleStep, float prevCircleStep, float tickDelta, float appear) {
        float clampedAppear = Math.max(0f, Math.min(1f, appear));
        if (clampedAppear <= 0.01f) return;
        double cs = prevCircleStep + (circleStep - prevCircleStep) * tickDelta;
        double prevSinAnim = Math.abs(1.0 + Math.sin(cs - 0.45)) / 2.0;
        double sinAnim = Math.abs(1.0 + Math.sin(cs)) / 2.0;

        double tPosX = target.xo + (target.getX() - target.xo) * tickDelta - camera.position().x;
        double tPosY = target.yo + (target.getY() - target.yo) * tickDelta - camera.position().y;
        double tPosZ = target.zo + (target.getZ() - target.zo) * tickDelta - camera.position().z;

        double height = target.getBbHeight();
        double appearScale = 0.65 + 0.35 * clampedAppear;
        double rWidth = target.getBbWidth() * 0.8 * appearScale;

        double yBottom = tPosY + prevSinAnim * height;
        double yTop = tPosY + sinAnim * height;

        int ir = ColorUtility.getRed(color);
        int ig = ColorUtility.getGreen(color);
        int ib = ColorUtility.getBlue(color);
        int fillTopA = Math.round(170 * clampedAppear);
        int lineA = Math.round(230 * clampedAppear);

        Matrix4f matrix = new Matrix4f(modelViewMatrix);

        RenderType renderType = FILL_NO_DEPTH != null ? FILL_NO_DEPTH : RenderTypes.debugFilledBox();
        ESP_ALLOCATOR.clear();
        BufferBuilder builder = new BufferBuilder(ESP_ALLOCATOR, renderType.mode(), renderType.format());

        int segments = 30;
        for (int i = 0; i < segments; i++) {
            double angle1 = (i * 2.0 * Math.PI) / segments;
            double angle2 = ((i + 1) * 2.0 * Math.PI) / segments;

            float cos1 = (float) (Math.cos(angle1) * rWidth);
            float sin1 = (float) (Math.sin(angle1) * rWidth);
            float cos2 = (float) (Math.cos(angle2) * rWidth);
            float sin2 = (float) (Math.sin(angle2) * rWidth);

            builder.addVertex(matrix, (float)(tPosX + cos1), (float)yBottom, (float)(tPosZ + sin1)).setColor(ir, ig, ib, 0);
            builder.addVertex(matrix, (float)(tPosX + cos2), (float)yBottom, (float)(tPosZ + sin2)).setColor(ir, ig, ib, 0);
            builder.addVertex(matrix, (float)(tPosX + cos2), (float)yTop, (float)(tPosZ + sin2)).setColor(ir, ig, ib, fillTopA);
            builder.addVertex(matrix, (float)(tPosX + cos1), (float)yTop, (float)(tPosZ + sin1)).setColor(ir, ig, ib, fillTopA);
        }
        renderType.draw(builder.buildOrThrow());

        RenderType lineType = LINE_NO_DEPTH != null ? LINE_NO_DEPTH : RenderTypes.lines();
        ESP_ALLOCATOR.clear();
        BufferBuilder lineBuilder = new BufferBuilder(ESP_ALLOCATOR, lineType.mode(), lineType.format());

        for (int i = 0; i < segments; i++) {
            double angle1 = (i * 2.0 * Math.PI) / segments;
            double angle2 = ((i + 1) * 2.0 * Math.PI) / segments;

            float cos1 = (float) (Math.cos(angle1) * rWidth);
            float sin1 = (float) (Math.sin(angle1) * rWidth);
            float cos2 = (float) (Math.cos(angle2) * rWidth);
            float sin2 = (float) (Math.sin(angle2) * rWidth);

            float nx = cos2 - cos1;
            float nz = sin2 - sin1;

            lineBuilder.addVertex(matrix, (float)(tPosX + cos1), (float)yTop, (float)(tPosZ + sin1)).setColor(ir, ig, ib, lineA).setNormal(nx, 0, nz).setLineWidth(4.0f);
            lineBuilder.addVertex(matrix, (float)(tPosX + cos2), (float)yTop, (float)(tPosZ + sin2)).setColor(ir, ig, ib, lineA).setNormal(nx, 0, nz).setLineWidth(4.0f);
        }
        lineType.draw(lineBuilder.buildOrThrow());
    }

    public static void renderSquareESP(Matrix4f modelViewMatrix, Camera camera, Entity target, int color, float rotation, float tickDelta) {
        renderSquareESP(modelViewMatrix, camera, target, color, rotation, tickDelta, 1.0f);
    }

    public static void renderSquareESP(Matrix4f modelViewMatrix, Camera camera, Entity target, int color, float rotation, float tickDelta, float appear) {
        float clampedAppear = Math.max(0f, Math.min(1f, appear));
        if (clampedAppear <= 0.01f) return;
        Vec3 lerped = new Vec3(
            target.xo + (target.getX() - target.xo) * tickDelta,
            target.yo + (target.getY() - target.yo) * tickDelta,
            target.zo + (target.getZ() - target.zo) * tickDelta);
        Vec3 smoothed = EntityUtility.smoothPos(target, lerped);
        double tPosX = smoothed.x - camera.position().x;
        double tPosY = smoothed.y - camera.position().y;
        double tPosZ = smoothed.z - camera.position().z;

        float appearScale = 0.62f + 0.38f * clampedAppear;
        float size = Math.max(target.getBbWidth() * 1.3f, target.getBbHeight() * 0.65f) * appearScale;
        float half = size / 2.0f;
        float centerY = (float) tPosY + target.getBbHeight() / 2.0f;

        int ir = ColorUtility.getRed(color);
        int ig = ColorUtility.getGreen(color);
        int ib = ColorUtility.getBlue(color);
        int baseA = ColorUtility.getAlpha(color);
        if (baseA == 0) baseA = 255;
        int ia = Math.round(baseA * clampedAppear);

        Identifier tex = TextureLoaderUtility.getCaptureAlphaTexture();
        if (tex == null) tex = TextureLoaderUtility.CAPTURE;
        RenderType renderType = getSquareESPType(tex);

        int overlay = OverlayTexture.NO_OVERLAY;
        int light = 0xF000F0;

        Matrix4f matrix = new Matrix4f(modelViewMatrix);
        matrix.translate((float) tPosX, centerY, (float) tPosZ);
        matrix.rotate(camera.rotation());
        matrix.rotateZ((float) Math.toRadians(rotation));
        matrix.translate(-half, -half, 0.0f);

        ESP_ALLOCATOR.clear();
        BufferBuilder builder = new BufferBuilder(ESP_ALLOCATOR, renderType.mode(), renderType.format());
        builder.addVertex(matrix, 0, size, 0).setUv(0f, 1f).setColor(ir, ig, ib, ia).setOverlay(overlay).setLight(light).setNormal(0, 0, 1);
        builder.addVertex(matrix, size, size, 0).setUv(1f, 1f).setColor(ir, ig, ib, ia).setOverlay(overlay).setLight(light).setNormal(0, 0, 1);
        builder.addVertex(matrix, size, 0, 0).setUv(1f, 0f).setColor(ir, ig, ib, ia).setOverlay(overlay).setLight(light).setNormal(0, 0, 1);
        builder.addVertex(matrix, 0, 0, 0).setUv(0f, 0f).setColor(ir, ig, ib, ia).setOverlay(overlay).setLight(light).setNormal(0, 0, 1);
        renderType.draw(builder.buildOrThrow());
    }

    public static void batchBlockOutlineShader(
            Matrix4f matrix,
            float minX, float minY, float minZ,
            float maxX, float maxY, float maxZ,
            float r, float g, float b, float alpha,
            float thickness, boolean filled) {
        BufferBuilder glow = glowBuilder != null ? glowBuilder : fillBuilder;
        if (glow != null) {
            if (glow == glowBuilder) glowUsed = true;
            else fillUsed = true;
        }
        BufferBuilder baseFill = fillBuilder;
        if (baseFill != null && filled) {
            fillUsed = true;
        }
        BufferBuilder lineAdd = lineAdditiveBuilder != null ? lineAdditiveBuilder : lineBuilder;
        if (lineAdd != null) {
            if (lineAdd == lineAdditiveBuilder) lineAdditiveUsed = true;
            else lineUsed = true;
        }

        float eps = 0.0022f;
        float x0 = minX - eps, y0 = minY - eps, z0 = minZ - eps;
        float x1 = maxX + eps, y1 = maxY + eps, z1 = maxZ + eps;

        double timeSec = System.nanoTime() * 1e-9;
        float breathe = 0.5f + 0.5f * (float) Math.sin(timeSec * 2.1);
        float drift = 0.5f + 0.5f * (float) Math.sin(timeSec * 1.4 + 1.1);
        float clampedAlpha = Math.max(0.08f, Math.min(1.0f, alpha));
        float lineW = Math.max(1.4f, Math.min(5.0f, thickness * 1.1f));

        // Soft highlight tint blended smoothly toward white for clean glow
        float hiR = Math.min(1f, r * 0.65f + 0.35f);
        float hiG = Math.min(1f, g * 0.65f + 0.35f);
        float hiB = Math.min(1f, b * 0.65f + 0.35f);

        if (filled && baseFill != null) {
            BlockRendererUtility.renderSolidBox(baseFill, matrix, x0, y0, z0, x1, y1, z1,
                    clamp255(r), clamp255(g), clamp255(b), clamp255(clampedAlpha * (0.09f + 0.04f * breathe)));
        }

        if (glow != null) {
            // Subtle smooth vertical & rim shimmer across faces (calm, clean shader look)
            float topA = clampedAlpha * (filled ? (0.18f + 0.12f * breathe) : (0.10f + 0.07f * breathe));
            float midA = clampedAlpha * (filled ? 0.04f : 0.015f);
            float botA = clampedAlpha * (filled ? (0.14f + 0.10f * (1f - breathe)) : (0.08f + 0.06f * (1f - breathe)));
            addBoxVerticalGradient(glow, matrix, x0, y0, z0, x1, y1, z1, hiR, hiG, hiB, topA, midA, botA);

            // Soft luminous top/bottom face glint
            float capA1 = clampedAlpha * (filled ? (0.14f + 0.10f * drift) : (0.07f + 0.05f * drift));
            float capA2 = clampedAlpha * (filled ? (0.08f + 0.06f * (1f - drift)) : (0.04f + 0.03f * (1f - drift)));
            addQuadColors(glow, matrix, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1,
                    hiR, hiG, hiB, capA1, r, g, b, capA2, hiR, hiG, hiB, capA1, r, g, b, capA2);
            addQuadColors(glow, matrix, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0,
                    r, g, b, capA2, hiR, hiG, hiB, capA1 * 0.85f, r, g, b, capA2, hiR, hiG, hiB, capA1 * 0.85f);
        }

        if (lineAdd != null) {
            // Soft outer bloom halo + crisp luminous core outline
            addBoxGlowWireframe(lineAdd, matrix, x0 - 0.002f, y0 - 0.002f, z0 - 0.002f,
                    x1 + 0.002f, y1 + 0.002f, z1 + 0.002f,
                    r, g, b, clampedAlpha * (0.28f + 0.14f * breathe), lineW + 2.0f);
            addBoxGlowWireframe(lineAdd, matrix, x0, y0, z0, x1, y1, z1,
                    hiR, hiG, hiB, clampedAlpha * (0.78f + 0.22f * breathe), lineW);
        }
    }

    private static int clamp255(float v) {
        return Math.max(0, Math.min(255, Math.round(v * 255f)));
    }

    private static void addQuadColors(
            BufferBuilder buf, Matrix4f matrix,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float x4, float y4, float z4,
            float r1, float g1, float b1, float a1,
            float r2, float g2, float b2, float a2,
            float r3, float g3, float b3, float a3,
            float r4, float g4, float b4, float a4) {
        buf.addVertex(matrix, x1, y1, z1).setColor(clamp255(r1), clamp255(g1), clamp255(b1), clamp255(a1));
        buf.addVertex(matrix, x2, y2, z2).setColor(clamp255(r2), clamp255(g2), clamp255(b2), clamp255(a2));
        buf.addVertex(matrix, x3, y3, z3).setColor(clamp255(r3), clamp255(g3), clamp255(b3), clamp255(a3));
        buf.addVertex(matrix, x4, y4, z4).setColor(clamp255(r4), clamp255(g4), clamp255(b4), clamp255(a4));
    }

    private static void addBoxVerticalGradient(
            BufferBuilder buf, Matrix4f matrix,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float r, float g, float b, float topA, float midA, float botA) {
        float yMid = (y0 + y1) * 0.5f;
        addSideBand(buf, matrix, x0, z0, x1, z1, y0, yMid, r, g, b, botA, r, g, b, midA);
        addSideBand(buf, matrix, x0, z0, x1, z1, yMid, y1, r, g, b, midA, r, g, b, topA);
    }

    private static void addSideBand(
            BufferBuilder buf, Matrix4f matrix,
            float x0, float z0, float x1, float z1, float ya, float yb,
            float ra, float ga, float ba, float aa,
            float rb, float gb, float bb, float ab) {
        // North (z0)
        addQuadColors(buf, matrix, x0, ya, z0, x1, ya, z0, x1, yb, z0, x0, yb, z0,
                ra, ga, ba, aa, ra, ga, ba, aa, rb, gb, bb, ab, rb, gb, bb, ab);
        // East (x1)
        addQuadColors(buf, matrix, x1, ya, z0, x1, ya, z1, x1, yb, z1, x1, yb, z0,
                ra, ga, ba, aa, ra, ga, ba, aa, rb, gb, bb, ab, rb, gb, bb, ab);
        // South (z1)
        addQuadColors(buf, matrix, x1, ya, z1, x0, ya, z1, x0, yb, z1, x1, yb, z1,
                ra, ga, ba, aa, ra, ga, ba, aa, rb, gb, bb, ab, rb, gb, bb, ab);
        // West (x0)
        addQuadColors(buf, matrix, x0, ya, z1, x0, ya, z0, x0, yb, z0, x0, yb, z1,
                ra, ga, ba, aa, ra, ga, ba, aa, rb, gb, bb, ab, rb, gb, bb, ab);
    }

    private static void addBoxGlowWireframe(
            BufferBuilder buf, Matrix4f matrix,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float r, float g, float b, float a, float lineWidth) {
        BlockRendererUtility.renderBoxWireframe(buf, matrix, x0, y0, z0, x1, y1, z1,
                clamp255(r), clamp255(g), clamp255(b), clamp255(a), lineWidth);
    }
}