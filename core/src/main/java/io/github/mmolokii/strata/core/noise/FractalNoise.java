package io.github.mmolokii.strata.core.noise;

/**
 * Layers of {@link GradientNoise}, each with bumps half as wide and half as strong as the last: big
 * shapes with finer and finer detail. Also called fractal Brownian motion, or fBm.
 */
public final class FractalNoise implements Noise {

    private final GradientNoise[] layers;
    private final double frequency;

    /** Brings the sum of the layers back to -1 to 1. */
    private final double scale;

    /**
     * Noise for a key.
     *
     * @param seed the world seed
     * @param stage what the noise is for
     * @param size how wide the largest bumps are, in blocks
     * @param layers how many layers, from 1 to 30
     * @throws IllegalArgumentException if {@code size} isn't positive, or {@code layers} is out of
     *     range
     */
    public FractalNoise(long seed, String stage, double size, int layers) {
        if (!(size > 0) || layers < 1 || layers > 30) {
            throw new IllegalArgumentException(
                    "Size must be positive and layers 1 to 30: " + size + ", " + layers);
        }
        this.layers = new GradientNoise[layers];
        for (int i = 0; i < layers; i++) {
            this.layers[i] = new GradientNoise(seed, stage, i);
        }
        frequency = 1 / size;
        // 1 + 1/2 + 1/4 + ... adds up to 2 - 2/2^layers.
        scale = 1 / (2 - 2.0 / (1 << layers));
    }

    @Override
    public double at(double x, double z) {
        double sum = 0;
        double zoom = frequency;
        double strength = scale;
        for (GradientNoise layer : layers) {
            sum += strength * layer.at(x * zoom, z * zoom);
            zoom *= 2;
            strength /= 2;
        }
        return sum;
    }

    @Override
    public double at(double x, double y, double z) {
        double sum = 0;
        double zoom = frequency;
        double strength = scale;
        for (GradientNoise layer : layers) {
            sum += strength * layer.at(x * zoom, y * zoom, z * zoom);
            zoom *= 2;
            strength /= 2;
        }
        return sum;
    }
}
