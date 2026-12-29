Closes #

## What

<!-- One or two sentences. -->

## Why

<!-- The problem, or the milestone item it delivers. Link the ADR or issue. -->

## How it was tested

<!-- Commands and their real output. Numbers need the machine spec (model, chip, OS, GPU). Images: old and new side by side. -->

## Risk and rollback

<!-- What could break, who would notice, and how to undo it. -->

## Definition of Done

**Code and tests**
- [ ] Acceptance criteria met and covered by tests
- [ ] `scripts/ci-local.sh` passes locally
- [ ] Bug fix includes a test that failed before the fix
- [ ] No allocation added to the render loop
- [ ] Golden images unchanged, **or** I looked at the old and new images and both are shown above

**Determinism** (anything under `geology/` or world generation)
- [ ] No `java.util.Random`, `Math.*` transcendental functions or unordered iteration in generation code
- [ ] World hashes unchanged, **or** `generatorVersion` bumped and hashes updated with the reason stated above

**Docs**
- [ ] DESIGN / geology / performance docs updated where behaviour changed
- [ ] ADR for any decision someone might ask "why?" about
- [ ] PROGRESS.md updated

**Not applicable:** <!-- list items above that don't apply, so unticked boxes are explained -->
