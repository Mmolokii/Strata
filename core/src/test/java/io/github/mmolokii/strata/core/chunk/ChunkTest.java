package io.github.mmolokii.strata.core.chunk;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.github.mmolokii.strata.core.coord.ChunkPos;
import io.github.mmolokii.strata.core.coord.LocalIndex;
import java.util.Arrays;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ChunkTest {

    private static final int VOLUME = ChunkPos.VOLUME;

    /** Fixed, so a failure happens again on the next run. */
    private static final long SEED = 17;

    /** The property: whatever is done to a chunk, it reads like a plain array. */
    @ParameterizedTest
    @ValueSource(ints = {1, 2, 3, 4, 5, 16, 17, 45, 256, 257, 5_000})
    void behavesLikeAPlainArray(int differentBlocks) {
        SplittableRandom random = new SplittableRandom(SEED + differentBlocks);
        int[] blocks =
                random.ints(0, Chunk.MAX_BLOCK + 1).distinct().limit(differentBlocks).toArray();
        int[] model = new int[VOLUME];
        Arrays.fill(model, blocks[0]);
        Chunk chunk = new Chunk(blocks[0]);

        for (int step = 0; step < 200_000; step++) {
            int index = random.nextInt(VOLUME);
            assertEquals(model[index], chunk.get(index));
            int block = blocks[random.nextInt(differentBlocks)];
            chunk.set(index, block);
            model[index] = block;
            assertEquals(block, chunk.get(index));
            if (step % 20_000 == 0) {
                assertArrayEquals(model, contents(chunk));
                chunk.compact();
                assertArrayEquals(model, contents(chunk));
            }
        }
        assertArrayEquals(model, contents(chunk));
    }

    @ParameterizedTest
    @CsvSource({
        "1, 0",
        "2, 1",
        "3, 2",
        "4, 2",
        "5, 4",
        "16, 4",
        "17, 8",
        "256, 8",
        "257, 16",
        "32768, 16"
    })
    void usesTheFewestBitsThatFit(int differentBlocks, int bits) {
        Chunk chunk = withDifferentBlocks(differentBlocks);
        assertEquals(bits, chunk.bitsPerBlock());
        chunk.compact();
        assertEquals(bits, chunk.bitsPerBlock());
        for (int i = 0; i < VOLUME; i++) {
            assertEquals(i % differentBlocks, chunk.get(i));
        }
    }

    @Test
    void storesTheLargestBlockAtEveryWidth() {
        for (int differentBlocks : new int[] {1, 2, 4, 16, 256, 257}) {
            Chunk chunk = withDifferentBlocks(differentBlocks);
            chunk.set(VOLUME - 1, Chunk.MAX_BLOCK);
            assertEquals(Chunk.MAX_BLOCK, chunk.get(VOLUME - 1));
            assertEquals(Chunk.MAX_BLOCK, new Chunk(Chunk.MAX_BLOCK).get(0));
        }
    }

    @Test
    void writingTheSameBlockKeepsAChunkUniform() {
        Chunk chunk = new Chunk(7);
        chunk.set(123, 7);
        assertEquals(0, chunk.bitsPerBlock());
        assertEquals(7, chunk.get(123));
    }

    @Test
    void changingOneUniformChunkLeavesOthersAlone() {
        Chunk changed = new Chunk(0);
        Chunk other = new Chunk(0);
        changed.set(0, 5);
        assertEquals(0, other.get(0));
    }

    @Test
    void compactingForgetsBlocksThatAreGone() {
        Chunk chunk = withDifferentBlocks(300);
        for (int i = 0; i < VOLUME; i++) {
            chunk.set(i, i % 2);
        }
        assertEquals(16, chunk.bitsPerBlock());
        chunk.compact();
        assertEquals(1, chunk.bitsPerBlock());

        for (int i = 0; i < VOLUME; i++) {
            chunk.set(i, 9);
        }
        chunk.compact();
        assertEquals(0, chunk.bitsPerBlock());
        assertEquals(9, chunk.get(VOLUME - 1));
    }

    @Test
    void localCoordinatesMatchTheLocalIndex() {
        Chunk chunk = new Chunk(0);
        chunk.set(1, 2, 3, 42);
        assertEquals(42, chunk.get(1, 2, 3));
        assertEquals(42, chunk.get(LocalIndex.of(1, 2, 3)));
        assertEquals(0, chunk.get(3, 2, 1));
    }

    @Test
    void refusesPositionsAndBlocksOutOfRange() {
        Chunk chunk = withDifferentBlocks(2);
        for (int index : new int[] {-1, VOLUME}) {
            assertThrows(IndexOutOfBoundsException.class, () -> chunk.get(index));
            assertThrows(IndexOutOfBoundsException.class, () -> chunk.set(index, 0));
        }
        assertThrows(IllegalArgumentException.class, () -> chunk.get(32, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> chunk.set(0, -1, 0, 0));
        for (int block : new int[] {-1, Chunk.MAX_BLOCK + 1}) {
            assertThrows(IllegalArgumentException.class, () -> chunk.set(0, block));
            assertThrows(IllegalArgumentException.class, () -> new Chunk(block));
        }
    }

    /** Blocks 0, 1, 2 and so on, repeating. */
    private static Chunk withDifferentBlocks(int count) {
        Chunk chunk = new Chunk(0);
        for (int i = 0; i < VOLUME; i++) {
            chunk.set(i, i % count);
        }
        return chunk;
    }

    private static int[] contents(Chunk chunk) {
        int[] blocks = new int[VOLUME];
        Arrays.setAll(blocks, chunk::get);
        return blocks;
    }
}
