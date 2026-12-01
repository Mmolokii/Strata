# 0004. Generate a finite continent at two scales: a simulated coarse model, baked to voxels on demand

- **Status:** Accepted
- **Date:** 2026-12-01
- **Milestone:** M0

## Context

Strata's headline is a world grown by simulating its geological history. Most voxel games generate infinite worlds from local noise: any chunk can be computed from its coordinates alone. Real landscapes aren't local. A river's path depends on terrain kilometres upstream, erosion depends on the whole drainage basin, and uplift depends on where plate boundaries are. A world at 1 m resolution is also far too large to simulate cell by cell.

## Options considered

### Infinite world from local noise

Unlimited exploration and trivial chunk independence. But it can't produce real drainage networks or a coherent history, which is the whole point. Faked rivers in noise worlds are a known weak spot.

### Finite world, full simulation at voxel resolution

Honest, but a 16 km continent is about 268 million columns. Simulating erosion over many epochs at that resolution is out of reach on a laptop in reasonable time.

### Finite continent, two scales

Simulate deep time on a **coarse grid** (planned: 1024 × 1024 cells of 16 m, a 16 km continent; tunable). Each cell stores elevation, drainage and a layer stack. Then **bake any 32³ voxel chunk on demand** from that model: interpolate layer boundaries, add deterministic detail, carve rivers and caves at voxel scale. Only chunks a player changes are stored.

## Decision

A finite continent generated at two scales. The coarse simulation runs once per world (and is cached); chunk baking is local, deterministic and parallel. The continent is surrounded by ocean, which gives the world a natural edge.

## Consequences

- World creation has an up-front cost (the simulation). It's measured from M4 and shown with progress, and the result is cached on disk with the world.
- The world has an edge. That's a design feature (a continent you can know), and future work could add more continents.
- The coarse model also gives Phase 2 its distant LOD for free: it's a heightmap and material map of the whole world.
- Grid resolution and cell size are parameters, chosen by measurement in M3–M4 (ADR 0010).
- We'd know this was wrong if baked chunks showed grid artefacts we couldn't hide, or the simulation couldn't finish in about a minute on the dev machine. The fallbacks are a finer grid with a smaller continent, or a nested higher-resolution pass near the player.
