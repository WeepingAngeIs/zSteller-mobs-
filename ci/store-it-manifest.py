"""Validate actual execution; a zero Gradle exit or screenshot alone is insufficient."""
import hashlib
import json
import os
import struct
from pathlib import Path

out = Path('evidence-output')
out.mkdir(exist_ok=True)
failures, checks, frames, reports = [], [], [], {}

def require(value, message):
    if not value:
        failures.append(message)

def read(path):
    try:
        return json.loads(path.read_text())
    except Exception as exc:
        failures.append(f'{path}: {exc}')
        return {}

inputs = read(out / 'store-it-inputs.json')
require(os.getenv('STELLAR_OUTCOME_INPUTS') == 'success', 'Exact input verification did not pass')
require(os.getenv('STELLAR_OUTCOME_CLIENT') == 'success', 'Real client/restart step did not pass')
sha = 'be5011315ad96b222ba5e7480d9b48a4433aad433a480222a1fa7389e8ea3a69'
dependency = '7c4efed5b7cc3f93db029ba235d153366848fb33a3cf6b018dd7343281562912'
checks += inputs.get('retainedPassingChecks', [])
require(inputs.get('retainedPartialRun') == '46857644783' and inputs.get('retainedRunOverallPassed') is False, 'Missing honest retained partial-run provenance')
for capture in inputs.get('retainedOriginalFrames', []):
    frames.append('retained-first/store-it/boot-1/client/' + capture['file'])
for boot, expected_frames in ((1, 2), (2, 3)):
    root = out / f'store-it/boot-{boot}'
    server = read(root / f'server/server-{boot}.json')
    client = read(root / f'client/client-{boot}-complete.json')
    saved = read(root / 'normal-save.json')
    reports[str(boot)] = {'server': server, 'client': client, 'normalSave': saved}
    require(server.get('status') == 'passed' and not server.get('errors'), f'Server boot {boot} incomplete')
    require(client.get('status') == 'passed', f'Client boot {boot} incomplete')
    require(saved.get('normalServerProcessExit') and not saved.get('forcedKillUsedForRestart'), f'Boot {boot} did not save normally')
    require(any(f.get('file', '').startswith('playerdata/') and f.get('bytes', 0) > 0 for f in saved.get('files', [])), f'Boot {boot} lacks saved player data hash')
    for label, data in [('server', server.get('metadata', {})), ('client', client)]:
        artifact = data.get('loadedProductionArtifact', {})
        require(artifact.get('matchedWorkflowJar') and artifact.get('loadedJarSha256') == sha, f'{label} boot {boot} wrong Stellar bytes')
        require(data.get('storeIt', {}).get('sha256') == dependency, f'{label} boot {boot} wrong Store It bytes')
        require(str(data.get('run')) == os.getenv('GITHUB_RUN_ID') and data.get('commit') == os.getenv('GITHUB_SHA'), f'{label} boot {boot} wrong provenance')
    checks += server.get('checks', [])
    require(server.get('lastState', {}).get('attacks') == 1, f'Boot {boot} attack event count wrong')
    require(server.get('lastState', {}).get('acceptedHits') == 1, f'Boot {boot} accepted hit count wrong')
    require(server.get('lastState', {}).get('logoutCount') == 1, f'Boot {boot} normal client logout not observed')
    captures = client.get('captures', [])
    require(len(captures) == expected_frames, f'Boot {boot} screenshot count wrong')
    for capture in captures:
        path = root / 'client' / capture['file']
        require(capture.get('originalFramebuffer') and not capture.get('diagnosticOnly'), f'Not an original passing frame: {path}')
        try:
            data = path.read_bytes()
            require(data[:8] == b'\x89PNG\r\n\x1a\n' and struct.unpack('>II', data[16:24]) == (1280, 960), f'Wrong framebuffer dimensions: {path}')
            require(hashlib.sha256(data).hexdigest() == capture.get('sha256'), f'Original screenshot hash mismatch: {path}')
        except Exception as exc:
            failures.append(str(exc))
        frames.append(str(path))
    require(len([e for e in client.get('events', []) if e.get('kind') == 'actual_mouse_attack_input']) == 1, f'Boot {boot} normal mouse input count wrong')
    if boot == 2:
        restart = server.get('restartComparison', {})
        require(restart.get('inventoryAndComponentsEqual') and restart.get('beforePid') != restart.get('afterPid') and restart.get('beforeNonce') != restart.get('afterNonce'), 'No verified new JVM inventory comparison')

required = {
    'packaged_legacy_guard_preserved', 'native_capacity_bounded', 'native_api_rejects_nested_bag_and_out_of_range',
    'native_worn_api_reports_no_unverified_accessory', 'unavailable_fallbacks_remain_disabled',
    'actual_attack_await_first', 'first_attack_moves_exact_stack_to_ordinary_slot',
    'old_native_handle_invalid_after_transfer_1', 'new_native_handle_reads_unchanged_contents_1',
    'actual_attack_await_full',
    'full_inventory_exact_hand_and_all_slots_unchanged', 'restart_exact_saved_player_inventory',
    'restart_exact_config', 'restart_exact_bag_components_and_identity', 'restart_native_container_valid_and_full',
    'restart_no_drop_and_one_exact_bag', 'actual_attack_await_retry', 'retry_after_restart_moves_exact_stack',
    'old_native_handle_invalid_after_transfer_2', 'new_native_handle_reads_unchanged_contents_2',
    'final_one_bag_all_components_offhand_and_no_drop', 'normal_client_logout_observed'
}
observed = {c.get('check') for c in checks if c.get('passed')}
require(required <= observed, f'Missing controls: {sorted(required-observed)}')
manifest = {'outcome': 'EXACT_STORE_IT_CONSERVATION_PASSED' if not failures else 'INCOMPLETE_OR_FAILED',
            'run': os.getenv('GITHUB_RUN_ID'), 'commit': os.getenv('GITHUB_SHA'), 'attempt': os.getenv('GITHUB_RUN_ATTEMPT'),
            'inputs': inputs, 'checks': checks, 'originalClientFrames': len(frames), 'validationFailures': failures,
            'reports': reports, 'coverage': {'actualVanillaClientAttacks': True, 'syntheticFixtureSetup': True,
            'nativePublicContainerApi': True, 'sameStackReferenceWithinProcess': True, 'normalLogoutAndNewJvm': True,
            'wornBackpackInsertion': False, 'protectedDrops': False, 'betterCombat': False, 'rust': False,
            'fullPack': False, 'priorPassingChecksRepeated': False, 'productionRebuilt': False}}
(out / 'store-it-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
print(json.dumps({'outcome': manifest['outcome'], 'checks': len(checks), 'originalFrames': len(frames), 'failures': failures}, indent=2))
raise SystemExit(bool(failures))
