"""Reuse the exact hosted build and completed scale-two observations, without rerunning either."""
import hashlib
import json
import os
import shutil
from pathlib import Path

assert os.environ.get('GITHUB_ACTIONS') == 'true'
assert os.environ.get('RUNNER_ENVIRONMENT') == 'github-hosted'
assert os.environ.get('GITHUB_REPOSITORY') == 'WeepingAngeIs/zSteller-mobs-'
assert os.environ.get('GITHUB_REF') == 'refs/heads/codex/stellar-mobs-20261130'

candidate = Path('candidate/stellar-mobs-0.1.0-test.5.jar')
sha = '4b4ff0effbb1bb7b2eab7601e93102d0127a4cd51c306c215ded6f8d09e49fc3'
source = 'd08e46377a103922b760595a7c5b9ebdc6df729b'
first_run = '46939003395'
assert candidate.stat().st_size == 142166
assert hashlib.sha256(candidate.read_bytes()).hexdigest() == sha == os.environ['STELLAR_TEST_JAR_SHA256']

retained = Path('retained/editor-first')
hashes = {
    'editor/client/manifest.json': '2b85ec9ea0ff2fe1c068f320a9674c642cfd1352e462ad06b71c0510b31911e9',
    'editor/server/server.json': 'ced0d45481eee732b8c12def940a23bdf4c6a263e66b7e9391db0e83844ae7af',
    'editor-visibility-build.json': 'd47e7c91ce1a154002b769bc1a9d39735f5c9f5c90c539dde99f0308390834a1',
}
for name, expected in hashes.items():
    assert hashlib.sha256((retained / name).read_bytes()).hexdigest() == expected, name
build = json.loads((retained / 'editor-visibility-build.json').read_text())
partial = json.loads((retained / 'editor/client/manifest.json').read_text())
assert build['sha256'] == sha and build['commit'] == source and build['run'] == first_run
assert build['gameplayNetworkConfigDisarmAndPresetsByteIdentical'] is True
assert partial['fixtureCommit'] == source and partial['githubRunId'] == first_run
assert partial['status'] == 'failed' and partial['error'] == 'java.lang.IllegalStateException: Step timed out: capture_scale4-01-world-editor.png'
assert partial['results']['visibilityScale2']['status'] == 'passed'

root = Path('evidence-output')
root.mkdir(exist_ok=True)
shutil.copytree(retained, root / 'retained/first')
shutil.copyfile(retained / 'editor-visibility-build.json', root / 'editor-visibility-build.json')
record = {
    'candidate': candidate.name, 'bytes': candidate.stat().st_size, 'sha256': sha,
    'candidateSourceCommit': source, 'candidateBuildRun': first_run, 'candidateArtifact': '15639480541',
    'fixtureCommit': os.environ['GITHUB_SHA'], 'run': os.environ['GITHUB_RUN_ID'],
    'retainedEvidenceArtifact': '15638461832', 'retainedReportHashes': hashes,
    'retainedWorkflowConclusion': 'failure',
    'retainedCoverage': 'Only completed scale-two captures, native interactions and authoritative save/reload observations are reused.',
    'excludedRetainedCoverage': 'The scale-four reference and failure diagnostic do not establish a compact-scale pass.',
    'newRuntimeCoverage': 'Only scale four and compact non-op controls; fresh disposable server, same exact production JAR.',
    'productionRebuilt': False, 'normalScaleRerun': False,
}
(root / 'editor-visibility-inputs.json').write_text(json.dumps(record, indent=2) + '\n')
print(json.dumps(record, indent=2))
