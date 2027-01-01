# Architecture decision records

One file per decision: `NNNN-short-title.md`, from [0000-template.md](0000-template.md). An accepted ADR's decision is never edited; a new ADR supersedes it.

## Numbering

Numbers are assigned in order. Before taking a number, check the reserved list. A plan or issue that cites an ADR that hasn't been written yet reserves its number here, in the same PR.

## Reserved

| Number | For | Milestone |
|---|---|---|
| 0010 | The deep-time simulation model: grid, epochs, plates, layer stacks | M3 |
| 0011 | Fluvial erosion solver (implicit stream-power) and lake filling | M4 |
| 0012 | Renderer architecture: frame graph, memory allocation, descriptors, pipelines | M7 |
| 0013 | Original texture and art pipeline | M10 |
| 0014 | Network transport and protocol (Netty vs NIO, message schema) | M12 |

## Index

| ADR | Decision | Status |
|---|---|---|
| [0001](0001-java-and-lwjgl.md) | Java 25 and LWJGL 3, with no engine framework | Accepted |
| [0002](0002-vulkan-via-lwjgl.md) | Vulkan through LWJGL, behind a small renderer interface | Accepted |
| [0003](0003-integrated-server-from-day-one.md) | Client/server split from day one; single-player runs an integrated server | Accepted |
| [0004](0004-finite-continent-two-scale-generation.md) | A finite continent at two scales: simulated coarse model, voxels baked on demand | Accepted |
| [0005](0005-deterministic-world-generation.md) | Deterministic world generation, enforced by cross-OS hash tests | Accepted |
| [0006](0006-build-and-quality-gates.md) | Gradle multi-module build with convention plugins and enforced quality gates | Accepted |
| [0007](0007-macos-vulkan-driver-and-feature-baseline.md) | macOS: develop on MoltenVK, test KosmicKrisp, code to the feature set both share | Accepted |
| [0008](0008-chunk-storage.md) | Chunks are stored as a palette plus bit-packed indexes | Accepted |
| [0009](0009-random-streams.md) | Our own keyed random streams, built on SplitMix64 and xoshiro256++ | Accepted |
| [0015](0015-headless-vulkan-in-ci-with-lavapipe.md) | Golden images render on Mesa's lavapipe in CI and are approved from its output | Accepted |
| [0016](0016-gradient-noise.md) | Our own gradient noise, not a copied-in library | Accepted |
