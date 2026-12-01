# 0002. Render with Vulkan through LWJGL, behind a small renderer interface

- **Status:** Accepted
- **Date:** 2026-12-01
- **Milestone:** M0

## Context

The July 2026 skeleton used OpenGL. The primary development machine is an Apple silicon Mac, where OpenGL is deprecated and capped at 4.1: no compute shaders, no shader storage buffers, no indirect multi-draw. Phase 2 needs GPU culling and LOD to show a whole continent, and the project wants rendering tested in CI. The author accepts a multi-year horizon, so long-term fit matters more than time to the first triangle.

## Options considered

### OpenGL 4.1

Least code, and the skeleton already works. But it has no compute on macOS, an uncertain future there, and the driver hides memory and synchronisation, which limits Phase 2. Headless CI rendering is possible with Mesa, but OpenGL itself is a dead end on the dev machine.

### Vulkan 1.3 via LWJGL

Explicit memory, synchronisation, compute and indirect draws, available on Windows, Linux and (through a translation layer to Metal) macOS. LWJGL ships Vulkan, VMA and shaderc bindings. lavapipe (Mesa's software Vulkan) runs on GitHub's Linux runners, so CI can render offscreen frames and compare them with approved images. Costs: a lot of setup code, harder debugging, and macOS goes through MoltenVK or LunarG's KosmicKrisp, whose feature coverage must be checked.

### WebGPU (wgpu-native or Dawn)

A modern, portable API with a cleaner surface than Vulkan. There are no mature Java bindings, so the project would maintain its own, which is a project in itself.

### Metal on macOS plus something elsewhere

Native on the dev machine, but two backends from day one is too much for one person.

## Decision

Vulkan 1.3 through LWJGL. The renderer lives in the `render` module behind a narrow interface (submit meshes, set camera, draw frame), so no other module touches Vulkan. Which macOS driver to use, and how lavapipe runs in CI, are settled by the two M0 spikes and recorded in ADR 0007.

## Consequences

- M0 carries two spikes before any rendering depends on Vulkan: a swapchain window on the Mac with validation layers on, and an offscreen render on CI compared with an approved image.
- Validation layers run in debug builds and in CI; a validation error fails the golden-image tests.
- Shaders are GLSL compiled to SPIR-V at build time.
- Phase 2 can use compute for culling and LOD.
- We'd know this was wrong if the macOS translation layer blocked a feature Phase 2 needs, or if bring-up cost more than about 40 hours without a frame. The fallback is OpenGL 4.1 behind the same interface, accepting a lesser Phase 2.
