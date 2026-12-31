/**
 * Positions in the world. One block is 1 m; y is up.
 *
 * <ul>
 *   <li><b>Block</b> coordinates name one block ({@link
 *       io.github.mmolokii.strata.core.coord.BlockPos}).
 *   <li><b>Chunk</b> coordinates name a cube of 32³ blocks ({@link
 *       io.github.mmolokii.strata.core.coord.ChunkPos}).
 *   <li><b>Local</b> coordinates, 0 to 31, name a block within its chunk ({@link
 *       io.github.mmolokii.strata.core.coord.LocalIndex}).
 * </ul>
 */
@NullMarked
package io.github.mmolokii.strata.core.coord;

import org.jspecify.annotations.NullMarked;
