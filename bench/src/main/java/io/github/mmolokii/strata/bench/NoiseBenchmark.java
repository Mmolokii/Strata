package io.github.mmolokii.strata.bench;

import io.github.mmolokii.strata.core.noise.FractalNoise;
import io.github.mmolokii.strata.core.noise.GradientNoise;
import io.github.mmolokii.strata.core.noise.Noise;
import io.github.mmolokii.strata.core.noise.WarpedNoise;
import java.util.concurrent.TimeUnit;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/** Noise samples per microsecond, which is millions per second, on one thread. */
@State(Scope.Thread)
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.MICROSECONDS)
@Fork(2)
@Warmup(iterations = 3, time = 200, timeUnit = TimeUnit.MILLISECONDS)
@Measurement(iterations = 5, time = 200, timeUnit = TimeUnit.MILLISECONDS)
public class NoiseBenchmark {

    /** Fractal noise has 6 layers; warped noise is that, shifted by 3-layer noise on each axis. */
    @Param({"gradient", "fractal", "warped"})
    public String kind = "";

    private Noise noise = new GradientNoise(19, "gradient");
    private double x;

    @Setup
    public void create() {
        Noise fractal = new FractalNoise(19, "fractal", 100, 6);
        noise =
                switch (kind) {
                    case "gradient" -> new GradientNoise(19, "gradient");
                    case "fractal" -> fractal;
                    case "warped" ->
                            new WarpedNoise(
                                    fractal,
                                    new FractalNoise(19, "warp.x", 100, 3),
                                    new FractalNoise(19, "warp.y", 100, 3),
                                    new FractalNoise(19, "warp.z", 100, 3),
                                    60);
                    default -> throw new IllegalArgumentException(kind);
                };
    }

    @Benchmark
    public double in2d() {
        x += 0.73;
        return noise.at(x, 0.37 * x);
    }

    @Benchmark
    public double in3d() {
        x += 0.73;
        return noise.at(x, 0.61 * x, 0.37 * x);
    }
}
