package io.github.mmolokii.strata.world.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.mmolokii.strata.core.chunk.Chunk;
import io.github.mmolokii.strata.core.coord.ChunkPos;
import io.github.mmolokii.strata.core.material.Material;
import io.github.mmolokii.strata.core.material.MaterialCategory;
import io.github.mmolokii.strata.core.material.Materials;
import io.github.mmolokii.strata.core.noise.FractalNoise;
import io.github.mmolokii.strata.core.noise.Noise;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class NoiseWorldGeneratorTest {

    private static final WorldGenerator WORLD =
            new NoiseWorldGenerator(22, WorldParameters.DEFAULT);

    private static final Set<Material> OPEN = Set.of(Materials.AIR, Materials.WATER);

    private static int[] blocks(Chunk chunk) {
        int[] blocks = new int[ChunkPos.VOLUME];
        Arrays.setAll(blocks, chunk::get);
        return blocks;
    }

    /** Every block above one point of the map, from y = -128 up to 127. */
    private static List<Material> column(WorldGenerator world, int chunkX, int chunkZ) {
        List<Material> column = new ArrayList<>();
        for (int chunkY = -4; chunkY < 4; chunkY++) {
            Chunk chunk = world.generate(new ChunkPos(chunkX, chunkY, chunkZ));
            for (int y = 0; y < ChunkPos.SIZE; y++) {
                column.add(Materials.REGISTRY.byId(chunk.get(5, y, 9)));
            }
        }
        return column;
    }

    /** Rock, then soil, then water only below the sea, then air: across chunk borders too. */
    @Test
    void columnsAreLayeredFromRockToAir() {
        Set<Material> seen = new HashSet<>();
        for (int chunkX = -20; chunkX < 20; chunkX += 2) {
            for (int chunkZ = -20; chunkZ < 20; chunkZ += 2) {
                List<Material> column = column(WORLD, chunkX, chunkZ);
                seen.addAll(column);
                int surface = 0;
                while (!OPEN.contains(column.get(surface))) {
                    surface++;
                }
                int height = surface - 128;
                Material soil = height <= 2 ? Materials.SAND : Materials.LOAM;
                for (int i = 0; i < column.size(); i++) {
                    Material block = column.get(i);
                    if (i >= surface) {
                        assertEquals(i < 128 ? Materials.WATER : Materials.AIR, block);
                    } else if (i >= surface - 3) {
                        assertEquals(soil, block);
                    } else {
                        assertTrue(
                                block.category() == MaterialCategory.SEDIMENTARY
                                        || block.equals(Materials.GRANITE),
                                block.key());
                    }
                }
                assertEquals(Materials.GRANITE, column.getFirst());
            }
        }
        assertEquals(
                Set.of(
                        Materials.AIR,
                        Materials.WATER,
                        Materials.LOAM,
                        Materials.SAND,
                        Materials.SANDSTONE,
                        Materials.SHALE,
                        Materials.LIMESTONE,
                        Materials.SILTSTONE,
                        Materials.GRANITE),
                seen);
    }

    /** Fails if chunks overlap, leave gaps, swap axes or use the wrong seed. */
    @Test
    void theGroundFollowsTheNoiseAtEveryBlock() {
        Noise noise = new FractalNoise(22, "placeholder.height", 400, 5);
        for (int chunkX : new int[] {-9, -1, 0, 1, 14}) {
            for (int chunkZ : new int[] {-12, -1, 0, 7}) {
                int[] heights = heights(chunkX, chunkZ);
                for (int i = 0; i < heights.length; i++) {
                    int x = chunkX * ChunkPos.SIZE + i % ChunkPos.SIZE;
                    int z = chunkZ * ChunkPos.SIZE + i / ChunkPos.SIZE;
                    assertEquals(
                            (int) Math.floor(WorldParameters.DEFAULT.relief() * noise.at(x, z)),
                            heights[i],
                            x + ", " + z);
                }
            }
        }
    }

    /** The lowest open block of every column in a chunk, row by row. */
    private static int[] heights(int chunkX, int chunkZ) {
        int[] heights = new int[ChunkPos.SIZE * ChunkPos.SIZE];
        for (int chunkY = -4; chunkY < 4; chunkY++) {
            Chunk chunk = WORLD.generate(new ChunkPos(chunkX, chunkY, chunkZ));
            for (int y = 0; y < ChunkPos.SIZE; y++) {
                for (int i = 0; i < heights.length; i++) {
                    int block = chunk.get(i % ChunkPos.SIZE, y, i / ChunkPos.SIZE);
                    if (!OPEN.contains(Materials.REGISTRY.byId(block))) {
                        heights[i] = chunkY * ChunkPos.SIZE + y + 1;
                    }
                }
            }
        }
        return heights;
    }

    @Test
    void theSameInputsGiveTheSameChunk() {
        ChunkPos position = new ChunkPos(3, 0, -7);
        Chunk first = WORLD.generate(position);
        assertNotSame(first, WORLD.generate(position));
        int[] expected = blocks(first);
        assertTrue(
                Arrays.equals(
                        expected,
                        blocks(
                                new NoiseWorldGenerator(22, WorldParameters.DEFAULT)
                                        .generate(position))));
    }

    @Test
    void theSeedAndReliefChangeTheWorld() {
        List<Material> column = column(WORLD, 3, -7);
        assertNotEquals(
                column, column(new NoiseWorldGenerator(23, WorldParameters.DEFAULT), 3, -7));
        assertNotEquals(
                column, column(new NoiseWorldGenerator(22, new WorldParameters(200)), 3, -7));
    }

    @Test
    void noReliefIsFlatAtSeaLevel() {
        WorldGenerator flat = new NoiseWorldGenerator(22, new WorldParameters(0));
        for (int chunk = -3; chunk < 3; chunk++) {
            List<Material> column = column(flat, chunk, chunk);
            assertEquals(Materials.SAND, column.get(127));
            assertEquals(Materials.AIR, column.get(128));
        }
    }

    @Test
    void theCornersOfTheWorldWork() {
        for (int x : new int[] {ChunkPos.MIN, ChunkPos.MAX}) {
            for (int z : new int[] {ChunkPos.MIN, ChunkPos.MAX}) {
                Chunk sky = WORLD.generate(new ChunkPos(x, ChunkPos.MAX, z));
                Chunk deep = WORLD.generate(new ChunkPos(x, ChunkPos.MIN, z));
                assertEquals(Materials.AIR.id(), sky.get(0));
                assertEquals(0, sky.bitsPerBlock());
                assertEquals(Materials.GRANITE.id(), deep.get(0));
                assertEquals(0, deep.bitsPerBlock());
            }
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, WorldParameters.MAX_RELIEF + 1})
    void reliefOutOfRangeIsRefused(int relief) {
        assertThrows(IllegalArgumentException.class, () -> new WorldParameters(relief));
    }
}
