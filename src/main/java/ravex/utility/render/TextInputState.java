package ravex.utility.render;

import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;
import ravex.mcwrapper.MinecraftWrapper;

import java.util.function.IntPredicate;

/**
 * Reusable single-line text input controller & renderer supporting:
 * - Caret navigation (Left, Right, Home, End, Ctrl+Left/Right word jump)
 * - Selection (mouse click, drag, Shift+click, double-click select all, Shift+arrows/Home/End, Ctrl+A)
 * - Clipboard (Ctrl+C, Ctrl+X, Ctrl+V) with optional character filter & max length
 * - Horizontal auto-scroll with scissor clipping, rounded accent selection highlight, and pulsing caret
 */
public class TextInputState {
    private String text = "";
    private int cursor = 0;
    private int selAnchor = 0;
    private int scrollX = 0;
    private boolean dragging = false;
    private long lastClickMs = 0L;
    private int maxLength = 256;
    private IntPredicate charFilter = cp -> cp >= 32 && cp != 127;

    // Last rendered geometry for effortless mouse click/drag hit testing
    private int lastDrawTextX = 0;
    private int lastBoxX = 0;
    private int lastBoxY = 0;
    private int lastBoxW = 0;
    private int lastBoxH = 0;

    public TextInputState() {}

    public TextInputState(int maxLength) {
        this.maxLength = maxLength;
    }

    public TextInputState(int maxLength, IntPredicate charFilter) {
        this.maxLength = maxLength;
        if (charFilter != null) this.charFilter = charFilter;
    }

    public TextInputState setMaxLength(int maxLength) {
        this.maxLength = Math.max(1, maxLength);
        return this;
    }

    public TextInputState setCharFilter(IntPredicate filter) {
        if (filter != null) this.charFilter = filter;
        return this;
    }

    public String getText() {
        return text;
    }

    public void setText(String newText) {
        this.text = newText == null ? "" : newText;
        if (this.text.length() > maxLength) {
            this.text = this.text.substring(0, maxLength);
        }
        this.cursor = this.text.length();
        this.selAnchor = this.cursor;
        this.scrollX = 0;
        this.dragging = false;
    }

    public void setTextAndSelectAll(String newText) {
        setText(newText);
        this.selAnchor = 0;
        this.cursor = this.text.length();
    }

    public void clear() {
        setText("");
    }

    public void selectAll() {
        clamp();
        selAnchor = 0;
        cursor = text.length();
    }

    public void clearSelection() {
        clamp();
        selAnchor = cursor;
    }

    public boolean hasSelection() {
        clamp();
        return cursor != selAnchor;
    }

    public String getSelectedText() {
        clamp();
        if (cursor == selAnchor) return "";
        int a = Math.min(cursor, selAnchor);
        int b = Math.max(cursor, selAnchor);
        return text.substring(a, b);
    }

    public boolean isDragging() {
        return dragging;
    }

    public void stopDragging() {
        dragging = false;
    }

    public boolean containsLastBox(double mx, double my) {
        return lastBoxW > 0 && lastBoxH > 0
            && mx >= lastBoxX && mx <= lastBoxX + lastBoxW
            && my >= lastBoxY && my <= lastBoxY + lastBoxH;
    }

    private void clamp() {
        if (text == null) text = "";
        int len = text.length();
        cursor = Math.max(0, Math.min(len, cursor));
        selAnchor = Math.max(0, Math.min(len, selAnchor));
    }

    private void deleteSelection() {
        clamp();
        if (cursor == selAnchor) return;
        int a = Math.min(cursor, selAnchor);
        int b = Math.max(cursor, selAnchor);
        text = text.substring(0, a) + text.substring(b);
        cursor = a;
        selAnchor = a;
    }

    public boolean insert(String raw) {
        if (raw == null || raw.isEmpty()) return false;
        clamp();
        StringBuilder filtered = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (charFilter.test(ch)) {
                filtered.append(ch);
            }
        }
        if (filtered.isEmpty()) return false;
        if (hasSelection()) deleteSelection();
        int remaining = maxLength - text.length();
        if (remaining <= 0) return false;
        String ins = filtered.length() > remaining ? filtered.substring(0, remaining) : filtered.toString();
        text = text.substring(0, cursor) + ins + text.substring(cursor);
        cursor += ins.length();
        selAnchor = cursor;
        return true;
    }

    public boolean handleCharTyped(String codepointStr) {
        if (codepointStr == null || codepointStr.isEmpty()) return false;
        return insert(codepointStr);
    }

    public boolean handleCharTyped(char ch) {
        if (!charFilter.test(ch)) return false;
        return insert(String.valueOf(ch));
    }

    /**
     * Handles standard text-editing keys. Returns true if the text or selection/cursor changed or was handled.
     * Does NOT consume ESCAPE or ENTER so callers can commit/cancel as needed.
     */
    public boolean handleKeyPressed(int key) {
        return handleKeyPressed(key, isCtrlDown(), isShiftDown());
    }

    public boolean handleKeyPressed(int key, boolean ctrl, boolean shift) {
        clamp();
        if (ctrl) {
            if (key == GLFW.GLFW_KEY_A) {
                selectAll();
                return true;
            }
            if (key == GLFW.GLFW_KEY_C) {
                String toCopy = hasSelection() ? getSelectedText() : text;
                if (!toCopy.isEmpty()) setClipboard(toCopy);
                return true;
            }
            if (key == GLFW.GLFW_KEY_X) {
                if (hasSelection()) {
                    setClipboard(getSelectedText());
                    deleteSelection();
                } else if (!text.isEmpty()) {
                    setClipboard(text);
                    clear();
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_V) {
                String clip = getClipboard();
                if (clip != null && !clip.isEmpty()) {
                    insert(clip);
                }
                return true;
            }
        }
        if (key == GLFW.GLFW_KEY_LEFT) {
            if (!shift && hasSelection()) {
                int start = Math.min(cursor, selAnchor);
                cursor = start;
                selAnchor = start;
            } else {
                cursor = ctrl ? findPrevWord(cursor) : Math.max(0, cursor - 1);
                if (!shift) selAnchor = cursor;
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_RIGHT) {
            if (!shift && hasSelection()) {
                int end = Math.max(cursor, selAnchor);
                cursor = end;
                selAnchor = end;
            } else {
                cursor = ctrl ? findNextWord(cursor) : Math.min(text.length(), cursor + 1);
                if (!shift) selAnchor = cursor;
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_HOME) {
            cursor = 0;
            if (!shift) selAnchor = 0;
            return true;
        }
        if (key == GLFW.GLFW_KEY_END) {
            cursor = text.length();
            if (!shift) selAnchor = cursor;
            return true;
        }
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (hasSelection()) {
                deleteSelection();
            } else if (cursor > 0) {
                int delFrom = ctrl ? findPrevWord(cursor) : cursor - 1;
                text = text.substring(0, delFrom) + text.substring(cursor);
                cursor = delFrom;
                selAnchor = delFrom;
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_DELETE) {
            if (hasSelection()) {
                deleteSelection();
            } else if (cursor < text.length()) {
                int delTo = ctrl ? findNextWord(cursor) : cursor + 1;
                text = text.substring(0, cursor) + text.substring(delTo);
                selAnchor = cursor;
            }
            return true;
        }
        return false;
    }

    public void handleMouseClicked(double mouseX, int button) {
        if (button != 0) return;
        clamp();
        long nowMs = System.currentTimeMillis();
        int idx = indexAtX(mouseX);
        if (nowMs - lastClickMs < 320L && !text.isEmpty()) {
            selectAll();
            dragging = false;
            lastClickMs = 0L;
        } else if (isShiftDown()) {
            cursor = idx;
            dragging = true;
            lastClickMs = nowMs;
        } else {
            cursor = idx;
            selAnchor = idx;
            dragging = true;
            lastClickMs = nowMs;
        }
    }

    public boolean handleMouseDragged(double mouseX, int button) {
        if (!dragging || button != 0) return false;
        clamp();
        cursor = indexAtX(mouseX);
        return true;
    }

    private int indexAtX(double mouseX) {
        clamp();
        if (text.isEmpty()) return 0;
        double localX = mouseX - lastDrawTextX;
        if (localX <= 0) return 0;
        int prevW = 0;
        for (int i = 1; i <= text.length(); i++) {
            int curW = FontRenderUtility.getStringWidth(text.substring(0, i));
            if (localX < (prevW + curW) * 0.5) return i - 1;
            prevW = curW;
        }
        return text.length();
    }

    private int findPrevWord(int idx) {
        int i = Math.max(0, Math.min(text.length(), idx));
        while (i > 0 && Character.isWhitespace(text.charAt(i - 1))) i--;
        while (i > 0 && !Character.isWhitespace(text.charAt(i - 1))) i--;
        return i;
    }

    private int findNextWord(int idx) {
        int len = text.length();
        int i = Math.max(0, Math.min(len, idx));
        while (i < len && !Character.isWhitespace(text.charAt(i))) i++;
        while (i < len && Character.isWhitespace(text.charAt(i))) i++;
        return i;
    }

    private void updateScroll(int maxWidth) {
        clamp();
        int totalW = FontRenderUtility.getStringWidth(text);
        if (totalW <= maxWidth) {
            scrollX = 0;
            return;
        }
        int cursorW = FontRenderUtility.getStringWidth(text.substring(0, cursor));
        if (cursorW - scrollX > maxWidth - 3) {
            scrollX = cursorW - (maxWidth - 3);
        } else if (cursorW - scrollX < 3) {
            scrollX = Math.max(0, cursorW - 3);
        }
        int maxScroll = Math.max(0, totalW - maxWidth + 3);
        scrollX = Math.max(0, Math.min(maxScroll, scrollX));
    }

    /**
     * Left-aligned text input rendering with scissor clip, horizontal scroll, selection pill, and pulsing caret.
     */
    public void render(GuiGraphics graphics, int textLeftX, int textY, int maxWidth,
                       int boxY, int boxH, int textColor, int accentColor,
                       boolean focused, String placeholder, int placeholderColor, boolean shadow) {
        clamp();
        int fontH = FontRenderUtility.getFontHeight();
        lastBoxX = textLeftX - 2;
        lastBoxY = boxY;
        lastBoxW = Math.max(8, maxWidth + 4);
        lastBoxH = Math.max(fontH + 4, boxH);

        if (dragging && !isLeftMouseDown()) {
            dragging = false;
        }

        if (text.isEmpty()) {
            scrollX = 0;
            lastDrawTextX = textLeftX;
            if (placeholder != null && !placeholder.isEmpty()) {
                Render2DUtility.pushScissor(graphics, textLeftX - 1, boxY, Math.max(4, maxWidth + 2), lastBoxH);
                FontRenderUtility.drawString(graphics, placeholder, textLeftX, textY, placeholderColor, shadow);
                Render2DUtility.popScissor(graphics);
            }
            if (focused) {
                drawCaret(graphics, textLeftX, textY, fontH, accentColor);
            }
            return;
        }

        updateScroll(Math.max(8, maxWidth));
        int drawX = textLeftX - scrollX;
        lastDrawTextX = drawX;

        Render2DUtility.pushScissor(graphics, textLeftX - 1, boxY, Math.max(4, maxWidth + 3), lastBoxH);
        if (focused && hasSelection()) {
            int a = Math.min(cursor, selAnchor);
            int b = Math.max(cursor, selAnchor);
            int sx1 = drawX + FontRenderUtility.getStringWidth(text.substring(0, a));
            int sx2 = drawX + FontRenderUtility.getStringWidth(text.substring(0, b));
            int selW = Math.max(2, sx2 - sx1);
            KawaseBlur.drawRoundedSolid(graphics, sx1 - 1, textY - 1, selW + 2, fontH + 1, 2,
                ColorUtility.withAlpha(accentColor, 118));
        }
        FontRenderUtility.drawString(graphics, text, drawX, textY, textColor, shadow);
        if (focused) {
            int caretX = drawX + FontRenderUtility.getStringWidth(text.substring(0, cursor));
            drawCaret(graphics, caretX, textY, fontH, accentColor);
        }
        Render2DUtility.popScissor(graphics);
    }

    /**
     * Right-aligned compact input rendering (used for ParameterElement numeric & string values).
     */
    public void renderRightAligned(GuiGraphics graphics, int rightEdge, int minLeftX, int textY,
                                   int textColor, int accentColor, boolean focused) {
        clamp();
        int fontH = FontRenderUtility.getFontHeight();
        int maxW = Math.max(24, rightEdge - minLeftX);
        int textW = FontRenderUtility.getStringWidth(text);
        int visibleW = Math.min(maxW, Math.max(14, textW + 4));
        int fieldLeft = Math.max(minLeftX, rightEdge - visibleW);
        int boxX = fieldLeft - 3;
        int boxY = textY - 2;
        int boxW = (rightEdge - fieldLeft) + 5;
        int boxH = fontH + 3;

        if (focused) {
            KawaseBlur.drawRoundedSolid(graphics, boxX, boxY, boxW, boxH, 3, ColorUtility.withAlpha(0x0E101A, 165));
            KawaseBlur.drawRoundedOutline(graphics, boxX, boxY, boxW, boxH, 3, 0.9f, ColorUtility.withAlpha(accentColor, 185));
        }

        int drawLeft = textW <= maxW ? (rightEdge - textW) : minLeftX;
        if (textW <= maxW) {
            scrollX = 0;
        } else {
            updateScroll(maxW);
        }
        int drawX = drawLeft - scrollX;
        lastDrawTextX = drawX;
        lastBoxX = boxX;
        lastBoxY = boxY;
        lastBoxW = boxW;
        lastBoxH = boxH;

        if (dragging && !isLeftMouseDown()) {
            dragging = false;
        }

        Render2DUtility.pushScissor(graphics, Math.max(minLeftX - 2, boxX + 1), boxY, Math.max(4, boxW - 1), boxH);
        if (focused && hasSelection()) {
            int a = Math.min(cursor, selAnchor);
            int b = Math.max(cursor, selAnchor);
            int sx1 = drawX + FontRenderUtility.getStringWidth(text.substring(0, a));
            int sx2 = drawX + FontRenderUtility.getStringWidth(text.substring(0, b));
            int selW = Math.max(2, sx2 - sx1);
            KawaseBlur.drawRoundedSolid(graphics, sx1 - 1, textY - 1, selW + 2, fontH + 1, 2,
                ColorUtility.withAlpha(accentColor, 125));
        }
        if (!text.isEmpty()) {
            FontRenderUtility.drawString(graphics, text, drawX, textY, textColor, true);
        }
        if (focused) {
            int caretX = drawX + FontRenderUtility.getStringWidth(text.substring(0, cursor));
            drawCaret(graphics, caretX, textY, fontH, accentColor);
        }
        Render2DUtility.popScissor(graphics);
    }

    /**
     * Centered compact input rendering (used for ColorPaletteModal hex input).
     */
    public void renderCentered(GuiGraphics graphics, int centerX, int textY, int maxWidth,
                               int textColor, int accentColor, boolean focused) {
        clamp();
        int fontH = FontRenderUtility.getFontHeight();
        int textW = FontRenderUtility.getStringWidth(text);
        int fieldW = Math.min(maxWidth, Math.max(48, textW + 10));
        int leftX = centerX - fieldW / 2;
        int boxY = textY - 2;
        int boxH = fontH + 4;

        if (focused) {
            KawaseBlur.drawRoundedSolid(graphics, leftX - 2, boxY, fieldW + 4, boxH, 3, ColorUtility.withAlpha(0x0E101A, 185));
            KawaseBlur.drawRoundedOutline(graphics, leftX - 2, boxY, fieldW + 4, boxH, 3, 0.9f, ColorUtility.withAlpha(accentColor, 200));
        }

        int innerLeft = textW <= maxWidth ? (centerX - textW / 2) : (centerX - maxWidth / 2);
        if (textW <= maxWidth) scrollX = 0; else updateScroll(maxWidth);
        int drawX = innerLeft - scrollX;
        lastDrawTextX = drawX;
        lastBoxX = leftX - 2;
        lastBoxY = boxY;
        lastBoxW = fieldW + 4;
        lastBoxH = boxH;

        if (dragging && !isLeftMouseDown()) {
            dragging = false;
        }

        Render2DUtility.pushScissor(graphics, leftX - 1, boxY, fieldW + 2, boxH);
        if (focused && hasSelection()) {
            int a = Math.min(cursor, selAnchor);
            int b = Math.max(cursor, selAnchor);
            int sx1 = drawX + FontRenderUtility.getStringWidth(text.substring(0, a));
            int sx2 = drawX + FontRenderUtility.getStringWidth(text.substring(0, b));
            int selW = Math.max(2, sx2 - sx1);
            KawaseBlur.drawRoundedSolid(graphics, sx1 - 1, textY - 1, selW + 2, fontH + 1, 2,
                ColorUtility.withAlpha(accentColor, 125));
        }
        if (!text.isEmpty()) {
            FontRenderUtility.drawString(graphics, text, drawX, textY, textColor, false);
        }
        if (focused) {
            int caretX = drawX + FontRenderUtility.getStringWidth(text.substring(0, cursor));
            drawCaret(graphics, caretX, textY, fontH, accentColor);
        }
        Render2DUtility.popScissor(graphics);
    }

    private static void drawCaret(GuiGraphics graphics, int x, int textY, int fontH, int accentColor) {
        float wave = (float) (0.5 + 0.5 * Math.sin(System.currentTimeMillis() * 0.0065));
        int alpha = Math.round((0.28f + 0.72f * wave) * 235);
        int col = ColorUtility.withAlpha(ColorUtility.interpolate(0xFFFFFFFF, ColorUtility.setAlpha(accentColor, 255), 0.35f), alpha);
        KawaseBlur.drawRoundedSolid(graphics, x, textY - 1, 1, fontH + 1, 1, col);
    }

    public static boolean isCtrlDown() {
        long win = MinecraftWrapper.getWrapper().getWindow().handle();
        if (win == 0L) return false;
        return GLFW.glfwGetKey(win, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS
            || GLFW.glfwGetKey(win, GLFW.GLFW_KEY_RIGHT_CONTROL) == GLFW.GLFW_PRESS;
    }

    public static boolean isShiftDown() {
        long win = MinecraftWrapper.getWrapper().getWindow().handle();
        if (win == 0L) return false;
        return GLFW.glfwGetKey(win, GLFW.GLFW_KEY_LEFT_SHIFT) == GLFW.GLFW_PRESS
            || GLFW.glfwGetKey(win, GLFW.GLFW_KEY_RIGHT_SHIFT) == GLFW.GLFW_PRESS;
    }

    public static boolean isLeftMouseDown() {
        long win = MinecraftWrapper.getWrapper().getWindow().handle();
        if (win == 0L) return false;
        return GLFW.glfwGetMouseButton(win, GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
    }

    public static String getClipboard() {
        try {
            return MinecraftWrapper.getInstance().keyboardHandler.getClipboard();
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static void setClipboard(String s) {
        try {
            MinecraftWrapper.getInstance().keyboardHandler.setClipboard(s == null ? "" : s);
        } catch (Throwable ignored) {}
    }
}
