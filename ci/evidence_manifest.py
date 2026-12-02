"""Record observed hosted outcomes; incomplete or failed stages never imply a pass."""
import hashlib
import json
import os
import pathlib
import re
import sys
import tomllib
import xml.etree.ElementTree as ET
import zipfile

root = pathlib.Path(__file__).resolve().parents[1]
out = root / 'evidence-output'
out.mkdir(exist_ok=True)
errors = []
steps = {name: os.environ.get('STELLAR_OUTCOME_' + name.upper()) or 'not_reported'
         for name in ('build', 'standalone', 'opac', 'visual')}
record = {
    'commit': os.environ.get('GITHUB_SHA'), 'run_id': os.environ.get('GITHUB_RUN_ID'),
    'run_attempt': os.environ.get('GITHUB_RUN_ATTEMPT'),
    'run_url': f"https://github.com/{os.environ.get('GITHUB_REPOSITORY')}/actions/runs/{os.environ.get('GITHUB_RUN_ID')}",
    'java': 21, 'minecraft': '1.21.1', 'neoforge': '21.1.249',
    'scope': 'Standalone synthetic dedicated-server tests; exact-version OPAC fixture; separate real client visual demonstration. Not full Unyielding or live/TEST verification.',
    'step_outcomes': steps, 'headless_screenshots': False, 'screenshots': [],
    'unit_suites': [], 'unit_report_errors': [], 'runtime_jar_checks': {},
    'visual': {'completion_verified': False}, 'errors': errors,
}

def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

jar = root / 'build/libs/stellar-mobs-0.1.0-test.3.jar'
jar_hash = None
if jar.is_file():
    jar_hash = sha(jar)
    record['jar'] = {'name': jar.name, 'sha256': jar_hash, 'bytes': jar.stat().st_size}
    try:
        with zipfile.ZipFile(jar) as archive:
            names = archive.namelist()
            metadata = tomllib.loads(archive.read('META-INF/neoforge.mods.toml').decode())
            mod_ids = [entry.get('modId') for entry in metadata.get('mods', [])]
            leaked = any('/evidence/' in name or 'stellarmobsevidence' in name for name in names)
            leaked |= mod_ids != ['stellarmobs']
            record['production_has_evidence_harness'] = leaked
            if leaked:
                errors.append('Production JAR contains evidence content or unexpected mod metadata')
    except Exception as exc:
        errors.append('Production JAR inspection failed: ' + type(exc).__name__)
elif steps['build'] == 'success':
    errors.append('Successful build step produced no expected production JAR')
if steps['build'] == 'success' and (not jar_hash or jar_hash != os.environ.get('STELLAR_TEST_JAR_SHA256')):
    errors.append('Production JAR does not match the workflow test JAR hash')

for path in sorted((root / 'build/test-results').glob('**/TEST-*.xml')):
    try:
        suite = ET.parse(path).getroot()
        if suite.tag != 'testsuite':
            raise ValueError('Expected testsuite root')
        counts = {key: int(suite.attrib[key]) for key in ('tests', 'failures', 'errors', 'skipped')}
        if any(value < 0 for value in counts.values()):
            raise ValueError('Negative result count')
        record['unit_suites'].append({'file': str(path.relative_to(root)), 'name': suite.attrib.get('name'), **counts})
    except Exception as exc:
        record['unit_report_errors'].append({'file': str(path.relative_to(root)), 'error': type(exc).__name__})
if record['unit_report_errors']:
    errors.append('Malformed unit result files; see unit_report_errors')
if steps['build'] == 'success' and (not record['unit_suites'] or
        sum(s['tests'] - s['skipped'] for s in record['unit_suites']) <= 0 or
        any(s['failures'] or s['errors'] for s in record['unit_suites'])):
    errors.append('Successful build step has missing, empty, or failed unit evidence')

expected_game_tests = sum(len(re.findall(r'(?m)^\s*@GameTest\s*\(', path.read_text()))
                          for path in (root / 'src/evidence').glob('**/*.java')
                          if '@GameTestHolder("stellarmobsevidence")' in path.read_text())
record['expected_game_test_annotations'] = expected_game_tests
record['game_test_runs'] = {}
for stage in ('standalone',):
    log = out / ('gametest-' + stage + '.log')
    text = log.read_text(errors='replace') if log.is_file() else ''
    discovered = [int(n) for n in re.findall(r'\b(\d+) tests are now running\b', text)]
    completed = [int(n) for n in re.findall(r'\b(\d+) GAME TESTS COMPLETE IN\b', text)]
    failures = [int(n) for n in re.findall(r'\b(\d+) (?:required|optional) tests? failed\b', text)]
    counts_match = (expected_game_tests > 0 and bool(discovered) and bool(completed)
                    and all(n == expected_game_tests for n in discovered + completed))
    record['game_test_runs'][stage] = {
        'expected_tests': expected_game_tests,
        'discovered_tests': discovered[-1] if discovered else None,
        'completed_tests': completed[-1] if completed else None,
        'discovery_summary_missing': not discovered,
        'completion_summary_missing': not completed,
        'counts_match_expected': counts_match,
        'reported_failed_tests': sum(failures),
        'failure_summary_observed': bool(failures),
    }
    if steps[stage] == 'success' and (not counts_match or any(failures)):
        errors.append(stage + ' has missing/mismatched GameTest counts or reported failed tests')
    verified = bool(jar_hash and re.search(r'STELLAR_GAMETEST_PRODUCTION_JAR: VERIFIED file=\S+ sha256='
                                        + re.escape(jar_hash) + r' workflowHashMatched=true\b', text))
    record['runtime_jar_checks'][stage] = {'verified': verified, 'log_present': log.is_file()}
    if log.is_file():
        record['runtime_jar_checks'][stage]['log_sha256'] = sha(log)
    if steps[stage] == 'success' and not verified:
        errors.append(stage + ' has no matching packaged-JAR runtime verification')

# OPAC requires an ordinary dedicated server's profile services. The specialized
# GameTestServer intentionally lacks those services, so this is a separate actual
# server scenario with its own outcome and identity, not a second GameTest pass.
opac_log = out / 'opac-dedicated.log'
opac_text = opac_log.read_text(errors='replace') if opac_log.is_file() else ''
opac_jar_verified = bool(jar_hash and re.search(r'STELLAR_SERVER_PRODUCTION_JAR: VERIFIED file=\S+ sha256='
                                              + re.escape(jar_hash) + r' workflowHashMatched=true\b', opac_text))
claim_pass = 'STELLAR_OPAC_CLAIM_TEST: EXECUTED_PASS' in opac_text
record['runtime_jar_checks']['opac'] = {'verified': opac_jar_verified, 'log_present': opac_log.is_file(),
                                      'claim_scenario_executed_pass': claim_pass}
if opac_log.is_file():
    record['runtime_jar_checks']['opac']['log_sha256'] = sha(opac_log)
opac_result = out / 'opac/result.json'
record['opac_dedicated'] = {'completion_verified': False, 'result_present': opac_result.is_file(),
                           'scope': 'One actual claim-boundary scenario in an ordinary dedicated server; not a second GameTest suite.'}
if opac_result.is_file():
    try:
        result = json.loads(opac_result.read_text())
        record['opac_dedicated']['result'] = result
        record['opac_dedicated']['result_sha256'] = sha(opac_result)
        loaded = result.get('loadedProductionArtifact', {})
        expected = {'status': 'passed', 'scenario': 'opac_claim_boundary', 'commit': record['commit'],
                    'githubRunId': record['run_id'], 'githubRunAttempt': record['run_attempt'],
                    'opacVersion': '0.33.0', 'testJarSha256': jar_hash,
                    'dedicatedServer': True, 'profileCachePresent': True}
        record['opac_dedicated']['completion_verified'] = (all(value is not None and result.get(key) == value for key, value in expected.items())
            and loaded.get('loadedJarSha256') == jar_hash and loaded.get('matchedWorkflowJar') is True
            and opac_jar_verified and claim_pass)
    except Exception as exc:
        errors.append('OPAC dedicated-server result is malformed: ' + type(exc).__name__)
if steps['opac'] == 'success' and not record['opac_dedicated']['completion_verified']:
    errors.append('OPAC stage has no verified actual dedicated-server claim result for this JAR/run')

complete = out / 'visual/visual-complete.json'
partial = out / 'visual/manifest.json'
visual_file = complete if complete.is_file() else partial
if visual_file.is_file():
    start_errors = len(errors)
    try:
        visual = json.loads(visual_file.read_text())
        record['visual'].update({'reported_status': visual.get('status'), 'manifest_sha256': sha(visual_file),
                                'manifest_file': str(visual_file.relative_to(out))})
        expected = {'commit': record['commit'], 'githubRunId': record['run_id'],
                    'githubRunAttempt': record['run_attempt'], 'testJarSha256': jar_hash}
        if any(value is None or visual.get(key) != value for key, value in expected.items()):
            errors.append('Visual manifest commit/run/attempt/JAR identity does not match this run')
        loaded = visual.get('loadedProductionArtifact', {})
        if loaded.get('loadedJarSha256') != jar_hash or loaded.get('matchedWorkflowJar') is not True:
            errors.append('Visual client did not verify the same packaged production JAR')
        captures = visual.get('captures', [])
        record['visual']['captured_screenshots'] = len(captures)
        declared = set()
        for capture in captures:
            name = capture['file']
            rel = pathlib.PurePosixPath(name)
            path = out / 'visual' / rel
            if rel.is_absolute() or '..' in rel.parts or len(rel.parts) != 2 or rel.parts[0] != 'screenshots' or rel.suffix != '.png' or name in declared:
                raise ValueError('Unsafe, duplicate, or unexpected capture path')
            if path.is_symlink() or not path.is_file() or path.resolve().parent != out.resolve() / 'visual/screenshots':
                raise ValueError('Capture file is missing or outside screenshot directory')
            declared.add(name)
            digest = sha(path)
            if digest != capture['sha256'] or not path.read_bytes().startswith(b'\x89PNG\r\n\x1a\n'):
                raise ValueError('Capture content does not match its declared PNG hash')
            server = capture.get('serverScene', {}).get('productionArtifact', {})
            if server.get('loadedJarSha256') != jar_hash or server.get('matchedWorkflowJar') is not True:
                raise ValueError('Capture server scene does not match the tested JAR')
            record['screenshots'].append({'file': 'visual/' + name, 'sha256': digest,
                                          'scenario': capture.get('scenario'), 'gui_scale': capture.get('guiScaleActual')})
        actual = {str(p.relative_to(out / 'visual')) for p in (out / 'visual').glob('**/*.png')}
        if actual != declared:
            errors.append('Visual directory contains missing or undeclared PNG captures')
        record['visual']['completion_verified'] = (complete.is_file() and visual.get('status') == 'complete'
            and visual.get('expectedScreenshots') == visual.get('capturedScreenshots') == len(captures) == 18
            and len(errors) == start_errors)
    except Exception as exc:
        errors.append('Visual evidence validation failed: ' + type(exc).__name__)
if steps['visual'] == 'success' and not record['visual']['completion_verified']:
    errors.append('Visual step succeeded without a verified complete 18-capture manifest')

all_passed = all(value == 'success' for value in steps.values()) and not errors
record['verification_passed'] = all_passed
record['verification_status'] = ('passed_synthetic_fixture_scope' if all_passed else
    'failed' if errors or 'failure' in steps.values() else 'cancelled' if 'cancelled' in steps.values() else 'incomplete')
(out / 'manifest.json').write_text(json.dumps(record, indent=2) + '\n')
print(json.dumps(record, indent=2))
sys.exit(1 if errors else 0)
