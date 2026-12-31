package io.github.mmolokii.strata.core.coord;

/**
 * The position of one block, always within the world range: {@link #MIN} to {@link #MAX} on every
 * axis.
 *
 * <p>Loops over many blocks can use the static methods, which work on plain numbers and allocate
 * nothing.
 */
public record BlockPos(int x, int y, int z) {

    /** Lowest coordinate on any axis: -1,048,576. */
    public static final int MIN = -(1 << (PackedXyz.BITS - 1));

    /** Highest coordinate on any axis: 1,048,575. */
    public static final int MAX = -MIN - 1;

    /**
     * @throws IllegalArgumentException if a coordinate is outside the world range
     */
    public BlockPos {
        checkRange(x, y, z);
    }

    /** The chunk this block is in. */
    public ChunkPos chunk() {
        return new ChunkPos(ChunkPos.fromBlock(x), ChunkPos.fromBlock(y), ChunkPos.fromBlock(z));
    }

    /** This block's {@link LocalIndex} within {@link #chunk}. */
    public int localIndex() {
        return LocalIndex.ofBlock(x, y, z);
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

    public static BlockPos unpack(long packed) {
        return new BlockPos(unpackX(packed), unpackY(packed), unpackZ(packed));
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
                    "Block (" + x + ", " + y + ", " + z + ") is outside " + MIN + " to " + MAX);
        }
    }
}
