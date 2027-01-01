# 0008. Store chunks as a palette plus bit-packed indexes

- **Status:** Accepted
- **Date:** 2027-01-01
- **Milestone:** M1 ([#17](https://github.com/Mmolokii/Strata/issues/17))

## Context

A chunk is 32³ = 32,768 blocks ([ADR 0004](0004-finite-continent-two-scale-generation.md)), and a block needs up to 16 bits, so a plain array takes 64 KiB. Thousands of chunks are in memory at once. Most hold very few different blocks: sky is all air, deep rock is often one material, and there are only 45 materials in all.

Chunks are written in bulk when they're baked, then read constantly by meshing, and now and then edited at random positions. Reads and writes must be fast and can't allocate in normal use.

## Options considered

Numbers are from [docs/performance.md](../performance.md), on an Apple M4.

### Plain array

A `char[]` with one block per entry. It's the simplest and fastest: a random read takes 0.26 ns and a write 0.19 ns. Every chunk costs 64 KiB, even one that is all air.

### Palette plus bit-packed indexes

The chunk lists its different blocks once, in a palette, and each position stores a small index into it. A random read takes 0.8 ns. A write takes 1.7 to 4.3 ns, because it searches the palette. A chunk holding all 45 materials takes half the memory of a plain array, one with 5 to 16 takes a quarter, and a uniform chunk takes 56 bytes.

Index widths could be any number of bits, which is a little smaller (6 bits would do for 45 blocks), but then an index may straddle two `long`s or its position needs a division. Powers of two avoid both.

### Octree

Splits the chunk into eighths until each part is uniform. It suits large uniform regions, but thin tilted layers, which are what this game is about, break it into many small nodes. Reads walk up to five levels, and edits split and merge nodes. Not measured.

### Run-length encoding

Very small for flat layers, but a random read has to search the runs, and an edit shifts them. It suits files better than memory, so it's worth considering for saves. Not measured.

## Decision

`Chunk` stores a palette plus an index per position, using 0, 1, 2, 4, 8 or 16 bits.

- **0 bits:** a uniform chunk has a one-entry palette and no index array of its own.
- **16 bits:** above 256 different blocks there is no palette, and the array holds the blocks themselves.
- **Growing is automatic, shrinking is not.** Writing a new block to a full palette doubles the width. Overwritten blocks stay in the palette until `compact()` is called.
- **`compact()` gives one result for the same blocks:** the palette follows the order in which blocks first appear, whatever order they were written in.
- **A block is a 16-bit number, and today it is the material's id.** If blocks later need more state, such as which way they face, each combination gets its own number.
- **Chunks aren't thread-safe.** The code that owns a chunk decides who may touch it, and when.

## Consequences

- Empty sky and uniform rock are nearly free, so tall worlds stay affordable.
- A random read costs about three times a plain array's. If meshing turns out to be limited by it, unpack the chunk into a plain array first.
- Bakes should call `compact()` once at the end. It takes 0.1 to 0.3 ms, so it isn't for every edit.
- Widening copies the whole chunk, so a write that introduces a new block is occasionally slow.
- The in-memory layout isn't a file format. Saves and network messages get their own, so this can change without breaking worlds.
- We'd know this was wrong if most real chunks needed 8 bits or more, or if chunk access dominated a bake or meshing profile. Check both once real geology exists (M5).
