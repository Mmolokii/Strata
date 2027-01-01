package io.github.mmolokii.strata.core.random;

/**
 * A stream of random numbers that depends only on a world seed and a key (ADR 0009).
 *
 * <pre>{@code
 * Rng rng = Rng.of(seed, "ore.gold", chunk.x(), chunk.y(), chunk.z());
 * }</pre>
 *
 * <p>The same seed and key give the same numbers on every machine, whichever thread asks and
 * whatever other streams have done. Changing anything here changes every world, so it needs a new
 * {@code generatorVersion}.
 *
 * <p>Not thread-safe, and not for secrets: make a stream where it's needed and don't share it.
 */
public final class Rng {

    /** 2⁶⁴ divided by the golden ratio, as SplitMix64 uses. */
    private static final long GOLDEN = 0x9E3779B97F4A7C15L;

    private long s0;
    private long s1;
    private long s2;
    private long s3;

    /** Starts xoshiro256++ the way its authors recommend: with four outputs of SplitMix64. */
    Rng(long start) {
        s0 = mix(start += GOLDEN);
        s1 = mix(start += GOLDEN);
        s2 = mix(start += GOLDEN);
        s3 = mix(start += GOLDEN);
    }

    /**
     * The stream for a key.
     *
     * @param seed the world seed
     * @param stage what the numbers are for, such as {@code "plates.drift"}; renaming it changes
     *     the world
     * @param coordinates which one of them, such as an epoch, a cell or a chunk's coordinates
     */
    public static Rng of(long seed, String stage, long... coordinates) {
        long hash = absorb(seed, stage.length());
        for (int i = 0; i < stage.length(); i++) {
            hash = absorb(hash, stage.charAt(i));
        }
        for (long coordinate : coordinates) {
            hash = absorb(hash, coordinate);
        }
        return new Rng(hash);
    }

    /** Any {@code long}, each equally likely. */
    public long nextLong() {
        // xoshiro256++ 1.0 by David Blackman and Sebastiano Vigna, which is in the public domain.
        long result = Long.rotateLeft(s0 + s3, 23) + s0;
        long t = s1 << 17;
        s2 ^= s0;
        s3 ^= s1;
        s1 ^= s2;
        s0 ^= s3;
        s2 ^= t;
        s3 = Long.rotateLeft(s3, 45);
        return result;
    }

    /**
     * A whole number from 0 to {@code bound - 1}, each equally likely.
     *
     * @throws IllegalArgumentException if {@code bound} isn't positive
     */
    public int nextInt(int bound) {
        if (bound <= 0) {
            throw new IllegalArgumentException("Bound must be positive, not " + bound);
        }
        // Lemire's method: scale 32 random bits to the range, and retry the few values that would
        // make some results likelier than others.
        long scaled = (nextLong() >>> 32) * bound;
        if ((scaled & 0xFFFFFFFFL) < bound) {
            long uneven = (1L << 32) % bound;
            while ((scaled & 0xFFFFFFFFL) < uneven) {
                scaled = (nextLong() >>> 32) * bound;
            }
        }
        return (int) (scaled >>> 32);
    }

    /** A number from 0 (included) to 1 (excluded), in steps of 2⁻⁵³. */
    public double nextDouble() {
        return (nextLong() >>> 11) * 0x1.0p-53;
    }

    /** Adds one part of a key to a hash. Different parts always give different results. */
    private static long absorb(long hash, long part) {
        return mix((hash ^ part) + GOLDEN);
    }

    /** SplitMix64's output step: flipping any input bit flips about half the output bits. */
    private static long mix(long z) {
        z = (z ^ z >>> 30) * 0xBF58476D1CE4E5B9L;
        z = (z ^ z >>> 27) * 0x94D049BB133111EBL;
        return z ^ z >>> 31;
    }
}
