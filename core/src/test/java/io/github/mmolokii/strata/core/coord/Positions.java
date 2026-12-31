package io.github.mmolokii.strata.core.coord;

import java.util.SplittableRandom;

/** Runs a property over many positions: every combination of edge values, then random ones. */
final class Positions {

    private static final int RANDOM_POSITIONS = 200_000;

    /** Fixed, so a failure happens again on the next run. */
    private static final long SEED = 15;

    interface Property {
        void check(int x, int y, int z);
    }

    private Positions() {}

    static void forAll(int min, int max, int[] edges, Property property) {
        for (int x : edges) {
            for (int y : edges) {
                for (int z : edges) {
                    property.check(x, y, z);
                }
            }
        }
        SplittableRandom random = new SplittableRandom(SEED);
        for (int i = 0; i < RANDOM_POSITIONS; i++) {
            property.check(
                    random.nextInt(min, max + 1),
                    random.nextInt(min, max + 1),
                    random.nextInt(min, max + 1));
        }
    }

    /** Checks {@code property} for blocks, with edges around 0, chunk borders and the range. */
    static void forAllBlocks(Property property) {
        int[] edges = {
            BlockPos.MIN,
            BlockPos.MIN + 1,
            BlockPos.MIN + 31,
            BlockPos.MIN + 32,
            -65,
            -64,
            -33,
            -32,
            -31,
            -1,
            0,
            1,
            31,
            32,
            33,
            63,
            64,
            BlockPos.MAX - 32,
            BlockPos.MAX - 31,
            BlockPos.MAX - 1,
            BlockPos.MAX
        };
        forAll(BlockPos.MIN, BlockPos.MAX, edges, property);
    }

    static void forAllChunks(Property property) {
        int[] edges = {
            ChunkPos.MIN, ChunkPos.MIN + 1, -2, -1, 0, 1, 2, ChunkPos.MAX - 1, ChunkPos.MAX
        };
        forAll(ChunkPos.MIN, ChunkPos.MAX, edges, property);
    }
}
