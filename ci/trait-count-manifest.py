"""Exact test.7 native base Maximum traits, one matched natural control only."""
import copy
import hashlib
import json
import os
import struct
from collections import Counter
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


def without_changes(config, initial=False):
    result = copy.deepcopy(config)
    for key in (('enabled', 'spawnChance', 'ultraChance', 'infernalChance', 'maxTraits', 'revision')
                if initial else ('maxTraits', 'revision')):
        result.pop(key, None)
    return result


candidate = Path('candidate/stellar-mobs-0.1.0-test.7.jar')
require(candidate.is_file() and candidate.stat().st_size == 142368
        and hashlib.sha256(candidate.read_bytes()).hexdigest() == sha, 'Exact test.7 package unavailable')
client = read(root / 'editor/client/editor-complete.json')
server = read(root / 'editor/server/server.json')
counts = read(root / 'editor/server/count-server.json')
require(os.getenv('STELLAR_OUTCOME_COUNT') == 'success', 'Hosted trait-count runtime incomplete')
require(client.get('status') == 'passed' and server.get('status') == 'observed' and server.get('errors') == []
        and counts.get('phase') == 'passed' and counts.get('errors') == [], 'Trait-count verdict incomplete')
metadata = server.get('metadata', {})
require(metadata.get('versions') == {'minecraft': '1.21.1', 'neoforge': '21.1.249',
        'stellarmobs': '0.1.0-test.7', 'stellarmobsevidence': '0.1.0-test.7'}, 'Wrong dependency versions')
require(str(metadata.get('javaRuntime', '')).startswith('21.') and metadata.get('profile') == 'standalone'
        and metadata.get('dedicatedServer') is True and metadata.get('serverIp') == '127.0.0.1', 'Wrong runtime/fixture')
require(metadata.get('commit') == os.getenv('GITHUB_SHA') and metadata.get('githubRunId') == os.getenv('GITHUB_RUN_ID')
        and metadata.get('githubRunAttempt') == os.getenv('GITHUB_RUN_ATTEMPT'), 'Fixture provenance mismatch')
for identity in (metadata.get('loadedProductionArtifact', {}), client.get('productionArtifact', {}), counts.get('productionArtifact', {})):
    require(identity.get('loadedJarSha256') == sha and identity.get('matchedWorkflowJar') is True, 'Runtime JAR mismatch')

baseline = server.get('baseline', {})
snapshots = server.get('snapshots', [])
for observation in snapshots:
    require(observation.get('activeMatchesDisk') is True and observation.get('safeguardsUnchanged') is True
            and observation.get('validation') == [] and observation.get('existingControl', {}).get('unchanged') is True
            and observation.get('permissionLevel') == 2, 'Server/disk/permission/protection mismatch')
    require(without_changes(observation.get('active', {}), initial=True) == without_changes(baseline, initial=True), 'Unrelated preset changed')
settings = {}
for phase, maximum, revision in [('count_bounded_saved', 2, 1), ('count_control_saved', 3, 2)]:
    found = [s for s in snapshots if s.get('phase') == phase]
    require(len(found) == 1, f'Missing unique native save: {phase}')
    if found:
        c = found[0].get('active', {})
        require(c.get('enabled') is True and c.get('spawnChance') == 1 and c.get('revision') == revision
                and c.get('minTraits') == 2 and c.get('maxTraits') == maximum
                and c.get('ultraChance') == c.get('infernalChance') == 0, f'Wrong maximum/fixed setup: {phase}')
        settings[phase] = c
require(len(settings) == 2 and without_changes(settings.get('count_bounded_saved', {}))
        == without_changes(settings.get('count_control_saved', {})), 'Matched control changed more than maxTraits/revision')
saved = [r for r in client.get('operatorReplies', []) if r.get('message', '').startswith('Saved.')]
require(len(saved) == 2 and [r.get('config', {}).get('revision') for r in saved] == [1, 2], 'Native saves not acknowledged')
inputs = client.get('nativeInputs', [])
require(sum(i.get('kind') == 'native_key_mapping' for i in inputs) == 2
        and sum(i.get('kind') == 'native_mouse_click' and i.get('detail', {}).get('label') == 'Apply' for i in inputs) == 2,
        'Native K/Apply entry points missing')
typed = [i.get('detail', {}) for i in inputs if i.get('kind') == 'native_text_input']
require([(i.get('label'), i.get('value')) for i in typed] == [('Spawn chance', '1.0'), ('Ultra chance', '0.0'),
        ('Infernal chance', '0.0'), ('Maximum traits', '2'), ('Maximum traits', '3')], 'Native maximum/control inputs differ')
require(not any(i.get('detail', {}).get('label') in ('Reload', 'R', 'Active mob cap', 'Health cap', 'Mobs') for i in inputs), 'Unrelated matrix input repeated')

proofs = {key: counts.get(key, {}) for key in ('bounded', 'control')}
require(all(p.get('entityType') == 'minecraft:zombie' for p in proofs.values())
        and len({p.get('uuid') for p in proofs.values()}) == 2, 'Distinct matched natural zombie births missing')
events = counts.get('events', [])
for key, p in proofs.items():
    maximum = 2 if key == 'bounded' else 3
    sequence = [e for e in events if e.get('uuid') == p.get('uuid')]
    require([e.get('moment') for e in sequence] == ['finalize_before', 'finalize_after', 'join', 'assessed'], f'{key}: natural event chain missing')
    before, after = p.get('before', {}), p.get('after', {})
    require(all(o.get('spawnReason') == 'NATURAL' and o.get('naturalSpawnerInStack') is True
                and o.get('eventCanceled') is False for o in (before, after)), f'{key}: NaturalSpawner provenance missing')
    require(before.get('globalEnabled') is True and before.get('globalChance') == before.get('effectiveChance') == 1
            and before.get('entityChance') == -1 and before.get('entityEnabled') is True and before.get('eligibleBeforeAssignment') is True
            and before.get('activeCount', 256) < before.get('activeCap', 0), f'{key}: eligibility/chance/cap confound')
    require(before.get('minTraits') == 2 and before.get('maxTraits') == maximum
            and before.get('ultraChance') == before.get('infernalChance') == 0, f'{key}: base maximum not isolated')
    require(all(o.get('owned') is True and o.get('checked') is True and o.get('traitCount') == maximum for o in (p, after))
            and len(p.get('traits', [])) == maximum and p.get('traits') == after.get('traits') and p.get('legacyOwned') is False,
            f'{key}: exact maximum was not reached/preserved')

histogram = Counter()
for p in events:
    if p.get('moment') != 'assessed' or p.get('entityType') != 'minecraft:zombie':
        continue
    b = p.get('before', {})
    maximum, actual = b.get('maxTraits', 0), p.get('traitCount', 0)
    require(maximum in (2, 3) and 2 <= actual <= maximum and actual == len(p.get('traits', []))
            and p.get('passed') is True and p.get('owned') is True and p.get('checked') is True,
            'An observed matched-type natural mob violated the configured maximum')
    histogram[f'maximum_{maximum}_count_{actual}'] += 1
require(histogram == counts.get('traitCountHistogram') and sum(histogram.values()) == counts.get('countedNaturalZombies')
        and histogram['maximum_2_count_2'] >= 1 and histogram['maximum_3_count_3'] >= 1, 'All-subject count audit incomplete')
require(counts.get('boundedCurrent', {}).get('traitCount') == 2 and counts.get('boundedCurrent', {}).get('traits') == proofs['bounded'].get('traits'),
        'Existing maximum-two subject changed after the setting was raised')
require(server.get('spawnEvents') == [] and len({s.get('bootNonce') for s in snapshots}) == 1, 'Unexpected spawn substitution or restart')

captures = client.get('captures', [])
require([c.get('file') for c in captures] == ['screenshots/count-01-maximum-editor.png', 'screenshots/count-02-natural-two.png',
        'screenshots/count-03-natural-three.png'], 'Three original captures missing')
for index, c in enumerate(captures):
    try:
        data = (root / 'editor/client' / c.get('file', 'missing')).read_bytes()
        require(hashlib.sha256(data).hexdigest() == c.get('sha256') and data[:8] == b'\x89PNG\r\n\x1a\n'
                and struct.unpack('>II', data[16:24]) == (1280, 960) and c.get('originalFramebuffer') is True, 'Original framebuffer bytes differ')
        if index == 0:
            require(c.get('screen') == 'dev.anya.stellarmobs.client.StellarAdminScreen'
                    and c.get('visibleMaximumTraits') == c.get('visibleMinimumTraits') == '2'
                    and float(c.get('visibleUltraChance', 'nan')) == float(c.get('visibleInfernalChance', 'nan')) == 0
                    and c.get('guiScaleActual') == 2 and c.get('nativeEditorReply', {}).get('config') == settings.get('count_bounded_saved'), 'Native maximum capture differs')
        else:
            subject = proofs['bounded' if index == 1 else 'control']
            hud = c.get('productionHud', {})
            require(c.get('screen') == 'in-game' and hud.get('entityId') == subject.get('entityId') and hud.get('traits') == subject.get('traits'),
                    'Original world HUD differs from authoritative trait count')
    except (OSError, ValueError, struct.error) as exc:
        failures.append(f'Capture unavailable: {exc}')

manifest = {
    'status': 'passed' if not failures else 'failed', 'failures': failures,
    'candidate': candidate.name, 'sha256': sha, 'bytes': 142368,
    'candidateSourceCommit': '401e9ea856f76876bb1ec240996140aac5c3d327',
    'candidateBuildRun': '46985598570', 'candidateArtifact': '15663125373',
    'fixtureCommit': os.getenv('GITHUB_SHA'), 'run': os.getenv('GITHUB_RUN_ID'), 'attempt': os.getenv('GITHUB_RUN_ATTEMPT'),
    'productionRebuilt': False, 'productionChanged': False, 'profile': 'standalone', 'javaRuntime': metadata.get('javaRuntime'),
    'coverage': 'Native base Maximum traits 2 then 3, with minimum 2 and Ultra/Infernal chances 0 held fixed. Two matched eligible natural zombies reach their respective maximum; every observed eligible natural zombie stays within its phase bound. Only maxTraits and revision change between controls; existing subject and unrelated rules retained.',
    'syntheticSetup': 'Retained generated air-flat arena, synthetic op2 survival observer with invulnerability; normal natural spawning paused between phases; freeze only after normal join, display relocation after assessment. No summon or synthetic NATURAL event. All matched-type counts audited, including control rolls below maximum.',
    'notCovered': ['total count when Ultra/Infernal bonuses are enabled (the setting is a base maximum)', 'full Unyielding/legacy parity',
                   'modded entity integration', 'global-policy, per-entity exclusion, cap boundary, restart or UI matrices'],
    'naturalResults': {key: counts.get(key) for key in ('matchedEntityType', 'assessedNaturalSpawns', 'countedNaturalZombies', 'traitCountHistogram')},
    'proofs': proofs, 'captures': [{'file': c.get('file'), 'sha256': c.get('sha256')} for c in captures],
}
(root / 'trait-count-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
print(json.dumps(manifest, indent=2))
raise SystemExit(bool(failures))
