"""Record focused hosted observations without turning missing evidence into a pass."""
import hashlib
import json
import os
import struct
from pathlib import Path

root = Path('evidence-output')
root.mkdir(exist_ok=True)
jar = Path(os.environ.get('STELLAR_EDITOR_SUBJECT_JAR', 'baseline/stellar-mobs-0.1.0-test.1.jar'))
def read_json(path):
    try:
        return json.loads(path.read_text())
    except (OSError, ValueError) as exc:
        return {'coverage': 'MISSING_OR_INCOMPLETE', 'reason': str(exc)}

files = []
for path in sorted(root.rglob('*')):
    if path.is_file() and path.name != 'editor-flow-manifest.json':
        data = path.read_bytes()
        files.append({'path': path.relative_to(root).as_posix(), 'bytes': len(data),
                      'sha256': hashlib.sha256(data).hexdigest(),
                      'evidenceType': 'original_minecraft_framebuffer' if path.suffix == '.png' else 'log_or_observation'})
manifest = {
    'scope': 'Focused automated real-client editor input plus disposable dedicated server; testing only',
    'profile': os.environ.get('STELLAR_EDITOR_PROFILE'),
    'workflowOutcome': os.environ.get('STELLAR_OUTCOME_EDITOR', 'unknown'),
    'run': os.environ.get('GITHUB_RUN_ID'),
    'attempt': os.environ.get('GITHUB_RUN_ATTEMPT'),
    'fixtureCommit': os.environ.get('GITHUB_SHA'),
    'baselineRun': os.environ.get('STELLAR_BASELINE_RUN'),
    'baselineCommit': os.environ.get('STELLAR_BASELINE_COMMIT'),
    'comparisonRole': 'candidate_fix' if os.environ.get('STELLAR_EDITOR_EXPECT_FIX') == 'true' else 'exact_delivered_baseline',
    'productionJar': {'name': jar.name, 'bytes': jar.stat().st_size if jar.exists() else None,
                      'sha256': hashlib.sha256(jar.read_bytes()).hexdigest() if jar.exists() else None,
                      'expectedSha256': os.environ.get('STELLAR_TEST_JAR_SHA256')},
    'minecraft': '1.21.1', 'neoForge': '21.1.249', 'java': '21; exact runtime in java-version.txt',
    'dependencySelection': {'opac': '0.33.0 / maven.modrinth:gF3BGWvG:yWmXD7GW' if os.environ.get('STELLAR_EDITOR_PROFILE') == 'opac033' else 'absent'},
    'client': read_json(root / 'editor/client/editor-complete.json'),
    'server': read_json(root / 'editor/server/server.json'),
    'reusedCoverage': {'run': '46576709888', 'scope': 'Previously passing mechanics and visual checks; not rerun or counted as Apply/Reload proof'},
    'limitations': [
        'Fresh generated fixture, not the user Windows TEST instance or a copy of its world/config.',
        'A controlled rapid-click reproduction does not establish the timing or cause of a separate TEST observation.',
        'No installed legacy Infernal binary or private golem addon is included; existing legacy safeguards stay enabled.',
        'Server config and spawn observations are log evidence, not additional visual tests.',
        'No live installation, staging, merge, release, paid runner or user computer access.'
    ],
    'files': files,
}
failures = []
def require(condition, message):
    if not condition:
        failures.append(message)

client, server = manifest['client'], manifest['server']
expected = os.environ.get('STELLAR_TEST_JAR_SHA256')
require(manifest['workflowOutcome'] == 'success', 'The hosted editor step did not complete successfully')
require(client.get('status') == 'complete', 'Real client did not produce its complete report')
require(server.get('status') == 'observed' and server.get('observationsOnly') is True,
        'Dedicated server did not finish its observation sequence')
require(server.get('errors') == [], 'Server observer recorded errors or has no error record')
metadata = server.get('metadata', {})
for report, commit_field in [(client, 'fixtureCommit'), (metadata, 'commit')]:
    require(report.get('githubRunId') == os.environ.get('GITHUB_RUN_ID')
            and report.get('githubRunAttempt') == os.environ.get('GITHUB_RUN_ATTEMPT')
            and report.get(commit_field) == os.environ.get('GITHUB_SHA'),
            'A report belongs to a different run, attempt or fixture commit')
require(client.get('comparisonRole') == manifest['comparisonRole'], 'Baseline/correction comparison role differs')
require(metadata.get('versions', {}).get('stellarmobs') == ('0.1.0-test.2' if manifest['comparisonRole'] == 'candidate_fix' else '0.1.0-test.1'),
        'Wrong Stellar Mobs version for this comparison')
for side, identity in [('client', client.get('loadedProductionArtifact', {})),
                       ('server', metadata.get('loadedProductionArtifact', {}))]:
    require(identity.get('loadedJarSha256') == expected and identity.get('matchedWorkflowJar') is True,
            f'{side} did not prove the exact production artifact')
require(manifest['productionJar']['sha256'] == expected, 'Downloaded production JAR hash differs')
require(client.get('profile') == manifest['profile'] == metadata.get('profile'), 'Dependency profile labels differ')
require(metadata.get('versions', {}).get('minecraft') == '1.21.1', 'Wrong Minecraft runtime')
require(metadata.get('versions', {}).get('neoforge') == '21.1.249', 'Wrong NeoForge runtime')
if manifest['profile'] == 'opac033':
    require(metadata.get('versions', {}).get('openpartiesandclaims') == '0.33.0'
            and len(metadata.get('opacArtifact', {}).get('loadedJarSha256', '')) == 64,
            'Exact OPAC runtime and dependency hash were not observed')
else:
    require('openpartiesandclaims' not in metadata.get('versions', {}), 'Standalone unexpectedly loaded OPAC')
require(client.get('capturedScreenshots') == client.get('expectedScreenshots') == 9,
        'The nine original screenshots are incomplete')
require(len(client.get('captures', [])) == 9, 'Capture metadata is incomplete')
for capture in client.get('captures', []):
    relative = capture.get('file', '')
    if not relative.startswith('screenshots/') or '..' in Path(relative).parts:
        failures.append('Invalid original screenshot path')
        continue
    image = root / 'editor/client' / relative
    try:
        data = image.read_bytes()
        require(data[:8] == b'\x89PNG\r\n\x1a\n' and struct.unpack('>II', data[16:24]) == (1280, 960),
                f'{relative}: original framebuffer dimensions differ')
        require(hashlib.sha256(data).hexdigest() == capture.get('sha256'), f'{relative}: recorded hash differs')
        require(capture.get('guiScaleActual') == 2, f'{relative}: GUI scale differs')
    except (OSError, struct.error) as exc:
        failures.append(f'{relative}: {exc}')
observations = client.get('observations', {})
for key in ['snapshot:initial', 'snapshot:primary_saved', 'snapshot:primary_reloaded', 'snapshot:fresh_spawn',
            'snapshot:rapid_reload_anchor', 'snapshot:rapid_probe', 'snapshot:rapid_resolved',
            'snapshot:nonop_before', 'snapshot:nonop_after', 'snapshot:nonop_key_after', 'finish']:
    require(key in observations, f'Missing actual observation: {key}')
baseline = server.get('baseline', {})
for observation in server.get('snapshots', []):
    require(observation.get('bootNonce') == server.get('bootNonce'), 'Server restarted during the experiment')
    require(observation.get('activeMatchesDisk') is True and observation.get('validation') == [],
            'An observed server config differed from disk or failed validation')
    require(observation.get('safeguardsUnchanged') is True and observation.get('unexpectedChangedFields') == []
            and observation.get('safeguards', {}).get('blockWhenLegacyInstalled') is True,
            'Legacy or unrelated rules changed')
    require(observation.get('existingControl', {}).get('unchanged') is True,
            'The pre-existing join-only control changed')
saved = observations.get('snapshot:primary_saved', {})
reloaded = observations.get('snapshot:primary_reloaded', {})
require(saved.get('permissionLevel') == 2 and saved.get('active', {}).get('enabled') is True
        and saved.get('active', {}).get('spawnChance') == 1.0
        and saved.get('active', {}).get('revision') == baseline.get('revision', -2) + 1,
        'The op2 On/1.0 Apply was not recorded with a revision increment')
require(saved.get('active') is not None and saved.get('active') == reloaded.get('active')
        and saved.get('disk', {}).get('sha256') == reloaded.get('disk', {}).get('sha256'),
        'Reload did not retain the acknowledged active and disk state')
negative_before = observations.get('snapshot:nonop_before', {})
for key in ['snapshot:nonop_after', 'snapshot:nonop_key_after', 'finish']:
    observation = observations.get(key, {})
    require(observation.get('permissionLevel') == 0 and observation.get('active') == negative_before.get('active')
            and observation.get('disk', {}).get('sha256') == negative_before.get('disk', {}).get('sha256'),
            f'{key}: non-op request mutated state or was not actually unprivileged')
results = client.get('results', {})
require(results.get('primarySaveAcknowledged') is True and results.get('pacedApplyReload') == 'passed',
        'Actual Apply acknowledgment/Reload checks did not pass')
require(results.get('freshSpawnWithoutRestart') == 'passed' and results.get('existingMobUnchanged') is True,
        'Fresh assignment without restart or existing-mob preservation is incomplete')
fresh = results.get('freshSpawn', {})
require(fresh.get('finalizeObserved') is True and fresh.get('joinObserved') is True
        and fresh.get('spawnType') == 'COMMAND' and fresh.get('owned') is True and bool(fresh.get('traits')),
        'Fresh mob lacks the normal finalization/join/assignment proof')
for stage in ['finalize_before', 'finalize_after', 'join']:
    require(any(e.get('stage') == stage and e.get('uuid') == fresh.get('uuid')
                and e.get('eventCanceled') is False for e in server.get('spawnEvents', [])),
            f'Missing uncanceled normal spawn event: {stage}')
require(results.get('deoppedOpenEditorApplyDenied') is True and results.get('nonopKeyOpenDenied') is True
        and results.get('permissionChecks') == 'passed', 'Actual non-op input controls did not pass')
rapid = results.get('rapidInteraction', {})
classification = rapid.get('classification')
require(classification in ['acknowledged_and_retained', 'silent_throttle_timeout_reverted'],
        'Rapid interaction is missing or inconclusive')
regression = classification == 'silent_throttle_timeout_reverted'
if manifest['comparisonRole'] == 'candidate_fix':
    require(classification == 'acknowledged_and_retained' and rapid.get('withinFiveObservedServerTicks') is True,
            'Corrected JAR did not retain Apply inside the reproduced timing window')
    immediate = results.get('rapidReloadAfterSave', {})
    require(immediate.get('status') == 'passed' and immediate.get('withinWriteThrottleWindow') is True
            and immediate.get('productionTimeoutObserved') is False
            and immediate.get('savedRevision') == immediate.get('reloadedRevision')
            and immediate.get('savedReplySerial', -1) < immediate.get('reloadReplySerial', -1),
            'Immediate Reload after the real Saved reply did not pass inside the write window')
    after_save_reload = observations.get('snapshot:rapid_reload_after_save', {})
    applied = observations.get('snapshot:rapid_probe', {})
    require(after_save_reload.get('active') is not None and after_save_reload.get('active') == applied.get('active')
            and after_save_reload.get('disk', {}).get('sha256') == applied.get('disk', {}).get('sha256'),
            'Immediate Reload changed the acknowledged active or saved state')
if regression:
    anchor = observations.get('snapshot:rapid_reload_anchor', {})
    probe = observations.get('snapshot:rapid_probe', {})
    deadline = anchor.get('productionRequestDeadline', -1)
    require(rapid.get('productionTimeoutObserved') is True and probe.get('gameTime', -1) < deadline
            and probe.get('productionRequestDeadline') == deadline and probe.get('active') == anchor.get('active'),
            'Silent-throttle classification lacks the concrete unchanged-deadline/state evidence')
manifest['validationFailures'] = failures
manifest['coverageOutcome'] = 'MISSING_OR_INCOMPLETE' if failures else ('BASELINE_RAPID_APPLY_DEFECT_REPRODUCED' if regression else 'FOCUSED_CHECKS_PASSED')
manifest['productRegressionDetected'] = regression
(root / 'editor-flow-manifest.json').write_text(json.dumps(manifest, indent=2) + '\n')
print(json.dumps({'run': manifest['run'], 'profile': manifest['profile'], 'workflowOutcome': manifest['workflowOutcome'],
                  'productionJar': manifest['productionJar'], 'coverageOutcome': manifest['coverageOutcome'],
                  'validationFailures': failures, 'fileCount': len(files)}, indent=2))
if failures or regression:
    raise SystemExit(1)
