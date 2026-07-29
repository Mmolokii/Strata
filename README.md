# Strata

Strata is a voxel game engine written in Java, built directly on
[LWJGL](https://www.lwjgl.org/) (Lightweight Java Game Library) and raw
OpenGL — no game framework in between. The long-term goal is a
Minecraft-like feature set: chunked world generation, an inventory and
crafting system, mobs with basic AI, redstone-style logic circuits, and
multiplayer.

## Tech stack, and why

**Java + raw LWJGL, rather than libGDX or C++:**

- **Why not libGDX:** libGDX is a great production choice, but it wraps
  OpenGL, input, and asset loading behind its own abstractions. Since the
  point of this project is to actually learn how a rendering engine works —
  shaders, buffers, the GL state machine, the game loop — going around a
  framework instead of through one is the better trade for now.
- **Why not C++:** C++ would mean fighting manual memory management and
  build tooling on top of learning graphics programming. Java + LWJGL gives
  direct access to the same OpenGL/GLFW APIs a C++ engine would use, via
  LWJGL's native bindings, while keeping memory management, the type
  system, and tooling (Gradle, IntelliJ) friendly for a small team of
  Java-fluent contributors.
- **Why LWJGL specifically:** it's a thin, well-maintained Java binding to
  GLFW (windowing/input), OpenGL, and other native game-dev libraries,
  with no opinions about engine architecture — that's ours to build.

**Libraries in use today:**

| Library | Purpose |
|---|---|
| [LWJGL 3](https://www.lwjgl.org/) | Native bindings: windowing, input, OpenGL |
| GLFW (via LWJGL) | Window/context creation, input handling |
| OpenGL (via LWJGL) | Rendering |
| [JOML](https://github.com/JOML-CI/JOML) | Vectors, matrices, quaternions for 3D math |

Not yet included, planned later as needed: Assimp (model loading), OpenAL
(audio), a networking library for multiplayer.

## Getting started

### Prerequisites

- **JDK 21** or newer (the build targets Java 21; compile with
  `--release 21`, so any newer JDK works fine as your local JDK).
- **IntelliJ IDEA** (recommended) with the Gradle plugin, or any editor —
  the project is plain Gradle, no IDE lock-in.
- macOS on Apple Silicon is the primary dev target right now (see note
  below on natives for other platforms).
- No local Gradle install needed — this repo includes the Gradle wrapper
  (`./gradlew`).

### Clone and run

```bash
git clone git@github-personal:Mmolokii/Strata.git
cd Strata
./gradlew run
```

`./gradlew run` should compile the project and open an 800x600 window
titled "Strata" that clears to a dark slate-blue color every frame. Press
`Escape` or close the window to exit cleanly. See `Main.java` for a
heavily-commented walkthrough of what each GLFW/OpenGL call does.

### A note on native libraries and platforms

LWJGL ships platform-specific native binaries. `build.gradle` is currently
pinned to `natives-macos-arm64` (Apple Silicon). If you're on an Intel Mac,
Linux, or Windows, change the `lwjglNatives` value in `build.gradle` to
the matching classifier (`natives-macos`, `natives-linux`,
`natives-windows`) before building. We'll revisit this (e.g. multi-platform
CI matrix, OS detection in the build script) once the team needs it.

### Building without running

```bash
./gradlew build
```

This compiles, runs tests, and packages the project. CI runs this on
every push and pull request (see `.github/workflows/build.yml`).

## Project status

**Early development.** The engine currently does nothing more than open a
window and clear the screen — this is the foundation commit. See
[DESIGN.md](DESIGN.md) for the planned architecture and milestone roadmap.
Expect frequent breaking changes and no stability guarantees yet.

## Contributing

We branch `feature/*` work off `develop`, and merge `develop` into `main`
via reviewed pull requests. See [DESIGN.md](DESIGN.md) for where things are
headed architecturally before picking up a feature.
