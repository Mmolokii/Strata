# 0015. Render golden images in CI on Mesa's lavapipe, and approve them there

- **Status:** Accepted
- **Date:** 2026-12-09
- **Milestone:** M0 (spike [#12](https://github.com/Mmolokii/Strata/issues/12))

## Context

[ADR 0006](0006-build-and-quality-gates.md) makes "rendering matches approved images" a CI gate, and [ADR 0007](0007-macos-vulkan-driver-and-feature-baseline.md) settled which Vulkan drivers to use on the Mac. GitHub's hosted runners have no GPU, so CI needs another way to run Vulkan. Whatever it is must:

- support the ADR 0007 baseline (Vulkan 1.3, dynamic rendering, synchronization2), with the Khronos validation layer on;
- give the same pixels on every run, so an image test fails only when the rendering changed;
- install in seconds, not minutes, on every PR.

The spike (`render/.../spike/OffscreenTriangleSpike.java`, `./gradlew :render:runOffscreenSpike`) needs no window or surface. It renders a colour-interpolated triangle into a 256×256 `R8G8B8A8_UNORM` image, copies it to a host-visible buffer and compares it with `testdata/golden/spike/triangle.png`. It fails on any validation error or warning, on a missing validation layer, or on any pixel with a channel more than 2/255 from the approved image. On a mismatch it writes `expected.png`, `actual.png` and a `diff.png` (differing pixels in magenta), which the CI job uploads. Shaders are GLSL in `render/src/main/shaders`, compiled to SPIR-V by `glslc` in a `compileShaders` task.

## Results

Logs: [docs/spikes/2026-12-09-lavapipe-ci](../spikes/2026-12-09-lavapipe-ci/).

| Where | Driver | Result | Render time (instance to readback) |
|---|---|---|---|
| GitHub `ubuntu-latest` (image `ubuntu-26.04`), x86-64 | lavapipe, Mesa 26.2.4, LLVM 22.1.2 | ✅ match, largest channel difference **0** | 1,471 ms |
| Apple M4, macOS 27.2.1 (where the image was approved) | lavapipe, Mesa 26.3.1, LLVM 23.1.6 | ✅ match, 0 | 630 ms |
| Apple M4 | MoltenVK 1.4.2 | ✅ match, 1 | 227 ms |
| Apple M4 | KosmicKrisp, Mesa 26.3.1 | ✅ match, 1 | 350 ms |

All four runs had 0 validation errors or warnings. Pointing the spike at a horizontally flipped copy of the golden image fails it as expected: 15,842 pixels differ, exit code 1, and the diff marks the triangle.

CI cost, from run 48393546720:

- **`render (lavapipe)` job:** 1 min 47 s end to end.
  - Installing `mesa-vulkan-drivers vulkan-validationlayers vulkan-tools glslc` with apt took 10 s.
  - The Gradle step took 85 s. Most of that is downloading the Gradle wrapper and compiling; the render itself takes 1.5 s.
- **Installing `glslc` in the existing build jobs:** 13 s on macOS (`brew install shaderc`) and 26 s on Linux (apt).

Lavapipe reports Vulkan 1.4 with conformance 1.3.1.1 and supports everything the spike enables. Two different Mesa and LLVM versions, on two CPU architectures with different SIMD widths, produced identical pixels for this scene.

## Options considered

### Mesa lavapipe on GitHub's hosted Ubuntu runners

Lavapipe is Mesa's CPU Vulkan driver, built on LLVM and packaged by Ubuntu as `mesa-vulkan-drivers`. It's free, installs in seconds, and is conformant. Homebrew's `mesa` builds the same driver, so a golden image can be checked on the Mac before CI sees it. The downside is that its output can change when the runner image moves to a new Mesa or LLVM.

### SwiftShader

Google's CPU Vulkan driver, used in Chromium. It isn't packaged by Ubuntu or Homebrew, so we'd have to build it or vendor a binary, and keep that up to date ourselves. It brings nothing lavapipe lacks for this project.

### GPU runners

Real GPU drivers (larger GitHub runners or self-hosted machines) cost money, and drivers from different vendors don't give identical pixels. That would make approvals depend on the machine. They're worth considering later for performance tests, not for correctness.

### macOS runners with MoltenVK

GitHub's Apple-silicon runners are virtual machines, and GPU access there isn't something we can rely on. They're also the runners that sat queued for hours during M0. They'd test the developer's driver but not give a stable reference.

### No image tests until the renderer exists

This would postpone the gate ADR 0006 asks for. Building it now, while the renderer is one triangle, is the cheapest point to find out it works.

## Decision

Golden-image tests run in CI on Mesa's lavapipe from Ubuntu's packages, with the Khronos validation layer on and validation warnings treated as failures. **Lavapipe is the reference: golden images are approved from lavapipe output** (locally via Homebrew's `mesa`, or from the CI artifact). A test passes when no pixel has a channel more than 2/255 from the approved image. A test may loosen that tolerance only in its own PR that says why (AGENTS.md rule 8).

Supporting choices:

- Render into a linear `UNORM` target and read it back, so the stored bytes are exactly what the shaders wrote and no sRGB conversion sits between them.
- Compile GLSL to SPIR-V with `glslc` at build time instead of committing SPIR-V. Shader sources stay the only thing reviewed, at the cost of every build machine needing shaderc (`-Pglslc=<path>` overrides the compiler).
- The Mac's GPU drivers are not gates. Running the comparison on MoltenVK or KosmicKrisp is a useful local check (both were within 1/255 here) but a difference there isn't a failure.

## Consequences

- #13 turns the spike into the harness. It needs:
  - a `renderTest` task with one image per test;
  - the driver name and Mesa version recorded next to each golden image;
  - a way to approve images that writes `actual.png` over the golden file, and a PR template line showing the old and new images (AGENTS.md rule 9).

  Then `OffscreenTriangleSpike` and `testdata/golden/spike/` are deleted.
- The `render (lavapipe)` job is interim in `build.yml`. #8 moves it into `ci.yml`, where it should become a required check and run in `scripts/ci-local.sh` when lavapipe is installed.
- Builds now need `glslc`. AGENTS.md's Homebrew line already installs `shaderc`, and CI installs it in each job.
- The render job pins its runner image (`ubuntu-26.04`, not `ubuntu-latest`), so a runner image update can't silently change the reference driver. Mesa still gets Ubuntu's point updates within 26.04. Move the pin deliberately, in a PR that re-checks every golden image.
- **How we'd know this is wrong:** goldens start failing after a runner image update with no rendering change, or tests need tolerances above a few levels to pass. Then either pin Mesa in a container image or move the comparison to a perceptual metric (for example NVIDIA's FLIP), in a new ADR. Scenes with texture filtering, derivatives or heavy floating-point work are where differences would show first.
