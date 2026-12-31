package io.github.mmolokii.strata.core.coord;

/**
 * Three signed 21-bit coordinates in one {@code long}: x in bits 42 to 62, y in 21 to 41, z in 0 to
 * 20. Bit 63 is always 0.
 */
final class PackedXyz {

    static final int BITS = 21;

    private static final long MASK = (1L << BITS) - 1;

    /** Moves a field's top bit to bit 63, so shifting back down extends its sign. */
    private static final int UNUSED_BITS = Long.SIZE - BITS;

    private PackedXyz() {}

    /** Each coordinate must fit in 21 signed bits; the callers check that. */
    static long pack(int x, int y, int z) {
        return (x & MASK) << (2 * BITS) | (y & MASK) << BITS | (z & MASK);
    }

    static int x(long packed) {
        return (int) (packed << (UNUSED_BITS - 2 * BITS) >> UNUSED_BITS);
    }

    static int y(long packed) {
        return (int) (packed << (UNUSED_BITS - BITS) >> UNUSED_BITS);
    }

    static int z(long packed) {
        return (int) (packed << UNUSED_BITS >> UNUSED_BITS);
    }
}
