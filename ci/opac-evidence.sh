#!/usr/bin/env bash
set -euo pipefail
command -v grep >/dev/null
mkdir -p evidence-output/opac runs/opac-dedicated
cat > runs/opac-dedicated/eula.txt <<'EOF'
eula=true
EOF
cat > runs/opac-dedicated/server.properties <<'EOF'
online-mode=false
server-ip=127.0.0.1
server-port=25566
level-type=minecraft:flat
generate-structures=false
spawn-protection=0
view-distance=3
simulation-distance=3
max-players=1
difficulty=normal
allow-flight=true
sync-chunk-writes=true
enable-command-block=false
motd=Stellar Mobs isolated OPAC evidence
EOF
# This is the runner's own generated output, never a player world or user file.
rm -f runs/opac-dedicated/stellar-opac-evidence/result.json evidence-output/opac/result.json
set +e
timeout --kill-after=20s 420s gradle --no-daemon -PwithOpac=true runOpacEvidenceServer 2>&1 | tee evidence-output/opac-dedicated.log
server_exit=${PIPESTATUS[0]}
set -e
cp -a runs/opac-dedicated/logs evidence-output/opac/server-logs 2>/dev/null || true
cp -a runs/opac-dedicated/crash-reports evidence-output/opac/crash-reports 2>/dev/null || true
cp runs/opac-dedicated/stellar-opac-evidence/result.json evidence-output/opac/result.json 2>/dev/null || true
if [ "$server_exit" -ne 0 ]; then exit "$server_exit"; fi
grep -E 'STELLAR_OPAC_CLAIM_TEST: EXECUTED_PASS.*directional_current_target' evidence-output/opac-dedicated.log
python3 - <<'PY'
import json, os, pathlib

result = json.loads(pathlib.Path('evidence-output/opac/result.json').read_text())
expected = {
    'status': 'passed', 'scenario': 'opac_claim_boundary', 'opacVersion': '0.33.0',
    'dedicatedServer': True, 'profileCachePresent': True,
    'commit': os.environ['GITHUB_SHA'], 'githubRunId': os.environ['GITHUB_RUN_ID'],
    'githubRunAttempt': os.environ['GITHUB_RUN_ATTEMPT'],
    'testJarSha256': os.environ['STELLAR_TEST_JAR_SHA256'],
}
for key, value in expected.items():
    if result.get(key) != value:
        raise SystemExit(f'OPAC result mismatch: {key}')
artifact = result.get('loadedProductionArtifact', {})
if artifact.get('loadedJarSha256') != expected['testJarSha256'] or artifact.get('matchedWorkflowJar') is not True:
    raise SystemExit('OPAC scenario did not load the exact workflow production JAR')
checks = {
    'direct_attack_allowed_outside', 'direct_attack_blocked_inside',
    'actual_splash_applies_outside', 'actual_splash_excludes_inside',
    'pickup_allowed_outside', 'pickup_blocked_inside',
    'directional_current_target_blocked_inside', 'directional_current_target_launches_outside',
}
if set(result.get('checks', [])) != checks or result.get('assertionsPassed', 0) < len(checks):
    raise SystemExit('OPAC scenario report is missing required actual assertions')
print('Validated ordinary dedicated-server OPAC evidence and exact production JAR')
PY
