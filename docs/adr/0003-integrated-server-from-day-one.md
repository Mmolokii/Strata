# 0003. Split client and server from day one; single-player runs an integrated server

- **Status:** Accepted
- **Date:** 2026-12-01
- **Milestone:** M0

## Context

Multiplayer is Phase 3, more than a year away. Voxel engines that start single-player usually let the renderer read the world directly, let input mutate blocks directly and keep simulation state in client objects. Adding a server later then means rewriting most of the engine. The geology also has to run on a machine with no GPU (a dedicated server, CI).

## Options considered

### Single-player first, split later

Fastest to a first playable. Every shortcut becomes a coupling that Phase 3 has to undo, and nothing enforces the boundary in the meantime.

### Client/server split now, in-process transport

The world, generation and simulation live in headless modules (`core`, `geology`, `world`, `server`). The client only sees the world through messages over a `Transport` interface. Single-player starts a server in the same process and connects through an in-memory transport; Phase 3 adds a network transport behind the same interface. Costs: some indirection early (messages for chunk data and edits) and a little latency in single-player.

## Decision

Split now. `server` owns the authoritative world and a fixed-rate tick (20 TPS). `client` and `render` never import `world`, `geology` or `server` classes; they receive chunk data and events as `protocol` messages. The build enforces both rules: headless modules can't depend on LWJGL, and client modules can't depend on server-side modules.

## Consequences

- Phase 3 adds a transport and real-world concerns (latency, bandwidth, auth), not an architectural rewrite.
- The `atlas` CLI, CI and benchmarks run the full generation pipeline with no GPU.
- Messages must be designed early (M2), even with an in-memory transport; they get versioned and fuzzed in Phase 3.
- We'd know this was wrong if the message boundary became a constant tax on M2–M11 features with no Phase 3 benefit in sight. The fix would be a narrower message set, not dropping the split.
