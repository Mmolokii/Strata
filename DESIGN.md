# Strata — Design Document

This document tracks the intended architecture of the engine as it grows.
Most sections are stubs for now — fill them in as each system is actually
built, rather than speculatively up front.

## Architecture Overview

TODO: high-level module diagram and data flow once more than `engine`
exists (how `engine`, `render`, `world`, `entity`, `ui`, and `net` talk to
each other).

## Rendering Pipeline

TODO: shader pipeline, buffer/mesh strategy, chunk meshing approach,
frustum culling, batching.

## World / Chunk System

TODO: chunk size and storage format, block registry, terrain generation
strategy, chunk loading/unloading, serialization.

## Entity System

TODO: entity/component approach, player controller, mob AI architecture.

## Networking (placeholder)

TODO: client/server model, protocol, serialization, authority model. Not
started — placeholder section for when multiplayer work begins.

## Milestones

Rough phase order. Each phase is expected to reshape earlier assumptions,
so treat this as a sequence of priorities, not a fixed spec.

1. **Engine core** — window/context management, game loop, input,
   basic rendering pipeline (this is where we are now).
2. **Inventory / crafting** — item system, inventory UI, crafting logic.
3. **Mobs + AI** — entity system, basic mob behaviors/pathing.
4. **World gen / biomes** — chunked terrain generation, biome variation.
5. **Redstone** — logic/circuit system built on the block/world model.
6. **Multiplayer** — client/server architecture, networking, sync.
7. **Polish** — performance, UX, content pass.
