package io.github.mmolokii.strata.bench;

import io.github.mmolokii.strata.core.chunk.Chunk;
import io.github.mmolokii.strata.core.coord.ChunkPos;
import java.util.Arrays;
import java.util.SplittableRandom;
import java.util.function.Supplier;

/** Measures the heap one chunk uses, by keeping many alive. Run with {@code :bench:chunkMemory}. */
public final class ChunkMemory {

    private ChunkMemory() {}

    public static void main(String[] args) {
        SplittableRandom random = new SplittableRandom(17);
        System.out.println("different blocks | bits per block | bytes per chunk");
        for (int count : new int[] {1, 2, 4, 16, 45, 300}) {
            int bits = randomChunk(random, count).bitsPerBlock();
            long bytes =
                    bytesEach(count == 1 ? 1_000_000 : 2_000, () -> randomChunk(random, count));
            System.out.println(count + " | " + bits + " | " + bytes);
        }
        System.out.println(
                "plain array | 16 | " + bytesEach(2_000, () -> new char[ChunkPos.VOLUME]));
    }

    static Chunk randomChunk(SplittableRandom random, int differentBlocks) {
        Chunk chunk = new Chunk(0);
        if (differentBlocks > 1) {
            for (int i = 0; i < ChunkPos.VOLUME; i++) {
                // The first blocks are 0, 1, 2 and so on, so every one is present.
                chunk.set(i, i < differentBlocks ? i : random.nextInt(differentBlocks));
            }
        }
        return chunk;
    }

    private static long bytesEach(int count, Supplier<Object> create) {
        Object[] kept = new Object[count];
        long before = usedHeap();
        Arrays.setAll(kept, i -> create.get());
        long after = usedHeap();
        if (kept[count - 1] == null) {
            throw new AssertionError("The objects must stay reachable until after the measurement");
        }
        return Math.round((after - before) / (double) count);
    }

    private static long usedHeap() {
        Runtime runtime = Runtime.getRuntime();
        for (int i = 0; i < 3; i++) {
            System.gc();
        }
        return runtime.totalMemory() - runtime.freeMemory();
    }
}
