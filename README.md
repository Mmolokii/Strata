# Strata

**A voxel sandbox whose world has a geological history you can read, and ground that's still alive.**

Strata grows each world by simulating deep time on a continent: plates collide and rift, rock layers are laid down by seas, rivers and swamps, mountains fold and fault, and rivers carve valleys over millions of simulated years. Then it turns that history into a 1 m voxel world you can fly through, and later build, prospect and survive in. Canyon walls show the layers the simulation laid down. Ores sit where geology would put them.

Written in Java 25 on raw [LWJGL 3](https://www.lwjgl.org/) and Vulkan. No engine framework.

> **Status: pre-alpha.** M0 (build, CI, Vulkan) is done and M1 is next. Today the game opens a Vulkan window and fills it with one colour, nothing more. The plan is in [docs/BUILD_PROMPT.md](docs/BUILD_PROMPT.md) and the current state is in [PROGRESS.md](PROGRESS.md). Nothing below "Roadmap" exists yet.

## How it works (planned)

1. **Deep time.** A coarse simulation of a 16 km continent: plate motion, uplift, rock deposition by environment, folding, faults, intrusions, stream-power erosion, rivers and lakes. Every cell keeps the stack of rock layers beneath it.
2. **Bake.** Any 32³ chunk is baked on demand from that model: layer boundaries interpolated, detail added, rivers, caves and ores carved and placed.
3. **Serve and draw.** An authoritative server (in-process for single-player) streams chunks to a Vulkan client.

Same seed, same world, on every machine and thread count, checked in CI. Architecture: [DESIGN.md](DESIGN.md). Decisions: [docs/adr](docs/adr/README.md).

## Roadmap

Each phase ships as its own release with a demo and measured numbers.

| Phase | Release | What you'll be able to do |
|---|---|---|
| 0 · Foundations | none | Build, test and render in CI |
| 1 · Deep Time | v0.1 "Atlas" | Watch a continent form as a time-lapse, read maps and cross-sections, fly through a world with banded cliffs, rivers, caves and ore veins |
| 2 · Vista | v0.2 | See the whole continent from a mountain top: lighting, sky, water, shadows, LOD |
| 3 · Together | v0.3 | Explore and build with friends on a dedicated server |
| 4 · The game | v0.4 → v1.0 | Prospect by reading rock, survive ground that moves, build machines from mineral properties |

## Building

Requires JDK 25 and a few Vulkan tools: [AGENTS.md](AGENTS.md#setup-exact-commands) has the commands for macOS. Apple silicon Macs are the primary target; the build also works on Intel Macs, Linux (x64, arm64) and Windows (x64, arm64), picking LWJGL's native libraries for the machine it runs on.

```bash
./gradlew build
```

```bash
./gradlew :app:run
```

That opens the window; Escape closes it. If it doesn't work, `./gradlew :app:run --args=--smoke-test` checks Vulkan on your machine and prints what's wrong.

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) and [AGENTS.md](AGENTS.md). Security reports: [SECURITY.md](SECURITY.md).

## License

[MIT](LICENSE)
