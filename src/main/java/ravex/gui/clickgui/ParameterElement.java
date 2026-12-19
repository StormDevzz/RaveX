package ravex.gui.clickgui;
import ravex.utility.render.ColorUtility;

import net.minecraft.client.gui.GuiGraphics;
import ravex.mcwrapper.MinecraftWrapper;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import ravex.parameter.Parameter;
import ravex.utility.render.FontRenderUtility;
import ravex.utility.render.Render2DUtility;
import ravex.utility.render.animate.AnimationUtility;
import ravex.parameter.BooleanParameter;
import ravex.parameter.ColorParameter;
import ravex.parameter.GroupParameter;
import ravex.parameter.KeybindParameter;
import ravex.parameter.ModeParameter;
import ravex.parameter.NumberParameter;
import ravex.parameter.MultiSelectParameter;
import ravex.manager.ModuleManager;
import ravex.event.EventBusHolder;
import ravex.event.client.SoundEvent;

public class ParameterElement {
    private final Parameter<?> parameter;
    private final String moduleName;
    private boolean isDragging = false;
    private float toggleAnimProgress = 0f;
    private long toggleLastUpdate = 0;

    private float expandAnimProgress = 0f;
    private float dropdownAnimProgress = 0f;
    private float sliderKnobAnim = 0f;
    private float bindListenAnim = 0f;
    private boolean isEditingNumber = false;
    private final ravex.utility.render.TextInputState numberInput = new ravex.utility.render.TextInputState(
        14, cp -> (cp >= '0' && cp <= '9') || cp == '.' || cp == ',' || cp == '-'
    );
    private final ravex.utility.render.TextInputState stringInput = new ravex.utility.render.TextInputState(
        128, cp -> cp >= 32 && cp != 127
    );
    private long lastAnimTime = 0;
    private double lastSliderValue = Double.NaN;
    private int lastRowX = 0, lastRowY = 0, lastRowW = 0, lastRowH = 0;
    private int lastValX = 0, lastValY = 0, lastValW = 0, lastValH = 0;
    private int lastWidth = 114;
    private boolean draggingSv = false;
    private boolean draggingHue = false;
    private boolean draggingAlpha = false;
    private float inlineHue = 0.58f;
    private float inlineSat = 0.74f;
    private float inlineVal = 0.97f;
    private float inlineAlpha = 1.0f;
    private int lastSyncedColor = 0;

    // Smooth mode-switch sliding pill & per-chip animation state
    private float modePillX = -1f;
    private float modePillY = -1f;
    private float modePillW = -1f;
    private long lastChipAnimNanos = 0L;
    private final java.util.Map<String, Float> chipAnim = new java.util.HashMap<>();

    private static final float CHIP_SCALE = 0.85f;
    private static final int CHIP_H = 12;
    private static final int CHIP_GAP_X = 3;
    private static final int CHIP_GAP_Y = 2;
    private static final int INLINE_COLOR_H = 103;

    // Shared color clipboard across all modules in ClickGUI
    private static Integer copiedColorArgb = null;
    private static boolean copiedColorTheme = false;
    private static boolean copiedColorRainbow = false;
    private long copyFlashUntilMs = 0L;
    private long pasteFlashUntilMs = 0L;

    public ParameterElement(Parameter<?> parameter, String moduleName) {
        this.parameter = parameter;
        this.moduleName = moduleName;
        this.expandAnimProgress = parameter.isVisible() ? 1.0f : 0.0f;
        this.dropdownAnimProgress = parameter.isExpanded() ? 1.0f : 0.0f;
    }

    public float getExpandAnimProgress() {
        return expandAnimProgress;
    }

    public Parameter<?> getParameter() {
        return parameter;
    }

    public void updateAnimations() {
        long now = System.currentTimeMillis();
        if (now == lastAnimTime) return;
        long delta = now - lastAnimTime;
        if (lastAnimTime == 0) {
            lastAnimTime = now;
            return;
        }
        lastAnimTime = now;
        if (delta > 100) delta = 16;

        boolean smoothOption = ModuleManager.get(ravex.modules.client.ClickGui.class).smoothOption;
        float optionSmoothness = (float) ModuleManager.get(ravex.modules.client.ClickGui.class).optionSmoothness;

        float targetExpand = parameter.isVisible() ? 1.0f : 0.0f;
        if (smoothOption) {
            float speed = (optionSmoothness / 100f) * (delta / 16f);
            if (expandAnimProgress < targetExpand) {
                expandAnimProgress = Math.min(targetExpand, expandAnimProgress + speed);
            } else if (expandAnimProgress > targetExpand) {
                expandAnimProgress = Math.max(targetExpand, expandAnimProgress - speed);
            }
        } else {
            expandAnimProgress = targetExpand;
        }

        float targetDropdown = parameter.isExpanded() ? 1.0f : 0.0f;
        if (smoothOption) {
            float speed = (optionSmoothness / 100f) * (delta / 16f);
            if (dropdownAnimProgress < targetDropdown) {
                dropdownAnimProgress = Math.min(targetDropdown, dropdownAnimProgress + speed);
            } else if (dropdownAnimProgress > targetDropdown) {
                dropdownAnimProgress = Math.max(targetDropdown, dropdownAnimProgress - speed);
            }
        } else {
            dropdownAnimProgress = targetDropdown;
        }

        if (parameter instanceof BooleanParameter bp) {
            float targetToggle = bp.getValue() ? 1.0f : 0.0f;
            if (smoothOption) {
                float speed = (optionSmoothness / 100f) * (delta / 16f);
                if (toggleAnimProgress < targetToggle) {
                    toggleAnimProgress = Math.min(targetToggle, toggleAnimProgress + speed);
                } else if (toggleAnimProgress > targetToggle) {
                    toggleAnimProgress = Math.max(targetToggle, toggleAnimProgress - speed);
                }
            } else {
                toggleAnimProgress = targetToggle;
            }
        }

        boolean bindListening = ClickGUI.activeKeybindElement == this && parameter instanceof KeybindParameter;
        float targetBind = bindListening ? 1.0f : 0.0f;
        if (smoothOption) {
            float speed = (optionSmoothness / 100f) * (delta / 16f);
            if (bindListenAnim < targetBind) {
                bindListenAnim = Math.min(targetBind, bindListenAnim + speed);
            } else if (bindListenAnim > targetBind) {
                bindListenAnim = Math.max(targetBind, bindListenAnim - speed);
            }
        } else {
            bindListenAnim = targetBind;
        }

        if (parameter instanceof GroupParameter gp) {
            gp.updateChevron(smoothOption ? (optionSmoothness / 100f) * (delta / 16f) * 4f : 1f);
        }
    }

    public int getHeight() {
        return getHeight(lastWidth);
    }

    public int getHeight(int availW) {
        updateAnimations();
        if (availW > 20) lastWidth = availW;
        if (!parameter.isVisible() && expandAnimProgress < 0.001f) return 0;
        int w = Math.max(40, lastWidth);
        int baseH = 20;
        int extraH = 0;
        if (parameter instanceof BooleanParameter) {
            baseH = 19;
        } else if (parameter instanceof NumberParameter) {
            baseH = 26;
        } else if (parameter instanceof ModeParameter mp) {
            int chipRows = countChipRows(mp.getModes(), w);
            baseH = 14 + chipRows * (CHIP_H + CHIP_GAP_Y) + 3;
        } else if (parameter instanceof MultiSelectParameter msp) {
            int chipRows = countChipRows(msp.getOptions(), w);
            baseH = 14 + chipRows * (CHIP_H + CHIP_GAP_Y) + 3;
        } else if (parameter instanceof ColorParameter) {
            baseH = 20;
            extraH = INLINE_COLOR_H;
        }
        float easedDropdown = AnimationUtility.Easing.CUBIC_OUT.apply(dropdownAnimProgress);
        float easedExpand = AnimationUtility.Easing.CUBIC_OUT.apply(expandAnimProgress);
        int totalH = baseH + Math.round(extraH * easedDropdown);
        return Math.round(totalH * easedExpand);
    }

    private static int chipWidth(String label) {
        String text = ravex.utility.misc.LanguageUtility.paramName(label);
        int textW = Math.round(FontRenderUtility.getStringWidth(text) * CHIP_SCALE);
        return Math.max(16, textW + 8);
    }

    private static int countChipRows(java.util.List<String> items, int width) {
        if (items == null || items.isEmpty()) return 1;
        int maxW = Math.max(24, width - 12);
        int curX = 0;
        int rows = 1;
        for (String item : items) {
            int cw = Math.min(maxW, chipWidth(item));
            if (curX > 0 && curX + cw > maxW) {
                rows++;
                curX = cw + CHIP_GAP_X;
            } else {
                curX += cw + CHIP_GAP_X;
            }
        }
        return rows;
    }

    private static java.util.List<int[]> layoutChips(java.util.List<String> items, int x, int startY, int width) {
        java.util.List<int[]> rects = new java.util.ArrayList<>(items.size());
        int startX = x + 6;
        int maxRight = x + width - 6;
        int maxW = Math.max(24, maxRight - startX);
        int cx = startX;
        int cy = startY;
        for (String item : items) {
            int cw = Math.min(maxW, chipWidth(item));
            if (cx > startX && cx + cw > maxRight) {
                cx = startX;
                cy += CHIP_H + CHIP_GAP_Y;
            }
            rects.add(new int[]{cx, cy, cw, CHIP_H});
            cx += cw + CHIP_GAP_X;
        }
        return rects;
    }

    private void syncInlineHsb(ColorParameter cp) {
        int argb = cp.getStoredValue();
        if (argb != lastSyncedColor && !draggingSv && !draggingHue && !draggingAlpha) {
            float[] hsb = java.awt.Color.RGBtoHSB((argb >> 16) & 0xFF, (argb >> 8) & 0xFF, argb & 0xFF, null);
            inlineHue = hsb[0];
            inlineSat = hsb[1];
            inlineVal = hsb[2];
            int a = (argb >>> 24) & 0xFF;
            inlineAlpha = (a == 0 ? 255 : a) / 255f;
            lastSyncedColor = argb;
        }
    }

    private void applyInlineHsb(ColorParameter cp) {
        if (cp.isThemeSync()) cp.setThemeSync(false);
        if (cp.isRainbow()) cp.setRainbow(false);
        int rgb = java.awt.Color.HSBtoRGB(inlineHue, inlineSat, inlineVal) & 0x00FFFFFF;
        int alpha = Math.max(0, Math.min(255, Math.round(inlineAlpha * 255f))) << 24;
        int newArgb = alpha | rgb;
        lastSyncedColor = newArgb;
        cp.setValue(newArgb);
    }

    private float nextChipDt() {
        long now = System.nanoTime();
        float dt = lastChipAnimNanos == 0L ? (1f / 60f) : Math.min(0.05f, (now - lastChipAnimNanos) / 1_000_000_000f);
        lastChipAnimNanos = now;
        return dt;
    }

    private static void drawSelectedChipHighlight(GuiGraphics graphics, int x, int y, int w, int h, int activeColor, float alpha) {
        if (alpha <= 0.01f || w <= 2 || h <= 2) return;
        int baseCol = ColorUtility.setAlpha(activeColor, 255);
        ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, x, y, w, h, 3,
            ColorUtility.withAlpha(baseCol, Math.round(220 * alpha)));
    }

    private static int guiOutlineColor(float alphaMul) {
        var cg = ModuleManager.get(ravex.modules.client.ClickGui.class);
        if (cg == null || !cg.outlines) return 0;
        int col = cg.outlineColor;
        int a = Math.round(((col >>> 24) & 0xFF) * alphaMul);
        return a <= 1 ? 0 : ColorUtility.withAlpha(col, a);
    }

    private static void drawSmoothCheck(GuiGraphics graphics, int cbX, int cbY, int cbSize, float progress, float rowAlpha) {
        if (progress <= 0.08f || rowAlpha <= 0.02f) return;
        float eased = AnimationUtility.Easing.CUBIC_OUT.apply(progress);
        float scale = 0.55f + 0.45f * eased;
        int ckCol = ColorUtility.withAlpha(0xFFFFFFFF, Math.round(255 * eased * rowAlpha));
        float iconSize = Math.max(6f, cbSize - 2.5f) * scale;
        float cx = cbX + cbSize * 0.5f;
        float cy = cbY + cbSize * 0.5f;
        Render2DUtility.drawPixelPerfectCheckmark(graphics, cx, cy, iconSize, ckCol);
    }

    private static int drawNameFit(GuiGraphics graphics, String name, int x, int y, int maxW, int color) {
        if (maxW <= 4) return 0;
        name = ravex.utility.misc.LanguageUtility.paramName(name);
        if (FontRenderUtility.getStringWidth(name) > maxW) {
            FontRenderUtility.FontType ft = FontRenderUtility.getCurrentFontType();
            FontRenderUtility.FitText fit = FontRenderUtility.fitText(ft, name, maxW);
            FontRenderUtility.drawScaled(graphics, ft, fit.text, x, y, fit.scale, color, true);
            return fit.width;
        }
        FontRenderUtility.drawString(graphics, name, x, y, color, true);
        return FontRenderUtility.getStringWidth(name);
    }

    private static int drawValueFit(GuiGraphics graphics, String value, int rightEdge, int y, int minX, int color) {
        FontRenderUtility.FontType ft = FontRenderUtility.getCurrentFontType();
        int w = FontRenderUtility.getStringWidth(value);
        int vx = rightEdge - w;
        if (vx < minX) {
            FontRenderUtility.FitText fit = FontRenderUtility.fitText(ft, value, rightEdge - minX);
            vx = rightEdge - fit.width;
            FontRenderUtility.drawScaled(graphics, ft, fit.text, vx, y, fit.scale, color, true);
        } else {
            FontRenderUtility.drawString(graphics, value, vx, y, color, true);
        }
        return vx;
    }

    public void render(GuiGraphics graphics, int x, int y, int width, int height, int mouseX, int mouseY) {
        updateAnimations();
        if (width > 20) lastWidth = width;
        if (height <= 0) return;
        lastRowX = x;
        lastRowY = y;
        lastRowW = width;
        lastRowH = height;

        // scissor only while animating, settled rows cannot overflow
        boolean settled = expandAnimProgress >= 0.999f
            && (dropdownAnimProgress <= 0.001f || dropdownAnimProgress >= 0.999f);
        boolean clipped = !settled;
        if (clipped) {
            Render2DUtility.pushScissor(graphics, x, y, width, height);
        }

        // Smooth dependent-setting reveal/hide slide & fade transition
        float revealEase = AnimationUtility.Easing.CUBIC_OUT.apply(expandAnimProgress);
        boolean revealSlide = revealEase < 0.996f;
        if (revealSlide) {
            float slideX = (1f - revealEase) * -10f;
            float slideY = (1f - revealEase) * -3f;
            graphics.pose().pushMatrix();
            graphics.pose().translate(slideX, slideY);
        }

        int activeColor = ColorUtility.getActiveColor();
        boolean hovered = revealEase > 0.6f && mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
        if (hovered) {
            String paramDesc = ravex.utility.misc.LanguageUtility.getParamDescription(moduleName, parameter.getName());
            if (paramDesc != null) ClickGUI.hoveredDescription = paramDesc;
        }

        if (parameter instanceof GroupParameter gp) {
            // Subtle top divider for group sections
            graphics.fill(x + 6, y + 1, x + width - 6, y + 2, ColorUtility.withAlpha(0xFFFFFF, Math.round(20 * revealEase)));
            boolean groupSwitch = "Animations".equals(moduleName);
            int baseCol = ColorUtility.interpolate(0xFF9EA6BE, 0xFFF2F5FF, toggleAnimProgress);
            int textCol = ColorUtility.applyAlpha(hovered ? 0xFFFFFFFF : baseCol, revealEase);
            drawNameFit(graphics, gp.getName(), x + 6, y + 6, width - 12 - (groupSwitch ? 26 : 18), textCol);

            if (groupSwitch) {
                int cbSize = 10;
                int cbX = x + width - 6 - 12 - cbSize;
                int cbY = y + (height - cbSize) / 2;
                int cbFill = ColorUtility.applyAlpha(ColorUtility.interpolate(0x18FFFFFF, ColorUtility.setAlpha(activeColor, 235), toggleAnimProgress), revealEase);
                ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, cbX, cbY, cbSize, cbSize, 3, cbFill);
                int gOut = guiOutlineColor(revealEase);
                if (gOut != 0) {
                    int gBorder = ColorUtility.interpolate(gOut, ColorUtility.applyAlpha(ColorUtility.setAlpha(activeColor, 255), revealEase), toggleAnimProgress);
                    ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, cbX, cbY, cbSize, cbSize, 3, 0.9f, gBorder);
                }
                drawSmoothCheck(graphics, cbX, cbY, cbSize, toggleAnimProgress, revealEase);
            }

            float chevCx = x + width - 10f;
            float chevCy = y + height / 2f;
            float angle = gp.getChevronAngle();
            int chevCol = ColorUtility.applyAlpha(hovered ? 0xFFFFFFFF : ColorUtility.interpolate(0xFF7B829B, activeColor, toggleAnimProgress), revealEase);
            Render2DUtility.drawChevron(graphics, chevCx, chevCy, 10f, angle, chevCol);

        } else if (parameter instanceof BooleanParameter bp) {
            int textCol = ColorUtility.interpolate(0xFFB8C0D6, 0xFFF2F5FF, toggleAnimProgress);
            if (hovered) textCol = 0xFFFFFFFF;
            drawNameFit(graphics, bp.getName(), x + 6, y + 5, width - 26, ColorUtility.applyAlpha(textCol, revealEase));

            int cbSize = 11;
            int cbX = x + width - cbSize - 6;
            int cbY = y + (height - cbSize) / 2;
            int cbFill = ColorUtility.applyAlpha(ColorUtility.interpolate(0x16FFFFFF, ColorUtility.setAlpha(activeColor, 235), toggleAnimProgress), revealEase);
            ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, cbX, cbY, cbSize, cbSize, 3, cbFill);
            int baseOut = guiOutlineColor(revealEase);
            if (baseOut != 0) {
                int cbBorder = ColorUtility.interpolate(baseOut, ColorUtility.applyAlpha(ColorUtility.setAlpha(activeColor, 255), revealEase), toggleAnimProgress);
                ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, cbX, cbY, cbSize, cbSize, 3, 0.9f, cbBorder);
            }
            drawSmoothCheck(graphics, cbX, cbY, cbSize, toggleAnimProgress, revealEase);

        } else if (parameter instanceof ModeParameter mp) {
            float dt = nextChipDt();
            drawNameFit(graphics, mp.getName(), x + 6, y + 3, width - 12, ColorUtility.applyAlpha(0xFFE2E6F4, revealEase));
            var modes = mp.getModes();
            var rects = layoutChips(modes, x, y + 14, width);
            FontRenderUtility.FontType ft = FontRenderUtility.getCurrentFontType();

            // Draw subtle recessed pills behind all unselected mode options first
            for (int i = 0; i < modes.size(); i++) {
                int[] rc = rects.get(i);
                boolean isCurrent = modes.get(i).equals(mp.getValue());
                boolean mHov = revealEase > 0.6f && mouseX >= rc[0] && mouseX <= rc[0] + rc[2] && mouseY >= rc[1] && mouseY <= rc[1] + rc[3];
                if (!isCurrent) {
                    ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, rc[0], rc[1], rc[2], rc[3], 3,
                        ColorUtility.withAlpha(0xFFFFFF, Math.round((mHov ? 32 : 14) * revealEase)));
                }
            }

            int selIdx = Math.max(0, modes.indexOf(mp.getValue()));
            if (selIdx < rects.size()) {
                int[] targetRc = rects.get(selIdx);
                float relX = targetRc[0] - x;
                float relY = targetRc[1] - y;
                float relW = targetRc[2];
                if (modePillW < 0f) {
                    modePillX = relX;
                    modePillY = relY;
                    modePillW = relW;
                } else {
                    float step = 1f - (float) Math.exp(-dt * 18f);
                    modePillX += (relX - modePillX) * step;
                    modePillY += (relY - modePillY) * step;
                    modePillW += (relW - modePillW) * step;
                    if (Math.abs(relX - modePillX) < 0.2f) modePillX = relX;
                    if (Math.abs(relY - modePillY) < 0.2f) modePillY = relY;
                    if (Math.abs(relW - modePillW) < 0.2f) modePillW = relW;
                }
                int px = x + Math.round(modePillX);
                int py = y + Math.round(modePillY);
                int pw = Math.max(8, Math.round(modePillW));
                drawSelectedChipHighlight(graphics, px, py, pw, CHIP_H, activeColor, revealEase);
            }

            for (int i = 0; i < modes.size(); i++) {
                String m = modes.get(i);
                int[] rc = rects.get(i);
                boolean isCurrent = m.equals(mp.getValue());
                boolean mHov = revealEase > 0.6f && mouseX >= rc[0] && mouseX <= rc[0] + rc[2] && mouseY >= rc[1] && mouseY <= rc[1] + rc[3];
                float cur = chipAnim.getOrDefault(m, isCurrent ? 1f : 0f);
                float tgt = isCurrent ? 1f : 0f;
                cur += (tgt - cur) * (1f - (float) Math.exp(-dt * 16f));
                if (Math.abs(tgt - cur) < 0.005f) cur = tgt;
                chipAnim.put(m, cur);

                if (mHov) {
                    String modeDesc = ravex.utility.misc.LanguageUtility.getModeDescription(mp.getName(), m);
                    if (modeDesc != null) ClickGUI.hoveredDescription = modeDesc;
                }
                int baseCol = ColorUtility.interpolate(mHov ? 0xFFE6ECFA : 0xFF96A0BA, 0xFFFFFFFF, cur);
                int mCol = ColorUtility.applyAlpha(baseCol, revealEase);
                String lbl = ravex.utility.misc.LanguageUtility.paramName(m);
                int maxTw = rc[2] - 4;
                int rawW = Math.round(FontRenderUtility.getStringWidth(lbl) * CHIP_SCALE);
                int textY = rc[1] + Math.max(1, (rc[3] - Math.round(FontRenderUtility.getFontHeight() * CHIP_SCALE)) / 2);
                if (rawW > maxTw) {
                    FontRenderUtility.FitText fit = FontRenderUtility.fitText(ft, lbl, maxTw);
                    FontRenderUtility.drawScaled(graphics, ft, fit.text, rc[0] + (rc[2] - fit.width) / 2, textY, fit.scale, mCol, false);
                } else {
                    FontRenderUtility.drawScaled(graphics, ft, lbl, rc[0] + (rc[2] - rawW) / 2, textY, CHIP_SCALE, mCol, false);
                }
            }

        } else if (parameter instanceof MultiSelectParameter msp) {
            float dt = nextChipDt();
            var opts = msp.getOptions();
            int selCount = 0;
            for (String o : opts) if (msp.isSelected(o)) selCount++;
            String countStr = selCount + " / " + opts.size();
            int countW = FontRenderUtility.getStringWidth(countStr);
            drawNameFit(graphics, msp.getName(), x + 6, y + 3, width - 16 - countW, ColorUtility.applyAlpha(0xFFE2E6F4, revealEase));
            FontRenderUtility.drawString(graphics, countStr, x + width - 6 - countW, y + 3, ColorUtility.applyAlpha(0xFF7D859F, revealEase), false);

            var rects = layoutChips(opts, x, y + 14, width);
            FontRenderUtility.FontType ft = FontRenderUtility.getCurrentFontType();
            for (int i = 0; i < opts.size(); i++) {
                String opt = opts.get(i);
                int[] rc = rects.get(i);
                boolean isSel = msp.isSelected(opt);
                boolean mHov = revealEase > 0.6f && mouseX >= rc[0] && mouseX <= rc[0] + rc[2] && mouseY >= rc[1] && mouseY <= rc[1] + rc[3];
                float cur = chipAnim.getOrDefault(opt, isSel ? 1f : 0f);
                float tgt = isSel ? 1f : 0f;
                cur += (tgt - cur) * (1f - (float) Math.exp(-dt * 16f));
                if (Math.abs(tgt - cur) < 0.005f) cur = tgt;
                chipAnim.put(opt, cur);

                if (cur < 0.98f) {
                    ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, rc[0], rc[1], rc[2], rc[3], 3,
                        ColorUtility.withAlpha(0xFFFFFF, Math.round((mHov ? 32 : 14) * (1f - cur) * revealEase)));
                }
                if (cur > 0.01f) {
                    drawSelectedChipHighlight(graphics, rc[0], rc[1], rc[2], rc[3], activeColor, cur * revealEase);
                }
                int baseCol = ColorUtility.interpolate(mHov ? 0xFFE6ECFA : 0xFF96A0BA, 0xFFFFFFFF, cur);
                int mCol = ColorUtility.applyAlpha(baseCol, revealEase);
                String lbl = ravex.utility.misc.LanguageUtility.paramName(opt);
                int maxTw = rc[2] - 4;
                int rawW = Math.round(FontRenderUtility.getStringWidth(lbl) * CHIP_SCALE);
                int textY = rc[1] + Math.max(1, (rc[3] - Math.round(FontRenderUtility.getFontHeight() * CHIP_SCALE)) / 2);
                if (rawW > maxTw) {
                    FontRenderUtility.FitText fit = FontRenderUtility.fitText(ft, lbl, maxTw);
                    FontRenderUtility.drawScaled(graphics, ft, fit.text, rc[0] + (rc[2] - fit.width) / 2, textY, fit.scale, mCol, false);
                } else {
                    FontRenderUtility.drawScaled(graphics, ft, lbl, rc[0] + (rc[2] - rawW) / 2, textY, CHIP_SCALE, mCol, false);
                }
            }

        } else if (parameter instanceof NumberParameter np) {
            double min = np.getMin();
            double max = np.getMax();
            double val = np.getValue();
            double progress = max > min ? (val - min) / (max - min) : 0.0;

            int npNameW = drawNameFit(graphics, np.getName(), x + 6, y + 4, width - 14 - 40, ColorUtility.applyAlpha(0xFFC8CFE2, revealEase));
            int valFontH = FontRenderUtility.getFontHeight();

            if (isEditingNumber) {
                numberInput.renderRightAligned(graphics, x + width - 6, x + 6 + npNameW + 4, y + 4, 0xFFF4F7FF, activeColor, true);
                lastValX = x + 6 + npNameW + 2;
                lastValY = y + 1;
                lastValW = Math.max(24, (x + width - 4) - lastValX);
                lastValH = valFontH + 5;
            } else {
                String valStr = formatNumberForEdit(np);
                int vx = drawValueFit(graphics, valStr, x + width - 6, y + 4, x + 6 + npNameW + 4, ColorUtility.applyAlpha(0xFFE8ECF8, revealEase));
                lastValX = vx - 3;
                lastValY = y + 1;
                lastValW = Math.max(18, (x + width - 4) - lastValX);
                lastValH = valFontH + 5;
            }

            int slX = x + 6;
            int slY = y + 17;
            int slW = width - 12;
            int slH = 3;

            if (isDragging) {
                if (org.lwjgl.glfw.GLFW.glfwGetMouseButton(MinecraftWrapper.getWrapper().getWindow().handle(), org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT) == org.lwjgl.glfw.GLFW.GLFW_RELEASE) {
                    isDragging = false;
                    if (np.getName().equalsIgnoreCase("Gui Scale")) {
                        ClickGUI.isDraggingSlider = false;
                    }
                } else {
                    double relative = (double) (mouseX - slX) / slW;
                    relative = Math.max(0.0, Math.min(1.0, relative));
                    double newValue = min + relative * (max - min);
                    double step = np.getStep();
                    newValue = Math.round(newValue / step) * step;
                    if (newValue != np.getValue()) {
                        if (Double.isNaN(lastSliderValue) || Math.abs(newValue - lastSliderValue) > step * 0.5) {
                            EventBusHolder.get().post(new SoundEvent(SoundEvent.Type.SLIDE, 0.35f));
                            lastSliderValue = newValue;
                        }
                    }
                    np.setValue(newValue);
                }
            } else {
                lastSliderValue = Double.NaN;
            }

            float targetKnobX = slX + (float)(slW * progress);
            if (sliderKnobAnim < slX - 1 || sliderKnobAnim > slX + slW + 1) {
                sliderKnobAnim = targetKnobX;
            }
            sliderKnobAnim += (targetKnobX - sliderKnobAnim) * Math.min(1, 0.24f);
            float animKnobX = Math.max(slX, Math.min(slX + slW, sliderKnobAnim));

            ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, slX, slY, slW, slH, 1, ColorUtility.withAlpha(0xFFFFFF, Math.round(36 * revealEase)));
            int fillW = (int) Math.ceil(animKnobX - slX);
            if (fillW > 0) {
                ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, slX, slY, Math.min(slW, fillW), slH, 1,
                    ColorUtility.withAlpha(activeColor, Math.round(235 * revealEase)));
            }

            float knobCx = animKnobX;
            float knobCy = slY + slH * 0.5f;
            float knobRadius = isDragging ? 4.0f : 3.5f;
            Render2DUtility.drawPixelPerfectSliderKnob(graphics, knobCx, knobCy, knobRadius, activeColor, revealEase);

        } else if (parameter instanceof ColorParameter cp) {
            syncInlineHsb(cp);
            drawNameFit(graphics, cp.getName(), x + 6, y + 6, width - 34, ColorUtility.applyAlpha(hovered ? 0xFFFFFFFF : 0xFFC8CFE2, revealEase));

            int chipW = 16;
            int chipH = 9;
            int chipX = x + width - chipW - 6;
            int chipY = y + 5;
            int argb = cp.getValue();
            int chipColor = ColorUtility.withAlpha(argb, Math.round(255 * revealEase));
            ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, chipX, chipY, chipW, chipH, 3, chipColor);
            int chipOut = guiOutlineColor(revealEase);
            if (chipOut != 0) {
                ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, chipX, chipY, chipW, chipH, 3, 0.85f, chipOut);
            }

            float dropEase = AnimationUtility.Easing.CUBIC_OUT.apply(dropdownAnimProgress);
            if (dropEase > 0.02f) {
                int boxX = x + 6;
                int boxY = y + 20;
                int hueW = 9;
                int gap = 4;
                int svW = Math.max(24, width - 12 - hueW - gap);
                int svH = 52;
                int hueX = boxX + svW + gap;
                int alphaY = boxY + svH + 5;
                int alphaH = 6;
                int alphaW = width - 12;
                int pillsY = alphaY + alphaH + 5;
                int copyY = pillsY + 15;

                boolean lmbHeld = org.lwjgl.glfw.GLFW.glfwGetMouseButton(
                    MinecraftWrapper.getWrapper().getWindow().handle(),
                    org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
                if (!lmbHeld) {
                    draggingSv = false;
                    draggingHue = false;
                    draggingAlpha = false;
                } else if (draggingSv) {
                    inlineSat = Math.max(0f, Math.min(1f, (mouseX - boxX) / (float) svW));
                    inlineVal = 1f - Math.max(0f, Math.min(1f, (mouseY - boxY) / (float) svH));
                    applyInlineHsb(cp);
                } else if (draggingHue) {
                    inlineHue = Math.max(0f, Math.min(0.999f, (mouseY - boxY) / (float) svH));
                    applyInlineHsb(cp);
                } else if (draggingAlpha) {
                    inlineAlpha = Math.max(0f, Math.min(1f, (mouseX - boxX) / (float) alphaW));
                    applyInlineHsb(cp);
                }

                int palOut = guiOutlineColor(revealEase);

                // SV Gradient square
                Identifier svTex = ravex.utility.render.PaletteTextureUtility.getSvGradient(inlineHue);
                graphics.blit(RenderPipelines.GUI_TEXTURED, svTex, boxX, boxY, 0f, 0f, svW, svH, svW, svH, 0xFFFFFFFF);
                if (palOut != 0) {
                    ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, boxX, boxY, svW, svH, 2, 0.8f, palOut);
                }

                // Vertical Rainbow Hue bar
                Identifier vHueTex = ravex.utility.render.PaletteTextureUtility.getVerticalHueGradient();
                graphics.blit(RenderPipelines.GUI_TEXTURED, vHueTex, hueX, boxY, 0f, 0f, hueW, svH, hueW, svH, 0xFFFFFFFF);
                if (palOut != 0) {
                    ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, hueX, boxY, hueW, svH, 2, 0.8f, palOut);
                }

                // Horizontal Alpha gradient bar
                int currentRgb = java.awt.Color.HSBtoRGB(inlineHue, inlineSat, inlineVal) & 0x00FFFFFF;
                ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, boxX, alphaY, alphaW, alphaH, 2, 0xFF232736);
                Identifier aTex = ravex.utility.render.PaletteTextureUtility.getAlphaGradient(currentRgb);
                graphics.blit(RenderPipelines.GUI_TEXTURED, aTex, boxX, alphaY, 0f, 0f, alphaW, alphaH, alphaW, alphaH, 0xFFFFFFFF);
                if (palOut != 0) {
                    ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, boxX, alphaY, alphaW, alphaH, 2, 0.75f, palOut);
                }

                if (dropEase > 0.45f) {
                    int dotX = boxX + Math.round(inlineSat * (svW - 1)) - 2;
                    int dotY = boxY + Math.round((1f - inlineVal) * (svH - 1)) - 2;
                    ravex.utility.render.KawaseBlur.drawRoundedOutline(graphics, dotX, dotY, 5, 5, 2, 1.1f, 0xFFFFFFFF);

                    int barY = boxY + Math.round(inlineHue * (svH - 3));
                    ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, hueX - 1, barY, hueW + 2, 3, 1, 0xFFFFFFFF);

                    int aThumbX = boxX + Math.round(inlineAlpha * (alphaW - 3));
                    ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, aThumbX, alphaY - 1, 3, alphaH + 2, 1, 0xFFFFFFFF);

                    // Compact Theme & Rainbow toggle chips inside the inline palette
                    int halfW = (alphaW - 4) / 2;
                    FontRenderUtility.FontType ft = FontRenderUtility.getCurrentFontType();
                    boolean themeOn = cp.isThemeSync();
                    boolean rainbowOn = cp.isRainbow();
                    int ty = pillsY + Math.max(1, (12 - Math.round(FontRenderUtility.getFontHeight() * CHIP_SCALE)) / 2);

                    if (themeOn) {
                        drawSelectedChipHighlight(graphics, boxX, pillsY, halfW, 12, activeColor, revealEase);
                    } else {
                        ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, boxX, pillsY, halfW, 12, 3, 0x16FFFFFF);
                    }
                    String themeLbl = "Theme";
                    int tw1 = Math.round(FontRenderUtility.getStringWidth(themeLbl) * CHIP_SCALE);
                    FontRenderUtility.drawScaled(graphics, ft, themeLbl, boxX + (halfW - tw1) / 2, ty, CHIP_SCALE,
                        themeOn ? 0xFFFFFFFF : 0xFF96A0BA, false);

                    int rbX = boxX + halfW + 4;
                    if (rainbowOn) {
                        drawSelectedChipHighlight(graphics, rbX, pillsY, halfW, 12, activeColor, revealEase);
                    } else {
                        ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, rbX, pillsY, halfW, 12, 3, 0x16FFFFFF);
                    }
                    String rbLbl = "Rainbow";
                    int tw2 = Math.round(FontRenderUtility.getStringWidth(rbLbl) * CHIP_SCALE);
                    FontRenderUtility.drawScaled(graphics, ft, rbLbl, rbX + (halfW - tw2) / 2, ty, CHIP_SCALE,
                        rainbowOn ? 0xFFFFFFFF : 0xFF96A0BA, false);

                    // Copy & Paste color buttons
                    long nowMs = System.currentTimeMillis();
                    boolean copyFlash = nowMs < copyFlashUntilMs;
                    boolean pasteFlash = nowMs < pasteFlashUntilMs;
                    boolean canPaste = copiedColorArgb != null;
                    boolean copyHov = mouseX >= boxX && mouseX <= boxX + halfW && mouseY >= copyY && mouseY <= copyY + 12;
                    boolean pasteHov = canPaste && mouseX >= rbX && mouseX <= rbX + halfW && mouseY >= copyY && mouseY <= copyY + 12;
                    int cy = copyY + Math.max(1, (12 - Math.round(FontRenderUtility.getFontHeight() * CHIP_SCALE)) / 2);

                    if (copyFlash) {
                        drawSelectedChipHighlight(graphics, boxX, copyY, halfW, 12, activeColor, revealEase);
                    } else {
                        ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, boxX, copyY, halfW, 12, 3, copyHov ? 0x26FFFFFF : 0x16FFFFFF);
                    }
                    String copyLbl = "Copy";
                    int twCopy = Math.round(FontRenderUtility.getStringWidth(copyLbl) * CHIP_SCALE);
                    FontRenderUtility.drawScaled(graphics, ft, copyLbl, boxX + (halfW - twCopy) / 2, cy, CHIP_SCALE,
                        (copyFlash || copyHov) ? 0xFFFFFFFF : 0xFF96A0BA, false);

                    if (pasteFlash) {
                        drawSelectedChipHighlight(graphics, rbX, copyY, halfW, 12, activeColor, revealEase);
                    } else {
                        ravex.utility.render.KawaseBlur.drawRoundedSolid(graphics, rbX, copyY, halfW, 12, 3,
                            pasteHov ? 0x26FFFFFF : (canPaste ? 0x16FFFFFF : 0x0CFFFFFF));
                    }
                    String pasteLbl = "Paste";
                    int twPaste = Math.round(FontRenderUtility.getStringWidth(pasteLbl) * CHIP_SCALE);
                    int pasteTxtCol = (pasteFlash || pasteHov) ? 0xFFFFFFFF : (canPaste ? 0xFF96A0BA : 0xFF5A6278);
                    FontRenderUtility.drawScaled(graphics, ft, pasteLbl, rbX + (halfW - twPaste) / 2, cy, CHIP_SCALE,
                        pasteTxtCol, false);
                }
            }

        } else if (parameter instanceof ravex.parameter.ActionParameter ap) {
            int apNameW = drawNameFit(graphics, ap.getName(), x + 8, y + 7, width - 16 - 70, 0xFFC0C0D0);
            String text = "Configure >";
            drawValueFit(graphics, text, x + width - 8, y + 7, x + 8 + apNameW + 6, activeColor);

        } else if (parameter instanceof ravex.parameter.StringParameter sp) {
            int spNameW = drawNameFit(graphics, sp.getName(), x + 8, y + 7, width - 16 - 44, 0xFFC0C0D0);
            boolean isFocused = ClickGUI.activeStringParameterElement == this;
            if (isFocused) {
                stringInput.renderRightAligned(graphics, x + width - 8, x + 8 + spNameW + 6, y + 7, 0xFFF4F7FF, activeColor, true);
            } else {
                stringInput.setText(sp.getValue());
                drawValueFit(graphics, sp.getValue(), x + width - 8, y + 7, x + 8 + spNameW + 6, activeColor);
            }
            if (!"Entity".equals(parameter.getName())) {
                lastValX = x;
                lastValY = y;
                lastValW = width;
                lastValH = height;
            }

        } else if (parameter instanceof KeybindParameter kp) {
            int kpNameW = drawNameFit(graphics, kp.getName(), x + 8, y + 7, width - 16 - 60, 0xFFC0C0D0);
            boolean isListening = ClickGUI.activeKeybindElement != null && ClickGUI.activeKeybindElement.getParameter() == kp;
            String keyText = isListening ? "..." : KeybindParameter.getKeyName(kp.getValue());
            float bAnim = bindListenAnim;
            int rightEdge = x + width - 8;
            int keyCol = activeColor;
            int pillW = 0;
            int pillH = 0;
            int pillX = 0;
            int pillY = 0;
            if (bAnim > 0.01f) {
                int textW = FontRenderUtility.getStringWidth(keyText);
                pillW = textW + 10;
                pillH = FontRenderUtility.getFontHeight() + 6;
                pillX = rightEdge - pillW;
                pillY = y + (22 - pillH) / 2;
                float pulse = 0.5f + 0.5f * (float) Math.sin(System.currentTimeMillis() * 0.004);
                int pillA = (int) ((30 + 50 * pulse) * bAnim);
                int pillBorderA = (int) ((60 + 70 * pulse) * bAnim);
                Render2DUtility.drawPixelPerfectRound(graphics, pillX, pillY, pillW, pillH, pillH / 2, ColorUtility.withAlpha(activeColor, pillA));
                Render2DUtility.drawPixelPerfectRoundBorder(graphics, pillX, pillY, pillW, pillH, pillH / 2, 1, ColorUtility.withAlpha(activeColor, pillBorderA));
            }
            if (isListening) {
                int dotSize = 3;
                int gap = 3;
                int totalW = dotSize * 3 + gap * 2;
                int startX = pillX + (pillW - totalW) / 2;
                int dotY = pillY + (pillH - dotSize) / 2;
                Identifier dotTex = Render2DUtility.getSmoothCircle();
                long now = System.currentTimeMillis();
                for (int i = 0; i < 3; i++) {
                    double phase = now * 0.008 - i * 0.85;
                    float wave = (float) (0.5 + 0.5 * Math.sin(phase));
                    float eased = AnimationUtility.Easing.CUBIC_OUT.apply(wave);
                    int dotA = (int) ((0.25f + 0.75f * eased) * 255 * bAnim);
                    graphics.blit(RenderPipelines.GUI_TEXTURED, dotTex, startX + i * (dotSize + gap), dotY,
                        0f, 0f, dotSize, dotSize, dotSize, dotSize, ColorUtility.withAlpha(activeColor, dotA));
                }
            } else {
                drawValueFit(graphics, keyText, rightEdge, y + 7, x + 8 + kpNameW + 6, keyCol);
            }

        } else {
            String text = ravex.utility.misc.LanguageUtility.paramName(parameter.getName()) + ": " + parameter.getValue();
            drawNameFit(graphics, text, x + 8, y + 7, width - 16, 0xFFC0C0D0);
        }
        if (revealSlide) {
            graphics.pose().popMatrix();
        }
        if (clipped) {
            Render2DUtility.popScissor(graphics);
        }
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button, int x, int y, int width, int height) {
        if (!parameter.isVisible()) return false;

        if (isEditingNumber) {
            if (mouseX < x || mouseX > x + width || mouseY < y || mouseY > y + height) {
                applyInput();
                if (ClickGUI.activeNumberParameterElement == this) {
                    ClickGUI.activeNumberParameterElement = null;
                }
            }
        }

        if (mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height) {
            if (parameter instanceof ModeParameter mp) {
                var modes = mp.getModes();
                var rects = layoutChips(modes, x, y + 14, width);
                for (int i = 0; i < modes.size(); i++) {
                    int[] rc = rects.get(i);
                    if (mouseX >= rc[0] && mouseX <= rc[0] + rc[2] && mouseY >= rc[1] && mouseY <= rc[1] + rc[3]) {
                        mp.setValue(modes.get(i));
                        playSound();
                        return true;
                    }
                }
                if (button == 0) {
                    int idx = modes.indexOf(mp.getValue());
                    mp.setValue(modes.get((idx + 1) % modes.size()));
                    playSound();
                    return true;
                }
                return true;
            }

            if (parameter instanceof MultiSelectParameter msp) {
                var opts = msp.getOptions();
                var rects = layoutChips(opts, x, y + 14, width);
                for (int i = 0; i < opts.size(); i++) {
                    int[] rc = rects.get(i);
                    if (mouseX >= rc[0] && mouseX <= rc[0] + rc[2] && mouseY >= rc[1] && mouseY <= rc[1] + rc[3]) {
                        msp.toggle(opts.get(i));
                        playSound();
                        return true;
                    }
                }
                return true;
            }

            if (parameter instanceof NumberParameter np) {
                if (button == 1 || button == 2) {
                    if (isEditingNumber) {
                        applyInput();
                        if (ClickGUI.activeNumberParameterElement == this) {
                            ClickGUI.activeNumberParameterElement = null;
                        }
                    } else {
                        if (ClickGUI.activeNumberParameterElement != null && ClickGUI.activeNumberParameterElement != this) {
                            ClickGUI.activeNumberParameterElement.applyInput();
                        }
                        ClickGUI.activeStringParameterElement = null;
                        ClickGUI.activeNumberParameterElement = this;
                        isEditingNumber = true;
                        numberInput.setTextAndSelectAll(formatNumberForEdit(np));
                    }
                    playSound();
                    return true;
                }
                if (button == 0 && isEditingNumber) {
                    if (numberInput.containsLastBox(mouseX, mouseY) || mouseY <= y + 14) {
                        numberInput.handleMouseClicked(mouseX, button);
                        return true;
                    }
                    applyInput();
                    if (ClickGUI.activeNumberParameterElement == this) {
                        ClickGUI.activeNumberParameterElement = null;
                    }
                }
            }

            if (parameter instanceof ColorParameter cp) {
                if (cp.isExpanded() && mouseY >= y + 20) {
                    int boxX = x + 6;
                    int boxY = y + 20;
                    int hueW = 9;
                    int gap = 4;
                    int svW = Math.max(24, width - 12 - hueW - gap);
                    int svH = 52;
                    int hueX = boxX + svW + gap;
                    int alphaY = boxY + svH + 5;
                    int alphaH = 6;
                    int alphaW = width - 12;
                    int pillsY = alphaY + alphaH + 5;
                    syncInlineHsb(cp);
                    if (mouseX >= boxX && mouseX <= boxX + svW && mouseY >= boxY && mouseY <= boxY + svH) {
                        draggingSv = true;
                        inlineSat = Math.max(0f, Math.min(1f, (float) (mouseX - boxX) / svW));
                        inlineVal = 1f - Math.max(0f, Math.min(1f, (float) (mouseY - boxY) / svH));
                        applyInlineHsb(cp);
                        return true;
                    }
                    if (mouseX >= hueX && mouseX <= hueX + hueW && mouseY >= boxY && mouseY <= boxY + svH) {
                        draggingHue = true;
                        inlineHue = Math.max(0f, Math.min(0.999f, (float) (mouseY - boxY) / svH));
                        applyInlineHsb(cp);
                        return true;
                    }
                    if (mouseX >= boxX && mouseX <= boxX + alphaW && mouseY >= alphaY - 2 && mouseY <= alphaY + alphaH + 2) {
                        draggingAlpha = true;
                        inlineAlpha = Math.max(0f, Math.min(1f, (float) (mouseX - boxX) / alphaW));
                        applyInlineHsb(cp);
                        return true;
                    }
                    int halfW = (alphaW - 4) / 2;
                    int rbX = boxX + halfW + 4;
                    if (mouseY >= pillsY && mouseY <= pillsY + 12) {
                        if (mouseX >= boxX && mouseX <= boxX + halfW) {
                            boolean next = !cp.isThemeSync();
                            cp.setThemeSync(next);
                            if (next) cp.setRainbow(false);
                            playSound();
                            return true;
                        }
                        if (mouseX >= rbX && mouseX <= rbX + halfW) {
                            boolean next = !cp.isRainbow();
                            cp.setRainbow(next);
                            if (next) cp.setThemeSync(false);
                            playSound();
                            return true;
                        }
                    }
                    int copyY = pillsY + 15;
                    if (mouseY >= copyY && mouseY <= copyY + 12) {
                        if (mouseX >= boxX && mouseX <= boxX + halfW) {
                            copiedColorArgb = cp.getValue();
                            copiedColorTheme = cp.isThemeSync();
                            copiedColorRainbow = cp.isRainbow();
                            copyFlashUntilMs = System.currentTimeMillis() + 500L;
                            try {
                                String hex = String.format("#%08X", copiedColorArgb);
                                org.lwjgl.glfw.GLFW.glfwSetClipboardString(MinecraftWrapper.getWrapper().getWindow().handle(), hex);
                            } catch (Throwable ignored) {}
                            playSound();
                            return true;
                        }
                        if (mouseX >= rbX && mouseX <= rbX + halfW && copiedColorArgb != null) {
                            cp.setThemeSync(copiedColorTheme);
                            cp.setRainbow(copiedColorRainbow);
                            if (!copiedColorTheme && !copiedColorRainbow) {
                                cp.setValue(copiedColorArgb);
                            }
                            lastSyncedColor = 0;
                            syncInlineHsb(cp);
                            pasteFlashUntilMs = System.currentTimeMillis() + 500L;
                            playSound();
                            return true;
                        }
                    }
                    return true;
                }
                cp.setExpanded(!cp.isExpanded());
                playSound();
                return true;
            }

            if (button == 1) {
        if (parameter instanceof GroupParameter gp) {
                    gp.setValue(!gp.getValue());
                    playSound();
                    return true;
                }
                parameter.setExpanded(!parameter.isExpanded());
                if (!(parameter instanceof ravex.parameter.StringParameter)) {
                    playSound();
                }
                return true;
            }
            if (parameter instanceof GroupParameter gp) {
                gp.setValue(!gp.getValue());
                playSound();
                return true;
            } else if (parameter instanceof BooleanParameter bp) {
                bp.setValue(!bp.getValue());
                if (bp.getValue() && "SelectEntity".equals(parameter.getName())) {
                    ravex.modules.misc.AutoLog.openBrowser();
                }
                playSound();
                return true;
            } else if (parameter instanceof ModeParameter mp) {
                var modes = mp.getModes();
                int idx = modes.indexOf(mp.getValue());
                int next = (idx + 1) % modes.size();
                mp.setValue(modes.get(next));
                playSound();
                return true;
            } else if (parameter instanceof MultiSelectParameter msp) {
                msp.setExpanded(!msp.isExpanded());
                playSound();
                return true;
            } else if (parameter instanceof NumberParameter np) {
                isDragging = true;
                if (np.getName().equalsIgnoreCase("Gui Scale")) {
                    ClickGUI.isDraggingSlider = true;
                }
                return true;
            } else if (parameter instanceof ravex.parameter.ActionParameter ap) {
                ap.getValue().run();
                playSound();
                return true;
            } else if (parameter instanceof ravex.parameter.StringParameter sp) {
                // autoLog entity field opens the browser, not a text box
                if ("Entity".equals(parameter.getName())) {
                    ravex.modules.misc.AutoLog.openBrowser();
                    playSound();
                    return true;
                }
                if (ClickGUI.activeNumberParameterElement != null) {
                    ClickGUI.activeNumberParameterElement.applyInput();
                    ClickGUI.activeNumberParameterElement = null;
                }
                if (ClickGUI.activeStringParameterElement == this) {
                    stringInput.handleMouseClicked(mouseX, button);
                } else {
                    ClickGUI.activeStringParameterElement = this;
                    stringInput.setTextAndSelectAll(sp.getValue());
                    playSound();
                }
                return true;
            } else if (parameter instanceof KeybindParameter kp) {
                if (ClickGUI.activeKeybindElement != null && ClickGUI.activeKeybindElement.getParameter() == kp) {
                    ClickGUI.activeKeybindElement = null;
                } else {
                    ClickGUI.activeKeybindElement = this;
                }
                playSound();
                return true;
            }
        }
        return false;
    }

    private static String formatNumberForEdit(NumberParameter np) {
        double val = np.getValue();
        double step = np.getStep();
        if (step >= 1.0 && Math.abs(val - Math.rint(val)) < 1e-6) {
            return String.valueOf((long) Math.rint(val));
        }
        String s = String.format(java.util.Locale.ROOT, "%.3f", val);
        while (s.contains(".") && (s.endsWith("0") || s.endsWith("."))) {
            s = s.substring(0, s.length() - 1);
        }
        return s.isEmpty() ? "0" : s;
    }

    public void appendChar(char ch) {
        numberInput.handleCharTyped(ch);
    }

    public void handleNumberChar(String codepointStr) {
        numberInput.handleCharTyped(codepointStr);
    }

    public boolean handleNumberKey(int key) {
        return numberInput.handleKeyPressed(key);
    }

    public void removeLastChar() {
        numberInput.handleKeyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE, false, false);
    }

    public boolean handleStringKey(int key) {
        if (!(parameter instanceof ravex.parameter.StringParameter sp)) return false;
        boolean handled = stringInput.handleKeyPressed(key);
        if (handled) {
            sp.setValue(stringInput.getText());
        }
        return handled;
    }

    public void handleStringChar(String codepointStr) {
        if (!(parameter instanceof ravex.parameter.StringParameter sp)) return;
        if (stringInput.handleCharTyped(codepointStr)) {
            sp.setValue(stringInput.getText());
        }
    }

    public boolean wantsIbeamCursor(double mouseX, double mouseY) {
        if (!parameter.isVisible()) return false;
        if (isEditingNumber) {
            return numberInput.isDragging()
                || numberInput.containsLastBox(mouseX, mouseY)
                || (lastRowW > 0 && lastRowH > 0
                    && mouseX >= lastRowX && mouseX <= lastRowX + lastRowW
                    && mouseY >= lastRowY && mouseY <= lastRowY + lastRowH);
        }
        if (ClickGUI.activeStringParameterElement == this) {
            return stringInput.isDragging()
                || stringInput.containsLastBox(mouseX, mouseY)
                || (lastRowW > 0 && lastRowH > 0
                    && mouseX >= lastRowX && mouseX <= lastRowX + lastRowW
                    && mouseY >= lastRowY && mouseY <= lastRowY + lastRowH);
        }
        if (parameter instanceof NumberParameter
                || (parameter instanceof ravex.parameter.StringParameter && !"Entity".equals(parameter.getName()))) {
            return lastValW > 0 && lastValH > 0
                && mouseX >= lastValX && mouseX <= lastValX + lastValW
                && mouseY >= lastValY && mouseY <= lastValY + lastValH;
        }
        return false;
    }

    public boolean handleTextMouseDragged(double mouseX, int button) {
        if (isEditingNumber) {
            return numberInput.handleMouseDragged(mouseX, button);
        }
        if (ClickGUI.activeStringParameterElement == this) {
            return stringInput.handleMouseDragged(mouseX, button);
        }
        return false;
    }

    public void stopTextDrag() {
        numberInput.stopDragging();
        stringInput.stopDragging();
    }

    public void cancelInput() {
        isEditingNumber = false;
        numberInput.stopDragging();
    }

    public void applyInput() {
        if (isEditingNumber && parameter instanceof NumberParameter np) {
            try {
                String raw = numberInput.getText().trim().replace(',', '.');
                if (!raw.isEmpty()) {
                    double val = Double.parseDouble(raw);
                    double min = np.getMin();
                    double max = np.getMax();
                    val = Math.max(min, Math.min(max, val));
                    double step = np.getStep();
                    val = Math.round(val / step) * step;
                    np.setValue(val);
                }
            } catch (NumberFormatException ignored) {}
        }
        isEditingNumber = false;
        numberInput.stopDragging();
    }

    public boolean mouseScrolled(double mouseX, double mouseY, double amount, int x, int y, int width, int height) {
        if (!parameter.isVisible()) return false;
        if (parameter instanceof NumberParameter np && ModuleManager.get(ravex.modules.client.ClickGui.class).wheelControl) {
            if (mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height) {
                double val = np.getValue();
                double step = np.getStep();
                double min = np.getMin();
                double max = np.getMax();
                double newVal = val + amount * step;
                newVal = Math.max(min, Math.min(max, newVal));
                newVal = Math.round(newVal / step) * step;
                np.setValue(newVal);
                return true;
            }
        }
        return false;
    }

    public void resetToggleAnim() {
        toggleAnimProgress = 0f;
        toggleLastUpdate = 0;
    }

    private void playSound() {
        EventBusHolder.get().post(new SoundEvent(SoundEvent.Type.TOGGLE, 0.5f));
    }

    private void drawTintedTexture(GuiGraphics graphics, Identifier texture, int x, int y, int width, int height, int color) {
        graphics.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0f, 0.0f, width, height, width, height, color);
    }
}
