#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# SPDX-FileCopyrightText: 2026 Bodo Steffen
# Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt
#
# The one command a change has to pass before it counts as done. Runs
# the gates CI runs on every change (not its release build, the sign-off check
# and the secret scan), plus structural guards for bug
# classes that unit tests with happy-path fakes do not see, and fails loudly –
# a step that cannot run is a failure, never a silent "OK".
#
#   ./scripts/check.sh            full run
#   ./scripts/check.sh --guards   structural guards only (seconds)
#
# Portable on purpose (bash 3.2 on macOS, GNU on Linux): no `xargs -d`, no
# `grep -P`, no GNU-only sed flags.

set -uo pipefail
cd "$(dirname "$0")/.."

failed=()
fail() { failed+=("$1"); printf '\n✗ %s\n' "$1"; }
ok() { printf '✓ %s\n' "$1"; }

# ── Guard 1: transport errors ────────────────────────────────────────────────
# Ktor reports offline / timeout / TLS as IOException, not as JsonApiException.
# A try that catches only JsonApiException lets them escape into a
# viewModelScope without handler – the app crashes the moment the network
# drops. Every such catch needs a sibling for IOException (or Exception /
# Throwable) within the same try.
guard_transport_errors() {
    local offenders=""
    local file line
    while IFS= read -r file; do
        while IFS= read -r line; do
            # The next 20 lines hold the sibling catches of the same try.
            if ! sed -n "${line},$((line + 20))p" "$file" |
                grep -Eq 'catch \([a-z_]+: (IOException|Exception|Throwable)\)|catch \(@Suppress\([^)]*\) [a-z_]+: (Exception|Throwable)\)'; then
                offenders="${offenders}  ${file}:${line}\n"
            fi
        done < <(grep -n 'catch ([a-z_]*: JsonApiException)' "$file" | cut -d: -f1)
    done < <(grep -rl --include='*.kt' 'catch ([a-z_]*: JsonApiException)' app core data feature ui 2>/dev/null | grep '/src/main/')
    if [ -n "$offenders" ]; then
        printf 'catch (…: JsonApiException) without a transport-error branch:\n%b' "$offenders"
        return 1
    fi
}

# ── Guard 2: licence headers ─────────────────────────────────────────────────
# Every Kotlin source (.kt, .kts), and every other file that opens with the
# SPDX line, carries the full header: the SPDX identifier, the copyright line
# and – directly below it – the pointer to the additional terms under GPL-3.0
# section 7:
#
#   // SPDX-License-Identifier: GPL-3.0-or-later
#   // SPDX-FileCopyrightText: 2026 Bodo Steffen
#   // Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt
#
# (`#` instead of `//` in shell, properties and YAML files.) Files are the
# tracked ones plus new, not ignored ones – what the next commit would publish.
list_repo_files() {
    if git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
        git ls-files --cached --others --exclude-standard
    else
        find . -type f -not -path '*/build/*' -not -path './.git/*' | sed 's|^\./||'
    fi
}

guard_license_headers() {
    local offenders="" file
    local spdx='^(//|#) SPDX-License-Identifier: GPL-3\.0-or-later$'
    local copyright='^(//|#) SPDX-FileCopyrightText: [0-9]{4} '
    local pointer='^(//|#) Additional terms under GPL-3\.0 section 7: see SUPPLEMENTAL-TERMS\.txt$'
    while IFS= read -r file; do
        [ -f "$file" ] || continue
        case "$file" in
            */build/*) continue ;;
            *.kt | *.kts) ;;
            *) head -n 3 "$file" | grep -Eq "$spdx" || continue ;;
        esac
        if ! head -n 6 "$file" | grep -Eq "$spdx" ||
            ! head -n 6 "$file" | grep -A1 -E "$copyright" | sed -n 2p | grep -Eq "$pointer"; then
            offenders="${offenders}  ${file}\n"
        fi
    done < <(list_repo_files)
    if [ -n "$offenders" ]; then
        printf 'Licence header incomplete (SPDX, copyright, then the SUPPLEMENTAL-TERMS.txt pointer):\n%b' "$offenders"
        return 1
    fi
}

# ── Guard 3: the guards themselves ───────────────────────────────────────────
# A guard that finds nothing proves nothing unless it can find something.
# Feed each guard a known-bad sample; it has to object. The header guard also
# has to accept a correct header, or it would pass only by failing everything.
self_test_transport_guard() {
    local tmp
    tmp="$(mktemp -d)"
    mkdir -p "$tmp/app/src/main"
    printf 'fun f() {\n    try { g() } catch (e: JsonApiException) { h() }\n}\n' >"$tmp/app/src/main/Bad.kt"
    if (cd "$tmp" && guard_transport_errors >/dev/null); then
        rm -rf "$tmp"
        return 1
    fi
    rm -rf "$tmp"
}

self_test_header_guard() {
    local tmp result=0
    tmp="$(mktemp -d)"
    printf '// SPDX-License-Identifier: GPL-3.0-or-later\n// SPDX-FileCopyrightText: 2026 Bodo Steffen\n// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt\n\npackage a\n' >"$tmp/Good.kt"
    printf '#!/usr/bin/env bash\n# SPDX-License-Identifier: GPL-3.0-or-later\n# SPDX-FileCopyrightText: 2026 Bodo Steffen\n# Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt\n' >"$tmp/good.sh"
    (cd "$tmp" && guard_license_headers >/dev/null) || result=1
    # Pointer missing.
    printf '// SPDX-License-Identifier: GPL-3.0-or-later\n// SPDX-FileCopyrightText: 2026 Bodo Steffen\n\npackage a\n' >"$tmp/NoPointer.kt"
    if (cd "$tmp" && guard_license_headers >/dev/null); then result=1; fi
    rm -f "$tmp/NoPointer.kt"
    # A Kotlin file without any header.
    printf 'package a\n' >"$tmp/NoHeader.kts"
    if (cd "$tmp" && guard_license_headers >/dev/null); then result=1; fi
    rm -f "$tmp/NoHeader.kts"
    # A shell script with SPDX but the pointer not directly below the copyright.
    printf '#!/bin/sh\n# SPDX-License-Identifier: GPL-3.0-or-later\n# SPDX-FileCopyrightText: 2026 Bodo Steffen\n#\n# Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt\n' >"$tmp/bad.sh"
    if (cd "$tmp" && guard_license_headers >/dev/null); then result=1; fi
    rm -rf "$tmp"
    return "$result"
}

run_guards() {
    if self_test_transport_guard; then ok "guard self-test: transport"; else fail "guard self-test: transport guard does not detect a known-bad sample"; fi
    if self_test_header_guard; then ok "guard self-test: licence header"; else fail "guard self-test: licence-header guard misjudges a known sample"; fi
    if guard_transport_errors; then ok "transport-error guard"; else fail "transport-error guard"; fi
    if guard_license_headers; then ok "licence-header guard"; else fail "licence-header guard"; fi
}

# ── Gradle gates ─────────────────────────────────────────────────────────────
run_gradle() {
    if [ -z "${ANDROID_HOME:-}" ] && [ ! -f local.properties ] && [ -d "$HOME/Library/Android/sdk" ]; then
        export ANDROID_HOME="$HOME/Library/Android/sdk"
    fi
    # --continue: report every red gate in one run, not just the first.
    # koverVerifyDebug: no module below its coverage ratchet
    # (config/quality/coverage-baseline.properties).
    if ./gradlew --continue testDebugUnitTest koverVerifyDebug :app:verifyRoborazziDebug detekt ktlintCheck \
        :app:lintDebug; then
        ok "gradle: unit tests, coverage ratchet, snapshots, detekt, ktlint, lint"
    else
        fail "gradle: unit tests, coverage ratchet, snapshots, detekt, ktlint or lint (see output above)"
    fi

    # Modules with production code but not a single unit test run.
    local untested="" dir
    for dir in $(find . -path '*/src/main/kotlin' -not -path './build-logic/*' -not -path '*/build/*' | sed 's|/src/main/kotlin||' | sort); do
        case "$dir" in ./baselineprofile) continue ;; esac
        if ! ls "$dir"/build/test-results/testDebugUnitTest/*.xml >/dev/null 2>&1 &&
            ! ls "$dir"/build/test-results/test/*.xml >/dev/null 2>&1; then
            untested="${untested} ${dir#./}"
        fi
    done
    if [ -n "$untested" ]; then
        printf '⚠ modules without unit tests:%s\n' "$untested"
    fi
}

run_guards
if [ "${1:-}" != "--guards" ]; then
    run_gradle
fi

echo
if [ ${#failed[@]} -gt 0 ]; then
    printf 'Check RED – %d gate(s) failed:\n' "${#failed[@]}"
    printf '  - %s\n' "${failed[@]}"
    exit 1
fi
echo "Check GREEN"
