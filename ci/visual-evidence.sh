#!/usr/bin/env bash
set -euo pipefail
command -v grep >/dev/null
mkdir -p evidence-output runs/visual-server
cat > runs/visual-server/eula.txt <<'EOF'
eula=true
EOF
cat > runs/visual-server/server.properties <<'EOF'
online-mode=false
server-ip=127.0.0.1
server-port=25565
level-type=minecraft:flat
generate-structures=false
spawn-protection=0
view-distance=5
simulation-distance=5
max-players=1
difficulty=normal
allow-flight=true
sync-chunk-writes=true
enable-command-block=false
motd=Stellar Mobs isolated hosted evidence
EOF
sudo apt-get update -qq
sudo apt-get install -y xvfb libgl1-mesa-dri libopenal1
client_dir="$(mktemp -d /tmp/stellar-client.XXXXXX)"
rsync -a --exclude='.git' --exclude='runs' --exclude='evidence-output' ./ "$client_dir/"
# This is a fresh, disposable CI profile. Its first-run accessibility screen can
# hold the normal Quick Play continuation before any connection is attempted.
# Use Minecraft 1.21.1's persisted option instead of bypassing connection/UI APIs.
mkdir -p "$client_dir/runs/visual"
cat > "$client_dir/runs/visual/options.txt" <<'EOF'
onboardAccessibility:false
pauseOnLostFocus:false
tutorialStep:none
EOF
gradle --no-daemon runEvidenceServer > evidence-output/visual-server-console.log 2>&1 &
server_pid=$!
cleanup() {
  kill "$server_pid" 2>/dev/null || true
  pkill -f 'net.neoforged.devlaunch.Main.*' 2>/dev/null || true
}
trap cleanup EXIT
for attempt in $(seq 1 180); do
  if grep -qF 'Done (' evidence-output/visual-server-console.log; then break; fi
  if ! kill -0 "$server_pid" 2>/dev/null; then cat evidence-output/visual-server-console.log; exit 1; fi
  sleep 2
done
grep -qF 'Done (' evidence-output/visual-server-console.log
set +e
(cd "$client_dir" && timeout 420s xvfb-run -a -s '-screen 0 1280x960x24' gradle --no-daemon runEvidenceClient) > evidence-output/visual-client-console.log 2>&1
client_exit=$?
set -e
mkdir -p evidence-output/visual
cp -a "$client_dir/runs/visual/stellar-evidence/". evidence-output/visual/ 2>/dev/null || true
cp -a "$client_dir/runs/visual/logs" evidence-output/visual/client-logs 2>/dev/null || true
cp -a runs/visual-server/logs evidence-output/visual/server-logs 2>/dev/null || true
if [ "$client_exit" -ne 0 ]; then tail -100 evidence-output/visual-client-console.log; exit "$client_exit"; fi
test -f evidence-output/visual/visual-complete.json
test -n "$(find evidence-output/visual/screenshots -name '*.png' -print -quit)"
