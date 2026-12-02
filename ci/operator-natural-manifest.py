"""Focused exact test.7 runtime evidence, never a production build or UI rerun."""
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
failures = []
sha = '79cf5657cc147433eba8eca2b9badf571cefcacb5b924229b307cf3614ae2e4b'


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
        and hashlib.sha256(candidate.read_bytes()).hexdigest() == sha, 'Exact test.7 package unavailable')
client = read(root / 'editor/client/editor-complete.json')
server = read(root / 'editor/server/server.json')
natural = read(root / 'editor/server/natural-server.json')
require(os.getenv('STELLAR_OUTCOME_NATURAL') == 'success', 'Hosted natural runtime step incomplete')
require(client.get('status') == 'passed' and server.get('status') == 'observed'
        and server.get('errors') == [] and natural.get('phase') == 'passed'
        and natural.get('errors') == [], 'Client/server natural verdict incomplete')
metadata = server.get('metadata', {})
require(metadata.get('versions') == {'minecraft': '1.21.1', 'neoforge': '21.1.249',
        'stellarmobs': '0.1.0-test.7', 'stellarmobsevidence': '0.1.0-test.7'}, 'Unexpected dependency/version')
require(str(metadata.get('javaRuntime', '')).startswith('21.') and metadata.get('profile') == 'standalone'
        and metadata.get('dedicatedServer') is True and metadata.get('serverIp') == '127.0.0.1', 'Wrong runtime/fixture')
require(metadata.get('commit') == os.getenv('GITHUB_SHA') and metadata.get('githubRunId') == os.getenv('GITHUB_RUN_ID')
        and metadata.get('githubRunAttempt') == os.getenv('GITHUB_RUN_ATTEMPT'), 'Fixture provenance mismatch')
for identity in (metadata.get('loadedProductionArtifact', {}), client.get('productionArtifact', {}), natural.get('productionArtifact', {})):
    require(identity.get('loadedJarSha256') == sha and identity.get('matchedWorkflowJar') is True, 'Runtime production hash mismatch')

snapshots = server.get('snapshots', [])
for observation in snapshots:
    require(observation.get('activeMatchesDisk') is True and observation.get('safeguardsUnchanged') is True
            and observation.get('validation') == [] and observation.get('existingControl', {}).get('unchanged') is True,
            'Authoritative config/safeguard/existing control mismatch')
for name, enabled, revision in [('natural_allowed_saved', True, 1), ('natural_disabled_saved', False, 2)]:
    matches = [s for s in snapshots if s.get('phase') == name]
    require(len(matches) == 1, f'Missing unique {name} observation')
    if matches:
        config = matches[0].get('active', {})
        require(config.get('enabled') is enabled and config.get('spawnChance') == 1 and config.get('revision') == revision
                and config.get('maxActivePerLevel') == 1 and config.get('maxHealth') == 24, f'{name}: operator settings differ')
saved = [r for r in client.get('operatorReplies', []) if r.get('message', '').startswith('Saved.')]
require(len(saved) == 2 and [r.get('config', {}).get('revision') for r in saved] == [1, 2], 'Two native operator saves not acknowledged')
inputs = client.get('nativeInputs', [])
require(sum(i.get('kind') == 'native_key_mapping' for i in inputs) == 2
        and sum(i.get('kind') == 'native_mouse_click' and i.get('detail', {}).get('label') == 'Apply' for i in inputs) == 2,
        'Native K/Apply entry point not exercised')
require(not any(i.get('detail', {}).get('label') in ('Reload', 'R') for i in inputs), 'Unexpected repeated Reload/UI coverage')

proofs = {key: natural.get(key, {}) for key in ('positive', 'capControl', 'disabledControl')}
positive, cap, disabled = (proofs[key] for key in ('positive', 'capControl', 'disabledControl'))
require(positive.get('entityType') == cap.get('entityType') == disabled.get('entityType') == natural.get('matchedEntityType')
        and len({p.get('uuid') for p in proofs.values()}) == 3, 'Controls do not have one matched type and three distinct births')
events = natural.get('events', [])
for key, p in proofs.items():
    sequence = [e for e in events if e.get('uuid') == p.get('uuid')]
    require([e.get('moment') for e in sequence] == ['finalize_before', 'finalize_after', 'join', 'assessed'], f'{key}: missing genuine event chain')
    before, after = p.get('before', {}), p.get('after', {})
    require(all(o.get('spawnReason') == 'NATURAL' and o.get('naturalSpawnerInStack') is True
                and o.get('eventCanceled') is False for o in (before, after)), f'{key}: not genuine uncanceled NaturalSpawner provenance')
    require(before.get('eligibleBeforeAssignment') is True and before.get('entityChance') == -1
            and before.get('effectiveChance') == before.get('globalChance') == 1 and p.get('legacyOwned') is False,
            f'{key}: eligibility/effective global chance not verified')
require(positive.get('owned') is True and positive.get('checked') is True and positive.get('before', {}).get('activeCount') == 0
        and positive.get('maxHealth') == 24 and positive.get('uncappedDesiredHealth', 0) > 24
        and 2 <= len(positive.get('traits', [])) <= 12, 'Allowed assignment/health clamp failed')
require(cap.get('owned') is False and cap.get('checked') is True and cap.get('before', {}).get('activeCount') == 1
        and cap.get('before', {}).get('enabled') is True, 'Full-cap refusal not proven')
require(disabled.get('owned') is False and disabled.get('checked') is False and disabled.get('before', {}).get('activeCount') == 0
        and disabled.get('before', {}).get('enabled') is False, 'Disabled matched control is confounded or assigned')
require(natural.get('maximumActiveCount') == 1 and natural.get('activeCount') == 0 and natural.get('capRefusals', 0) >= 1, 'Active cap checks incomplete')
require(natural.get('assessedNaturalSpawns', 0) >= 3 and all(c.get('passed') is True for c in natural.get('checks', [])), 'Natural assertions incomplete')

captures = client.get('captures', [])
require([c.get('file') for c in captures] == ['screenshots/natural-01-allowed-and-cap.png', 'screenshots/natural-02-disabled-matched.png'], 'Two original natural world frames required')
for index, capture in enumerate(captures):
    path = root / 'editor/client' / capture.get('file', 'missing')
    try:
        data = path.read_bytes()
        require(hashlib.sha256(data).hexdigest() == capture.get('sha256') and data[:8] == b'\x89PNG\r\n\x1a\n'
                and struct.unpack('>II', data[16:24]) == (1280, 960), 'Original framebuffer bytes differ')
        require(capture.get('originalFramebuffer') is True and capture.get('screen') == 'in-game', 'Capture is not an original world frame')
        hud = capture.get('productionHud', {})
        require((hud.get('entityId') == positive.get('entityId') and hud.get('maxHealth') == 24 and hud.get('traits') == positive.get('traits'))
                if index == 0 else hud.get('entityId') == -1, 'Production HUD does not match authoritative subject')
    except (OSError, ValueError, struct.error) as exc:
        failures.append(f'Capture unavailable: {exc}')

manifest = {
    'status': 'passed' if not failures else 'failed', 'failures': failures,
    'candidate': candidate.name, 'sha256': sha, 'bytes': 142368,
    'candidateSourceCommit': '401e9ea856f76876bb1ec240996140aac5c3d327',
    'candidateBuildRun': '46985598570', 'candidateArtifact': '15663125373',
    'fixtureCommit': os.getenv('GITHUB_SHA'), 'run': os.getenv('GITHUB_RUN_ID'), 'attempt': os.getenv('GITHUB_RUN_ATTEMPT'),
    'productionRebuilt': False, 'productionChanged': False, 'uiMatrixRepeated': False,
    'profile': 'standalone', 'javaRuntime': metadata.get('javaRuntime'),
    'coverage': 'Actual native operator saves to eligible 100% natural assignment, same-type active-cap refusal, same-type disabled natural control with cap headroom; max-health clamp; original real-client world frames.',
    'syntheticSetup': 'Generated air-flat arena, op2 synthetic account, survival invulnerability, pausing normal natural spawning between phases, freezing after join and display relocation after provenance; all original positions retained in authoritative events.',
    'notCovered': ['full Unyielding/legacy replacement parity', 'modded entity types or dependency integrations', 'restart persistence in this run', 'combat/effect budget or backpack cases', 'UI scale/help/Reload matrix'],
    'naturalResults': {k: natural.get(k) for k in ('assessedNaturalSpawns', 'matchedEntityType', 'maximumActiveCount', 'capRefusals', 'checks')},
    'proofs': proofs, 'captures': [{'file': c.get('file'), 'sha256': c.get('sha256')} for c in captures],
}
(root / 'operator-natural-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
print(json.dumps(manifest, indent=2))
raise SystemExit(bool(failures))
