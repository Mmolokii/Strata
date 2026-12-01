# 0006. Gradle multi-module build with convention plugins and enforced quality gates

- **Status:** Accepted
- **Date:** 2026-12-01
- **Milestone:** M0

## Context

The skeleton is one Gradle module (Groovy DSL) with LWJGL natives pinned to macOS arm64 and a CI job that only runs `./gradlew build`. The new architecture has ten modules with dependency rules between them ([ADR 0003](0003-integrated-server-from-day-one.md)), and the project follows the Lockstep and Trapline standard: gates that tooling enforces, and CI that runs the same steps as a local script.

## Options considered

### Keep one module, add packages

Simple, but nothing stops `render` from importing `world`, or `geology` from importing LWJGL. Boundaries erode quietly.

### Gradle multi-module with convention plugins (Kotlin DSL)

Each module declares its dependencies; shared settings live in `build-logic` convention plugins; versions live once in `gradle/libs.versions.toml`. Dependency rules become build failures.

### Maven multi-module

Workable, but less flexible for custom checks (coverage tiers, module rules, shader compilation) and natives per OS.

## Decision

Gradle with the Kotlin DSL, a version catalog and `build-logic` convention plugins. Java package root `io.github.mmolokii.strata` (a namespace the author controls; the skeleton's `com.strata` implied a domain we don't own). The gates:

| Gate | Tool |
|---|---|
| Formatting | Spotless with google-java-format |
| Bug patterns and null safety | Error Prone + NullAway, JSpecify annotations, `@NullMarked` packages |
| Coverage tiers per module | JaCoCo: 90% `core`, `geology`; 80% `world`, `server`, `protocol`, `atlas`; `render`, `client`, `app` exempt with a reason (golden-image tests); a module without tests fails unless exempted |
| Module boundaries | A convention-plugin check: headless modules may not depend on LWJGL; client modules may not depend on server-side modules |
| Determinism | Golden world hashes on macOS and Linux ([ADR 0005](0005-deterministic-world-generation.md)) |
| Rendering | Golden-image tests on lavapipe ([ADR 0002](0002-vulkan-via-lwjgl.md)) |
| Supply chain | Gradle wrapper validation, dependency review, Dependabot with a cooldown, CodeQL, zizmor for workflows |
| CI parity | `scripts/ci-local.sh` runs the `run:` lines of `ci.yml` in order |

LWJGL natives are chosen per OS by the build, not hard-coded.

## Consequences

- More build code up front (M0), paid back by gates that need no vigilance.
- Gates change only in their own PR that says why (AGENTS.md never-do list).
- We'd know this was wrong if build configuration became a regular time sink; then simplify the convention plugins, keeping the gates.
