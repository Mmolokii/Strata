package io.github.mmolokii.strata.bench;

import io.github.mmolokii.strata.core.chunk.Chunk;
import io.github.mmolokii.strata.core.coord.ChunkPos;
import io.github.mmolokii.strata.world.gen.NoiseWorldGenerator;
import io.github.mmolokii.strata.world.gen.WorldGenerator;
import io.github.mmolokii.strata.world.gen.WorldParameters;
import io.github.mmolokii.strata.world.jobs.ChunkScheduler;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/** Makes whole chunks with {@link NoiseWorldGenerator}. */
@BenchmarkMode(Mode.AverageTime)
@Fork(2)
@Warmup(iterations = 3, time = 500, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 5, time = 500, timeUnit = TimeUnit.MILLISECONDS)
public class GenerationBenchmark {

    private static final WorldGenerator WORLD =
            new NoiseWorldGenerator(24, WorldParameters.DEFAULT);

    /** Steps through an 8 × 8 square of chunks at one height. */
    @State(Scope.Thread)
    public static class OneChunk {

        /** 3 is all air, 0 and -1 hold the surface, and -6 is all rock. */
        @Param({"3", "0", "-1", "-6"})
        public int chunkY;

        private int next;

        ChunkPos position() {
            next = (next + 1) % 64;
            return new ChunkPos(next % 8, chunkY, next / 8);
        }
    }

    @Benchmark
    @OutputTimeUnit(TimeUnit.MICROSECONDS)
    public Chunk oneChunk(OneChunk state) {
        return WORLD.generate(state.position());
    }

    /** How many threads the scheduler gets. */
    @State(Scope.Benchmark)
    public static class Workers {

        @Param({"1", "2", "4", "8"})
        public int threads;
    }

    /** 8³ chunks around the origin through the scheduler, with its threads started and stopped. */
    @Benchmark
    @OutputTimeUnit(TimeUnit.MILLISECONDS)
    public List<Chunk> region(Workers state) {
        try (ChunkScheduler scheduler = new ChunkScheduler(state.threads, WORLD::generate)) {
            List<CompletableFuture<Chunk>> requests = new ArrayList<>();
            for (int x = -4; x < 4; x++) {
                for (int y = -4; y < 4; y++) {
                    for (int z = -4; z < 4; z++) {
                        requests.add(scheduler.request(new ChunkPos(x, y, z)));
                    }
                }
            }
            return requests.stream().map(CompletableFuture::join).toList();
        }
    }
}
