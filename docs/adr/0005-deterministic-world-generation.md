# 0005. World generation is deterministic: same seed and generator version, same world, everywhere

- **Status:** Accepted
- **Date:** 2026-12-01
- **Milestone:** M0

## Context

Three things depend on reproducible worlds. In multiplayer (Phase 3), clients could bake unchanged chunks locally from the seed instead of downloading them, but only if their results match the server's exactly. Tests need golden world hashes and golden images. And a bug report that says "seed 42, near x=1200 z=-300" is only useful if the author sees the same thing.

Generation runs on many threads, on macOS, Linux and Windows, on ARM and x86.

## Options considered

### Best effort ("same seed usually gives a similar world")

No rules to follow, but no way to use generation in networking or tests, and bugs that only appear on some machines.

### Strict determinism, enforced by tests

Rules for generation code, plus CI that compares world hashes across operating systems and thread counts.

## Decision

Strict determinism for everything in `geology` and the generation parts of `world`:

1. **Inputs:** a world is defined by `(seed, generatorVersion, parameters)`. Any change that alters output bumps `generatorVersion`.
2. **Randomness:** every random stream is derived by hashing the seed with a stable key (stage, epoch, cell or chunk coordinates). No shared `Random`, no `ThreadLocalRandom`, no `Math.random`.
3. **Floating point:** Java has had strict IEEE 754 semantics since Java 17, but `Math.sin`, `Math.pow` and friends may use platform intrinsics that differ in the last bit. Generation code uses `StrictMath` (or integer and fixed-point maths) for transcendental functions. No `Math.fma` unless used everywhere consistently.
4. **Ordering:** no iteration over `HashMap`/`HashSet` where order affects results; reductions over floats run in a fixed order.
5. **Parallelism:** parallel stages write to disjoint cells or chunks and read only completed inputs, so results don't depend on scheduling or thread count.
6. **Tests:** golden hashes for fixed seeds in `testdata/worlds/`, checked on macOS and Linux CI at 1 thread and N threads. A changed hash without a `generatorVersion` bump fails the build.

## Consequences

- `StrictMath` is slower than intrinsics in some hot paths; measure before working around it (fixed point or lookup tables are fine because they're deterministic).
- Every intentional change to generation output updates golden hashes and bumps the generator version in the same PR; the PR template has a determinism section.
- Error Prone or a custom check can ban `Math.*` transcendental calls and `java.util.Random` in generation packages (M1).
- We'd know this was wrong if the rules cost so much speed that simulation time became the bottleneck; then the boundary of what must be deterministic would shrink (e.g. only chunk bake, not the cached coarse simulation).
