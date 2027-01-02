# Branch protection for `main`

Repository settings can't be committed, so this file and [`branch-protection.ruleset.json`](branch-protection.ruleset.json) are their source of truth. Any change to the settings updates both in the same PR, with the API output proving it.

`main` is protected by **one repository ruleset** (`main`, id 30680007). Classic branch protection is **off**, so there is one place to look.

## Current settings (verified 2026-12-28)

```
$ gh api repos/Mmolokii/Strata/rulesets/30680007 --jq '...'
{"bypass_actors":[],"current_user_can_bypass":"never","enforcement":"active","name":"main","rules":[{"type":"deletion"},{"type":"non_fast_forward"},{"type":"required_linear_history"},{"approvals":0,"merge_methods":["squash"],"thread_resolution":true,"type":"pull_request"},{"checks":["build (linux)","render (lavapipe)","Conventional title and linked issue","codeql (java-kotlin)","codeql (actions)","gradle wrapper","workflow lint","dependency graph","dependency submission","dependency review"],"strict":true,"type":"required_status_checks"},{"tools":[{"alerts_threshold":"errors","security_alerts_threshold":"high_or_higher","tool":"CodeQL"}],"type":"code_scanning"}]}

$ gh api repos/Mmolokii/Strata/branches/main/protection
{"message":"Branch not protected", ... "status":"404"}        # classic protection removed

$ gh api repos/Mmolokii/Strata --jq '...'
{"delete_branch":true,"merge":false,"push_protection":"enabled","rebase":false,"secret_scanning":"enabled","squash":true,"title":"PR_TITLE"}

$ gh api repos/Mmolokii/Strata/private-vulnerability-reporting
{"enabled":true}

$ gh api repos/Mmolokii/Strata/branches --jq '[.[].name]'
["main"]        # develop deleted; it was at 9314103, already part of main
```

## What each rule does, and why

| Rule | Setting | Why |
|---|---|---|
| Require a pull request | On, **0 approvals** | No direct pushes. GitHub never lets an author approve their own PR, so with one maintainer any other number blocks every merge. Raise it to 1 when a second maintainer joins |
| Dismiss stale approvals on push | On | The reviewed diff is the diff that merges, once approvals are required |
| Resolve review threads | On | A review comment is answered before the merge |
| Merge method | **Squash only** (ruleset and repo setting) | One conventional commit per PR. The PR title, which CI checks, becomes the commit title |
| Required status checks | The ones below | A check that isn't required can be ignored |
| Branch must be up to date | On | Stops two PRs that pass alone from breaking `main` together |
| Code scanning | CodeQL, high or critical security alerts and errors | The `codeql` jobs pass even when they find something; this rule is what blocks the merge |
| Linear history | On | Matches squash only; reverts stay simple |
| Block force pushes and deletion | On | `main` only moves forward |
| Bypass list | **Empty** | The rules apply to the owner too |
| Delete head branch on merge | On (repo setting) | No stale branches |

### Required checks

| Check | Workflow | What it proves |
|---|---|---|
| `build (linux)` | `ci.yml` | Formatting, Error Prone, NullAway, approved world hashes, tests, coverage tiers, module boundaries, build |
| `render (lavapipe)` | `ci.yml` | The rendered image matches the approved one |
| `Conventional title and linked issue` | `pr-hygiene.yml` | The title is a conventional commit and the PR closes an issue |
| `codeql (java-kotlin)`, `codeql (actions)` | `security.yml` | The analysis ran |
| `gradle wrapper` | `security.yml` | `gradle-wrapper.jar` is an official release |
| `workflow lint` | `security.yml` | actionlint and zizmor find nothing |
| `dependency graph`, `dependency submission`, `dependency review` | `security.yml` | No new dependency has a known high or critical vulnerability |

All three dependency checks are required because GitHub counts a **skipped** check as passed. If the submission failed, the review would be skipped, and requiring only the review would let the PR through.

Before adding a check here, make sure it has reported on a PR. Requiring one that never reports blocks every PR. Renaming a job in a workflow does the same, so change this file, the ruleset and the workflow together.

## Why the macOS build isn't required

macOS is the main development platform, and its `build` job still runs on every PR. It isn't required because GitHub often has no macOS runner free: the job sits queued or gets cancelled, which blocked PRs with nothing wrong in the code (#71, #72). `scripts/ci-local.sh` runs the same steps on a Mac before every PR.

The cost: a Mac-only failure can be merged. **Check the macOS result after each merge.**

**Revisited in #14 (2026-12-31), and unchanged.** #14 added the first window and MoltenVK handling, but the macOS job never opens a window, so requiring it wouldn't catch a bug there. `./gradlew :app:run --args=--smoke-test` on a Mac does, so run it before merging a change to `render`, `client` or `app`. Runners are still scarce: `main`'s macOS job was cancelled for lack of one on `dd059c8`, `0f6dc7b` and `dbf105c`.

**Revisit** when a macOS job in CI runs Mac-only code, and in any case before the v0.1 release.

## Other repository settings

- **Secret scanning and push protection:** on.
- **Dependency graph and Dependabot alerts:** on. Dependency submission and review need the graph.
- **Private vulnerability reporting:** on. [`SECURITY.md`](../SECURITY.md) sends reporters there.

## If something urgent breaks

There is no bypass, on purpose. Open the merged PR on GitHub, press **Revert**, link an issue (or add the `no-issue` label), and merge the revert once its checks pass. Fix forward in a separate PR.

If a required check itself is broken, for example by a GitHub outage, it blocks the PR that would remove it. The owner takes it out of the ruleset first, records why in this file in the next PR, and puts it back once it works.

## Apply

For a new repository or a fork, run each workflow on a PR first, so every required check has reported. Then:

```bash
gh api -X POST repos/Mmolokii/Strata/rulesets --input docs/branch-protection.ruleset.json
```

```bash
gh api -X PATCH repos/Mmolokii/Strata -F allow_squash_merge=true -F allow_merge_commit=false -F allow_rebase_merge=false -F delete_branch_on_merge=true -f squash_merge_commit_title=PR_TITLE -f squash_merge_commit_message=COMMIT_MESSAGES
```

```bash
gh api -X PUT repos/Mmolokii/Strata/private-vulnerability-reporting
```

```bash
gh api -X PUT repos/Mmolokii/Strata/vulnerability-alerts
```

To update the ruleset, use `-X PUT repos/Mmolokii/Strata/rulesets/30680007` with the same file.
