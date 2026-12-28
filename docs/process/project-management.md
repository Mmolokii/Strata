# How work is run

A solo project, run the way a small team would run it, so the history is reviewable. The author works 5–8 hours a week, so the process is built for short sessions: every issue should fit in one or two sittings.

## 1. Units of work

- **Phases** (0–4) are projects that each ship a release: Foundations, Deep Time (v0.1), Vista (v0.2), Together (v0.3), The game (v0.4–v1.0). Each later phase has an epic issue.
- **Milestones** (M0–M22) come from [BUILD_PROMPT §6](../BUILD_PROMPT.md#6-implementation-plan); each has a "done when" exit test. They exist as GitHub milestones.
- **Issues** (from the Task template) are the unit of work: one goal, acceptance criteria that are observable and testable, a milestone, a `type:` label and an `area:` label. Target size: 2–6 hours. Bigger means split it.
- **Detailed issues exist only for the current phase.** Later phases get their issues when they start, written from the epic and what was learned.
- **PRs** close exactly one issue (`Closes #N`), enforced by `pr-hygiene.yml`. Trivial fixes may use the `no-issue` label instead.

## 2. Flow

1. Write the issue with acceptance criteria before starting anything over 30 minutes.
2. Branch: `feat/<issue>-slug`.
3. Small conventional commits; `scripts/ci-local.sh` green before pushing.
4. PR with the template filled in, real test output, risk and rollback.
5. Merge when every [required check](../branch-protection.md#required-checks) is green and `mergeStateStatus` is `CLEAN` (or `UNSTABLE` only because the macOS `build` is pending). Squash only. Check the macOS result after the merge.
6. Update `PROGRESS.md` in the PR that changes the status of a milestone.

## 3. Picking up after a break

Weeks can pass between sessions. To restart:
1. Read `PROGRESS.md` ("Next" section) and the open PRs.
2. Open the board's "In progress" column; finish or park what's there before starting something new.
3. With Claude Code: *"Read docs/BUILD_PROMPT.md and PROGRESS.md, then continue."*

Leave every session with work either merged, or pushed with a draft PR whose description says what's left.

## 4. Definition of Done

A change is done when:
- Every acceptance criterion is demonstrated in the PR (test output, image, recording or command output).
- `scripts/ci-local.sh` passes and all required checks are green.
- Determinism holds for generation changes (hashes unchanged, or `generatorVersion` bumped with new hashes and a reason).
- Golden images changed only on purpose, shown old and new in the PR.
- Docs and ADRs are updated where behaviour or decisions changed.
- Any shortcut taken is logged as a `type:tech-debt` issue.

## 5. Labels

Defined in [`.github/labels.json`](../../.github/labels.json) and synced by `labels.yml`.

- `type:*`: what kind of work (feature, bug, spike, perf, infra, docs, tech-debt, chore, epic).
- `area:*`: which module or part of the project.
- `determinism-sensitive`: touches generation; the PR must tick the determinism section of the template.
- `needs-adr`: blocks merge until the ADR lands.
- `no-issue`: a trivial PR that doesn't need a linked issue.

## 6. The board

The [Strata project board](https://github.com/users/Mmolokii/projects/7) has every issue. Columns: Todo, In progress, Done. Issues move to In progress when a branch exists, and to Done when their PR merges.
