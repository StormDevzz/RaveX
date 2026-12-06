package ravex.mixin.menu;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.ActiveTextCollector;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.Modules;
import ravex.modules.client.MainMenu;
import ravex.modules.client.Settings;
import ravex.utility.render.ColorUtility;
import ravex.utility.render.FontRenderUtility;
import ravex.utility.render.KawaseBlur;
import ravex.utility.render.Render2DUtility;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.Locale;

@Mixin(AbstractButton.class)
public abstract class MixinAbstractButton extends AbstractWidget {

    @Unique
    private static Boolean ravex$iasModLoaded = null;

    @Unique
    private static final Identifier RAVEX_IAS_ICON_ID = Identifier.fromNamespaceAndPath("ravex", "ias_account_icon");

    @Unique
    private static boolean ravex$iasIconReady = false;

    @Unique
    private float ravex$hoverAnim = 0.0f;

    @Unique
    private long ravex$lastHoverNs = 0L;

    @Unique
    private GuiGraphics ravex$frameGraphics = null;

    protected MixinAbstractButton(int x, int y, int width, int height, Component message) {
        super(x, y, width, height, message);
    }

    @Unique
    private static boolean ravex$isIasLoaded() {
        if (ravex$iasModLoaded == null) {
            try {
                ravex$iasModLoaded = FabricLoader.getInstance().isModLoaded("ias");
            } catch (Throwable ignored) {
                ravex$iasModLoaded = Boolean.FALSE;
            }
        }
        return ravex$iasModLoaded;
    }

    @Unique
    private boolean ravex$shouldStyleMainMenuButton() {
        if (!MainMenu.useCustomButtons()) return false;
        return MinecraftWrapper.getWrapper().getScreen() instanceof TitleScreen;
    }

    @Unique
    private boolean ravex$isOptionalIasButton() {
        if (!ravex$isIasLoaded()) return false;
        String cls = this.getClass().getName().toLowerCase(Locale.ROOT);
        if (cls.contains(".ias.") || cls.contains("account")) {
            return true;
        }
        // IAS also registers its TitleScreen account switcher as a 20x20 ImageButton
        return ((Object) this instanceof ImageButton) && this.getWidth() <= 24 && this.getHeight() <= 24;
    }

    @Unique
    private static void ravex$ensureIasIcon() {
        if (ravex$iasIconReady) return;
        ravex$iasIconReady = true;
        try {
            int sz = 48;
            BufferedImage img = new BufferedImage(sz, sz, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);

            // Clean centered user silhouette (head + shoulders)
            g.setColor(new Color(242, 248, 255, 255));
            g.fill(new Ellipse2D.Float(16.5f, 9.5f, 11.5f, 11.5f));

            Path2D.Float shoulders = new Path2D.Float();
            shoulders.moveTo(9.5f, 34.5f);
            shoulders.curveTo(9.5f, 25.5f, 15.0f, 23.0f, 22.25f, 23.0f);
            shoulders.curveTo(29.5f, 23.0f, 35.0f, 25.5f, 35.0f, 34.5f);
            shoulders.curveTo(35.0f, 36.2f, 33.8f, 37.2f, 32.0f, 37.2f);
            shoulders.lineTo(12.5f, 37.2f);
            shoulders.curveTo(10.7f, 37.2f, 9.5f, 36.2f, 9.5f, 34.5f);
            shoulders.closePath();
            g.fill(shoulders);

            // Subtle switch arrow arc in top-right corner
            g.setStroke(new BasicStroke(3.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            g.setColor(new Color(140, 215, 255, 255));
            g.draw(new Arc2D.Float(28.5f, 8.5f, 12.0f, 12.0f, 15.0f, 145.0f, Arc2D.OPEN));
            Path2D.Float arrow = new Path2D.Float();
            arrow.moveTo(40.5f, 11.5f);
            arrow.lineTo(41.5f, 16.0f);
            arrow.lineTo(36.8f, 15.2f);
            g.draw(arrow);

            g.dispose();

            NativeImage nativeImg = new NativeImage(sz, sz, false);
            for (int y = 0; y < sz; y++) {
                for (int x = 0; x < sz; x++) {
                    nativeImg.setPixel(x, y, img.getRGB(x, y));
                }
            }
            DynamicTexture tex = new DynamicTexture(() -> "ravex_ias_icon", nativeImg);
            Render2DUtility.setLinearSampler(tex);
            MinecraftWrapper.getWrapper().getTextureManager().register(RAVEX_IAS_ICON_ID, tex);
        } catch (Throwable ignored) {
            ravex$iasIconReady = false;
        }
    }

    @Unique
    private float ravex$stepHover() {
        long now = System.nanoTime();
        float dt = ravex$lastHoverNs == 0L ? 0.016f : Math.min(0.05f, (now - ravex$lastHoverNs) / 1_000_000_000f);
        ravex$lastHoverNs = now;
        float target = (this.active && this.isHoveredOrFocused()) ? 1.0f : 0.0f;
        ravex$hoverAnim += (target - ravex$hoverAnim) * Math.min(1.0f, dt * 14.0f);
        if (Math.abs(target - ravex$hoverAnim) < 0.002f) ravex$hoverAnim = target;
        return ravex$hoverAnim;
    }

    @Unique
    private void ravex$drawAcrylicButtonBox(GuiGraphics graphics) {
        int x = this.getX();
        int y = this.getY();
        int w = this.getWidth();
        int h = this.getHeight();
        float a = Math.max(0.0f, Math.min(1.0f, this.alpha));
        if (w <= 0 || h <= 0 || a <= 0.005f) return;

        float hover = ravex$stepHover();
        int radius = Math.max(3, Math.min(6, Math.min(w, h) / 2));

        Settings settings = Modules.get(Settings.class);
        int accent = settings != null ? (settings.menuColor & 0x00FFFFFF) : 0x38B6FF;
        int ar = (accent >> 16) & 0xFF;
        int ag = (accent >> 8) & 0xFF;
        int ab = accent & 0xFF;

        // 1. Single seamless rounded polygon with real GPU Acrylic Blur
        boolean blurred = KawaseBlur.drawAcrylic(graphics, x, y, w, h, radius, a);

        // 2. Single seamless rounded frosted glass tint (no 9-slice corner/rect seams)
        float baseTint = blurred ? (0.38f - 0.10f * hover) : (0.68f - 0.10f * hover);
        if (!this.active) baseTint += 0.14f;
        int tintColor = ColorUtility.withAlpha(0x0A101E, Math.round(baseTint * a * 255f));
        KawaseBlur.drawRoundedSolid(graphics, x, y, w, h, radius, tintColor);

        // 3. Subtle unified accent wash on hover
        if (hover > 0.01f && this.active) {
            int washAlpha = Math.round(36f * hover * a);
            KawaseBlur.drawRoundedSolid(graphics, x, y, w, h, radius, (washAlpha << 24) | accent);
        }

        // 4. Smooth SDF rounded border (frost rim at rest -> glowing accent rim on hover)
        int borderColor;
        if (!this.active) {
            borderColor = ColorUtility.withAlpha(0x8090A8, Math.round(45f * a));
        } else {
            int r = Math.round(0xB8 + (Math.min(255, ar + 55) - 0xB8) * hover);
            int g = Math.round(0xDC + (Math.min(255, ag + 55) - 0xDC) * hover);
            int b = Math.round(0xFF + (Math.min(255, ab + 55) - 0xFF) * hover);
            int ba = Math.round((82f + 125f * hover) * a);
            borderColor = (ba << 24) | (r << 16) | (g << 8) | b;
        }
        KawaseBlur.drawRoundedOutline(graphics, x, y, w, h, radius, 1.0f, borderColor);
    }

    @Inject(method = "renderWidget", at = @At("HEAD"), cancellable = true)
    private void ravex$renderOptionalIasButton(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        if (!ravex$shouldStyleMainMenuButton() || !ravex$isOptionalIasButton()) return;
        ci.cancel();

        ravex$drawAcrylicButtonBox(graphics);
        ravex$ensureIasIcon();
        if (ravex$iasIconReady) {
            int iconSz = Math.min(14, Math.min(this.getWidth(), this.getHeight()) - 4);
            int ix = this.getX() + (this.getWidth() - iconSz) / 2;
            int iy = this.getY() + (this.getHeight() - iconSz) / 2;
            int alphaByte = Math.max(4, Math.min(255, Math.round(this.alpha * (this.active ? 245f : 130f))));
            graphics.blit(RenderPipelines.GUI_TEXTURED, RAVEX_IAS_ICON_ID,
                ix, iy, 0.0f, 0.0f, iconSz, iconSz, 48, 48, 48, 48, (alphaByte << 24) | 0x00FFFFFF);
        }
        this.handleCursor(graphics);
    }

    @Inject(method = "renderDefaultSprite", at = @At("HEAD"), cancellable = true)
    private void ravex$renderAcrylicButton(GuiGraphics graphics, CallbackInfo ci) {
        if (!ravex$shouldStyleMainMenuButton()) {
            this.ravex$frameGraphics = null;
            return;
        }
        ci.cancel();
        this.ravex$frameGraphics = graphics;
        ravex$drawAcrylicButtonBox(graphics);
    }

    @Inject(method = "renderDefaultLabel", at = @At("HEAD"), cancellable = true)
    private void ravex$renderAcrylicLabel(ActiveTextCollector collector, CallbackInfo ci) {
        if (!ravex$shouldStyleMainMenuButton() || this.ravex$frameGraphics == null) return;
        ci.cancel();

        String text = this.getMessage().getString();
        if (text.isEmpty()) return;

        int x = this.getX();
        int y = this.getY();
        int w = this.getWidth();
        int h = this.getHeight();
        float a = Math.max(0.0f, Math.min(1.0f, this.alpha));
        int alphaByte = Math.max(4, Math.min(255, Math.round(a * 255f)));

        var font = MinecraftWrapper.getWrapper().getFont();
        Component comp = FontRenderUtility.getTextComponent(text);
        int rawW = font.width(comp);
        int maxW = Math.max(8, w - 10);
        float scale = rawW > maxW && rawW > 0 ? Math.max(0.65f, maxW / (float) rawW) : 1.0f;
        int drawW = Math.round(rawW * scale);
        int drawH = Math.round(font.lineHeight * scale);
        int tx = x + (w - drawW) / 2;
        int ty = y + (h - drawH) / 2;

        int rgb;
        if (!this.active) {
            rgb = 0x7A8599;
        } else {
            float hover = this.ravex$hoverAnim;
            int r = Math.round(0xE4 + (0xFF - 0xE4) * hover);
            int g = Math.round(0xEE + (0xFF - 0xEE) * hover);
            int b = 0xFF;
            rgb = (r << 16) | (g << 8) | b;
        }
        int color = (alphaByte << 24) | rgb;
        if (Math.abs(scale - 1.0f) < 0.001f) {
            this.ravex$frameGraphics.drawString(font, comp, tx, ty, color, true);
        } else {
            var pose = this.ravex$frameGraphics.pose();
            pose.pushMatrix();
            pose.translate((float) tx, (float) ty);
            pose.scale(scale, scale);
            this.ravex$frameGraphics.drawString(font, comp, 0, 0, color, true);
            pose.popMatrix();
        }
    }

    @Inject(method = "renderWidget", at = @At("TAIL"))
    private void ravex$clearFrameGraphics(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        this.ravex$frameGraphics = null;
    }
}
