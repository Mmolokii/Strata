package io.github.mmolokii.strata.render.golden;

import java.awt.image.BufferedImage;

/**
 * The result of comparing two images pixel by pixel.
 *
 * @param differingPixels pixels with a channel more than {@link #CHANNEL_TOLERANCE} apart, or that
 *     only one image has
 * @param maxChannelDelta the largest difference in any channel, where the images overlap
 * @param diff the expected image dimmed, with differing pixels in magenta
 */
record ImageComparison(
        boolean sameSize, int differingPixels, int maxChannelDelta, BufferedImage diff) {

    /** Largest per-channel difference that still counts as the same pixel (ADR 0015). */
    static final int CHANNEL_TOLERANCE = 2;

    private static final int MAGENTA = 0xFF00FF;

    static ImageComparison of(BufferedImage expected, BufferedImage actual) {
        int width = Math.max(expected.getWidth(), actual.getWidth());
        int height = Math.max(expected.getHeight(), actual.getHeight());
        BufferedImage diff = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        int differing = 0;
        int maxDelta = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (!contains(expected, x, y) || !contains(actual, x, y)) {
                    differing++;
                    diff.setRGB(x, y, MAGENTA);
                    continue;
                }
                int argb = expected.getRGB(x, y);
                int delta = channelDelta(argb, actual.getRGB(x, y));
                maxDelta = Math.max(maxDelta, delta);
                if (delta > CHANNEL_TOLERANCE) {
                    differing++;
                    diff.setRGB(x, y, MAGENTA);
                } else {
                    int sum = (argb >>> 16 & 0xFF) + (argb >>> 8 & 0xFF) + (argb & 0xFF);
                    int grey = sum / 12; // a quarter of the average
                    diff.setRGB(x, y, grey << 16 | grey << 8 | grey);
                }
            }
        }
        boolean sameSize =
                expected.getWidth() == actual.getWidth()
                        && expected.getHeight() == actual.getHeight();
        return new ImageComparison(sameSize, differing, maxDelta, diff);
    }

    boolean matches() {
        return sameSize && differingPixels == 0;
    }

    String summary() {
        return String.format(
                "%s%d pixels differ by more than %d; largest channel difference %d",
                sameSize ? "" : "the sizes differ; ",
                differingPixels,
                CHANNEL_TOLERANCE,
                maxChannelDelta);
    }

    private static boolean contains(BufferedImage image, int x, int y) {
        return x < image.getWidth() && y < image.getHeight();
    }

    private static int channelDelta(int a, int b) {
        int delta = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            delta = Math.max(delta, Math.abs((a >>> shift & 0xFF) - (b >>> shift & 0xFF)));
        }
        return delta;
    }
}
