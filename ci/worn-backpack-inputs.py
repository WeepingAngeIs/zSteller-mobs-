"""Exact public inputs already pinned in the authorized Bundle Mods fixture."""
import hashlib
import json
import os
import urllib.request
import zipfile
from pathlib import Path

assert os.environ.get('GITHUB_ACTIONS') == 'true'
assert os.environ.get('RUNNER_ENVIRONMENT') == 'github-hosted'
assert os.environ.get('GITHUB_REPOSITORY') == 'WeepingAngeIs/zSteller-mobs-'
assert os.environ.get('GITHUB_REF') == 'refs/heads/codex/stellar-mobs-20261130'
out = Path('evidence-output'); out.mkdir(exist_ok=True)
root = Path('baseline/dependencies'); root.mkdir(parents=True, exist_ok=True)
pins = [
    {'path': 'baseline/stellar-mobs-0.1.0-test.3.jar', 'bytes': 132738,
     'sha256': 'be5011315ad96b222ba5e7480d9b48a4433aad433a480222a1fa7389e8ea3a69',
     'repository': 'WeepingAngeIs/zSteller-mobs-', 'sourceCommit': '5a694a23d49d54f3cc958657be58954c3515eb94',
     'sourceRun': '46853413554', 'artifactId': 15590801467, 'modId': 'stellarmobs', 'version': '0.1.0-test.3'},
    {'path': 'baseline/store-it/anya-storage-plus-0.3.0-beta.9-camera.jar', 'bytes': 9138204,
     'sha256': '7c4efed5b7cc3f93db029ba235d153366848fb33a3cf6b018dd7343281562912',
     'repository': 'WeepingAngeIs/zSortange', 'sourceCommit': '5a8c11702aacf920d67b5e5e0720e229b06c42a3',
     'sourceRun': '46172436835', 'artifactId': 15274681386, 'modId': 'anyastorage', 'version': '0.3.0-beta.9-camera'},
    {'path': str(root/'accessories-neoforge-1.1.0-beta.53+1.21.1.jar'), 'modId': 'accessories',
     'version': '1.1.0-beta.53+1.21.1', 'sha256': '10017a3da78ea63e9ece27a1ca32f8cf490362f348778cf8cb759e7282f3beb0',
     'url': 'https://www.cursemaven.com/curse/maven/accessories-938917/7583320/accessories-938917-7583320.jar',
     'approvalProvenance': 'https://github.com/WeepingAngeIs/zInventory-Flow/blob/76c658e430ef9a35c49763b1edf7b0af8f7e0a16/scripts/prepare_compat_fixtures.py'},
    {'path': str(root/'owo-lib-neoforge-0.12.15.5-beta.1+1.21.jar'), 'modId': 'owo',
     'version': '0.12.15.5-beta.1+1.21', 'sha256': 'de6ed336bd80154b7241a7b3276694befc1c94550add8bcdfe7f82e5172fd13d',
     'url': 'https://www.cursemaven.com/curse/maven/owo-lib-532610/6785734/owo-lib-532610-6785734.jar',
     'approvalProvenance': 'https://github.com/WeepingAngeIs/zInventory-Flow/blob/76c658e430ef9a35c49763b1edf7b0af8f7e0a16/scripts/prepare_parity_fixtures.py'}
]
for pin in pins:
    path = Path(pin['path'])
    if 'url' in pin:
        with urllib.request.urlopen(pin['url'], timeout=60) as response:
            data = response.read(64*1024*1024+1)
        assert len(data) <= 64*1024*1024 and hashlib.sha256(data).hexdigest() == pin['sha256'], f'Exact approved input unavailable: {pin["modId"]}'
        path.write_bytes(data)
    elif not path.is_file():
        matches = list(path.parent.rglob(path.name))
        assert len(matches) == 1, f'Exact retained artifact missing: {path.name}'
        path.write_bytes(matches[0].read_bytes())
    data = path.read_bytes()
    assert hashlib.sha256(data).hexdigest() == pin['sha256'] and len(data) == pin.get('bytes', len(data)), f'Exact bytes differ: {path.name}'
    with zipfile.ZipFile(path) as archive:
        assert pin['modId'] in archive.read('META-INF/neoforge.mods.toml').decode(), 'Wrong mod metadata'
        assert not any('/evidence/' in n for n in archive.namelist()), 'Fixture code in production input'
    pin.update(bytes=len(data), verified=True)
record = {'inputs': pins, 'fixtureCommit': os.environ['GITHUB_SHA'], 'fixtureRun': os.environ['GITHUB_RUN_ID'],
          'externalDependenciesRedistributed': False, 'retainedBaselineExecuted': False,
          'loadedBagAndOneUpRerun': False, 'minimalNativeAccessoriesFixture': True,
          'excluded': ['Accessories Compatibility Layer', 'Cloth Config', 'Better Combat', 'private full-pack data']}
(out/'worn-backpack-inputs.json').write_text(json.dumps(record, indent=2)+'\n')
print(json.dumps(record, indent=2))
