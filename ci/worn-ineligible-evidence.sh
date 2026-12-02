#!/usr/bin/env bash
set -euo pipefail
test "${GITHUB_ACTIONS:-}" = 'true'
test "${RUNNER_ENVIRONMENT:-}" = 'github-hosted'
test "${GITHUB_REPOSITORY:-}" = 'WeepingAngeIs/zSteller-mobs-'
test "${GITHUB_REF:-}" = 'refs/heads/codex/stellar-mobs-20261130'
jar_path="$(realpath baseline/stellar-mobs-0.1.0-test.4.jar)"
test -n "${STELLAR_TEST_JAR_SHA256:-}"
echo "$STELLAR_TEST_JAR_SHA256  $jar_path" | sha256sum --check
dependency_path="$(realpath baseline/store-it/anya-storage-plus-0.3.0-beta.9-camera.jar)"
echo "$STELLAR_STORE_IT_SHA256  $dependency_path" | sha256sum --check
gradle_args=(--no-daemon "-PstellarEvidenceJar=$jar_path" "-PstoreItEvidenceJar=$dependency_path" "-PaccessoriesEvidenceJar=$(realpath baseline/dependencies/accessories-neoforge-1.1.0-beta.53+1.21.1.jar)" "-PowoEvidenceJar=$(realpath baseline/dependencies/owo-lib-neoforge-0.12.15.5-beta.1+1.21.jar)")
test ! -e runs/worn-ineligible-server/worn-ineligible-fixture
mkdir -p evidence-output/worn-ineligible runs/worn-ineligible-server
cat > runs/worn-ineligible-server/eula.txt <<'EOF'
eula=true
EOF
cat > runs/worn-ineligible-server/server.properties <<'EOF'
online-mode=false
server-ip=127.0.0.1
server-port=25565
level-name=worn-ineligible-fixture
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
motd=Disposable Stellar Store It conservation fixture
EOF
sudo apt-get update -qq
sudo apt-get install -y xvfb libgl1-mesa-dri libopenal1
# Compile only evidence against the hosted production candidate.
gradle "${gradle_args[@]}" compileEvidenceJava processEvidenceResources > evidence-output/worn-ineligible-compile.log 2>&1 || {
  tail -100 evidence-output/worn-ineligible-compile.log; exit 1;
}
client_dir="$(mktemp -d /tmp/stellar-worn-ineligible-client.XXXXXX)"
rsync -a --exclude='.git' --exclude='runs' --exclude='evidence-output' ./ "$client_dir/"
server_pid=''
boot=0
collect() {
  if [ "$boot" = '0' ]; then return; fi
  target="evidence-output/worn-ineligible/boot-$boot"
  mkdir -p "$target/client" "$target/server"
  cp -a "$client_dir/runs/worn-ineligible-client-$boot/worn-ineligible-evidence/". "$target/client/" 2>/dev/null || true
  cp "runs/worn-ineligible-server/worn-ineligible-evidence/server-$boot.json" "$target/server/" 2>/dev/null || true
  cp "runs/worn-ineligible-server/worn-ineligible-evidence/server-$boot-events.jsonl" "$target/server/" 2>/dev/null || true
  cp runs/worn-ineligible-server/worn-ineligible-evidence/checkpoint.json "$target/server/" 2>/dev/null || true
  mkdir -p "$target/client-logs" "$target/server-logs"
  cp -a "$client_dir/runs/worn-ineligible-client-$boot/logs/". "$target/client-logs/" 2>/dev/null || true
  cp -a runs/worn-ineligible-server/logs/. "$target/server-logs/" 2>/dev/null || true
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
  mkdir -p "$client_dir/runs/worn-ineligible-client-$boot"
  cat > "$client_dir/runs/worn-ineligible-client-$boot/options.txt" <<'EOF'
onboardAccessibility:false
pauseOnLostFocus:false
tutorialStep:none
guiScale:2
EOF
  server_log="evidence-output/worn-ineligible-server-$boot-console.log"
  client_log="evidence-output/worn-ineligible-client-$boot-console.log"
  gradle "${gradle_args[@]}" "-PwornIneligibleBoot=$boot" runWornIneligibleServer > "$server_log" 2>&1 &
  server_pid=$!
  for attempt in $(seq 1 180); do
    if grep -qF 'Done (' "$server_log"; then break; fi
    if ! kill -0 "$server_pid" 2>/dev/null; then tail -100 "$server_log"; exit 1; fi
    sleep 2
  done
  grep -qF 'Done (' "$server_log"
  set +e
  (cd "$client_dir" && timeout 420s xvfb-run -a -s '-screen 0 1280x960x24' gradle "${gradle_args[@]}" "-PwornIneligibleBoot=$boot" runWornIneligibleClient) > "$client_log" 2>&1
  client_exit=$?
  set -e
  collect
  if [ "$client_exit" -ne 0 ]; then tail -100 "$client_log"; exit "$client_exit"; fi
  test -f "evidence-output/worn-ineligible/boot-$boot/client/client-$boot-complete.json"
  # The server fixture requests a normal halt only after the actual client has
  # captured the native inventory and backpack contents. Require full JVM termination/save.
  for attempt in $(seq 1 120); do
    if ! kill -0 "$server_pid" 2>/dev/null; then break; fi
    sleep 1
  done
  if kill -0 "$server_pid" 2>/dev/null; then echo 'Server failed to stop normally' >&2; exit 1; fi
  wait "$server_pid"
  server_pid=''
  grep -qF "STELLAR_WORN_INELIGIBLE_NORMAL_STOP boot=$boot" "$server_log"
  grep -qF 'Saving chunks for level' "$server_log"
  collect
  # Record only hashes of generated world files. World/player data and dependency
  # binaries never enter the uploaded evidence artifact.
  STELLAR_OBSERVED_BOOT="$boot" python3 - <<'PY'
import hashlib, json, os
from pathlib import Path
boot = int(os.environ['STELLAR_OBSERVED_BOOT'])
world = Path('runs/worn-ineligible-server/worn-ineligible-fixture')
paths = [world / 'level.dat', world / 'serverconfig/stellarmobs.json', world / 'data/anya_storage_profiles.dat', *sorted((world / 'entities').glob('*.mca')), *sorted((world / 'playerdata').glob('*.dat'))]
assert len(paths) >= 4 and list((world / 'playerdata').glob('*.dat')), 'No fixture player/subject save'
files = []
for path in paths:
    data = path.read_bytes()
    # Empty entity-region files are recorded but are not sufficient persistence proof.
    # Preserve those entries in the inventory; require actual saved data below.
    assert data or path.suffix == '.mca', f'Required saved file is empty: {path.name}'
    files.append({'file': str(path.relative_to(world)), 'bytes': len(data), 'sha256': hashlib.sha256(data).hexdigest()})
assert any(p['file'].startswith('entities/') and p['bytes'] >= 8192 for p in files), 'No nonempty entity region was saved'
out = Path(f'evidence-output/worn-ineligible/boot-{boot}/normal-save.json')
out.write_text(json.dumps({'normalServerProcessExit': True, 'forcedKillUsedForRestart': False, 'boot': boot, 'files': files}, indent=2) + '\n')
print('STELLAR_WORN_INELIGIBLE_NORMAL_SAVE', out.read_text())
PY
done
test -f evidence-output/worn-ineligible/boot-2/server/server-2.json
