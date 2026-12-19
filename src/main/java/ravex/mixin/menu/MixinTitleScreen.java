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
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.Redirect;
import ravex.gui.proxy.ProxyConfigScreen;
import ravex.utility.render.Render2DUtility;
import ravex.utility.render.KawaseBlur;
import ravex.utility.render.ColorUtility;

import java.util.Random;
import ravex.modules.client.Settings;
import ravex.modules.client.MainMenu;
import ravex.utility.render.FontRenderUtility;
import ravex.modules.Modules;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.DynamicTexture;
import java.awt.image.BufferedImage;
import java.io.InputStream;

@Mixin(TitleScreen.class)
public abstract class MixinTitleScreen extends Screen {

    private static final Identifier RAVEX_LOGO = Identifier.fromNamespaceAndPath("ravex", "textures/ravexv2");
    private static final int LOGO_SRC_W = 1220;
    private static final int LOGO_SRC_H = 1396;
    private static boolean ravexLogoLoaded = false;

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

    private void ravex$draw3DText(GuiGraphics graphics, String text, int contentLeft, int contentCenterY, int targetContentH) {
        Settings settings = Modules.get(Settings.class);
        int accent = settings != null ? (settings.menuColor & 0x00FFFFFF) : 0x38B6FF;
        int textW = FontRenderUtility.getStringWidth(text);
        int padX = 10;
        int pillW = padX * 2 + textW;
        int pillH = targetContentH + 8;
        int pillX = contentLeft;
        int pillY = contentCenterY - pillH / 2;
        int radius = pillH / 2;
        KawaseBlur.drawAcrylic(graphics, pillX, pillY, pillW, pillH, radius, 1.0f);
        KawaseBlur.drawRoundedSolid(graphics, pillX, pillY, pillW, pillH, radius, ColorUtility.withAlpha(0x121926, 102));
        KawaseBlur.drawRoundedOutline(graphics, pillX, pillY, pillW, pillH, radius, 1.0f, ColorUtility.withAlpha(accent, 77));
        int fontHeight = FontRenderUtility.getFontHeight();
        int textY = pillY + (pillH - fontHeight) / 2;
        FontRenderUtility.drawString(graphics, text, pillX + padX, textY, 0xFFFFFFFF, true);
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
