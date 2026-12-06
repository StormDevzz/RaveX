package ravex.utility.render;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ColorUtilityTest {

    @Test
    void toRGBA_packsChannelsInOrder() {
        int color = ColorUtility.toRGBA(0x12, 0x34, 0x56, 0x78);
        assertEquals(0x78, ColorUtility.getAlpha(color));
        assertEquals(0x12, ColorUtility.getRed(color));
        assertEquals(0x34, ColorUtility.getGreen(color));
        assertEquals(0x56, ColorUtility.getBlue(color));
    }

    @Test
    void toRGB_defaultsAlphaTo255() {
        int color = ColorUtility.toRGB(1, 2, 3);
        assertEquals(255, ColorUtility.getAlpha(color));
        assertEquals(1, ColorUtility.getRed(color));
        assertEquals(2, ColorUtility.getGreen(color));
        assertEquals(3, ColorUtility.getBlue(color));
    }

    @Test
    void setAlpha_replacesOnlyAlpha() {
        int color = ColorUtility.toRGBA(10, 20, 30, 40);
        int updated = ColorUtility.setAlpha(color, 200);
        assertEquals(200, ColorUtility.getAlpha(updated));
        assertEquals(10, ColorUtility.getRed(updated));
        assertEquals(20, ColorUtility.getGreen(updated));
        assertEquals(30, ColorUtility.getBlue(updated));
    }

    @Test
    void interpolate_clampsAndBlends() {
        int black = ColorUtility.toRGB(0, 0, 0);
        int white = ColorUtility.toRGB(255, 255, 255);

        assertEquals(black, ColorUtility.interpolate(black, white, 0f));
        assertEquals(white, ColorUtility.interpolate(black, white, 1f));
        assertEquals(127, ColorUtility.getRed(ColorUtility.interpolate(black, white, 0.5f)));
        // t outside [0,1] is clamped
        assertEquals(black, ColorUtility.interpolate(black, white, -5f));
        assertEquals(white, ColorUtility.interpolate(black, white, 5f));
    }

    @Test
    void applyAlpha_scalesExistingAlpha() {
        int color = ColorUtility.toRGBA(100, 100, 100, 200);
        assertEquals(100, ColorUtility.getAlpha(ColorUtility.applyAlpha(color, 0.5f)));
        assertEquals(0, ColorUtility.getAlpha(ColorUtility.applyAlpha(color, 0f)));
        assertEquals(255, ColorUtility.getAlpha(ColorUtility.applyAlpha(color, 2f)));
    }
}