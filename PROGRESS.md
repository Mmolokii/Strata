# Progress

_Last updated: 2027-01-02_ · **Build mode** (no learner tasks)

> Narrative status. The [Strata board](https://github.com/users/Mmolokii/projects/7) and its issues are the system of record for individual pieces of work. The plan is [docs/BUILD_PROMPT.md](docs/BUILD_PROMPT.md).

## Phases and milestones

| Phase | Milestone | Status |
|---|---|---|
| 0 · Foundations | M0 · Foundations | ✅ Done 2026-12-31: [#3–#14](#where-things-stand) |
| 1 · Deep Time → v0.1 | M1 · World core | ✅ Done 2027-01-02: [#15–#24](#where-things-stand) |
| | M2 · Atlas and the viewer | ⚪ Not started |
| | M3 · Plates and strata | ⚪ Not started |
| | M4 · Erosion and water | ⚪ Not started |
| | M5 · The voxel bake | ⚪ Not started |
| | M6 · v0.1 "Atlas" release | ⚪ Not started |
| 2 · Vista → v0.2 | M7–M11 ([epic #63](https://github.com/Mmolokii/Strata/issues/63)) | ⚪ Not started |
| 3 · Together → v0.3 | M12–M15 ([epic #64](https://github.com/Mmolokii/Strata/issues/64)) | ⚪ Not started |
| 4 · The game → v1.0 | M16–M22 ([epic #65](https://github.com/Mmolokii/Strata/issues/65)) | ⚪ Not started |

## Where things stand

**Before this plan (July 2026):** a single-module Gradle project on Java 21 and LWJGL 3.4.2 that opens a GLFW window and clears it with OpenGL, plus a one-job CI workflow. Merged to `main` in PR #1. The `develop` branch held the same commits and was deleted in #10.

**Done (2026-12-01)**
- Scope redefined: a voxel sandbox whose worlds are grown by simulating geological history, built in four phases that each ship a release ([BUILD_PROMPT §0](docs/BUILD_PROMPT.md#0-decisions-agreed-in-the-first-session-2026-12-01))
- Plan written: `docs/BUILD_PROMPT.md` (decisions, architecture, features by phase, structure, stack, milestones M0–M22, challenges, docs plan, positioning, working agreement)
- ADRs 0001–0006 accepted (Java 25 + LWJGL; Vulkan; client/server split from day one; finite two-scale continent; determinism; build and quality gates); 0007–0014 reserved
- `README.md`, `DESIGN.md` v1, `AGENTS.md`, `CONTRIBUTING.md`, `SECURITY.md`, code of conduct, MIT licence, `docs/process/project-management.md`
- Labels, issue templates (task, spike, bug, epic), PR template with a determinism checklist, CODEOWNERS, PR hygiene and label sync workflows
- 23 GitHub milestones (M0–M22), 61 issues with acceptance criteria for M0–M6 (#2–#62), 3 phase epics (#63–#65), all on the [project board](https://github.com/users/Mmolokii/projects/7)

**#3 Gradle modules** ([#67](https://github.com/Mmolokii/Strata/pull/67)): ten modules (`core`, `geology`, `world`, `server`, `protocol`, `render`, `client`, `atlas`, `app`, `bench`) with the Kotlin DSL, a version catalog and `build-logic` convention plugins; Java 25 toolchain; Gradle 9.9.2 with a pinned distribution checksum; package `io.github.mmolokii.strata`. The old OpenGL window is gone (it's in git history at `81363d9`); `:app:run` prints the version until the Vulkan window (#14).

**#4 Natives per OS** ([#68](https://github.com/Mmolokii/Strata/pull/68)): LWJGL natives chosen from the host OS and CPU, with `-Pstrata.natives=<id>` to build for another platform; `build-logic` has its own tests, run by `./gradlew check`; a render test loads LWJGL's native library; CI builds on macOS and Linux.

**#11 Vulkan on the Mac** ([#69](https://github.com/Mmolokii/Strata/pull/69), [ADR 0007](docs/adr/0007-macos-vulkan-driver-and-feature-baseline.md)): a spike clears a swapchain through scripted resize, minimise and restore with zero validation errors or warnings on both MoltenVK 1.4.2 and KosmicKrisp (Mesa 26.3.1) on the author's M4. Decision: develop on MoltenVK, test KosmicKrisp, code to the shared baseline (Vulkan 1.3, dynamic rendering, sync2, descriptor indexing, multi-draw indirect; push constants ≤ 256 bytes). KosmicKrisp alone has `drawIndirectCount`; MoltenVK alone has wireframe fill.

**#12 Vulkan in CI** ([#70](https://github.com/Mmolokii/Strata/pull/70), [ADR 0015](docs/adr/0015-headless-vulkan-in-ci-with-lavapipe.md)): a spike renders a triangle with no window, reads it back and compares it with an approved PNG (fails on any channel more than 2/255 off, or any validation warning). A new `render (lavapipe)` CI job runs it on Ubuntu 26.04's lavapipe in 1 min 47 s and matches the image approved on the Mac's lavapipe exactly; MoltenVK and KosmicKrisp match within 1/255. Shaders are GLSL compiled by `glslc` at build time. Decision: lavapipe is the reference, and golden images are approved from its output.

**#5 Formatting and static analysis** ([#71](https://github.com/Mmolokii/Strata/pull/71)): Spotless enforces google-java-format (AOSP style) in every module; Error Prone and NullAway run on every compile and any warning fails the build; every package is `@NullMarked`. NullAway found one real bug, a crash in the offscreen spike when the golden image had a different size.

**#6 Coverage tiers** ([#72](https://github.com/Mmolokii/Strata/pull/72)): `coverage-tiers.json` gives every module a tier or an exemption with a reason, and `./gradlew check` fails when a module's own tests miss its line or branch minimum, when it has no tests, or when it isn't in the file. The first run found `core` at 69.2% of lines and `atlas` at 25.0%; both now have the missing tests.

**#8 CI and its local mirror** ([#73](https://github.com/Mmolokii/Strata/pull/73)): `ci.yml` replaces `build.yml` and runs formatting, static analysis, tests, coverage tiers and the build on macOS and Linux, plus the lavapipe render check, with every action pinned to a SHA. `scripts/ci-local.sh` reads its commands from `ci.yml` and runs them in order; a step it can't run fails CI.

**#7 Module boundaries** ([#74](https://github.com/Mmolokii/Strata/pull/74)): `./gradlew check` fails when a headless module has LWJGL on its compile or runtime classpath, or when `render`, `client` or `protocol` can reach `geology`, `world` or `server`, even through another module. The message shows the path. Small throwaway Gradle builds test both rules.

**#9 Security checks** ([#75](https://github.com/Mmolokii/Strata/pull/75)): `security.yml` runs CodeQL on the Java code and the workflows, reviews new dependencies for known vulnerabilities, validates the Gradle wrapper, and lints the workflows with actionlint and zizmor. GitHub can't read Gradle builds, so CI submits the dependency list itself, in two jobs that keep the write token away from the build. Dependabot opens weekly update PRs for releases at least 7 days old.

**#10 Protected `main`** ([#77](https://github.com/Mmolokii/Strata/pull/77)): one ruleset with no bypass replaces the old classic rule. It requires a PR, squash merging, and the Linux, render, PR title and security checks. `develop` is deleted and private vulnerability reporting is on. [docs/branch-protection.md](docs/branch-protection.md) records the settings and why the macOS build isn't required yet.

**#13 Golden-image tests** ([#78](https://github.com/Mmolokii/Strata/pull/78)): `./gradlew renderTest` draws every registered scene on lavapipe and compares it with its approved image; a mismatch or any Vulkan validation message fails it. Failures leave the expected, actual and diff images, which CI uploads. `-Pgolden.approve=<scene>` approves a change on purpose, only on lavapipe. It replaces the offscreen spike from #12.

**#14 Vulkan window** ([#80](https://github.com/Mmolokii/Strata/pull/80)): `./gradlew :app:run` opens a resizable window that clears through a Vulkan swapchain, with validation on; Escape closes it, and any validation message makes the exit status 1. `--smoke-test` resizes, minimises, restores and closes the window by itself; it passes with 0 validation errors or warnings on MoltenVK and KosmicKrisp. Development runs now use MoltenVK by default, as ADR 0007 decided; the loader had been picking KosmicKrisp. The swapchain spike is gone, and `AGENTS.md` lists only commands that exist.

**M0 is done:** `scripts/ci-local.sh` passes, CI builds on macOS and Linux, the window opens on the Mac, and golden-image tests run in CI. The macOS build still isn't required on `main` ([why](docs/branch-protection.md#why-the-macos-build-isnt-required)).

**#15 Coordinates** ([#81](https://github.com/Mmolokii/Strata/pull/81)): `BlockPos`, `ChunkPos` and `LocalIndex` in `core`, with a world range of ±2²⁰ blocks on every axis and positions packed into one `long` ([DESIGN §4](DESIGN.md#coordinates)). Property tests are plain JUnit; jqwik was dropped from the plan.

**#16 Materials** ([#82](https://github.com/Mmolokii/Strata/pull/82)): 45 real rocks, sediments, ores and fluids in `core`, with permanent ids and keys, category, hardness, density, porosity and colour. [docs/materials.md](docs/materials.md) gives a source for every value, or says it's an estimate; tests keep the page, the code and the permanent ids in step.

**#17 Chunk storage** ([#83](https://github.com/Mmolokii/Strata/pull/83), [ADR 0008](docs/adr/0008-chunk-storage.md)): `Chunk` in `core` stores a palette plus 0 to 16 bits per block. A uniform chunk takes 56 bytes, and one with all 45 materials takes half a plain array's memory; a random read takes 0.8 ns ([measurements](docs/performance.md#chunk-storage)). Tests compare it with a plain array over random reads and writes. `./gradlew :bench:jmh` exists now; #24 adds the noise and generation benchmarks.

**#18 Random streams** ([#84](https://github.com/Mmolokii/Strata/pull/84), [ADR 0009](docs/adr/0009-random-streams.md)): `Rng.of(seed, "stage.name", coordinates...)` in `core` gives each key its own repeatable stream. Tests check it against the JDK's versions of the same algorithms, pin its exact output, and check that neighbouring streams look unrelated.

**#19 Noise** ([#85](https://github.com/Mmolokii/Strata/pull/85), [ADR 0016](docs/adr/0016-gradient-noise.md)): 2D and 3D gradient noise, fractal layers and domain warping in `core`. It matches a separate brute-force version, and tests pin every bit of 60,000 values and check for seams. One thread takes 190 million plain 2D samples per second ([measurements](docs/performance.md#noise)).

**#20 Repeatable generation code** ([#86](https://github.com/Mmolokii/Strata/pull/86)): `./gradlew check` fails when generation code calls unseeded randomness, the clock or `Math` functions that can differ between machines. The message gives the file, the line and what to use instead. It reads compiled classes with Java's own class-file reader, so there is no new dependency.

**#21 Chunk scheduler** ([#87](https://github.com/Mmolokii/Strata/pull/87)): `ChunkScheduler` in `world` bakes chunks on worker threads, nearest to the player first, and drops cancelled ones. Results are the same at 1, 2 and all threads, in any order ([DESIGN §5](DESIGN.md#chunk-jobs)).

**#22 Placeholder world** ([#88](https://github.com/Mmolokii/Strata/pull/88)): `NoiseWorldGenerator` makes islands with beaches and folded rock layers from a seed, behind the `WorldGenerator` interface that the geology will use later. `WorldFile` saves a world's seed, generator version and parameters, and refuses damaged files and other versions ([DESIGN §4](DESIGN.md#world-file)). The generator version is now 1.

**#23 Determinism test** ([#89](https://github.com/Mmolokii/Strata/pull/89)): `./gradlew :world:determinismTest` hashes 256³ blocks for three seeds on 1 and many threads and compares them with `testdata/worlds/`, in CI on macOS and Linux. Changing a world fails it until the generator version is bumped ([how](CONTRIBUTING.md#world-hashes)).

**#24 Benchmarks** ([#90](https://github.com/Mmolokii/Strata/pull/90)): `./gradlew :bench:jmh` now measures chunk generation as well as chunk storage, random streams and noise. One thread makes about 4,000 placeholder chunks a second on the author's M4, and 8 threads about 19,000 ([docs/performance.md](docs/performance.md)). A `Benchmarks` workflow runs them on GitHub when started by hand.

**Next**
- M2: an Atlas command that draws a shaded height map of a seed (#25)
