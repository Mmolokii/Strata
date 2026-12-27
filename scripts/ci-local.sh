#!/usr/bin/env bash
# Runs the CI gate locally: every `run:` command in .github/workflows/ci.yml, in order.
# Reading ci.yml instead of keeping a second list means CI and local can't drift.
#
# Usage: scripts/ci-local.sh [--list] [workflow.yml]
#   --list   print the commands without running them
#
# Steps marked `# ci-only: <reason>` are skipped. Any other step this script can't reproduce exactly is an
# error, never a silent skip. Works with macOS's own bash 3.2 and awk.
set -euo pipefail

cd "$(dirname "$0")/.."

list=false
if [ "${1:-}" = --list ]; then
    list=true
    shift
fi
workflow=${1:-.github/workflows/ci.yml}

# Prints one command per line, or fails naming the line it can't mirror. It accepts only the small,
# regular subset of YAML that ci.yml uses: two-space indents, steps at column 7, step keys at column 9.
parse_workflow() {
    awk '
        function fail(message) {
            printf "ci-local: %s:%d: %s\n", FILENAME, FNR, message > "/dev/stderr"
            failed = 1
            exit 1
        }
        function step_key(text,    key, value) {
            if (text !~ /^[a-z-]+:/) fail("unreadable step line: " text)
            key = text; sub(/:.*/, "", key)
            value = text; sub(/^[a-z-]+:[ ]*/, "", value)
            last_key = key
            if (ci_only) return
            if (key == "name") return
            if (key == "with" && step_uses) return
            if (key == "uses") {
                step_uses = 1
                if (value !~ /^actions\/(checkout|setup-java)@/)
                    fail("cannot run action \"" value "\" locally; mark the step \"# ci-only: <reason>\"")
                return
            }
            if (key != "run") fail("cannot mirror \"" key ":\" in a step; use a plain run: or mark it \"# ci-only: <reason>\"")
            if (value == "" || value ~ /^[|>]/) fail("run: must be one line, or the step marked \"# ci-only: <reason>\"")
            if (value ~ /^["\047&*!]/ || value ~ / #/) fail("run: must be plain text, without YAML quotes or comments")
            if (index(value, "${{")) fail("run: cannot use ${{ }} expressions locally")
            print value
            commands++
        }

        { sub(/\r$/, "") }
        /\t/ { fail("tabs are not allowed") }
        /^ *$/ { next }

        # A marker applies to the step on the very next line.
        /^ *# *ci-only/ {
            if ($0 !~ /^      # ci-only: [^ ]/) fail("write the marker as \"# ci-only: <reason>\", directly above the step")
            marker = 1
            next
        }
        marker && !/^      - / { fail("a ci-only marker must be directly above a step") }
        /^ *#/ { next }

        /^[^ ]/ {
            in_jobs = ($0 ~ /^jobs:/); in_steps = 0
            if ($0 !~ /^(name|on|permissions|concurrency|defaults|jobs):/) fail("cannot mirror top-level key: " $0)
            next
        }
        !in_jobs { next }
        /^  [^ ]/ { in_steps = 0; next }
        /^    [^ ]/ {
            in_steps = ($0 == "    steps:")
            if (!in_steps && $0 !~ /^    (name|runs-on|timeout-minutes|strategy|permissions|needs):/)
                fail("cannot mirror job key: " $0)
            next
        }
        !in_steps { next }
        /^      - / {
            ci_only = marker; marker = 0; step_uses = 0
            step_key(substr($0, 9))
            next
        }
        /^        [^ ]/ { step_key(substr($0, 9)); next }
        # Deeper lines belong to `with:` or to a ci-only step; under anything else they would change the command.
        /^         / { if (ci_only || last_key == "with") next }
        { fail("cannot read this line: " $0) }

        END {
            if (failed) exit 1
            if (marker) { printf "ci-local: %s: ci-only marker with no step after it\n", FILENAME > "/dev/stderr"; exit 1 }
            if (!commands) { printf "ci-local: %s: no commands found\n", FILENAME > "/dev/stderr"; exit 1 }
        }
    ' "$1"
}

commands=$(parse_workflow "$workflow")

if $list; then
    printf '%s\n' "$commands"
    exit 0
fi

# Golden images are approved on lavapipe (ADR 0015), so use it even if another driver is configured.
driver=
for candidate in /opt/homebrew/opt/mesa/share/vulkan/icd.d/lvp_icd*.json \
    /usr/local/opt/mesa/share/vulkan/icd.d/lvp_icd*.json \
    /usr/share/vulkan/icd.d/lvp_icd*.json; do
    if [ -f "$candidate" ]; then
        driver=$candidate
        break
    fi
done
if [ -n "$driver" ]; then
    export VK_DRIVER_FILES=$driver
elif [[ $commands == *render* ]]; then
    echo "ci-local: lavapipe not found. Install it: 'brew install mesa' or 'apt install mesa-vulkan-drivers'." >&2
    exit 1
fi

total=$(printf '%s\n' "$commands" | wc -l | tr -d ' ')
step=0
# Read the list on descriptor 3 so a command can't swallow the rest of it from stdin.
while IFS= read -r command <&3; do
    step=$((step + 1))
    printf '\n▶ [%d/%d] %s\n' "$step" "$total" "$command"
    status=0
    bash -eo pipefail -c "$command" 3<&- || status=$?
    if [ "$status" -ne 0 ]; then
        printf '\n✗ ci-local failed at step %d of %d (exit %d): %s\n' "$step" "$total" "$status" "$command" >&2
        exit 1
    fi
done 3<<<"$commands"

printf '\n✓ ci-local passed every CI step\n'
