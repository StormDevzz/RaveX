package ravex.gui.clickgui;
import ravex.utility.render.ColorUtility;

import net.minecraft.client.gui.GuiGraphics;
import ravex.mcwrapper.MinecraftWrapper;
import net.minecraft.resources.Identifier;
import ravex.modules.Module;
import ravex.manager.ModuleManager;
import ravex.utility.render.Render2DUtility;
import ravex.modules.client.ClickGui;
import ravex.utility.render.FontRenderUtility;
import ravex.utility.render.animate.AnimationUtility;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

import static java.lang.Math.*;

public class CategoryPanel {
    private final String category;
    private double x;
    private double y;
    private double targetX;
    private double targetY;
    private double vx = 0;
    private double vy = 0;

    private boolean dragging = false;
    private boolean customPosition = false;
    private double dragOffsetX = 0;
    private double dragOffsetY = 0;
    private float dragGlow = 0f;
    private long lastDragAnimNanos = 0L;

    private final List<ModuleButton> allButtons = new ArrayList<>();
    // visible list cached per frame, shared by all passes
    private List<ModuleButton> visibleCache = new ArrayList<>();
    private long visibleCacheFrame = -1L;
    private String visibleCacheQuery = null;
    private float headerAnim = 0f;
    private double scrollOffset = 0.0;
    private double scrollTarget = 0.0;
    private int lastEnabledCount = -1;
    private int oldEnabledCount = 0;
    private float countTransitionProgress = 1.0f;
    private boolean countDirectionUp = true;
    private float smoothBadgeWidth = -1f;
    private float searchPanelAnim = 1.0f;
    private float smoothPanelDrawH = -1f;

    public CategoryPanel(String category, int x, int y) {
        this.category = category;
        this.x = x;
        this.y = y;
        this.targetX = x;
        this.targetY = y;
        List<Module> modules = new ArrayList<>(ModuleManager.INSTANCE.getByCategory(category));
        modules.removeIf(Module::isHud);
        modules.sort((m1, m2) -> m1.getName().compareToIgnoreCase(m2.getName()));
        for (Module m : modules) {
            allButtons.add(new ModuleButton(m));
        }
    }

    public String getCategory() { return category; }
    public int getX() { return (int) x; }
    public int getY() { return (int) y; }
    public boolean isDragging() { return dragging; }
    public boolean isCustomPosition() { return customPosition; }
    public void setCustomPosition(boolean customPosition) { this.customPosition = customPosition; }

    // clean centered header spacing matching the dark slate card layout
    private int headerHeight() {
        return 26;
    }

    public void resetExpansion() {
        for (ModuleButton b : allButtons) {
            b.collapse();
        }
    }

    public void onGuiOpen() {
        dragging = false;
        dragGlow = 0f;
        scrollOffset = 0.0;
        scrollTarget = 0.0;
        visibleCacheFrame = -1L;
        lastEnabledCount = -1;
        smoothBadgeWidth = -1f;
        searchPanelAnim = 1.0f;
        smoothPanelDrawH = -1f;
        List<Module> modules = ModuleManager.INSTANCE.getByCategory(category);
        int nonHudCount = 0;
        for (Module m : modules) {
            if (!m.isHud()) nonHudCount++;
        }
        if (nonHudCount != allButtons.size()) {
            java.util.Map<Module, ModuleButton> existing = new java.util.HashMap<>();
            for (ModuleButton b : allButtons) existing.put(b.getModule(), b);
            List<Module> sorted = new ArrayList<>();
            for (Module m : modules) {
                if (!m.isHud()) sorted.add(m);
            }
            sorted.sort((m1, m2) -> m1.getName().compareToIgnoreCase(m2.getName()));
            allButtons.clear();
            for (Module m : sorted) {
                ModuleButton btn = existing.get(m);
                allButtons.add(btn != null ? btn : new ModuleButton(m));
            }
        }
        for (ModuleButton b : allButtons) {
            b.onGuiOpen();
        }
    }

    public void setX(int x) {
        this.x = x;
        this.targetX = x;
        this.vx = 0;
    }

    public void setY(int y) {
        this.y = y;
        this.targetY = y;
        this.vy = 0;
    }

    public void render(GuiGraphics graphics, int mouseX, int mouseY, String searchQuery) {
        if (dragging) {
            boolean isMouseDown = org.lwjgl.glfw.GLFW.glfwGetMouseButton(
                MinecraftWrapper.getWrapper().getWindow().handle(),
                org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT
            ) == org.lwjgl.glfw.GLFW.GLFW_PRESS;

            if (!isMouseDown) {
                dragging = false;
                ravex.utility.misc.CursorUtility.reset();
            } else {
                targetX = mouseX - dragOffsetX;
                targetY = mouseY - dragOffsetY;
                customPosition = true;
            }
        }
        double dragLerp = 0.12;

        if (Math.abs(targetX - x) > 0.05) {
            x += (targetX - x) * dragLerp;
        } else {
            x = targetX;
        }

        if (Math.abs(targetY - y) > 0.05) {
            y += (targetY - y) * dragLerp;
        } else {
            y = targetY;
        }

        int ix = (int) Math.round(x);
        int iy = (int) Math.round(y);
        int width = (int) ModuleManager.get(ClickGui.class).panelWidth;
        int activeColor = ColorUtility.getActiveColor();

        long dragNowNanos = System.nanoTime();
        float dragDt = lastDragAnimNanos == 0L ? (1f / 60f) : Math.min(0.05f, (dragNowNanos - lastDragAnimNanos) / 1_000_000_000f);
        lastDragAnimNanos = dragNowNanos;

        boolean hasSearch = searchQuery != null && !searchQuery.isEmpty();
        boolean hasMatch = !hasSearch;
        for (ModuleButton btn : allButtons) {
            if (!btn.getModule().isVisible()) continue;
            boolean matches = !hasSearch || ravex.utility.misc.SearchUtility.matches(btn.getSearchKey(), searchQuery);
            if (matches) hasMatch = true;
            btn.updateSearchReveal(matches, hasSearch);
        }

        List<ModuleButton> visible = filterButtons(searchQuery);
        if (visible.isEmpty() && allButtons.isEmpty()) return;

        float panelTarget = (!hasSearch || hasMatch) ? 1.0f : 0.0f;
        float panelSpeed = panelTarget > searchPanelAnim ? 13f : 16f;
        searchPanelAnim += (panelTarget - searchPanelAnim) * (1f - (float) Math.exp(-dragDt * panelSpeed));
        if (Math.abs(panelTarget - searchPanelAnim) < 0.004f) searchPanelAnim = panelTarget;
        if (searchPanelAnim < 0.01f && visible.isEmpty() && hasSearch) return;
        float panelAlpha = searchPanelAnim * searchPanelAnim * (3f - 2f * searchPanelAnim);

        int btnH = (int) ModuleManager.get(ClickGui.class).buttonHeight;
        int headerH = headerHeight();
        int listTop = iy + headerH;
        int totalH = getCurrentHeight(searchQuery);
        if (totalH <= 0) totalH = headerH;
        int maxPanelHeight = (int)(MinecraftWrapper.getWrapper().getWindow().getGuiScaledHeight() * 0.70f);
        int viewportH = Math.min(totalH, maxPanelHeight);
        int panelBot = iy + viewportH;

        int maxScroll = max(0, totalH - viewportH);
        // wheel sets the target, clamped so rows stay inside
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

        int panelH = panelBot - iy;
        // bottom padding keeps rows cleanly inset above the rounded bottom corners
        int wantedR = (int) ModuleManager.get(ClickGui.class).cornerRadius;
        int bottomPad = 6;
        int targetPanelDrawH = panelH + bottomPad;
        if (smoothPanelDrawH < 0f) {
            smoothPanelDrawH = targetPanelDrawH;
        } else {
            smoothPanelDrawH += (targetPanelDrawH - smoothPanelDrawH) * (1f - (float) Math.exp(-dragDt * 18f));
            if (Math.abs(targetPanelDrawH - smoothPanelDrawH) < 0.4f) smoothPanelDrawH = targetPanelDrawH;
        }
        int panelDrawH = Math.max(headerH + bottomPad, Math.round(smoothPanelDrawH));
        int drawPanelBot = Math.max(listTop, iy + panelDrawH - bottomPad);
        int r = Math.min(wantedR, panelDrawH / 2);

        boolean panelAnimating = panelAlpha < 0.995f;
        if (panelAnimating) {
            float pScale = 0.94f + 0.06f * panelAlpha;
            float pShiftY = (1f - panelAlpha) * -6f;
            float pCx = ix + width * 0.5f;
            float pCy = iy + Math.min(panelDrawH, 120) * 0.5f;
            var pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(pCx, pCy + pShiftY);
            pose.scale(pScale, pScale);
            pose.translate(-pCx, -pCy);
        }

        // Subtle outer drop shadow for clean floating depth
        Render2DUtility.drawNineSliceShadow(graphics, ix, iy, width, panelDrawH, r, 6,
            ColorUtility.withAlpha(0x000000, Math.round(75 * panelAlpha)));

        int pAlpha = (int) ModuleManager.get(ClickGui.class).panelOpacity;
        boolean blurred = ClickGui.isAcrylicBlurEnabled()
            && ravex.utility.render.KawaseBlur.drawAcrylic(graphics, ix, iy, width, panelDrawH, r, panelAlpha);
        int tintAlpha = Math.round((blurred ? Math.max(92, Math.round(pAlpha * 0.58f)) : Math.max(140, pAlpha)) * panelAlpha);
        int bodyColor = ColorUtility.withAlpha(0x141622, tintAlpha);
        ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, ix, iy, width, panelDrawH, r, bodyColor);

        if (ModuleManager.get(ClickGui.class).outlines) {
            int outCol = ModuleManager.get(ClickGui.class).outlineColor;
            int outA = Math.round(((outCol >>> 24) & 0xFF) * panelAlpha);
            if (outA > 2) {
                ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, ix, iy, width, panelDrawH, r, 1.0f,
                    ColorUtility.withAlpha(outCol, outA));
            }
        }

        float dragTarget = dragging ? 1f : 0f;
        float dragSpeed = dragging ? 14f : 10f;
        dragGlow += (dragTarget - dragGlow) * (1f - (float) Math.exp(-dragDt * dragSpeed));
        if (Math.abs(dragTarget - dragGlow) < 0.005f) dragGlow = dragTarget;
        if (dragGlow > 0.005f) {
            float eased = dragGlow * dragGlow * (3f - 2f * dragGlow) * panelAlpha;
            ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, ix - 1, iy - 1, width + 2, panelDrawH + 2, r + 1, 1.25f,
                ColorUtility.withAlpha(activeColor, Math.round(165 * eased)));
        }

        // Category header with crisp 1:1 device-pixel neutral white icon and non-overlapping counter layout
        String header = ravex.utility.misc.LanguageUtility.categoryName(category);
        int headerY = iy + (headerH - 2 - FontRenderUtility.getFontHeight()) / 2 + 1;
        int iconSize = 12;
        int iconY = iy + (headerH - 2 - iconSize) / 2;
        int iconCol = ColorUtility.withAlpha(0xFFFFFFFF, Math.round(255 * panelAlpha));

        boolean showCounter = ModuleManager.get(ClickGui.class).moduleCounter;
        int counterReserve = 0;

        if (showCounter) {
            int enabled = 0;
            for (ModuleButton b : visible) {
                if (b.getModule().getEnabled()) enabled++;
            }
            int total = visible.size();
            if (lastEnabledCount == -1) {
                lastEnabledCount = enabled;
                oldEnabledCount = enabled;
                countTransitionProgress = 1.0f;
            } else if (enabled != lastEnabledCount) {
                if (countTransitionProgress < 1.0f) {
                    oldEnabledCount = Math.round(oldEnabledCount + (lastEnabledCount - oldEnabledCount) * AnimationUtility.Easing.CUBIC_OUT.apply(countTransitionProgress));
                } else {
                    oldEnabledCount = lastEnabledCount;
                }
                countDirectionUp = enabled > oldEnabledCount;
                lastEnabledCount = enabled;
                countTransitionProgress = 0.0f;
            }

            if (countTransitionProgress < 1.0f) {
                countTransitionProgress = Math.min(1.0f, countTransitionProgress + 0.12f);
            }

            float eased = AnimationUtility.Easing.CUBIC_OUT.apply(countTransitionProgress);
            String totalPart = "/" + total;
            String curEnabledStr = String.valueOf(enabled);
            String oldEnabledStr = String.valueOf(oldEnabledCount);
            int curNumW = FontRenderUtility.getStringWidth(curEnabledStr);
            int oldNumW = FontRenderUtility.getStringWidth(oldEnabledStr);
            float targetNumW = curNumW + (oldNumW - curNumW) * (1.0f - eased);
            int totalPartW = FontRenderUtility.getStringWidth(totalPart);
            float targetCw = targetNumW + totalPartW;
            if (smoothBadgeWidth < 0f) {
                smoothBadgeWidth = targetCw;
            } else {
                smoothBadgeWidth += (targetCw - smoothBadgeWidth) * 0.25f;
            }

            int pad = 4;
            int badgeW = Math.round(smoothBadgeWidth) + pad * 2;
            int badgeX = ix + width - badgeW - 6;
            int badgeY = iy + (headerH - 2 - 13) / 2;
            int badgeH = 13;
            counterReserve = badgeW + 10;

            ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, badgeX, badgeY, badgeW, badgeH, 4,
                ColorUtility.withAlpha(0xFFFFFF, Math.round(14 * panelAlpha)));

            Render2DUtility.pushScissor(graphics, badgeX, badgeY, badgeW, badgeH);
            int baseY = badgeY + (badgeH - FontRenderUtility.getFontHeight()) / 2 + 1;
            int color = ColorUtility.withAlpha(enabled == total ? 0xFFA0E0A0 : 0xFFB8C0D8, Math.round(255 * panelAlpha));

            int numX = badgeX + pad;
            int totalX = numX + Math.round(targetNumW);
            FontRenderUtility.drawString(graphics, totalPart, totalX, baseY, color, false);

            if (countTransitionProgress < 1.0f && !curEnabledStr.equals(oldEnabledStr)) {
                float slideDist = badgeH * 0.85f;
                float oldY = countDirectionUp ? (baseY - eased * slideDist) : (baseY + eased * slideDist);
                float newY = countDirectionUp ? (baseY + (1.0f - eased) * slideDist) : (baseY - (1.0f - eased) * slideDist);
                int oldAlpha = (int) ((1.0f - eased) * 255 * panelAlpha);
                int newAlpha = (int) (eased * 255 * panelAlpha);
                FontRenderUtility.drawString(graphics, oldEnabledStr, numX, (int) oldY, ColorUtility.withAlpha(color, oldAlpha), false);
                FontRenderUtility.drawString(graphics, curEnabledStr, numX, (int) newY, ColorUtility.withAlpha(color, newAlpha), false);
            } else {
                FontRenderUtility.drawString(graphics, curEnabledStr, numX, baseY, color, false);
            }
            Render2DUtility.popScissor(graphics);
        }

        int titleCol = ColorUtility.withAlpha(0xFFF2F5FF, Math.round(255 * panelAlpha));
        int headerW = FontRenderUtility.getStringWidth(header);
        if (showCounter) {
            int iconX = ix + 7;
            int textX = iconX + iconSize + 5;
            int maxTitleW = Math.max(20, width - (textX - ix) - counterReserve);
            if (panelAlpha > 0.05f) {
                ravex.utility.render.TextureLoaderUtility.drawCrispCategoryIcon(
                    graphics, category, iconX, iconY, iconSize, iconCol);
            }
            if (headerW > maxTitleW) {
                FontRenderUtility.FontType ft = FontRenderUtility.getCurrentFontType();
                FontRenderUtility.FitText fit = FontRenderUtility.fitText(ft, header, maxTitleW);
                FontRenderUtility.drawScaled(graphics, ft, fit.text, textX, headerY, fit.scale, titleCol, false);
            } else {
                FontRenderUtility.drawString(graphics, header, textX, headerY, titleCol, false);
            }
        } else {
            int groupW = iconSize + 5 + headerW;
            int startX = ix + Math.max(6, (width - groupW) / 2);
            if (panelAlpha > 0.05f) {
                ravex.utility.render.TextureLoaderUtility.drawCrispCategoryIcon(
                    graphics, category, startX, iconY, iconSize, iconCol);
            }
            startX += iconSize + 5;
            FontRenderUtility.drawString(graphics, header, startX, headerY, titleCol, false);
        }

        // Subtle divider below header
        graphics.fill(ix + 6, iy + headerH - 2, ix + width - 6, iy + headerH - 1,
            ColorUtility.withAlpha(0xFFFFFF, Math.round(16 * panelAlpha)));

        // clip list cleanly inside the panel body so rows never overflow the rounded bottom
        int clipH = Math.max(1, drawPanelBot - listTop + 2);
        Render2DUtility.pushScissor(graphics, ix + 1, listTop, width - 2, clipH);
        int[] renderYOut = { listTop + (int) Math.round(scrollOffset) };
        int cullTop = listTop - 8;
        int cullBot = drawPanelBot + 8;
        for (ModuleButton btn : visible) {
            int rowY = renderYOut[0];
            int rowH = btn.getLayoutHeight(width);
            if (rowY + rowH < cullTop || rowY > cullBot) {
                // outside the viewport, still consumes layout space
                renderYOut[0] = rowY + rowH;
                continue;
            }
            btn.render(graphics, ix, iy, width, mouseX, mouseY, renderYOut, searchQuery, listTop, drawPanelBot);
        }
        Render2DUtility.popScissor(graphics);

        if (panelAnimating) {
            graphics.pose().popMatrix();
        }
    }

    public void render(GuiGraphics graphics, int mouseX, int mouseY) {
        render(graphics, mouseX, mouseY, "");
    }

    public int getMatchCount(String query) {
        int count = 0;
        for (ModuleButton b : allButtons) {
            if (ravex.utility.misc.SearchUtility.matches(b.getSearchKey(), query)) count++;
        }
        return count;
    }

    private List<ModuleButton> filterButtons(String query) {
        long frame = ClickGUI.frameId;
        if (visibleCacheFrame == frame && java.util.Objects.equals(visibleCacheQuery, query)) {
            return visibleCache;
        }
        List<ModuleButton> list = new ArrayList<>(allButtons.size());
        for (ModuleButton b : allButtons) {
            if (b.getModule().isVisible() && b.getSearchReveal() > 0.001f) list.add(b);
        }
        visibleCache = list;
        visibleCacheFrame = frame;
        visibleCacheQuery = query;
        return list;
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, net.minecraft.client.Minecraft mc) {
        if (searchPanelAnim < 0.35f) return false;
        int ix = (int) x;
        int iy = (int) y;
        int width = (int) ModuleManager.get(ClickGui.class).panelWidth;

        if (button == 0 && mouseX >= ix && mouseX <= ix + width && mouseY >= iy && mouseY <= iy + headerHeight()) {
            dragging = true;
            customPosition = true;
            dragOffsetX = mouseX - x;
            dragOffsetY = mouseY - y;
            ravex.utility.misc.CursorUtility.setHand();
            return true;
        }

        String query = ClickGUI.searchQuery;
        int listTop = iy + headerHeight();
        int totalH = getCurrentHeight(query);
        int maxPanelHeight = (int)(mc.getWindow().getGuiScaledHeight() * 0.70f);
        int panelBot = iy + Math.min(totalH, maxPanelHeight);

        if (mouseY < listTop || mouseY > panelBot) return false;

        List<ModuleButton> visible = filterButtons(query);
        int[] currentYOut = { listTop + (int) Math.round(scrollOffset) };
        for (ModuleButton btn : visible) {
            int rowH = btn.getLayoutHeight(width);
            if (currentYOut[0] + rowH < listTop || currentYOut[0] > panelBot) {
                currentYOut[0] += rowH;
                continue;
            }
            if (btn.mouseClicked(mouseX, mouseY, button, ix, width, currentYOut, mc))
                return true;
        }
        return false;
    }

    public boolean isHeaderHovered(double mouseX, double mouseY) {
        if (searchPanelAnim < 0.35f) return false;
        int ix = (int) x;
        int iy = (int) y;
        int width = (int) ModuleManager.get(ClickGui.class).panelWidth;
        return mouseX >= ix && mouseX <= ix + width && mouseY >= iy && mouseY <= iy + headerHeight();
    }

    public boolean wantsIbeamCursor(double mouseX, double mouseY) {
        if (searchPanelAnim < 0.35f) return false;
        int ix = (int) x;
        int iy = (int) y;
        int width = (int) ModuleManager.get(ClickGui.class).panelWidth;
        int listTop = iy + headerHeight();
        int totalH = getCurrentHeight(ClickGUI.searchQuery);
        int maxPanelHeight = (int)(MinecraftWrapper.getWrapper().getWindow().getGuiScaledHeight() * 0.70f);
        int panelBot = iy + Math.min(totalH, maxPanelHeight);
        if (mouseX < ix || mouseX > ix + width || mouseY < listTop || mouseY > panelBot) return false;
        for (ModuleButton btn : filterButtons(ClickGUI.searchQuery)) {
            if (!btn.isExpanded()) continue;
            for (ParameterElement pe : btn.getParameterElements()) {
                if (pe.wantsIbeamCursor(mouseX, mouseY)) return true;
            }
        }
        return false;
    }

    public boolean isModuleHovered(double mouseX, double mouseY) {
        if (searchPanelAnim < 0.35f) return false;
        int ix = (int) x;
        int iy = (int) y;
        int width = (int) ModuleManager.get(ClickGui.class).panelWidth;
        int btnH = (int) ModuleManager.get(ClickGui.class).buttonHeight;
        int listTop = iy + headerHeight();
        int totalH = getCurrentHeight(ClickGUI.searchQuery);
        int maxPanelHeight = (int)(MinecraftWrapper.getWrapper().getWindow().getGuiScaledHeight() * 0.70f);
        int panelBot = iy + Math.min(totalH, maxPanelHeight);
        // clipped rows must not react
        if (mouseY < listTop || mouseY > panelBot) return false;
        int rowY = listTop + (int) Math.round(scrollOffset);
        for (ModuleButton btn : filterButtons(ClickGUI.searchQuery)) {
            if (mouseX >= ix && mouseX <= ix + width && mouseY >= rowY && mouseY <= rowY + btnH) return true;
            rowY += btn.getLayoutHeight(width);
        }
        return false;
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount, String searchQuery) {
        if (searchPanelAnim < 0.35f) return false;
        int ix = (int) x;
        int iy = (int) y;
        int width = (int) ModuleManager.get(ClickGui.class).panelWidth;
        int listTop = iy + headerHeight();
        int totalH = getCurrentHeight(searchQuery);
        int maxPanelHeight = (int)(MinecraftWrapper.getWrapper().getWindow().getGuiScaledHeight() * 0.70f);
        int panelBot = iy + Math.min(totalH, maxPanelHeight);

        if (mouseX >= ix && mouseX <= ix + width && mouseY >= iy && mouseY <= panelBot) {
            List<ModuleButton> visible = filterButtons(searchQuery);
            int btnH = (int) ModuleManager.get(ClickGui.class).buttonHeight;
            int renderY = listTop + (int) Math.round(scrollOffset);
            for (ModuleButton btn : visible) {
                if (btn.isExpanded()) {
                    int expH = btn.getExpandedHeight(width);
                    if (mouseY >= renderY + btnH && mouseY < renderY + btnH + expH) {
                        if (btn.onInlineScroll(mouseX, mouseY, verticalAmount, ix, renderY + btnH, width)) {
                            return true;
                        }
                    }
                    renderY += btn.getLayoutHeight(width);
                } else {
                    renderY += btn.getLayoutHeight(width);
                }
            }

            scrollTarget += verticalAmount * 36;
            return true;
        }
        return false;
    }

    public int getCurrentHeight(String searchQuery) {
        int width = (int) ModuleManager.get(ClickGui.class).panelWidth;
        List<ModuleButton> visible = filterButtons(searchQuery);
        if (visible.isEmpty() && !searchQuery.isEmpty()) return 0;
        if (visible.isEmpty() && allButtons.isEmpty()) return 0;

        int h = headerHeight();
        for (ModuleButton btn : visible) {
            h += btn.getLayoutHeight(width);
        }
        return h;
    }

    public int getBaseHeight(String searchQuery) {
        return getCurrentHeight(searchQuery);
    }
}
