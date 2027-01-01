package io.github.mmolokii.strata.core.random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.ByteBuffer;
import java.util.HashSet;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.function.IntSupplier;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class RngTest {

    /**
     * The JDK has both algorithms this is built from, SplitMix64 (as SplittableRandom) and
     * xoshiro256++, so it can check ours.
     */
    @ParameterizedTest
    @ValueSource(longs = {0, 1, -1, 42, Long.MIN_VALUE, Long.MAX_VALUE})
    void matchesTheJdksXoshiro(long start) {
        SplittableRandom splitMix = new SplittableRandom(start);
        ByteBuffer state = ByteBuffer.allocate(32);
        for (int i = 0; i < 4; i++) {
            state.putLong(splitMix.nextLong());
        }
        RandomGenerator jdk = RandomGeneratorFactory.of("Xoshiro256PlusPlus").create(state.array());

        Rng rng = new Rng(start);
        for (int i = 0; i < 10_000; i++) {
            assertEquals(jdk.nextLong(), rng.nextLong());
        }
    }

    /** If this fails, every world changes. Undo the change, or bump generatorVersion. */
    @Test
    void valuesNeverChange() {
        assertArrayEquals(
                new long[] {
                    0x84F09BF307C1073AL,
                    0xC82FFB597CEEE51BL,
                    0xADF96905C5DF4417L,
                    0xE9D9A8489D042C93L
                },
                first4(Rng.of(0, "")));
        assertArrayEquals(
                new long[] {
                    0x40422038FDCEF01CL,
                    0x92CE92F1C063FB05L,
                    0x41E5CE9D53EF03D5L,
                    0x1F48592370B62744L
                },
                first4(Rng.of(42, "plates.drift", 3)));
        assertArrayEquals(
                new long[] {
                    0x01202BAB7907F080L,
                    0xA0F9D2C09A8EB5C3L,
                    0xA951EF908C23D18FL,
                    0x33C39DBEFAE7463AL
                },
                first4(Rng.of(-1, "ore.gold", -12, 0, 7)));
        assertArrayEquals(
                new long[] {
                    0x53B5D77F726DE1CCL,
                    0xFC5031B50D16B62EL,
                    0xF80BEAAA53202D63L,
                    0xF7E0628BC67FF12DL
                },
                first4(Rng.of(Long.MIN_VALUE, "chunk", -32768, 1, 32767)));
        Rng ints = Rng.of(42, "golden.int");
        assertArrayEquals(
                new int[] {281, 754, 729, 43},
                IntStream.generate(() -> ints.nextInt(1000)).limit(4).toArray());
        assertEquals(0x1.83baa5af3701fp-1, Rng.of(42, "golden.double").nextDouble());
    }

    @Test
    void theSameKeyRepeatsAndEveryPartOfItMatters() {
        assertArrayEquals(first4(Rng.of(7, "a", 1, 2)), first4(Rng.of(7, "a", 1, 2)));

        Set<Long> firsts = new HashSet<>();
        Rng[] different = {
            Rng.of(7, "a", 1, 2),
            Rng.of(8, "a", 1, 2),
            Rng.of(7, "b", 1, 2),
            Rng.of(7, "a", 2, 1),
            Rng.of(7, "a", 1),
            Rng.of(7, "a", 1, 2, 0),
            Rng.of(7, "a", -1, 2),
            Rng.of(7, "", 'a', 1, 2),
            Rng.of(7, "a\u0001", 2),
            Rng.of(7, "")
        };
        for (Rng rng : different) {
            assertTrue(firsts.add(rng.nextLong()));
        }
    }

    @Test
    void readingOneStreamDoesNotDisturbAnother() {
        Rng a = Rng.of(7, "a");
        Rng b = Rng.of(7, "b");
        for (long expected : first4(Rng.of(7, "a"))) {
            b.nextLong();
            assertEquals(expected, a.nextLong());
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 10, 45, 64, 1000})
    void wholeNumbersAreUniform(int bound) {
        Rng rng = Rng.of(18, "uniform", bound);
        assertUniform(bound, () -> rng.nextInt(bound));
    }

    /**
     * 2³² isn't a multiple of this bound, and without the retry one result in three would come up 2
     * times for every 3 of the others.
     */
    @Test
    void largeBoundsAreNotBiased() {
        Rng rng = Rng.of(18, "bias");
        assertUniform(3, () -> rng.nextInt(3 << 29) % 3);
    }

    @Test
    void fractionsAreUniformAndBelowOne() {
        Rng rng = Rng.of(18, "fractions");
        assertUniform(
                100,
                () -> {
                    double value = rng.nextDouble();
                    assertTrue(value >= 0 && value < 1);
                    return (int) (value * 100);
                });
    }

    /**
     * Generation often takes one number per cell, so neighbours' first numbers must look random.
     */
    @Test
    void firstNumbersOfNeighbouringStreamsAreUniform() {
        int[] cell = {0};
        assertUniform(64, () -> Rng.of(18, "cell", cell[0] % 1000, cell[0]++ / 1000).nextInt(64));
        int[] seed = {0};
        assertUniform(64, () -> Rng.of(seed[0]++, "seed").nextInt(64));
    }

    /** Pairs of neighbours are spread evenly too, so one cell says nothing about the next. */
    @Test
    void neighbouringStreamsAreIndependent() {
        int[] x = {0};
        assertUniform(
                256,
                () -> {
                    int left = Rng.of(18, "pair", x[0]++).nextInt(16);
                    return left * 16 + Rng.of(18, "pair", x[0]).nextInt(16);
                });
    }

    /** Changing any one bit of the seed or a coordinate changes about half of the output. */
    @Test
    void everyKeyBitAffectsTheOutput() {
        for (int bit = 0; bit < Long.SIZE; bit++) {
            long flip = 1L << bit;
            int bySeed = 0;
            int byCoordinate = 0;
            for (int i = 0; i < 1_000; i++) {
                long original = Rng.of(i, "bits", i).nextLong();
                bySeed += Long.bitCount(original ^ Rng.of(i ^ flip, "bits", i).nextLong());
                byCoordinate += Long.bitCount(original ^ Rng.of(i, "bits", i ^ flip).nextLong());
            }
            assertEquals(32, bySeed / 1_000.0, 1, "seed bit " + bit);
            assertEquals(32, byCoordinate / 1_000.0, 1, "coordinate bit " + bit);
        }
    }

    @Test
    void refusesBoundsBelowOne() {
        assertThrows(IllegalArgumentException.class, () -> Rng.of(1, "a").nextInt(0));
        assertThrows(IllegalArgumentException.class, () -> Rng.of(1, "a").nextInt(-5));
    }

    /**
     * A chi-squared test. The limit is 5 standard deviations above what a fair source averages; the
     * keys are fixed, so a pass never turns into a failure by chance.
     */
    private static void assertUniform(int results, IntSupplier source) {
        int samples = 1_000_000;
        int[] counts = new int[results];
        for (int i = 0; i < samples; i++) {
            counts[source.getAsInt()]++;
        }
        double expected = (double) samples / results;
        double chiSquared = 0;
        for (int count : counts) {
            chiSquared += (count - expected) * (count - expected) / expected;
        }
        int freedom = results - 1;
        double limit = freedom + 5 * Math.sqrt(2.0 * freedom);
        assertTrue(chiSquared <= limit, "chi-squared " + chiSquared + ", limit " + limit);
    }

    private static long[] first4(Rng rng) {
        return LongStream.generate(rng::nextLong).limit(4).toArray();
    }
}
