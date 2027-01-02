package io.github.mmolokii.strata.world.gen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.mmolokii.strata.core.StrataVersion;
import io.github.mmolokii.strata.core.chunk.Chunk;
import io.github.mmolokii.strata.core.coord.ChunkPos;
import io.github.mmolokii.strata.world.jobs.ChunkScheduler;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** The same seed must give the same world on every machine and thread count (ADR 0005). */
@Timeout(value = 300, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
class DeterminismTest {

    private static final long[] SEEDS = {0, 42, -7_046_029_254_386_353_131L};

    /** Fixed here, so that changing the default doesn't look like a change to generation. */
    private static final WorldParameters PARAMETERS = new WorldParameters(96);

    private static final int MANY_THREADS = Math.max(4, Runtime.getRuntime().availableProcessors());

    @Test
    void seedsGiveTheApprovedWorldsOnAnyNumberOfThreads() throws Exception {
        List<String> worlds = new ArrayList<>();
        for (long seed : SEEDS) {
            String hash = hash(seed, 1);
            assertEquals(
                    hash,
                    hash(seed, MANY_THREADS),
                    "Seed " + seed + " gives another world on " + MANY_THREADS + " threads");
            worlds.add("seed " + seed + " relief " + PARAMETERS.relief() + " sha256 " + hash);
        }
        System.out.printf(
                "Generator %d on %s %s, 1 and %d threads:%n  %s%n",
                StrataVersion.GENERATOR_VERSION,
                System.getProperty("os.name"),
                System.getProperty("os.arch"),
                MANY_THREADS,
                String.join("\n  ", worlds));

        ApprovedWorlds approved =
                new ApprovedWorlds(
                        Path.of(System.getProperty("strata.worlds.dir", "")),
                        StrataVersion.GENERATOR_VERSION);
        if (Boolean.getBoolean("strata.worlds.approve")) {
            approved.approve(worlds);
        } else {
            approved.check(worlds);
        }
    }

    /** Every block of 8³ chunks (256³ blocks) around the origin, in a fixed order. */
    private static String hash(long seed, int threads) throws NoSuchAlgorithmException {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        WorldGenerator generator = new NoiseWorldGenerator(seed, PARAMETERS);
        try (ChunkScheduler scheduler = new ChunkScheduler(threads, generator::generate)) {
            List<CompletableFuture<Chunk>> chunks = new ArrayList<>();
            for (int y = -4; y < 4; y++) {
                for (int z = -4; z < 4; z++) {
                    for (int x = -4; x < 4; x++) {
                        chunks.add(scheduler.request(new ChunkPos(x, y, z)));
                    }
                }
            }
            ByteBuffer blocks = ByteBuffer.allocate(ChunkPos.VOLUME * Short.BYTES);
            for (CompletableFuture<Chunk> future : chunks) {
                Chunk chunk = future.join();
                blocks.clear();
                for (int i = 0; i < ChunkPos.VOLUME; i++) {
                    blocks.putShort((short) chunk.get(i));
                }
                digest.update(blocks.array());
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
