# AGENTS.md

Instructions for AI coding agents (and humans) working in this repository. Read this before changing anything. The repo is public, and every commit, PR and issue is visible to reviewers.

Strata is a voxel sandbox in Java and Vulkan whose worlds are grown by simulating geological history. Start with [DESIGN.md](DESIGN.md) and the plan in [docs/BUILD_PROMPT.md](docs/BUILD_PROMPT.md). Current state: [PROGRESS.md](PROGRESS.md).

## Setup (exact commands)

Requires macOS 15+ on Apple silicon (primary), JDK 25 (Temurin), and Vulkan from Homebrew (no LunarG installer needed). `mesa` adds the KosmicKrisp and lavapipe drivers ([ADR 0007](docs/adr/0007-macos-vulkan-driver-and-feature-baseline.md)); golden images are approved on lavapipe ([ADR 0015](docs/adr/0015-headless-vulkan-in-ci-with-lavapipe.md)). `shaderc` provides `glslc`, which the build needs to compile shaders.

```bash
brew install --cask temurin@25
```

```bash
brew install molten-vk vulkan-loader vulkan-validationlayers vulkan-tools shaderc mesa
```

```bash
scripts/ci-local.sh
```

`scripts/ci-local.sh` must end with `✓ ci-local passed every CI step` before you open a PR.

## Commands

| Task | Command |
|---|---|
| Build everything | `./gradlew build` |
| Unit and property tests, coverage tiers | `./gradlew check` |
| Fix formatting | `./gradlew spotlessApply` |
| Run the game: a window that clears for now; Escape closes it. Vulkan validation is on, and any error or warning makes the exit status 1 | `./gradlew :app:run` (on MoltenVK on macOS; `VK_DRIVER_FILES=<icd.json>` picks another driver) |
| Check Vulkan works on this machine: resizes, minimises, restores and closes by itself in about 7 s, and fails on any validation error or warning | `./gradlew :app:run --args=--smoke-test` |
| Print the version and generator version | `./gradlew :app:run --args=--version` |
| Run the Atlas CLI (prints its version until #25 adds maps) | `./gradlew :atlas:run` |
| Benchmarks, about 3 minutes (add `--args="ChunkBenchmark.get"` for some of them). Close other apps first | `./gradlew :bench:jmh` |
| Run them on GitHub, for a rough check only | `gh workflow run benchmarks.yml -f filter=ChunkBenchmark` |
| Measure the memory one chunk uses | `./gradlew :bench:chunkMemory` |
| Golden-image tests, on lavapipe unless `VK_DRIVER_FILES` picks another driver; failures leave `expected.png`, `actual.png` and `diff.png` in `render/build/render-test/<scene>/` | `./gradlew renderTest` |
| Approve a scene's golden image on purpose (lavapipe only), then look at it | `./gradlew renderTest -Pgolden.approve=<scene>` ([how](CONTRIBUTING.md#golden-images)) |
| Check that seeds still give the approved worlds, on 1 and many threads (part of `check`) | `./gradlew :world:determinismTest` |
| Approve the worlds of a new generator version | `./gradlew :world:determinismTest -Pworlds.approve` ([how](CONTRIBUTING.md#world-hashes)) |
| Build for another platform (its natives and launch scripts; packages that run without a Vulkan install come with #60) | `./gradlew :app:installDist -Pstrata.natives=linux-x64` (also `macos-arm64`, `macos-x64`, `linux-arm64`, `windows-x64`, `windows-arm64`) |
| Lint workflows after changing `.github/` (`brew install actionlint zizmor`) | `actionlint && zizmor .github` |
| **The whole CI gate, locally** | `scripts/ci-local.sh` |

## Where things live

| Path | What |
|---|---|
| `core/` | Math, coordinates, materials, chunk storage, deterministic RNG and noise |
| `geology/` | The deep-time simulation and continent model |
| `world/` | Voxel bake, chunk jobs, saves |
| `server/` | Authoritative world and tick loop |
| `protocol/` | Messages and the `Transport` interface |
| `render/` | Vulkan renderer and shaders |
| `client/` | Window, input, camera, UI |
| `atlas/` | CLI that renders maps, cross-sections and time-lapses |
| `app/` | Launcher |
| `bench/` | JMH benchmarks |
| `testdata/golden/` | Approved images |
| `testdata/worlds/` | Approved world hashes, one file per generator version |
| `docs/adr/` | Decisions |
| `docs/performance.md` | Measured numbers and how to repeat them |

Shared build configuration lives in `build-logic/` convention plugins (`strata.java-conventions`, `strata.lwjgl-conventions`, `strata.application-conventions`); every dependency version is in `gradle/libs.versions.toml`. LWJGL natives are chosen per host by `strata.build.NativeTarget` (tested in `build-logic`, run by `./gradlew check`).

## Enforced by tooling

| Rule | Enforced by |
|---|---|
| google-java-format, AOSP style (4-space indents, 100 columns) | Spotless (`spotlessCheck`, part of `check`) |
| Bug patterns, null safety: every compiler and Error Prone warning fails the build; every package needs a `package-info.java` with `@NullMarked`, and anything that can be null is `@Nullable` (JSpecify) | Error Prone + NullAway |
| Line and branch coverage by the module's own tests: 90% `core`, `geology`; 80% `world`, `server`, `protocol`, `atlas`; `render`, `client`, `app`, `bench` exempt with a reason. No tests, or no entry in the file, fails | `coverage-tiers.json`, checked by `checkCoverageTier` (JaCoCo, part of `check`); see what's missed in `<module>/build/reports/jacoco/test/html/index.html` |
| Headless modules never depend on LWJGL; client modules never depend on server-side modules; every module has a rule | `checkModuleBoundaries` (part of `check`), rules in `build-logic`'s `ModuleBoundaries.kt` |
| Generation code (`core`, `geology`, `world.gen`) never calls unseeded randomness, the clock or inexact `Math` functions | `checkDeterminism` (part of `check`), rules in `build-logic`'s `DeterminismRules.kt`. It doesn't see unordered iteration or calls inside libraries; review does |
| Same seed and generator version give the same world on macOS and Linux at 1 and N threads | `determinismTest` (part of `check`, and its own step in `ci.yml` on both) |
| Rendering matches approved images, with no Vulkan validation errors or warnings | `./gradlew renderTest` on lavapipe, in `ci.yml` |
| Workflows are valid, actions pinned to SHAs, least-privilege tokens | actionlint and zizmor, in `security.yml` |
| No new dependency with a known high or critical vulnerability; an official Gradle wrapper; CodeQL on Java and workflows | `security.yml` |
| Dependency updates arrive weekly, at least 7 days after release | `.github/dependabot.yml` |
| CI and local run the same steps: each `run:` in `ci.yml` is one plain line, and runner-only steps are marked `# ci-only: <reason>` | `scripts/ci-local.sh` parses `ci.yml`; `scripts/ci-local.test.sh` fails on a step it can't run |
| Conventional PR titles; PRs close an issue | `pr-hygiene.yml` |
| No direct pushes to `main`; required checks; squash only | Repository ruleset, no bypass (`docs/branch-protection.md`) |

## Never do

These can't all be enforced by tooling. Breaking one is a bug, even if CI is green.

**Determinism and correctness**
1. **Never use `java.util.Random`, `ThreadLocalRandom`, `Math.random` or wall-clock time in generation code.** Use `Rng.of(seed, "stage.name", coordinates...)` ([ADR 0005](docs/adr/0005-deterministic-world-generation.md), [0009](docs/adr/0009-random-streams.md)).
2. **Never use `Math.sin`, `Math.pow`, `Math.exp` and similar in generation code.** Use `StrictMath` or integer maths.
3. **Never change generation output without bumping `generatorVersion`** and updating the golden hashes in the same PR.
4. **Never let rendering or client code reach into `world`, `geology` or `server`.** Everything crosses `protocol` ([ADR 0003](docs/adr/0003-integrated-server-from-day-one.md)).
5. **Never allocate in the render loop.** Use `MemoryStack`, pooled buffers and JOML's in-place methods.

**Honesty**
6. **Never fabricate a number.** Every simulation time, bake time, frame time or memory figure comes from a command you ran, with its output and the machine spec.
7. **Never hide a failing exit code** (`cmd | tail`, `|| true`). Scripts run with `set -euo pipefail`.
8. **Never weaken a gate to get green**: lowering coverage, deleting or skipping a test, loosening an image tolerance, disabling a check, loosening branch protection. If a gate is wrong, change it in its own PR that says why.
9. **Never re-approve a golden image without looking at it.** The PR shows the old and new images.

**Originality**
10. **Never copy another game's names, art, sounds, block set or signature mechanics.** Strata is not a clone; its materials are real rocks and minerals and its art is original.

**Process**
11. **Never start work over 30 minutes without an issue** that has acceptance criteria.
12. **Never add a runtime dependency without justifying it** in the PR: one line on why, and the alternative considered.
13. **Never edit the decision of an accepted ADR.** Write a new one that supersedes it.
14. **Never push to `main`, force-push a shared branch, or merge with `--admin`.**
15. **Never commit secrets, and never add AI attribution** (`Co-Authored-By`, "Generated with") to commits or PRs.

## How to deliver a change

1. Take an issue and create a branch: `feat/<issue>-slug`, `fix/…`, `docs/…`, `ci/…`, `chore/…`.
2. Make small conventional commits (`feat(geology): classify plate boundaries`).
3. Run `scripts/ci-local.sh` and make sure it passes.
4. Open the PR with the template filled in: `Closes #<issue>`, how it was tested (real output), risk and rollback.
5. A PR is ready when every required check is green ([list](docs/branch-protection.md#required-checks)) **and** `gh pr view --json mergeStateStatus` says `CLEAN` (`UNSTABLE` is fine if only the macOS `build` is pending; if it failed, find out why first). Check the macOS result after the merge.
