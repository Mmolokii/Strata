# Contributing to Strata

Thanks for your interest. Strata is built in small, tested, explained steps.

## Before you start

- Read [AGENTS.md](AGENTS.md) (commands, rules, never-do list), [DESIGN.md](DESIGN.md) and the plan in [docs/BUILD_PROMPT.md](docs/BUILD_PROMPT.md).
- Open or pick an issue first for anything over half an hour, so we agree on the approach before you write code.
- **Security problems go through [SECURITY.md](SECURITY.md)**, never a public issue.

## Setup

Install the tools listed in [AGENTS.md](AGENTS.md#setup-exact-commands). Then:

```bash
scripts/ci-local.sh
```

It runs every CI step locally, in the same order as CI, and must pass before you open a PR.

## Making a change

1. Branch from `main`: `feat/<issue>-short-slug`, `fix/…`, `docs/…`, `ci/…`, `chore/…`, `refactor/…`, `test/…`, `perf/…`.
2. Commit in small steps using [Conventional Commits](https://www.conventionalcommits.org/): `feat(geology): classify plate boundaries`. Scopes match module or area names (`core`, `geology`, `world`, `server`, `protocol`, `render`, `client`, `atlas`, `app`, `bench`, `build`, `docs`, `ci`).
3. Add tests. Headless logic gets unit and property tests. Rendering changes get a golden-image test. Changes to the window or swapchain also run `./gradlew :app:run --args=--smoke-test`, because CI never opens a window. A bug fix includes a test that failed before the fix.
4. Generation changes follow the determinism rules ([ADR 0005](docs/adr/0005-deterministic-world-generation.md)): if output changes, bump `generatorVersion` and [approve the new world hashes](#world-hashes) in the same PR, and say why.
5. Update the docs the change affects (DESIGN, geology, performance) and write an ADR for any decision someone might later ask "why?" about.
6. Open a PR with the template filled in. The title is a conventional commit; it becomes the squash-merge message.

## Golden images

`./gradlew renderTest` draws each scene in `render/src/renderTest` with no window and compares it with its approved image in `testdata/golden/render/`. A pixel may differ by at most 2/255 in any channel, and any Vulkan validation error or warning fails the test ([ADR 0015](docs/adr/0015-headless-vulkan-in-ci-with-lavapipe.md)). It uses lavapipe, Mesa's CPU driver, on every machine. CI attaches the images of a failed run to the workflow run as `render-lavapipe`.

To add a scene, implement `Scene` and register it in `GoldenSceneTest`. To approve its first image, or a change you meant to make:

1. Run `./gradlew renderTest -Pgolden.approve=<scene>` (comma-separated for several). This replaces the golden image and the `.txt` naming the driver it was approved on.
2. Look at `expected.png` (the old image), `actual.png` (the new one) and `diff.png` in `render/build/render-test/<scene>/`.
3. Put the old and new images in the PR and say why they changed.

Never loosen the tolerance to get a test green.

## World hashes

`./gradlew :world:determinismTest` makes 256³ blocks for each of three seeds, on one thread and on many, and compares their hashes with `testdata/worlds/generator-<version>.txt`. CI runs it on macOS (ARM) and Linux (x86).

If it fails on only some machines or thread counts, generation isn't repeatable: fix that, and never approve it. To approve a change you meant to make:

1. Bump `StrataVersion.GENERATOR_VERSION`.
2. Run `./gradlew :world:determinismTest -Pworlds.approve`. This adds a file for the new version.
3. Commit it, and say in the PR why worlds change.

Approving never replaces a file. Once merged, a version's file never changes. If your PR added the version and its output changes again before merging, delete that new file and approve again.

## Code style

`./gradlew spotlessApply` formats. Prefer the JDK and LWJGL. A new runtime dependency needs a one-line justification and the alternative you considered, in the PR. Assets must be original or under a licence that allows redistribution, recorded next to the asset.
