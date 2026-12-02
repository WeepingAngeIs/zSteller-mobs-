"""Require real natural-spawn events, separate JVMs, retained bytes and original frames."""
import hashlib
import json
import os
import struct
from pathlib import Path

ROOT = Path('evidence-output')
SUBJECT = 'ac18b3a21bd16e5c75e120bacc0143d8cdeee96e016779fc60dfcdc2f45626a1'
OPAC = '77eadbbb7cbd7298d9a99070ebde552b765dd91bdad5054c9f845a17d2931765'
LEGACY = '331ce9d68ca4b1358368a825532666a8cf3ca2a0de2f09c953ebe8ba86b58738'
PROFILE = os.environ.get('STELLAR_LIFECYCLE_PROFILE')
IS_LEGACY = PROFILE == 'infernal12113'
failures = []


def require(condition, message):
    if not condition:
        failures.append(message)


def read(path):
    try:
        return json.loads(path.read_text())
    except (OSError, ValueError) as exc:
        return {'coverage': 'MISSING_OR_INCOMPLETE', 'reason': str(exc)}


def same_entity(before, after):
    keys = ['uuid', 'type', 'persistentData', 'health', 'maxHealth', 'attributes',
            'stellarOwned', 'checked', 'legacyOwned', 'traits', 'disabled', 'nextFade']
    return bool(before) and bool(after) and all(before.get(k) == after.get(k) for k in keys) and after.get('alive') is True


def sha(data):
    return hashlib.sha256(data).hexdigest()


ROOT.mkdir(exist_ok=True)
jar = Path('baseline/stellar-mobs-0.1.0-test.2.jar')
jar_data = jar.read_bytes() if jar.exists() else b''
require(sha(jar_data) == SUBJECT and len(jar_data) == 131967, 'Exact retained test.2 bytes are missing or different')
require(os.environ.get('STELLAR_OUTCOME_LIFECYCLE') == 'success', 'The hosted lifecycle step did not finish successfully')
reports = {}
for boot in (1, 2):
    folder = ROOT / f'lifecycle/boot-{boot}'
    client = read(folder / f'client/client-{boot}-complete.json')
    server = read(folder / f'server/server-{boot}.json')
    saved = read(folder / 'normal-save.json')
    reports[str(boot)] = {'client': client, 'server': server, 'normalSave': saved}
    metadata = server.get('metadata', {})
    require(client.get('status') == server.get('status') == 'passed', f'Boot {boot} client/server observations are incomplete')
    require(server.get('errors') == [], f'Boot {boot} server errors are present or missing')
    require(client.get('boot') == server.get('boot') == boot, f'Boot {boot} labels differ')
    require(client.get('profile') == server.get('profile') == PROFILE, f'Boot {boot} profile differs')
    for report in (client, metadata):
        require(report.get('commit') == os.environ.get('GITHUB_SHA') and report.get('run') == os.environ.get('GITHUB_RUN_ID')
                and report.get('attempt') == os.environ.get('GITHUB_RUN_ATTEMPT'), f'Boot {boot} run/attempt/commit provenance differs')
        identity = report.get('loadedProductionArtifact', {})
        require(identity.get('matchedWorkflowJar') is True and identity.get('loadedJarSha256') == SUBJECT,
                f'Boot {boot} runtime did not prove the exact retained production JAR')
        require(report.get('javaRuntime', '').startswith('21'), f'Boot {boot} did not use Java 21')
    versions = metadata.get('versions', {})
    for mod, version in [('minecraft', '1.21.1'), ('neoforge', '21.1.249'), ('stellarmobs', '0.1.0-test.2')]:
        require(versions.get(mod) == version, f'Boot {boot} wrong {mod} runtime')
    if PROFILE != 'standalone':
        require(versions.get('openpartiesandclaims') == '0.33.0' and metadata.get('opacArtifact', {}).get('sha256') == OPAC,
                f'Boot {boot} did not load the exact OPAC 0.33.0 binary')
    else:
        require('openpartiesandclaims' not in versions, f'Boot {boot} standalone loaded OPAC')
    if IS_LEGACY:
        require(versions.get('infernalmobs') == '1.21.1.3NF' and metadata.get('legacyArtifact', {}).get('sha256') == LEGACY,
                f'Boot {boot} did not load the exact published Infernal Mobs binary')
    else:
        require('infernalmobs' not in versions, f'Boot {boot} unexpected legacy input')
    require('infernalirongolems' not in versions, 'An unavailable private legacy input entered the fixture')
    expected_captures = 3 if boot == 1 and not IS_LEGACY else 2
    require(client.get('expectedScreenshots') == expected_captures and len(client.get('captures', [])) == expected_captures,
            f'Boot {boot} original screenshot sequence is incomplete')
    for capture in client.get('captures', []):
        relative = capture.get('file', '')
        if not relative.startswith('screenshots/') or '..' in Path(relative).parts:
            failures.append(f'Boot {boot} invalid screenshot path')
            continue
        try:
            data = (folder / 'client' / relative).read_bytes()
            require(data[:8] == b'\x89PNG\r\n\x1a\n' and struct.unpack('>II', data[16:24]) == (1280, 960),
                    f'Boot {boot} {relative} framebuffer dimensions differ')
            require(sha(data) == capture.get('sha256') and capture.get('originalFramebuffer') is True
                    and capture.get('diagnosticOnly') is False and capture.get('guiScaleActual') == 2,
                    f'Boot {boot} {relative} is not the recorded original successful frame')
            observation = capture.get('latestServerObservation', {})
            require(observation.get('bootNonce') == server.get('bootNonce'), f'Boot {boot} screenshot belongs to a different process')
            if capture.get('screen') == 'in-game':
                hud = capture.get('latestProductionHud', {})
                subject = observation.get('selected', {})
                if IS_LEGACY:
                    require(hud.get('entityId') == -1 and hud.get('traits') == [], 'Legacy subject received a Stellar focused HUD')
                else:
                    require(hud.get('entityId') == subject.get('entityId') and hud.get('traits') == subject.get('traits')
                            and hud.get('disabled') == subject.get('disabled'), 'Original HUD does not match the server subject')
            else:
                require(capture.get('screen') == 'dev.anya.stellarmobs.client.StellarAdminScreen'
                        and capture.get('mouseAtCapture', {}).get('parkedInMargin') is True,
                        'Expected read-only production editor with unobscured controls')
                require(capture.get('latestProductionEditorReply', {}).get('config') == observation.get('config')
                        == observation.get('disk', {}).get('config'), 'Read-only editor, active config and saved config differ')
        except (OSError, struct.error) as exc:
            failures.append(f'Boot {boot} {relative}: {exc}')
    require(saved.get('normalServerProcessExit') is True and saved.get('forcedKillUsedForRestart') is False
            and len(saved.get('files', [])) >= 3, f'Boot {boot} lacks normal process/save completion')
    saved_files = {entry.get('file'): entry for entry in saved.get('files', [])}
    require(all(saved_files.get(name, {}).get('bytes', 0) > 0 for name in ['level.dat', 'serverconfig/stellarmobs.json'])
            and any(entry.get('file', '').startswith('entities/') and entry.get('bytes', 0) >= 8192 for entry in saved_files.values()),
            f'Boot {boot} is missing required nonempty saved world/config/entity data')
    require(all(s.get('config', {}).get('blockWhenLegacyInstalled') is True and s.get('fixtureSetupNotEditorEvidence') is True
                for s in server.get('fixtureSetups', [])), 'A fixture setup disabled a legacy guard or claimed editor coverage')
    require(server.get('lastState', {}).get('config', {}).get('blockWhenLegacyInstalled') is True, 'Legacy guard is not retained')

first = reports['1']['server']
second = reports['2']['server']
require(first.get('bootNonce') != second.get('bootNonce') and first.get('processId') != second.get('processId')
        and first.get('processId') is not None and second.get('processId') is not None, 'No actual separate server JVM was observed')
require(first.get('initialConfig', {}).get('enabled') is False and first.get('initialConfig', {}).get('revision') == 0,
        'Fresh baseline did not retain its packaged disabled default')
require(second.get('fixtureSetups') == [], 'Second boot mutated configuration instead of loading its saved state')
checkpoint = first.get('checkpoint', {})
after = second.get('lastState', {})
require(checkpoint.get('config') is not None and checkpoint.get('config') == second.get('initialConfig') == after.get('config')
        and checkpoint.get('disk', {}).get('sha256') == after.get('disk', {}).get('sha256'), 'Saved configuration changed across restart')
require(same_entity(checkpoint.get('selected', {}), after.get('selected', {})), 'Subject UUID/state/health/attributes changed across restart')
require(same_entity(checkpoint.get('oldControl', {}), after.get('oldControl', {}))
        and after.get('oldControl', {}).get('stellarOwned') is False, 'Existing control was changed or assigned during restart')
require(second.get('restartComparison', {}).get('passed') is True, 'Server did not confirm the restart comparison')
phase_names = ['legacy'] if IS_LEGACY else ['off', 'zero', 'rules']
events = first.get('events', [])
summaries = {c.get('check'): c for c in first.get('checks', [])}
for phase in phase_names:
    summary = summaries.get(phase + '_natural_spawn_rules', {})
    require(summary.get('passed') is True and bool(summary.get('counts')), f'Natural phase {phase} is incomplete')
    observations = [e for e in events if e.get('phase') == phase and e.get('moment') == 'assessed']
    require(len(observations) >= (8 if phase == 'legacy' else 4), f'Natural phase {phase} has too few actual observations')
    if phase == 'rules':
        require(set(e.get('type') for e in observations) >= {'minecraft:zombie', 'minecraft:skeleton', 'minecraft:creeper', 'minecraft:spider'},
                'Per-entity and inherited chance controls are incomplete')
    for observed in observations:
        for moment in ['before', 'after', 'join']:
            matches = [e for e in events if e.get('uuid') == observed.get('uuid') and e.get('moment') == moment]
            require(len(matches) == 1, f'{phase} {observed.get("uuid")} lacks one real {moment} event')
            if moment != 'join':
                require(all(e.get('spawnReason') == 'NATURAL' and e.get('naturalSpawnerInStack') is True
                            and e.get('canceled') is False for e in matches), 'Natural spawning stack/reason/cancellation proof differs')
        require(observed.get('passed') is True, 'Natural assignment assertion failed')
        if IS_LEGACY:
            require(observed.get('stellarOwned') is False and observed.get('checked') is False, 'Legacy presence allowed new Stellar processing')
subject = checkpoint.get('selected', {})
if IS_LEGACY:
    require(subject.get('legacyModifierString') not in (None, '', 'notInfernal') and subject.get('stellarOwned') is False,
            'No actual legacy-modified naturally spawned subject was retained')
else:
    require(set(subject.get('traits', [])) == {'bulwark', 'regen'} and subject.get('disabled') == ['regen']
            and subject.get('nextFade', 0) > checkpoint.get('gameTime', 0), 'Nontrivial faded state/cooldown was not persisted')
    control = first.get('snapshotNumberControl', {})
    require(control.get('typedSnapshotEqual') is True and control.get('liveFloatBits') == control.get('parsedFloatBits')
            and control.get('liveNumberClass') == 'java.lang.Float'
            and control.get('legacyUntypedEquality') is False, 'Hosted exact-float JSON observer control is missing or inconclusive')

files = []
for path in sorted(ROOT.rglob('*')):
    if path.is_file() and path.name != 'lifecycle-manifest.json':
        require(path.suffix not in ('.jar', '.mca', '.dat'), 'Dependency/world binary entered the public evidence output')
        data = path.read_bytes()
        files.append({'file': str(path.relative_to(ROOT)), 'bytes': len(data), 'sha256': sha(data),
                      'evidenceType': 'original_framebuffer_or_labeled_failure_diagnostic' if path.suffix == '.png' else 'log_or_observation'})
manifest = {
    'scope': 'Exact test.2 regression: real natural spawns, normal save/stop and a second server JVM; disposable hosted fixture',
    'coverageOutcome': 'MISSING_OR_INCOMPLETE' if failures else 'LIFECYCLE_CHECKS_PASSED',
    'workflowOutcome': os.environ.get('STELLAR_OUTCOME_LIFECYCLE'), 'validationFailures': failures,
    'profile': PROFILE, 'run': os.environ.get('GITHUB_RUN_ID'), 'attempt': os.environ.get('GITHUB_RUN_ATTEMPT'),
    'fixtureCommit': os.environ.get('GITHUB_SHA'), 'productionSourceCommit': 'deaf09de74e8d03ebca263518fb8d08c3aa5b272',
    'productionArtifactRun': '46811157201', 'productionJar': {'name': jar.name, 'bytes': len(jar_data), 'sha256': sha(jar_data)},
    'reusedEvidence': [{'run': '46811157201', 'scope': 'Passed exact test.2 Apply/Reload, permissions and command-spawn checks; not repeated'},
                       {'run': '46576709888', 'scope': 'Prior test.1 broad mechanics/GUI checks; historical coverage, not newly executed test.2 results'}],
    'legacyInput': {'publishedVersion': '1.21.1.3NF', 'sha256': LEGACY,
                    'source': 'https://www.curseforge.com/minecraft/mc-mods/atomicstrykers-infernal-mobs/files/6130429',
                    'loadedInThisProfile': IS_LEGACY, 'installedUnyieldingBinaryHashAvailable': False,
                    'privateInfernalIronGolemsInput': 'UNAVAILABLE: exact authorized binary/hash not supplied'},
    'limitations': ['Generated world and fixture presets; no private Unyielding world, config, logs or player data.',
                    'The official published Infernal version is pinned; byte identity with the user installed file is unverified.',
                    'Private Infernal Iron Golems coexistence and full-pack parity are not covered.',
                    'Natural spawn/restart assertions are server logs; only listed PNGs are genuine real-client visual evidence.',
                    'K snapshots are read-only. No repeated Apply/Reload test, production code change, deployment, staging, merge or release.'],
    'boots': reports, 'files': files,
}
(ROOT / 'lifecycle-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
print(json.dumps({k: manifest[k] for k in ['coverageOutcome', 'profile', 'run', 'fixtureCommit', 'productionJar', 'validationFailures']}, indent=2))
raise SystemExit(1 if failures else 0)
