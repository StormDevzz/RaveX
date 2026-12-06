package ravex.gui.clickgui;
import ravex.utility.misc.ScreenUtility;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import ravex.utility.render.ColorUtility;
import ravex.manager.ModuleManager;
import ravex.utility.render.FontRenderUtility;
import ravex.utility.render.Render2DUtility;
import ravex.utility.render.animate.AnimationUtility;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import ravex.manager.LayoutManager;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.modules.client.ClickGui;

import ravex.modules.Modules;

public class ClickGUI extends Screen {
    public static ModuleButton bindingModuleButton = null;
    // bumped each frame so panels can cache their visible list
    public static long frameId = 0L;
    public static String hoveredDescription = null;
    public static String searchQuery = "";
    public static ravex.parameter.ColorParameter activeColorParameter = null;
    public static ColorPaletteModal activeColorPalette = null;
    public static ParameterElement activeStringParameterElement = null;
    public static ParameterElement activeNumberParameterElement = null;
    public static ParameterElement activeKeybindElement = null;
    public static boolean isDraggingSlider = false;
    public static float bindReveal = 0f;
    private static ClickGUI INSTANCE = null;
    private static boolean scaleAnimating = false;

    public static boolean isScaleAnimating() {
        return scaleAnimating;
    }

    public static ClickGUI getOrCreate() {
        if (INSTANCE == null) {
            INSTANCE = new ClickGUI();
        } else {
            INSTANCE.prepareForOpen();
        }
        return INSTANCE;
    }

    public static Identifier getCategoryTexture(String cat) {
        return ravex.utility.render.TextureLoaderUtility.getCategoryTexture(cat);
    }

    public static Identifier getSearchTexture() {
        return ravex.utility.render.TextureLoaderUtility.getSearchTexture();
    }


    private final List<CategoryPanel> panels = new ArrayList<>();
    private long initTime;
    private double smoothedMaxH = 200.0;
    private int panelStartY = 65;
    private float currentScale = -1;

    private boolean closing = false;
    private long closingStartTime = 0;
    private boolean layoutDirty = false;
    private boolean layoutSavedOnClose = false;
    private float tooltipAlpha = 0.0f;
    private String activeTooltipText = "";

    private boolean searchFocused = false;
    private float searchAnimProgress = 0f;
    private float searchExpandAnim = 0f;
    private float searchResultAnim = 0f;
    private long lastSearchAnimNanos = 0L;
    private long searchLastUpdate = System.currentTimeMillis();
    private String searchBeforeEdit = "";
    private int searchCursorCounter = 0;
    private int searchCursor = 0;
    private int searchSelAnchor = 0;
    private int searchScrollX = 0;
    private boolean searchDragging = false;
    private long lastSearchClickMs = 0L;
    private float searchBarOpenAnim = 0f;
    private float toolbarAnim = 0f;
    private float descPanelAnim = 0f;
    private float glowAnim = 0f;
    private float particlesAnim = 0f;
    private float tipsAnim = 0f;
    private float gearTipAnim = 0f;

    private boolean macrosHovered;
    private boolean profilesHovered;
    private boolean configsHovered;
    private boolean resetLayoutHovered;
    private boolean hudEditorHovered;
    private final float[] toolbarHover = new float[5];
    private final float[] toolbarHoverFrom = new float[5];
    private final float[] toolbarHoverTarget = new float[5];
    private final long[] toolbarHoverStart = new long[5];

    private final float[] starX   = new float[120];
    private final float[] starY   = new float[120];
    private final float[] starVx  = new float[120];
    private final float[] starVy  = new float[120];
    private final float[] starAlpha = new float[120];
    private final float[] starSize  = new float[120];
    private boolean starsInit = false;
    private String lastParticleType = "";
    private float lastParticleSpeed = 0;
    private float lastParticleSize = 0;

    private long lastStarTick = 0;
    private int cachedActiveColor = 0xFF40A9F8;

    public ClickGUI() {
        super(Component.literal(ravex.utility.misc.LanguageUtility.t("gui_title")));
        INSTANCE = this;
        this.initTime = System.currentTimeMillis();
        scaleAnimating = true;

        int panelW = (int) ModuleManager.get(ravex.modules.client.ClickGui.class).panelWidth;
        int spacing = 10;
        int panelIndex = 0;
        for (String cat : new String[]{"Combat","Render","Player","Movement","Misc","World","Client","HUD","Custom"}) {
            boolean hasModules = ModuleManager.INSTANCE.getByCategory(cat).stream().anyMatch(m -> !m.isHud());
            if (!hasModules) continue;
            int px = 20 + panelIndex * (panelW + spacing);
            int py = 65;
            CategoryPanel p = new CategoryPanel(cat, px, py);
            panels.add(p);
            panelIndex++;
        }
    }

    public void prepareForOpen() {
        this.initTime = System.currentTimeMillis();
        this.closing = false;
        this.closingStartTime = 0L;
        this.layoutSavedOnClose = false;
        this.currentScale = -1f;
        this.tooltipAlpha = 0.0f;
        this.activeTooltipText = "";
        hoveredDescription = null;
        this.searchFocused = false;
        this.searchAnimProgress = 0f;
        this.searchExpandAnim = searchQuery.isEmpty() ? 0f : 1f;
        this.searchResultAnim = searchQuery.isEmpty() ? 0f : 1f;
        this.lastSearchAnimNanos = 0L;
        this.searchCursor = searchQuery.length();
        this.searchSelAnchor = this.searchCursor;
        this.searchScrollX = 0;
        this.searchDragging = false;
        this.lastSearchClickMs = 0L;
        this.searchBarOpenAnim = 0f;
        this.toolbarAnim = 0f;
        this.descPanelAnim = 0f;
        this.particlesAnim = 0f;
        this.tipsAnim = 0f;
        this.gearTipAnim = 0f;
        bindReveal = 0f;
        activeColorParameter = null;
        activeColorPalette = null;
        activeStringParameterElement = null;
        activeNumberParameterElement = null;
        activeKeybindElement = null;
        bindingModuleButton = null;
        isDraggingSlider = false;
        scaleAnimating = true;
        for (int i = 0; i < 5; i++) {
            toolbarHover[i] = 0f;
            toolbarHoverFrom[i] = 0f;
            toolbarHoverTarget[i] = 0f;
            toolbarHoverStart[i] = 0L;
        }
        for (CategoryPanel p : panels) {
            p.onGuiOpen();
        }
    }

    @Override
    protected void init() {
        int panelW = (int) ModuleManager.get(ravex.modules.client.ClickGui.class).panelWidth;
        int spacing = 10;
        int num = panels.size();

        float totalW = num * panelW + (num - 1) * spacing;
        float startX = Math.max(10, (this.width - totalW) / 2f);
        float startY = Math.max(65, (this.height - Math.min(this.height * 0.75f, getMaxPanelHeight())) / 2f);
        this.panelStartY = (int) startY;

        Map<String, double[]> layout = LayoutManager.INSTANCE.load();

        for (int i = 0; i < num; i++) {
            CategoryPanel p = panels.get(i);
            if (p.isCustomPosition()) {
                continue;
            }
            if (layout.containsKey(p.getCategory())) {
                double[] pos = layout.get(p.getCategory());
                p.setX((int) Math.round(pos[0]));
                p.setY((int) Math.round(pos[1]));
                p.setCustomPosition(true);
            } else {
                int px = (int) (startX + i * (panelW + spacing));
                int py = (int) startY;
                p.setX(px);
                p.setY(py);
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int getMaxPanelHeight() {
        int maxH = 150;
        for (CategoryPanel panel : panels) {
            int h = panel.getBaseHeight(searchQuery);
            if (h > maxH) maxH = h;
        }
        return maxH;
    }

    private float getResponsiveScale() {
        float target = (float) ModuleManager.get(ravex.modules.client.ClickGui.class).guiScale;
        if (currentScale < 0) {
            currentScale = target;
        }
        if (isDraggingSlider) {

        } else {

            currentScale += (target - currentScale) * 0.15f;
            if (Math.abs(currentScale - target) < 0.001f) {
                currentScale = target;
            }
        }
        return currentScale;
    }

    private int getToolbarHeight() {
        return (int)(20 * Math.max(0.65f, getResponsiveScale()));
    }

    private int getToolbarY() {
        return Math.max(4, panelStartY - getToolbarHeight() - 14);
    }

    private int getSearchBarHeight() {
        return 20;
    }

    private int getSearchBarWidth() {
        float expandEase = searchExpandAnim * searchExpandAnim * (3f - 2f * searchExpandAnim);
        int targetW = Math.round(AnimationUtility.lerp(184f, 246f, expandEase));
        return Math.min(targetW, Math.max(120, this.width - 60));
    }

    private int getSearchBarY() {
        int openOffset = (int)((1f - searchBarOpenAnim) * -18f);
        return Math.max(4, getToolbarY() - getSearchBarHeight() - 8) + openOffset;
    }

    private int[] getToolbarLayout() {
        float btnScale = Math.max(0.65f, getResponsiveScale());
        int mgH = (int)(20 * btnScale);
        int mgGap = (int)(40 * btnScale);
        String[] labs = { ravex.utility.misc.LanguageUtility.t("gui_macros"), ravex.utility.misc.LanguageUtility.t("gui_profiles"), ravex.utility.misc.LanguageUtility.t("gui_configs"), ravex.utility.misc.LanguageUtility.t("gui_reset"), ravex.utility.misc.LanguageUtility.t("gui_hud") };
        int textPad = 12;
        int maxTextW = 0;
        for (String lab : labs) {
            maxTextW = Math.max(maxTextW, FontRenderUtility.getStringWidth(lab));
        }
        int mgW = Math.max((int)(44 * btnScale), maxTextW + textPad * 2);
        int totalBtnW = 5 * mgW + 4 * mgGap;
        int mgX = (this.width - totalBtnW) / 2;
        int mgY = getToolbarY();
        return new int[]{ mgX, mgY, mgW, mgH, mgGap };
    }

    private float getAdaptiveScale() {
        long elapsed = System.currentTimeMillis() - initTime;
        float animProgress = Math.min(1.0f, elapsed / 120.0f);
        float animScale;
        if (animProgress < 0.5f) {
            animScale = 2 * animProgress * animProgress;
        } else {
            animScale = 1 - (float)Math.pow(-2 * animProgress + 2, 2) / 2;
        }

        if (closing) {
            long closingElapsed = System.currentTimeMillis() - closingStartTime;
            float closingProgress = Math.min(1.0f, closingElapsed / 150.0f);
            float easeIn = closingProgress * closingProgress;
            animScale = 1.0f + easeIn * 1.5f;
        }

        float targetScale = (float) ModuleManager.get(ravex.modules.client.ClickGui.class).guiScale;
        float responsiveScale = getResponsiveScale();
        scaleAnimating = closing || elapsed < 130L || isDraggingSlider || Math.abs(responsiveScale - targetScale) > 0.002f;
        return animScale * responsiveScale;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        boolean inWorld = MinecraftWrapper.getWrapper().getLevel() != null;
        if (!inWorld) {
            this.renderPanorama(graphics, partialTicks);
        } else if (!ClickGui.isAcrylicBlurEnabled()) {
            try {
                this.renderBlurredBackground(graphics);
            } catch (IllegalStateException ignored) {
                // blur already applied this frame by another source
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
        frameId++;
        int originalMouseX = mouseX;
        int originalMouseY = mouseY;
        if (activeColorPalette != null) {
            mouseX = -9999;
            mouseY = -9999;
        }
        ModuleButton.tickAllGears();
        int targetMaxH = getMaxPanelHeight();
        smoothedMaxH += (targetMaxH - smoothedMaxH) * 0.35;

        cachedActiveColor = ColorUtility.getActiveColor();

        boolean drawBg = ModuleManager.get(ravex.modules.client.ClickGui.class).drawBackground;
        if (drawBg) {
            int bgOpacity = (int) ModuleManager.get(ravex.modules.client.ClickGui.class).backgroundOpacity;
            int start = ColorUtility.withAlpha(0x0A0A14, bgOpacity);
            int end = ColorUtility.withAlpha(0x14141E, bgOpacity);
            graphics.fillGradient(0, 0, this.width, this.height, start, end);

            long glowNow = System.currentTimeMillis();
            if (closing) {
                float p = Math.min(1f, (glowNow - closingStartTime) / 160f);
                glowAnim = 1f - AnimationUtility.Easing.QUINT_IN.apply(p);
            } else {
                float p = Math.min(1f, (glowNow - initTime) / 520f);
                glowAnim = AnimationUtility.Easing.CUBIC_OUT.apply(p);
            }
            float pulse = 0.88f + 0.12f * (float) Math.sin(glowNow * 0.0018);
            int accent = ColorUtility.getActiveColor();
            int glowA = (int) (Math.min(140, bgOpacity + 60) * glowAnim * pulse);
            int glowBottom = this.height + (int) ((1f - glowAnim) * 44f);
            graphics.fillGradient(0, glowBottom - 200, this.width, glowBottom,
                    ColorUtility.withAlpha(accent, 0), ColorUtility.withAlpha(accent, glowA));
            graphics.fillGradient(0, glowBottom - 120, this.width, glowBottom,
                    ColorUtility.withAlpha(accent, 0), ColorUtility.withAlpha(accent, glowA / 2));
        }

        if (ModuleManager.isEnabled(ravex.modules.client.GuiParticles.class)) {
            long pNow = System.currentTimeMillis();
            if (closing) {
                float p = Math.min(1f, (pNow - closingStartTime) / 150f);
                particlesAnim = 1f - AnimationUtility.Easing.QUINT_IN.apply(p);
            } else {
                float p = Math.min(1f, (pNow - initTime) / 360f);
                particlesAnim = AnimationUtility.Easing.CUBIC_OUT.apply(p);
            }
            if (particlesAnim > 0.01f) {
                renderStars(graphics, particlesAnim);
            }
        } else {
            particlesAnim = 0f;
        }

        if (ModuleManager.get(ravex.modules.client.ClickGui.class).companionImage) {
            String type = ModuleManager.get(ravex.modules.client.ClickGui.class).companionType;
            Identifier imgId = null;
            if ("Femboy".equals(type)) {
                imgId = ravex.utility.render.TextureLoaderUtility.FEMBOY;
            } else if ("Wypher1".equals(type)) {
                imgId = ravex.utility.render.TextureLoaderUtility.WYPHER1;
            } else if ("Boykgun".equals(type)) {
                imgId = ravex.utility.render.TextureLoaderUtility.BOYKGUN;
            } else if ("Cutie".equals(type)) {
                imgId = ravex.utility.render.TextureLoaderUtility.CUTIE;
            } else if ("Kiss".equals(type)) {
                imgId = ravex.utility.render.TextureLoaderUtility.KISS;
            } else if ("Laying".equals(type)) {
                imgId = ravex.utility.render.TextureLoaderUtility.LAYING;
            } else if ("Licking".equals(type)) {
                imgId = ravex.utility.render.TextureLoaderUtility.LICKING;
            } else if ("Pillow".equals(type)) {
                imgId = ravex.utility.render.TextureLoaderUtility.PILLOW;
            } else if ("Cutieeee".equals(type)) {
                imgId = ravex.utility.render.TextureLoaderUtility.CUTIEEEE;
            } else if ("Cutiemonster".equals(type)) {
                imgId = ravex.utility.render.TextureLoaderUtility.CUTIEMONSTER;
            } else if ("Furik".equals(type)) {
                imgId = ravex.utility.render.TextureLoaderUtility.FURIK;
            } else if ("Godofcoding".equals(type)) {
                imgId = ravex.utility.render.TextureLoaderUtility.GODOFCODING;
            } else if ("Terrydavis".equals(type)) {
                imgId = ravex.utility.render.TextureLoaderUtility.TERRYDAVIS;
            }

            if (imgId != null) {
                int imgW = 120;
                int imgH = 120;
                int imgX = this.width - imgW - 10;
                int imgY = this.height - imgH - 45;

                graphics.blit(imgId, imgX, imgY, imgX + imgW, imgY + imgH, 0.0f, 1.0f, 0.0f, 1.0f);
            }
        }

        if (ClickGui.isAcrylicBlurEnabled()) {
            ravex.utility.render.KawaseBlur.requestMenuBackdropCapture(graphics);
        }

        if (closing) {
            float tbElapsed = System.currentTimeMillis() - closingStartTime;
            float tbProgress = Math.min(1f, tbElapsed / 130f);
            toolbarAnim = 1f - AnimationUtility.Easing.QUINT_IN.apply(tbProgress);
        } else {
            float tbTarget = ModuleManager.get(ravex.modules.client.ClickGui.class).showToolbar ? 1f : 0f;
            float tbSpeed = tbTarget > toolbarAnim ? 0.15f : 0.25f;
            toolbarAnim += (tbTarget - toolbarAnim) * tbSpeed;
            if (Math.abs(tbTarget - toolbarAnim) < 0.004f) toolbarAnim = tbTarget;
        }

        if (toolbarAnim > 0.01f) {
            int[] tb = getToolbarLayout();
            int mgX = tb[0];
            int mgY = tb[1] + (int) ((1f - toolbarAnim) * -22f);
            int mgW = tb[2];
            int mgH = tb[3];
            int mgGap = tb[4];
            String[] labArr = { ravex.utility.misc.LanguageUtility.t("gui_macros"), ravex.utility.misc.LanguageUtility.t("gui_profiles"), ravex.utility.misc.LanguageUtility.t("gui_configs"), ravex.utility.misc.LanguageUtility.t("gui_reset"), ravex.utility.misc.LanguageUtility.t("gui_hud") };
            boolean tbLive = toolbarAnim > 0.97f;

            macrosHovered      = tbLive && mouseX >= mgX && mouseX <= mgX + mgW && mouseY >= mgY && mouseY <= mgY + mgH;
            profilesHovered    = tbLive && mouseX >= mgX + mgW + mgGap && mouseX <= mgX + 2 * mgW + mgGap && mouseY >= mgY && mouseY <= mgY + mgH;
            configsHovered     = tbLive && mouseX >= mgX + 2 * (mgW + mgGap) && mouseX <= mgX + 3 * mgW + 2 * mgGap && mouseY >= mgY && mouseY <= mgY + mgH;
            resetLayoutHovered = tbLive && mouseX >= mgX + 3 * (mgW + mgGap) && mouseX <= mgX + 4 * mgW + 3 * mgGap && mouseY >= mgY && mouseY <= mgY + mgH;
            hudEditorHovered   = tbLive && mouseX >= mgX + 4 * (mgW + mgGap) && mouseX <= mgX + 5 * mgW + 4 * mgGap && mouseY >= mgY && mouseY <= mgY + mgH;

            int[] bxArr   = { mgX, mgX + mgW + mgGap, mgX + 2 * (mgW + mgGap), mgX + 3 * (mgW + mgGap), mgX + 4 * (mgW + mgGap) };
            boolean[] hovArr = { macrosHovered, profilesHovered, configsHovered, resetLayoutHovered, hudEditorHovered };

            int btnR = Math.min(8, mgH / 2);
            long hoverNow = System.currentTimeMillis();
            for (int i = 0; i < 5; i++) {
                int bx  = bxArr[i];
                boolean h = hovArr[i];

                // Responsive spring-feel tween: crisp ease-out on enter, velvety glide on exit
                float hoverTarget = h ? 1f : 0f;
                if (hoverTarget != toolbarHoverTarget[i]) {
                    toolbarHoverTarget[i] = hoverTarget;
                    toolbarHoverFrom[i] = toolbarHover[i];
                    toolbarHoverStart[i] = hoverNow;
                }
                float hoverDur = hoverTarget > 0f ? 165f : 230f;
                float hoverProgress = Math.min(1f, (hoverNow - toolbarHoverStart[i]) / hoverDur);
                float eased = hoverTarget > 0f
                    ? (1f - (float) Math.pow(1f - hoverProgress, 3))
                    : (hoverProgress * hoverProgress * (3f - 2f * hoverProgress));
                toolbarHover[i] = toolbarHoverFrom[i] + (hoverTarget - toolbarHoverFrom[i]) * eased;
                float hv = toolbarHover[i];

                float liftY = -2.2f * hv;
                float btnScale = 1.0f + 0.05f * hv;
                float btnCx = bx + mgW * 0.5f;
                float btnCy = mgY + mgH * 0.5f;

                var tbPose = graphics.pose();
                tbPose.pushMatrix();
                if (hv > 0.002f) {
                    tbPose.translate(btnCx, btnCy + liftY);
                    tbPose.scale(btnScale, btnScale);
                    tbPose.translate(-btnCx, -btnCy);
                }

                // Soft outer accent aura halo on hover
                if (hv > 0.01f) {
                    ravex.utility.render.KawaseBlur.drawRoundedOutline(
                        graphics, bx - 1, mgY - 1, mgW + 2, mgH + 2, btnR + 1, 1.8f,
                        ColorUtility.applyAlpha(ColorUtility.withAlpha(cachedActiveColor, 72), hv * toolbarAnim));
                }

                boolean tbBlurred = ClickGui.isAcrylicBlurEnabled()
                    && ravex.utility.render.KawaseBlur.drawAcrylic(graphics, bx, mgY, mgW, mgH, btnR, toolbarAnim);
                int baseTint = tbBlurred ? 0x620A0C14 : 0xA80A0C14;
                int hoverTint = ColorUtility.withAlpha(cachedActiveColor, tbBlurred ? 82 : 112);
                int bg = ColorUtility.interpolate(baseTint, hoverTint, hv * 0.85f);
                ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, bx, mgY, mgW, mgH, btnR, ColorUtility.applyAlpha(bg, toolbarAnim));

                // Subtle top glass sheen highlight sweeping in on hover
                if (hv > 0.01f) {
                    int sheenW = Math.max(8, Math.round((mgW - 8) * (0.45f + 0.55f * hv)));
                    int sheenX = bx + (mgW - sheenW) / 2;
                    ravex.utility.render.KawaseBlur.drawRoundedSolid(
                        graphics, sheenX, mgY + 1, sheenW, 2, 1,
                        ColorUtility.applyAlpha(ColorUtility.withAlpha(0xFFFFFF, 68), hv * toolbarAnim));
                }

                // Expanding glowing accent indicator pill along bottom edge from center outward
                if (hv > 0.02f) {
                    int barW = Math.max(4, Math.round((mgW - 14) * hv));
                    int barX = bx + (mgW - barW) / 2;
                    int barY = mgY + mgH - 2;
                    ravex.utility.render.KawaseBlur.drawRoundedSolid(
                        graphics, barX, barY, barW, 2, 1,
                        ColorUtility.applyAlpha(ColorUtility.withAlpha(cachedActiveColor, 235), hv * toolbarAnim));
                }

                if (ModuleManager.get(ClickGui.class).buttonOutlines || hv > 0.02f) {
                    int idleBorder = ModuleManager.get(ClickGui.class).buttonOutlines
                        ? ModuleManager.get(ClickGui.class).outlineColor
                        : 0x00FFFFFF;
                    int borderCol = ColorUtility.interpolate(
                        idleBorder,
                        ColorUtility.withAlpha(ColorUtility.brighter(cachedActiveColor, 0.35f), 235),
                        hv
                    );
                    ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, bx, mgY, mgW, mgH, btnR, 1.0f + 0.25f * hv,
                        ColorUtility.applyAlpha(borderCol, toolbarAnim));
                }

                int textW = FontRenderUtility.getStringWidth(labArr[i]);
                int textY = mgY + (mgH - FontRenderUtility.getFontHeight()) / 2;
                int textX = bx + (mgW - textW) / 2;
                int textColor = ColorUtility.interpolate(0xFF9498AC, 0xFFFFFFFF, hv);
                FontRenderUtility.drawString(graphics, labArr[i], textX, textY,
                        ColorUtility.applyAlpha(textColor, toolbarAnim), hv > 0.25f);

                tbPose.popMatrix();
            }
        } else {
            for (int i = 0; i < 5; i++) {
                toolbarHover[i] = 0f;
                toolbarHoverFrom[i] = 0f;
                toolbarHoverTarget[i] = 0f;
            }
        }

        hoveredDescription = null;

        float finalScale = getAdaptiveScale();
        if (closing && (System.currentTimeMillis() - closingStartTime >= 150)) {
            scaleAnimating = false;
            for (ravex.modules.Module m : ravex.manager.ModuleManager.INSTANCE.getModules()) {
                m.setGearAngle(0f, System.currentTimeMillis());
            }
            var wrapper = ravex.mcwrapper.MinecraftWrapper.getWrapper();
            if (wrapper.getPlayer() == null) {
                ScreenUtility.setToTitle(wrapper);
            } else {
                ScreenUtility.closeScreen(wrapper);
            }
            return;
        }

        float cx = this.width / 2.0f;
        float cy = this.height / 2.0f;

        int mx = (int) ((mouseX - cx) / finalScale + cx);
        int my = (int) ((mouseY - cy) / finalScale + cy);

        if (closing) {
            float elapsed = System.currentTimeMillis() - closingStartTime;
            float progress = Math.min(1f, elapsed / 120f);
            searchBarOpenAnim = 1f - AnimationUtility.Easing.QUINT_IN.apply(progress);
            descPanelAnim = 1f - AnimationUtility.Easing.QUINT_IN.apply(progress);
            float bindProgress = Math.min(1f, elapsed / 150f);
            bindReveal = 1f - AnimationUtility.Easing.QUINT_IN.apply(bindProgress);
        } else {
            float elapsed = System.currentTimeMillis() - initTime;
            float progress = Math.min(1f, elapsed / 400f);
            searchBarOpenAnim = AnimationUtility.Easing.ELASTIC_OUT.apply(progress);
            float dpProgress = Math.min(1f, elapsed / 250f);
            descPanelAnim = dpProgress;
            float bindProgress = Math.min(1f, Math.max(0f, (elapsed - 150f) / 350f));
            bindReveal = AnimationUtility.Easing.CUBIC_OUT.apply(bindProgress);
        }

        renderSearchBar(graphics, mouseX, mouseY);

        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.scale(finalScale, finalScale);
        pose.translate(-cx, -cy);

        for (CategoryPanel panel : panels) {
            panel.render(graphics, mx, my, searchQuery);
        }

        updateHoverCursor(mouseX, mouseY, mx, my);

        pose.popMatrix();

        renderBeginnerTips(graphics);

        if (ModuleManager.get(ravex.modules.client.ClickGui.class).descriptionPanel) {
            activeTooltipText = hoveredDescription != null ? hoveredDescription : "";
            if (!activeTooltipText.isEmpty()) {
                int maxW = 200;
                List<String> lines = wrapTextCached(activeTooltipText, maxW);
                int lineH = FontRenderUtility.getFontHeight() + 2;
                int padX = 8;
                int padY = 6;
                int tw = 0;
                for (String line : lines) {
                    int lw = FontRenderUtility.getStringWidth(line);
                    if (lw > tw) tw = lw;
                }
                tw = Math.min(tw + padX * 2, maxW + padX * 2);
                int th = lines.size() * lineH + padY * 2;

                int descY = getToolbarY() + getToolbarHeight() + 8;
                if (descY + th > this.height - 4) descY = this.height - 4 - th;
                int descX = (this.width - tw) / 2;

                int da = (int)(descPanelAnim * 255);

                drawDescriptionBackground(graphics, descX, descY, tw, th, descPanelAnim);

                    int ly = descY + padY;
                    boolean isYellow = false;
                    for (String line : lines) {
                        isYellow = drawDescriptionLine(graphics, line, descX + padX, ly, descPanelAnim, isYellow);
                        ly += lineH;
                    }
            }
        } else {
            if (hoveredDescription != null) {
                activeTooltipText = hoveredDescription;
                float speed = (float) ModuleManager.get(ravex.modules.client.ClickGui.class).tooltipSpeed / 10f;
                tooltipAlpha = Math.min(1.0f, tooltipAlpha + 0.10f * speed);
            } else {
                float speed = (float) ModuleManager.get(ravex.modules.client.ClickGui.class).tooltipSpeed / 10f;
                tooltipAlpha = Math.max(0.0f, tooltipAlpha - 0.15f * speed);
            }

            if (tooltipAlpha > 0.02f && !activeTooltipText.isEmpty()) {
                int ox = (int) ModuleManager.get(ravex.modules.client.ClickGui.class).tooltipOffsetX;
                int oy = (int) ModuleManager.get(ravex.modules.client.ClickGui.class).tooltipOffsetY;
                int maxW = 200;
                List<String> lines = wrapTextCached(activeTooltipText, maxW);
                int lineH = FontRenderUtility.getFontHeight() + 2;
                int padX = 8;
                int padY = 6;
                int tw = 0;
                for (String line : lines) {
                    int lw = FontRenderUtility.getStringWidth(line);
                    if (lw > tw) tw = lw;
                }
                tw = Math.min(tw + padX * 2, maxW + padX * 2);
                int th = lines.size() * lineH + padY * 2;

                int tx = mouseX + ox;
                int ty = mouseY + oy;
                if (tx + tw > this.width) tx = mouseX - tw - 4;
                if (ty + th > this.height) ty = mouseY - th - 4;
                if (tx < 0) tx = 2;
                if (ty < 0) ty = 2;

                int ta = (int)(tooltipAlpha * 255);

                drawDescriptionBackground(graphics, tx, ty, tw, th, tooltipAlpha);

                int ly = ty + padY;
                boolean isYellow = false;
                for (String line : lines) {
                    isYellow = drawDescriptionLine(graphics, line, tx + padX, ly, tooltipAlpha, isYellow);
                    ly += lineH;
                }
            }
        }

        if (activeColorPalette != null) {
            activeColorPalette.render(graphics, originalMouseX, originalMouseY, this.width, this.height);
        }

        super.render(graphics, mouseX, mouseY, partialTicks);
    }

    private void renderBeginnerTips(GuiGraphics graphics) {
        boolean show = ModuleManager.get(ravex.modules.client.ClickGui.class).showTips;
        float target = (show && !closing) ? 1f : 0f;
        tipsAnim += (target - tipsAnim) * 0.12f;
        if (Math.abs(target - tipsAnim) < 0.004f) tipsAnim = target;
        if (tipsAnim < 0.02f) return;

        boolean showGear = ModuleManager.get(ravex.modules.client.ClickGui.class).showGear;
        float gearTarget = showGear ? 1f : 0f;
        gearTipAnim += (gearTarget - gearTipAnim) * 0.12f;
        if (Math.abs(gearTarget - gearTipAnim) < 0.004f) gearTipAnim = gearTarget;

        String title = ravex.utility.misc.LanguageUtility.t("gui_tips_title");
        String toggleTip = ravex.utility.misc.LanguageUtility.t("gui_tip_toggle");
        String settingsTip = ravex.utility.misc.LanguageUtility.t("gui_tip_settings");
        String bindTip = ravex.utility.misc.LanguageUtility.t("gui_tip_bind");
        String gearTip = ravex.utility.misc.LanguageUtility.t("gui_tip_gear");

        int lineH = FontRenderUtility.getFontHeight() + 3;
        int padX = 6;
        int padY = 6;
        int titleH = FontRenderUtility.getFontHeight() + 4;
        int maxW = FontRenderUtility.getStringWidth(title);
        maxW = Math.max(maxW, FontRenderUtility.getStringWidth(toggleTip));
        maxW = Math.max(maxW, FontRenderUtility.getStringWidth(settingsTip));
        maxW = Math.max(maxW, FontRenderUtility.getStringWidth(bindTip));
        if (gearTipAnim > 0.02f) {
            maxW = Math.max(maxW, FontRenderUtility.getStringWidth(gearTip));
        }
        int panelH = Math.round(padY + titleH + 3 * lineH + lineH * gearTipAnim + padY);
        int px = 6;
        int py = this.height - panelH - 6;
        if (px < 0) px = 0;
        if (py < 0) py = 0;

        int a = (int)(tipsAnim * 255);
        int titleCol = ColorUtility.withAlpha(0xFFFFFFFF, a);
        int textCol = ColorUtility.withAlpha(0xFFE8E8F0, a);
        int ly = py + padY;
        FontRenderUtility.drawString(graphics, title, px + padX, ly, titleCol, true);
        ly += titleH;
        FontRenderUtility.drawString(graphics, toggleTip, px + padX, ly, textCol, true);
        ly += lineH;
        FontRenderUtility.drawString(graphics, settingsTip, px + padX, ly, textCol, true);
        ly += lineH;
        FontRenderUtility.drawString(graphics, bindTip, px + padX, ly, textCol, true);
        ly += lineH;
        if (gearTipAnim > 0.02f) {
            int gearA = (int)(tipsAnim * gearTipAnim * 255);
            int gearCol = ColorUtility.withAlpha(0xFFE8E8F0, gearA);
            FontRenderUtility.drawString(graphics, gearTip, px + padX, ly, gearCol, true);
        }
    }

    private void renderSearchBar(GuiGraphics graphics, int mouseX, int mouseY) {
        float openAnim = searchBarOpenAnim;
        if (openAnim <= 0.01f) return;
        float openA = Math.min(1f, Math.max(0f, openAnim));

        long nowNanos = System.nanoTime();
        float dt = lastSearchAnimNanos == 0L ? (1f / 60f) : Math.min(0.05f, (nowNanos - lastSearchAnimNanos) / 1_000_000_000f);
        lastSearchAnimNanos = nowNanos;

        float focusTarget = searchFocused ? 1.0f : 0.0f;
        float focusStep = 1f - (float) Math.exp(-dt * (searchFocused ? 13f : 10f));
        searchAnimProgress += (focusTarget - searchAnimProgress) * focusStep;
        if (Math.abs(focusTarget - searchAnimProgress) < 0.003f) searchAnimProgress = focusTarget;
        float focusEase = searchAnimProgress * searchAnimProgress * (3f - 2f * searchAnimProgress);

        float expandTarget = (searchFocused || !searchQuery.isEmpty()) ? 1.0f : 0.0f;
        float expandStep = 1f - (float) Math.exp(-dt * 11f);
        searchExpandAnim += (expandTarget - searchExpandAnim) * expandStep;
        if (Math.abs(expandTarget - searchExpandAnim) < 0.003f) searchExpandAnim = expandTarget;

        int barH = getSearchBarHeight();
        int barY = getSearchBarY();
        int barW = getSearchBarWidth();
        int barX = (this.width - barW) / 2;
        int radius = 10;

        int pAlpha = (int) ModuleManager.get(ravex.modules.client.ClickGui.class).panelOpacity;
        int active = ColorUtility.getActiveColor();
        boolean searchBlurred = ClickGui.isAcrylicBlurEnabled()
            && ravex.utility.render.KawaseBlur.drawAcrylic(graphics, barX, barY, barW, barH, radius, openA);
        float tintScale = searchBlurred ? 0.62f : 1.0f;
        int bgAlpha = (int)(AnimationUtility.lerp(pAlpha * tintScale, Math.min(pAlpha * tintScale + 22f, 255f), focusEase) * openA);
        int barBg = ColorUtility.withAlpha(ColorUtility.PANEL_BODY_END, Math.max(38, bgAlpha));
        ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, barX, barY, barW, barH, radius, barBg);

        if (focusEase > 0.01f) {
            int haloAlpha = Math.round(54 * focusEase * openA);
            ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, barX - 1, barY - 1, barW + 2, barH + 2, radius + 1, 1.5f,
                ColorUtility.withAlpha(active, haloAlpha));
        }

        int borderCol = ColorUtility.interpolate(0xFFFFFFFF, ColorUtility.setAlpha(active, 255), 0.35f + 0.65f * focusEase);
        int borderA = (int) (AnimationUtility.lerp(68, 230, focusEase) * openA);
        ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, barX, barY, barW, barH, radius, 1.0f,
            ColorUtility.withAlpha(borderCol, borderA));

        if (focusEase > 0.02f) {
            int underlineW = Math.round((barW - 28) * focusEase);
            if (underlineW > 2) {
                int ux = barX + (barW - underlineW) / 2;
                int ua = Math.round(185 * focusEase * openA);
                ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, ux, barY + barH - 2, underlineW, 1, 1,
                    ColorUtility.withAlpha(active, ua));
            }
        }

        int iconSize = 13;
        Identifier searchTex = ravex.utility.render.TextureLoaderUtility.getSearchWhiteTexture();
        if (searchTex != null) {
            float iconCx = barX + 9 + iconSize * 0.5f;
            float iconCy = barY + barH * 0.5f;
            float iconScale = 1.0f + 0.07f * focusEase;
            int tintedIcon = ColorUtility.interpolate(0xFFB6BED0, ColorUtility.setAlpha(active, 255), focusEase * 0.75f);
            int iconColor = ColorUtility.withAlpha(tintedIcon, (int) (AnimationUtility.lerp(155, 255, focusEase) * openA));
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(iconCx, iconCy);
            pose.scale(iconScale, iconScale);
            pose.translate(-iconSize * 0.5f, -iconSize * 0.5f);
            graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, searchTex,
                0, 0, 0f, 0f, iconSize, iconSize, iconSize, iconSize, iconColor);
            pose.popMatrix();
        }

        int resultCount = 0;
        if (!searchQuery.isEmpty()) {
            for (var panel : panels) {
                resultCount += panel.getMatchCount(searchQuery);
            }
        }
        float resultTarget = !searchQuery.isEmpty() ? 1.0f : 0.0f;
        float resultStep = 1f - (float) Math.exp(-dt * 14f);
        searchResultAnim += (resultTarget - searchResultAnim) * resultStep;
        if (Math.abs(resultTarget - searchResultAnim) < 0.003f) searchResultAnim = resultTarget;
        float chipEase = searchResultAnim * searchResultAnim * (3f - 2f * searchResultAnim);

        int textOffset = 9 + iconSize + 6;
        clampSearchSelection();
        String searchText = searchQuery;
        int fontH = FontRenderUtility.getFontHeight();
        int textY = barY + (barH - fontH) / 2 + 1;
        int textColor = ColorUtility.withAlpha(ColorUtility.interpolate(0xFFB8C0D4, 0xFFF4F7FF, focusEase), Math.round(255 * openA));
        int placeholderShift = Math.round(focusEase * 3f);
        int placeholderColor = ColorUtility.withAlpha(0xFF8A93AA, (int) ((1f - focusEase * 0.48f) * 205 * openA));
        int rightReserve = 12 + Math.round(chipEase * 30f);
        int maxTextW = Math.max(24, barW - textOffset - rightReserve);

        float caretWave = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() * 0.0065));
        float caretAlphaF = (0.28f + 0.72f * caretWave) * focusEase * openA;
        int caretColor = ColorUtility.withAlpha(ColorUtility.interpolate(0xFFFFFFFF, ColorUtility.setAlpha(active, 255), 0.35f), Math.round(caretAlphaF * 235));

        int textStartX = barX + textOffset;
        if (searchText.isEmpty()) {
            searchScrollX = 0;
            FontRenderUtility.drawString(graphics, ravex.utility.misc.LanguageUtility.t("gui_search_placeholder"),
                textStartX + placeholderShift, textY, placeholderColor, true);
            if (searchFocused && caretAlphaF > 0.03f) {
                ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, textStartX, textY - 1, 1, fontH + 1, 1, caretColor);
            }
        } else {
            updateSearchScroll(maxTextW);
            Render2DUtility.pushScissor(graphics, textStartX - 1, barY + 2, maxTextW + 3, barH - 4);
            int drawX = textStartX - searchScrollX;
            if (searchFocused && hasSearchSelection()) {
                int selStart = Math.min(searchCursor, searchSelAnchor);
                int selEnd = Math.max(searchCursor, searchSelAnchor);
                int sx1 = drawX + FontRenderUtility.getStringWidth(searchText.substring(0, selStart));
                int sx2 = drawX + FontRenderUtility.getStringWidth(searchText.substring(0, selEnd));
                int selW = Math.max(2, sx2 - sx1);
                ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, sx1 - 1, textY - 2, selW + 2, fontH + 2, 3,
                    ColorUtility.withAlpha(active, Math.round(118 * openA)));
            }
            FontRenderUtility.drawString(graphics, searchText, drawX, textY, textColor, true);
            if (searchFocused && caretAlphaF > 0.03f) {
                int caretX = drawX + FontRenderUtility.getStringWidth(searchText.substring(0, searchCursor));
                ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, caretX, textY - 1, 1, fontH + 1, 1, caretColor);
            }
            Render2DUtility.popScissor(graphics);
        }

        if (chipEase > 0.01f) {
            String countText = String.valueOf(resultCount);
            int cw = FontRenderUtility.getStringWidth(countText);
            int chipPadX = 5;
            int chipW = Math.max(16, cw + chipPadX * 2);
            int chipH = 13;
            int slideOffset = Math.round((1f - chipEase) * 8f);
            int chipX = barX + barW - chipW - 5 + slideOffset;
            int chipY = barY + (barH - chipH) / 2;
            int chipBase = resultCount > 0 ? ColorUtility.setAlpha(active, 255) : 0xFFE85D68;
            int chipBg = ColorUtility.withAlpha(chipBase, Math.round(chipEase * 52 * openA));
            int chipBorder = ColorUtility.withAlpha(chipBase, Math.round(chipEase * 155 * openA));
            int chipTextCol = ColorUtility.withAlpha(resultCount > 0 ? 0xFFF2F6FF : 0xFFFFB4BA, Math.round(chipEase * 240 * openA));
            ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, chipX, chipY, chipW, chipH, 6, chipBg);
            ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, chipX, chipY, chipW, chipH, 6, 0.9f, chipBorder);
            FontRenderUtility.drawString(graphics, countText, chipX + (chipW - cw) / 2, chipY + (chipH - fontH) / 2 + 1, chipTextCol, true);
        }
    }

    private void clampSearchSelection() {
        int len = searchQuery == null ? 0 : searchQuery.length();
        if (searchQuery == null) searchQuery = "";
        searchCursor = Math.max(0, Math.min(len, searchCursor));
        searchSelAnchor = Math.max(0, Math.min(len, searchSelAnchor));
    }

    private boolean hasSearchSelection() {
        return searchCursor != searchSelAnchor;
    }

    private String getSelectedSearchText() {
        clampSearchSelection();
        if (!hasSearchSelection()) return "";
        int a = Math.min(searchCursor, searchSelAnchor);
        int b = Math.max(searchCursor, searchSelAnchor);
        return searchQuery.substring(a, b);
    }

    private void deleteSearchSelection() {
        clampSearchSelection();
        if (!hasSearchSelection()) return;
        int a = Math.min(searchCursor, searchSelAnchor);
        int b = Math.max(searchCursor, searchSelAnchor);
        searchQuery = searchQuery.substring(0, a) + searchQuery.substring(b);
        searchCursor = a;
        searchSelAnchor = a;
    }

    private void insertSearchText(String text) {
        if (text == null || text.isEmpty()) return;
        clampSearchSelection();
        if (hasSearchSelection()) deleteSearchSelection();
        searchQuery = searchQuery.substring(0, searchCursor) + text + searchQuery.substring(searchCursor);
        searchCursor += text.length();
        searchSelAnchor = searchCursor;
    }

    private void updateSearchScroll(int maxTextW) {
        clampSearchSelection();
        int totalW = FontRenderUtility.getStringWidth(searchQuery);
        if (totalW <= maxTextW) {
            searchScrollX = 0;
            return;
        }
        int cursorW = FontRenderUtility.getStringWidth(searchQuery.substring(0, searchCursor));
        if (cursorW - searchScrollX > maxTextW - 4) {
            searchScrollX = cursorW - (maxTextW - 4);
        } else if (cursorW - searchScrollX < 4) {
            searchScrollX = Math.max(0, cursorW - 4);
        }
        int maxScroll = Math.max(0, totalW - maxTextW + 4);
        searchScrollX = Math.max(0, Math.min(maxScroll, searchScrollX));
    }

    private int getSearchTextStartX() {
        int barW = getSearchBarWidth();
        int barX = (this.width - barW) / 2;
        return barX + 9 + 13 + 6;
    }

    private int searchIndexAtX(double mouseX) {
        clampSearchSelection();
        if (searchQuery.isEmpty()) return 0;
        double localX = mouseX - (getSearchTextStartX() - searchScrollX);
        if (localX <= 0) return 0;
        int prevW = 0;
        for (int i = 1; i <= searchQuery.length(); i++) {
            int curW = FontRenderUtility.getStringWidth(searchQuery.substring(0, i));
            double mid = (prevW + curW) * 0.5;
            if (localX < mid) return i - 1;
            prevW = curW;
        }
        return searchQuery.length();
    }

    private int findPrevWord(int idx) {
        int i = Math.max(0, Math.min(searchQuery.length(), idx));
        while (i > 0 && Character.isWhitespace(searchQuery.charAt(i - 1))) i--;
        while (i > 0 && !Character.isWhitespace(searchQuery.charAt(i - 1))) i--;
        return i;
    }

    private int findNextWord(int idx) {
        int len = searchQuery.length();
        int i = Math.max(0, Math.min(len, idx));
        while (i < len && !Character.isWhitespace(searchQuery.charAt(i))) i++;
        while (i < len && Character.isWhitespace(searchQuery.charAt(i))) i++;
        return i;
    }

    private static String clipToWidth(String s, int maxWidth) {
        if (s == null || s.isEmpty() || maxWidth <= 0) return s == null ? "" : s;
        if (FontRenderUtility.getStringWidth(s) <= maxWidth) return s;
        int ellipsisW = FontRenderUtility.getStringWidth("...");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            String next = sb.toString() + s.charAt(i);
            if (FontRenderUtility.getStringWidth(next) + ellipsisW > maxWidth) break;
            sb.append(s.charAt(i));
        }
        return sb + "...";
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean handled) {
        if (activeColorPalette != null) {
            return activeColorPalette.mouseClicked(event.x(), event.y(), event.button());
        }

        float finalScale = getAdaptiveScale();
        float cx = this.width / 2.0f;
        float cy = this.height / 2.0f;

        double mx = (event.x() - cx) / finalScale + cx;
        double my = (event.y() - cy) / finalScale + cy;

        int barW = getSearchBarWidth();
        int barX = (this.width - barW) / 2;
        int barH = getSearchBarHeight();
        int barY = getSearchBarY();

        if (event.x() >= barX && event.x() <= barX + barW && event.y() >= barY && event.y() <= barY + barH) {
            searchFocused = true;
            if (event.button() == 0) {
                long nowMs = System.currentTimeMillis();
                int idx = searchIndexAtX(event.x());
                boolean shiftDown = GLFW.glfwGetKey(this.minecraft.getWindow().handle(), GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
                    || GLFW.glfwGetKey(this.minecraft.getWindow().handle(), GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
                if (nowMs - lastSearchClickMs < 320L && !searchQuery.isEmpty()) {
                    searchSelAnchor = 0;
                    searchCursor = searchQuery.length();
                    searchDragging = false;
                    lastSearchClickMs = 0L;
                } else if (shiftDown) {
                    searchCursor = idx;
                    searchDragging = true;
                    lastSearchClickMs = nowMs;
                } else {
                    searchCursor = idx;
                    searchSelAnchor = idx;
                    searchDragging = true;
                    lastSearchClickMs = nowMs;
                }
            }
            return true;
        }
        searchFocused = false;
        searchDragging = false;

        if (bindingModuleButton != null) {
            return super.mouseClicked(event, handled);
        }

        if (toolbarAnim > 0.97f) {
            int[] tb = getToolbarLayout();
            int mgX = tb[0];
            int mgY = tb[1];
            int mgW = tb[2];
            int mgH = tb[3];
            int mgGap = tb[4];

            if (event.x() >= mgX && event.x() <= mgX + mgW && event.y() >= mgY && event.y() <= mgY + mgH) {
                this.minecraft.setScreen(new MacroScreen(this));
                return true;
            }
            if (event.x() >= mgX + mgW + mgGap && event.x() <= mgX + 2 * mgW + mgGap && event.y() >= mgY && event.y() <= mgY + mgH) {
                this.minecraft.setScreen(new ProfilesScreen(this));
                return true;
            }
            if (event.x() >= mgX + 2 * (mgW + mgGap) && event.x() <= mgX + 3 * mgW + 2 * mgGap && event.y() >= mgY && event.y() <= mgY + mgH) {
                this.minecraft.setScreen(new ConfigsScreen(this));
                return true;
            }
            if (event.x() >= mgX + 3 * (mgW + mgGap) && event.x() <= mgX + 4 * mgW + 3 * mgGap && event.y() >= mgY && event.y() <= mgY + mgH) {
                LayoutManager.INSTANCE.reset();
                for (CategoryPanel p : panels) {
                    p.setCustomPosition(false);
                }
                init();
                return true;
            }
            if (event.x() >= mgX + 4 * (mgW + mgGap) && event.x() <= mgX + 5 * mgW + 4 * mgGap && event.y() >= mgY && event.y() <= mgY + mgH) {
                this.minecraft.setScreen(new ravex.gui.hudeditor.HudEditorScreen(this));
                return true;
            }
        }

        for (CategoryPanel panel : panels) {
            if (panel.mouseClicked(mx, my, event.button(), this.minecraft)) {
                if (panel.isDragging()) {
                    layoutDirty = true;
                }
                return true;
            }
        }
        return super.mouseClicked(event, handled);
    }

    private void updateHoverCursor(int rawX, int rawY, int mx, int my) {
        if (activeColorPalette != null) {
            if (activeColorPalette.wantsIbeamCursor(rawX, rawY)) {
                ravex.utility.misc.CursorUtility.setIbeam();
            } else {
                ravex.utility.misc.CursorUtility.reset();
            }
            return;
        }
        if (bindingModuleButton != null || activeKeybindElement != null) {
            // crosshair while waiting for a key bind
            ravex.utility.misc.CursorUtility.setCrosshair();
            return;
        }
        if (activeNumberParameterElement != null && activeNumberParameterElement.wantsIbeamCursor(mx, my)) {
            ravex.utility.misc.CursorUtility.setIbeam();
            return;
        }
        if (activeStringParameterElement != null && activeStringParameterElement.wantsIbeamCursor(mx, my)) {
            ravex.utility.misc.CursorUtility.setIbeam();
            return;
        }
        if (searchDragging) {
            ravex.utility.misc.CursorUtility.setIbeam();
            return;
        }
        if (searchBarOpenAnim > 0.5f) {
            int barW = getSearchBarWidth();
            int barX = (this.width - barW) / 2;
            int barH = getSearchBarHeight();
            int barY = getSearchBarY();
            if (rawX >= barX && rawX <= barX + barW && rawY >= barY && rawY <= barY + barH) {
                ravex.utility.misc.CursorUtility.setIbeam();
                return;
            }
        }
        for (CategoryPanel panel : panels) {
            if (panel.wantsIbeamCursor(mx, my)) {
                ravex.utility.misc.CursorUtility.setIbeam();
                return;
            }
        }
        for (CategoryPanel panel : panels) {
            if (panel.isHeaderHovered(mx, my) || panel.isModuleHovered(mx, my)) {
                ravex.utility.misc.CursorUtility.setHand();
                return;
            }
        }
        if (toolbarAnim > 0.01f
                && (macrosHovered || profilesHovered || configsHovered || resetLayoutHovered || hudEditorHovered)) {
            ravex.utility.misc.CursorUtility.setHand();
            return;
        }
        ravex.utility.misc.CursorUtility.reset();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (activeColorPalette != null) {
            return activeColorPalette.keyPressed(event.key());
        }

        int key = event.key();

        boolean ctrlPressed = (GLFW.glfwGetKey(this.minecraft.getWindow().handle(), GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS) ||
                             (GLFW.glfwGetKey(this.minecraft.getWindow().handle(), GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS);
        boolean shiftPressed = (GLFW.glfwGetKey(this.minecraft.getWindow().handle(), GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS) ||
                              (GLFW.glfwGetKey(this.minecraft.getWindow().handle(), GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS);

        if (ctrlPressed && key == GLFW.GLFW_KEY_F) {
            searchFocused = true;
            clampSearchSelection();
            searchSelAnchor = 0;
            searchCursor = searchQuery.length();
            return true;
        }

        if (bindingModuleButton != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                bindingModuleButton.getModule().setKeyBind(GLFW.GLFW_KEY_UNKNOWN);
                ravex.RaveX.suppressKey(GLFW.GLFW_KEY_ESCAPE);
            } else {
                bindingModuleButton.getModule().setKeyBind(key);
                ravex.RaveX.suppressKey(key);
                bindingModuleButton.triggerFlash(0.45f);
            }
            bindingModuleButton = null;
            return true;
        }

        if (activeKeybindElement != null) {
            ravex.parameter.KeybindParameter kp = (ravex.parameter.KeybindParameter) activeKeybindElement.getParameter();
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                kp.setValue(org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN);
                ravex.RaveX.suppressKey(GLFW.GLFW_KEY_ESCAPE);
            } else {
                kp.setValue(key);
                ravex.RaveX.suppressKey(key);
            }
            activeKeybindElement = null;
            return true;
        }

        if (activeNumberParameterElement != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                activeNumberParameterElement.cancelInput();
                activeNumberParameterElement = null;
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                activeNumberParameterElement.applyInput();
                activeNumberParameterElement = null;
                return true;
            }
            activeNumberParameterElement.handleNumberKey(key);
            return true;
        }

        if (activeStringParameterElement != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                activeStringParameterElement.stopTextDrag();
                activeStringParameterElement = null;
                return true;
            }
            activeStringParameterElement.handleStringKey(key);
            return true;
        }

        if (searchFocused) {
            clampSearchSelection();
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                searchFocused = false;
                searchDragging = false;
                searchQuery = "";
                searchCursor = 0;
                searchSelAnchor = 0;
                searchScrollX = 0;
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                searchFocused = false;
                searchDragging = false;
                return true;
            }
            if (ctrlPressed) {
                if (key == GLFW.GLFW_KEY_A) {
                    searchSelAnchor = 0;
                    searchCursor = searchQuery.length();
                    return true;
                }
                if (key == GLFW.GLFW_KEY_C) {
                    String toCopy = hasSearchSelection() ? getSelectedSearchText() : searchQuery;
                    if (!toCopy.isEmpty()) {
                        this.minecraft.keyboardHandler.setClipboard(toCopy);
                    }
                    return true;
                }
                if (key == GLFW.GLFW_KEY_X) {
                    if (hasSearchSelection()) {
                        this.minecraft.keyboardHandler.setClipboard(getSelectedSearchText());
                        deleteSearchSelection();
                    } else if (!searchQuery.isEmpty()) {
                        this.minecraft.keyboardHandler.setClipboard(searchQuery);
                        searchQuery = "";
                        searchCursor = 0;
                        searchSelAnchor = 0;
                        searchScrollX = 0;
                    }
                    return true;
                }
                if (key == GLFW.GLFW_KEY_V) {
                    String clip = this.minecraft.keyboardHandler.getClipboard();
                    if (clip != null && !clip.isEmpty()) {
                        StringBuilder clean = new StringBuilder();
                        for (int i = 0; i < clip.length(); i++) {
                            char ch = clip.charAt(i);
                            if (ch >= 32 && ch != 127) clean.append(ch);
                        }
                        insertSearchText(clean.toString());
                    }
                    return true;
                }
            }
            if (key == GLFW.GLFW_KEY_LEFT) {
                if (!shiftPressed && hasSearchSelection()) {
                    int start = Math.min(searchCursor, searchSelAnchor);
                    searchCursor = start;
                    searchSelAnchor = start;
                } else {
                    int next = ctrlPressed ? findPrevWord(searchCursor) : Math.max(0, searchCursor - 1);
                    searchCursor = next;
                    if (!shiftPressed) searchSelAnchor = searchCursor;
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_RIGHT) {
                if (!shiftPressed && hasSearchSelection()) {
                    int end = Math.max(searchCursor, searchSelAnchor);
                    searchCursor = end;
                    searchSelAnchor = end;
                } else {
                    int next = ctrlPressed ? findNextWord(searchCursor) : Math.min(searchQuery.length(), searchCursor + 1);
                    searchCursor = next;
                    if (!shiftPressed) searchSelAnchor = searchCursor;
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_HOME) {
                searchCursor = 0;
                if (!shiftPressed) searchSelAnchor = 0;
                return true;
            }
            if (key == GLFW.GLFW_KEY_END) {
                searchCursor = searchQuery.length();
                if (!shiftPressed) searchSelAnchor = searchCursor;
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (hasSearchSelection()) {
                    deleteSearchSelection();
                } else if (searchCursor > 0) {
                    int delFrom = ctrlPressed ? findPrevWord(searchCursor) : searchCursor - 1;
                    searchQuery = searchQuery.substring(0, delFrom) + searchQuery.substring(searchCursor);
                    searchCursor = delFrom;
                    searchSelAnchor = delFrom;
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_DELETE) {
                if (hasSearchSelection()) {
                    deleteSearchSelection();
                } else if (searchCursor < searchQuery.length()) {
                    int delTo = ctrlPressed ? findNextWord(searchCursor) : searchCursor + 1;
                    searchQuery = searchQuery.substring(0, searchCursor) + searchQuery.substring(delTo);
                    searchSelAnchor = searchCursor;
                }
                return true;
            }
            return true;
        }

        int configuredBind = GLFW.GLFW_KEY_RIGHT_SHIFT;
        try {
            ravex.modules.Module cgMod = ModuleManager.delegate(ravex.modules.client.ClickGui.class);
            if (cgMod != null && cgMod.getKeyBind() != GLFW.GLFW_KEY_UNKNOWN) {
                configuredBind = cgMod.getKeyBind();
            }
        } catch (Exception ignored) {}

        if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_RIGHT_SHIFT || key == configuredBind) {
            ravex.RaveX.markClickGuiKeyHandled();
            this.onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (activeColorPalette != null) {
            String text = event.codepointAsString();
            if (!text.isEmpty()) {
                return activeColorPalette.charTyped(text.charAt(0));
            }
            return true;
        }
        if (activeKeybindElement != null) {
            return true;
        }
        if (activeNumberParameterElement != null) {
            activeNumberParameterElement.handleNumberChar(event.codepointAsString());
            return true;
        }
        if (activeStringParameterElement != null) {
            activeStringParameterElement.handleStringChar(event.codepointAsString());
            return true;
        }
        if (searchFocused) {
            String text = event.codepointAsString();
            // any printable char, so Cyrillic can be typed straight into search
            // searchUtility handles layout swap, translit and diacritics itself
            if (!text.isEmpty() && text.charAt(0) >= 32 && text.charAt(0) != 127) {
                insertSearchText(text);
            }
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (activeColorPalette != null) {
            return activeColorPalette.mouseDragged(event.x(), event.button());
        }
        if (searchFocused && searchDragging && event.button() == 0) {
            searchCursor = searchIndexAtX(event.x());
            return true;
        }
        if (activeNumberParameterElement != null || activeStringParameterElement != null) {
            float finalScale = getAdaptiveScale();
            float cx = this.width / 2.0f;
            double mx = (event.x() - cx) / finalScale + cx;
            if (activeNumberParameterElement != null && activeNumberParameterElement.handleTextMouseDragged(mx, event.button())) {
                return true;
            }
            if (activeStringParameterElement != null && activeStringParameterElement.handleTextMouseDragged(mx, event.button())) {
                return true;
            }
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (activeColorPalette != null) {
            return false;
        }

        float finalScale = getAdaptiveScale();
        float cx = this.width / 2.0f;
        float cy = this.height / 2.0f;

        double mx = (mouseX - cx) / finalScale + cx;
        double my = (mouseY - cy) / finalScale + cy;

        for (CategoryPanel panel : panels) {
            if (panel.mouseScrolled(mx, my, horizontalAmount, verticalAmount, searchQuery)) {
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    public void saveLayout() {
        Map<String, CategoryPanel> panelMap = new HashMap<>();
        for (CategoryPanel p : panels) {
            panelMap.put(p.getCategory(), p);
        }
        LayoutManager.INSTANCE.save(panelMap, this.width, this.height, 1.0f);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        searchDragging = false;
        if (activeColorPalette != null) activeColorPalette.mouseReleased();
        if (activeNumberParameterElement != null) activeNumberParameterElement.stopTextDrag();
        if (activeStringParameterElement != null) activeStringParameterElement.stopTextDrag();
        if (layoutDirty) {
            saveLayout();
            layoutDirty = false;
        }
        return super.mouseReleased(event);
    }

    @Override
    public void onClose() {
        isDraggingSlider = false;
        if (!layoutSavedOnClose) {
            saveLayout();
            layoutSavedOnClose = true;
            layoutDirty = false;
        }
        ModuleButton.expandedModules.clear();
        for (CategoryPanel p : panels) {
            p.resetExpansion();
        }
        activeStringParameterElement = null;
        if (activeNumberParameterElement != null) {
            activeNumberParameterElement.applyInput();
            activeNumberParameterElement = null;
        }
        activeKeybindElement = null;
        if (!closing) {
            closing = true;
            closingStartTime = System.currentTimeMillis();
            scaleAnimating = true;
            ravex.manager.ConfigManager.INSTANCE.saveAsync("default");
        }
    }

    @Override
    public void removed() {
        isDraggingSlider = false;
        scaleAnimating = false;
        if (!layoutSavedOnClose && layoutDirty) {
            saveLayout();
            layoutDirty = false;
        }
        if (activeNumberParameterElement != null) {
            activeNumberParameterElement.applyInput();
            activeNumberParameterElement = null;
        }
        for (CategoryPanel p : panels) {
            p.resetExpansion();
        }
        super.removed();
    }

    // shared by the click gui and the hud editor, keeps the tooltip backdrop light
    private static final float DESCRIPTION_BG_ALPHA_SCALE = 0.5f;

    public static int getDescriptionTextColor(String text, int alpha) {
        int rgb = 0xE0E0E0;
        return ColorUtility.setAlpha(rgb, Math.max(0, Math.min(255, alpha)));
    }

    public static int getDescriptionTextColor(String text, float alpha) {
        return getDescriptionTextColor(text, Math.round(alpha * 255f));
    }

    public static boolean drawDescriptionLine(GuiGraphics graphics, String line, int x, int y, float alpha, boolean inYellow) {
        int normalColor = ColorUtility.setAlpha(0xE0E0E0, Math.round(alpha * 255f));
        int yellowColor = ColorUtility.setAlpha(0xFFFFD54F, Math.round(alpha * 255f));
        if (inYellow) {
            FontRenderUtility.drawString(graphics, line, x, y, yellowColor, true);
            return true;
        }
        int idx = line.indexOf("You can freely");
        if (idx == -1) idx = line.indexOf("Вы можете свободно");
        if (idx >= 0) {
            String before = line.substring(0, idx);
            String after = line.substring(idx);
            if (!before.isEmpty()) {
                FontRenderUtility.drawString(graphics, before, x, y, normalColor, true);
            }
            int offX = before.isEmpty() ? 0 : FontRenderUtility.getStringWidth(before);
            FontRenderUtility.drawString(graphics, after, x + offX, y, yellowColor, true);
            return true;
        } else {
            FontRenderUtility.drawString(graphics, line, x, y, normalColor, true);
            return false;
        }
    }

    public static void drawDescriptionText(GuiGraphics graphics, String line, int x, int y, int alpha, String context) {
        drawDescriptionLine(graphics, line, x, y, alpha / 255f, false);
    }

    public static void drawDescriptionText(GuiGraphics graphics, String line, int x, int y, float alpha, String context) {
        drawDescriptionLine(graphics, line, x, y, alpha, false);
    }

    public static void drawDescriptionBackground(GuiGraphics graphics, int x, int y, int w, int h, float alpha) {
        drawDescriptionBackground(graphics, x, y, w, h, alpha, ClickGui.isAcrylicBlurEnabled());
    }

    public static void drawDescriptionBackground(GuiGraphics graphics, int x, int y, int w, int h, float alpha, boolean allowBlur) {
        if (alpha <= 0f || w <= 0 || h <= 0) return;
        ClickGui cfg = ModuleManager.get(ClickGui.class);
        int radius = Math.min(6, Math.min(w, h) / 2);
        boolean blurred = allowBlur && ravex.utility.render.KawaseBlur.drawAcrylic(graphics, x, y, w, h, radius, alpha);
        int rawAlpha = (int) (cfg.descriptionOpacity * alpha * DESCRIPTION_BG_ALPHA_SCALE);
        int bgAlpha = blurred ? Math.max((int) (54f * alpha), Math.round(rawAlpha * 0.66f)) : rawAlpha;
        if (bgAlpha > 0) {
            ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, x, y, w, h, radius,
                ColorUtility.setAlpha(0x000A0C16, Math.min(255, bgAlpha)));
        }
        if (cfg.outlines) {
            ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, x, y, w, h, radius, 1.0f,
                ColorUtility.applyAlpha(cfg.outlineColor, Math.min(1.0f, alpha * 0.72f)));
        }
    }

    private static String cachedWrapText;
    private static int cachedWrapWidth;
    private static List<String> cachedWrapLines;

    private static List<String> wrapTextCached(String text, int maxWidthPx) {
        if (text.equals(cachedWrapText) && maxWidthPx == cachedWrapWidth && cachedWrapLines != null) {
            return cachedWrapLines;
        }
        List<String> lines = wrapText(text, maxWidthPx);
        cachedWrapText = text;
        cachedWrapWidth = maxWidthPx;
        cachedWrapLines = lines;
        return lines;
    }

    private static String lastFormatCode(String s) {
        if (s == null || s.isEmpty()) return "";
        for (int i = s.length() - 2; i >= 0; i--) {
            if (s.charAt(i) == '\u00A7') {
                char c = Character.toLowerCase(s.charAt(i + 1));
                if ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || c == 'r') {
                    return s.substring(i, i + 2);
                }
            }
        }
        return "";
    }

    private static List<String> wrapText(String text, int maxWidthPx) {
        List<String> lines = new ArrayList<>();
        if (text == null || text.isEmpty()) {
            lines.add("");
            return lines;
        }
        String[] raw = text.split("\n");
        for (String segment : raw) {
            if (FontRenderUtility.getStringWidth(segment) <= maxWidthPx) {
                lines.add(segment);
                continue;
            }
            String active = "";
            StringBuilder line = new StringBuilder();
            for (String word : segment.split(" ")) {
                String prefix = line.length() == 0 ? active : "";
                String candidate = line.length() == 0 ? prefix + word : line.toString() + " " + word;
                if (FontRenderUtility.getStringWidth(candidate) > maxWidthPx && line.length() > 0) {
                    String finished = line.toString();
                    lines.add(finished);
                    active = lastFormatCode(finished);
                    line = new StringBuilder(active + word);
                } else {
                    if (line.length() == 0) {
                        line.append(prefix).append(word);
                    } else {
                        line.append(' ').append(word);
                    }
                }
            }
            if (line.length() > 0) lines.add(line.toString());
        }
        return lines;
    }

    private void renderStars(GuiGraphics graphics, float appearAnim) {
        if (this.width <= 0 || this.height <= 0 || appearAnim <= 0.01f) return;

        var gp = ModuleManager.get(ravex.modules.client.GuiParticles.class);
        int count = (int) gp.amount;
        count = Math.min(count, 120);
        String pType = gp.type;
        int pColor = gp.color;
        float pSize = (float) gp.size;
        float pSpeed = (float) gp.speed;

        boolean reinit = !starsInit
            || !pType.equals(lastParticleType)
            || Math.abs(pSpeed - lastParticleSpeed) > 0.01f
            || Math.abs(pSize - lastParticleSize) > 0.01f;

        boolean isSnow = "Snow".equals(pType);

        if (reinit) {
            starsInit = true;
            lastParticleType = pType;
            lastParticleSpeed = pSpeed;
            lastParticleSize = pSize;
            java.util.Random rng = new java.util.Random(0xDEADBEEFL);
            for (int i = 0; i < 120; i++) {
                starX[i]     = rng.nextFloat() * this.width;
                starY[i]     = rng.nextFloat() * this.height;
                float s = 0.5f + rng.nextFloat() * 1.5f;
                if (isSnow) {
                    starVx[i] = (rng.nextFloat() - 0.5f) * 0.035f * s * pSpeed;
                    starVy[i] = (0.045f + rng.nextFloat() * 0.065f) * s * pSpeed;
                    starAlpha[i] = 0.40f + rng.nextFloat() * 0.45f;
                    starSize[i]  = Math.max(2.0f, 2.5f + rng.nextFloat() * 4.5f + (pSize - 3f));
                } else {
                    starVx[i] = (rng.nextFloat() - 0.5f) * 0.15f * s * pSpeed;
                    starVy[i] = (rng.nextFloat() - 0.5f) * 0.15f * s * pSpeed;
                    starAlpha[i] = 0.15f + rng.nextFloat() * 0.30f;
                    starSize[i]  = Math.max(0.5f, 1f + rng.nextFloat() * 4f + (pSize - 3f));
                }
            }
        }

        long now   = System.currentTimeMillis();
        float dt   = Math.min(32f, now - lastStarTick);
        if (lastStarTick == 0) dt = 16f;
        lastStarTick = now;

        Identifier particleTex = ravex.utility.render.TextureLoaderUtility.getParticleTexture(pType, pColor);

        int pR = (pColor >> 16) & 0xFF;
        int pG = (pColor >> 8) & 0xFF;
        int pB = pColor & 0xFF;

        for (int i = 0; i < count; i++) {
            if (isSnow) {
                float sway = (float) Math.sin(now * 0.0014 + i * 1.9) * 0.025f * pSpeed;
                starX[i] += (starVx[i] + sway) * dt;
                starY[i] += starVy[i] * dt;
            } else {
                starX[i] += starVx[i] * dt;
                starY[i] += starVy[i] * dt;
            }

            if (starX[i] < -16)               starX[i] += this.width + 32;
            if (starX[i] > this.width + 16)   starX[i] -= this.width + 32;
            if (starY[i] < -16)               starY[i] += this.height + 32;
            if (starY[i] > this.height + 16)  starY[i] -= this.height + 32;

            float pulse = (float)(Math.sin(now * 0.0015 + i * 1.7) * 0.5 + 0.5);
            float currentAlpha = (isSnow ? (starAlpha[i] * (0.82f + 0.18f * pulse)) : (0.15f + pulse * 0.30f)) * appearAnim;

            int alpha = Math.max(0, Math.min(255, (int)(currentAlpha * 255)));
            if (alpha <= 1) continue;
            float sizeMul = 0.55f + 0.45f * appearAnim;
            int sx = (int) starX[i];
            int sy = (int) starY[i];
            int sz = Math.max(3, Math.round(starSize[i] * 2f * sizeMul));

            if (particleTex != null) {
                if (isSnow) {
                    float rot = (float) ((now * 0.0005 * (0.6 + (i % 5) * 0.2) * ((i & 1) == 0 ? 1 : -1)) + i);
                    var pose = graphics.pose();
                    pose.pushMatrix();
                    pose.translate(starX[i] + sz * 0.5f, starY[i] + sz * 0.5f);
                    pose.rotate(rot);
                    pose.translate(-sz * 0.5f, -sz * 0.5f);
                    graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, particleTex,
                        0, 0, 0f, 0f, sz, sz, sz, sz, (alpha << 24) | 0x00FFFFFF);
                    pose.popMatrix();
                } else {
                    graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, particleTex,
                        sx, sy, 0f, 0f, sz, sz, sz, sz, (alpha << 24) | 0x00FFFFFF);
                }
            } else {
                int col = (alpha << 24) | (pR << 16) | (pG << 8) | pB;
                graphics.fill(sx, sy, sx + sz, sy + sz, col);
            }
        }
    }
}
