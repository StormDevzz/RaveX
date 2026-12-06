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
        updateAnimations();
        if (!parameter.isVisible() && expandAnimProgress < 0.001f) return 0;
        int baseH = 22;
        if (parameter instanceof NumberParameter) {
            baseH = 28;
        }
        int extraH = 0;
        if (parameter instanceof ModeParameter mp) {
            extraH = 18 * mp.getModes().size();
        } else if (parameter instanceof MultiSelectParameter msp) {
            extraH = 18 * msp.getOptions().size();
        }
        int totalH = baseH + (int) (extraH * dropdownAnimProgress);
        return (int) (totalH * expandAnimProgress);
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

        int activeColor = ColorUtility.getActiveColor();
        boolean hovered = mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;

        int bg = hovered ? 0x11000000 : 0x08000000;
        graphics.fill(x, y, x + width, y + height, bg);

        boolean switchless = ModuleManager.get(ravex.modules.client.ClickGui.class).switchless;

        if (parameter instanceof GroupParameter gp) {
            // only Animations puts a switch on group headers
            boolean groupSwitch = "Animations".equals(moduleName);
            int baseCol = ColorUtility.interpolate(0xFF808090, 0xFFE0E0F0, toggleAnimProgress);
            int textCol = hovered ? 0xFFFFFFFF : baseCol;
            drawNameFit(graphics, gp.getName(), x + 8, y + 7, width - 16 - (groupSwitch ? 30 : 22), textCol);

            if (groupSwitch) {
                int swW = 22;
                int swH = 11;
                int swX = x + width - swW - 8 - 14;
                int swY = y + (height - swH) / 2;
                int trackColor = ColorUtility.interpolate(0xFF2A2A3A, activeColor, toggleAnimProgress);
                graphics.pose().pushMatrix();
                graphics.pose().translate((float) swX, (float) swY);
                Render2DUtility.drawRound(graphics, 0, 0, swW, swH, swH / 2, trackColor);
                graphics.pose().popMatrix();

                float knobSize = 9f;
                float knobRange = swW - knobSize - 2;
                float knobDrawX = swX + 1f + toggleAnimProgress * knobRange;
                float knobDrawY = swY + 1f;

                Identifier knobTex = Render2DUtility.getSmoothCircle();
                graphics.pose().pushMatrix();
                graphics.pose().translate(knobDrawX, knobDrawY);
                graphics.blit(RenderPipelines.GUI_TEXTURED, knobTex, 0, 0, 0f, 0f, (int) knobSize, (int) knobSize, (int) knobSize, (int) knobSize, 0xFFFFFFFF);
                graphics.pose().popMatrix();
            }

            float chevCx = x + width - 10f;
            float chevCy = y + height / 2f;
            float angle = gp.getChevronAngle();
            int chevCol = hovered ? ColorUtility.interpolate(0xFFA0A0B0, activeColor, toggleAnimProgress)
                                  : ColorUtility.interpolate(0xFF707080, activeColor, toggleAnimProgress);

            Render2DUtility.drawChevron(graphics, chevCx, chevCy, 11f, angle, chevCol);

        } else if (parameter instanceof BooleanParameter bp) {
            if (switchless) {
                if (toggleAnimProgress > 0.01f) {
                    int glowAlpha = (int) (toggleAnimProgress * 0x18);
                    graphics.fill(x, y, x + width, y + height, ColorUtility.withAlpha(activeColor, glowAlpha));
                }
                int baseCol = ColorUtility.interpolate(0xFFA0A0B0, activeColor, toggleAnimProgress);
                int textCol = hovered ? ColorUtility.interpolate(0xFFD0D0E0, 0xFFFFFFFF, toggleAnimProgress) : baseCol;
                drawNameFit(graphics, bp.getName(), x + 8, y + 7, width - 16, textCol);
            } else {
                int textCol = ColorUtility.interpolate(0xFF9090A0, 0xFFD0D0E0, toggleAnimProgress);
                drawNameFit(graphics, bp.getName(), x + 8, y + 7, width - 16 - 22 - 8, textCol);

                int swW = 22;
                int swH = 11;
                int swX = x + width - swW - 8;
                int swY = y + (height - swH) / 2;

                int trackColor = ColorUtility.interpolate(0xFF2A2A3A, activeColor, toggleAnimProgress);
                graphics.pose().pushMatrix();
                graphics.pose().translate((float) swX, (float) swY);
                Render2DUtility.drawRound(graphics, 0, 0, swW, swH, swH / 2, trackColor);
                graphics.pose().popMatrix();

                float knobSize = 9f;
                float knobRange = swW - knobSize - 2;
                float knobDrawX = swX + 1f + toggleAnimProgress * knobRange;
                float knobDrawY = swY + 1f;

                Identifier knobTex = Render2DUtility.getSmoothCircle();
                graphics.pose().pushMatrix();
                graphics.pose().translate(knobDrawX, knobDrawY);
                graphics.blit(RenderPipelines.GUI_TEXTURED, knobTex, 0, 0, 0f, 0f, (int) knobSize, (int) knobSize, (int) knobSize, (int) knobSize, 0xFFFFFFFF);
                graphics.pose().popMatrix();
            }

        } else if (parameter instanceof ModeParameter mp) {
            boolean expanded = dropdownAnimProgress > 0.5f;
            int nameMax = expanded ? width - 16 : width - 16 - 44;
            int nameW = drawNameFit(graphics, mp.getName(), x + 8, y + 7, nameMax, 0xFFC0C0D0);

            if (dropdownAnimProgress > 0.01f) {
                int modeY = y + 22;
                for (String m : mp.getModes()) {
                    boolean isCurrent = m.equals(mp.getValue());
                    boolean mHovered = mouseX >= x && mouseX <= x + width && mouseY >= modeY && mouseY <= modeY + 18;

                    int mBg = mHovered ? 0x18FFFFFF : 0;
                    if (mBg != 0) {
                        graphics.fill(x + 2, modeY, x + width - 2, modeY + 18, mBg);
                    }
                    if (isCurrent) {
                        graphics.fill(x + 2, modeY, x + 4, modeY + 18, activeColor);
                    }

                    int mCol = isCurrent ? activeColor : 0xFF808090;
                    if (mHovered) {
                        mCol = 0xFFFFFFFF;
                        String modeDesc = ravex.utility.misc.LanguageUtility.getModeDescription(mp.getName(), m);
                        if (modeDesc != null) {
                            ClickGUI.hoveredDescription = modeDesc;
                        }
                    }

                    drawNameFit(graphics, m, x + 14, modeY + 5, width - 14 - 8, mCol);
                    modeY += 18;
                }
            } else {
                String modeVal = mp.getValue();
                boolean mHovered = mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + 22;
                if (mHovered) {
                    String modeDesc = ravex.utility.misc.LanguageUtility.getModeDescription(mp.getName(), modeVal);
                    if (modeDesc != null) {
                        ClickGUI.hoveredDescription = modeDesc;
                    }
                }

                int ltW = FontRenderUtility.getStringWidth("<");
                int gtW = FontRenderUtility.getStringWidth(">");
                int minValX = x + 8 + nameW + 6 + ltW + 3;
                int valRight = x + width - 8 - gtW - 2;
                int mw = FontRenderUtility.getStringWidth(modeVal);
                int valX = x + width - mw - 8;
                if (valX < minValX) {
                    valX = drawValueFit(graphics, modeVal, valRight, y + 7, minValX, activeColor);
                } else {
                    FontRenderUtility.drawString(graphics, modeVal, valX, y + 7, activeColor, true);
                }

                FontRenderUtility.drawString(graphics, "<", valX - ltW - 3, y + 7, ColorUtility.withAlpha(activeColor, 100), true);
                FontRenderUtility.drawString(graphics, ">", x + width - 8, y + 7, ColorUtility.withAlpha(activeColor, 100), true);
            }

        } else if (parameter instanceof MultiSelectParameter msp) {
            drawNameFit(graphics, msp.getName(), x + 8, y + 7, width - 16, 0xFFC0C0D0);

            if (dropdownAnimProgress > 0.01f) {
                int modeY = y + 22;
                for (String opt : msp.getOptions()) {
                    boolean isSel = msp.isSelected(opt);
                    boolean mHovered = mouseX >= x && mouseX <= x + width && mouseY >= modeY && mouseY <= modeY + 18;

                    int mBg = mHovered ? 0x18FFFFFF : 0;
                    if (mBg != 0) {
                        graphics.fill(x + 2, modeY, x + width - 2, modeY + 18, mBg);
                    }
                    if (isSel) {
                        graphics.fill(x + 2, modeY, x + 4, modeY + 18, activeColor);
                    }

                    int mCol = isSel ? activeColor : 0xFF808090;
                    if (mHovered) mCol = 0xFFFFFFFF;

                    drawNameFit(graphics, opt, x + 14, modeY + 5, width - 14 - 8, mCol);
                    modeY += 18;
                }
            }

        } else if (parameter instanceof NumberParameter np) {
            double min = np.getMin();
            double max = np.getMax();
            double val = np.getValue();
            double progress = (val - min) / (max - min);

            int npNameW = drawNameFit(graphics, np.getName(), x + 8, y + 5, width - 16 - 44, 0xFFC0C0D0);
            int valFontH = FontRenderUtility.getFontHeight();

            if (isEditingNumber) {
                numberInput.renderRightAligned(graphics, x + width - 8, x + 8 + npNameW + 6, y + 5, 0xFFF4F7FF, activeColor, true);
                lastValX = x + 8 + npNameW + 4;
                lastValY = y + 2;
                lastValW = Math.max(24, (x + width - 4) - lastValX);
                lastValH = valFontH + 5;
            } else {
                String valStr = String.format("%.1f", val);
                int vx = drawValueFit(graphics, valStr, x + width - 8, y + 5, x + 8 + npNameW + 6, activeColor);
                lastValX = vx - 3;
                lastValY = y + 2;
                lastValW = Math.max(18, (x + width - 5) - lastValX);
                lastValH = valFontH + 5;
            }

            int slX = x + 8;
            int slY = y + 16;
            int slW = width - 16;
            int slH = 4;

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
            sliderKnobAnim += (targetKnobX - sliderKnobAnim) * Math.min(1, 0.2f);
            float animKnobX = sliderKnobAnim;
            if (animKnobX < slX) animKnobX = slX;
            if (animKnobX > slX + slW) animKnobX = slX + slW;

            graphics.pose().pushMatrix();
            graphics.pose().translate((float) slX, (float) slY);
            Render2DUtility.drawRound(graphics, 0, 0, slW, slH, slH / 2, 0xFF1A1A2A);
            float fillW = animKnobX - slX;
            if (fillW > 0) {
                Render2DUtility.drawRound(graphics, 0, 0, (int) Math.ceil(fillW), slH, slH / 2, activeColor);
            }
            graphics.pose().popMatrix();

            float knobSize = 8f;
            float knobDrawX = animKnobX - knobSize / 2f;
            float knobDrawY = slY + (slH - knobSize) / 2f;

            Identifier sliderTex = Render2DUtility.getSmoothCircle();
            graphics.pose().pushMatrix();
            graphics.pose().translate(knobDrawX, knobDrawY);
            graphics.blit(RenderPipelines.GUI_TEXTURED, sliderTex, 0, 0, 0f, 0f, (int) knobSize, (int) knobSize, (int) knobSize, (int) knobSize, 0xFFFFFFFF);
            graphics.pose().popMatrix();

        } else if (parameter instanceof ColorParameter cp) {
            drawNameFit(graphics, cp.getName(), x + 8, y + 7, width - 16 - 10 - 8, 0xFFC0C0D0);

            int chipX = x + width - 24;
            int chipY = y + 6;
            int chipSize = 10;
            int argb = cp.getValue();
            float alpha01 = ((argb >>> 24) & 0xFF) / 255f;

            int glowColor = ColorUtility.withAlpha(argb, (int) (40 + 120 * alpha01));
            Render2DUtility.drawGaussianShadow(graphics, chipX - 2, chipY - 2, chipSize + 4, chipSize + 4, 8, glowColor);

            // hue preview must be opaque, a translucent fill looks black
            int chipColor = 0xFF000000 | (argb & 0x00FFFFFF);
            graphics.fill(chipX, chipY, chipX + chipSize, chipY + chipSize, chipColor);
            int borderCol = hovered ? ColorUtility.withAlpha(activeColor, 160) : ColorUtility.withAlpha(activeColor, 45);
            Render2DUtility.drawBorder(graphics, chipX - 1, chipY - 1, chipSize + 2, chipSize + 2, 1, borderCol);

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
            if (parameter instanceof ModeParameter mp && mp.isExpanded()) {
                int modeY = y + 22;
                for (String m : mp.getModes()) {
                    if (mouseX >= x && mouseX <= x + width && mouseY >= modeY && mouseY <= modeY + 18) {
                        mp.setValue(m);
                        playSound();
                        return true;
                    }
                    modeY += 18;
                }
            }

            if (parameter instanceof MultiSelectParameter msp && msp.isExpanded()) {
                int modeY = y + 22;
                for (String opt : msp.getOptions()) {
                    if (mouseX >= x && mouseX <= x + width && mouseY >= modeY && mouseY <= modeY + 18) {
                        msp.toggle(opt);
                        playSound();
                        return true;
                    }
                    modeY += 18;
                }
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
                ClickGUI.activeColorParameter = cp;
                ClickGUI.activeColorPalette = new ColorPaletteModal(cp);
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
