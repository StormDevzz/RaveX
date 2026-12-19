package ravex.gui.hudeditor;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import ravex.utility.render.ColorUtility;
import ravex.modules.Module;
import ravex.parameter.Parameter;
import ravex.gui.clickgui.ParameterElement;
import ravex.utility.render.FontRenderUtility;
import ravex.utility.render.Render2DUtility;
import ravex.utility.render.TextureLoaderUtility;
import ravex.utility.render.animate.AnimationUtility;
import ravex.modules.client.ClickGui;
import ravex.manager.ModuleManager;
import ravex.event.EventBusHolder;
import ravex.event.client.SoundEvent;
import java.util.ArrayList;
import java.util.List;

public class HudModuleEntry {
    private final Module module;
    private final List<ParameterElement> paramEntries = new ArrayList<>();
    private final Render2DUtility.HoverGlowRenderer glowRenderer;
    private float hoverProgress;
    private float enableAnim;
    private float pressAnim = 0f;
    private long flashStartMs = -1L;
    private float flashPeak = 1f;
    private long lastFrameNanos = System.nanoTime();
    private boolean lastHovered;
    private boolean wasEnabled;
    private long enableStartNs = -1L;
    private float enableFrom = 0f;
    private boolean enableForward = true;
    private static final long ENABLE_MS = 240L;
    private static final long DISABLE_MS = 180L;
    private static final long FLASH_DURATION_MS = 600L;
    private static final float PRESS_SCALE_MIN = 0.93f;

    public HudModuleEntry(Module module) {
        this.module = module;
        this.glowRenderer = new Render2DUtility.HoverGlowRenderer("hud_glow_" + module.getName());
        this.enableAnim = module.getEnabled() ? 1f : 0f;
        this.wasEnabled = module.getEnabled();
        for (Parameter<?> p : module.getParameters()) {
            paramEntries.add(new ParameterElement(p, module.getName()));
        }
    }

    public Module getModule() { return module; }
    public List<ParameterElement> getParamEntries() { return paramEntries; }

    public void triggerFlash(float peak) {
        this.flashPeak = peak;
        this.flashStartMs = System.currentTimeMillis();
    }

    private float updateFlash() {
        if (flashStartMs < 0L) return 0f;
        long elapsed = System.currentTimeMillis() - flashStartMs;
        if (elapsed >= FLASH_DURATION_MS) {
            flashStartMs = -1L;
            return 0f;
        }
        float t = elapsed / (float) FLASH_DURATION_MS;
        return flashPeak * (1f - AnimationUtility.Easing.CUBIC_OUT.apply(t));
    }

    public void render(GuiGraphics g, int x, int y, int width, boolean hovered, boolean enabled, int alpha, int accentColor, int mouseX, int mouseY, boolean expanded, float expandAnim) {
        long nowNs = System.nanoTime();
        float dt = Math.min(0.05f, Math.max(0.001f, (nowNs - lastFrameNanos) / 1_000_000_000f));
        lastFrameNanos = nowNs;

        if (hovered) {
            if (!lastHovered) {
                EventBusHolder.get().post(new SoundEvent(SoundEvent.Type.HOVER, 0.5f));
            }
            hoverProgress = Math.min(1.0f, hoverProgress + 0.12f);
        } else {
            hoverProgress = Math.max(0.0f, hoverProgress - 0.10f);
        }
        lastHovered = hovered;

        float targetAnim = enabled ? 1.0f : 0.0f;
        if (enabled != wasEnabled) {
            enableForward = enabled;
            enableFrom = enableAnim;
            enableStartNs = System.nanoTime();
        }
        wasEnabled = enabled;

        // same eased timing as the click gui
        if (enableStartNs >= 0L) {
            long durNs = (enableForward ? ENABLE_MS : DISABLE_MS) * 1_000_000L;
            float t = Math.min(1f, (System.nanoTime() - enableStartNs) / (float) durNs);
            enableAnim = enableFrom + (targetAnim - enableFrom) * AnimationUtility.Easing.QUART_BOTH.apply(t);
            if (t >= 1f) enableStartNs = -1L;
        } else {
            enableAnim = targetAnim;
        }

        boolean lmbDown = false;
        try {
            lmbDown = org.lwjgl.glfw.GLFW.glfwGetMouseButton(
                ravex.mcwrapper.MinecraftWrapper.getWrapper().getWindow().handle(),
                org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        } catch (Throwable ignored) {}
        float pressTarget = (hovered && lmbDown) ? 1.0f : 0.0f;
        float pressSpeed = pressTarget > pressAnim ? 18f : 10f;
        pressAnim += (pressTarget - pressAnim) * (1f - (float) Math.exp(-dt * pressSpeed));
        if (Math.abs(pressTarget - pressAnim) < 0.003f) pressAnim = pressTarget;
        float pressEased = AnimationUtility.Easing.CUBIC_OUT.apply(Math.max(0f, Math.min(1f, pressAnim)));
        float pressScale = 1f - (1f - PRESS_SCALE_MIN) * pressEased;

        int btnH = (int) ModuleManager.get(ClickGui.class).buttonHeight;
        int btnRadius = Math.min(5, btnH / 2);
        float aScale = alpha / 255f;

        int cfgBtnOp = (int) ModuleManager.get(ClickGui.class).buttonOpacity;
        int baseCardAlpha = Math.round(Math.max(10, Math.min(48, cfgBtnOp)) * aScale);
        int mergedBg = ColorUtility.withAlpha(0xFFFFFF, baseCardAlpha);
        if (enableAnim > 0.01f) {
            mergedBg = ColorUtility.overlay(mergedBg, ColorUtility.withAlpha(accentColor, Math.round(66f * enableAnim * aScale)));
        }
        if (hoverProgress > 0.01f) {
            int hoverAlpha = Math.round(hoverProgress * (enableAnim > 0.5f ? 22f : 16f) * aScale);
            mergedBg = ColorUtility.overlay(mergedBg, ColorUtility.withAlpha(0xFFFFFF, hoverAlpha));
        }
        float flash = updateFlash();
        if (flash > 0.003f) {
            mergedBg = ColorUtility.overlay(mergedBg, ColorUtility.withAlpha(accentColor, Math.round(flash * 28f * aScale)));
        }
        if (pressEased > 0.01f) {
            mergedBg = ColorUtility.overlay(mergedBg, ColorUtility.withAlpha(0x000000, Math.round(pressEased * 32f)));
        }

        boolean scaled = pressScale < 0.999f;
        if (scaled) {
            float cx = x + width * 0.5f;
            float cy = y + btnH * 0.5f;
            g.pose().pushMatrix();
            g.pose().translate(cx, cy);
            g.pose().scale(pressScale, pressScale);
            g.pose().translate(-cx, -cy);
        }

        ravex.utility.render.KawaseBlur.drawRoundedSolid(g, x, y, width, btnH, btnRadius, mergedBg);

        if (hoverProgress > 0.01f) {
            int glowAlpha = (int) (hoverProgress * 65 * aScale);
            int whiteGlow = ColorUtility.withAlpha(0xFFFFFFFF, glowAlpha);
            glowRenderer.render(g, x, y, width, btnH, btnRadius,
                (float) mouseX, (float) (y + btnH / 2.0f), 26.0f, 13.0f, whiteGlow);
        }

        int baseColor = ColorUtility.interpolate(0xFFC8CFE2, 0xFFFFFFFF, enableAnim);
        int textColor = ColorUtility.interpolate(baseColor, 0xFFFFFFFF, AnimationUtility.Easing.CUBIC_OUT.apply(hoverProgress));
        textColor = ColorUtility.withAlpha(textColor, alpha);

        String name = ravex.utility.misc.LanguageUtility.moduleName(module.getName());
        String displayName = name.endsWith("Hud") ? name.substring(0, name.length() - 3) : name;

        int textY = y + (btnH - FontRenderUtility.getFontHeight()) / 2 + 1;
        FontRenderUtility.drawString(g, displayName, x + 7, textY, textColor, false);

        boolean hasParams = !module.getParameters().isEmpty();
        if (hasParams && ModuleManager.get(ClickGui.class).showGear) {
            int dotColBase = ColorUtility.interpolate(0xFFB4BED8, 0xFFFFFFFF, Math.max(hoverProgress, enableAnim * 0.75f));
            if (expandAnim > 0.05f) {
                dotColBase = ColorUtility.interpolate(dotColBase, ColorUtility.setAlpha(accentColor, 255), expandAnim * 0.8f);
            }
            int dotCol = ColorUtility.withAlpha(dotColBase, alpha);
            float dotRadius = 1.25f;
            float dotCy = y + btnH * 0.5f;
            float rightDotCx = x + width - 7.0f;
            for (int d = 0; d < 3; d++) {
                float cx = rightDotCx - (2 - d) * 4.4f;
                Render2DUtility.drawPixelPerfectCircle(g, cx, dotCy, dotRadius, dotCol);
            }
        }

        if (scaled) {
            g.pose().popMatrix();
        }
    }

    public int getExpandedParamCount() {
        int count = 0;
        for (ParameterElement pe : paramEntries) {
            if (pe.getExpandAnimProgress() > 0.005f) count++;
        }
        return count;
    }
}
