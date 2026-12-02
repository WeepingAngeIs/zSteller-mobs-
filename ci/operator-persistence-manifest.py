"""Validate only one native operator setting across two ordinary server JVMs."""
import hashlib
import json
import os
import struct
from pathlib import Path

assert os.environ.get('GITHUB_ACTIONS') == 'true'
assert os.environ.get('RUNNER_ENVIRONMENT') == 'github-hosted'
assert os.environ.get('GITHUB_REPOSITORY') == 'WeepingAngeIs/zSteller-mobs-'
assert os.environ.get('GITHUB_REF') == 'refs/heads/codex/stellar-mobs-20261130'
root = Path('evidence-output')
root.mkdir(exist_ok=True)
sha = '79cf5657cc147433eba8eca2b9badf571cefcacb5b924229b307cf3614ae2e4b'
failures, frames, boots = [], [], []


def require(value, message):
    if not value:
        failures.append(message)


def read(path):
    try:
        return json.loads(path.read_text())
    except (OSError, ValueError) as exc:
        failures.append(f'{path}: {exc}')
        return {}


candidate = Path('candidate/stellar-mobs-0.1.0-test.7.jar')
require(candidate.is_file() and candidate.stat().st_size == 142368
        and hashlib.sha256(candidate.read_bytes()).hexdigest() == sha, 'Exact candidate bytes unavailable')
require(os.getenv('STELLAR_OUTCOME_PERSISTENCE') == 'success', 'Hosted persistence scenario incomplete')
for boot in (1, 2):
    folder = root / f'persistence/boot-{boot}'
    client = read(folder / 'client/editor-complete.json')
    server = read(folder / 'server/server.json')
    persistence = read(folder / f'server/persistence-server-{boot}.json')
    saved = read(folder / 'normal-save.json')
    boots.append({'client': client, 'server': server, 'persistence': persistence, 'save': saved})
    require(client.get('status') == 'passed' and client.get('boot') == boot
            and server.get('status') == 'observed' and server.get('errors') == []
            and persistence.get('phase') == 'passed' and persistence.get('boot') == boot
            and persistence.get('errors') == [], f'Boot {boot}: incomplete runtime verdict')
    require(persistence.get('normalStopRequested') is True and saved.get('normalServerProcessExit') is True
            and saved.get('forcedKillUsedForRestart') is False, f'Boot {boot}: missing normal server process exit')
    metadata = server.get('metadata', {})
    require(metadata.get('versions') == {'minecraft': '1.21.1', 'neoforge': '21.1.249',
            'stellarmobs': '0.1.0-test.7', 'stellarmobsevidence': '0.1.0-test.7'}
            and str(metadata.get('javaRuntime', '')).startswith('21.'), f'Boot {boot}: wrong runtime pins')
    require(metadata.get('commit') == os.getenv('GITHUB_SHA') and metadata.get('githubRunId') == os.getenv('GITHUB_RUN_ID')
            and metadata.get('githubRunAttempt') == os.getenv('GITHUB_RUN_ATTEMPT')
            and metadata.get('profile') == 'standalone' and metadata.get('dedicatedServer') is True
            and metadata.get('serverIp') == '127.0.0.1', f'Boot {boot}: wrong hosted fixture identity')
    for identity in (metadata.get('loadedProductionArtifact', {}), client.get('productionArtifact', {}), persistence.get('loadedProductionArtifact', {})):
        require(identity.get('loadedJarSha256') == sha and identity.get('matchedWorkflowJar') is True, f'Boot {boot}: loaded JAR differs')
    require(server.get('spawnEvents') == [] and all(o.get('spawnedMobs') == [] for o in server.get('snapshots', [])), 'Unexpected repeated spawn scenario')
    for observation in server.get('snapshots', []):
        require(observation.get('activeMatchesDisk') is True and observation.get('safeguardsUnchanged') is True
                and observation.get('validation') == [] and observation.get('permissionLevel') == 2
                and observation.get('active', {}).get('enabled') is False, f'Boot {boot}: authoritative rule/safeguard mismatch')
    replies = client.get('operatorReplies', [])
    saves = [r for r in replies if r.get('message', '').startswith('Saved.')]
    require(len(saves) == (1 if boot == 1 else 0) and len(replies) == (2 if boot == 1 else 1), f'Boot {boot}: extra/missing operator requests')
    inputs = client.get('nativeInputs', [])
    require(sum(i.get('kind') == 'native_key_mapping' for i in inputs) == 1, f'Boot {boot}: native K entry not used once')
    require(sum(i.get('kind') == 'native_mouse_click' and i.get('detail', {}).get('label') == 'Apply' for i in inputs)
            == (1 if boot == 1 else 0), f'Boot {boot}: incorrect native Apply count')
    typed = [i.get('detail', {}) for i in inputs if i.get('kind') == 'native_text_input']
    require((len(typed) == 1 and typed[0].get('label') == 'Spawn chance' and typed[0].get('value') == '0.375')
            if boot == 1 else typed == [], f'Boot {boot}: unrelated field edited')
    require(not any(i.get('detail', {}).get('label') in ('Reload', 'R') for i in inputs), 'Reload matrix unexpectedly repeated')
    captures = client.get('captures', [])
    require(len(captures) == 1, f'Boot {boot}: one original native editor frame required')
    for capture in captures:
        path = folder / 'client' / capture.get('file', 'missing')
        try:
            data = path.read_bytes()
            require(data[:8] == b'\x89PNG\r\n\x1a\n' and struct.unpack('>II', data[16:24]) == (1280, 960)
                    and hashlib.sha256(data).hexdigest() == capture.get('sha256'), f'Boot {boot}: original framebuffer mismatch')
            require(capture.get('originalFramebuffer') is True and capture.get('screen') == 'dev.anya.stellarmobs.client.StellarAdminScreen'
                    and capture.get('visibleSpawnChance') == '0.375' and capture.get('guiScaleActual') == 2,
                    f'Boot {boot}: actual native field not visible')
            require(capture.get('nativeEditorReply', {}).get('config', {}).get('spawnChance') == .375
                    and capture.get('nativeEditorReply', {}).get('config', {}).get('revision') == 1, 'Native editor did not restore exact setting/revision')
            frames.append({'boot': boot, 'file': str(path.relative_to(root)), 'sha256': capture.get('sha256')})
        except (OSError, ValueError, struct.error) as exc:
            failures.append(f'Boot {boot}: capture unavailable: {exc}')

first, second = boots
checkpoint = first['persistence'].get('checkpoint', {})
require(checkpoint and checkpoint == second['persistence'].get('checkpoint'), 'Checkpoint changed across restart')
original, expected = checkpoint.get('originalConfig', {}), checkpoint.get('savedConfig', {})
require(original.get('revision') == 0 and original.get('spawnChance') != .375
        and expected.get('revision') == 1 and expected.get('spawnChance') == .375, 'Requested one-setting transition missing')
strip = lambda c: {k: v for k, v in c.items() if k not in ('spawnChance', 'revision')}
require(strip(original) == strip(expected) and expected.get('enabled') is False, 'Unrelated rules changed')
require(second['persistence'].get('initialConfig') == expected, 'New JVM did not load saved config before editor')
require(first['persistence'].get('processId') != second['persistence'].get('processId')
        and first['persistence'].get('bootNonce') != second['persistence'].get('bootNonce')
        and first['persistence'].get('processStartMillis', 0) < second['persistence'].get('processStartMillis', 0), 'Distinct later dedicated server not proven')
comparison = second['persistence'].get('restartComparison', {})
require(len(comparison) == 8 and all(v is True for v in comparison.values()), 'World/config restart comparison incomplete')
before_restart = read(root / 'persistence/pre-restart.json')
require(before_restart.get('sameWorldInventory') is True and before_restart.get('worldRecreated') is False
        and before_restart.get('configRewritten') is False and before_restart.get('files') == first['save'].get('files'), 'Saved world was replaced between JVMs')
for result in boots:
    disk = [f for f in result['save'].get('files', []) if f.get('file') == 'serverconfig/stellarmobs.json']
    require(len(disk) == 1 and disk[0].get('sha256') == checkpoint.get('configSha256')
            == result['persistence'].get('configSha256'), 'Saved config bytes changed across normal stop/restart')
manifest = {
    'status': 'passed' if not failures else 'failed', 'failures': failures,
    'candidate': candidate.name, 'bytes': 142368, 'sha256': sha,
    'candidateSourceCommit': '401e9ea856f76876bb1ec240996140aac5c3d327',
    'candidateBuildRun': '46985598570', 'candidateArtifact': '15663125373',
    'fixtureCommit': os.getenv('GITHUB_SHA'), 'run': os.getenv('GITHUB_RUN_ID'), 'attempt': os.getenv('GITHUB_RUN_ATTEMPT'),
    'productionRebuilt': False, 'productionChanged': False, 'naturalSpawnRerun': False, 'uiMatrixRepeated': False,
    'profile': 'standalone', 'javaRuntime': second['server'].get('metadata', {}).get('javaRuntime'),
    'setting': {'name': 'spawnChance', 'original': original.get('spawnChance'), 'saved': expected.get('spawnChance'),
                'restored': second['persistence'].get('initialConfig', {}).get('spawnChance'), 'revision': expected.get('revision'),
                'configSha256': checkpoint.get('configSha256')},
    'restartComparison': comparison, 'frames': frames,
    'coverage': 'One native op2 K/Apply edit, exact disk persistence, normal dedicated-server process exit, same generated world/config, distinct later JVM and reopened native K editor without another save.',
    'notCovered': ['natural spawn rules or full UI matrix rerun', 'full Unyielding pack/replacement parity', 'crash recovery or storage failure', 'integration or backpack behavior'],
}
(root / 'operator-persistence-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
print(json.dumps(manifest, indent=2))
raise SystemExit(bool(failures))
