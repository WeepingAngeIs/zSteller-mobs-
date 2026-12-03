"""One native per-entity exclusion and matched genuine natural control, exact test.7."""
import copy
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
entity_type = 'minecraft:zombie'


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
    for key in (('enabled', 'spawnChance', 'revision') if initial else ('revision',)):
        result.pop(key, None)
    result.get('entities', {}).get(entity_type, {}).pop('enabled', None)
    return result


candidate = Path('candidate/stellar-mobs-0.1.0-test.7.jar')
require(candidate.is_file() and candidate.stat().st_size == 142368
        and hashlib.sha256(candidate.read_bytes()).hexdigest() == sha, 'Exact test.7 package unavailable')
client = read(root / 'editor/client/editor-complete.json')
server = read(root / 'editor/server/server.json')
entity = read(root / 'editor/server/entity-server.json')
require(os.getenv('STELLAR_OUTCOME_ENTITY') == 'success', 'Hosted per-entity runtime step incomplete')
require(client.get('status') == 'passed' and server.get('status') == 'observed' and server.get('errors') == []
        and entity.get('phase') == 'passed' and entity.get('errors') == [], 'Per-entity verdict incomplete')
metadata = server.get('metadata', {})
require(metadata.get('versions') == {'minecraft': '1.21.1', 'neoforge': '21.1.249',
        'stellarmobs': '0.1.0-test.7', 'stellarmobsevidence': '0.1.0-test.7'}, 'Wrong dependency versions')
require(str(metadata.get('javaRuntime', '')).startswith('21.') and metadata.get('profile') == 'standalone'
        and metadata.get('dedicatedServer') is True and metadata.get('serverIp') == '127.0.0.1', 'Wrong runtime/fixture')
require(metadata.get('commit') == os.getenv('GITHUB_SHA') and metadata.get('githubRunId') == os.getenv('GITHUB_RUN_ID')
        and metadata.get('githubRunAttempt') == os.getenv('GITHUB_RUN_ATTEMPT'), 'Fixture provenance mismatch')
for identity in (metadata.get('loadedProductionArtifact', {}), client.get('productionArtifact', {}), entity.get('productionArtifact', {})):
    require(identity.get('loadedJarSha256') == sha and identity.get('matchedWorkflowJar') is True, 'Runtime JAR mismatch')

baseline = server.get('baseline', {})
snapshots = server.get('snapshots', [])
for observation in snapshots:
    require(observation.get('activeMatchesDisk') is True and observation.get('safeguardsUnchanged') is True
            and observation.get('validation') == [] and observation.get('existingControl', {}).get('unchanged') is True
            and observation.get('permissionLevel') == 2, 'Server/disk/permission/protection mismatch')
    require(without_changes(observation.get('active', {}), initial=True) == without_changes(baseline, initial=True), 'Unrelated preset rule changed')
settings = {}
for phase, enabled, revision in [('entity_excluded_saved', False, 1), ('entity_allowed_saved', True, 2)]:
    found = [s for s in snapshots if s.get('phase') == phase]
    require(len(found) == 1, f'Missing unique native save observation: {phase}')
    if found:
        c = found[0].get('active', {})
        rule = c.get('entities', {}).get(entity_type, {})
        require(c.get('enabled') is True and c.get('spawnChance') == 1 and c.get('revision') == revision
                and rule.get('enabled') is enabled and rule.get('spawnChance') == -1, f'Wrong setting: {phase}')
        settings[phase] = c
require(len(settings) == 2 and without_changes(settings.get('entity_excluded_saved', {}))
        == without_changes(settings.get('entity_allowed_saved', {})), 'Matched control changed more than zombie enabled and revision')
saved = [r for r in client.get('operatorReplies', []) if r.get('message', '').startswith('Saved.')]
require(len(saved) == 2 and [r.get('config', {}).get('revision') for r in saved] == [1, 2], 'Native saves not acknowledged')
inputs = client.get('nativeInputs', [])
require(sum(i.get('kind') == 'native_key_mapping' for i in inputs) == 2
        and sum(i.get('kind') == 'native_mouse_click' and i.get('detail', {}).get('label') == 'Apply' for i in inputs) == 2
        and sum(i.get('kind') == 'native_mouse_click' and i.get('detail', {}).get('label') == 'Mobs' for i in inputs) == 2,
        'Native K/Mobs/Apply entry points missing')
choices = [i.get('detail', {}) for i in inputs if i.get('kind') == 'native_entity_choice']
require(choices == [{'entity': entity_type, 'setting': 'Entity enabled', 'value': False},
                    {'entity': entity_type, 'setting': 'Entity enabled', 'value': True}], 'Native entity toggle sequence differs')
require(not any(i.get('detail', {}).get('label') in ('Reload', 'R', 'Active mob cap', 'Health cap') for i in inputs), 'Unexpected repeated matrix/cap inputs')

proofs = {key: entity.get(key, {}) for key in ('excluded', 'allowed')}
require(all(p.get('entityType') == entity_type for p in proofs.values())
        and len({p.get('uuid') for p in proofs.values()}) == 2, 'Two distinct matched natural zombie births missing')
events = entity.get('events', [])
for key, p in proofs.items():
    enabled = key == 'allowed'
    sequence = [e for e in events if e.get('uuid') == p.get('uuid')]
    require([e.get('moment') for e in sequence] == ['finalize_before', 'finalize_after', 'join', 'assessed'], f'{key}: genuine event chain missing')
    before, after = p.get('before', {}), p.get('after', {})
    require(all(o.get('spawnReason') == 'NATURAL' and o.get('naturalSpawnerInStack') is True
                and o.get('eventCanceled') is False for o in (before, after)), f'{key}: actual NaturalSpawner provenance missing')
    require(before.get('globalEnabled') is True and before.get('globalChance') == before.get('effectiveChance') == 1
            and before.get('entityChance') == -1 and before.get('entityEnabled') is enabled
            and before.get('eligibleBeforeAssignment') is enabled and before.get('otherwiseEligible') is True
            and before.get('activeCount', 256) < before.get('activeCap', 0), f'{key}: eligibility/chance/cap confound')
    guards = before.get('otherEligibilityGuards', {})
    require(guards == {'alive': True, 'legacyOwned': False, 'alreadyOwned': False, 'alreadyChecked': False,
            'legacyInstallBlocked': False, 'dimensionDenied': False, 'deniedTagsPresent': [],
            'explicitEntityRule': True, 'exactVanillaZombie': True, 'hostile': True}, f'{key}: other eligibility guards differ')
    require(all(o.get('owned') is enabled and o.get('checked') is enabled for o in (p, after))
            and p.get('legacyOwned') is False, f'{key}: authoritative assignment result differs')
    require(2 <= len(p.get('traits', [])) <= 12 if enabled else p.get('traits') == []
            and p.get('maxHealth') == before.get('maxHealth'), f'{key}: trait/stat result differs')
require(entity.get('excludedCurrent', {}).get('owned') is False and entity.get('excludedCurrent', {}).get('checked') is False,
        'Existing excluded zombie was retroactively assigned')
require(entity.get('assessedNaturalSpawns', 0) >= 2 and server.get('spawnEvents') == [] and len({s.get('bootNonce') for s in snapshots}) == 1,
        'Unexpected command-spawn substitution or restart')

captures = client.get('captures', [])
require([c.get('file') for c in captures] == ['screenshots/entity-01-excluded-editor.png', 'screenshots/entity-02-matched-natural.png'], 'Two original captures missing')
for index, c in enumerate(captures):
    try:
        data = (root / 'editor/client' / c.get('file', 'missing')).read_bytes()
        require(hashlib.sha256(data).hexdigest() == c.get('sha256') and data[:8] == b'\x89PNG\r\n\x1a\n'
                and struct.unpack('>II', data[16:24]) == (1280, 960) and c.get('originalFramebuffer') is True, 'Original framebuffer bytes differ')
        if index == 0:
            require(c.get('screen') == 'dev.anya.stellarmobs.client.StellarAdminScreen' and c.get('selectedEntity') == entity_type
                    and c.get('visibleEntityEnabled') == 'Off' and float(c.get('visibleEntitySpawnChance', 'nan')) == -1
                    and c.get('guiScaleActual') == 2 and c.get('nativeEditorReply', {}).get('config') == settings.get('entity_excluded_saved'), 'Native exclusion capture differs')
        else:
            hud = c.get('productionHud', {})
            require(c.get('screen') == 'in-game' and hud.get('entityId') == proofs['allowed'].get('entityId')
                    and hud.get('traits') == proofs['allowed'].get('traits'), 'Matched world/HUD capture differs')
    except (OSError, ValueError, struct.error) as exc:
        failures.append(f'Capture unavailable: {exc}')

manifest = {
    'status': 'passed' if not failures else 'failed', 'failures': failures,
    'candidate': candidate.name, 'sha256': sha, 'bytes': 142368,
    'candidateSourceCommit': '401e9ea856f76876bb1ec240996140aac5c3d327',
    'candidateBuildRun': '46985598570', 'candidateArtifact': '15663125373',
    'fixtureCommit': os.getenv('GITHUB_SHA'), 'run': os.getenv('GITHUB_RUN_ID'), 'attempt': os.getenv('GITHUB_RUN_ATTEMPT'),
    'productionRebuilt': False, 'productionChanged': False, 'globalPolicyMatrixRepeated': False,
    'restartRepeated': False, 'uiMatrixRepeated': False, 'profile': 'standalone', 'javaRuntime': metadata.get('javaRuntime'),
    'coverage': 'Native Mobs Entity enabled Off excludes an otherwise eligible natural zombie; changing only that flag to On assigns a distinct matched natural zombie. Global enabled/chance remain true/1.0 and both births have active-cap headroom. Exact JAR, saved configs, acknowledgments and original client frames verified.',
    'syntheticSetup': 'Generated air-flat dark arena; synthetic op2 player with survival invulnerability; pausing normal spawning between phases; freezing subjects only after natural finalization/join and relocating only after assessment for display. Background natural mobs discarded after observation. No summon or synthetic NATURAL event.',
    'notCovered': ['full Unyielding or legacy replacement parity', 'modded entity/dependency integration', 'cap-boundary test', 'restart/global-policy/UI matrix', 'combat or backpack behavior'],
    'naturalResults': {'matchedEntityType': entity.get('matchedEntityType'), 'assessedNaturalSpawns': entity.get('assessedNaturalSpawns')},
    'proofs': proofs, 'captures': [{'file': c.get('file'), 'sha256': c.get('sha256')} for c in captures],
}
(root / 'entity-exclusion-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
print(json.dumps(manifest, indent=2))
raise SystemExit(bool(failures))
