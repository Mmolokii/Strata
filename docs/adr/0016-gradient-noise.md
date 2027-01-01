# 0016. Write our own gradient noise instead of copying in a library

- **Status:** Accepted
- **Date:** 2027-01-01
- **Milestone:** M1 ([#19](https://github.com/Mmolokii/Strata/issues/19))

## Context

Terrain detail, ore placement and the placeholder world (#22) need smooth random fields in 2D and 3D. [ADR 0005](0005-deterministic-world-generation.md) requires them to be bit-identical on every machine. They also shouldn't show a grid: classic Perlin noise, built on squares and cubes, tends to line up with the axes, and a world of axis-aligned blocks would make that worse.

## Options considered

### OpenSimplex2

Public domain (CC0) and the model for this design. It isn't published as a package, so we'd copy one Java file in and own it from then on. It takes `double` coordinates but returns `float`. In 3D it checks two points of each grid, with a reach (squared) of 0.6. More than two points can be within that reach, and when we tried 0.6 in our version, our test found seams.

### FastNoiseLite

MIT licensed, with many noise types, fractals and domain warping. Its Java version is also a single file to copy in. Seeds are `int`, and coordinates are `float` unless the file is edited. We'd use a small part of a large file.

### Our own, on the same published ideas

About 150 lines we understand, using `double` throughout and keyed the same way as [our random streams](0009-random-streams.md). The risk is getting the maths wrong, so we checked it against a second, brute-force version.

## Decision

Three classes in `core` behind a small `Noise` interface, all returning -1 to 1:

- **`GradientNoise`:** random directions on a lattice, each fading out smoothly at a squared distance of 0.5. In 2D the lattice is equal triangles. In 3D it's two offset cubic grids, turned so that level slices don't line up with them. At this reach, the points we check are all that can matter, so there are no seams.
- **`FractalNoise`:** layers of it, each half as wide and half as strong as the last (fBm).
- **`WarpedNoise`:** any noise read at positions shifted by other noise (domain warping).

Noise is created with a seed, a stage name and coordinates, as `Rng` is. Samples use only basic arithmetic, which Java defines exactly. `StrictMath` builds the table of 2D directions once.

## Consequences

- No dependency, and nothing outside the repo can change a world. Any change to these classes needs a new `generatorVersion`; tests compare every bit of 60,000 values.
- On an Apple M4, one thread takes 190 million 2D or 67 million 3D samples per second of plain noise, and 14 or 5 million with 6 fractal layers ([measurements](../performance.md#noise)). A full chunk of 6-layer 3D noise would take about 7 ms, so bakes should sample 3D noise on a coarser grid, or only where it's needed.
- 2D noise isn't a slice of the 3D noise with the same key.
- Vertical slices of 3D noise line up with the lattice slightly more than level ones do. Players mostly see level ones.
- We'd know this was wrong if patterns showed in real terrain, or if noise dominated a bake profile.
