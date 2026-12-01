# 0001. Use Java 25 and LWJGL 3, with no engine framework

- **Status:** Accepted
- **Date:** 2026-12-01
- **Milestone:** M0

## Context

Strata is a voxel engine and game built by one person at 5–8 hours a week over several years. The point of the project is the engine itself (world simulation, meshing, rendering, networking), so a framework that hides those parts defeats it. The repo already has a Java 21 + LWJGL skeleton from July 2026, and the author is fluent in Java.

## Options considered

### Java + LWJGL 3

Thin native bindings to GLFW, Vulkan, VMA, shaderc and stb, with no opinions about architecture. Java 25 is the current LTS: records, sealed types, pattern matching, virtual threads, a fast JIT, and strict floating point (since Java 17) that helps determinism. Gradle and IntelliJ are good. Costs: GC pauses need discipline in the frame loop; off-heap memory goes through LWJGL's `MemoryStack` and `MemoryUtil`, not plain arrays.

### Java + libGDX or jMonkeyEngine

Faster to a first frame, but both wrap the GPU API, input and assets in their own abstractions. libGDX has no Vulkan backend. Building the engine is the goal, so this trades away the project's reason to exist.

### C++ or Rust

The usual languages for engines, with no GC. But either means a rewrite, and C++ adds manual memory management and build tooling on top of graphics and simulation. Rust would be a fine choice for a new project; it isn't worth discarding the existing work and fluency.

## Decision

Java 25 (LTS) with LWJGL 3 and JOML, built with Gradle. No game or rendering framework.

## Consequences

- Allocation-free code in the render loop is a rule (AGENTS.md), and frame-time p99 is tracked from M2 so GC pauses show up as numbers.
- Generation code uses `StrictMath` for transcendental functions, so results are bit-identical across platforms ([ADR 0005](0005-deterministic-world-generation.md)).
- The JDK's `jpackage` builds native app images per OS for releases.
- We'd know this was wrong if GC pauses or JIT warm-up made frame times unacceptable after reasonable effort (no allocation in the loop, ZGC); the fallback would be moving hot paths off-heap, not a rewrite.
