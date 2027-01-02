package io.github.mmolokii.strata.world.gen;

import io.github.mmolokii.strata.core.chunk.Chunk;
import io.github.mmolokii.strata.core.coord.ChunkPos;
import io.github.mmolokii.strata.core.coord.LocalIndex;
import io.github.mmolokii.strata.core.material.Material;
import io.github.mmolokii.strata.core.material.Materials;
import io.github.mmolokii.strata.core.noise.FractalNoise;
import io.github.mmolokii.strata.core.noise.Noise;

/**
 * Rolling hills and sea made from noise, with a little soil over gently folded layers of rock.
 * Stands in until the simulated geology exists.
 *
 * <p>Any change to what this makes needs a new {@code StrataVersion.GENERATOR_VERSION}.
 */
public final class NoiseWorldGenerator implements WorldGenerator {

    /** Water fills every open block below this height. */
    public static final int SEA_LEVEL = 0;

    /** Ground up to this high above the sea is beach. */
    private static final int BEACH = 2;

    private static final int SOIL_DEPTH = 3;

    /** How far folding moves a rock layer up or down, at most. */
    private static final int FOLD = 40;

    private final Noise height;
    private final Noise fold;
    private final int relief;

    public NoiseWorldGenerator(long seed, WorldParameters parameters) {
        height = new FractalNoise(seed, "placeholder.height", 400, 5);
        fold = new FractalNoise(seed, "placeholder.fold", 600, 2);
        relief = parameters.relief();
    }

    @Override
    public Chunk generate(ChunkPos position) {
        Chunk chunk = new Chunk(Materials.AIR.id());
        int bottom = position.y() * ChunkPos.SIZE;
        for (int z = 0; z < ChunkPos.SIZE; z++) {
            for (int x = 0; x < ChunkPos.SIZE; x++) {
                int blockX = position.x() * ChunkPos.SIZE + x;
                int blockZ = position.z() * ChunkPos.SIZE + z;
                // The lowest open block.
                int surface = (int) Math.floor(relief * height.at(blockX, blockZ));
                int folded = (int) Math.floor(FOLD * fold.at(blockX, blockZ));
                int top = Math.min(ChunkPos.SIZE, Math.max(surface, SEA_LEVEL) - bottom);
                for (int y = 0; y < top; y++) {
                    Material material = materialAt(bottom + y, surface, folded);
                    chunk.set(LocalIndex.of(x, y, z), material.id());
                }
            }
        }
        chunk.compact();
        return chunk;
    }

    private static Material materialAt(int y, int surface, int folded) {
        if (y >= surface) {
            return Materials.WATER;
        }
        if (y >= surface - SOIL_DEPTH) {
            return surface <= SEA_LEVEL + BEACH ? Materials.SAND : Materials.LOAM;
        }
        return rockAt(y - folded);
    }

    /** The layers before folding, youngest at the top. */
    private static Material rockAt(int y) {
        if (y >= 16) {
            return Materials.SANDSTONE;
        }
        if (y >= 4) {
            return Materials.SHALE;
        }
        if (y >= -16) {
            return Materials.LIMESTONE;
        }
        if (y >= -40) {
            return Materials.SILTSTONE;
        }
        return Materials.GRANITE;
    }
}
