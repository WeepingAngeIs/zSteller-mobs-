"""Pin the already-built candidates. Never fetch a substitute or publish a dependency."""
import hashlib
import json
import os
import zipfile
from pathlib import Path

assert os.environ.get('GITHUB_ACTIONS') == 'true'
assert os.environ.get('RUNNER_ENVIRONMENT') == 'github-hosted'
assert os.environ.get('GITHUB_REPOSITORY') == 'WeepingAngeIs/zSteller-mobs-'
assert os.environ.get('GITHUB_REF') == 'refs/heads/codex/stellar-mobs-20261130'
out = Path('evidence-output')
out.mkdir(exist_ok=True)
pins = [
    {'path': 'baseline/stellar-mobs-0.1.0-test.3.jar', 'bytes': 132738,
     'sha256': 'be5011315ad96b222ba5e7480d9b48a4433aad433a480222a1fa7389e8ea3a69',
     'repository': 'WeepingAngeIs/zSteller-mobs-', 'sourceCommit': '5a694a23d49d54f3cc958657be58954c3515eb94',
     'sourceRun': '46853413554', 'artifactId': 15590801467, 'modId': 'stellarmobs', 'version': '0.1.0-test.3'},
    {'path': 'baseline/store-it/anya-storage-plus-0.3.0-beta.9-camera.jar', 'bytes': 9138204,
     'sha256': '7c4efed5b7cc3f93db029ba235d153366848fb33a3cf6b018dd7343281562912',
     'repository': 'WeepingAngeIs/zSortange', 'sourceCommit': '5a8c11702aacf920d67b5e5e0720e229b06c42a3',
     'sourceRun': '46172436835', 'artifactId': 15274681386, 'modId': 'anyastorage', 'version': '0.3.0-beta.9-camera'}
]
for pin in pins:
    path = Path(pin['path'])
    # The upstream artifact may preserve a directory. Accept only one exact
    # filename/hash and normalize its location; this never chooses another build.
    if not path.is_file():
        matches = list(path.parent.rglob(path.name))
        assert len(matches) == 1, f'Exact input unavailable: {path.name}'
        path.write_bytes(matches[0].read_bytes())
    data = path.read_bytes()
    assert len(data) == pin['bytes'] and hashlib.sha256(data).hexdigest() == pin['sha256'], f'Exact input mismatch: {path.name}'
    with zipfile.ZipFile(path) as jar:
        metadata = jar.read('META-INF/neoforge.mods.toml').decode()
        assert pin['modId'] in metadata and pin['version'] in metadata
        assert not any('/evidence/' in n for n in jar.namelist()), 'Production candidate contains fixture classes'
    pin['verified'] = True
manifest = {'inputs': pins, 'fixtureCommit': os.environ['GITHUB_SHA'], 'fixtureRun': os.environ['GITHUB_RUN_ID'],
            'reuseWithoutProductionRebuild': True, 'dependencyRedistributed': False,
            'previousOneUpAndEditorAndNaturalChecksRepeated': False}
(out / 'store-it-inputs.json').write_text(json.dumps(manifest, indent=2) + '\n')
print(json.dumps(manifest, indent=2))
