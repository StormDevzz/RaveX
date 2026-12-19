package ravex.gui.hudeditor;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import ravex.utility.render.ColorUtility;
import ravex.manager.ModuleManager;
import ravex.modules.Module;
import ravex.modules.client.Hud;
import ravex.modules.client.ClickGui;
import ravex.gui.clickgui.ParameterElement;
import ravex.utility.render.FontRenderUtility;
import ravex.utility.render.KawaseBlur;
import ravex.utility.render.Render2DUtility;
import ravex.utility.render.TextureLoaderUtility;
import ravex.utility.render.animate.AnimationUtility;
import ravex.event.EventBusHolder;
import ravex.event.client.SoundEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class HudPanel {
    public static final int PANEL_W = 128;
    public static final int HEADER_H = 26;
    private static final int MAX_INLINE_HEIGHT = 800;
    private final Map<Module, Long> shakeStartNs = new HashMap<>();
    private int panelX;
    private int panelY;
    private boolean panelDragging;
    private int panelDragOffX;
    private int panelDragOffY;
    private double scrollOffset = 0.0;
    private double scrollTarget = 0.0;
    private float renderX;
    private float renderY;
    private float rotation;
    private float lastRenderX;
    // drag follow and tilt run on springs
    private final AnimationUtility.SpringAnimation posSpringX = new AnimationUtility.SpringAnimation(0f);
    private final AnimationUtility.SpringAnimation posSpringY = new AnimationUtility.SpringAnimation(0f);
    private final AnimationUtility.SpringAnimation rotSpring = new AnimationUtility.SpringAnimation(0f);
    private long lastAnimNanos = System.nanoTime();
    private long lastGearTick = System.currentTimeMillis();
    private long lastExpandNanos = System.nanoTime();
    private final Set<Module> expandedModules = new HashSet<>();
    private final Map<Module, Float> expandAnimMap = new HashMap<>();
    private final List<HudModuleEntry> entries = new ArrayList<>();
    // the entry under the cursor, the description panel follows it
    private Module hoveredModule = null;
    private int lastPanelHeight = 0;

    public static boolean isEditorAcrylicEnabled() {
        return ClickGui.isAcrylicBlurEnabled() || Hud.isAcrylicBlurEnabled();
    }

    public HudPanel() {
        panelX = -1;
        panelY = 10;
        renderX = panelX;
        renderY = panelY;
        posSpringX.setValue(renderX);
        posSpringY.setValue(renderY);
        rebuildEntries();
    }

    public void rebuildEntries() {
        entries.clear();
        for (Module m : ModuleManager.INSTANCE.getHudModules()) {
            entries.add(new HudModuleEntry(m));
        }
        scrollOffset = 0.0;
        scrollTarget = 0.0;
    }

    public void init(int screenWidth) {
        if (panelX < 0) {
            panelX = (screenWidth - PANEL_W) / 2;
            renderX = panelX;
            posSpringX.setValue(renderX);
            posSpringY.setValue(renderY);
        }
    }

    public int getX() { return Math.round(renderX); }
    public int getY() { return Math.round(renderY); }

    public void setPanelDragging(boolean d, int offX, int offY) {
        panelDragging = d;
        panelDragOffX = offX;
        panelDragOffY = offY;
    }

    public boolean isPanelDragging() { return panelDragging; }
    public Module getHoveredModule() { return hoveredModule; }
    public int getPanelHeight() { return lastPanelHeight; }    public int getDragOffX() { return panelDragOffX; }
    public int getDragOffY() { return panelDragOffY; }

    public void dragTo(int mx, int my, int screenW, int screenH) {
        panelX = mx - panelDragOffX;
        panelY = my - panelDragOffY;
    }

    public void clamp(int screenW, int screenH) {
        if (panelX + PANEL_W > screenW) panelX = screenW - PANEL_W - 4;
        if (panelX < 0) panelX = 4;
        if (panelY < 0) panelY = 4;
    }

    public void scrollPixels(double verticalAmount) {
        double prev = scrollTarget;
        scrollTarget += verticalAmount * 36.0;
        if (Math.abs(scrollTarget - prev) > 0.1) {
            EventBusHolder.get().post(new SoundEvent(SoundEvent.Type.SCROLL, 0.35f));
        }
    }

    public int getEntryCount() { return entries.size(); }
    public boolean isExpanded(Module m) { return expandedModules.contains(m); }

    public void toggleExpanded(Module m) {
        HudModuleEntry targetEntry = null;
        for (HudModuleEntry e : entries) {
            if (e.getModule() == m) {
                targetEntry = e;
                break;
            }
        }
        if (expandedModules.contains(m)) {
            expandedModules.remove(m);
            if (targetEntry != null) targetEntry.triggerFlash(0.55f);
            EventBusHolder.get().post(new SoundEvent(SoundEvent.Type.SETTINGS_CLOSE, 0.6f));
        } else {
            expandedModules.add(m);
            if (targetEntry != null) targetEntry.triggerFlash(1.0f);
            EventBusHolder.get().post(new SoundEvent(SoundEvent.Type.SETTINGS_OPEN, 0.6f));
        }
    }

    private int getRowH() {
        return (int) ModuleManager.get(ClickGui.class).buttonHeight + 3;
    }

    private int getEntryExpandedHeight(HudModuleEntry entry, float expandAnim) {
        if (expandAnim <= 0.002f) return 0;
        int paramW = Math.max(40, PANEL_W - 12);
        int h = 0;
        for (ParameterElement pe : entry.getParamEntries()) {
            if (pe.getParameter().isVisible() || pe.getExpandAnimProgress() > 0.001f) {
                h += pe.getHeight(paramW);
            }
        }
        return (int) ((Math.min(h, MAX_INLINE_HEIGHT) + 6) * expandAnim);
    }

    public void render(GuiGraphics g, int mx, int my, int screenW, int screenH, int alpha, int accentColor) {
        if (alpha <= 5) return;
        clamp(screenW, screenH);
        int targetX = panelX;
        int targetY = panelY;
        int pw = PANEL_W;
        int headerH = HEADER_H;
        int rowH = getRowH();

        long nowNanos = System.nanoTime();
        float expandDt = Math.min(0.05f, (nowNanos - lastExpandNanos) / 1_000_000_000f);
        lastExpandNanos = nowNanos;
        for (HudModuleEntry entry : entries) {
            Module hud = entry.getModule();
            boolean expanded = expandedModules.contains(hud);
            float expandAnim = expandAnimMap.getOrDefault(hud, 0f);
            float targetExpand = expanded ? 1f : 0f;
            float speed = expanded ? 11f : 9f;
            float step = 1f - (float) Math.exp(-expandDt * speed);
            expandAnim += (targetExpand - expandAnim) * step;
            if (Math.abs(targetExpand - expandAnim) < 0.0005f) expandAnim = targetExpand;
            expandAnimMap.put(hud, expandAnim);
        }

        int totalRows = getContentHeight();
        int maxPh = Math.max(headerH + 40, (int) (screenH * 0.78f));
        int bottomPad = 6;
        int ph = Math.min(headerH + totalRows + bottomPad, maxPh);
        if (targetY + ph > screenH - 22) targetY = Math.max(4, screenH - ph - 22);
        if (targetY < 4) targetY = 4;

        int viewportH = ph - headerH - bottomPad;
        int maxScroll = Math.max(0, totalRows - viewportH);
        if (scrollTarget > 0) scrollTarget = 0;
        if (scrollTarget < -maxScroll) scrollTarget = -maxScroll;
        if (scrollOffset > 0) scrollOffset = 0;
        if (scrollOffset < -maxScroll) scrollOffset = -maxScroll;
        double scrollDelta = scrollTarget - scrollOffset;
        if (Math.abs(scrollDelta) < 0.5) {
            scrollOffset = scrollTarget;
        } else {
            scrollOffset += scrollDelta * 0.28;
        }
        if (scrollOffset > 0) scrollOffset = 0;
        if (scrollOffset < -maxScroll) scrollOffset = -maxScroll;

        long animNanos = System.nanoTime();
        float animDt = Math.min(50f, (animNanos - lastAnimNanos) / 1_000_000f);
        lastAnimNanos = animNanos;

        // critically damped follow, the panel settles without a snap
        float followStiffness = 220f;
        posSpringX.stiffness(followStiffness).damping(2f * (float) Math.sqrt(followStiffness)).mass(1f);
        posSpringY.stiffness(followStiffness).damping(2f * (float) Math.sqrt(followStiffness)).mass(1f);
        posSpringX.setTarget(targetX);
        posSpringY.setTarget(targetY);
        posSpringX.update(animDt);
        posSpringY.update(animDt);
        renderX = posSpringX.getValue();
        renderY = posSpringY.getValue();

        float deltaX = renderX - lastRenderX;
        float rotTargetDeg;
        if (deltaX > 0) {
            rotTargetDeg = Math.min(18f, 5f + deltaX * 6.0f);
        } else if (deltaX < 0) {
            rotTargetDeg = Math.max(-18f, -5f - (-deltaX) * 6.0f);
        } else {
            rotTargetDeg = 0;
        }
        // the tilt follows on a spring too
        float rotSpeed = panelDragging ? 150f : 110f;
        float rotTargetRad = rotTargetDeg * 0.017453292f;
        rotSpring.stiffness(rotSpeed).damping(2f * (float) Math.sqrt(rotSpeed)).mass(1f);
        rotSpring.setTarget(rotTargetRad);
        rotSpring.update(animDt);
        rotation = rotSpring.getValue();
        if (!panelDragging && Math.abs(rotation) < 0.0002f) {
            rotation = 0;
        }
        lastRenderX = renderX;
        int px = Math.round(renderX);
        int py = Math.round(renderY);
        lastPanelHeight = ph;
        int centerX = px + pw / 2;
        int centerY = py + ph / 2;
        float animAlpha = alpha / 255f;

        long now = System.currentTimeMillis();
        float dt = Math.min(100f, now - lastGearTick) / 1000f;
        lastGearTick = now;
        float speed = (float) ModuleManager.get(ClickGui.class).gearRotationSpeed;
        if (speed > 0) {
            for (Module m : expandedModules) {
                float cur = m.getGearAngle();
                m.setGearAngle(cur + speed * dt, now);
            }
        }
        float decay = (float) Math.exp(-dt * 12f);
        for (Module m : ModuleManager.INSTANCE.getHudModules()) {
            if (expandedModules.contains(m)) continue;
            float cur = m.getGearAngle();
            if (Math.abs(cur) > 0.01f) {
                float newAngle = cur * decay;
                if (Math.abs(newAngle) < 0.01f) newAngle = 0f;
                m.setGearAngle(newAngle, now);
            }
        }

        int pAlpha = (int) ModuleManager.get(ClickGui.class).panelOpacity;
        int cornerRadius = Math.min((int) ModuleManager.get(ClickGui.class).cornerRadius, ph / 2);

        float stretch = Math.abs(rotation) * 0.3f;
        boolean hasTransform = Math.abs(rotation) > 0.0001f || stretch > 0.0001f;
        if (hasTransform) {
            float scaleX = 1f + stretch;
            g.pose().pushMatrix();
            g.pose().translate(centerX, centerY);
            g.pose().scale(scaleX, 1f);
            g.pose().rotate(rotation);
            g.pose().translate(-centerX, -centerY);
        }

        Render2DUtility.drawNineSliceShadow(g, px, py, pw, ph, cornerRadius, 6,
            ColorUtility.withAlpha(0x000000, Math.round(75 * animAlpha)));

        boolean acrylicOn = isEditorAcrylicEnabled();
        boolean blurred = acrylicOn
            && KawaseBlur.drawAcrylic(g, px, py, pw, ph, cornerRadius, animAlpha);
        int tintAlpha = Math.round((blurred ? Math.max(92, Math.round(pAlpha * 0.58f)) : Math.max(140, pAlpha)) * animAlpha);
        int bodyColor = ColorUtility.withAlpha(0x141622, tintAlpha);
        KawaseBlur.drawRoundedSolid(g, px, py, pw, ph, cornerRadius, bodyColor);

        if (ModuleManager.get(ClickGui.class).outlines) {
            int outCol = ModuleManager.get(ClickGui.class).outlineColor;
            int outA = Math.round(((outCol >>> 24) & 0xFF) * animAlpha);
            if (outA > 2) {
                KawaseBlur.drawRoundedOutline(g, px, py, pw, ph, cornerRadius, 1.0f,
                    ColorUtility.withAlpha(outCol, outA));
            }
        }

        // HUD header with crisp 1:1 white palette icon and non-overlapping counter
        String hudTitle = "HUD";
        int titleW = FontRenderUtility.getStringWidth(hudTitle);
        int iconSize = 11;
        int iconY = py + (headerH - 2 - iconSize) / 2;
        int titleY = py + (headerH - 2 - FontRenderUtility.getFontHeight()) / 2 + 1;
        int iconCol = ColorUtility.withAlpha(0xFFF0F3FC, alpha);
        boolean showCounter = ModuleManager.get(Hud.class).showCounter;
        if (showCounter) {
            int iconX = px + 7;
            TextureLoaderUtility.drawCrispPaletteIcon(g, iconX, iconY, iconSize, iconCol);
            FontRenderUtility.drawString(g, hudTitle, iconX + iconSize + 5, titleY,
                ColorUtility.withAlpha(0xFFF2F5FF, alpha), false);

            List<Module> huds = ModuleManager.INSTANCE.getHudModules();
            int enabledCount = 0;
            for (Module m : huds) { if (m.getEnabled()) enabledCount++; }
            String countText = enabledCount + "/" + huds.size();
            int cw = FontRenderUtility.getStringWidth(countText);
            int badgeW = cw + 8;
            int badgeX = px + pw - badgeW - 6;
            int badgeY = py + (headerH - 2 - 13) / 2;
            KawaseBlur.drawRoundedSolid(g, badgeX, badgeY, badgeW, 13, 4,
                ColorUtility.withAlpha(0xFFFFFF, Math.round(14 * animAlpha)));
            FontRenderUtility.drawString(g, countText, badgeX + 4, titleY,
                ColorUtility.withAlpha(enabledCount == huds.size() ? 0xFFA0E0A0 : 0xFFB8C0D8, alpha), false);
        } else {
            int groupW = iconSize + 5 + titleW;
            int startX = px + (pw - groupW) / 2;
            TextureLoaderUtility.drawCrispPaletteIcon(g, startX, iconY, iconSize, iconCol);
            startX += iconSize + 5;
            FontRenderUtility.drawString(g, hudTitle, startX, titleY,
                ColorUtility.withAlpha(0xFFF2F5FF, alpha), false);
        }
        g.fill(px + 6, py + headerH - 2, px + pw - 6, py + headerH - 1,
            ColorUtility.withAlpha(0xFFFFFF, Math.round(16 * animAlpha)));

        int listTop = py + headerH;
        int clipBottom = py + ph - bottomPad;
        // GuiGraphics.enableScissor transforms only 2 corners and collapses when the pose matrix is rotated
        boolean useListScissor = !hasTransform;
        if (useListScissor) {
            Render2DUtility.pushScissor(g, px + 1, listTop, pw - 2, Math.max(1, clipBottom - listTop + 2));
        }

        hoveredModule = null;
        int btnH = (int) ModuleManager.get(ClickGui.class).buttonHeight;
        int btnRadius = Math.min(5, btnH / 2);
        int btnX = px + 4;
        int btnW = pw - 8;
        int paramW = Math.max(40, pw - 12);
        int cy = listTop + (int) Math.round(scrollOffset);
        int cullTop = listTop - 8;
        int cullBot = clipBottom + 8;

        for (HudModuleEntry entry : entries) {
            Module hud = entry.getModule();
            float expandAnim = expandAnimMap.getOrDefault(hud, 0f);
            int expandedH = getEntryExpandedHeight(entry, expandAnim);
            int totalEntryH = rowH + expandedH;

            if (cy + totalEntryH < cullTop || cy > cullBot) {
                cy += totalEntryH;
                continue;
            }
            if (!useListScissor && cy + btnH > clipBottom + 2) break;

            boolean hovered = mx >= btnX && mx <= btnX + btnW && my >= cy && my <= cy + btnH
                && cy + btnH > listTop && cy < clipBottom;
            if (hovered) hoveredModule = hud;
            boolean enabled = hud.getEnabled();
            boolean expanded = expandedModules.contains(hud);
            int drawBtnX = btnX + Math.round(shakeOf(hud));

            // Unified ClickGUI-style rounded container wrapping button header + settings, preserving Acrylic Blur
            if (expandedH > 2) {
                int cardH = btnH + expandedH;
                int cardAlpha = Math.round((acrylicOn ? 56f : 168f) * Math.min(1f, expandAnim * 1.4f) * animAlpha);
                int cardBg = ColorUtility.withAlpha(acrylicOn ? 0x0C0F1A : 0x191C2B, cardAlpha);
                KawaseBlur.drawRoundedSolid(g, btnX, cy, btnW, cardH, btnRadius, cardBg);
                var cgOut = ModuleManager.get(ClickGui.class);
                if (!acrylicOn && cgOut != null && cgOut.outlines) {
                    int outCol = cgOut.outlineColor;
                    int outA = Math.round(((outCol >>> 24) & 0xFF) * expandAnim * animAlpha);
                    if (outA > 1) {
                        KawaseBlur.drawRoundedOutline(g, btnX, cy, btnW, cardH, btnRadius, 0.85f,
                            ColorUtility.withAlpha(outCol, outA));
                    }
                }
            }

            entry.render(g, drawBtnX, cy, btnW, hovered, enabled, alpha, accentColor, mx, my, expanded, expandAnim);

            if (expandedH > 0) {
                int settingsTop = cy + btnH;
                g.fill(btnX + 5, settingsTop, btnX + btnW - 5, settingsTop + 1,
                    ColorUtility.withAlpha(0xFFFFFF, Math.round(18 * expandAnim * animAlpha)));

                int visTop = Math.max(listTop, settingsTop + 1);
                int visBot = Math.min(clipBottom, settingsTop + expandedH - 2);
                boolean useParamScissor = !hasTransform;
                if (useParamScissor) {
                    Render2DUtility.pushScissor(g, btnX + 1, settingsTop + 1, btnW - 2, Math.max(1, expandedH - 2));
                }
                int pY = settingsTop + 3;
                for (ParameterElement pe : entry.getParamEntries()) {
                    if (!pe.getParameter().isVisible() && pe.getExpandAnimProgress() < 0.001f) continue;
                    int pHeight = pe.getHeight(paramW);
                    if (pHeight <= 0) continue;
                    int pBot = pY + pHeight;
                    if (!useParamScissor && pBot > clipBottom + 2) break;
                    if (pBot > visTop && pY < visBot) {
                        pe.render(g, px + 6, pY, paramW, pHeight, mx, my);
                    }
                    pY += pHeight;
                }
                if (useParamScissor) {
                    Render2DUtility.popScissor(g);
                }
            }

            cy += totalEntryH;
        }
        if (useListScissor) {
            Render2DUtility.popScissor(g);
        }
        if (hasTransform) {
            g.pose().popMatrix();
        }
    }

    private int getContentHeight() {
        int h = 0;
        int rowH = getRowH();
        for (HudModuleEntry entry : entries) {
            float anim = expandAnimMap.getOrDefault(entry.getModule(), 0f);
            h += rowH + getEntryExpandedHeight(entry, anim);
        }
        return h;
    }

    public boolean mouseClicked(int mx, int my, int btn, int screenW, int screenH) {
        int px = Math.round(renderX), py = Math.round(renderY);
        int pw = PANEL_W;
        clamp(screenW, screenH);
        int ph = lastPanelHeight > 0 ? lastPanelHeight : HEADER_H + 40;
        if (mx >= px && mx <= px + pw && my >= py && my <= py + ph) {
            int headerH = HEADER_H;
            int rowH = getRowH();
            int btnH = (int) ModuleManager.get(ClickGui.class).buttonHeight;
            if (btn == 0 && my >= py && my <= py + headerH) {
                panelDragging = true;
                panelDragOffX = mx - px;
                panelDragOffY = my - py;
                ravex.utility.misc.CursorUtility.setHand();
                return true;
            }
            int listTop = py + headerH;
            int listBot = py + ph - 6;
            if (my < listTop || my > listBot) return true;

            int paramW = Math.max(40, pw - 12);
            int cy = listTop + (int) Math.round(scrollOffset);
            for (HudModuleEntry entry : entries) {
                Module hud = entry.getModule();
                float expandAnim = expandAnimMap.getOrDefault(hud, 0f);
                int expandedH = getEntryExpandedHeight(entry, expandAnim);
                int totalEntryH = rowH + expandedH;

                if (my >= cy && my <= cy + btnH) {
                    if (btn == 0) {
                        hud.toggle();
                        return true;
                    }
                    if (btn == 1) {
                        if (hud.getParameters().isEmpty()) {
                            ravex.utility.sound.SoundUtility.playNoSettings();
                            shakeStartNs.put(hud, System.nanoTime());
                        } else {
                            toggleExpanded(hud);
                        }
                        return true;
                    }
                    return true;
                }
                if (expandedModules.contains(hud) && expandedH > 0 && my > cy + btnH && my <= cy + btnH + expandedH) {
                    int pcy = cy + btnH + 3;
                    for (ParameterElement pe : entry.getParamEntries()) {
                        if (!pe.getParameter().isVisible() && pe.getExpandAnimProgress() < 0.001f) continue;
                        int pH = pe.getHeight(paramW);
                        if (pH <= 0) continue;
                        if (mx >= px + 6 && mx <= px + 6 + paramW && my >= pcy && my <= pcy + pH) {
                            if (pe.mouseClicked(mx, my, btn, px + 6, pcy, paramW, pH)) {
                                return true;
                            }
                        }
                        pcy += pH;
                    }
                    return true;
                }
                cy += totalEntryH;
            }
            return true;
        }
        return false;
    }

    public boolean wantsIbeamCursor(double mx, double my) {
        for (HudModuleEntry entry : entries) {
            if (!expandedModules.contains(entry.getModule())) continue;
            for (ParameterElement pe : entry.getParamEntries()) {
                if (pe.wantsIbeamCursor(mx, my)) return true;
            }
        }
        return false;
    }

    public void mouseReleased() {
        panelDragging = false;
    }

    // wobble for a right click with no settings
    private float shakeOf(Module m) {
        Long start = shakeStartNs.get(m);
        if (start == null) return 0f;
        float t = (System.nanoTime() - start) / 240_000_000f;
        if (t >= 1f) {
            shakeStartNs.remove(m);
            return 0f;
        }
        return (float) Math.sin(t * Math.PI * 6.0) * 3.5f * (1f - t);
    }
}
