package io.github.mmolokii.strata.core.coord;

/**
 * A block's place within its chunk as one number, 0 to {@link ChunkPos#VOLUME} - 1.
 *
 * <p>x varies fastest, then z, then y, so each horizontal layer of a chunk is contiguous.
 */
public final class LocalIndex {

    private static final int MASK = ChunkPos.SIZE - 1;

    private LocalIndex() {}

    /**
     * The index of local coordinates.
     *
     * @throws IllegalArgumentException if a coordinate isn't 0 to 31
     */
    public static int of(int localX, int localY, int localZ) {
        if (((localX | localY | localZ) & ~MASK) != 0) {
            throw new IllegalArgumentException(
                    "Local coordinates must be 0 to "
                            + MASK
                            + ": ("
                            + localX
                            + ", "
                            + localY
                            + ", "
                            + localZ
                            + ")");
        }
        return localY << (2 * ChunkPos.SIZE_BITS) | localZ << ChunkPos.SIZE_BITS | localX;
    }

    /** The index, within its own chunk, of the block at these block coordinates. */
    public static int ofBlock(int x, int y, int z) {
        return of(x & MASK, y & MASK, z & MASK);
    }

    public static int x(int index) {
        return index & MASK;
    }

    public static int y(int index) {
        return index >> (2 * ChunkPos.SIZE_BITS) & MASK;
    }

    public static int z(int index) {
        return index >> ChunkPos.SIZE_BITS & MASK;
    }
}
