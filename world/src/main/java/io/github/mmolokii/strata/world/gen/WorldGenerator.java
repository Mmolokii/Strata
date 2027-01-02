package io.github.mmolokii.strata.world.gen;

import io.github.mmolokii.strata.core.chunk.Chunk;
import io.github.mmolokii.strata.core.coord.ChunkPos;

/**
 * Fills the chunks of one world.
 *
 * <p>The result depends only on the position and on the world's seed, generator version and
 * parameters. Several threads call it at once.
 */
@FunctionalInterface
public interface WorldGenerator {

    /** Makes the chunk at a position. Every call returns a new chunk, which the caller owns. */
    Chunk generate(ChunkPos position);
}
