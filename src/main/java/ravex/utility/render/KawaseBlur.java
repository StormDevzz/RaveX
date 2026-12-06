package ravex.utility.render;

import com.mojang.blaze3d.opengl.GlTexture;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.textures.TextureFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.renderer.RenderPipelines;
import org.joml.Matrix3x2f;
import org.joml.Vector2f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import ravex.RaveX;
import ravex.mcwrapper.MinecraftWrapper;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * Deferred screen blur + Windows 10 Acrylic material renderer for Minecraft 1.21.11.
 *
 * Reads the rendered 3D scene directly from Minecraft's main RenderTarget color texture,
 * runs a multi-pass separable Gaussian blur into Blaze3D-backed GPU textures, and submits
 * smooth antialiased rounded quads directly into GuiGraphics's GuiRenderState so they
 * composite in exact GUI layer order (never overwritten by blitToScreen and always below
 * text/icons/borders).
 */
public final class KawaseBlur {
    private static final int BLUR_DOWNSCALE = 4;
    private static final int ACRYLIC_DOWNSCALE = 2;
    private static final int GAUSSIAN_PASSES = 5;
    private static final int CORNER_SEGMENTS = 14;

    private static boolean initialized = false;
    private static boolean shaderFailed = false;

    // Programs
    private static int downsampleProgram = 0;
    private static int downsampleTexLoc = 0;
    private static int downsampleTexelLoc = 0;

    private static int gaussianProgram = 0;
    private static int gaussianTexLoc = 0;
    private static int gaussianTexelLoc = 0;
    private static int gaussianDirLoc = 0;

    private static int materialProgram = 0;
    private static int matTexLoc = 0;
    private static int matTintLoc = 0;
    private static int matSaturationLoc = 0;
    private static int matNoiseLoc = 0;
    private static int matLiftLoc = 0;

    // Ping-pong blur FBOs (1/4 resolution)
    private static int fbo1 = 0;
    private static int tex1 = 0;
    private static int fbo2 = 0;
    private static int tex2 = 0;
    private static int blurW = 0;
    private static int blurH = 0;

    // Blaze3D-owned output textures + FBOs so GuiRenderer can sample them natively
    private static int acrylicOutFbo = 0;
    private static GpuTexture acrylicOutTex = null;
    private static GpuTextureView acrylicOutView = null;
    private static int acrylicW = 0;
    private static int acrylicH = 0;

    private static int simpleOutFbo = 0;
    private static GpuTexture simpleOutTex = null;
    private static GpuTextureView simpleOutView = null;

    private static int fullVao = 0;
    private static int fullVbo = 0;

    private static long frameSerial = 0L;
    private static long blurFrameSerial = -1L;
    private static boolean blurReadyThisFrame = false;
    private static boolean menuCaptureRequested = false;
    private static long menuCaptureFrameSerial = -1L;

    private KawaseBlur() {}

    public static void onFrameStart() {
        frameSerial++;
        blurReadyThisFrame = false;
        menuCaptureRequested = false;
    }

    /**
     * Splits GuiRenderer into BEFORE_BLUR (scene + HUD + screen background/particles) and
     * AFTER_BLUR (Acrylic Blur panels/buttons/tooltips), pre-allocating blur targets so UI elements
     * can reference acrylicOutView before the mid-frame GPU blur pass runs.
     */
    public static void requestMenuBackdropCapture(GuiGraphics graphics) {
        if (graphics == null) return;
        if (menuCaptureRequested && menuCaptureFrameSerial == frameSerial) return;
        init();
        if (!initialized || shaderFailed) return;

        MinecraftWrapper wrapper = MinecraftWrapper.getWrapper();
        if (wrapper == null) return;
        var mc = wrapper.getRaw();
        if (mc == null || mc.getWindow() == null) return;
        RenderTarget mainTarget = mc.getMainRenderTarget();
        if (mainTarget == null) return;
        GpuTexture colorTex = mainTarget.getColorTexture();
        if (colorTex == null) return;
        int fbWidth = colorTex.getWidth(0);
        int fbHeight = colorTex.getHeight(0);
        if (fbWidth <= 0 || fbHeight <= 0) return;

        ensureTargetsSafe(fbWidth, fbHeight);
        if (acrylicOutView == null || acrylicOutView.isClosed()) return;

        menuCaptureRequested = true;
        menuCaptureFrameSerial = frameSerial;
        graphics.nextStratum();
        graphics.blurBeforeThisStratum();
    }

    private static void ensureTargetsSafe(int fbWidth, int fbHeight) {
        int prevReadFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            ensureTargets(fbWidth, fbHeight);
        } finally {
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
        }
    }

    /**
     * Called from MixinGameRenderer.processBlurEffect() right after GuiRenderer draws BEFORE_BLUR
     * (3D world + HUD + screen background + particles) and right before AFTER_BLUR (Acrylic UI).
     * Always forces a fresh blur pass so screen backgrounds/HUD drawn in BEFORE_BLUR are included.
     */
    public static boolean executeMenuBackdropCapture() {
        if (!menuCaptureRequested || menuCaptureFrameSerial != frameSerial) return false;
        menuCaptureRequested = false;

        MinecraftWrapper wrapper = MinecraftWrapper.getWrapper();
        if (wrapper == null) return false;
        var mc = wrapper.getRaw();
        if (mc == null) return false;
        RenderTarget mainTarget = mc.getMainRenderTarget();
        if (mainTarget == null) return false;
        GpuTexture colorTex = mainTarget.getColorTexture();
        if (!(colorTex instanceof GlTexture glColorTex)) return false;
        int sourceTexId = glColorTex.glId();
        if (sourceTexId <= 0) return false;
        int fbWidth = colorTex.getWidth(0);
        int fbHeight = colorTex.getHeight(0);
        if (fbWidth <= 0 || fbHeight <= 0) return false;

        ensureBlurUpdated(fbWidth, fbHeight, sourceTexId, true);
        return true;
    }

    /**
     * Captures and blurs the current 3D world framebuffer immediately (used by 3D Glass hands
     * right before ItemInHandRenderer draws). Does not lock out later HUD blur captures.
     */
    public static boolean captureWorldNow() {
        init();
        if (!initialized || shaderFailed) return false;
        MinecraftWrapper wrapper = MinecraftWrapper.getWrapper();
        if (wrapper == null || wrapper.getLevel() == null) return false;
        var mc = wrapper.getRaw();
        if (mc == null) return false;
        RenderTarget mainTarget = mc.getMainRenderTarget();
        if (mainTarget == null) return false;
        GpuTexture colorTex = mainTarget.getColorTexture();
        if (!(colorTex instanceof GlTexture glColorTex)) return false;
        int sourceTexId = glColorTex.glId();
        if (sourceTexId <= 0) return false;
        int fbWidth = colorTex.getWidth(0);
        int fbHeight = colorTex.getHeight(0);
        if (fbWidth <= 0 || fbHeight <= 0) return false;

        boolean ok = ensureBlurUpdated(fbWidth, fbHeight, sourceTexId, true);
        // Allow HUD modules rendered later in the same frame to recapture the world including hands
        blurReadyThisFrame = false;
        return ok && acrylicOutView != null && !acrylicOutView.isClosed();
    }

    public static GpuTexture getAcrylicTexture() {
        return acrylicOutTex;
    }

    public static GpuTextureView getAcrylicTextureView() {
        return acrylicOutView;
    }

    public static boolean isAvailable() {
        init();
        return initialized && !shaderFailed;
    }

    private static void init() {
        if (initialized || shaderFailed) return;
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevVbo = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        try {
            float[] quad = {
                -1.0f,  1.0f, 0.0f, 1.0f,
                -1.0f, -1.0f, 0.0f, 0.0f,
                 1.0f,  1.0f, 1.0f, 1.0f,
                 1.0f, -1.0f, 1.0f, 0.0f
            };
            ByteBuffer bb = ByteBuffer.allocateDirect(quad.length * 4).order(ByteOrder.nativeOrder());
            bb.asFloatBuffer().put(quad).flip();

            fullVao = GL30.glGenVertexArrays();
            fullVbo = GL15.glGenBuffers();
            GL30.glBindVertexArray(fullVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, fullVbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, bb, GL15.GL_STATIC_DRAW);

            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 2, GL11.GL_FLOAT, false, 4 * 4, 0L);
            GL20.glEnableVertexAttribArray(1);
            GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, 4 * 4, 2 * 4L);

            String quadVert = """
                #version 150
                in vec2 Position;
                in vec2 UV;
                out vec2 v_uv;
                void main() {
                    v_uv = UV;
                    gl_Position = vec4(Position, 0.0, 1.0);
                }
                """;

            // 4-tap bilinear box downsample to prevent shimmer/aliasing on 4x shrink
            String downsampleFrag = """
                #version 150
                uniform sampler2D u_texture;
                uniform vec2 u_texel;
                in vec2 v_uv;
                out vec4 fragColor;
                void main() {
                    vec4 c = texture(u_texture, v_uv + vec2(-u_texel.x, -u_texel.y)) * 0.25;
                    c += texture(u_texture, v_uv + vec2( u_texel.x, -u_texel.y)) * 0.25;
                    c += texture(u_texture, v_uv + vec2(-u_texel.x,  u_texel.y)) * 0.25;
                    c += texture(u_texture, v_uv + vec2( u_texel.x,  u_texel.y)) * 0.25;
                    fragColor = vec4(c.rgb, 1.0);
                }
                """;

            // 5-tap linear-sampled separable Gaussian (sigma ~2.2 per pass at 1/4 res)
            String gaussianFrag = """
                #version 150
                uniform sampler2D u_texture;
                uniform vec2 u_texel;
                uniform vec2 u_direction;
                in vec2 v_uv;
                out vec4 fragColor;
                void main() {
                    vec2 d = u_texel * u_direction;
                    vec4 c = texture(u_texture, v_uv) * 0.2270270270;
                    c += texture(u_texture, v_uv + d * 1.3846153846) * 0.3162162162;
                    c += texture(u_texture, v_uv - d * 1.3846153846) * 0.3162162162;
                    c += texture(u_texture, v_uv + d * 3.2307692308) * 0.0702702703;
                    c += texture(u_texture, v_uv - d * 3.2307692308) * 0.0702702703;
                    fragColor = vec4(c.rgb, 1.0);
                }
                """;

            // Material pass: vibrancy/saturation boost, luminosity frost lift, tint & fine static grain
            String materialFrag = """
                #version 150
                uniform sampler2D u_texture;
                uniform vec4 u_tint;
                uniform float u_saturation;
                uniform float u_noise;
                uniform float u_lift;
                in vec2 v_uv;
                out vec4 fragColor;

                float hash(vec2 p) {
                    p = fract(p * vec2(123.34, 456.21));
                    p += dot(p, p + 45.32);
                    return fract(p.x * p.y);
                }

                void main() {
                    vec3 color = texture(u_texture, v_uv).rgb;
                    float luma = dot(color, vec3(0.2126, 0.7152, 0.0722));
                    color = mix(vec3(luma), color, u_saturation);
                    if (u_lift > 0.0) {
                        vec3 frosted = max(color, vec3(0.08, 0.10, 0.14));
                        color = mix(color, frosted, u_lift);
                    }
                    color = mix(color, u_tint.rgb, u_tint.a);
                    if (u_noise > 0.0) {
                        float n = hash(floor(gl_FragCoord.xy)) - 0.5;
                        color = clamp(color + vec3(n * u_noise), 0.0, 1.0);
                    }
                    fragColor = vec4(color, 1.0);
                }
                """;

            downsampleProgram = buildProgram(quadVert, downsampleFrag);
            gaussianProgram = buildProgram(quadVert, gaussianFrag);
            materialProgram = buildProgram(quadVert, materialFrag);
            if (downsampleProgram == 0 || gaussianProgram == 0 || materialProgram == 0) {
                shaderFailed = true;
                return;
            }

            downsampleTexLoc = GL20.glGetUniformLocation(downsampleProgram, "u_texture");
            downsampleTexelLoc = GL20.glGetUniformLocation(downsampleProgram, "u_texel");

            gaussianTexLoc = GL20.glGetUniformLocation(gaussianProgram, "u_texture");
            gaussianTexelLoc = GL20.glGetUniformLocation(gaussianProgram, "u_texel");
            gaussianDirLoc = GL20.glGetUniformLocation(gaussianProgram, "u_direction");

            matTexLoc = GL20.glGetUniformLocation(materialProgram, "u_texture");
            matTintLoc = GL20.glGetUniformLocation(materialProgram, "u_tint");
            matSaturationLoc = GL20.glGetUniformLocation(materialProgram, "u_saturation");
            matNoiseLoc = GL20.glGetUniformLocation(materialProgram, "u_noise");
            matLiftLoc = GL20.glGetUniformLocation(materialProgram, "u_lift");

            initialized = true;
        } catch (Throwable t) {
            RaveX.LOGGER.warn("[KawaseBlur] Initialization failed: {}", t.getMessage());
            shaderFailed = true;
        } finally {
            GL30.glBindVertexArray(prevVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevVbo);
        }
    }

    private static int buildProgram(String vert, String frag) {
        int v = compileShader(vert, GL20.GL_VERTEX_SHADER);
        int f = compileShader(frag, GL20.GL_FRAGMENT_SHADER);
        if (v == 0 || f == 0) return 0;

        int p = GL20.glCreateProgram();
        GL20.glAttachShader(p, v);
        GL20.glAttachShader(p, f);
        GL20.glBindAttribLocation(p, 0, "Position");
        GL20.glBindAttribLocation(p, 1, "UV");
        GL20.glLinkProgram(p);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) {
            RaveX.LOGGER.warn("[KawaseBlur] Link error: {}", GL20.glGetProgramInfoLog(p));
            GL20.glDeleteProgram(p);
            return 0;
        }
        GL20.glDeleteShader(v);
        GL20.glDeleteShader(f);
        return p;
    }

    private static int compileShader(String source, int type) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, source);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == 0) {
            RaveX.LOGGER.warn("[KawaseBlur] Compile error: {}", GL20.glGetShaderInfoLog(s));
            GL20.glDeleteShader(s);
            return 0;
        }
        return s;
    }

    private static void ensureTargets(int width, int height) {
        int targetBlurW = Math.max(1, width / BLUR_DOWNSCALE);
        int targetBlurH = Math.max(1, height / BLUR_DOWNSCALE);
        int targetAcrylicW = Math.max(1, width / ACRYLIC_DOWNSCALE);
        int targetAcrylicH = Math.max(1, height / ACRYLIC_DOWNSCALE);

        if (blurW == targetBlurW && blurH == targetBlurH
                && acrylicW == targetAcrylicW && acrylicH == targetAcrylicH
                && fbo1 != 0 && fbo2 != 0
                && acrylicOutFbo != 0 && acrylicOutTex != null && !acrylicOutTex.isClosed()
                && simpleOutFbo != 0 && simpleOutTex != null && !simpleOutTex.isClosed()) {
            return;
        }

        deleteTargets();

        blurW = targetBlurW;
        blurH = targetBlurH;
        acrylicW = targetAcrylicW;
        acrylicH = targetAcrylicH;

        fbo1 = GL30.glGenFramebuffers();
        tex1 = GL11.glGenTextures();
        initRawFbo(fbo1, tex1, blurW, blurH);

        fbo2 = GL30.glGenFramebuffers();
        tex2 = GL11.glGenTextures();
        initRawFbo(fbo2, tex2, blurW, blurH);

        var device = RenderSystem.getDevice();
        int usage = GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT;

        acrylicOutTex = device.createTexture("ravex_acrylic_blur", usage, TextureFormat.RGBA8, acrylicW, acrylicH, 1, 1);
        acrylicOutView = device.createTextureView(acrylicOutTex);
        acrylicOutFbo = GL30.glGenFramebuffers();
        attachGpuTexToFbo(acrylicOutFbo, acrylicOutTex);

        simpleOutTex = device.createTexture("ravex_simple_blur", usage, TextureFormat.RGBA8, blurW, blurH, 1, 1);
        simpleOutView = device.createTextureView(simpleOutTex);
        simpleOutFbo = GL30.glGenFramebuffers();
        attachGpuTexToFbo(simpleOutFbo, simpleOutTex);
    }

    private static void initRawFbo(int fbo, int tex, int w, int h) {
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_BASE_LEVEL, 0);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, w, h, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, tex, 0);
        GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            RaveX.LOGGER.warn("[KawaseBlur] Framebuffer {} incomplete: {}", fbo, status);
        }
    }

    private static void attachGpuTexToFbo(int fbo, GpuTexture gpuTex) {
        if (!(gpuTex instanceof GlTexture glTex)) return;
        int id = glTex.glId();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, id);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_BASE_LEVEL, 0);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);

        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, id, 0);
        GL11.glDrawBuffer(GL30.GL_COLOR_ATTACHMENT0);
        int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
            RaveX.LOGGER.warn("[KawaseBlur] Output framebuffer {} incomplete: {}", fbo, status);
        }
    }

    private static void deleteTargets() {
        if (fbo1 != 0) { GL30.glDeleteFramebuffers(fbo1); fbo1 = 0; }
        if (tex1 != 0) { GL11.glDeleteTextures(tex1); tex1 = 0; }
        if (fbo2 != 0) { GL30.glDeleteFramebuffers(fbo2); fbo2 = 0; }
        if (tex2 != 0) { GL11.glDeleteTextures(tex2); tex2 = 0; }
        if (acrylicOutFbo != 0) { GL30.glDeleteFramebuffers(acrylicOutFbo); acrylicOutFbo = 0; }
        if (simpleOutFbo != 0) { GL30.glDeleteFramebuffers(simpleOutFbo); simpleOutFbo = 0; }
        if (acrylicOutView != null) { try { acrylicOutView.close(); } catch (Throwable ignored) {} acrylicOutView = null; }
        if (acrylicOutTex != null) { try { acrylicOutTex.close(); } catch (Throwable ignored) {} acrylicOutTex = null; }
        if (simpleOutView != null) { try { simpleOutView.close(); } catch (Throwable ignored) {} simpleOutView = null; }
        if (simpleOutTex != null) { try { simpleOutTex.close(); } catch (Throwable ignored) {} simpleOutTex = null; }
        blurW = 0;
        blurH = 0;
        acrylicW = 0;
        acrylicH = 0;
    }

    private static boolean ensureBlurUpdated(int width, int height, int sourceTexId, boolean force) {
        if (!force && blurFrameSerial == frameSerial && blurReadyThisFrame && acrylicOutView != null && simpleOutView != null) {
            return true;
        }

        // Save full GL state so Blaze3D / GlStateManager never drifts out of sync
        int prevProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        int prevActiveTex = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int prevSampler0 = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
        int prevReadFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        int prevVbo = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        int[] prevViewport = new int[4];
        GL11.glGetIntegerv(GL11.GL_VIEWPORT, prevViewport);

        boolean blendEnabled = GL11.glIsEnabled(GL11.GL_BLEND);
        boolean depthEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean cullEnabled = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        boolean scissorEnabled = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);

        try {
            // Unbind any Blaze3D OpenGL 3.3 sampler object on unit 0! Otherwise a mipmapped
            // sampler left over from world rendering overrides glTexParameteri and makes
            // single-level FBO textures sample as solid black (0, 0, 0, 1).
            GL33.glBindSampler(0, 0);

            ensureTargets(width, height);
            if (fbo1 == 0 || fbo2 == 0 || acrylicOutFbo == 0 || simpleOutFbo == 0
                    || acrylicOutView == null || simpleOutView == null) {
                return false;
            }

            GL11.glDisable(GL11.GL_BLEND);
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDisable(GL11.GL_CULL_FACE);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GL11.glColorMask(true, true, true, true);

            GL30.glBindVertexArray(fullVao);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);

            // 1. Box-filtered 4x downsample of the main scene texture into fbo1
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo1);
            GL11.glViewport(0, 0, blurW, blurH);
            GL20.glUseProgram(downsampleProgram);
            GL20.glUniform1i(downsampleTexLoc, 0);
            GL20.glUniform2f(downsampleTexelLoc, 1.0f / width, 1.0f / height);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, sourceTexId);
            int prevMinFilter = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER);
            int prevMagFilter = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, prevMinFilter);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, prevMagFilter);

            // 2. Multi-pass separable Gaussian blur at 1/4 res (wide, smooth frosted blur)
            GL20.glUseProgram(gaussianProgram);
            GL20.glUniform1i(gaussianTexLoc, 0);
            GL20.glUniform2f(gaussianTexelLoc, 1.0f / blurW, 1.0f / blurH);

            for (int i = 0; i < GAUSSIAN_PASSES; i++) {
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo2);
                GL11.glViewport(0, 0, blurW, blurH);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex1);
                GL20.glUniform2f(gaussianDirLoc, 1.0f, 0.0f);
                GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);

                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo1);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex2);
                GL20.glUniform2f(gaussianDirLoc, 0.0f, 1.0f);
                GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);
            }

            // 3. Acrylic output pass (1/2 res): vibrancy boost + subtle frost lift + fine static grain
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, acrylicOutFbo);
            GL11.glViewport(0, 0, acrylicW, acrylicH);
            GL20.glUseProgram(materialProgram);
            GL20.glUniform1i(matTexLoc, 0);
            GL20.glUniform4f(matTintLoc, 0.04f, 0.05f, 0.08f, 0.0f);
            GL20.glUniform1f(matSaturationLoc, 1.25f);
            GL20.glUniform1f(matNoiseLoc, 0.024f);
            GL20.glUniform1f(matLiftLoc, 0.22f);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex1);
            GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);

            // 4. Simple HUD blur output pass (1/4 res)
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, simpleOutFbo);
            GL11.glViewport(0, 0, blurW, blurH);
            GL20.glUniform4f(matTintLoc, 0.05f, 0.07f, 0.11f, 0.36f);
            GL20.glUniform1f(matSaturationLoc, 1.10f);
            GL20.glUniform1f(matNoiseLoc, 0.0f);
            GL20.glUniform1f(matLiftLoc, 0.0f);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex1);
            GL11.glDrawArrays(GL11.GL_TRIANGLE_STRIP, 0, 4);

            blurFrameSerial = frameSerial;
            blurReadyThisFrame = true;
            return true;
        } catch (Throwable t) {
            RaveX.LOGGER.warn("[KawaseBlur] Blur pass failed: {}", t.getMessage());
            return false;
        } finally {
            GL20.glUseProgram(prevProgram);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex0);
            GL33.glBindSampler(0, prevSampler0);
            GL13.glActiveTexture(prevActiveTex);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
            GL11.glViewport(prevViewport[0], prevViewport[1], prevViewport[2], prevViewport[3]);
            GL30.glBindVertexArray(prevVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevVbo);

            if (blendEnabled) GL11.glEnable(GL11.GL_BLEND); else GL11.glDisable(GL11.GL_BLEND);
            if (depthEnabled) GL11.glEnable(GL11.GL_DEPTH_TEST); else GL11.glDisable(GL11.GL_DEPTH_TEST);
            if (cullEnabled) GL11.glEnable(GL11.GL_CULL_FACE); else GL11.glDisable(GL11.GL_CULL_FACE);
            if (scissorEnabled) GL11.glEnable(GL11.GL_SCISSOR_TEST); else GL11.glDisable(GL11.GL_SCISSOR_TEST);
        }
    }

    /**
     * Draws the blurred scene behind a rounded rectangle (HUD simple blur material).
     */
    public static boolean draw(GuiGraphics graphics, int x, int y, int w, int h, int radius, float alpha) {
        return submitRoundedBackdrop(graphics, x, y, w, h, radius, alpha, false);
    }

    /**
     * Draws a real Windows 10 style frosted Acrylic blur backdrop behind a rounded rectangle.
     */
    public static boolean drawAcrylic(GuiGraphics graphics, int x, int y, int w, int h, int radius, float alpha) {
        return submitRoundedBackdrop(graphics, x, y, w, h, radius, alpha, true);
    }

    /**
     * Draws a single seamless anti-aliased rounded solid fill in one GuiElementRenderState
     * (no 9-slice corner/rect seams or pipeline reordering glitches over Acrylic Blur).
     */
    public static void drawRoundedSolid(GuiGraphics graphics, int x, int y, int w, int h, int radius, int argbColor) {
        if (w <= 0 || h <= 0) return;
        int a = (argbColor >>> 24) & 0xFF;
        if (a == 0) return;
        if (!(graphics instanceof GuiGraphicsBridge bridge)) return;

        Matrix3x2f poseCopy = new Matrix3x2f(graphics.pose());
        ScreenRectangle scissor = bridge.ravex$peekScissor();
        bridge.ravex$submitGuiElement(new RoundedSolidRenderState(
            RenderPipelines.GUI,
            poseCopy,
            x, y, w, h,
            Math.max(0, Math.min(radius, Math.min(w, h) / 2)),
            argbColor,
            scissor
        ));
    }

    /**
     * Draws a razor-sharp vector-smooth rounded outline ring matching drawAcrylic/drawRoundedSolid
     * exactly (zero texture downscale shimmer, zero spill outside [x, x+w]).
     */
    public static void drawRoundedOutline(GuiGraphics graphics, int x, int y, int w, int h, int radius, float thickness, int argbColor) {
        if (w <= 1 || h <= 1 || thickness <= 0f) return;
        int a = (argbColor >>> 24) & 0xFF;
        if (a == 0) return;
        if (!(graphics instanceof GuiGraphicsBridge bridge)) return;

        Matrix3x2f poseCopy = new Matrix3x2f(graphics.pose());
        ScreenRectangle scissor = bridge.ravex$peekScissor();
        bridge.ravex$submitGuiElement(new RoundedOutlineRenderState(
            RenderPipelines.GUI,
            poseCopy,
            x, y, w, h,
            Math.max(0, Math.min(radius, Math.min(w, h) / 2)),
            thickness,
            argbColor,
            scissor
        ));
    }

    private static boolean submitRoundedBackdrop(GuiGraphics graphics, int x, int y, int w, int h, int radius, float alpha, boolean acrylic) {
        if (w <= 0 || h <= 0 || alpha <= 0.005f) return false;
        if (!(graphics instanceof GuiGraphicsBridge bridge)) return false;

        init();
        if (!initialized || shaderFailed) return false;

        MinecraftWrapper wrapper = MinecraftWrapper.getWrapper();
        if (wrapper == null) return false;

        boolean deferredCapture = (menuCaptureRequested && menuCaptureFrameSerial == frameSerial);
        if (wrapper.getLevel() == null && !deferredCapture) return false;

        var mc = wrapper.getRaw();
        if (mc == null || mc.getWindow() == null) return false;

        RenderTarget mainTarget = mc.getMainRenderTarget();
        if (mainTarget == null) return false;
        GpuTexture colorTex = mainTarget.getColorTexture();
        if (!(colorTex instanceof GlTexture glColorTex)) return false;
        int sourceTexId = glColorTex.glId();
        if (sourceTexId <= 0) return false;

        int fbWidth = colorTex.getWidth(0);
        int fbHeight = colorTex.getHeight(0);
        if (fbWidth <= 0 || fbHeight <= 0) return false;

        if (!deferredCapture) {
            if (!ensureBlurUpdated(fbWidth, fbHeight, sourceTexId, false)) return false;
        } else {
            ensureTargetsSafe(fbWidth, fbHeight);
        }

        GpuTextureView view = acrylic ? acrylicOutView : simpleOutView;
        if (view == null || view.isClosed()) return false;

        float guiScale = (float) mc.getWindow().getGuiScale();
        float guiW = guiScale > 0f ? (fbWidth / guiScale) : (float) graphics.guiWidth();
        float guiH = guiScale > 0f ? (fbHeight / guiScale) : (float) graphics.guiHeight();
        if (guiW <= 0f || guiH <= 0f) return false;

        Matrix3x2f poseCopy = new Matrix3x2f(graphics.pose());
        ScreenRectangle scissor = bridge.ravex$peekScissor();
        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        TextureSetup textureSetup = TextureSetup.singleTexture(view, sampler);

        int clampedAlpha = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        int color = (clampedAlpha << 24) | 0x00FFFFFF;

        bridge.ravex$submitGuiElement(new RoundedBackdropRenderState(
            RenderPipelines.GUI_TEXTURED,
            textureSetup,
            poseCopy,
            x, y, w, h,
            Math.max(0, Math.min(radius, Math.min(w, h) / 2)),
            guiW, guiH,
            color,
            scissor
        ));
        return true;
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : (v > 1f ? 1f : v);
    }

    private static final class RoundedBackdropRenderState implements GuiElementRenderState {
        private final RenderPipeline pipeline;
        private final TextureSetup textureSetup;
        private final Matrix3x2f pose;
        private final int x;
        private final int y;
        private final int w;
        private final int h;
        private final int radius;
        private final float guiW;
        private final float guiH;
        private final int color;
        private final ScreenRectangle scissorArea;
        private final ScreenRectangle bounds;

        RoundedBackdropRenderState(RenderPipeline pipeline, TextureSetup textureSetup, Matrix3x2f pose,
                                   int x, int y, int w, int h, int radius,
                                   float guiW, float guiH, int color, ScreenRectangle scissorArea) {
            this.pipeline = pipeline;
            this.textureSetup = textureSetup;
            this.pose = pose;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.radius = radius;
            this.guiW = guiW;
            this.guiH = guiH;
            this.color = color;
            this.scissorArea = scissorArea;
            ScreenRectangle raw = new ScreenRectangle(x - 1, y - 1, w + 2, h + 2).transformMaxBounds(pose);
            this.bounds = scissorArea != null ? scissorArea.intersection(raw) : raw;
        }

        @Override
        public void buildVertices(VertexConsumer vc) {
            float inset = 0.5f;
            float fx = x + inset;
            float fy = y + inset;
            float fw = Math.max(0.5f, w - inset * 2.0f);
            float fh = Math.max(0.5f, h - inset * 2.0f);
            float r = Math.max(0f, Math.min(radius - inset, Math.min(fw, fh) * 0.5f));
            float cx = fx + fw * 0.5f;
            float cy = fy + fh * 0.5f;

            if (r <= 0.5f) {
                emitQuad(vc, x, y, x, y + h, x + w, y + h, x + w, y, color);
                return;
            }

            // Build smooth CCW perimeter around the rounded rectangle (4 corners * (CORNER_SEGMENTS + 1) points)
            int ptsPerCorner = CORNER_SEGMENTS + 1;
            int totalPts = ptsPerCorner * 4;
            float[] px = new float[totalPts];
            float[] py = new float[totalPts];
            float[] nx = new float[totalPts];
            float[] ny = new float[totalPts];

            // Corner centers in CCW order (screen space +X right, +Y down):
            // 0: top-left (PI to 3*PI/2 -> wait: in +Y down, left=(-1,0) is PI, top=(0,-1) is -PI/2;
            //    CCW in screen space (+X right, +Y down) means angle DECREASES from 3*PI/2 -> PI -> PI/2 -> 0)
            // Let's trace CCW in screen space:
            //   Top-left corner: from (fx+r, fy) [angle -PI/2] -> (fx, fy+r) [angle -PI]
            //   Bottom-left corner: from (fx, fy+fh-r) [angle PI] -> (fx+r, fy+fh) [angle PI/2]
            //   Bottom-right corner: from (fx+fw-r, fy+fh) [angle PI/2] -> (fx+fw, fy+fh-r) [angle 0]
            //   Top-right corner: from (fx+fw, fy+r) [angle 0] -> (fx+fw-r, fy) [angle -PI/2]
            float[] ccx = { fx + r, fx + r, fx + fw - r, fx + fw - r };
            float[] ccy = { fy + r, fy + fh - r, fy + fh - r, fy + r };
            float[] startAngle = { (float) (-Math.PI * 0.5), (float) Math.PI, (float) (Math.PI * 0.5), 0f };
            float[] endAngle   = { (float) (-Math.PI), (float) (Math.PI * 0.5), 0f, (float) (-Math.PI * 0.5) };

            int idx = 0;
            for (int c = 0; c < 4; c++) {
                float a0 = startAngle[c];
                float a1 = endAngle[c];
                for (int s = 0; s <= CORNER_SEGMENTS; s++) {
                    float t = (float) s / CORNER_SEGMENTS;
                    float ang = a0 + (a1 - a0) * t;
                    float cos = (float) Math.cos(ang);
                    float sin = (float) Math.sin(ang);
                    px[idx] = ccx[c] + cos * r;
                    py[idx] = ccy[c] + sin * r;
                    nx[idx] = cos;
                    ny[idx] = sin;
                    idx++;
                }
            }

            // Interior rounded fill: pair every 2 perimeter segments with center -> exact seamless convex quads
            // totalPts is 36 (even), so 18 quads cover the entire interior cleanly.
            for (int i = 0; i < totalPts; i += 2) {
                int i1 = (i + 1) % totalPts;
                int i2 = (i + 2) % totalPts;
                emitQuad(vc, cx, cy, px[i], py[i], px[i1], py[i1], px[i2], py[i2], color);
            }

            // Smooth 0.5px outer AA feather ring landing exactly on [x, x+w] x [y, y+h]
            int zeroAlphaColor = color & 0x00FFFFFF;
            float feather = 0.5f;
            for (int i = 0; i < totalPts; i++) {
                int next = (i + 1) % totalPts;
                float ox0 = px[i] + nx[i] * feather;
                float oy0 = py[i] + ny[i] * feather;
                float ox1 = px[next] + nx[next] * feather;
                float oy1 = py[next] + ny[next] * feather;
                emitVertex(vc, px[i], py[i], color);
                emitVertex(vc, ox0, oy0, zeroAlphaColor);
                emitVertex(vc, ox1, oy1, zeroAlphaColor);
                emitVertex(vc, px[next], py[next], color);
            }
        }

        private void emitQuad(VertexConsumer vc,
                              float x0, float y0, float x1, float y1,
                              float x2, float y2, float x3, float y3, int col) {
            emitVertex(vc, x0, y0, col);
            emitVertex(vc, x1, y1, col);
            emitVertex(vc, x2, y2, col);
            emitVertex(vc, x3, y3, col);
        }

        private final Vector2f tmpPos = new Vector2f();

        private void emitVertex(VertexConsumer vc, float lx, float ly, int col) {
            pose.transformPosition(lx, ly, tmpPos);
            float u = tmpPos.x / guiW;
            float v = 1.0f - tmpPos.y / guiH;
            vc.addVertexWith2DPose(pose, lx, ly).setUv(u, v).setColor(col);
        }

        @Override
        public RenderPipeline pipeline() {
            return pipeline;
        }

        @Override
        public TextureSetup textureSetup() {
            return textureSetup;
        }

        @Override
        public ScreenRectangle scissorArea() {
            return scissorArea;
        }

        @Override
        public ScreenRectangle bounds() {
            return bounds;
        }
    }

    private static final class RoundedSolidRenderState implements GuiElementRenderState {
        private final RenderPipeline pipeline;
        private final Matrix3x2f pose;
        private final int x;
        private final int y;
        private final int w;
        private final int h;
        private final int radius;
        private final int color;
        private final ScreenRectangle scissorArea;
        private final ScreenRectangle bounds;

        RoundedSolidRenderState(RenderPipeline pipeline, Matrix3x2f pose,
                                int x, int y, int w, int h, int radius,
                                int color, ScreenRectangle scissorArea) {
            this.pipeline = pipeline;
            this.pose = pose;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.radius = radius;
            this.color = color;
            this.scissorArea = scissorArea;
            ScreenRectangle raw = new ScreenRectangle(x - 1, y - 1, w + 2, h + 2).transformMaxBounds(pose);
            this.bounds = scissorArea != null ? scissorArea.intersection(raw) : raw;
        }

        @Override
        public void buildVertices(VertexConsumer vc) {
            float inset = 0.5f;
            float fx = x + inset;
            float fy = y + inset;
            float fw = Math.max(0.5f, w - inset * 2.0f);
            float fh = Math.max(0.5f, h - inset * 2.0f);
            float r = Math.max(0f, Math.min(radius - inset, Math.min(fw, fh) * 0.5f));
            float cx = fx + fw * 0.5f;
            float cy = fy + fh * 0.5f;

            if (r <= 0.5f) {
                emitQuad(vc, x, y, x, y + h, x + w, y + h, x + w, y, color);
                return;
            }

            int ptsPerCorner = CORNER_SEGMENTS + 1;
            int totalPts = ptsPerCorner * 4;
            float[] px = new float[totalPts];
            float[] py = new float[totalPts];
            float[] nx = new float[totalPts];
            float[] ny = new float[totalPts];

            float[] ccx = { fx + r, fx + r, fx + fw - r, fx + fw - r };
            float[] ccy = { fy + r, fy + fh - r, fy + fh - r, fy + r };
            float[] startAngle = { (float) (-Math.PI * 0.5), (float) Math.PI, (float) (Math.PI * 0.5), 0f };
            float[] endAngle   = { (float) (-Math.PI), (float) (Math.PI * 0.5), 0f, (float) (-Math.PI * 0.5) };

            int idx = 0;
            for (int c = 0; c < 4; c++) {
                float a0 = startAngle[c];
                float a1 = endAngle[c];
                for (int s = 0; s <= CORNER_SEGMENTS; s++) {
                    float t = (float) s / CORNER_SEGMENTS;
                    float ang = a0 + (a1 - a0) * t;
                    float cos = (float) Math.cos(ang);
                    float sin = (float) Math.sin(ang);
                    px[idx] = ccx[c] + cos * r;
                    py[idx] = ccy[c] + sin * r;
                    nx[idx] = cos;
                    ny[idx] = sin;
                    idx++;
                }
            }

            for (int i = 0; i < totalPts; i += 2) {
                int i1 = (i + 1) % totalPts;
                int i2 = (i + 2) % totalPts;
                emitQuad(vc, cx, cy, px[i], py[i], px[i1], py[i1], px[i2], py[i2], color);
            }

            int zeroAlphaColor = color & 0x00FFFFFF;
            float feather = 0.5f;
            for (int i = 0; i < totalPts; i++) {
                int next = (i + 1) % totalPts;
                float ox0 = px[i] + nx[i] * feather;
                float oy0 = py[i] + ny[i] * feather;
                float ox1 = px[next] + nx[next] * feather;
                float oy1 = py[next] + ny[next] * feather;
                vc.addVertexWith2DPose(pose, px[i], py[i]).setColor(color);
                vc.addVertexWith2DPose(pose, ox0, oy0).setColor(zeroAlphaColor);
                vc.addVertexWith2DPose(pose, ox1, oy1).setColor(zeroAlphaColor);
                vc.addVertexWith2DPose(pose, px[next], py[next]).setColor(color);
            }
        }

        private void emitQuad(VertexConsumer vc,
                              float x0, float y0, float x1, float y1,
                              float x2, float y2, float x3, float y3, int col) {
            vc.addVertexWith2DPose(pose, x0, y0).setColor(col);
            vc.addVertexWith2DPose(pose, x1, y1).setColor(col);
            vc.addVertexWith2DPose(pose, x2, y2).setColor(col);
            vc.addVertexWith2DPose(pose, x3, y3).setColor(col);
        }

        @Override
        public RenderPipeline pipeline() {
            return pipeline;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }

        @Override
        public ScreenRectangle scissorArea() {
            return scissorArea;
        }

        @Override
        public ScreenRectangle bounds() {
            return bounds;
        }
    }

    private static final class RoundedOutlineRenderState implements GuiElementRenderState {
        private final RenderPipeline pipeline;
        private final Matrix3x2f pose;
        private final int x;
        private final int y;
        private final int w;
        private final int h;
        private final int radius;
        private final float thickness;
        private final int color;
        private final ScreenRectangle scissorArea;
        private final ScreenRectangle bounds;

        RoundedOutlineRenderState(RenderPipeline pipeline, Matrix3x2f pose,
                                  int x, int y, int w, int h, int radius, float thickness,
                                  int color, ScreenRectangle scissorArea) {
            this.pipeline = pipeline;
            this.pose = pose;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.radius = radius;
            this.thickness = thickness;
            this.color = color;
            this.scissorArea = scissorArea;
            ScreenRectangle raw = new ScreenRectangle(x - 1, y - 1, w + 2, h + 2).transformMaxBounds(pose);
            this.bounds = scissorArea != null ? scissorArea.intersection(raw) : raw;
        }

        @Override
        public void buildVertices(VertexConsumer vc) {
            float fx = x;
            float fy = y;
            float fw = w;
            float fh = h;
            float r = Math.min(radius, Math.min(fw, fh) * 0.5f);
            float t = Math.max(0.5f, Math.min(thickness, Math.min(fw, fh) * 0.5f));
            float aa = 0.45f;

            int ptsPerCorner = CORNER_SEGMENTS + 1;
            int totalPts = ptsPerCorner * 4;
            float[] px = new float[totalPts];
            float[] py = new float[totalPts];
            float[] nx = new float[totalPts];
            float[] ny = new float[totalPts];

            float[] ccx = { fx + r, fx + r, fx + fw - r, fx + fw - r };
            float[] ccy = { fy + r, fy + fh - r, fy + fh - r, fy + r };
            float[] startAngle = { (float) (-Math.PI * 0.5), (float) Math.PI, (float) (Math.PI * 0.5), 0f };
            float[] endAngle   = { (float) (-Math.PI), (float) (Math.PI * 0.5), 0f, (float) (-Math.PI * 0.5) };

            int idx = 0;
            for (int c = 0; c < 4; c++) {
                float a0 = startAngle[c];
                float a1 = endAngle[c];
                for (int s = 0; s <= CORNER_SEGMENTS; s++) {
                    float f = (float) s / CORNER_SEGMENTS;
                    float ang = a0 + (a1 - a0) * f;
                    float cos = (float) Math.cos(ang);
                    float sin = (float) Math.sin(ang);
                    px[idx] = ccx[c] + cos * r;
                    py[idx] = ccy[c] + sin * r;
                    nx[idx] = cos;
                    ny[idx] = sin;
                    idx++;
                }
            }

            int zeroAlpha = color & 0x00FFFFFF;
            for (int i = 0; i < totalPts; i++) {
                int next = (i + 1) % totalPts;
                // Core stroke band: [outer = 0 .. inner = -t], CCW winding matching RoundedSolidRenderState
                float o0x = px[i], o0y = py[i];
                float o1x = px[next], o1y = py[next];
                float i0x = px[i] - nx[i] * t, i0y = py[i] - ny[i] * t;
                float i1x = px[next] - nx[next] * t, i1y = py[next] - ny[next] * t;

                vc.addVertexWith2DPose(pose, i0x, i0y).setColor(color);
                vc.addVertexWith2DPose(pose, o0x, o0y).setColor(color);
                vc.addVertexWith2DPose(pose, o1x, o1y).setColor(color);
                vc.addVertexWith2DPose(pose, i1x, i1y).setColor(color);

                // Subtle outer AA edge
                vc.addVertexWith2DPose(pose, o0x, o0y).setColor(color);
                vc.addVertexWith2DPose(pose, o0x + nx[i] * aa, o0y + ny[i] * aa).setColor(zeroAlpha);
                vc.addVertexWith2DPose(pose, o1x + nx[next] * aa, o1y + ny[next] * aa).setColor(zeroAlpha);
                vc.addVertexWith2DPose(pose, o1x, o1y).setColor(color);

                // Subtle inner AA edge
                vc.addVertexWith2DPose(pose, i0x - nx[i] * aa, i0y - ny[i] * aa).setColor(zeroAlpha);
                vc.addVertexWith2DPose(pose, i0x, i0y).setColor(color);
                vc.addVertexWith2DPose(pose, i1x, i1y).setColor(color);
                vc.addVertexWith2DPose(pose, i1x - nx[next] * aa, i1y - ny[next] * aa).setColor(zeroAlpha);
            }
        }

        @Override
        public RenderPipeline pipeline() {
            return pipeline;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }

        @Override
        public ScreenRectangle scissorArea() {
            return scissorArea;
        }

        @Override
        public ScreenRectangle bounds() {
            return bounds;
        }
    }
}
