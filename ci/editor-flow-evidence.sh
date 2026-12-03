#!/usr/bin/env bash
set -euo pipefail
# This fixture may run only on an ordinary GitHub-hosted Actions runner.
test "${GITHUB_ACTIONS:-}" = 'true'
test "${RUNNER_ENVIRONMENT:-}" = 'github-hosted'
test "${GITHUB_REPOSITORY:-}" = 'WeepingAngeIs/zSteller-mobs-'
test "${GITHUB_REF:-}" = 'refs/heads/codex/stellar-mobs-20261130'
jar_path="$(realpath "${STELLAR_EDITOR_SUBJECT_JAR:-baseline/stellar-mobs-0.1.0-test.1.jar}")"
test -f "$jar_path"
echo "$STELLAR_TEST_JAR_SHA256  $jar_path" | sha256sum --check
gradle_args=(--no-daemon "-PstellarEvidenceJar=$jar_path")
case "${STELLAR_EDITOR_PROFILE:-}" in
  standalone) ;;
  opac033) gradle_args+=(-PwithOpac) ;;
  *) echo 'Unknown focused editor profile' >&2; exit 1 ;;
esac
if [ "${STELLAR_EDITOR_EXPECT_FIX:-false}" = 'true' ]; then
  gradle_args+=(-PeditorExpectFix)
fi
if [ "${STELLAR_EDITOR_VISIBILITY:-false}" = 'true' ]; then
  gradle_args+=(-PeditorVisibility)
fi
if [ "${STELLAR_EDITOR_VISIBILITY_COMPACT_ONLY:-false}" = 'true' ]; then
  test "${STELLAR_EDITOR_VISIBILITY:-false}" = 'true'
  gradle_args+=(-PeditorVisibilityCompactOnly)
fi
if [ "${STELLAR_EDITOR_BANNER_ONLY:-false}" = 'true' ]; then
  test "${STELLAR_EDITOR_VISIBILITY:-false}" = 'true'
  gradle_args+=(-PeditorBanner)
fi
if [ "${STELLAR_OPERATOR_NATURAL:-false}" = 'true' ] || [ "${STELLAR_ENTITY_EXCLUSION:-false}" = 'true' ] || [ "${STELLAR_TRAIT_COUNT:-false}" = 'true' ]; then
  test "${STELLAR_EDITOR_PROFILE:-}" = 'standalone'
  test "${STELLAR_TEST_JAR_SHA256:-}" = '79cf5657cc147433eba8eca2b9badf571cefcacb5b924229b307cf3614ae2e4b'
  test "$(stat -c%s "$jar_path")" = '142368'
  test ! -e runs/editor-server/editor-fixture
  if [ "${STELLAR_TRAIT_COUNT:-false}" = 'true' ]; then
    test "${STELLAR_OPERATOR_NATURAL:-false}" = 'false'
    test "${STELLAR_ENTITY_EXCLUSION:-false}" = 'false'
    gradle_args+=(-PtraitCount)
  elif [ "${STELLAR_ENTITY_EXCLUSION:-false}" = 'true' ]; then
    test "${STELLAR_OPERATOR_NATURAL:-false}" = 'false'
    gradle_args+=(-PentityExclusion)
  else
    gradle_args+=(-PoperatorNatural)
  fi
fi
mkdir -p evidence-output/editor runs/editor-server
cat > runs/editor-server/eula.txt <<'EOF'
eula=true
EOF
cat > runs/editor-server/server.properties <<'EOF'
online-mode=false
server-ip=127.0.0.1
server-port=25565
level-name=editor-fixture
level-type=minecraft:flat
generate-structures=false
spawn-protection=0
view-distance=4
simulation-distance=4
max-players=1
difficulty=normal
allow-flight=true
sync-chunk-writes=true
enable-command-block=false
op-permission-level=2
motd=Disposable Stellar editor regression fixture
EOF
if [ "${STELLAR_OPERATOR_NATURAL:-false}" = 'true' ] || [ "${STELLAR_ENTITY_EXCLUSION:-false}" = 'true' ] || [ "${STELLAR_TRAIT_COUNT:-false}" = 'true' ]; then
  # The previously proven natural-spawn arena in a generated air-flat world.
  # No command-generated subject, private world, or prewritten Stellar preset.
  sed -i 's/view-distance=4/view-distance=6/; s/simulation-distance=4/simulation-distance=6/' runs/editor-server/server.properties
  cat >> runs/editor-server/server.properties <<'EOF'
generator-settings={"biome":"minecraft:plains","layers":[{"block":"minecraft:air","height":1}],"lakes":false,"features":false,"structure_overrides":[]}
EOF
fi
sudo apt-get update -qq
sudo apt-get install -y xvfb libgl1-mesa-dri libopenal1
# Compile only the independent observer/input fixture against the downloaded JAR.
# No production rebuild is used as the baseline subject.
gradle "${gradle_args[@]}" compileEvidenceJava processEvidenceResources > evidence-output/editor-compile.log 2>&1 || {
  tail -100 evidence-output/editor-compile.log; exit 1;
}
client_dir="$(mktemp -d /tmp/stellar-editor-client.XXXXXX)"
rsync -a --exclude='.git' --exclude='runs' --exclude='evidence-output' ./ "$client_dir/"
mkdir -p "$client_dir/runs/editor-client"
cat > "$client_dir/runs/editor-client/options.txt" <<'EOF'
onboardAccessibility:false
pauseOnLostFocus:false
tutorialStep:none
guiScale:2
EOF
server_pid=''
collect() {
  mkdir -p evidence-output/editor/client evidence-output/editor/server
  cp -a "$client_dir/runs/editor-client/stellar-editor-evidence/". evidence-output/editor/client/ 2>/dev/null || true
  cp -a runs/editor-server/stellar-editor-evidence/. evidence-output/editor/server/ 2>/dev/null || true
  cp -a "$client_dir/runs/editor-client/logs" evidence-output/editor/client-logs 2>/dev/null || true
  cp -a runs/editor-server/logs evidence-output/editor/server-logs 2>/dev/null || true
}
cleanup() {
  collect
  if [ -n "$server_pid" ]; then kill "$server_pid" 2>/dev/null || true; fi
  # Both launchers belong exclusively to this disposable hosted job.
  pkill -f 'net.neoforged.devlaunch.Main.*' 2>/dev/null || true
}
trap cleanup EXIT
gradle "${gradle_args[@]}" runEditorFlowServer > evidence-output/editor-server-console.log 2>&1 &
server_pid=$!
for attempt in $(seq 1 180); do
  if grep -qF 'Done (' evidence-output/editor-server-console.log; then break; fi
  if ! kill -0 "$server_pid" 2>/dev/null; then tail -100 evidence-output/editor-server-console.log; exit 1; fi
  sleep 2
done
grep -qF 'Done (' evidence-output/editor-server-console.log
set +e
(cd "$client_dir" && timeout 540s xvfb-run -a -s '-screen 0 1280x960x24' gradle "${gradle_args[@]}" runEditorFlowClient) > evidence-output/editor-client-console.log 2>&1
client_exit=$?
set -e
collect
if [ "$client_exit" -ne 0 ]; then tail -100 evidence-output/editor-client-console.log; exit "$client_exit"; fi
test -f evidence-output/editor/client/editor-complete.json
test -f evidence-output/editor/server/server.json
test -n "$(find evidence-output/editor/client -name '*.png' -print -quit)"
