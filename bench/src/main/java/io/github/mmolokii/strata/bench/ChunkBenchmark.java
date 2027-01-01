package io.github.mmolokii.strata.bench;

import io.github.mmolokii.strata.core.chunk.Chunk;
import io.github.mmolokii.strata.core.coord.ChunkPos;
import java.util.SplittableRandom;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OperationsPerInvocation;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/** Reads and writes at random positions in a {@link Chunk}. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Fork(2)
@Warmup(iterations = 3, time = 200, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 5, time = 200, timeUnit = TimeUnit.MILLISECONDS)
public class ChunkBenchmark {

    private static final int OPERATIONS = 4096;

    /** 0, 1, 2, 4, 8 and 16 bits per block. 45 is every material. */
    @Param({"1", "2", "4", "16", "45", "300"})
    public int differentBlocks;

    private final int[] positions = new int[OPERATIONS];
    private final int[] blocks = new int[OPERATIONS];
    private Chunk chunk = new Chunk(0);

    @Setup
    public void fill() {
        SplittableRandom random = new SplittableRandom(17);
        chunk = ChunkMemory.randomChunk(random, differentBlocks);
        for (int i = 0; i < OPERATIONS; i++) {
            positions[i] = random.nextInt(ChunkPos.VOLUME);
            blocks[i] = random.nextInt(differentBlocks);
        }
    }

    @Benchmark
    @OperationsPerInvocation(OPERATIONS)
    public int get() {
        int sum = 0;
        for (int position : positions) {
            sum += chunk.get(position);
        }
        return sum;
    }

    @Benchmark
    @OperationsPerInvocation(OPERATIONS)
    public Chunk set() {
        for (int i = 0; i < OPERATIONS; i++) {
            chunk.set(positions[i], blocks[i]);
        }
        return chunk;
    }

    /** One whole chunk. */
    @Benchmark
    public Chunk compact() {
        chunk.compact();
        return chunk;
    }
}
