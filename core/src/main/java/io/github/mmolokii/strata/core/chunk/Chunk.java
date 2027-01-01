package io.github.mmolokii.strata.core.chunk;

import io.github.mmolokii.strata.core.coord.ChunkPos;
import io.github.mmolokii.strata.core.coord.LocalIndex;
import java.util.Objects;

/**
 * The blocks of one 32³ chunk, stored compactly (ADR 0008).
 *
 * <p>A block is a number from 0 to {@link #MAX_BLOCK}: its material's id. The chunk keeps a palette
 * of the blocks it holds, and for each position only an index into that palette, using 0, 1, 2, 4
 * or 8 bits. With more than 256 different blocks it drops the palette and stores each block in 16
 * bits. A chunk of one block needs no index array at all.
 *
 * <p>Not thread-safe: while one thread writes, no other may read or write.
 */
public final class Chunk {

    public static final int MAX_BLOCK = 0xFFFF;

    /** At this width the array holds blocks themselves, and the palette is unused. */
    private static final int DIRECT_BITS = 16;

    /** Shared by all uniform chunks. Never written: a chunk gets its own array when it widens. */
    private static final long[] UNIFORM = new long[1];

    private static final char[] NO_PALETTE = new char[0];

    /** 0, 1, 2, 4, 8 or 16. Powers of two, so no entry crosses from one long to the next. */
    private int bits;

    private char[] palette;
    private int paletteSize;
    private long[] words;

    /**
     * A chunk filled with {@code block}.
     *
     * @throws IllegalArgumentException if {@code block} is out of range
     */
    public Chunk(int block) {
        palette = new char[] {checkBlock(block)};
        paletteSize = 1;
        words = UNIFORM;
    }

    /**
     * The block at a {@link LocalIndex}.
     *
     * @throws IndexOutOfBoundsException if the index isn't inside a chunk
     */
    public int get(int index) {
        int entry = read(words, bits, Objects.checkIndex(index, ChunkPos.VOLUME));
        return bits == DIRECT_BITS ? entry : palette[entry];
    }

    /**
     * The block at local coordinates.
     *
     * @throws IllegalArgumentException if a coordinate isn't 0 to 31
     */
    public int get(int localX, int localY, int localZ) {
        return get(LocalIndex.of(localX, localY, localZ));
    }

    /**
     * Replaces the block at a {@link LocalIndex}.
     *
     * @throws IndexOutOfBoundsException if the index isn't inside a chunk
     * @throws IllegalArgumentException if {@code block} is out of range
     */
    public void set(int index, int block) {
        Objects.checkIndex(index, ChunkPos.VOLUME);
        int entry = entryFor(checkBlock(block));
        if (bits != 0) {
            write(words, bits, index, entry);
        }
    }

    /**
     * Replaces the block at local coordinates.
     *
     * @throws IllegalArgumentException if a coordinate isn't 0 to 31, or {@code block} is out of
     *     range
     */
    public void set(int localX, int localY, int localZ, int block) {
        set(LocalIndex.of(localX, localY, localZ), block);
    }

    /**
     * Forgets blocks the chunk no longer holds and stores the rest as narrowly as possible. Chunks
     * with the same blocks are stored identically afterwards, whatever order they were written in.
     *
     * <p>Visits every block, so call it after a batch of changes, not after each one.
     */
    public void compact() {
        if (bits == 0) {
            return;
        }
        Chunk compacted = new Chunk(get(0));
        for (int i = 1; i < ChunkPos.VOLUME; i++) {
            compacted.set(i, get(i));
        }
        bits = compacted.bits;
        palette = compacted.palette;
        paletteSize = compacted.paletteSize;
        words = compacted.words;
    }

    /** How many bits each block takes: 0 when the chunk is stored as a single block. */
    public int bitsPerBlock() {
        return bits;
    }

    /** What to store for {@code block}, widening the chunk if its palette is full. */
    private int entryFor(char block) {
        if (bits == DIRECT_BITS) {
            return block;
        }
        for (int i = 0; i < paletteSize; i++) {
            if (palette[i] == block) {
                return i;
            }
        }
        if (paletteSize == palette.length) {
            widen();
            if (bits == DIRECT_BITS) {
                return block;
            }
        }
        palette[paletteSize] = block;
        return paletteSize++;
    }

    private void widen() {
        int newBits = bits == 0 ? 1 : bits * 2;
        boolean direct = newBits == DIRECT_BITS;
        long[] newWords = new long[ChunkPos.VOLUME * newBits / Long.SIZE];
        for (int i = 0; i < ChunkPos.VOLUME; i++) {
            int entry = read(words, bits, i);
            write(newWords, newBits, i, direct ? palette[entry] : entry);
        }
        char[] newPalette = direct ? NO_PALETTE : new char[1 << newBits];
        if (direct) {
            paletteSize = 0;
        } else {
            System.arraycopy(palette, 0, newPalette, 0, paletteSize);
        }
        bits = newBits;
        words = newWords;
        palette = newPalette;
    }

    /** With 0 bits the mask is 0, so this reads entry 0 without a special case. */
    private static int read(long[] words, int bits, int index) {
        int bit = index * bits;
        return (int) (words[bit / Long.SIZE] >>> bit & mask(bits));
    }

    private static void write(long[] words, int bits, int index, int entry) {
        int bit = index * bits;
        int word = bit / Long.SIZE;
        words[word] = (words[word] & ~(mask(bits) << bit)) | ((long) entry << bit);
    }

    private static long mask(int bits) {
        return (1L << bits) - 1;
    }

    private static char checkBlock(int block) {
        if (block < 0 || block > MAX_BLOCK) {
            throw new IllegalArgumentException(
                    "Block must be 0 to " + MAX_BLOCK + ", not " + block);
        }
        return (char) block;
    }
}
