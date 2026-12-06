package ravex.mixin.menu;

import net.minecraft.client.gui.GuiGraphics;
import ravex.mcwrapper.MinecraftWrapper;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.components.SplashRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.RenderPipelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Redirect;
import ravex.gui.proxy.ProxyConfigScreen;
import ravex.utility.render.Render2DUtility;

import java.util.Random;
import ravex.modules.client.Settings;
import ravex.modules.client.MainMenu;
import ravex.utility.render.FontRenderUtility;
import ravex.modules.Modules;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.DynamicTexture;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;

@Mixin(TitleScreen.class)
public abstract class MixinTitleScreen extends Screen {

    private static final Identifier RAVEX_LOGO = Identifier.fromNamespaceAndPath("ravex", "textures/ravexv2");
    private static final int LOGO_SRC_W = 1220;
    private static final int LOGO_SRC_H = 1396;
    private static boolean ravexLogoLoaded = false;

    private static final Identifier VERSION_3D_ID = Identifier.fromNamespaceAndPath("ravex", "version_3d");
    private static String version3DText;
    private static int version3DAccent;
    private static int version3DTexW;
    private static int version3DTexH;
    private static float version3DContentX;
    private static float version3DContentY;
    private static float version3DContentW;
    private static float version3DContentH;
    private static boolean version3DLoaded = false;

    @Shadow
    private SplashRenderer splash;

    private String ravexSplashText = "RaveX on top!";

    protected MixinTitleScreen(Component title) {
        super(title);
    }

    private static boolean ravex$mainMenuEnabled() {
        return Modules.enabled(MainMenu.class);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void onInit(CallbackInfo ci) {
        if (!ravex$mainMenuEnabled()) return;
        String[] ravexSplashes = {
                "Малая Токмачка бухает",
                "Зелебобашаламетбимба",
                "Александр Лобанов",
                "Этот клиент сделан с нуля!",
                "А вот дага фурэ фэмбой!",
                "джээной мост буст",
                "Подожди 2 секунды",
                "Олденбург бухает",
                "рваный хуй",
                "попбоб забустил",
                "бублик бимп",
                "сэр",
                "HvH 1.12.2?",
                "RaveX on top!",
                "VoltHack?",
                "хачапури",
                "Buttery smooth rendering!",
                "Unmatched design aesthetics!",
                "Akrien 1.12.2?",
                "Xiaomi 13t Pro",
                "RaveX - Open Source client :3",
                "RaveX on top",
                "Buy minecraft license",
                "1000 IQ play",
                "CelkaPasta",
                "1 IQ play",
                "larper",
                "mister larper",
                "doxxxxxxx",
                "ur sigma"
        };

        try {
            Random random = new Random();
            ravexSplashText = ravexSplashes[random.nextInt(ravexSplashes.length)];
        } catch (Exception e) {
            ravexSplashText = "RaveX Client!";
        }

        ravex.utility.network.GithubUtility.fetchRawContent("StormDevzz", "RaveX", "main", "splashes.txt")
                .thenAccept(content -> {
                    if (content != null && !content.isBlank()) {
                        String[] onlineSplashes = content.split("\\r?\\n");
                        java.util.List<String> validSplashes = java.util.Arrays.stream(onlineSplashes)
                                .map(String::trim)
                                .filter(s -> !s.isEmpty() && !s.startsWith("#"))
                                .toList();
                        if (!validSplashes.isEmpty()) {
                            Random random = new Random();
                            ravexSplashText = validSplashes.get(random.nextInt(validSplashes.size()));
                        }
                    }
                })
                .exceptionally(ex -> null);

        this.splash = null;

        this.addRenderableWidget(Button.builder(
            Component.literal("Proxy Config"),
            btn -> MinecraftWrapper.getInstance().setScreen(new ProxyConfigScreen((TitleScreen)(Object)this))
        ).bounds(this.width / 2 + 104, this.height / 4 + 72, 100, 20).build());

        int cornerX = 8;
        int cornerY = this.height - 80;
        this.addRenderableWidget(Button.builder(
            Component.literal("Website"),
            btn -> {
                try {
                    net.minecraft.util.Util.getPlatform().openUri("https://ravex-community.vercel.app/");
                } catch (Throwable ignored) {}
            }
        ).bounds(cornerX, cornerY, 110, 20).build());

        this.addRenderableWidget(Button.builder(
            Component.literal(ravex.utility.misc.LanguageUtility.t("cl_button")),
            btn -> MinecraftWrapper.getInstance().setScreen(new ravex.gui.changelog.ChangelogScreen((TitleScreen)(Object)this))
        ).bounds(cornerX, cornerY + 24, 110, 20).build());

        this.addRenderableWidget(Button.builder(
            Component.literal(ravex.utility.misc.LanguageUtility.t("upd_button")),
            btn -> MinecraftWrapper.getInstance().setScreen(new ravex.gui.update.UpdateScreen((TitleScreen)(Object)this))
        ).bounds(cornerX, cornerY + 48, 110, 20).build());

        for (GuiEventListener child : java.util.List.copyOf(this.children())) {
            if (child instanceof Button button) {
                String message = button.getMessage().getString();
                if (message.contains("Copyright") || message.contains("Mojang")) {
                    this.removeWidget(button);
                }
            }
        }
    }

    @Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/GuiGraphics;drawString(Lnet/minecraft/client/gui/Font;Ljava/lang/String;III)V"))
    private void ravex$cancelVanillaVersionLine(GuiGraphics graphics, Font font, String text, int x, int y, int color) {
        if (ravex$mainMenuEnabled() && text != null && text.startsWith("Minecraft ")) {
            return;
        }
        graphics.drawString(font, text, x, y, color);
    }

    private void ravex$ensureLogo() {
        if (ravexLogoLoaded) return;
        String path = "/assets/ravex/textures/ravexv2.png";
        try (InputStream stream = MixinTitleScreen.class.getResourceAsStream(path)) {
            if (stream == null) return;
            BufferedImage src = javax.imageio.ImageIO.read(stream);
            if (src == null) return;
            // Bleed edge RGB into transparent pixels so GPU linear filtering never produces white fringe
            BufferedImage clean = ravex.utility.render.MenuBackgroundUtility.bleedAlphaEdges(src, 4);
            int w = clean.getWidth();
            int h = clean.getHeight();
            NativeImage image = new NativeImage(w, h, false);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    image.setPixel(x, y, clean.getRGB(x, y));
                }
            }
            DynamicTexture tex = new DynamicTexture(() -> "ravexv2_menu", image);
            Render2DUtility.setLinearSampler(tex);
            MinecraftWrapper.getWrapper().getTextureManager().register(RAVEX_LOGO, tex);
            ravexLogoLoaded = true;
        } catch (Exception ignored) {
        }
    }

    private static java.awt.Font ravex$loadAwtFont(float size) {
        String path = "/assets/ravex/font/space_grotesk_bold.ttf";
        try (InputStream stream = MixinTitleScreen.class.getResourceAsStream(path)) {
            if (stream != null) {
                return java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, stream).deriveFont(size);
            }
        } catch (Exception ignored) {
        }
        return new java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.BOLD, (int) size);
    }

    private void ravex$ensureVersion3D(String text, int accentRgb) {
        if (version3DLoaded && text.equals(version3DText) && accentRgb == version3DAccent) return;

        // 3x scale = exact 1:1 physical pixels on 2K (GUI scale 3) and crisp 1.5x supersampling on 1080p (GUI scale 2)
        final int ss = 3;
        final float fontSize = 27.0f;
        final int pillH = 13 * ss; // 39px
        final int padX = 7 * ss;   // 21px
        final int dotD = 4 * ss;   // 12px
        final int dotGap = 4 * ss; // 12px
        final int glowPad = 6 * ss; // 18px outer margin for soft neon bloom

        int ar = (accentRgb >> 16) & 0xFF;
        int ag = (accentRgb >> 8) & 0xFF;
        int ab = accentRgb & 0xFF;

        java.awt.Font awtFont = ravex$loadAwtFont(fontSize);
        BufferedImage measureImg = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        Graphics2D mg = measureImg.createGraphics();
        mg.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        mg.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        mg.setFont(awtFont);
        FontRenderContext frc = mg.getFontRenderContext();
        GlyphVector gv = awtFont.createGlyphVector(frc, text);
        Rectangle2D textBounds = gv.getVisualBounds();
        mg.dispose();

        int textW = (int) Math.ceil(textBounds.getWidth());
        int pillW = padX + dotD + dotGap + textW + padX;
        int imgW = pillW + glowPad * 2;
        int imgH = pillH + glowPad * 2;
        float arc = pillH;

        BufferedImage img = new BufferedImage(imgW, imgH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.setFont(awtFont);

        java.awt.geom.RoundRectangle2D.Float pillShape =
                new java.awt.geom.RoundRectangle2D.Float(glowPad, glowPad, pillW, pillH, arc, arc);

        // 1. Soft outer neon bloom around the pill
        for (int i = 5; i >= 1; i--) {
            float exp = i * 2.2f;
            int alpha = Math.round((6 - i) * 7.5f);
            g.setColor(new Color(ar, ag, ab, alpha));
            g.fill(new java.awt.geom.RoundRectangle2D.Float(
                    glowPad - exp, glowPad - exp, pillW + exp * 2f, pillH + exp * 2f,
                    arc + exp * 2f, arc + exp * 2f));
        }

        // 2. Semi-transparent frosted glass tint so live GPU Acrylic Blur shines through the pill
        GradientPaint bgGrad = new GradientPaint(
                glowPad, glowPad, new Color(
                        Math.min(255, 16 + ar / 10),
                        Math.min(255, 24 + ag / 10),
                        Math.min(255, 42 + ab / 8), 118),
                glowPad + pillW, glowPad + pillH, new Color(
                        Math.min(255, 10 + ar / 16),
                        Math.min(255, 15 + ag / 14),
                        Math.min(255, 28 + ab / 12), 142)
        );
        g.setPaint(bgGrad);
        g.fill(pillShape);

        // 3. Delicate top specular glass reflection clipped inside pill
        java.awt.Shape oldClip = g.getClip();
        g.setClip(pillShape);
        GradientPaint sheenGrad = new GradientPaint(
                glowPad, glowPad, new Color(255, 255, 255, 36),
                glowPad, glowPad + pillH * 0.55f, new Color(255, 255, 255, 0)
        );
        g.setPaint(sheenGrad);
        g.fillRect(glowPad, glowPad, pillW, (int) Math.ceil(pillH * 0.58f));

        // Subtle left radial accent glow behind the status dot
        float dotCx = glowPad + padX + dotD * 0.5f;
        float dotCy = glowPad + pillH * 0.5f;
        java.awt.RadialGradientPaint dotAura = new java.awt.RadialGradientPaint(
                dotCx, dotCy, dotD * 2.4f,
                new float[]{0.0f, 1.0f},
                new Color[]{new Color(ar, ag, ab, 95), new Color(ar, ag, ab, 0)}
        );
        g.setPaint(dotAura);
        g.fill(new java.awt.geom.Ellipse2D.Float(dotCx - dotD * 2.4f, dotCy - dotD * 2.4f, dotD * 4.8f, dotD * 4.8f));
        g.setClip(oldClip);

        // 4. Crisp luminous pill border
        int brTop = Math.min(255, ar + (255 - ar) * 45 / 100);
        int bgTop = Math.min(255, ag + (255 - ag) * 45 / 100);
        int bbTop = Math.min(255, ab + (255 - ab) * 45 / 100);
        GradientPaint borderGrad = new GradientPaint(
                glowPad, glowPad, new Color(brTop, bgTop, bbTop, 210),
                glowPad, glowPad + pillH, new Color(ar, ag, ab, 115)
        );
        g.setPaint(borderGrad);
        g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.RoundRectangle2D.Float(
                glowPad + 1.3f, glowPad + 1.3f, pillW - 2.6f, pillH - 2.6f, arc - 2.6f, arc - 2.6f));

        // 5. Glowing accent status dot
        g.setColor(new Color(brTop, bgTop, bbTop, 255));
        g.fill(new java.awt.geom.Ellipse2D.Float(dotCx - dotD * 0.42f, dotCy - dotD * 0.42f, dotD * 0.84f, dotD * 0.84f));
        g.setColor(new Color(255, 255, 255, 220));
        g.fill(new java.awt.geom.Ellipse2D.Float(dotCx - dotD * 0.18f, dotCy - dotD * 0.22f, dotD * 0.34f, dotD * 0.34f));

        // 6. Crisp metallic white-to-ice-accent version text with soft micro-glow
        float textLeft = glowPad + padX + dotD + dotGap - (float) textBounds.getX();
        float textBaseY = glowPad + (pillH - (float) textBounds.getHeight()) * 0.5f - (float) textBounds.getY();
        GlyphVector drawGv = awtFont.createGlyphVector(g.getFontRenderContext(), text);
        java.awt.Shape textOutline = drawGv.getOutline(textLeft, textBaseY);

        g.setColor(new Color(0, 0, 0, 125));
        g.fill(java.awt.geom.AffineTransform.getTranslateInstance(0, 1.8).createTransformedShape(textOutline));

        g.setStroke(new BasicStroke(3.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(ar, ag, ab, 55));
        g.draw(textOutline);

        int trBot = Math.min(255, 196 + ar / 5);
        int tgBot = Math.min(255, 214 + ag / 6);
        int tbBot = Math.min(255, 232 + ab / 10);
        GradientPaint textGrad = new GradientPaint(
                textLeft, glowPad + pillH * 0.18f, new Color(255, 255, 255, 255),
                textLeft, glowPad + pillH * 0.85f, new Color(trBot, tgBot, tbBot, 255)
        );
        g.setPaint(textGrad);
        g.fill(textOutline);

        g.dispose();

        NativeImage nativeImg = new NativeImage(imgW, imgH, false);
        for (int y = 0; y < imgH; y++) {
            for (int x = 0; x < imgW; x++) {
                nativeImg.setPixel(x, y, img.getRGB(x, y));
            }
        }

        DynamicTexture tex = new DynamicTexture(() -> "ravex_version_3d", nativeImg);
        Render2DUtility.setLinearSampler(tex);
        MinecraftWrapper.getWrapper().getTextureManager().register(VERSION_3D_ID, tex);

        version3DText = text;
        version3DAccent = accentRgb;
        version3DTexW = imgW;
        version3DTexH = imgH;
        version3DContentX = glowPad;
        version3DContentY = glowPad;
        version3DContentW = pillW;
        version3DContentH = pillH;
        version3DLoaded = true;
    }

    private void ravex$draw3DText(GuiGraphics graphics, String text, int contentLeft, int contentCenterY, int targetContentH) {
        Settings settings = Modules.get(Settings.class);
        int accent = settings != null ? (settings.menuColor & 0x00FFFFFF) : 0x38B6FF;
        ravex$ensureVersion3D(text, accent);
        if (!version3DLoaded || version3DContentH <= 0f) return;

        float scale = targetContentH / version3DContentH;
        int pillW = Math.round(version3DContentW * scale);
        int pillH = Math.round(version3DContentH * scale);
        int pillX = contentLeft;
        int pillY = Math.round(contentCenterY - pillH * 0.5f);
        ravex.utility.render.KawaseBlur.drawAcrylic(graphics, pillX, pillY, pillW, pillH, pillH / 2, 1.0f);

        int drawW = Math.round(version3DTexW * scale);
        int drawH = Math.round(version3DTexH * scale);
        int drawX = Math.round(contentLeft - version3DContentX * scale);
        int drawY = Math.round(contentCenterY - (version3DContentY + version3DContentH * 0.5f) * scale);
        graphics.blit(RenderPipelines.GUI_TEXTURED, VERSION_3D_ID,
                drawX, drawY, 0f, 0f, drawW, drawH, version3DTexW, version3DTexH, version3DTexW, version3DTexH);
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void onRender(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (!ravex$mainMenuEnabled()) return;
        var mc = MinecraftWrapper.getInstance();
        var font = mc.font;
        if (font == null)
            return;

        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();

        if (ravexSplashText != null && !ravexSplashText.isEmpty()) {
            long millis = System.currentTimeMillis();
            Component splashComponent = FontRenderUtility.getTextComponent(ravexSplashText);

            float basePulse = (float) Math.sin((double) (millis % 1500L) / 1500.0 * Math.PI * 2.0);
            float scale = 1.8F - Math.abs(basePulse * 0.15F);
            scale = scale * 100.0F / (float) (font.width(splashComponent) + 32);

            double wave = Math.sin((double) (millis % 3500L) / 3500.0 * Math.PI * 2.0);
            int r = (int) (40 + wave * 20);
            int g = (int) (100 + wave * 30);
            int b = (int) (225 + wave * 30);
            int activeBlueColor = 0xFF000000 | (r << 16) | (g << 8) | b;
            int shadowColor = 0xAA050520;

            var pose = graphics.pose();
            pose.pushMatrix();

            pose.translate((float) (width / 2 + 90), 70.0F);

            float rotationAngle = -20.0F + (float) Math.sin((double) (millis % 4000L) / 4000.0 * Math.PI * 2.0) * 2.0F;
            pose.rotate((float) Math.toRadians(rotationAngle));
            pose.scale(scale, scale);

            graphics.drawCenteredString(font, splashComponent, 1, -7, shadowColor);
            graphics.drawCenteredString(font, splashComponent, 0, -8, activeBlueColor);

            pose.popMatrix();
        }

        ravex$ensureLogo();

        int logoH = 40;
        int logoW = (int) (logoH * (float) LOGO_SRC_W / LOGO_SRC_H);
        int textX = 8;
        if (ravexLogoLoaded) {
            graphics.blit(RAVEX_LOGO, 8, 6, 8 + logoW, 6 + logoH, 0.0f, 1.0f, 0.0f, 1.0f);
            textX = 8 + logoW + 8;
        }

        FontRenderUtility.drawString(graphics, "Rave", textX, 8, 0xFFFFFFFF, true);
        int raveW = FontRenderUtility.getStringWidth("Rave");
        FontRenderUtility.drawString(graphics, "X", textX + raveW, 8, Modules.get(Settings.class).menuColor, true);
        int xW = FontRenderUtility.getStringWidth("X");
        FontRenderUtility.drawString(graphics, " Client", textX + raveW + xW, 8, 0xFFFFFFFF, true);
        int buildY = 24;
        FontRenderUtility.drawString(graphics, "Build:", textX, buildY, 0xFF9AA4B8, true);
        int buildLabelW = FontRenderUtility.getStringWidth("Build:");
        int buildCenterY = buildY + FontRenderUtility.getFontHeight() / 2;
        ravex$draw3DText(graphics, ravex.RaveX.version, textX + buildLabelW + 5, buildCenterY, 13);

        // update date in the corner
        ravex.manager.ChangelogManager.Entry latestHistory = ravex.manager.ChangelogManager.INSTANCE.getLatest();
        if (latestHistory != null && latestHistory.date != null && !latestHistory.date.isEmpty()) {
            String updateLabel = ravex.utility.misc.LanguageUtility.t("last_update", latestHistory.date);
            int updateW = FontRenderUtility.getStringWidth(updateLabel);
            FontRenderUtility.drawString(graphics, updateLabel, width - updateW - 8, height - 36, 0xFF9AA4B8, true);
        }

        String quoteLine1 = "§7\"The ultimate utility client\"";
        String quoteLine2 = "§fRaveX Client | Premium Edition";

        int w1 = font.width(quoteLine1);
        int w2 = font.width(quoteLine2);

        FontRenderUtility.drawString(graphics, quoteLine1, width - w1 - 8, height - 24, 0xFFFFFF, true);
        FontRenderUtility.drawString(graphics, quoteLine2, width - w2 - 8, height - 12, 0xFFFFFF, true);
    }
}
