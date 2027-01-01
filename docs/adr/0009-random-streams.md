# 0009. Use our own keyed random streams, built on SplitMix64 and xoshiro256++

- **Status:** Accepted
- **Date:** 2027-01-01
- **Milestone:** M1 ([#18](https://github.com/Mmolokii/Strata/issues/18))

Covers random numbers only. Noise (#19) gets ADR 0016.

## Context

[ADR 0005](0005-deterministic-world-generation.md) requires every random stream in generation to come from hashing the seed with a stable key. The numbers must be identical on every machine and JDK, for as long as worlds made with them exist. Many streams are short: generation often wants one or two numbers for each cell, so making a stream must be cheap, and the first numbers of neighbouring cells must look unrelated.

## Options considered

### The JDK's generators

`SplittableRandom` and `RandomGenerator` are well tested. But the JDK doesn't promise that `SplittableRandom`, or methods such as `nextInt(bound)`, will use the same algorithm in later versions. `java.util.Random` does promise it, but its numbers are weaker and its streams for nearby seeds are related. None of them takes a key, so we'd write the hashing anyway.

### A library

Apache Commons RNG has many generators. It would be a runtime dependency for about 30 lines of arithmetic, and an update could change its output.

### Our own, on published algorithms

A small class we control, so nothing outside the repo can change a world. The risk is getting an algorithm wrong, so tests compare it with the JDK's versions of the same two algorithms.

For the generator itself, SplitMix64 alone would be smaller, but all its streams are stretches of one sequence of 2⁶⁴ numbers, so two can overlap. xoshiro256++ has 256 bits of state, which makes overlap practically impossible.

## Decision

`Rng.of(seed, stage, coordinates...)` in `core` makes a stream:

1. **Key:** start from the seed, then mix in the stage name's length, each of its characters and each coordinate, in order, with SplitMix64's mixing function.
2. **Start:** four SplitMix64 outputs from that hash fill the state of xoshiro256++.
3. **Numbers:** `nextLong`, an unbiased `nextInt(bound)` (Lemire's method) and `nextDouble`. All use integer arithmetic, apart from one exact multiplication in `nextDouble`.

The stage is a name such as `"plates.drift"`, not a number, so two features can't pick the same one without it showing in the code.

`Rng` doesn't implement the JDK's `RandomGenerator`, because the methods it would inherit could change between JDK versions.

## Consequences

- Streams don't affect each other, so adding one never changes the numbers another gives. Thread count and order don't matter either.
- Renaming a stage, or changing its coordinates, changes the world and needs a new `generatorVersion`. So does any change to `Rng`; tests with fixed values catch that.
- A new stream costs about 28 ns and each number after that 2 to 3 ns ([measurements](../performance.md#random-streams)). Code that needs a value per block should use noise, or one stream per chunk.
- Keys are hashed to 64 bits, so two streams could start the same. Among a million streams the chance is about 1 in 37 million.
- It isn't secure: someone could work out the seed from enough output. Never use it for tokens or passwords.
- We'd know this was wrong if visible patterns in a world traced back to it, or if it dominated a generation profile.
