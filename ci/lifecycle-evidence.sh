#!/usr/bin/env bash
set -euo pipefail
test "${GITHUB_ACTIONS:-}" = 'true'
test "${RUNNER_ENVIRONMENT:-}" = 'github-hosted'
test "${GITHUB_REPOSITORY:-}" = 'WeepingAngeIs/zSteller-mobs-'
test "${GITHUB_REF:-}" = 'refs/heads/codex/stellar-mobs-20261130'
jar_path="$(realpath baseline/stellar-mobs-0.1.0-test.2.jar)"
test "${STELLAR_TEST_JAR_SHA256:-}" = 'ac18b3a21bd16e5c75e120bacc0143d8cdeee96e016779fc60dfcdc2f45626a1'
echo "$STELLAR_TEST_JAR_SHA256  $jar_path" | sha256sum --check
test "$(stat -c%s "$jar_path")" = '131967'
gradle_args=(--no-daemon "-PstellarEvidenceJar=$jar_path")
case "${STELLAR_LIFECYCLE_PROFILE:-}" in
  standalone) ;;
  opac033) gradle_args+=(-PwithOpac) ;;
  infernal12113)
    legacy_path="$(realpath baseline/infernalmobs-1.21.1.3NF.jar)"
    echo "331ce9d68ca4b1358368a825532666a8cf3ca2a0de2f09c953ebe8ba86b58738  $legacy_path" | sha256sum --check
    test "$(stat -c%s "$legacy_path")" = '141468'
    gradle_args+=(-PwithOpac "-PlegacyEvidenceJar=$legacy_path") ;;
  *) echo 'Unknown lifecycle dependency profile' >&2; exit 1 ;;
esac
test ! -e runs/lifecycle-server/lifecycle-fixture
mkdir -p evidence-output/lifecycle runs/lifecycle-server
cat > runs/lifecycle-server/eula.txt <<'EOF'
eula=true
EOF
cat > runs/lifecycle-server/server.properties <<'EOF'
online-mode=false
server-ip=127.0.0.1
server-port=25565
level-name=lifecycle-fixture
level-type=minecraft:flat
generator-settings={"biome":"minecraft:plains","layers":[{"block":"minecraft:air","height":1}],"lakes":false,"features":false,"structure_overrides":[]}
generate-structures=false
spawn-protection=0
view-distance=6
simulation-distance=6
max-players=1
difficulty=normal
allow-flight=true
sync-chunk-writes=true
enable-command-block=false
op-permission-level=2
motd=Disposable Stellar natural spawn and restart fixture
EOF
sudo apt-get update -qq
sudo apt-get install -y xvfb libgl1-mesa-dri libopenal1
# Compile only evidence against the exact retained production artifact.
gradle "${gradle_args[@]}" compileEvidenceJava processEvidenceResources > evidence-output/lifecycle-compile.log 2>&1 || {
  tail -100 evidence-output/lifecycle-compile.log; exit 1;
}
client_dir="$(mktemp -d /tmp/stellar-lifecycle-client.XXXXXX)"
rsync -a --exclude='.git' --exclude='runs' --exclude='evidence-output' ./ "$client_dir/"
server_pid=''
boot=0
collect() {
  if [ "$boot" = '0' ]; then return; fi
  target="evidence-output/lifecycle/boot-$boot"
  mkdir -p "$target/client" "$target/server"
  cp -a "$client_dir/runs/lifecycle-client-$boot/lifecycle-evidence/". "$target/client/" 2>/dev/null || true
  cp "runs/lifecycle-server/lifecycle-evidence/server-$boot.json" "$target/server/" 2>/dev/null || true
  cp "runs/lifecycle-server/lifecycle-evidence/server-$boot-events.jsonl" "$target/server/" 2>/dev/null || true
  cp runs/lifecycle-server/lifecycle-evidence/checkpoint.json "$target/server/" 2>/dev/null || true
  mkdir -p "$target/client-logs" "$target/server-logs"
  cp -a "$client_dir/runs/lifecycle-client-$boot/logs/". "$target/client-logs/" 2>/dev/null || true
  cp -a runs/lifecycle-server/logs/. "$target/server-logs/" 2>/dev/null || true
}
cleanup() {
  collect
  if [ -n "$server_pid" ]; then
    # Failure cleanup is never accepted as the passing process restart.
    kill "$server_pid" 2>/dev/null || true
    pkill -f 'net.neoforged.devlaunch.Main.*' 2>/dev/null || true
  fi
}
trap cleanup EXIT
for boot in 1 2; do
  mkdir -p "$client_dir/runs/lifecycle-client-$boot"
  cat > "$client_dir/runs/lifecycle-client-$boot/options.txt" <<'EOF'
onboardAccessibility:false
pauseOnLostFocus:false
tutorialStep:none
guiScale:2
EOF
  server_log="evidence-output/lifecycle-server-$boot-console.log"
  client_log="evidence-output/lifecycle-client-$boot-console.log"
  gradle "${gradle_args[@]}" "-PlifecycleBoot=$boot" runLifecycleServer > "$server_log" 2>&1 &
  server_pid=$!
  for attempt in $(seq 1 180); do
    if grep -qF 'Done (' "$server_log"; then break; fi
    if ! kill -0 "$server_pid" 2>/dev/null; then tail -100 "$server_log"; exit 1; fi
    sleep 2
  done
  grep -qF 'Done (' "$server_log"
  set +e
  (cd "$client_dir" && timeout 540s xvfb-run -a -s '-screen 0 1280x960x24' gradle "${gradle_args[@]}" "-PlifecycleBoot=$boot" runLifecycleClient) > "$client_log" 2>&1
  client_exit=$?
  set -e
  collect
  if [ "$client_exit" -ne 0 ]; then tail -100 "$client_log"; exit "$client_exit"; fi
  test -f "evidence-output/lifecycle/boot-$boot/client/client-$boot-complete.json"
  # The server fixture requests a normal halt only after the actual client has
  # captured the subject and read-only rules. Require full JVM termination/save.
  for attempt in $(seq 1 120); do
    if ! kill -0 "$server_pid" 2>/dev/null; then break; fi
    sleep 1
  done
  if kill -0 "$server_pid" 2>/dev/null; then echo 'Server failed to stop normally' >&2; exit 1; fi
  wait "$server_pid"
  server_pid=''
  grep -qF "STELLAR_LIFECYCLE_NORMAL_STOP boot=$boot" "$server_log"
  grep -qF 'Saving chunks for level' "$server_log"
  collect
  # Record only hashes of generated world files. World/player data and dependency
  # binaries never enter the uploaded evidence artifact.
  STELLAR_OBSERVED_BOOT="$boot" python3 - <<'PY'
import hashlib, json, os
from pathlib import Path
boot = int(os.environ['STELLAR_OBSERVED_BOOT'])
world = Path('runs/lifecycle-server/lifecycle-fixture')
paths = [world / 'level.dat', world / 'serverconfig/stellarmobs.json', *sorted((world / 'entities').glob('*.mca'))]
assert len(paths) >= 3, 'No naturally spawned entity region was saved'
files = []
for path in paths:
    data = path.read_bytes()
    # Discarded, already-observed spawns can leave empty entity-region files.
    # Preserve those entries in the inventory; require actual saved data below.
    assert data or path.suffix == '.mca', f'Required saved file is empty: {path.name}'
    files.append({'file': str(path.relative_to(world)), 'bytes': len(data), 'sha256': hashlib.sha256(data).hexdigest()})
assert any(p['file'].startswith('entities/') and p['bytes'] >= 8192 for p in files), 'No nonempty entity region was saved'
out = Path(f'evidence-output/lifecycle/boot-{boot}/normal-save.json')
out.write_text(json.dumps({'normalServerProcessExit': True, 'forcedKillUsedForRestart': False, 'boot': boot, 'files': files}, indent=2) + '\n')
print('STELLAR_LIFECYCLE_NORMAL_SAVE', out.read_text())
PY
done
test -f evidence-output/lifecycle/boot-2/server/server-2.json
