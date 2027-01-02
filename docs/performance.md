# Performance

Measured numbers only, each with the command that produced it.

## Method

- **Machine:** Apple M4 (10 cores), 16 GB, macOS 27.3.1, with other apps open. Chunk generation was measured on battery power.
- **Java:** Temurin 25.0.5.1.
- **Speed:** JMH 1.37, average time, 2 forks, each with 3 warm-up and 5 measured iterations of 200 ms (500 ms for chunk generation). The ± is JMH's 99.9% confidence interval.
- **Memory:** heap in use before and after creating 2,000 chunks (1,000,000 for uniform ones), divided by the count. Three runs gave the same numbers.

Benchmarks don't run on PRs or `main`, because shared runners are too noisy. To run them on GitHub anyway, start the [Benchmarks workflow](https://github.com/Mmolokii/Strata/actions/workflows/benchmarks.yml) by hand; the results appear on the run's page. Never mix those numbers with the ones here, which come from one known machine.

## Chunk storage

Measured 2027-01-01 for [ADR 0008](adr/0008-chunk-storage.md). Blocks are placed at random, and reads and writes go to random positions. 45 is every material in the game.

```bash
./gradlew :bench:jmh
```

```bash
./gradlew :bench:chunkMemory
```

| Different blocks | Bits per block | Memory per chunk (bytes) | Read (ns) | Write (ns) | Compact a chunk (µs) |
|---|---|---|---|---|---|
| 1 | 0 | 56 | 0.745 ± 0.016 | 0.403 ± 0.004 | < 0.001 |
| 2 | 1 | 4,168 | 0.802 ± 0.001 | 1.682 ± 0.071 | 122 ± 15 |
| 4 | 2 | 8,264 | 0.802 ± 0.002 | 2.050 ± 0.123 | 194 ± 22 |
| 16 | 4 | 16,480 | 0.804 ± 0.007 | 2.673 ± 0.176 | 217 ± 14 |
| 45 | 8 | 33,344 | 0.803 ± 0.001 | 4.260 ± 0.195 | 319 ± 7 |
| 300 | 16 | 65,584 | 0.504 ± 0.001 | 1.266 ± 0.024 | 246 ± 7 |
| Plain `char[]` | 16 | 65,552 | 0.264 ± 0.015 | 0.193 ± 0.010 | — |

Writes slow down as the palette grows, because each one searches it.

## Random streams

Measured 2027-01-01 for [ADR 0009](adr/0009-random-streams.md).

```bash
./gradlew :bench:jmh --args="RngBenchmark"
```

| Operation | Time (ns) |
|---|---|
| `nextLong()` | 2.156 ± 0.015 |
| `nextInt(45)` | 2.540 ± 0.022 |
| `nextDouble()` | 2.296 ± 0.024 |
| New stream for a 14-character stage and 2 coordinates, and its first number | 28.070 ± 0.388 |

## Noise

Measured 2027-01-01 for [ADR 0016](adr/0016-gradient-noise.md), on one thread. Fractal noise has 6 layers. Warped noise is that, shifted by 3-layer noise on each axis.

```bash
./gradlew :bench:jmh --args="NoiseBenchmark"
```

| Noise | 2D (million samples per second) | 3D (million samples per second) |
|---|---|---|
| Gradient | 189.9 ± 0.4 | 66.9 ± 1.6 |
| Fractal | 13.85 ± 0.08 | 4.96 ± 0.01 |
| Warped | 5.41 ± 0.02 | 2.20 ± 0.02 |

## Chunk generation

Measured 2027-01-02, with the placeholder generator (`NoiseWorldGenerator`, generator version 1).

```bash
./gradlew :bench:jmh --args="GenerationBenchmark"
```

One chunk, on one thread:

| Chunk | Time (µs) |
|---|---|
| All air (y = 96 to 127) | 57.0 ± 0.7 |
| Surface, above the sea (y = 0 to 31) | 244.5 ± 1.7 |
| Surface, below the sea (y = -32 to -1) | 415.2 ± 6.5 |
| All rock (y = -192 to -161) | 238.8 ± 1.6 |

512 chunks (256³ blocks around the origin) through `ChunkScheduler`, including starting and stopping its threads:

| Threads | Time (ms) | Chunks per second | Speed-up |
|---|---|---|---|
| 1 | 126.2 ± 0.9 | 4,056 | 1.0 |
| 2 | 64.2 ± 0.8 | 7,972 | 2.0 |
| 4 | 35.1 ± 0.8 | 14,603 | 3.6 |
| 8 | 26.6 ± 0.4 | 19,254 | 4.7 |

The M4 has 4 fast cores and 6 slower ones, so the gain drops off after 4 threads.

A second run gave 125.9, 64.5, 39.9 and 28.4 ms. The times for 4 and 8 threads were 14% and 7% slower because other apps use the same cores, so treat those as approximate.
