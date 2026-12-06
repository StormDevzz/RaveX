package ravex.utility.render;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Modules;
import ravex.modules.client.MainMenu;
import ravex.modules.client.Settings;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

public final class MenuBackgroundUtility {
    private static int TEX_W = 960;
    private static int TEX_H = 540;
    private static int PIX_COUNT = TEX_W * TEX_H;
    private static final int APPLY_CHUNK = 180;
    private static final long UPDATE_MS = 50L;
    private static final long GIF_ROTATE_MS = 30_000L;
    private static final String[] GIF_IDS = {"gif1", "gif2", "gif3", "gif4", "gif5", "gif6", "gif7", "gif8", "gif9", "gif10"};
    private static final String[] EMPTY_GIFS = new String[0];
    private static final Identifier TEXTURE_ID = Identifier.fromNamespaceAndPath("ravex", "menu_bg");
    private static final Identifier WINTER_LOGO_ID = Identifier.fromNamespaceAndPath("ravex", "menu_winter_logo");
    private static final Identifier WINTER_LOGO_GLOW_ID = Identifier.fromNamespaceAndPath("ravex", "menu_winter_logo_glow");
    private static final Identifier WINTER_SNOW_ID = Identifier.fromNamespaceAndPath("ravex", "menu_winter_snow");
    private static final Identifier WINTER_CRYSTAL_ID = Identifier.fromNamespaceAndPath("ravex", "menu_winter_crystal");
    private static final Identifier WINTER_HALO_ID = Identifier.fromNamespaceAndPath("ravex", "menu_winter_halo");
    private static final Identifier WINTER_AURORA_ID = Identifier.fromNamespaceAndPath("ravex", "menu_winter_aurora");

    private static boolean winterAssetsInit;
    private static boolean winterLogoReady;
    private static boolean winterLogoGlowReady;
    private static int winterLogoW = 768;
    private static int winterLogoH = 879;
    private static int winterGlowW = 896;
    private static int winterGlowH = 1007;
    private static final int WINTER_GLOW_PAD = 112;
    private static boolean winterSnowReady;
    private static boolean winterCrystalReady;
    private static boolean winterHaloReady;
    private static boolean winterAuroraReady;

    private static final int SNOW_COUNT = 120;
    private static final float[] snowX = new float[SNOW_COUNT];
    private static final float[] snowY = new float[SNOW_COUNT];
    private static final float[] snowSize = new float[SNOW_COUNT];
    private static final float[] snowSpeedY = new float[SNOW_COUNT];
    private static final float[] snowDrift = new float[SNOW_COUNT];
    private static final float[] snowPhase = new float[SNOW_COUNT];
    private static final float[] snowAlpha = new float[SNOW_COUNT];
    private static final float[] snowAngle = new float[SNOW_COUNT];
    private static final float[] snowSpin = new float[SNOW_COUNT];
    private static final int[] snowTint = new int[SNOW_COUNT];
    private static boolean snowInitialized;
    private static long winterLastNs;
    private static float winterTime;

    private static final int STAR_COUNT = 64;
    private static final float[] starX = new float[STAR_COUNT];
    private static final float[] starY = new float[STAR_COUNT];
    private static final float[] starSpeed = new float[STAR_COUNT];
    private static final float[] starPhase = new float[STAR_COUNT];
    private static final float[] starSize = new float[STAR_COUNT];
    private static boolean starsInitialized;

    private static volatile String[] customGifs = EMPTY_GIFS;
    private static volatile boolean customSource;
    private static volatile long customScanAtMs;

    private static final int[] BAYER_4 = {
        0, 8, 2, 10,
        12, 4, 14, 6,
        3, 11, 1, 9,
        15, 7, 13, 5
    };

    private static NativeImage image;
    private static DynamicTexture texture;

    private static volatile int latestColor = 0xFF0066FF;
    private static volatile int[] pendingFrame;
    private static volatile boolean workerStarted;
    private static volatile boolean applyBusy;

    private static int[] applyingFrame;
    private static int applyY;

    private static volatile GifUtility.Clip gifClip;
    private static volatile String gifLoadedId = "";
    private static volatile String gifWantedId = "";
    private static volatile boolean gifLoading;
    private static int gifFrameIndex;
    private static long gifNextAtMs;
    private static long gifRotateAtMs;
    private static boolean gifPrimed;
    private static boolean gifCleared;

    private static double[] colSunDx2;
    private static double[] colWarm;
    private static double[] colInvWarmDist;
    private static double[] colLitSide;
    private static double[] colReflU;
    private static double[] colRidge1;
    private static double[] colRidge2;
    private static double[] colRidge3;
    private static double[] colCloudU;
    private static double[] colCloudU2;
    private static double[] colBandU;
    private static double[] colTexU;
    private static double[] colTexU2;

    private MenuBackgroundUtility() {}

    private static void allocColumns() {
        colSunDx2 = new double[TEX_W];
        colWarm = new double[TEX_W];
        colInvWarmDist = new double[TEX_W];
        colLitSide = new double[TEX_W];
        colReflU = new double[TEX_W];
        colRidge1 = new double[TEX_W];
        colRidge2 = new double[TEX_W];
        colRidge3 = new double[TEX_W];
        colCloudU = new double[TEX_W];
        colCloudU2 = new double[TEX_W];
        colBandU = new double[TEX_W];
        colTexU = new double[TEX_W];
        colTexU2 = new double[TEX_W];
    }

    private static void ensureTexture(boolean gifMode) {
        if (texture != null) return;
        var window = MinecraftWrapper.getWrapper().getWindow();
        if (window != null && window.getWidth() > 0 && window.getHeight() > 0) {
            TEX_W = Math.max(640, window.getWidth());
            TEX_H = Math.max(360, window.getHeight());
        }
        PIX_COUNT = TEX_W * TEX_H;
        allocColumns();
        image = new NativeImage(TEX_W, TEX_H, false);
        texture = new DynamicTexture(() -> "menu_bg", image);
        Render2DUtility.setLinearSampler(texture);
        MinecraftWrapper.getWrapper().getTextureManager().register(TEXTURE_ID, texture);
        int[] first = new int[PIX_COUNT];
        if (gifMode) {
            Arrays.fill(first, 0xFF000000);
            gifCleared = true;
        } else {
            renderPixels(first, 0.0, latestColor);
        }
        applyRows(first, 0, TEX_H);
        texture.upload();
        ensureWorker();
    }

    private static boolean queueBlackFrame() {
        if (pendingFrame != null || applyBusy) return false;
        int[] black = new int[PIX_COUNT];
        Arrays.fill(black, 0xFF000000);
        pendingFrame = black;
        return true;
    }

    public static void render(GuiGraphics graphics) {
        latestColor = resolveColor();
        if (resolveWinterMode()) {
            renderWinterBackground(graphics);
            return;
        }
        boolean gifMode = resolveGifMode();

        if (!gifMode) {
            gifClip = null;
            gifLoadedId = "";
            gifWantedId = "";
            gifPrimed = false;
            gifRotateAtMs = 0L;
            gifCleared = false;
        } else {
            long now = System.currentTimeMillis();
            if (gifWantedId.isEmpty() || now >= gifRotateAtMs) {
                gifRotateAtMs = now + GIF_ROTATE_MS;
                if (customSource) refreshCustomGifs(true);
                ensureGifLoaded(pickDifferentGif(gifPool(), gifWantedId.isEmpty() ? gifLoadedId : gifWantedId));
            } else {
                ensureGifLoaded(gifWantedId);
            }
            if (!gifPrimed && !gifCleared) {
                if (texture == null || queueBlackFrame()) {
                    gifCleared = true;
                }
            }
        }

        if (texture == null) {
            ensureTexture(gifMode);
        } else {
            tickApply();
            ensureWorker();
        }

        int gw = graphics.guiWidth();
        int gh = graphics.guiHeight();
        float scale = Math.max(gw / (float) TEX_W, gh / (float) TEX_H);
        int dw = Math.round(TEX_W * scale);
        int dh = Math.round(TEX_H * scale);
        int dx = (gw - dw) / 2;
        int dy = (gh - dh) / 2;
        Render2DUtility.pushScissor(graphics, 0, 0, gw, gh);
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE_ID,
            dx, dy, 0f, 0f,
            dw, dh,
            TEX_W, TEX_H, TEX_W, TEX_H);
        Render2DUtility.popScissor(graphics);
    }

    private static boolean resolveWinterMode() {
        MainMenu menu = Modules.get(MainMenu.class);
        if (menu == null) return true;
        if ("Custom".equals(menu.mode)) {
            refreshCustomGifs(false);
            return customGifs.length == 0;
        }
        // Default mode: Winter + single RaveX logo (also handles legacy saved "GIF" config)
        return !"Procedural".equals(menu.bgMode);
    }

    private static boolean resolveGifMode() {
        MainMenu menu = Modules.get(MainMenu.class);
        if (menu == null) {
            customSource = false;
            return false;
        }
        if ("Custom".equals(menu.mode)) {
            customSource = true;
            refreshCustomGifs(false);
            return customGifs.length > 0;
        }
        customSource = false;
        return false;
    }

    public static java.awt.image.BufferedImage bleedAlphaEdges(java.awt.image.BufferedImage img, int passes) {
        int w = img.getWidth();
        int h = img.getHeight();
        int n = w * h;
        int[] px = img.getRGB(0, 0, w, h, null, 0, w);
        boolean[] valid = new boolean[n];
        for (int i = 0; i < n; i++) {
            int a = (px[i] >>> 24) & 0xFF;
            if (a > 4) {
                valid[i] = true;
            } else {
                px[i] = a << 24;
            }
        }
        int[] nextPx = new int[n];
        boolean[] nextValid = new boolean[n];
        for (int pass = 0; pass < passes; pass++) {
            System.arraycopy(px, 0, nextPx, 0, n);
            System.arraycopy(valid, 0, nextValid, 0, n);
            for (int y = 0; y < h; y++) {
                int y0 = Math.max(0, y - 1);
                int y1 = Math.min(h - 1, y + 1);
                for (int x = 0; x < w; x++) {
                    int idx = y * w + x;
                    if (valid[idx]) continue;
                    int x0 = Math.max(0, x - 1);
                    int x1 = Math.min(w - 1, x + 1);
                    int sr = 0, sg = 0, sb = 0, cnt = 0;
                    for (int ny = y0; ny <= y1; ny++) {
                        int row = ny * w;
                        for (int nx = x0; nx <= x1; nx++) {
                            int nIdx = row + nx;
                            if (!valid[nIdx]) continue;
                            int c = px[nIdx];
                            sr += (c >> 16) & 0xFF;
                            sg += (c >> 8) & 0xFF;
                            sb += c & 0xFF;
                            cnt++;
                        }
                    }
                    if (cnt > 0) {
                        int a = px[idx] & 0xFF000000;
                        nextPx[idx] = a | ((sr / cnt) << 16) | ((sg / cnt) << 8) | (sb / cnt);
                        nextValid[idx] = true;
                    }
                }
            }
            int[] tmpP = px; px = nextPx; nextPx = tmpP;
            boolean[] tmpV = valid; valid = nextValid; nextValid = tmpV;
        }
        java.awt.image.BufferedImage out = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        out.setRGB(0, 0, w, h, px, 0, w);
        return out;
    }

    private static java.awt.image.BufferedImage highQualityScale(java.awt.image.BufferedImage src, int targetW, int targetH) {
        // Convert to premultiplied ARGB first so transparent white pixels (255,255,255,0) never bleed into edges
        int w = src.getWidth();
        int h = src.getHeight();
        java.awt.image.BufferedImage current = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);
        java.awt.Graphics2D initG = current.createGraphics();
        initG.setComposite(java.awt.AlphaComposite.Src);
        initG.drawImage(src, 0, 0, null);
        initG.dispose();

        // Multi-step halving avoids aliasing when downscaling large logos for 1080p/2K/4K
        while (w / 2 >= targetW && h / 2 >= targetH) {
            w = Math.max(targetW, w / 2);
            h = Math.max(targetH, h / 2);
            java.awt.image.BufferedImage next = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);
            java.awt.Graphics2D g = next.createGraphics();
            g.setComposite(java.awt.AlphaComposite.Src);
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(current, 0, 0, w, h, null);
            g.dispose();
            current = next;
        }
        if (w != targetW || h != targetH) {
            java.awt.image.BufferedImage dst = new java.awt.image.BufferedImage(targetW, targetH, java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);
            java.awt.Graphics2D g = dst.createGraphics();
            g.setComposite(java.awt.AlphaComposite.Src);
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(current, 0, 0, targetW, targetH, null);
            g.dispose();
            current = dst;
        }
        // Convert back to straight ARGB and dilate edge colors into transparent neighbors to kill GPU bilinear white fringe
        java.awt.image.BufferedImage straight = new java.awt.image.BufferedImage(targetW, targetH, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D outG = straight.createGraphics();
        outG.setComposite(java.awt.AlphaComposite.Src);
        outG.drawImage(current, 0, 0, null);
        outG.dispose();
        return bleedAlphaEdges(straight, 5);
    }

    private static NativeImage bufferedToNative(java.awt.image.BufferedImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        NativeImage out = new NativeImage(w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out.setPixel(x, y, img.getRGB(x, y));
            }
        }
        return out;
    }

    private static void ensureWinterAssets() {
        if (winterAssetsInit) return;
        winterAssetsInit = true;
        var texMgr = MinecraftWrapper.getWrapper().getTextureManager();

        // 1. Single menu logo image (ravexv2.png) rendered crisp for 2K/4K + true silhouette Gaussian bloom glow
        try (InputStream stream = MenuBackgroundUtility.class.getResourceAsStream("/assets/ravex/textures/ravexv2.png")) {
            if (stream != null) {
                java.awt.image.BufferedImage src = javax.imageio.ImageIO.read(stream);
                if (src != null) {
                    int targetH = 880;
                    int targetW = Math.max(1, Math.round(targetH * (src.getWidth() / (float) Math.max(1, src.getHeight()))));
                    java.awt.image.BufferedImage crisp = highQualityScale(src, targetW, targetH);
                    winterLogoW = crisp.getWidth();
                    winterLogoH = crisp.getHeight();

                    DynamicTexture logoTex = new DynamicTexture(() -> "menu_winter_logo", bufferedToNative(crisp));
                    Render2DUtility.setLinearSampler(logoTex);
                    texMgr.register(WINTER_LOGO_ID, logoTex);
                    winterLogoReady = true;

                    // Build true silhouette glow (pure ice-blue/cyan aura, no white clipping) at half res
                    int gScale = 2;
                    int gw = Math.max(1, winterLogoW / gScale);
                    int gh = Math.max(1, winterLogoH / gScale);
                    int pad = WINTER_GLOW_PAD / gScale;
                    int canvasW = gw + pad * 2;
                    int canvasH = gh + pad * 2;

                    java.awt.image.BufferedImage smallLogo = highQualityScale(crisp, gw, gh);
                    java.awt.image.BufferedImage maskAlpha = new java.awt.image.BufferedImage(canvasW, canvasH, java.awt.image.BufferedImage.TYPE_INT_ARGB_PRE);
                    for (int y = 0; y < gh; y++) {
                        for (int x = 0; x < gw; x++) {
                            int a = (smallLogo.getRGB(x, y) >>> 24) & 0xFF;
                            if (a == 0) continue;
                            maskAlpha.setRGB(x + pad, y + pad, (a << 24) | (a << 16) | (a << 8) | a);
                        }
                    }

                    java.awt.image.BufferedImage wideBlur = GaussianFilter.blur(maskAlpha, 26);
                    java.awt.image.BufferedImage tightBlur = GaussianFilter.blur(maskAlpha, 8);

                    java.awt.image.BufferedImage combined = new java.awt.image.BufferedImage(canvasW, canvasH, java.awt.image.BufferedImage.TYPE_INT_ARGB);
                    for (int y = 0; y < canvasH; y++) {
                        for (int x = 0; x < canvasW; x++) {
                            float aWide = ((wideBlur.getRGB(x, y) >>> 24) & 0xFF) / 255f;
                            float aTight = ((tightBlur.getRGB(x, y) >>> 24) & 0xFF) / 255f;
                            float wWide = aWide * 0.72f;
                            float wTight = aTight * 0.58f;
                            float outAf = Math.min(0.88f, wWide + wTight - wWide * wTight * 0.35f);
                            int outA = Math.round(outAf * 255f);
                            if (outA <= 0) {
                                combined.setRGB(x, y, 0);
                                continue;
                            }
                            // Smoothly blend deep electric blue (#1A7EFF) in outer bloom to crisp sky-cyan (#4CC9FF) near rim
                            float t = wTight / Math.max(0.0001f, wWide + wTight);
                            int ur = Math.round(26f + (76f - 26f) * t);
                            int ug = Math.round(126f + (201f - 126f) * t);
                            int ub = 255;
                            combined.setRGB(x, y, (outA << 24) | (ur << 16) | (ug << 8) | ub);
                        }
                    }

                    winterGlowW = canvasW;
                    winterGlowH = canvasH;
                    DynamicTexture glowTex = new DynamicTexture(() -> "menu_winter_logo_glow", bufferedToNative(combined));
                    Render2DUtility.setLinearSampler(glowTex);
                    texMgr.register(WINTER_LOGO_GLOW_ID, glowTex);
                    winterLogoGlowReady = true;
                }
            }
        } catch (Throwable ignored) {}

        // 2. High-res soft glowing snow-orb sprite (64x64) for distant flakes & stars
        try {
            int sz = 64;
            NativeImage img = new NativeImage(sz, sz, false);
            float c = (sz - 1) * 0.5f;
            for (int y = 0; y < sz; y++) {
                float dy = (y - c) / c;
                for (int x = 0; x < sz; x++) {
                    float dx = (x - c) / c;
                    float d2 = dx * dx + dy * dy;
                    float glow = (float) Math.exp(-d2 * 4.2f);
                    float core = Math.max(0f, 1f - (float) Math.sqrt(d2) * 1.65f);
                    float a = Math.max(0f, Math.min(1f, glow * 0.72f + core * core * 0.65f));
                    if (d2 >= 1.0f) a = 0f;
                    img.setPixel(x, y, (Math.round(a * 255f) << 24) | 0x00FFFFFF);
                }
            }
            DynamicTexture tex = new DynamicTexture(() -> "menu_winter_snow", img);
            Render2DUtility.setLinearSampler(tex);
            texMgr.register(WINTER_SNOW_ID, tex);
            winterSnowReady = true;
        } catch (Throwable ignored) {}

        // 2b. Ultra-crisp 128x128 6-pointed crystalline snowflake sprite for 2K/4K monitors
        try {
            int sz = 128;
            java.awt.image.BufferedImage flake = new java.awt.image.BufferedImage(sz, sz, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            java.awt.Graphics2D g = flake.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(java.awt.RenderingHints.KEY_STROKE_CONTROL, java.awt.RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(java.awt.RenderingHints.KEY_RENDERING, java.awt.RenderingHints.VALUE_RENDER_QUALITY);

            float cx = sz * 0.5f;
            float cy = sz * 0.5f;
            float radius = sz * 0.43f;

            // Soft frosty halo behind the crystal
            java.awt.RadialGradientPaint haloPaint = new java.awt.RadialGradientPaint(
                cx, cy, radius * 0.92f,
                new float[]{0.0f, 0.35f, 1.0f},
                new java.awt.Color[]{
                    new java.awt.Color(255, 255, 255, 115),
                    new java.awt.Color(210, 240, 255, 42),
                    new java.awt.Color(200, 235, 255, 0)
                }
            );
            g.setPaint(haloPaint);
            g.fill(new java.awt.geom.Ellipse2D.Float(cx - radius, cy - radius, radius * 2f, radius * 2f));

            // 6 symmetric crystal arms with delicate herringbone branches
            g.setColor(new java.awt.Color(255, 255, 255, 245));
            java.awt.BasicStroke mainStroke = new java.awt.BasicStroke(4.2f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND);
            java.awt.BasicStroke branchStroke = new java.awt.BasicStroke(3.0f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND);
            java.awt.BasicStroke tipStroke = new java.awt.BasicStroke(2.2f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND);

            for (int arm = 0; arm < 6; arm++) {
                double ang = arm * (Math.PI / 3.0);
                double cos = Math.cos(ang);
                double sin = Math.sin(ang);

                // Primary crystal spine
                g.setStroke(mainStroke);
                g.draw(new java.awt.geom.Line2D.Double(cx, cy, cx + cos * radius, cy + sin * radius));

                // Inner branch pair (at 42% radius)
                double b1x = cx + cos * (radius * 0.42);
                double b1y = cy + sin * (radius * 0.42);
                double b1Len = radius * 0.34;
                g.setStroke(branchStroke);
                g.draw(new java.awt.geom.Line2D.Double(b1x, b1y,
                    b1x + Math.cos(ang + Math.PI / 3.0) * b1Len,
                    b1y + Math.sin(ang + Math.PI / 3.0) * b1Len));
                g.draw(new java.awt.geom.Line2D.Double(b1x, b1y,
                    b1x + Math.cos(ang - Math.PI / 3.0) * b1Len,
                    b1y + Math.sin(ang - Math.PI / 3.0) * b1Len));

                // Outer branch pair (at 70% radius)
                double b2x = cx + cos * (radius * 0.70);
                double b2y = cy + sin * (radius * 0.70);
                double b2Len = radius * 0.22;
                g.setStroke(tipStroke);
                g.draw(new java.awt.geom.Line2D.Double(b2x, b2y,
                    b2x + Math.cos(ang + Math.PI / 3.0) * b2Len,
                    b2y + Math.sin(ang + Math.PI / 3.0) * b2Len));
                g.draw(new java.awt.geom.Line2D.Double(b2x, b2y,
                    b2x + Math.cos(ang - Math.PI / 3.0) * b2Len,
                    b2y + Math.sin(ang - Math.PI / 3.0) * b2Len));
            }

            // Crisp hexagonal ice ring in the center
            java.awt.geom.Path2D.Double hex = new java.awt.geom.Path2D.Double();
            double hexR = radius * 0.22;
            for (int k = 0; k < 6; k++) {
                double a = k * (Math.PI / 3.0);
                double hx = cx + Math.cos(a) * hexR;
                double hy = cy + Math.sin(a) * hexR;
                if (k == 0) hex.moveTo(hx, hy);
                else hex.lineTo(hx, hy);
            }
            hex.closePath();
            g.setStroke(tipStroke);
            g.draw(hex);
            g.dispose();

            DynamicTexture crystalTex = new DynamicTexture(() -> "menu_winter_crystal", bufferedToNative(flake));
            Render2DUtility.setLinearSampler(crystalTex);
            texMgr.register(WINTER_CRYSTAL_ID, crystalTex);
            winterCrystalReady = true;
        } catch (Throwable ignored) {}

        // 3. High-res smooth radial ice halo (256x256)
        try {
            int sz = 256;
            NativeImage img = new NativeImage(sz, sz, false);
            float c = (sz - 1) * 0.5f;
            for (int y = 0; y < sz; y++) {
                float dy = (y - c) / c;
                for (int x = 0; x < sz; x++) {
                    float dx = (x - c) / c;
                    float d = (float) Math.sqrt(dx * dx + dy * dy);
                    float falloff = Math.max(0f, 1f - d);
                    float a = falloff * falloff * falloff;
                    img.setPixel(x, y, (Math.round(a * 255f) << 24) | 0x00FFFFFF);
                }
            }
            DynamicTexture tex = new DynamicTexture(() -> "menu_winter_halo", img);
            Render2DUtility.setLinearSampler(tex);
            texMgr.register(WINTER_HALO_ID, tex);
            winterHaloReady = true;
        } catch (Throwable ignored) {}

        // 4. High-res smooth aurora curtain texture (512x256)
        try {
            int aw = 512, ah = 256;
            NativeImage img = new NativeImage(aw, ah, false);
            for (int y = 0; y < ah; y++) {
                float v = y / (float) (ah - 1);
                float vertical = (float) Math.sin(v * Math.PI);
                vertical = vertical * vertical;
                for (int x = 0; x < aw; x++) {
                    float u = x / (float) (aw - 1);
                    float horiz = (float) Math.sin(u * Math.PI);
                    horiz = horiz * horiz;
                    float wave = 0.55f + 0.30f * (float) Math.sin(u * Math.PI * 4.0 + Math.sin(v * 3.0) * 1.4)
                        + 0.15f * (float) Math.sin(u * Math.PI * 10.0 - v * 2.2);
                    float a = Math.max(0f, Math.min(1f, vertical * horiz * wave));
                    img.setPixel(x, y, (Math.round(a * 255f) << 24) | 0x00FFFFFF);
                }
            }
            DynamicTexture tex = new DynamicTexture(() -> "menu_winter_aurora", img);
            Render2DUtility.setLinearSampler(tex);
            texMgr.register(WINTER_AURORA_ID, tex);
            winterAuroraReady = true;
        } catch (Throwable ignored) {}
    }

    private static void initWinterParticles() {
        if (!starsInitialized) {
            starsInitialized = true;
            java.util.Random rnd = new java.util.Random(20261202L);
            for (int i = 0; i < STAR_COUNT; i++) {
                starX[i] = rnd.nextFloat();
                starY[i] = rnd.nextFloat() * 0.62f;
                starSpeed[i] = 1.2f + rnd.nextFloat() * 2.6f;
                starPhase[i] = rnd.nextFloat() * 6.28318f;
                starSize[i] = rnd.nextFloat() < 0.72f ? 1.0f : 1.6f;
            }
        }
        if (!snowInitialized) {
            snowInitialized = true;
            java.util.Random rnd = new java.util.Random(12022026L);
            for (int i = 0; i < SNOW_COUNT; i++) {
                snowX[i] = rnd.nextFloat();
                snowY[i] = rnd.nextFloat();
                snowPhase[i] = rnd.nextFloat() * 6.28318f;
                snowAngle[i] = rnd.nextFloat() * 6.28318f;
                snowSpin[i] = (rnd.nextFloat() - 0.5f) * 1.15f;
                if (i < 55) {
                    // Far background soft snow motes
                    snowSize[i] = 2.0f + rnd.nextFloat() * 1.4f;
                    snowSpeedY[i] = 0.030f + rnd.nextFloat() * 0.020f;
                    snowDrift[i] = 0.008f + rnd.nextFloat() * 0.008f;
                    snowAlpha[i] = 0.28f + rnd.nextFloat() * 0.22f;
                    snowTint[i] = 0x00CBE8FF;
                } else if (i < 98) {
                    // Mid-ground crystalline snowflakes
                    snowSize[i] = 5.2f + rnd.nextFloat() * 2.8f;
                    snowSpeedY[i] = 0.052f + rnd.nextFloat() * 0.028f;
                    snowDrift[i] = 0.015f + rnd.nextFloat() * 0.012f;
                    snowAlpha[i] = 0.50f + rnd.nextFloat() * 0.24f;
                    snowTint[i] = 0x00E6F5FF;
                } else {
                    // Foreground large detailed crystalline snowflakes
                    snowSize[i] = 8.4f + rnd.nextFloat() * 4.2f;
                    snowSpeedY[i] = 0.082f + rnd.nextFloat() * 0.038f;
                    snowDrift[i] = 0.020f + rnd.nextFloat() * 0.015f;
                    snowAlpha[i] = 0.62f + rnd.nextFloat() * 0.26f;
                    snowTint[i] = 0x00FFFFFF;
                }
            }
        }
    }

    private static void renderWinterBackground(GuiGraphics graphics) {
        ensureWinterAssets();
        initWinterParticles();

        long nowNs = System.nanoTime();
        float dt = winterLastNs == 0L ? 0.016f : Math.min(0.05f, (nowNs - winterLastNs) / 1_000_000_000f);
        winterLastNs = nowNs;
        winterTime += dt;

        int gw = graphics.guiWidth();
        int gh = graphics.guiHeight();
        if (gw <= 0 || gh <= 0) return;

        // 1. Deep winter arctic night sky gradient
        int midY = (int) (gh * 0.56f);
        graphics.fillGradient(0, 0, gw, midY, 0xFF040914, 0xFF0A1B34);
        graphics.fillGradient(0, midY, gw, gh, 0xFF0A1B34, 0xFF132E50);

        // 2. Drifting Aurora Borealis ribbons in the upper sky (512x256 high-res smooth)
        if (winterAuroraReady) {
            float sway1 = (float) Math.sin(winterTime * 0.22f) * gw * 0.08f;
            float sway2 = (float) Math.cos(winterTime * 0.17f + 1.2f) * gw * 0.07f;
            int aW = (int) (gw * 1.20f);
            int aH = (int) (gh * 0.46f);
            graphics.blit(RenderPipelines.GUI_TEXTURED, WINTER_AURORA_ID,
                (int) (-gw * 0.10f + sway1), (int) (-gh * 0.05f),
                0f, 0f, aW, aH, 512, 256, 512, 256, 0x2A38D8FF);
            graphics.blit(RenderPipelines.GUI_TEXTURED, WINTER_AURORA_ID,
                (int) (-gw * 0.08f + sway2), (int) (gh * 0.03f),
                0f, 0f, aW, (int) (aH * 0.85f), 512, 256, 512, 256, 0x2058E8C8);
        }

        // 3. Twinkling winter stars (soft circular starlight)
        for (int i = 0; i < STAR_COUNT; i++) {
            float twinkle = 0.28f + 0.72f * (0.5f + 0.5f * (float) Math.sin(winterTime * starSpeed[i] + starPhase[i]));
            int alpha = Math.round(twinkle * 185f);
            int sx = Math.round(starX[i] * gw);
            int sy = Math.round(starY[i] * gh);
            int s = starSize[i] > 1.3f ? 3 : 2;
            int col = (alpha << 24) | ((i & 1) == 0 ? 0x00E4F4FF : 0x00FFFFFF);
            if (winterSnowReady) {
                graphics.blit(RenderPipelines.GUI_TEXTURED, WINTER_SNOW_ID,
                    sx - s / 2, sy - s / 2, 0f, 0f, s, s, 64, 64, 64, 64, col);
            } else {
                graphics.fill(sx, sy, sx + 1, sy + 1, col);
            }
        }

        // 4. Radiant glowing RaveX logo (ravexv2.png) with silky sub-pixel floating + silhouette Gaussian bloom
        float bob = (float) Math.sin(winterTime * 0.90f) * 3.8f;
        float glowPulse = 0.68f + 0.32f * (0.5f + 0.5f * (float) Math.sin(winterTime * 1.65f));
        int logoDrawH = Math.max(96, Math.min(230, Math.round(gh * 0.45f)));
        int logoDrawW = Math.max(1, Math.round(logoDrawH * (winterLogoW / (float) Math.max(1, winterLogoH))));
        int logoX = (gw - logoDrawW) / 2;
        int logoY = Math.round((gh - logoDrawH) * 0.47f);

        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(0.0f, bob);

        if (winterHaloReady) {
            int haloSz = Math.round(Math.max(logoDrawW, logoDrawH) * (1.85f + 0.14f * glowPulse));
            int haloX = (gw - haloSz) / 2;
            int haloY = logoY + (logoDrawH - haloSz) / 2;
            int haloA = Math.round((0.28f + 0.14f * glowPulse) * 255f);
            graphics.blit(RenderPipelines.GUI_TEXTURED, WINTER_HALO_ID,
                haloX, haloY, 0f, 0f, haloSz, haloSz, 256, 256, 256, 256, (haloA << 24) | 0x0038B6FF);
        }

        if (winterLogoGlowReady) {
            float logoScale = logoDrawH / (float) Math.max(1, winterLogoH);
            int padGui = Math.round(WINTER_GLOW_PAD * logoScale);
            int glowDrawW = logoDrawW + padGui * 2;
            int glowDrawH = logoDrawH + padGui * 2;
            int glowX = logoX - padGui;
            int glowY = logoY - padGui;
            int glowA = Math.round(glowPulse * 235f);
            graphics.blit(RenderPipelines.GUI_TEXTURED, WINTER_LOGO_GLOW_ID,
                glowX, glowY, 0f, 0f, glowDrawW, glowDrawH,
                winterGlowW, winterGlowH, winterGlowW, winterGlowH, (glowA << 24) | 0x00FFFFFF);
        }

        if (winterLogoReady) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, WINTER_LOGO_ID,
                logoX, logoY, 0f, 0f, logoDrawW, logoDrawH,
                winterLogoW, winterLogoH, winterLogoW, winterLogoH, 0xFFFFFFFF);
        }

        pose.popMatrix();

        // 5. Multi-layer parallax snowfall (sub-pixel smooth, rotating 128x128 ice crystals for 2K/4K)
        float windBase = 0.012f * (float) Math.sin(winterTime * 0.35f);
        for (int i = 0; i < SNOW_COUNT; i++) {
            snowY[i] += snowSpeedY[i] * dt;
            snowX[i] += (windBase + (float) Math.sin(winterTime * 1.4f + snowPhase[i]) * snowDrift[i]) * dt;
            snowAngle[i] += snowSpin[i] * dt;
            if (snowY[i] > 1.05f) {
                snowY[i] = -0.05f;
                snowX[i] = (snowX[i] + 0.37f) % 1.0f;
            }
            if (snowX[i] < -0.05f) snowX[i] += 1.10f;
            else if (snowX[i] > 1.05f) snowX[i] -= 1.10f;

            float cx = snowX[i] * gw;
            float cy = snowY[i] * gh;
            float sz = snowSize[i];
            int a = Math.max(0, Math.min(255, Math.round(snowAlpha[i] * 255f)));
            int col = (a << 24) | snowTint[i];
            boolean useCrystal = i >= 55 && winterCrystalReady;

            if (useCrystal || winterSnowReady) {
                float sc = sz / 16f;
                pose.pushMatrix();
                pose.translate(cx, cy);
                if (useCrystal) {
                    pose.rotate(snowAngle[i]);
                }
                pose.scale(sc, sc);
                if (useCrystal) {
                    graphics.blit(RenderPipelines.GUI_TEXTURED, WINTER_CRYSTAL_ID,
                        -8, -8, 0f, 0f, 16, 16, 128, 128, 128, 128, col);
                } else {
                    graphics.blit(RenderPipelines.GUI_TEXTURED, WINTER_SNOW_ID,
                        -8, -8, 0f, 0f, 16, 16, 64, 64, 64, 64, col);
                }
                pose.popMatrix();
            } else {
                int isz = Math.max(2, Math.round(sz));
                int fx = Math.round(cx) - isz / 2;
                int fy = Math.round(cy) - isz / 2;
                graphics.fill(fx, fy, fx + isz, fy + isz, col);
            }
        }

        // 6. Smooth bottom frost mist gradient (no stepped lines)
        graphics.fillGradient(0, (int) (gh * 0.72f), gw, gh, 0x000A1D36, 0x660B2240);
    }

    private static void refreshCustomGifs(boolean force) {
        long now = System.currentTimeMillis();
        if (!force && (customGifs.length > 0 || now < customScanAtMs)) return;
        customScanAtMs = now + 2000L;
        File folder = MainMenu.getGifsFolder();
        File[] files = folder.listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".gif"));
        if (files == null || files.length == 0) {
            customGifs = EMPTY_GIFS;
            return;
        }
        Arrays.sort(files);
        String[] paths = new String[files.length];
        for (int i = 0; i < files.length; i++) paths[i] = files[i].getAbsolutePath();
        customGifs = paths;
    }

    private static String[] gifPool() {
        String[] pool = customGifs;
        if (customSource && pool.length > 0) return pool;
        return GIF_IDS;
    }

    private static String pickDifferentGif(String[] pool, String current) {
        if (pool.length == 0) return "";
        if (pool.length == 1) return pool[0];
        String pick;
        do {
            pick = pool[ThreadLocalRandom.current().nextInt(pool.length)];
        } while (pick.equals(current));
        return pick;
    }

    private static void ensureGifLoaded(String id) {
        if (id == null || id.isEmpty()) return;
        gifWantedId = id;
        if (gifLoading) return;
        if (gifClip != null && id.equals(gifLoadedId)) return;
        gifLoading = true;
        String loadId = id;
        Thread loader = new Thread(() -> {
            try {
                GifUtility.Clip clip;
                if (loadId.indexOf('/') >= 0 || loadId.indexOf('\\') >= 0) {
                    try (InputStream stream = new FileInputStream(loadId)) {
                        clip = GifUtility.load(stream);
                    }
                } else {
                    String path = "/assets/ravex/img/gif/" + loadId + ".gif";
                    try (InputStream stream = MenuBackgroundUtility.class.getResourceAsStream(path)) {
                        if (stream == null) return;
                        clip = GifUtility.load(stream);
                    }
                }
                if (loadId.equals(gifWantedId)) {
                    gifClip = clip;
                    gifLoadedId = loadId;
                    gifFrameIndex = 0;
                    gifNextAtMs = 0L;
                    gifPrimed = false;
                }
            } catch (Throwable ignored) {
            } finally {
                gifLoading = false;
            }
        }, "ravex-gif-load");
        loader.setDaemon(true);
        loader.setPriority(Thread.MIN_PRIORITY);
        loader.start();
    }

    private static void queueGifFrame(long now) {
        GifUtility.Clip clip = gifClip;
        if (clip == null || clip.frames.length == 0) return;
        if (gifFrameIndex >= clip.frames.length) gifFrameIndex = 0;
        int[] frame = new int[PIX_COUNT];
        packCover(clip.frames[gifFrameIndex], clip.width, clip.height, frame);
        pendingFrame = frame;
        int delay = clip.delaysMs[Math.min(gifFrameIndex, clip.delaysMs.length - 1)];
        gifNextAtMs = now + delay;
        gifFrameIndex++;
        if (gifFrameIndex >= clip.frames.length) gifFrameIndex = 0;
        gifPrimed = true;
    }

    private static void packCover(int[] src, int sw, int sh, int[] dst) {
        if (sw <= 0 || sh <= 0) {
            Arrays.fill(dst, 0xFF000000);
            return;
        }
        float scale = Math.max(TEX_W / (float) sw, TEX_H / (float) sh);
        int scaledW = Math.max(1, Math.round(sw * scale));
        int scaledH = Math.max(1, Math.round(sh * scale));
        int offX = (TEX_W - scaledW) / 2;
        int offY = (TEX_H - scaledH) / 2;
        Arrays.fill(dst, 0xFF000000);
        float invScale = 1.0f / scale;
        for (int y = 0; y < scaledH; y++) {
            int dy = y + offY;
            if (dy < 0 || dy >= TEX_H) continue;
            float syf = (y + 0.5f) * invScale - 0.5f;
            if (syf < 0f) syf = 0f;
            float maxY = sh - 1;
            if (syf > maxY) syf = maxY;
            int sy0 = (int) syf;
            int sy1 = sy0 < sh - 1 ? sy0 + 1 : sy0;
            float fy = syf - sy0;
            int row0 = sy0 * sw;
            int row1 = sy1 * sw;
            int drow = dy * TEX_W;
            for (int x = 0; x < scaledW; x++) {
                int dx = x + offX;
                if (dx < 0 || dx >= TEX_W) continue;
                float sxf = (x + 0.5f) * invScale - 0.5f;
                if (sxf < 0f) sxf = 0f;
                float maxX = sw - 1;
                if (sxf > maxX) sxf = maxX;
                int sx0 = (int) sxf;
                int sx1 = sx0 < sw - 1 ? sx0 + 1 : sx0;
                float fx = sxf - sx0;
                int c00 = src[row0 + sx0];
                int c10 = src[row0 + sx1];
                int c01 = src[row1 + sx0];
                int c11 = src[row1 + sx1];
                float w00 = (1f - fx) * (1f - fy);
                float w10 = fx * (1f - fy);
                float w01 = (1f - fx) * fy;
                float w11 = fx * fy;
                int r = (int) (((c00 >> 16) & 0xFF) * w00 + ((c10 >> 16) & 0xFF) * w10
                    + ((c01 >> 16) & 0xFF) * w01 + ((c11 >> 16) & 0xFF) * w11);
                int g = (int) (((c00 >> 8) & 0xFF) * w00 + ((c10 >> 8) & 0xFF) * w10
                    + ((c01 >> 8) & 0xFF) * w01 + ((c11 >> 8) & 0xFF) * w11);
                int b = (int) ((c00 & 0xFF) * w00 + (c10 & 0xFF) * w10
                    + (c01 & 0xFF) * w01 + (c11 & 0xFF) * w11);
                if (r > 255) r = 255;
                if (g > 255) g = 255;
                if (b > 255) b = 255;
                dst[drow + dx] = 0xFF000000 | (r << 16) | (g << 8) | b;
            }
        }
    }

    private static void tickApply() {
        if (applyingFrame == null) {
            int[] pending = pendingFrame;
            if (pending != null) {
                pendingFrame = null;
                applyingFrame = pending;
                applyY = 0;
                applyBusy = true;
            }
        }

        if (applyingFrame == null) return;

        int end = applyY + APPLY_CHUNK;
        if (end > TEX_H) end = TEX_H;
        applyRows(applyingFrame, applyY, end);
        applyY = end;

        if (applyY >= TEX_H) {
            texture.upload();
            applyingFrame = null;
            applyY = 0;
            applyBusy = false;
        }
    }

    private static void applyRows(int[] frame, int y0, int y1) {
        for (int y = y0; y < y1; y++) {
            int row = y * TEX_W;
            for (int x = 0; x < TEX_W; x++) {
                image.setPixel(x, y, frame[row + x]);
            }
        }
    }

    private static int resolveColor() {
        Settings settings = Modules.get(Settings.class);
        if (settings == null) return 0xFF0066FF;
        return settings.menuColor;
    }

    private static void ensureWorker() {
        if (workerStarted) return;
        synchronized (MenuBackgroundUtility.class) {
            if (workerStarted) return;
            Thread worker = new Thread(MenuBackgroundUtility::workerLoop, "ravex-menu-bg");
            worker.setDaemon(true);
            worker.setPriority(Thread.MIN_PRIORITY);
            worker.start();
            workerStarted = true;
        }
    }

    private static void workerLoop() {
        double time = 0.0;
        long last = System.currentTimeMillis();
        int lastColor = latestColor;

        while (!Thread.currentThread().isInterrupted()) {
            try {
                Thread.sleep(10L);
            } catch (InterruptedException e) {
                return;
            }

            boolean gifMode = resolveGifMode();
            int color = latestColor;
            long now = System.currentTimeMillis();

            if (gifMode) {
                if (pendingFrame != null) continue;
                GifUtility.Clip clip = gifClip;
                if (clip == null) continue;
                if (!gifPrimed || now >= gifNextAtMs) {
                    queueGifFrame(now);
                }
                last = now;
                lastColor = color;
                continue;
            }

            long elapsed = now - last;
            if (elapsed < UPDATE_MS && color == lastColor) continue;
            if (elapsed > 250L) elapsed = 250L;
            if (pendingFrame != null) continue;

            last = now;
            lastColor = color;
            time += elapsed / 1000.0;

            int[] frame = new int[PIX_COUNT];
            renderPixels(frame, time, color);
            pendingFrame = frame;
        }
    }

    private static void renderPixels(int[] frame, double t, int color) {
        float tintR = ((color >> 16) & 0xFF) / 255.0f;
        float tintG = ((color >> 8) & 0xFF) / 255.0f;
        float tintB = (color & 0xFF) / 255.0f;
        float mulR = 0.70f + 0.40f * tintR;
        float mulG = 0.70f + 0.40f * tintG;
        float mulB = 0.70f + 0.40f * tintB;

        double sunX = 0.5 + 0.16 * Math.sin(t * 0.11);
        double sunY = 0.44 + 0.025 * Math.sin(t * 0.07);
        double horizon = 0.575;
        double invW = 1.0 / (TEX_W - 1);
        double invH = 1.0 / (TEX_H - 1);

        for (int x = 0; x < TEX_W; x++) {
            double u = x * invW;
            double sunDx = u - sunX;
            double absDx = sunDx < 0 ? -sunDx : sunDx;
            colSunDx2[x] = sunDx * sunDx;
            colWarm[x] = Math.exp(-absDx * 3.0);
            colInvWarmDist[x] = Math.exp(-absDx * 2.2);
            colLitSide[x] = Math.exp(-absDx * 2.5);
            colReflU[x] = Math.exp(-absDx * 8.0);
            colRidge1[x] = horizon + 0.012
                + 0.028 * Math.sin(u * 6.1 + 1.7)
                + 0.016 * Math.sin(u * 13.0 + 0.4)
                + 0.008 * Math.sin(u * 27.0 + 2.8);
            colRidge2[x] = horizon + 0.055
                + 0.040 * Math.sin(u * 4.7 + 4.2)
                + 0.022 * Math.sin(u * 10.0 + 2.0)
                + 0.012 * Math.sin(u * 21.0 + 3.7);
            colRidge3[x] = horizon + 0.125
                + 0.055 * Math.sin(u * 3.3 + 0.8)
                + 0.030 * Math.sin(u * 8.0 + 5.0)
                + 0.016 * Math.sin(u * 17.0 + 2.2);
            colCloudU[x] = u * 4.0 + t * 0.055;
            colCloudU2[x] = u * 11.0 - t * 0.03;
            colBandU[x] = u * 16.0 + t * 0.3;
            colTexU[x] = u * 34.0;
            colTexU2[x] = u * 58.0 + 7.0;
        }

        for (int y = 0; y < TEX_H; y++) {
            double v = y * invH;
            double sunDy = v - sunY;
            double rowSunDy2 = sunDy * sunDy * 0.72;
            double absHoriz = v - horizon;
            if (absHoriz < 0) absHoriz = -absHoriz;
            double horizonGlow = Math.exp(-absHoriz * 7.0);
            double bandMaskBase = Math.exp(-absHoriz * 16.0);
            boolean isSky = v < horizon;
            double skyT = isSky ? v / horizon : 0.0;
            double groundT = isSky ? 0.0 : (v - horizon) / (1.0 - horizon);
            double rowCloudV = v * 9.0 + t * 0.012;
            double rowCloudV2 = v * 20.0 + 5.0;
            double rowTexV = v * 66.0;
            double rowTexV2 = v * 96.0 + 13.0;
            double rowReflV = isSky ? 0.0 : Math.exp(-(v - horizon) * 7.5);
            int rowBase = y * TEX_W;
            int ditherRow = (y & 3) << 2;
            boolean cloudZone = isSky && skyT > 0.04 && skyT < 0.96;
            double invSkyWarm = 1.0 - skyT * 0.5;

            for (int x = 0; x < TEX_W; x++) {
                double sunDist = Math.sqrt(colSunDx2[x] + rowSunDy2);
                double r, g, b;

                if (isSky) {
                    double sunGlow = Math.exp(-sunDist * 7.0);
                    double sunHalo = sunDist < 0.55 ? Math.exp(-sunDist * 2.6) : 0.0;
                    double rays = 0.0;
                    if (sunDist < 0.38) {
                        double rayAngle = Math.atan2(sunDy, Math.sqrt(colSunDx2[x]) + 1.0e-6);
                        double s1 = Math.abs(Math.sin(rayAngle * 6.0 + t * 0.2));
                        double s2 = Math.abs(Math.sin(rayAngle * 9.0 - t * 0.14 + 1.2));
                        double decay = Math.exp(-sunDist * 5.2);
                        rays = (pow24(s1) * 0.4 + pow32(s2) * 0.2) * decay;
                    }
                    double sunCore = sunDist < 0.045 ? smoothstep(0.03, 0.012, sunDist) : 0.0;
                    double sunInner = sunDist < 0.09 ? Math.exp(-sunDist * 20.0) : 0.0;

                    double sr = 0.035 + 0.065 * skyT;
                    double sg = 0.025 + 0.125 * skyT;
                    double sb = 0.14 + 0.28 * skyT;

                    double warm = colWarm[x] * invSkyWarm;
                    sr += (0.92 - sr) * warm * 0.78;
                    sg += (0.42 - sg) * warm * 0.58;
                    sb += (0.15 - sb) * warm * 0.40;

                    double bandWave = 0.5 + 0.5 * Math.sin(colBandU[x] + skyT * 11.0);
                    double bandMask = bandMaskBase * bandWave;
                    sr += (1.0 - sr) * bandMask * 0.42;
                    sg += (0.55 - sg) * bandMask * 0.34;
                    sb += (0.24 - sb) * bandMask * 0.24;

                    double hglow = horizonGlow * (0.5 + 0.5 * colInvWarmDist[x]);
                    sr += (1.0 - sr) * hglow * 0.58;
                    sg += (0.58 - sg) * hglow * 0.50;
                    sb += (0.30 - sb) * hglow * 0.36;

                    if (cloudZone) {
                        double cloudN = fbm3(colCloudU[x], rowCloudV) * 0.75
                            + valueNoise(colCloudU2[x], rowCloudV2) * 0.25;
                        double cloudBand = smoothstep(0.47, 0.62, cloudN)
                            * smoothstep(0.04, 0.28, skyT)
                            * (1.0 - smoothstep(0.72, 0.96, skyT));

                        if (cloudBand > 0.01) {
                            double lit = colLitSide[x];
                            double cr = 0.14 + 0.84 * lit;
                            double cg = 0.09 + 0.43 * lit;
                            double cb = 0.20 + 0.02 * lit;
                            sr += (cr - sr) * cloudBand * 0.82;
                            sg += (cg - sg) * cloudBand * 0.76;
                            sb += (cb - sb) * cloudBand * 0.58;

                            double edge = smoothstep(0.58, 0.72, cloudN) - smoothstep(0.47, 0.55, cloudN);
                            double rim = edge * lit * cloudBand;
                            sr += rim * 0.45;
                            sg += rim * 0.22;
                            sb += rim * 0.08;
                        }
                    }

                    r = sr + sunGlow * 1.05 + sunHalo * 0.5 + rays + sunInner * 1.5 + sunCore * 1.2;
                    g = sg + sunGlow * 0.58 + sunHalo * 0.28 + rays * 0.6 + sunInner * 0.95 + sunCore * 1.05;
                    b = sb + sunGlow * 0.16 + sunHalo * 0.09 + rays * 0.16 + sunInner * 0.34 + sunCore * 0.7;

                    if (skyT < 0.38 && ((x * 17 + y * 31) & 63) < 2 && hash01(x, y) > 0.7) {
                        double twinkle = 0.55 + 0.45 * Math.sin(t * 3.0 + x * 0.7 + y * 0.3);
                        double fade = 1.0 - smoothstep(0.1, 0.38, skyT);
                        double s = twinkle * fade;
                        r += s * 0.85;
                        g += s * 0.8;
                        b += s * 0.75;
                    }
                } else {
                    double gr = 0.14 + (0.015 - 0.14) * groundT;
                    double gg = 0.07 + (0.015 - 0.07) * groundT;
                    double gb = 0.11 + (0.05 - 0.11) * groundT;

                    double ridge1 = colRidge1[x];
                    double ridge2 = colRidge2[x];
                    double ridge3 = colRidge3[x];
                    double aa = 0.0016;
                    double m1 = smoothstep(ridge1 + aa, ridge1 - aa, v);
                    double m2 = smoothstep(ridge2 + aa, ridge2 - aa, v);
                    double m3 = smoothstep(ridge3 + aa, ridge3 - aa, v);

                    if (m1 > 0.0) {
                        double tex = valueNoise(colTexU[x], rowTexV) * 0.1;
                        gr += (0.10 + tex - gr) * m1;
                        gg += (0.055 + tex * 0.6 - gg) * m1;
                        gb += (0.11 + tex * 0.4 - gb) * m1;

                        double dR = v - ridge1;
                        if (dR > -0.007 && dR < 0.007) {
                            double ad = dR < 0 ? -dR : dR;
                            double rim = Math.exp(-ad * 260.0) * m1;
                            double rw = 0.5 + 0.5 * colWarm[x];
                            gr += rim * rw * 1.0;
                            gg += rim * rw * 0.48;
                            gb += rim * rw * 0.15;
                        }
                    }

                    if (m2 > 0.0) {
                        double tex = valueNoise(colTexU2[x], rowTexV2) * 0.06;
                        gr += (0.05 + tex - gr) * m2;
                        gg += (0.03 + tex * 0.6 - gg) * m2;
                        gb += (0.075 + tex * 0.4 - gb) * m2;

                        double dR = v - ridge2;
                        if (dR > -0.005 && dR < 0.005) {
                            double ad = dR < 0 ? -dR : dR;
                            double rim = Math.exp(-ad * 300.0) * m2;
                            double rw = 0.5 + 0.5 * colWarm[x];
                            gr += rim * rw * 0.4;
                            gg += rim * rw * 0.18;
                            gb += rim * rw * 0.06;
                        }
                    }

                    if (m3 > 0.0) {
                        double tex = valueNoise(colTexU2[x] + 13.0, rowTexV) * 0.04;
                        gr += (0.02 + tex - gr) * m3;
                        gg += (0.018 + tex * 0.5 - gg) * m3;
                        gb += (0.045 + tex * 0.3 - gb) * m3;
                    }

                    double refl = colReflU[x] * rowReflV;
                    if (refl > 0.02) {
                        refl *= 0.55 + 0.45 * Math.sin(v * 110.0 + t * 1.4);
                        refl *= 0.5 + 0.5 * valueNoise(colTexU[x], v * 130.0 + t * 0.5);
                        gr += refl * 0.75;
                        gg += refl * 0.36;
                        gb += refl * 0.1;
                    }

                    double sunHalo = sunDist < 0.5 ? Math.exp(-sunDist * 2.8) : 0.0;
                    r = gr + sunHalo * 0.1;
                    g = gg + sunHalo * 0.05;
                    b = gb + sunHalo * 0.025;
                }

                r *= mulR;
                g *= mulG;
                b *= mulB;

                double dx = (x * invW) - 0.5;
                double dy = v - 0.5;
                double vig = 1.0 - (dx * dx + dy * dy * 0.8) * 1.2;
                if (vig < 0.0) vig = 0.0;
                vig = vig * vig * (3.0 - 2.0 * vig);
                r *= vig;
                g *= vig;
                b *= vig;

                if (r > 1.0) r = 1.0;
                if (g > 1.0) g = 1.0;
                if (b > 1.0) b = 1.0;

                int dither = BAYER_4[ditherRow + (x & 3)] - 8;
                int ri = (int) (r * 255.0 + dither * 0.4);
                int gi = (int) (g * 255.0 + dither * 0.4);
                int bi = (int) (b * 255.0 + dither * 0.4);
                if (ri < 0) ri = 0;
                else if (ri > 255) ri = 255;
                if (gi < 0) gi = 0;
                else if (gi > 255) gi = 255;
                if (bi < 0) bi = 0;
                else if (bi > 255) bi = 255;
                frame[rowBase + x] = 0xFF000000 | (ri << 16) | (gi << 8) | bi;
            }
        }
    }

    private static double pow24(double x) {
        double x2 = x * x;
        double x4 = x2 * x2;
        double x8 = x4 * x4;
        double x16 = x8 * x8;
        return x16 * x4 * x2;
    }

    private static double pow32(double x) {
        double x2 = x * x;
        double x4 = x2 * x2;
        double x8 = x4 * x4;
        double x16 = x8 * x8;
        return x16 * x16;
    }

    private static double fbm3(double x, double y) {
        double v = valueNoise(x, y) * 0.5714;
        v += valueNoise(x * 2.1, y * 2.1) * 0.2857;
        v += valueNoise(x * 4.41, y * 4.41) * 0.1429;
        return v;
    }

    private static double valueNoise(double x, double y) {
        int xi = (int) Math.floor(x);
        int yi = (int) Math.floor(y);
        double xf = x - xi;
        double yf = y - yi;
        double u = xf * xf * (3.0 - 2.0 * xf);
        double v = yf * yf * (3.0 - 2.0 * yf);
        double a = hash01(xi, yi);
        double b = hash01(xi + 1, yi);
        double c = hash01(xi, yi + 1);
        double d = hash01(xi + 1, yi + 1);
        double ab = a + (b - a) * u;
        double cd = c + (d - c) * u;
        return ab + (cd - ab) * v;
    }

    private static double hash01(int x, int y) {
        long n = (x * 0x9E3779B1L) ^ (y * 0x85EBCA77L);
        n = (n ^ (n >>> 16)) * 0x85EBCA6BL;
        n ^= n >>> 15;
        return (n & 0xFFFF) * (1.0 / 65535.0);
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        double t = (x - edge0) / (edge1 - edge0);
        if (t < 0.0) t = 0.0;
        else if (t > 1.0) t = 1.0;
        return t * t * (3.0 - 2.0 * t);
    }
}
