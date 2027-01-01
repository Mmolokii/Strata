package io.github.mmolokii.strata.core.noise;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class NoiseTest {

    /** Fixed, so a failure happens again on the next run. */
    private static final long SEED = 19;

    private static final Noise GRADIENT = new GradientNoise(SEED, "gradient");
    private static final Noise FRACTAL = new FractalNoise(SEED, "fractal", 100, 6);
    private static final Noise WARPED =
            new WarpedNoise(
                    FRACTAL,
                    new FractalNoise(SEED, "warp.x", 100, 3),
                    new FractalNoise(SEED, "warp.y", 100, 3),
                    new FractalNoise(SEED, "warp.z", 100, 3),
                    60);
    private static final List<Noise> ALL = List.of(GRADIENT, FRACTAL, WARPED);

    /**
     * Compares every bit of 20,000 values. If this fails, every world changes. Undo the change, or
     * bump generatorVersion.
     */
    @Test
    void valuesNeverChange() {
        assertEquals(0xB3193B09C1C6B53EL, hash(GRADIENT));
        assertEquals(0x4717D251C686A560L, hash(FRACTAL));
        assertEquals(0x42696F158E1570E7L, hash(WARPED));
        assertEquals(0.23633417875660231, GRADIENT.at(12.5, -7.25));
        assertEquals(-0.3481055125641129, GRADIENT.at(12.5, 3, -7.25));
    }

    @Test
    void staysInRangeAndUsesMostOfIt() {
        for (Noise noise : ALL) {
            SplittableRandom random = new SplittableRandom(SEED);
            double largest2d = 0;
            double largest3d = 0;
            double sum = 0;
            int samples = 300_000;
            for (int i = 0; i < samples; i++) {
                double x = random.nextDouble(-1e5, 1e5);
                double y = random.nextDouble(-1e3, 1e3);
                double z = random.nextDouble(-1e5, 1e5);
                double flat = noise.at(x, z);
                double solid = noise.at(x, y, z);
                largest2d = Math.max(largest2d, Math.abs(flat));
                largest3d = Math.max(largest3d, Math.abs(solid));
                sum += flat + solid;
            }
            assertTrue(largest2d <= 1 && largest3d <= 1, largest2d + ", " + largest3d);
            assertTrue(largest2d > 0.7 && largest3d > 0.7, largest2d + ", " + largest3d);
            assertEquals(0, sum / (2 * samples), 0.01);
        }
    }

    /**
     * Walks in tiny steps: a seam in the noise, or a crease in its slope, shows as a sharp bend.
     */
    @Test
    void hasNoSeamsOrCreases() {
        double step = 1e-3;
        for (int dimensions = 2; dimensions <= 3; dimensions++) {
            double before = 0;
            double here = 0;
            for (int i = 0; i < 1_000_000; i++) {
                double t = i * step;
                double next =
                        dimensions == 2
                                ? GRADIENT.at(t, 0.37 * t)
                                : GRADIENT.at(t, 0.61 * t, 0.37 * t);
                if (i > 1) {
                    assertEquals(0, next - 2 * here + before, 1e-4, dimensions + "D at " + t);
                }
                before = here;
                here = next;
            }
        }
    }

    /** Neighbouring lattice points must get unrelated directions, or the noise shows stripes. */
    @Test
    void neighbouringDirectionsAreIndependent() {
        int[][] steps = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {1, 1, 0}, {1, 0, 1}};
        for (int[] step : steps) {
            int[] counts = new int[144];
            for (int i = -50; i < 50; i++) {
                for (int j = -50; j < 50; j++) {
                    for (int k = -50; k < 50; k++) {
                        int here = GradientNoise.pick(SEED, i, j, k, 12);
                        int next =
                                GradientNoise.pick(SEED, i + step[0], j + step[1], k + step[2], 12);
                        counts[here * 12 + next]++;
                    }
                }
            }
            double expected = 1_000_000 / 144.0;
            double chiSquared = 0;
            for (int count : counts) {
                chiSquared += (count - expected) * (count - expected) / expected;
            }
            // 143 on average for a fair source; this is 5 standard deviations more.
            assertTrue(chiSquared < 143 + 5 * Math.sqrt(2 * 143), "chi-squared " + chiSquared);
        }
    }

    @Test
    void everyPartOfTheKeyMatters() {
        double value = new GradientNoise(1, "a", 2).at(0.3, 0.4);
        assertEquals(value, new GradientNoise(1, "a", 2).at(0.3, 0.4));
        assertNotEquals(value, new GradientNoise(2, "a", 2).at(0.3, 0.4));
        assertNotEquals(value, new GradientNoise(1, "b", 2).at(0.3, 0.4));
        assertNotEquals(value, new GradientNoise(1, "a", 3).at(0.3, 0.4));
    }

    @Test
    void fractalNoiseAddsLayersHalfAsWideAndHalfAsStrong() {
        Noise big = new GradientNoise(SEED, "layers", 0);
        Noise small = new GradientNoise(SEED, "layers", 1);
        Noise one = new FractalNoise(SEED, "layers", 50, 1);
        Noise two = new FractalNoise(SEED, "layers", 50, 2);

        assertEquals(big.at(0.2, 0.6), one.at(10, 30), 1e-12);
        assertEquals(big.at(0.2, 0.4, 0.6), one.at(10, 20, 30), 1e-12);
        assertEquals((2 * big.at(0.2, 0.6) + small.at(0.4, 1.2)) / 3, two.at(10, 30), 1e-12);
        assertEquals(
                (2 * big.at(0.2, 0.4, 0.6) + small.at(0.4, 0.8, 1.2)) / 3,
                two.at(10, 20, 30),
                1e-12);
    }

    @Test
    void fractalNoiseRefusesBadSettings() {
        for (double size : new double[] {0, -1, Double.NaN}) {
            assertThrows(
                    IllegalArgumentException.class, () -> new FractalNoise(SEED, "a", size, 1));
        }
        for (int layers : new int[] {0, 31}) {
            assertThrows(
                    IllegalArgumentException.class, () -> new FractalNoise(SEED, "a", 10, layers));
        }
    }

    @Test
    void warpingReadsTheBaseAtAShiftedPosition() {
        Noise warped =
                new WarpedNoise(FRACTAL, constant(0.5), constant(-0.25), constant(0.125), 40);
        assertEquals(FRACTAL.at(10 + 20, 30 + 5), warped.at(10, 30));
        assertEquals(FRACTAL.at(10 + 20, 7 - 10, 30 + 5), warped.at(10, 7, 30));
    }

    private static Noise constant(double value) {
        return new Noise() {
            @Override
            public double at(double x, double z) {
                return value;
            }

            @Override
            public double at(double x, double y, double z) {
                return value;
            }
        };
    }

    private static long hash(Noise noise) {
        SplittableRandom random = new SplittableRandom(SEED);
        long hash = 0;
        for (int i = 0; i < 10_000; i++) {
            double x = random.nextDouble(-1e4, 1e4);
            double y = random.nextDouble(-1e4, 1e4);
            double z = random.nextDouble(-1e4, 1e4);
            hash = hash * 31 + Double.doubleToLongBits(noise.at(x, z));
            hash = hash * 31 + Double.doubleToLongBits(noise.at(x, y, z));
        }
        return hash;
    }
}
