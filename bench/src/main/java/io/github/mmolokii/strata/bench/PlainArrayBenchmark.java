package io.github.mmolokii.strata.bench;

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
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/**
 * Reads and writes at random positions in a plain array, to compare with {@link ChunkBenchmark}.
 */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Fork(2)
@Warmup(iterations = 3, time = 200, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 5, time = 200, timeUnit = TimeUnit.MILLISECONDS)
public class PlainArrayBenchmark {

    private static final int OPERATIONS = 4096;

    private final int[] positions = new int[OPERATIONS];
    private final char[] array = new char[ChunkPos.VOLUME];

    @Setup
    public void fill() {
        SplittableRandom random = new SplittableRandom(17);
        for (int i = 0; i < OPERATIONS; i++) {
            positions[i] = random.nextInt(ChunkPos.VOLUME);
        }
    }

    @Benchmark
    @OperationsPerInvocation(OPERATIONS)
    public int get() {
        int sum = 0;
        for (int position : positions) {
            sum += array[position];
        }
        return sum;
    }

    @Benchmark
    @OperationsPerInvocation(OPERATIONS)
    public char[] set() {
        for (int position : positions) {
            array[position] = (char) position;
        }
        return array;
    }
}
