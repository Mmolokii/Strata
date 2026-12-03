# 0007. On macOS, develop on MoltenVK and test KosmicKrisp; code to the feature set both drivers share

- **Status:** Accepted
- **Date:** 2026-12-03
- **Milestone:** M0 (spike [#11](https://github.com/Mmolokii/Strata/issues/11))

## Context

[ADR 0002](0002-vulkan-via-lwjgl.md) chose Vulkan and left two questions to a spike: which Vulkan driver to use on the author's Mac, and whether it offers what Phase 2 needs (compute, indirect draws, descriptor indexing, dynamic rendering). macOS has no native Vulkan; two drivers translate it to Metal:

- **MoltenVK**, the long-standing Khronos project. It's a *portability* driver: conformant for the subset it implements, with the gaps listed through `VK_KHR_portability_subset`.
- **KosmicKrisp**, LunarG's Mesa driver, which needs Metal 4 (macOS 26 or later). Homebrew's `mesa` 26.3.1 builds it.

The spike (`render/.../spike/VulkanClearSpike.java`, `./gradlew :render:runVulkanSpike --args=--script`) opens a GLFW window and creates a Vulkan instance with the Khronos validation layer. It clears a swapchain image every frame using dynamic rendering and synchronization2, with two frames in flight. A script resizes the window twice, minimises and restores it, resizes it again, then exits. The run fails on any validation error or warning.

## Results

Apple M4, macOS 27.2.1, Temurin 25.0.5.1, LWJGL 3.4.3, Homebrew Vulkan loader and validation layers 1.4.363. Full output in [docs/spikes/2026-12-03-vulkan-macos](../spikes/2026-12-03-vulkan-macos/).

| | MoltenVK 1.4.2 | KosmicKrisp (Mesa 26.3.1) |
|---|---|---|
| Scripted run (resize ×3, minimise, restore) | ✅ 3 swapchain recreations, 1 minimised wait, **0 validation errors or warnings** | ✅ same, **0 validation errors or warnings** |
| API version reported | 1.3.357 (the version the spike asks for; `vulkaninfo` shows 1.4.357) | 1.4.363 |
| Conformance version | 1.4.4.0 | 1.4.6.2 |
| `VK_KHR_portability_subset` (non-conformant parts) | Yes | **No** (fully conformant) |
| Compute on the graphics queue | Yes | Yes |
| dynamicRendering, synchronization2, maintenance4 | Yes | Yes |
| Descriptor indexing (runtime arrays, partially bound, non-uniform sampled images) | Yes | Yes |
| bufferDeviceAddress, timelineSemaphore | Yes | Yes |
| multiDrawIndirect, drawIndirectFirstInstance | Yes | Yes |
| **drawIndirectCount** | **No** | **Yes** |
| shaderInt64 | Yes | Yes |
| geometryShader, `VK_EXT_mesh_shader` | No, no | No, no |
| **fillModeNonSolid** (wireframe) | Yes | **No** |
| maxDrawIndirectCount | 1,073,741,824 | 65,535 |
| **maxPushConstantsSize** | 4096 | **256** |
| maxBoundDescriptorSets | 8 | 32 |
| maxPerStageDescriptorSampledImages | 256 | 1,048,576 |
| maxComputeWorkGroupInvocations | 1024 | 1024 |
| maxStorageBufferRange | 4 GiB − 1 | 4 GiB − 1 |

Frame counts in the output aren't a performance comparison: the swapchain is vsynced, and the runs spent different amounts of time minimised.

Other findings:

1. **Validation layers need the loader's `lib` directory on the dynamic-linker path.** The layer manifest names `libVkLayer_khronos_validation.dylib` without a path, and the JVM doesn't search `/opt/homebrew/lib`. The spike task sets `DYLD_FALLBACK_LIBRARY_PATH` from the loader's location. Without it, instance creation fails with `VK_ERROR_LAYER_NOT_PRESENT`.
2. **GLFW must use LWJGL's loader** (`glfwInitVulkanLoader` with LWJGL's `vkGetInstanceProcAddr`), or GLFW can't create a surface for the instance.
3. **Minimising on macOS keeps the framebuffer size**, so the usual "wait while the framebuffer is 0×0" check never fires. The renderer must check `GLFW_ICONIFIED` and stop drawing while minimised.
4. **Both drivers need `VK_KHR_portability_enumeration`** at instance creation to be listed, and MoltenVK needs `VK_KHR_portability_subset` enabled on the device.
5. **Gradle's configuration cache replays the environment** of the run that stored it. Environment variables that change behaviour (`VK_DRIVER_FILES`) must be declared as task inputs.
6. **Java 25 warns** that LWJGL 3.4 uses `sun.misc.Unsafe`. `--sun-misc-unsafe-memory-access=allow` silences it for now; recheck on each LWJGL upgrade.

## Options considered

### MoltenVK only

Mature and widely used. It's also what LWJGL's macOS natives bundle, so releases can ship it with no extra work and no loader. It works on macOS versions before 26. But it lacks `drawIndirectCount`, which GPU-driven culling in M9 would like, and its gaps are spread across the portability subset.

### KosmicKrisp only

Conformant, Vulkan 1.4, `drawIndirectCount`, huge descriptor limits. But it needs macOS 26 or later and is new (Mesa 26.x). Shipping it would mean bundling Mesa's driver ourselves. Push constants are capped at 256 bytes, and there's no wireframe fill mode.

### Develop on one, test on both, code to the shared baseline

Write the renderer against the features both drivers have, so the choice of driver stays a deployment detail. Use the extras (`drawIndirectCount`) only behind a capability check, with a fallback.

## Decision

1. **The Strata Vulkan baseline** is what both drivers provide. The renderer may require only these:
   - Vulkan 1.3 core
   - dynamicRendering, synchronization2
   - descriptor indexing (runtime arrays, partially bound, non-uniform sampled-image indexing)
   - bufferDeviceAddress, timelineSemaphore
   - multiDrawIndirect with drawIndirectFirstInstance
   - shaderInt64
   - compute on the graphics queue

   Limits to design within:
   - **push constants ≤ 256 bytes**
   - ≤ 8 bound descriptor sets
   - ≤ 256 sampled images per stage, unless a texture array or descriptor-indexing path is checked at startup
   - ≤ 65,535 draws per indirect call
2. **Optional, behind a capability check with a fallback:** `drawIndirectCount` (M9 GPU culling), wireframe fill mode (debug view only).
3. **Development on the author's Mac uses MoltenVK by default** through Homebrew's loader and validation layers. KosmicKrisp is a second driver, selected with `VK_DRIVER_FILES`; any rendering milestone that adds GPU features runs on both before it merges.
4. **Releases bundle MoltenVK** through LWJGL's macOS natives (#60), loaded directly with no system loader. Revisit the default before M9, when `drawIndirectCount` starts to matter and KosmicKrisp has had more releases.
5. The renderer checks the baseline at startup and fails with a message naming the missing feature and the driver.

## Consequences

- The renderer can't lean on large push constants. Per-draw data goes in buffers read through buffer device address or descriptor indexing, which is the better design for GPU-driven rendering anyway.
- M7's descriptor strategy (ADR 0012) works within 8 sets and 256 sampled images per stage, or checks for more at startup.
- Every Phase 2 PR that adds a GPU feature records which drivers it was run on.
- The spike's run task stays as the "does Vulkan work on this machine?" check until #14 turns it into the app's window. Then the `spike` package goes.
- CI rendering (lavapipe on Linux) is decided separately in #12 (ADR 0015). Homebrew's `mesa` also builds lavapipe on macOS, so golden images can be checked locally on the same software driver CI uses.
- We'd know this was wrong if a feature Phase 2 needs were missing from both drivers, or if MoltenVK and KosmicKrisp rendered the same scene so differently that golden images approved on lavapipe stopped representing what Mac users see.
