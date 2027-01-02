# Strata design

_Version 1, written in M0 (2026-12-01). Almost everything here is **(planned)**: the code is still the July 2026 skeleton. Sections are updated in the PR that builds them._

## 1. Goals and non-goals

**Goals**
- Grow each world by simulating its geological history, so that terrain, rivers, rock layers, caves and ores are coherent and explainable.
- Let players explore that world at 1 m voxel resolution, and later build, prospect and survive in it, alone or together.
- Same seed, same world, on every machine ([ADR 0005](docs/adr/0005-deterministic-world-generation.md)).
- Measured performance: every number in the docs comes from a run, with the machine spec.

**Non-goals (until v1.0)**
- Infinite worlds ([ADR 0004](docs/adr/0004-finite-continent-two-scale-generation.md)).
- Physically exact geology. The model is a plausible, explainable simplification, with references in `docs/geology.md` (M3).
- Mobile, consoles or the web.
- A modding API.

## 2. Modules

```
core ◀── geology ◀── world ◀── server ◀──┐
  ▲                                      app
  ├── protocol ◀── client ◀──────────────┘
  └── render ◀──── client
atlas ──▶ geology, world          bench ──▶ headless modules
```

| Module | Owns | Must not depend on |
|---|---|---|
| `core` | Math, coordinates, materials and blocks, chunk storage, deterministic RNG and noise | Anything else in the repo; LWJGL |
| `geology` | The deep-time simulation and the continent model | LWJGL, `world`, client modules |
| `world` | Voxel bake, chunk jobs, world metadata and saves | LWJGL, client modules |
| `server` | Authoritative world, tick loop, players, edits | LWJGL, client modules |
| `protocol` | Messages and the `Transport` interface | LWJGL, server-side modules |
| `render` | Vulkan: device, swapchain, memory, meshing, pipelines | Server-side modules |
| `client` | Window, input, camera, UI, connection | Server-side modules |
| `atlas` | CLI image output of the simulation | LWJGL |
| `app` | Launcher: integrated server + client | — |
| `bench` | JMH benchmarks of the other modules; ships nothing | — |

The "must not depend on" column is enforced by the build ([ADR 0006](docs/adr/0006-build-and-quality-gates.md)): `checkModuleBoundaries`, part of `./gradlew check`, reads each module's compile and runtime classpaths, including what other modules bring in. The rules are in [ModuleBoundaries.kt](build-logic/src/main/kotlin/strata/build/ModuleBoundaries.kt); change them and this table together. Test classpaths aren't checked.

## 3. The life of a world (planned)

1. **Create.** `(seed, generatorVersion, parameters)` defines the world. The server runs the deep-time simulation once and caches the continent model next to the world save.
2. **Simulate deep time** (`geology`). On a coarse grid (planned 1024², 16 m cells), for each epoch:
   1. move plates and classify boundaries (convergent, divergent, transform);
   2. apply uplift and subsidence; place intrusions and volcanoes;
   3. classify each cell's environment (deep sea, shelf, shore, river, swamp, desert, mountain) and deposit layers;
   4. deform layers (folds near convergent boundaries, fault offsets);
   5. erode: stream-power fluvial erosion with an implicit solver, thermal erosion; route flow, fill lakes, move sediment into new layers;
   6. append a snapshot to the history log.
3. **Bake** (`world`). A 32³ chunk at chunk coordinates `c` is a pure function of the continent model, the seed and `c`: interpolate layer boundaries from surrounding cells, add detail noise, carve rivers, lakes and caves, place ores, apply player edits if any are stored.
4. **Serve** (`server`). Each tick (20 TPS) the server works out which chunks each player needs, schedules bakes on a worker pool, and sends finished chunks as `protocol` messages.
5. **Draw** (`client`, `render`). The client hands chunk data to the renderer, which meshes on worker threads, uploads, culls and draws.

## 4. Data formats

| Data | Format | Decided in |
|---|---|---|
| Chunk storage | 32³ cubic chunk, palette of blocks plus a bit-packed index array | [ADR 0008](docs/adr/0008-chunk-storage.md) |
| Layer stack | Packed per-cell arrays: rock id, top elevation, age, deformation flags; capped depth with thin layers merged | ADR 0010 (M3) |
| Continent model cache | Versioned binary file keyed by `(seed, generatorVersion, parameters)` | M4 |
| World metadata | A few lines of text: format version, seed, generator version, parameters, created-at, checksum | [World file](#world-file) |
| Edits | Region files of changed chunks | Phase 3 (M14) |
| Network messages | Versioned binary messages | ADR 0014 (M12) |

### World file

`WorldFile` in `world.save` writes and reads the metadata that defines a world:

```
strata-world 1
seed=-42
generatorVersion=1
relief=96
createdAt=2027-01-02T10:20:30Z
checksum=<CRC-32 of the lines above>
```

- The first line is the file format's version. Its shape never changes, so any Strata can tell that a file is from another version.
- The checksum is there because one wrong digit in the seed would quietly open a different world.
- Reading refuses a damaged file, another format version or another generator version. The message says why, and the file isn't touched.
- Creating a world never replaces an existing file, even a broken one.

### Coordinates

One block is 1 m and y is up. The types are in `core`'s `coord` package.

- **World range:** every axis runs from -1,048,576 to 1,048,575 (±2²⁰ blocks), far beyond the 16 km continent and its ocean. `BlockPos` and `ChunkPos` refuse anything outside it, so a position that exists can always be packed.
- **Chunks** round down: chunk 0 holds blocks 0 to 31 and chunk -1 holds -32 to -1.
- **Local index:** a block's place in its chunk is `y·1024 + z·32 + x`, so each horizontal layer is contiguous.
- **Packed positions:** 21 signed bits per axis in one `long`: x in bits 42 to 62, y in 21 to 41, z in 0 to 20. Tests pin the layout.

### Materials

A block is one material, stored as its id. `Materials` in `core` defines all 45, each with a permanent id, a permanent key such as `strata:sandstone`, a category, hardness, density, porosity and a display colour. Air is 0, so an empty chunk is all zeros. Ids run from 0 with no gaps, so looking one up is an array read. [docs/materials.md](docs/materials.md) lists the values and where each comes from.

### Chunks

`Chunk` in `core` keeps a palette of the different blocks it holds, and a 0, 1, 2, 4 or 8-bit index per position. Above 256 different blocks it stores 16-bit blocks directly. A uniform chunk takes 56 bytes, against 64 KiB for a plain array ([measurements](docs/performance.md#chunk-storage)). The width grows by itself; `compact()` shrinks it. Chunks aren't thread-safe. Why: [ADR 0008](docs/adr/0008-chunk-storage.md).

## 5. Threading (planned)

| Thread | Work |
|---|---|
| Main thread | GLFW events and window (required on macOS: `-XstartOnFirstThread`), frame submission |
| Server tick thread | Fixed 20 TPS loop: player tracking, edits, scheduling |
| Chunk workers | Chunk bakes, nearest to the player first (`ChunkScheduler`) |
| Simulation pool | Parallel simulation stages (`ForkJoinPool`) |
| Meshing pool | Chunk meshing on the client |
| Virtual threads | I/O: saves, network (Phase 3) |

### Generators

A `WorldGenerator` in `world.gen` turns a chunk position into a chunk. `NoiseWorldGenerator` stands in until the geology exists: hills, sea and beaches from noise, with soil over five folded rock layers. Sea level is y = 0.

### Chunk jobs

`ChunkScheduler` in `world` bakes chunks on its own worker threads. `request(position)` returns a future, `moveTo(chunk)` re-sorts the queue around the player, and cancelling a future drops its job. It has its own queue because Java's thread pools can't re-sort theirs when the player moves.

Scheduling decides when a chunk is baked, never what is in it. That holds because **jobs share no mutable state**:

- The bake function gets only a position. Anything else it reads (seed, noise, continent model) is fixed before the first job starts.
- Each job fills its own new `Chunk`, and nothing else touches that until the job is done.
- Random numbers come from a stream keyed by the chunk, never from one shared between jobs.

A test bakes the same chunks in different orders on 1, 2 and all threads and compares hashes.

## 6. Determinism rules

Summarised from [ADR 0005](docs/adr/0005-deterministic-world-generation.md): derived random streams only; `StrictMath` for transcendental functions in generation; no unordered iteration that affects results; parallel stages write disjoint outputs; golden world hashes checked on macOS and Linux at 1 and N threads; any output change bumps `generatorVersion`.

`determinismTest` in `world` hashes every block of a fixed region for three seeds, through `ChunkScheduler` on 1 and many threads, and compares them with `testdata/worlds/generator-<version>.txt`. CI runs it on macOS and Linux. Changed worlds fail it until the generator version is bumped and its new hashes are approved ([how](CONTRIBUTING.md#world-hashes)).

`./gradlew check` fails if `core`, `geology` or `world.gen` calls unseeded randomness, the clock or an inexact `Math` function. New generation code in `world` goes in `world.gen`, or the check won't see it.

Random numbers come from `Rng.of(seed, "stage.name", coordinates...)` in `core`. Each key has its own stream, so adding one never changes another. Renaming a stage changes the world. Why: [ADR 0009](docs/adr/0009-random-streams.md).

Smooth fields come from `GradientNoise`, `FractalNoise` and `WarpedNoise` in `core`, keyed the same way. All return -1 to 1. Why: [ADR 0016](docs/adr/0016-gradient-noise.md).

## 7. Failure modes (planned)

| Failure | Behaviour |
|---|---|
| No Vulkan device or driver | A clear error naming the missing driver and how to install it; `atlas` still works headless |
| Validation layer error (debug, CI) | Logged with the object names; fails golden-image tests |
| Swapchain out of date (resize, minimise) | Recreate the swapchain; skip frames while minimised |
| Continent cache from another generator version | Ignored and regenerated, with a log line |
| World metadata is corrupt, or from another format or generator version | Refuse to load with a clear message; never overwrite it |
