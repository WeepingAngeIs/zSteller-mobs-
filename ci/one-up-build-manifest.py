"""Verify a hosted-only candidate and scope every byte difference against exact test.2."""
import hashlib
import json
import os
import tomllib
import zipfile
from pathlib import Path

assert os.environ.get('GITHUB_ACTIONS') == 'true'
assert os.environ.get('RUNNER_ENVIRONMENT') == 'github-hosted'
assert os.environ.get('GITHUB_REPOSITORY') == 'WeepingAngeIs/zSteller-mobs-'
assert os.environ.get('GITHUB_REF') == 'refs/heads/codex/stellar-mobs-20261130'
baseline = Path('baseline/stellar-mobs-0.1.0-test.2.jar')
candidate = Path('build/libs/stellar-mobs-0.1.0-test.3.jar')
old = baseline.read_bytes()
assert len(old) == 131967 and hashlib.sha256(old).hexdigest() == 'ac18b3a21bd16e5c75e120bacc0143d8cdeee96e016779fc60dfcdc2f45626a1'
with zipfile.ZipFile(baseline) as archive:
    before = {name: archive.read(name) for name in archive.namelist() if not name.endswith('/')}
with zipfile.ZipFile(candidate) as archive:
    after = {name: archive.read(name) for name in archive.namelist() if not name.endswith('/')}
    meta = tomllib.loads(after['META-INF/neoforge.mods.toml'].decode())
    assert [m['modId'] for m in meta['mods']] == ['stellarmobs']
    assert meta['mods'][0]['version'] == '0.1.0-test.3'
    assert not any('/evidence/' in n or 'stellarmobsevidence' in n or 'stellaroneupevidence' in n for n in after)
changed = sorted(n for n in before.keys() | after.keys() if before.get(n) != after.get(n))
allowed = {'META-INF/MANIFEST.MF', 'META-INF/neoforge.mods.toml',
           'dev/anya/stellarmobs/core/Trait.class', 'dev/anya/stellarmobs/core/MobState.class',
           'dev/anya/stellarmobs/core/StellarEngine.class', 'dev/anya/stellarmobs/core/StellarEngine$1.class',
           'dev/anya/stellarmobs/config/StellarConfig.class',
           'dev/anya/stellarmobs/client/TraitIcons.class', 'dev/anya/stellarmobs/client/StellarHud.class',
           'dev/anya/stellarmobs/client/StellarAdminScreen.class'}
assert set(changed) <= allowed, f'Unreviewed production differences: {set(changed) - allowed}'
assert before['presets/unyielding-candidate.json'] == after['presets/unyielding-candidate.json']
assert before['presets/unyielding-1.0.14-source.json'] == after['presets/unyielding-1.0.14-source.json']
for prefix in ['dev/anya/stellarmobs/network/', 'dev/anya/stellarmobs/disarm/']:
    assert all(before[n] == after.get(n) for n in before if n.startswith(prefix))
for name in ['ProtectionChecks', 'FadeRule', 'MovementDirection', 'PotionPool']:
    path = f'dev/anya/stellarmobs/core/{name}.class'
    assert before[path] == after[path]
assert before['dev/anya/stellarmobs/config/ConfigStore.class'] == after['dev/anya/stellarmobs/config/ConfigStore.class']
data = candidate.read_bytes()
record = {'candidate': candidate.name, 'bytes': len(data), 'sha256': hashlib.sha256(data).hexdigest(),
          'commit': os.environ['GITHUB_SHA'], 'run': os.environ['GITHUB_RUN_ID'], 'attempt': os.environ['GITHUB_RUN_ATTEMPT'],
          'baseline': baseline.name, 'baselineSha256': hashlib.sha256(old).hexdigest(),
          'baselineSourceCommit': 'deaf09de74e8d03ebca263518fb8d08c3aa5b272', 'baselineRun': '46811157201',
          'productionOnly': True, 'changedEntries': changed, 'allOtherEntriesByteIdentical': True,
          'priorPassingChecksReusedNotRerun': ['test.2 Apply/Reload and permissions', 'test.2 real natural-spawn rules and process restart', 'test.2 published legacy coexistence', 'original ordinary-inventory Disarm and safe-in-hand checks']}
Path('evidence-output/one-up-build.json').write_text(json.dumps(record, indent=2) + '\n')
Path('evidence-output/JAR-SHA256.txt').write_text(f"{record['sha256']}  {candidate.name}\n")
with Path(os.environ['GITHUB_ENV']).open('a') as env:
    env.write(f"STELLAR_TEST_JAR_SHA256={record['sha256']}\n")
print(json.dumps(record, indent=2))
