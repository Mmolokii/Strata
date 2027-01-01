package io.github.mmolokii.strata.bench;

import io.github.mmolokii.strata.core.random.Rng;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/** The cost of a random number, and of making a stream for a key. */
@State(Scope.Thread)
@BenchmarkMode(Mode.AverageTime)
@OutputTimeUnit(TimeUnit.NANOSECONDS)
@Fork(2)
@Warmup(iterations = 3, time = 200, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 5, time = 200, timeUnit = TimeUnit.MILLISECONDS)
public class RngBenchmark {

    private final Rng rng = Rng.of(18, "benchmark");
    private long x;

    @Benchmark
    public long nextLong() {
        return rng.nextLong();
    }

    @Benchmark
    public int nextInt() {
        return rng.nextInt(45);
    }

    @Benchmark
    public double nextDouble() {
        return rng.nextDouble();
    }

    /** A new stream for each cell, and its first number. */
    @Benchmark
    public long streamPerCell() {
        return Rng.of(18, "terrain.detail", x++, 7).nextLong();
    }
}
