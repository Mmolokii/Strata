# Contributing to Strata

Thanks for your interest. Strata is built in small, tested, explained steps.

## Before you start

- Read [AGENTS.md](AGENTS.md) (commands, rules, never-do list), [DESIGN.md](DESIGN.md) and the plan in [docs/BUILD_PROMPT.md](docs/BUILD_PROMPT.md).
- Open or pick an issue first for anything over half an hour, so we agree on the approach before you write code.
- **Security problems go through [SECURITY.md](SECURITY.md)**, never a public issue.

## Setup

JDK 25 (Temurin) and, for rendering, the Vulkan SDK. Then:

```bash
scripts/ci-local.sh
```

It runs every CI step locally, in the same order as CI, and must pass before you open a PR. (It lands in M0; until then, `./gradlew build`.)

## Making a change

1. Branch from `main`: `feat/<issue>-short-slug`, `fix/…`, `docs/…`, `ci/…`, `chore/…`, `refactor/…`, `test/…`, `perf/…`.
2. Commit in small steps using [Conventional Commits](https://www.conventionalcommits.org/): `feat(geology): classify plate boundaries`. Scopes match module or area names (`core`, `geology`, `world`, `server`, `protocol`, `render`, `client`, `atlas`, `app`, `bench`, `build`, `docs`, `ci`).
3. Add tests. Headless logic gets unit and property tests. Rendering changes get a golden-image test. A bug fix includes a test that failed before the fix.
4. Generation changes follow the determinism rules ([ADR 0005](docs/adr/0005-deterministic-world-generation.md)): if output changes, bump `generatorVersion` and update the golden hashes in the same PR, and say why.
5. Update the docs the change affects (DESIGN, geology, performance) and write an ADR for any decision someone might later ask "why?" about.
6. Open a PR with the template filled in. The title is a conventional commit; it becomes the squash-merge message.

## Golden images

Render and Atlas tests compare output with approved images in `testdata/golden/`. When a change is intentional, regenerate the image, look at the old and new versions side by side, and include both in the PR. Never loosen a tolerance to get a test green.

## Code style

`./gradlew spotlessApply` formats. Prefer the JDK and LWJGL. A new runtime dependency needs a one-line justification and the alternative you considered, in the PR. Assets must be original or under a licence that allows redistribution, recorded next to the asset.
