package io.github.mmolokii.strata.core.coord;

/**
 * The position of a chunk, a cube of {@link #SIZE}³ blocks, always within the world range: {@link
 * #MIN} to {@link #MAX} on every axis.
 *
 * <p>Chunk 0 holds blocks 0 to 31 and chunk -1 holds blocks -32 to -1.
 */
public record ChunkPos(int x, int y, int z) {

    static final int SIZE_BITS = 5;

    /** Blocks along each edge of a chunk. */
    public static final int SIZE = 1 << SIZE_BITS;

    /** Blocks in a chunk. */
    public static final int VOLUME = SIZE * SIZE * SIZE;

    /** Lowest chunk coordinate on any axis: -32,768. */
    public static final int MIN = BlockPos.MIN >> SIZE_BITS;

    /** Highest chunk coordinate on any axis: 32,767. */
    public static final int MAX = BlockPos.MAX >> SIZE_BITS;

    /**
     * @throws IllegalArgumentException if a coordinate is outside the world range
     */
    public ChunkPos {
        checkRange(x, y, z);
    }

    /**
     * The chunk coordinate that holds a block coordinate, on any one axis. It rounds down, so block
     * -1 is in chunk -1, where {@code /} would give 0.
     */
    public static int fromBlock(int blockCoordinate) {
        return blockCoordinate >> SIZE_BITS;
    }

    /** The block at a {@link LocalIndex} in this chunk. */
    public BlockPos block(int localIndex) {
        if (localIndex < 0 || localIndex >= VOLUME) {
            throw new IllegalArgumentException(
                    "Local index must be 0 to " + (VOLUME - 1) + ": " + localIndex);
        }
        return new BlockPos(
                x * SIZE + LocalIndex.x(localIndex),
                y * SIZE + LocalIndex.y(localIndex),
                z * SIZE + LocalIndex.z(localIndex));
    }

    /** This position as one number; {@link #unpack} reverses it. */
    public long pack() {
        return PackedXyz.pack(x, y, z);
    }

    /**
     * Packs a position without creating one.
     *
     * @throws IllegalArgumentException if a coordinate is outside the world range
     */
    public static long pack(int x, int y, int z) {
        checkRange(x, y, z);
        return PackedXyz.pack(x, y, z);
    }

    /**
     * The position that {@link #pack} turned into {@code packed}.
     *
     * @throws IllegalArgumentException if {@code packed} isn't a chunk position
     */
    public static ChunkPos unpack(long packed) {
        return new ChunkPos(unpackX(packed), unpackY(packed), unpackZ(packed));
    }

    public static int unpackX(long packed) {
        return PackedXyz.x(packed);
    }

    public static int unpackY(long packed) {
        return PackedXyz.y(packed);
    }

    public static int unpackZ(long packed) {
        return PackedXyz.z(packed);
    }

    private static void checkRange(int x, int y, int z) {
        if (x < MIN || x > MAX || y < MIN || y > MAX || z < MIN || z > MAX) {
            throw new IllegalArgumentException(
                    "Chunk (" + x + ", " + y + ", " + z + ") is outside " + MIN + " to " + MAX);
        }
    }
}
