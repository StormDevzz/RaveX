package ravex.gui.clickgui;
import ravex.utility.render.ColorUtility;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import ravex.modules.Module;
import ravex.modules.client.ClickGui;
import ravex.mcwrapper.MinecraftWrapper;
import ravex.utility.render.FontRenderUtility;
import ravex.utility.render.Render2DUtility;
import ravex.utility.render.animate.AnimationUtility;
import ravex.parameter.Parameter;

import java.awt.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import ravex.manager.ModuleManager;
import ravex.event.EventBusHolder;
import ravex.event.client.SoundEvent;
import ravex.modules.Modules;

public class ModuleButton {
    public static final Set<Module> expandedModules = new HashSet<>();
    private static long lastGearTick = System.currentTimeMillis();
    private static float frameDt = 1f / 60f;
    private static final int MAX_INLINE_HEIGHT = 800;
    // polled once per frame, not per button
    private static boolean lmbDown = false;

    public static float getFrameDt() {
        return frameDt;
    }

    private float inlineScrollTarget = 0f;
    private float inlineScrollAnim = 0f;
    private float searchReveal = 1.0f;
    private float lastRevealH = 1.0f;
    private float searchMatchAnim = 0.0f;
    private boolean matchesSearch = true;

    public static void tickAllGears() {
        long now = System.currentTimeMillis();
        float dt = Math.min(100f, now - lastGearTick) / 1000f;
        lastGearTick = now;
        frameDt = dt;
        try {
            lmbDown = org.lwjgl.glfw.GLFW.glfwGetMouseButton(
                MinecraftWrapper.getWrapper().getWindow().handle(),
                org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        } catch (Throwable ignored) {
            lmbDown = false;
        }
        float speed = (float) ModuleManager.get(ClickGui.class).gearRotationSpeed;
        if (speed > 0) {
            for (Module m : expandedModules) {
                float cur = m.getGearAngle();
                m.setGearAngle(cur + speed * dt, now);
            }
        }
        float decay = (float) Math.exp(-dt * 12f);
        for (Module m : ravex.manager.ModuleManager.INSTANCE.getModules()) {
            if (expandedModules.contains(m)) continue;
            float cur = m.getGearAngle();
            if (Math.abs(cur) > 0.01f) {
                float newAngle = cur * decay;
                if (Math.abs(newAngle) < 0.01f) newAngle = 0f;
                m.setGearAngle(newAngle, now);
            }
        }
    }

    private final Module module;
    private final String searchKey;
    private final List<ParameterElement> parameterElements = new ArrayList<>();
    private float hoverProgress = 0.0f;
    private float enableAnim = 0.0f;
    private boolean expanded = false;
    private float expandAnim = 0.0f;
    private float closingGearAngle = 0f;
    private float hoverGlow = 0.0f;
    private float bindAnim = 0.0f;
    private float bindingShowAnim = 0.0f;
    private long flashStartMs = -1L;
    private float flashPeak = 1f;
    private static final long FLASH_DURATION_MS = 600L;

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

    void triggerFlash(float peak) {
        flashPeak = peak;
        flashStartMs = System.currentTimeMillis();
    }

    // wobble when a right click finds no settings
    private long shakeStartNs = -1L;
    private static final long SHAKE_MS = 240L;

    private float updateShake() {
        if (shakeStartNs < 0L) return 0f;
        float t = (System.nanoTime() - shakeStartNs) / (SHAKE_MS * 1_000_000f);
        if (t >= 1f) {
            shakeStartNs = -1L;
            return 0f;
        }
        return (float) Math.sin(t * Math.PI * 6.0) * 3.5f * (1f - t);
    }

    public void triggerShake() {
        shakeStartNs = System.nanoTime();
    }
    private double circleX = -1;
    private double circleY = -1;
    private final Render2DUtility.HoverGlowRenderer glowRenderer;
    private boolean lastHovered = false;
    private boolean wasEnabled = false;
    private long enableStartNs = -1L;
    private float enableFrom = 0f;
    private static final long ENABLE_MS = 240L;
    private static final long DISABLE_MS = 180L;
    private float pressAnim = 0.0f;
    private static final float PRESS_SCALE_MIN = 0.93f;
    private static final float PRESS_DOWN_SPEED = 18f;
    private static final float PRESS_UP_SPEED = 10f;

    public ModuleButton(Module module) {
        this.module = module;
        this.searchKey = module.getName() + " " + ravex.utility.misc.LanguageUtility.moduleName(module.getName());
        this.glowRenderer = new Render2DUtility.HoverGlowRenderer("btn_glow_" + module.getName());
        wasEnabled = module.getEnabled();
        if (module.getKeyBind() != org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN) {
            bindAnim = 1.0f;
        }
        for (Parameter<?> p : module.getParameters()) {
            parameterElements.add(new ParameterElement(p, module.getName()));
        }
    }

    // built once, search pass runs each frame
    public String getSearchKey() { return searchKey; }

    public boolean isExpanded() { return expanded || expandAnim > 0.001f; }

    public void collapse() {
        expanded = false;
        closingGearAngle = 0f;
        inlineScrollTarget = 0f;
        inlineScrollAnim = 0f;
        expandedModules.remove(module);
    }

    public void onGuiOpen() {
        collapse();
        expandAnim = 0f;
        hoverProgress = 0f;
        hoverGlow = 0f;
        circleX = -1;
        circleY = -1;
        lastHovered = false;
        pressAnim = 0f;
        flashStartMs = -1L;
        shakeStartNs = -1L;
        wasEnabled = module.getEnabled();
        enableAnim = wasEnabled && !"Settings".equals(module.getName()) ? 1.0f : 0.0f;
        enableStartNs = -1L;
        bindAnim = module.getKeyBind() != org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN ? 1.0f : 0.0f;
        bindingShowAnim = 0.0f;
        searchReveal = 1.0f;
        lastRevealH = 1.0f;
        searchMatchAnim = 0.0f;
        matchesSearch = true;
    }

    public float getSearchReveal() { return searchReveal; }

    public void updateSearchReveal(boolean matches, boolean hasQuery) {
        matchesSearch = matches;
        float dt = Math.min(0.05f, Math.max(0.001f, frameDt));
        float target = (!hasQuery || matches) ? 1.0f : 0.0f;
        float speed = target > searchReveal ? 15f : 19f;
        searchReveal += (target - searchReveal) * (1f - (float) Math.exp(-dt * speed));
        if (Math.abs(target - searchReveal) < 0.003f) searchReveal = target;
        lastRevealH = searchReveal * searchReveal * (3f - 2f * searchReveal);

        float matchTarget = (hasQuery && matches) ? 1.0f : 0.0f;
        searchMatchAnim += (matchTarget - searchMatchAnim) * (1f - (float) Math.exp(-dt * 14f));
        if (Math.abs(matchTarget - searchMatchAnim) < 0.003f) searchMatchAnim = matchTarget;
    }

    // row height this frame, also used to skip offscreen rows
    public int getLayoutHeight(int panelWidth) {
        if (lastRevealH < 0.005f) return 0;
        int btnH = (int) ModuleManager.get(ClickGui.class).buttonHeight;
        int row = Math.max(0, Math.round((btnH + 3) * lastRevealH));
        if (!parameterElements.isEmpty() && expandAnim > 0.0001f) {
            row += Math.round(getExpandedHeight(panelWidth) * lastRevealH);
        }
        return row;
    }

    public int getExpandedHeight(int panelWidth) {
        int paramW = Math.max(40, panelWidth - 12);
        int h = 0;
        for (ParameterElement pe : parameterElements) {
            if (pe.getParameter().isVisible() || pe.getExpandAnimProgress() > 0.001f) {
                h += pe.getHeight(paramW);
            }
        }
        return (int) ((Math.min(h, MAX_INLINE_HEIGHT) + 6) * expandAnim);
    }

    public boolean onInlineScroll(double mouseX, double mouseY, double amount, int x, int y, int width) {
        int paramW = Math.max(40, width - 12);
        int scrollOffset = Math.round(inlineScrollAnim);
        int pY = y + 3 - scrollOffset;

        int fullH = 0;
        for (ParameterElement pe : parameterElements) {
            if (pe.getParameter().isVisible() || pe.getExpandAnimProgress() > 0.001f) {
                fullH += pe.getHeight(paramW);
            }
        }
        int maxScroll = Math.max(0, fullH - MAX_INLINE_HEIGHT);

        float prev = inlineScrollTarget;
        inlineScrollTarget = Math.max(0, Math.min(maxScroll, inlineScrollTarget - (float)(amount * 36)));
        boolean listScrolled = Math.abs(inlineScrollTarget - prev) > 0.01f;

        boolean paramConsumed = false;
        pY = y + 3 - scrollOffset;
        for (ParameterElement pe : parameterElements) {
            if (!pe.getParameter().isVisible() && pe.getExpandAnimProgress() < 0.001f) continue;
            int pHeight = pe.getHeight(paramW);
            if (pe.mouseScrolled(mouseX, mouseY, amount, x + 6, pY, paramW, pHeight)) {
                paramConsumed = true;
            }
            pY += pHeight;
        }

        return listScrolled || paramConsumed;
    }

    public void render(GuiGraphics graphics, int x, int y, int width, int mouseX, int mouseY, int[] currentYOut, int viewTop, int viewBot) {
        render(graphics, x, y, width, mouseX, mouseY, currentYOut, "", viewTop, viewBot);
    }

    public void render(GuiGraphics graphics, int x, int y, int width, int mouseX, int mouseY, int[] currentYOut, String searchQuery, int viewTop, int viewBot) {
        int currentY = currentYOut[0];
        if (lastRevealH < 0.005f) {
            return;
        }
        int btnH = (int) ModuleManager.get(ClickGui.class).buttonHeight;
        int btnRadius = Math.min(5, btnH / 2);
        int btnX = x + 4;
        int btnW = width - 8;

        boolean inRect = lastRevealH > 0.55f
            && mouseX >= btnX && mouseX <= btnX + btnW && mouseY >= currentY && mouseY <= currentY + btnH
            && currentY + btnH > viewTop && currentY < viewBot;
        boolean hovered = inRect;
        boolean searching = searchQuery != null && !searchQuery.isEmpty();
        if (searching && !matchesSearch) hovered = false;
        if (inRect && btnRadius > 0) {
            if (mouseX < btnX + btnRadius) {
                float dx = (btnX + btnRadius) - mouseX;
                if (mouseY < currentY + btnRadius) {
                    float dy = (currentY + btnRadius) - mouseY;
                    if (dx * dx + dy * dy > btnRadius * btnRadius) hovered = false;
                } else if (mouseY > currentY + btnH - btnRadius) {
                    float dy = mouseY - (currentY + btnH - btnRadius);
                    if (dx * dx + dy * dy > btnRadius * btnRadius) hovered = false;
                }
            } else if (mouseX > btnX + btnW - btnRadius) {
                float dx = mouseX - (btnX + btnW - btnRadius);
                if (mouseY < currentY + btnRadius) {
                    float dy = (currentY + btnRadius) - mouseY;
                    if (dx * dx + dy * dy > btnRadius * btnRadius) hovered = false;
                } else if (mouseY > currentY + btnH - btnRadius) {
                    float dy = mouseY - (currentY + btnH - btnRadius);
                    if (dx * dx + dy * dy > btnRadius * btnRadius) hovered = false;
                }
            }
        }

        if (hovered) {
            ClickGUI.hoveredDescription = module.getDescription();
            if (!lastHovered) {
                EventBusHolder.get().post(new SoundEvent(SoundEvent.Type.HOVER, 0.5f));
            }
            hoverProgress = Math.min(1.0f, hoverProgress + 0.10f);
        } else {
            hoverProgress = Math.max(0.0f, hoverProgress - 0.10f);
        }
        lastHovered = hovered;

        float targetAnim = module.getEnabled() ? 1.0f : 0.0f;
        if (module.getEnabled() != wasEnabled) {
            enableFrom = enableAnim;
            enableStartNs = System.nanoTime();
        }
        wasEnabled = module.getEnabled();
        boolean enabledNow = module.getEnabled();

        // eased over real time, so it feels the same at any fps
        // settings stays functional, always drawn as off
        if ("Settings".equals(module.getName())) {
            enableAnim = 0f;
            enableStartNs = -1L;
        } else if (enableStartNs >= 0L) {
            long durNs = (enabledNow ? ENABLE_MS : DISABLE_MS) * 1_000_000L;
            float t = Math.min(1f, (System.nanoTime() - enableStartNs) / (float) durNs);
            enableAnim = enableFrom + (targetAnim - enableFrom) * AnimationUtility.Easing.QUART_BOTH.apply(t);
            if (t >= 1f) enableStartNs = -1L;
        } else {
            enableAnim = targetAnim;
        }

        // shrink while LMB held, spring back on release
        float pressTarget = (hovered && lmbDown && (!searching || matchesSearch)) ? 1.0f : 0.0f;
        float pressSpeed = pressTarget > pressAnim ? PRESS_DOWN_SPEED : PRESS_UP_SPEED;
        float pressStep = 1f - (float) Math.exp(-getFrameDt() * pressSpeed);
        pressAnim += (pressTarget - pressAnim) * pressStep;
        if (Math.abs(pressTarget - pressAnim) < 0.003f) pressAnim = pressTarget;
        float pressEased = AnimationUtility.Easing.CUBIC_OUT.apply(Math.max(0f, Math.min(1f, pressAnim)));
        float pressScale = 1f - (1f - PRESS_SCALE_MIN) * pressEased;
        boolean revealAnimating = lastRevealH < 0.998f;
        boolean scaled = pressScale < 0.999f || revealAnimating;

        int activeColor = ColorUtility.getActiveColor();
        int cfgBtnOp = (int) ModuleManager.get(ClickGui.class).buttonOpacity;
        int baseCardAlpha = Math.round(Math.max(10, Math.min(48, cfgBtnOp)) * lastRevealH);
        int disabledBg = ColorUtility.withAlpha(0xFFFFFF, baseCardAlpha);

        boolean hasParams = !module.getParameters().isEmpty();
        if (hasParams) {
            float targetExpand = expanded ? 1.0f : 0.0f;
            float speed = expanded ? 11f : 9f;
            float expandStep = 1f - (float) Math.exp(-getFrameDt() * speed);
            expandAnim += (targetExpand - expandAnim) * expandStep;
            if (Math.abs(targetExpand - expandAnim) < 0.0005f) {
                expandAnim = targetExpand;
            }
        } else {
            expandAnim = 0f;
        }
        int expandedH = (hasParams && expandAnim > 0.002f) ? getExpandedHeight(width) : 0;

        int mergedBg = disabledBg;
        if (enableAnim > 0.01f) {
            int enableAlpha = Math.round(enableAnim * 66f * lastRevealH);
            mergedBg = ColorUtility.overlay(mergedBg, ColorUtility.withAlpha(activeColor, enableAlpha));
        }
        if (hoverProgress > 0.01f) {
            int hoverAlpha = Math.round(hoverProgress * (enableAnim > 0.5f ? 22f : 16f) * lastRevealH);
            mergedBg = ColorUtility.overlay(mergedBg, ColorUtility.withAlpha(0xFFFFFFFF, hoverAlpha));
        }
        float flash = updateFlash();
        if (flash > 0.003f) {
            int flashAlpha = Math.round(flash * 28f * lastRevealH);
            mergedBg = ColorUtility.overlay(mergedBg, ColorUtility.withAlpha(activeColor, flashAlpha));
        }
        if (pressEased > 0.01f) {
            int pressAlpha = (int) (pressEased * 32);
            mergedBg = ColorUtility.overlay(mergedBg, ColorUtility.withAlpha(0x000000, pressAlpha));
        }

        // Draw unified rounded container when expanded, preserving Acrylic Blur translucency behind header & settings
        if (expandedH > 2) {
            int cardH = btnH + expandedH;
            boolean acrylicOn = ClickGui.isAcrylicBlurEnabled();
            int cardAlpha = Math.round((acrylicOn ? 56f : 168f) * Math.min(1f, expandAnim * 1.4f) * lastRevealH);
            int cardBg = ColorUtility.withAlpha(acrylicOn ? 0x0C0F1A : 0x191C2B, cardAlpha);
            ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, btnX, currentY, btnW, cardH, btnRadius, cardBg);
            var cgOut = ModuleManager.get(ClickGui.class);
            if (!acrylicOn && cgOut != null && cgOut.outlines) {
                int outCol = cgOut.outlineColor;
                int outA = Math.round(((outCol >>> 24) & 0xFF) * expandAnim * lastRevealH);
                if (outA > 1) {
                    ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, btnX, currentY, btnW, cardH, btnRadius, 0.85f,
                        ColorUtility.withAlpha(outCol, outA));
                }
            }
        }

        // centered scale keeps the plate inside the rounded bounds
        float shakeX = updateShake();
        boolean shaking = shakeX != 0f;
        float pressCx = btnX + btnW / 2f;
        float pressCy = currentY + btnH / 2f;
        if (scaled || shaking) {
            graphics.pose().pushMatrix();
            if (revealAnimating) {
                float slideX = (1f - lastRevealH) * -6f;
                float scaleY = Math.max(0.06f, lastRevealH);
                graphics.pose().translate(btnX + slideX, currentY);
                graphics.pose().scale(1f, scaleY);
                graphics.pose().translate(-btnX, -currentY);
            }
            if (pressScale < 0.999f) {
                graphics.pose().translate(pressCx, pressCy);
                graphics.pose().scale(pressScale, pressScale);
                graphics.pose().translate(-pressCx, -pressCy);
            }
            if (shaking) {
                graphics.pose().translate(shakeX, 0f);
            }
        }

        // Clean borderless rounded module card (no outline boxes around module buttons)
        ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, btnX, currentY, btnW, btnH, btnRadius, mergedBg);

        if (hovered) {
            hoverGlow = Math.min(1.0f, hoverGlow + 0.12f);
            float targetGX = (float) mouseX;
            float targetGY = currentY + btnH / 2.0f;
            if (circleX < 0) {
                circleX = targetGX;
                circleY = targetGY;
            } else {
                circleX += (targetGX - circleX) * 0.28;
                circleY += (targetGY - circleY) * 0.28;
            }
        } else {
            hoverGlow = Math.max(0.0f, hoverGlow - 0.10f);
            if (hoverGlow <= 0.01f) {
                circleX = -1;
            }
        }
        if (hoverGlow > 0.01f) {
            int alpha = (int) (hoverGlow * 65);
            int whiteGlow = ColorUtility.withAlpha(0xFFFFFFFF, alpha);
            glowRenderer.render(graphics, btnX, currentY, btnW, btnH, btnRadius,
                (float) circleX, (float) circleY, 26.0f, 13.0f, whiteGlow);
        }

        if (searchMatchAnim > 0.01f) {
            float mEase = searchMatchAnim * searchMatchAnim * (3f - 2f * searchMatchAnim);
            int searchBg = ColorUtility.withAlpha(activeColor, Math.round(30 * mEase * lastRevealH));
            ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, btnX, currentY, btnW, btnH, btnRadius, searchBg);
            int barH = Math.max(4, Math.round((btnH - 6) * mEase));
            int barY = currentY + (btnH - barH) / 2;
            ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, btnX + 2, barY, 2, barH, 1,
                ColorUtility.withAlpha(activeColor, Math.round(230 * mEase * lastRevealH)));
        }

        int baseColor = ColorUtility.interpolate(0xFFC8CFE2, 0xFFFFFFFF, enableAnim);
        int textColor = ColorUtility.interpolate(baseColor, 0xFFFFFFFF, AnimationUtility.Easing.CUBIC_OUT.apply(hoverProgress));
        if (searchMatchAnim > 0.01f) {
            textColor = ColorUtility.interpolate(textColor, 0xFFF2F6FF, searchMatchAnim * 0.45f);
        }

        String displayName = ravex.utility.misc.LanguageUtility.moduleName(module.getName());
        boolean binding = ClickGUI.bindingModuleButton == this;
        String bindSuffix = "";
        if (!binding && module.getKeyBind() != org.lwjgl.glfw.GLFW.GLFW_KEY_UNKNOWN) {
            String keyName = org.lwjgl.glfw.GLFW.glfwGetKeyName(module.getKeyBind(), 0);
            if (keyName == null) {
                if (module.getKeyBind() == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT_SHIFT) keyName = "RShift";
                else if (module.getKeyBind() == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT) keyName = "LShift";
                else if (module.getKeyBind() == org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE) keyName = "Space";
                else keyName = ravex.utility.misc.LanguageUtility.t("mb_key") + module.getKeyBind();
            } else {
                keyName = keyName.toUpperCase();
            }
            bindSuffix = " [" + keyName + "]";
        }

        float bindTarget = bindSuffix.isEmpty() ? 0.0f : 1.0f;
        if (bindAnim < bindTarget) {
            bindAnim = Math.min(bindTarget, bindAnim + 0.14f);
        } else if (bindAnim > bindTarget) {
            bindAnim = Math.max(bindTarget, bindAnim - 0.14f);
        }

        float bindingTarget = binding ? 1.0f : 0.0f;
        if (bindingShowAnim < bindingTarget) {
            bindingShowAnim = Math.min(bindingTarget, bindingShowAnim + 0.16f);
        } else if (bindingShowAnim > bindingTarget) {
            bindingShowAnim = Math.max(bindingTarget, bindingShowAnim - 0.12f);
        }

        int textY = currentY + (btnH - FontRenderUtility.getFontHeight()) / 2 + 1;
        int textX = btnX + 7;

        float bindingEase = AnimationUtility.Easing.CUBIC_OUT.apply(bindingShowAnim);
        float nameAlpha = (1f - bindingEase) * lastRevealH;
        if (nameAlpha > 0.01f) {
            int nameColor = ColorUtility.withAlpha(textColor, (int) (nameAlpha * 255));
            if (searchQuery != null && !searchQuery.isEmpty() && !module.getName().isEmpty()) {
                renderHighlightedName(graphics, displayName, textX, textY, nameColor, searchQuery, nameAlpha);
            } else {
                FontRenderUtility.drawString(graphics, displayName, textX, textY, nameColor, false);
            }

            float bindEase = AnimationUtility.Easing.CUBIC_OUT.apply(bindAnim);
            float bindAlpha = bindEase * ClickGUI.bindReveal * nameAlpha;
            if (!bindSuffix.isEmpty() && bindAlpha > 0.01f) {
                int suffixX = textX + FontRenderUtility.getStringWidth(displayName)
                    + (int) ((1f - bindEase) * 4f + (1f - ClickGUI.bindReveal) * 4f);
                int bindColor = ColorUtility.withAlpha(0xFF9EA6BE, (int) (bindAlpha * 255));
                FontRenderUtility.drawString(graphics, bindSuffix, suffixX, textY, bindColor, false);
            }
        }

        if (bindingEase > 0.01f) {
            float labelAlpha = bindingEase * ClickGUI.bindReveal;
            if (labelAlpha > 0.01f) {
                renderBindingLabel(graphics, x, width, textY, textColor, labelAlpha);
            }
        }

        // Crisp 2K-sharp pixel-snapped "..." settings dots
        if (hasParams && ModuleManager.get(ClickGui.class).showGear) {
            int dotColBase = ColorUtility.interpolate(0xFFB4BED8, 0xFFFFFFFF, Math.max(hoverProgress, enableAnim * 0.75f));
            if (expandAnim > 0.05f) {
                dotColBase = ColorUtility.interpolate(dotColBase, ColorUtility.setAlpha(activeColor, 255), expandAnim * 0.8f);
            }
            int dotCol = ColorUtility.withAlpha(dotColBase, Math.round(255 * lastRevealH));
            float dotRadius = 1.25f;
            float dotCy = currentY + btnH * 0.5f;
            float rightDotCx = btnX + btnW - 7.0f;
            for (int d = 0; d < 3; d++) {
                float cx = rightDotCx - (2 - d) * 4.4f;
                Render2DUtility.drawPixelPerfectCircle(graphics, cx, dotCy, dotRadius, dotCol);
            }
        }

        if (scaled || shaking) {
            graphics.pose().popMatrix();
        }

        currentY += btnH;

        if (expandedH > 0) {
            // Subtle divider separating module header and its settings inside the unified card
            graphics.fill(btnX + 5, currentY, btnX + btnW - 5, currentY + 1,
                ColorUtility.withAlpha(0xFFFFFF, Math.round(18 * expandAnim * lastRevealH)));

            int paramW = Math.max(40, width - 12);
            int paramAreaH = 0;
            for (ParameterElement pe : parameterElements) {
                if (pe.getParameter().isVisible() || pe.getExpandAnimProgress() > 0.001f) {
                    paramAreaH += pe.getHeight(paramW);
                }
            }

            inlineScrollAnim = inlineScrollTarget;
            int scrollOffset = Math.round(inlineScrollAnim);
            int pY = currentY + 3 - scrollOffset;
            int visTop = currentY + 1;
            int visBot = currentY + expandedH - 2;
            Render2DUtility.pushScissor(graphics, btnX + 1, currentY + 1, btnW - 2, Math.max(1, expandedH - 2));
            for (ParameterElement pe : parameterElements) {
                if (!pe.getParameter().isVisible() && pe.getExpandAnimProgress() < 0.001f) continue;
                int pHeight = pe.getHeight(paramW);
                int pBot = pY + pHeight;
                if (pBot > visTop && pY < visBot) {
                    pe.render(graphics, x + 6, pY, paramW, pHeight, mouseX, mouseY);
                }
                pY += pHeight;
            }

            int maxScroll = Math.max(0, paramAreaH - MAX_INLINE_HEIGHT);
            if (maxScroll > 0) {
                int sbX = btnX + btnW - 3;
                int sbY = currentY + 3;
                int sbH = Math.max(4, expandedH - 6);
                float ratio = sbH / (float) paramAreaH;
                int thumbH = Math.max(8, (int) (sbH * ratio));
                int thumbY = sbY + (int) ((sbH - thumbH) * (inlineScrollAnim / maxScroll));
                graphics.fill(sbX, sbY, sbX + 2, sbY + sbH, 0x16FFFFFF);
                graphics.fill(sbX, thumbY, sbX + 2, thumbY + thumbH, ColorUtility.withAlpha(0xFFFFFFFF, 72));
            }

            Render2DUtility.popScissor(graphics);
        }

        // same value the panel height math uses
        currentYOut[0] = currentYOut[0] + getLayoutHeight(width);
    }

    private void renderBindingLabel(GuiGraphics graphics, int x, int width, int y, int textColor, float alpha) {
        String base = ravex.utility.misc.LanguageUtility.t("mb_binding");
        String dot = ".";
        int baseW = FontRenderUtility.getStringWidth(base);
        int dotW = FontRenderUtility.getStringWidth(dot);
        int gap = 2;
        int spaceBeforeDots = 2;
        int totalW = baseW + spaceBeforeDots + dotW * 3 + gap * 2;
        int startX = x + (width - totalW) / 2;

        int baseColor = ColorUtility.withAlpha(textColor, (int) (alpha * 255));
        FontRenderUtility.drawString(graphics, base, startX, y, baseColor, true);

        long now = System.currentTimeMillis();
        int dotsX = startX + baseW + spaceBeforeDots;
        for (int i = 0; i < 3; i++) {
            double phase = now * 0.008 - i * 0.85;
            float wave = (float) (0.5 + 0.5 * Math.sin(phase));
            float eased = AnimationUtility.Easing.CUBIC_OUT.apply(wave);
            float dotAlpha = alpha * (0.2f + 0.8f * eased);
            int dotColor = ColorUtility.withAlpha(textColor, (int) (dotAlpha * 255));
            int dx = dotsX + i * (dotW + gap);
            int dy = y + (eased > 0.5f ? 0 : 1);
            FontRenderUtility.drawString(graphics, dot, dx, dy, dotColor, true);
        }
    }

    private void renderHighlightedName(GuiGraphics graphics, String text, int x, int y, int baseColor, String query, float alpha) {
        int fontH = FontRenderUtility.getFontHeight();
        int[] match = ravex.utility.misc.SearchUtility.findMatch(text, query);
        if (match == null) {
            FontRenderUtility.drawString(graphics, text, x, y, baseColor, true);
            return;
        }
        int matchIdx = match[0];
        int queryLen = match[1];
        if (matchIdx < 0) matchIdx = 0;
        if (matchIdx + queryLen > text.length()) queryLen = Math.max(0, text.length() - matchIdx);

        int currentX = x;
        if (matchIdx > 0) {
            String before = text.substring(0, matchIdx);
            FontRenderUtility.drawString(graphics, before, currentX, y, baseColor, true);
            currentX += FontRenderUtility.getStringWidth(before);
        }

        String matched = text.substring(matchIdx, matchIdx + queryLen);
        int matchedW = FontRenderUtility.getStringWidth(matched);
        int active = ColorUtility.getActiveColor();
        float mEase = Math.max(0.25f, searchMatchAnim);
        int pillBg = ColorUtility.withAlpha(active, Math.round(92 * mEase * alpha));
        int pillBorder = ColorUtility.withAlpha(active, Math.round(165 * mEase * alpha));
        ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, currentX - 2, y - 1, matchedW + 4, fontH + 1, 3, pillBg);
        ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, currentX - 2, y - 1, matchedW + 4, fontH + 1, 3, 0.75f, pillBorder);
        FontRenderUtility.drawString(graphics, matched, currentX, y, ColorUtility.withAlpha(0xFFFFFFFF, Math.round(255 * alpha)), true);
        currentX += matchedW;

        if (matchIdx + queryLen < text.length()) {
            FontRenderUtility.drawString(graphics, text.substring(matchIdx + queryLen), currentX, y, baseColor, true);
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, int x, int width, int[] currentYOut, net.minecraft.client.Minecraft mc) {
        int currentY = currentYOut[0];
        int advanceY = getLayoutHeight(width);
        if (lastRevealH < 0.45f) {
            currentYOut[0] = currentY + advanceY;
            return false;
        }
        int btnH = (int) ModuleManager.get(ClickGui.class).buttonHeight;
        int gap = 2;
        int paramH = expanded ? getExpandedHeight(width) : 0;
        int totalH = btnH + paramH + (expanded ? gap : 0);

        if (mouseX >= x && mouseX <= x + width && mouseY >= currentY && mouseY <= currentY + totalH) {
            if (mouseY <= currentY + btnH) {
                if (button == 0) {
                    module.toggle();
                } else if (button == 1 && !module.getParameters().isEmpty()) {
                    expanded = !expanded;
                    if (expanded) {
                        expandedModules.add(module);
                        inlineScrollTarget = 0;
                        inlineScrollAnim = 0;
                        triggerFlash(1f);
                        EventBusHolder.get().post(new SoundEvent(SoundEvent.Type.SETTINGS_OPEN, 0.6f));
                    } else {
                        expandedModules.remove(module);
                        closingGearAngle = 0f;
                        triggerFlash(0.55f);
                        EventBusHolder.get().post(new SoundEvent(SoundEvent.Type.SETTINGS_CLOSE, 0.6f));
                    }
                } else if (button == 1) {
                    ravex.utility.sound.SoundUtility.playNoSettings();
                    triggerShake();
                } else if (button == 2) {
                    if (ClickGUI.bindingModuleButton != null && ClickGUI.bindingModuleButton != this) {
                        ClickGUI.bindingModuleButton = null;
                    }
                    ClickGUI.bindingModuleButton = this;
                    bindAnim = 0f;
                    bindingShowAnim = 0f;
                }
            } else if (expanded) {
                int scrollOffset = Math.round(inlineScrollAnim);
                int pY = currentY + btnH + 3 - scrollOffset;
                int paramW = Math.max(40, width - 12);
                for (ParameterElement pe : parameterElements) {
                    if (!pe.getParameter().isVisible() && pe.getExpandAnimProgress() < 0.001f) continue;
                    int pH = pe.getHeight(paramW);
                    if (mouseX >= x + 6 && mouseX <= x + 6 + paramW && mouseY >= pY && mouseY <= pY + pH) {
                        if (pe.mouseClicked(mouseX, mouseY, button, x + 6, pY, paramW, pH)) {
                            currentYOut[0] = currentY + advanceY;
                            return true;
                        }
                    }
                    pY += pH;
                }
            }
            currentYOut[0] = currentY + advanceY;
            return true;
        }

        currentYOut[0] = currentY + advanceY;
        return false;
    }

    public Module getModule() {
        return module;
    }

    public List<ParameterElement> getParameterElements() {
        return parameterElements;
    }
}
