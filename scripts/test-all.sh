#!/usr/bin/env bash
# Builds and tests EMI Search Plus on every Minecraft version (versions/*.properties) and both loaders.
#
#   scripts/test-all.sh                 everything: build + unit tests, then the in-game self-test per loader
#   scripts/test-all.sh --no-game       only build + unit tests (fast, no game window)
#   scripts/test-all.sh 1.21.1           only these Minecraft versions
#   scripts/test-all.sh --loader fabric only one loader for the in-game self-test
#
# Runs: "fabric" and "neoforge" are the dev clients; "fabric-prod" runs the release jar in the real,
# intermediary-named game (Fabric on 1.21.1 renames vanilla methods, which the dev client can't show).
#
# On Windows run it from Git Bash:  bash scripts/test-all.sh
# The in-game self-test opens a Minecraft dev window for about a minute per run and closes it by itself.
# Its report is <loader>/run/<version>/selftest-report.txt; the full game log is in <loader>/run/<version>/logs/latest.log.
# The finished jars of every version are copied to dist/.
set -u
cd "$(dirname "$0")/.."

GAME=1
LOADERS=(fabric fabric-prod neoforge)
VERSIONS=()
while [ $# -gt 0 ]; do
    case "$1" in
        --no-game) GAME=0 ;;
        --loader) shift; LOADERS=("$1") ;;
        -h|--help) sed -n '2,13p' "$0"; exit 0 ;;
        *) VERSIONS+=("$1") ;;
    esac
    shift
done
if [ ${#VERSIONS[@]} -eq 0 ]; then
    for f in versions/*.properties; do VERSIONS+=("$(basename "$f" .properties)"); done
fi

GAME_TIMEOUT=${GAME_TIMEOUT:-1200}   # seconds per game run (the first run of a version downloads assets)
mkdir -p dist build/test-all
RESULTS=()
FAILED=0

record() { # name status detail
    RESULTS+=("$(printf '%-10s %-22s %-5s %s' "$1" "$2" "$3" "$4")")
    [ "$3" = "PASS" ] || FAILED=1
}

for v in "${VERSIONS[@]}"; do
    log="build/test-all/build-$v.log"
    echo "==> $v: build + unit tests"
    if ./gradlew clean build -Pmc="$v" --console=plain >"$log" 2>&1; then
        tests=$(grep -ho 'tests="[0-9]*"' common/build/test-results/test/*.xml 2>/dev/null | grep -o '[0-9]*' | awk '{s+=$1} END {print s+0}')
        record "$v" "build + unit tests" PASS "$tests unit tests"
        cp fabric/build/libs/emi-search-plus-*-fabric.jar neoforge/build/libs/emi-search-plus-*-neoforge.jar dist/
    else
        record "$v" "build + unit tests" FAIL "see $log"
        continue
    fi

    [ $GAME = 1 ] || continue
    for loader in "${LOADERS[@]}"; do
        case "$loader" in
            fabric-prod) task=":fabric:prodClient"; report="fabric/run/prod-$v/selftest-report.txt" ;;
            *) task=":$loader:runClient"; report="$loader/run/$v/selftest-report.txt" ;;
        esac
        glog="build/test-all/game-$loader-$v.log"
        rm -f "$report"
        echo "==> $v: in-game self-test on $loader (a game window opens and closes by itself)"
        timeout "$GAME_TIMEOUT" ./gradlew "$task" -Pmc="$v" -Pselftest --console=plain >"$glog" 2>&1
        code=$?
        if [ -f "$report" ] && grep -q '^RESULT PASS' "$report"; then
            record "$v" "game: $loader" PASS "$(grep -c '^PASS' "$report") checks"
        elif [ -f "$report" ]; then
            record "$v" "game: $loader" FAIL "$(grep -c '^FAIL' "$report") failed, see $report"
            grep '^FAIL' "$report" | sed 's/^/             /'
        elif [ $code = 124 ]; then
            record "$v" "game: $loader" FAIL "timed out after ${GAME_TIMEOUT}s, see $glog"
        else
            record "$v" "game: $loader" FAIL "no report (crash?), see $glog and the logs/ folder next to $report"
        fi
    done
done

echo
echo "Version    Step                   Result"
printf '%s\n' "${RESULTS[@]}"
echo
[ $FAILED = 0 ] && echo "ALL PASSED. Jars in dist/." || echo "SOME STEPS FAILED."
exit $FAILED
