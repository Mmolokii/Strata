package io.github.mmolokii.strata.render.spike;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import org.junit.jupiter.api.Test;

class OffscreenTriangleSpikeTest {

    private static BufferedImage filled(int argb) {
        BufferedImage image = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 4; x++) {
                image.setRGB(x, y, argb);
            }
        }
        return image;
    }

    @Test
    void identicalImagesMatch() {
        var result = OffscreenTriangleSpike.compare(filled(0xFF336699), filled(0xFF336699));
        assertTrue(result.matches());
        assertEquals(0, result.maxChannelDelta());
    }

    @Test
    void differenceWithinToleranceMatches() {
        int delta = OffscreenTriangleSpike.CHANNEL_TOLERANCE;
        var result = OffscreenTriangleSpike.compare(filled(0xFF336699), filled(0xFF336699 + delta));
        assertTrue(result.matches());
        assertEquals(delta, result.maxChannelDelta());
    }

    @Test
    void onePixelOverToleranceFails() {
        BufferedImage actual = filled(0xFF336699);
        actual.setRGB(2, 1, 0xFF336699 + ((OffscreenTriangleSpike.CHANNEL_TOLERANCE + 1) << 8));
        var result = OffscreenTriangleSpike.compare(filled(0xFF336699), actual);
        assertFalse(result.matches());
        assertEquals(1, result.differingPixels());
        assertNotNull(result.diff());
        assertEquals(0xFF00FF, result.diff().getRGB(2, 1) & 0xFFFFFF);
    }

    @Test
    void alphaCounts() {
        assertFalse(
                OffscreenTriangleSpike.compare(filled(0xFF336699), filled(0x80336699)).matches());
    }

    @Test
    void differentSizesFail() {
        var result =
                OffscreenTriangleSpike.compare(
                        filled(0), new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB));
        assertFalse(result.matches());
        assertNull(result.diff());
    }
}
