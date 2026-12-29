package io.github.mmolokii.strata.render.golden;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

class ImageComparisonTest {

    private static final int COLOR = 0xFF336699;

    static BufferedImage filled(int width, int height, int argb) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                image.setRGB(x, y, argb);
            }
        }
        return image;
    }

    @Test
    void identicalImagesMatch() {
        var result = ImageComparison.of(filled(4, 4, COLOR), filled(4, 4, COLOR));
        assertTrue(result.matches());
        assertEquals(0, result.maxChannelDelta());
    }

    @Test
    void differenceWithinToleranceMatches() {
        int delta = ImageComparison.CHANNEL_TOLERANCE;
        var result = ImageComparison.of(filled(4, 4, COLOR), filled(4, 4, COLOR + delta));
        assertTrue(result.matches());
        assertEquals(delta, result.maxChannelDelta());
    }

    @Test
    void onePixelOverToleranceFailsAndIsMarked() {
        BufferedImage actual = filled(4, 4, COLOR);
        actual.setRGB(2, 1, COLOR + ((ImageComparison.CHANNEL_TOLERANCE + 1) << 8));
        var result = ImageComparison.of(filled(4, 4, COLOR), actual);
        assertFalse(result.matches());
        assertEquals(1, result.differingPixels());
        assertEquals(0xFF00FF, result.diff().getRGB(2, 1) & 0xFFFFFF);
    }

    @Test
    void alphaCounts() {
        assertFalse(ImageComparison.of(filled(4, 4, COLOR), filled(4, 4, 0x80336699)).matches());
    }

    @Test
    void differentSizesFailAndTheDiffCoversBoth() {
        var result = ImageComparison.of(filled(4, 2, COLOR), filled(2, 4, COLOR));
        assertFalse(result.matches());
        assertEquals(12, result.differingPixels()); // 4x4 minus the 2x2 overlap
        assertEquals(4, result.diff().getWidth());
        assertEquals(4, result.diff().getHeight());
    }
}
