#!/usr/bin/env bash
set -euo pipefail
test "${GITHUB_ACTIONS:-}" = 'true'
test "${RUNNER_ENVIRONMENT:-}" = 'github-hosted'
test "${GITHUB_REPOSITORY:-}" = 'WeepingAngeIs/zSteller-mobs-'
test "${GITHUB_REF:-}" = 'refs/heads/codex/stellar-mobs-20261130'
test "${STELLAR_EDITOR_PROFILE:-}" = 'standalone'
test "${STELLAR_TEST_JAR_SHA256:-}" = '79cf5657cc147433eba8eca2b9badf571cefcacb5b924229b307cf3614ae2e4b'
jar_path="$(realpath candidate/stellar-mobs-0.1.0-test.7.jar)"
echo "$STELLAR_TEST_JAR_SHA256  $jar_path" | sha256sum --check
test "$(stat -c%s "$jar_path")" = '142368'
test ! -e runs/editor-server/editor-fixture
test ! -e runs/editor-server/stellar-editor-evidence
gradle_args=(--no-daemon "-PstellarEvidenceJar=$jar_path" -PoperatorPersistence)
mkdir -p evidence-output/persistence runs/editor-server
cat > runs/editor-server/eula.txt <<'EOF'
eula=true
EOF
cat > runs/editor-server/server.properties <<'EOF'
online-mode=false
server-ip=127.0.0.1
server-port=25565
level-name=editor-fixture
level-type=minecraft:flat
generator-settings={"biome":"minecraft:plains","layers":[{"block":"minecraft:air","height":1}],"lakes":false,"features":false,"structure_overrides":[]}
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
motd=Disposable Stellar operator setting persistence fixture
EOF
sudo apt-get update -qq
sudo apt-get install -y xvfb libgl1-mesa-dri libopenal1
# Compile only the observer/native-input fixture against the retained package.
gradle "${gradle_args[@]}" compileEvidenceJava processEvidenceResources > evidence-output/persistence-compile.log 2>&1 || {
  tail -100 evidence-output/persistence-compile.log; exit 1;
}
client_dir="$(mktemp -d /tmp/stellar-persistence-client.XXXXXX)"
rsync -a --exclude='.git' --exclude='runs' --exclude='evidence-output' ./ "$client_dir/"
server_pid=''
boot=0
collect() {
  if [ "$boot" = '0' ]; then return; fi
  local target="evidence-output/persistence/boot-$boot"
  mkdir -p "$target/client" "$target/server" "$target/client-logs" "$target/server-logs"
  cp -a "$client_dir/runs/editor-client-$boot/stellar-editor-evidence/". "$target/client/" 2>/dev/null || true
  cp runs/editor-server/stellar-editor-evidence/server.json "$target/server/" 2>/dev/null || true
  cp runs/editor-server/stellar-editor-evidence/server-events.jsonl "$target/server/" 2>/dev/null || true
  cp "runs/editor-server/stellar-editor-evidence/persistence-server-$boot.json" "$target/server/" 2>/dev/null || true
  cp runs/editor-server/stellar-editor-evidence/persistence-checkpoint.json "$target/server/" 2>/dev/null || true
  cp -a "$client_dir/runs/editor-client-$boot/logs/". "$target/client-logs/" 2>/dev/null || true
  cp -a runs/editor-server/logs/. "$target/server-logs/" 2>/dev/null || true
}
cleanup() {
  collect
  # Failure cleanup is never counted as the successful normal restart.
  if [ -n "$server_pid" ]; then
    kill "$server_pid" 2>/dev/null || true
    pkill -f 'net.neoforged.devlaunch.Main.*' 2>/dev/null || true
  fi
}
trap cleanup EXIT
for boot in 1 2; do
  if [ "$boot" = '2' ]; then
    # Check the complete retained world byte inventory before the next JVM.
    # No generated world/player binary is uploaded, restored or rewritten here.
    python3 - <<'PY'
import hashlib, json
from pathlib import Path
world = Path('runs/editor-server/editor-fixture')
saved = json.loads(Path('evidence-output/persistence/boot-1/normal-save.json').read_text())
actual = [{'file': str(p.relative_to(world)), 'bytes': p.stat().st_size,
           'sha256': hashlib.sha256(p.read_bytes()).hexdigest()}
          for p in sorted(world.rglob('*')) if p.is_file()]
assert actual == saved['files'], 'Saved world changed between clean stop and restart'
Path('evidence-output/persistence/pre-restart.json').write_text(json.dumps({
    'sameWorldInventory': True, 'worldRecreated': False, 'configRewritten': False,
    'files': actual}, indent=2) + '\n')
PY
  fi
  mkdir -p "$client_dir/runs/editor-client-$boot"
  cat > "$client_dir/runs/editor-client-$boot/options.txt" <<'EOF'
onboardAccessibility:false
pauseOnLostFocus:false
tutorialStep:none
guiScale:2
EOF
  server_log="evidence-output/persistence-server-$boot-console.log"
  client_log="evidence-output/persistence-client-$boot-console.log"
  gradle "${gradle_args[@]}" "-PoperatorPersistenceBoot=$boot" runEditorFlowServer > "$server_log" 2>&1 &
  server_pid=$!
  for attempt in $(seq 1 180); do
    if grep -qF 'Done (' "$server_log"; then break; fi
    if ! kill -0 "$server_pid" 2>/dev/null; then tail -100 "$server_log"; exit 1; fi
    sleep 2
  done
  grep -qF 'Done (' "$server_log"
  set +e
  (cd "$client_dir" && timeout 360s xvfb-run -a -s '-screen 0 1280x960x24' gradle "${gradle_args[@]}" "-PoperatorPersistenceBoot=$boot" runEditorFlowClient) > "$client_log" 2>&1
  client_exit=$?
  set -e
  collect
  if [ "$client_exit" -ne 0 ]; then tail -100 "$client_log"; exit "$client_exit"; fi
  test -f "evidence-output/persistence/boot-$boot/client/editor-complete.json"
  for attempt in $(seq 1 120); do
    if ! kill -0 "$server_pid" 2>/dev/null; then break; fi
    sleep 1
  done
  if kill -0 "$server_pid" 2>/dev/null; then echo 'Normal server stop did not finish' >&2; exit 1; fi
  wait "$server_pid"
  server_pid=''
  grep -qF "STELLAR_OPERATOR_PERSISTENCE_NORMAL_STOP boot=$boot" "$server_log"
  grep -qF 'Saving chunks for level' "$server_log"
  collect
  STELLAR_OBSERVED_BOOT="$boot" python3 - <<'PY'
import hashlib, json, os
from pathlib import Path
boot = int(os.environ['STELLAR_OBSERVED_BOOT'])
world = Path('runs/editor-server/editor-fixture')
paths = sorted(p for p in world.rglob('*') if p.is_file())
assert 1 < len(paths) < 2048, 'Unexpected generated world inventory size'
files = [{'file': str(p.relative_to(world)), 'bytes': p.stat().st_size,
          'sha256': hashlib.sha256(p.read_bytes()).hexdigest()} for p in paths]
for name in ['level.dat', 'serverconfig/stellarmobs.json']:
    assert any(f['file'] == name and f['bytes'] > 0 for f in files)
Path(f'evidence-output/persistence/boot-{boot}/normal-save.json').write_text(json.dumps({
    'boot': boot, 'normalServerProcessExit': True, 'forcedKillUsedForRestart': False,
    'files': files}, indent=2) + '\n')
print('Verified normal dedicated-server exit and saved file inventory for boot', boot)
PY
done
