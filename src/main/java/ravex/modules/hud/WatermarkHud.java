package ravex.modules.hud;

import ravex.modules.annotations.HudModule;
import ravex.modules.annotations.Parameter;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import ravex.RaveX;
import ravex.modules.client.Hud;
import ravex.utility.render.Render2DUtility;
import ravex.utility.render.HudRendererUtility;
import ravex.utility.render.ColorUtility;
import java.io.InputStream;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Modules;

@HudModule("WatermarkHud")
public class WatermarkHud extends ravex.modules.Module {
    @Parameter(name = "Mode", modes = {"Logo+Text", "Logo Only", "Text Only"})
    public String mode = "Logo+Text";
    @Parameter(name = "TextColor", color = true)
    public int textColor = 0xFFFFFFFF;
    @Parameter(name = "Background")
    public boolean background = true;
    @Parameter(name = "CustomText")
    public String customText = "RaveX";
    @Parameter(name = "ShowVersion")
    public boolean showVersion = false;
    @Parameter(name = "ShowUser")
    public boolean showUser = true;
    @Parameter(name = "ShowFps")
    public boolean showFps = true;
    @Parameter(name = "ShowTime")
    public boolean showTime = true;
    // animated reveal when a world is joined
    @Parameter(name = "Intro")
    public boolean intro = false;
    @Parameter(name = "IntroSpeed", min = 0.5, max = 2.0, step = 0.1, visible = "intro")
    public double introSpeed = 1.0;

    private static final ravex.utility.nativelib.NativeLibraryUtility NATIVE =
        ravex.utility.nativelib.NativeLibraryUtility.of("ravex_jni");
    private static String cachedLocalTime = "00:00:00";
    private static long lastTimePollMs = 0L;

    public static native String nativeGetLocalTime();

    private static String resolveRegionalLocalTime() {
        long now = System.currentTimeMillis();
        if (now - lastTimePollMs < 250L && cachedLocalTime != null && !cachedLocalTime.isEmpty()) {
            return cachedLocalTime;
        }
        lastTimePollMs = now;
        if (NATIVE.isLoaded()) {
            try {
                String nativeTime = nativeGetLocalTime();
                if (nativeTime != null && !nativeTime.isEmpty()) {
                    cachedLocalTime = nativeTime;
                    return cachedLocalTime;
                }
            } catch (UnsatisfiedLinkError ignored) {}
        }
        java.time.LocalTime lt = java.time.LocalTime.now();
        cachedLocalTime = String.format("%02d:%02d:%02d", lt.getHour(), lt.getMinute(), lt.getSecond());
        return cachedLocalTime;
    }

    private static final Identifier LOGO = Identifier.fromNamespaceAndPath("ravex", "textures/ravexv2");
    private static final int LOGO_W = 1220;
    private static final int LOGO_H = 1396;
    private static boolean logoLoaded = false;

    private static final int VERSION_BLUE = 0xFF2D6CFF;
    private static final int VERSION_WHITE = 0xFFFFFFFF;

    private static String cachedVersion;
    private static String[] cachedVersionChars;
    private static int[] cachedVersionWidths;
    private static int cachedVersionWidth = -1;

    private static Object lastLevel;
    private static long introStartMs;
    private static boolean lastIntroEnabled;

    public WatermarkHud() {
        super("WatermarkHud", 6, 6, 170, 16);
        setX(6);
        setY(6);
        setWidth(170);
        setHeight(16);
    }

    private static void ensureLogo() {
        if (logoLoaded) return;
        String path = "/assets/ravex/textures/ravexv2.png";
        try (InputStream stream = WatermarkHud.class.getResourceAsStream(path)) {
            if (stream == null) {
                RaveX.LOGGER.warn("[WatermarkHud] Logo not found: {}", path);
                return;
            }
            NativeImage image = NativeImage.read(stream);
            DynamicTexture tex = new DynamicTexture(() -> "ravexv2", image);
            Render2DUtility.setLinearSampler(tex);
            MinecraftWrapper.getWrapper().getTextureManager().register(LOGO, tex);
            logoLoaded = true;
        } catch (Exception e) {
            RaveX.LOGGER.warn("[WatermarkHud] Failed to load logo: {}", e.getMessage());
        }
    }

    private static float ease(float t) {
        return t < 0f ? 0f : (t > 1f ? 1f : t * t * (3f - 2f * t));
    }

    private static float window(float t, float a, float b) {
        if (t <= a) return 0f;
        if (t >= b) return 1f;
        return ease((t - a) / (b - a));
    }

    // glyphs and widths only change with the version string or the active font
    private static void ensureVersionCache(String ver) {
        int width = HudRendererUtility.textWidth(ver);
        if (ver.equals(cachedVersion) && width == cachedVersionWidth && cachedVersionChars != null) return;

        String[] chars = new String[ver.length()];
        int[] widths = new int[ver.length()];
        for (int i = 0; i < ver.length(); i++) {
            chars[i] = String.valueOf(ver.charAt(i));
            widths[i] = HudRendererUtility.textWidth(chars[i]);
        }
        cachedVersion = ver;
        cachedVersionWidth = width;
        cachedVersionChars = chars;
        cachedVersionWidths = widths;
    }

    // smooth version sheen: a wide highlight glides back and forth, glyphs drift sub-pixel
    private static void drawVersionShimmer(GuiGraphics graphics, String ver, int x, int y, float reveal) {
        if (ver.isEmpty() || reveal <= 0f) return;
        ensureVersionCache(ver);

        double t = (System.nanoTime() % 6_000_000_000L) / 1_000_000_000.0;
        float total = Math.max(1f, cachedVersionWidth);
        // ping pong sweep, so the highlight never jumps at the end of the string
        float sweep = 0.5f + 0.5f * (float) Math.sin(t * 0.85);
        float breathe = 0.30f + 0.08f * (float) Math.sin(t * 1.15);
        int alpha = (int) (255 * reveal);

        float fx = x;
        for (int i = 0; i < cachedVersionChars.length; i++) {
            float center = (fx - x + cachedVersionWidths[i] * 0.5f) / total;
            float d = (center - sweep) / 0.34f;
            float glow = (float) Math.exp(-d * d);
            float halo = (float) Math.exp(-d * d * 0.18f);
            float mix = Math.min(1f, breathe + 0.52f * glow + 0.18f * halo);
            int color = ColorUtility.interpolate(VERSION_BLUE, VERSION_WHITE, mix);

            // fractional vertical drift keeps the motion smooth instead of stepping by pixels
            float yOff = (float) Math.sin(t * 1.9 + i * 0.55) * 0.7f;
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(0f, yOff);
            HudRendererUtility.drawText(graphics, cachedVersionChars[i], Math.round(fx), y,
                ColorUtility.withAlpha(color, alpha), false);
            pose.popMatrix();

            fx += cachedVersionWidths[i];
        }
    }

    public void render(GuiGraphics graphics, float partialTicks) {
        if (!Modules.enabled(Hud.class)) return;
        if (!logoLoaded) ensureLogo();

        // reveal once per join or toggle, forced done after 8s
        float introT = 1f;
        var mc0 = MinecraftWrapper.getWrapper();
        Object level = mc0.getLevel();
        if (level != lastLevel) {
            lastLevel = level;
            introStartMs = level != null ? System.currentTimeMillis() : 0L;
        }
        if (intro != lastIntroEnabled) {
            lastIntroEnabled = intro;
            if (intro && level != null) introStartMs = System.currentTimeMillis();
        }
        if (intro && logoLoaded && level != null && introStartMs > 0L) {
            long elapsed = System.currentTimeMillis() - introStartMs;
            if (elapsed > 8000L) {
                introT = 1f;
            } else {
                introT = Math.min(1f, elapsed * (float) introSpeed / 2400f);
            }
        }

        boolean showLogo = !"Text Only".equals(mode);
        boolean showText = !"Logo Only".equals(mode);

        float aspect = (float) LOGO_W / LOGO_H;
        int logoH = 11;
        int logoW = Math.max(8, Math.round(logoH * aspect));

        String text = (customText != null && !customText.isEmpty()) ? customText : "RaveX";
        String verStr = showVersion ? " " + RaveX.version : "";

        String userStr = "";
        if (showUser) {
            var p = mc0.getPlayer();
            if (p != null) {
                userStr = p.getName().getString();
            } else {
                userStr = "Player";
            }
        }
        String fpsVal = showFps ? String.valueOf(mc0.getFps()) : "";
        String fpsLabel = showFps ? " Fps" : "";
        String timeStr = showTime ? resolveRegionalLocalTime() : "";

        int sepGap = 9;
        int miniIcon = 9;
        int miniGap = 3;
        int contentW = 0;
        if (showLogo) contentW += logoW;
        if (showLogo && showText) contentW += 4;
        if (showText) {
            contentW += HudRendererUtility.textWidth(text) + HudRendererUtility.textWidth(verStr);
        }
        if (showUser && !userStr.isEmpty()) {
            contentW += sepGap + miniIcon + miniGap + HudRendererUtility.textWidth(userStr);
        }
        if (showFps) {
            contentW += sepGap + miniIcon + miniGap + HudRendererUtility.textWidth(fpsVal) + HudRendererUtility.textWidth(fpsLabel);
        }
        if (showTime) {
            contentW += sepGap + miniIcon + miniGap + HudRendererUtility.textWidth(timeStr);
        }

        int pw = contentW + (background ? 12 : 4);
        int ph = 16;
        setWidth(pw);
        setHeight(ph);

        int bx = getX(), by = getY();

        if (background) {
            float panelA = introT >= 1f ? 1f : ease(Math.min(1f, introT / 0.25f));
            HudRendererUtility.drawBackground(graphics, bx, by, pw, ph, panelA);
        }

        int cx = bx + (background ? 6 : 2);
        int ty = by + (ph - HudRendererUtility.fontHeight()) / 2;
        int alpha255 = Math.round(255 * (introT >= 1f ? 1f : window(introT, 0.2f, 0.7f)));
        int sepCol = ColorUtility.withAlpha(0xFFFFFF, Math.round(34 * (alpha255 / 255f)));
        int iconTint = ColorUtility.withAlpha(0xFFDCE3F5, alpha255);
        float iconY = by + (ph - miniIcon) * 0.5f;

        if (showLogo) {
            int ly = by + (ph - logoH) / 2;
            float logoScale = 1f;
            if (introT < 1f) {
                logoScale = 0.55f + 0.45f * window(introT, 0f, 0.45f);
            }
            if (logoScale != 1f) {
                graphics.pose().pushMatrix();
                float lcx = cx + logoW / 2f;
                float lcy = ly + logoH / 2f;
                graphics.pose().translate(lcx, lcy);
                graphics.pose().scale(logoScale, logoScale);
                graphics.pose().translate(-lcx, -lcy);
            }
            graphics.blit(LOGO, cx, ly, cx + logoW, ly + logoH, 0.0f, 1.0f, 0.0f, 1.0f);
            if (logoScale != 1f) {
                graphics.pose().popMatrix();
            }
            cx += logoW + (showText ? 4 : 0);
        }

        if (showText) {
            float textA = introT >= 1f ? 1f : window(introT, 0.25f, 0.65f);
            int tx = cx;
            HudRendererUtility.drawText(graphics, text, tx, ty,
                ColorUtility.withAlpha(textColor, Math.round(255 * textA)), false);
            tx += HudRendererUtility.textWidth(text);
            if (!verStr.isEmpty()) {
                float verA = introT >= 1f ? 1f : window(introT, 0.5f, 0.9f);
                drawVersionShimmer(graphics, verStr, tx, ty, verA);
                tx += HudRendererUtility.textWidth(verStr);
            }
            cx = tx;
        }

        if (showUser && !userStr.isEmpty()) {
            graphics.fill(cx + 4, by + 4, cx + 5, by + ph - 4, sepCol);
            cx += sepGap;
            ravex.utility.render.TextureLoaderUtility.drawCrispHudIcon(
                graphics, ravex.utility.render.TextureLoaderUtility.USER_HUD_ICON,
                cx, iconY, miniIcon, iconTint);
            cx += miniIcon + miniGap;
            HudRendererUtility.drawText(graphics, userStr, cx, ty, ColorUtility.withAlpha(0xFFE4E8F5, alpha255), false);
            cx += HudRendererUtility.textWidth(userStr);
        }

        if (showFps) {
            graphics.fill(cx + 4, by + 4, cx + 5, by + ph - 4, sepCol);
            cx += sepGap;
            ravex.utility.render.TextureLoaderUtility.drawCrispHudIcon(
                graphics, ravex.utility.render.TextureLoaderUtility.HUD_FPS_WHITE,
                cx, iconY, miniIcon, iconTint);
            cx += miniIcon + miniGap;
            HudRendererUtility.drawText(graphics, fpsVal, cx, ty, ColorUtility.withAlpha(0xFFF2F5FF, alpha255), false);
            cx += HudRendererUtility.textWidth(fpsVal);
            HudRendererUtility.drawText(graphics, fpsLabel, cx, ty, ColorUtility.withAlpha(0xFF9EA6BE, alpha255), false);
            cx += HudRendererUtility.textWidth(fpsLabel);
        }

        if (showTime) {
            graphics.fill(cx + 4, by + 4, cx + 5, by + ph - 4, sepCol);
            cx += sepGap;
            ravex.utility.render.TextureLoaderUtility.drawCrispHudIcon(
                graphics, ravex.utility.render.TextureLoaderUtility.CLOCK_HUD_ICON,
                cx, iconY, miniIcon, iconTint);
            cx += miniIcon + miniGap;
            HudRendererUtility.drawText(graphics, timeStr, cx, ty, ColorUtility.withAlpha(0xFFDCE2F2, alpha255), false);
        }
    }
}
