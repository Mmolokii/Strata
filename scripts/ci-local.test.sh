#!/usr/bin/env bash
# Tests for ci-local.sh. CI runs this first, so a step added to ci.yml that ci-local.sh can't run fails the PR.
set -euo pipefail

cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
tests=0
failures=0

# Runs ci-local.sh with the given arguments, setting $status and $output.
run() {
    status=0
    output=$(scripts/ci-local.sh "$@" 2>&1) || status=$?
}

result() { # name, passed
    tests=$((tests + 1))
    if [ "$2" = true ]; then
        echo "✓ $1"
    else
        failures=$((failures + 1))
        printf '✗ %s\n  exit %s, output:\n%s\n' "$1" "$status" "$output"
    fi
}

# Writes a workflow whose only job has the steps on stdin.
workflow() {
    printf 'name: CI\non: push\njobs:\n  check:\n    runs-on: ubuntu-latest\n    steps:\n' >"$tmp/ci.yml"
    cat >>"$tmp/ci.yml"
}

accepts() { # name, expected commands; steps on stdin
    workflow
    run --list "$tmp/ci.yml"
    if [ "$status" -eq 0 ] && [ "$output" = "$2" ]; then result "$1" true; else result "$1" false; fi
}

rejects() { # name, expected words in the error; steps on stdin
    workflow
    run --list "$tmp/ci.yml"
    if [ "$status" -ne 0 ] && [[ $output == *"$2"* ]]; then result "$1" true; else result "$1" false; fi
}

run --list
if [ "$status" -eq 0 ] && [[ $output == *"./gradlew check"* && $output == *":render:runOffscreenSpike"* ]]; then
    result "reads the real ci.yml, both jobs" true
else
    result "reads the real ci.yml, both jobs" false
fi

accepts "keeps commands in order and skips setup and ci-only steps" $'echo one\necho two | cat' <<'Y'
      - uses: actions/checkout@abc # v1
        with:
          persist-credentials: false
      - name: One
        run: echo one
      # ci-only: runner setup
      - name: Install
        if: always()
        run: |
          sudo something
      - run: echo two | cat
Y

rejects "a multi-line run" "must be one line" <<'Y'
      - name: Two lines
        run: |
          echo a
Y
rejects "a run continued on the next line" "cannot read this line" <<'Y'
      - run: echo a
          b
Y
rejects "an action it can't run" "cannot run action" <<'Y'
      - run: echo a
      - uses: someone/scanner@abc
Y
rejects "a conditional step" 'cannot mirror "if:"' <<'Y'
      - if: github.ref == 'refs/heads/main'
        run: echo a
Y
rejects "a step with its own environment" 'cannot mirror "env:"' <<'Y'
      - run: echo a
        env:
          A: b
Y
rejects "a step allowed to fail" 'cannot mirror "continue-on-error:"' <<'Y'
      - run: echo a
        continue-on-error: true
Y
rejects "a GitHub expression" "expressions" <<'Y'
      - run: echo ${{ github.sha }}
Y
rejects "a quoted run" "plain text" <<'Y'
      - run: "echo a"
Y
rejects "a ci-only marker without a reason" "<reason>" <<'Y'
      # ci-only
      - run: echo a
Y
rejects "a ci-only marker that isn't directly above a step" "directly above" <<'Y'
      # ci-only: reason
      # another comment
      - run: echo a
Y
rejects "a job-level environment" "cannot mirror job key" <<'Y'
      - run: echo a
    env:
      A: b
Y
rejects "a workflow with nothing to run" "no commands" <<'Y'
      - uses: actions/checkout@abc
Y

workflow <<'Y'
      - run: cat
      - run: echo reached-two
Y
run "$tmp/ci.yml" </dev/null
if [ "$status" -eq 0 ] && [[ $output == *reached-two* && $output == *"✓ ci-local passed every CI step" ]]; then
    result "runs every command, then says so" true
else
    result "runs every command, then says so" false
fi

workflow <<'Y'
      - run: false | cat
      - run: echo reached-two
Y
run "$tmp/ci.yml"
if [ "$status" -eq 1 ] && [[ $output == *"failed at step 1 of 2"* && $output != *reached-two* && $output != *✓* ]]; then
    result "stops at the first failure, even inside a pipe" true
else
    result "stops at the first failure, even inside a pipe" false
fi

echo "$tests tests, $failures failed"
[ "$failures" -eq 0 ]
