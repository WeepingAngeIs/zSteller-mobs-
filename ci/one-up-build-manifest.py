"""Verify a hosted-only candidate and scope every byte difference against exact test.2."""
import hashlib
import json
import os
import struct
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
debug_only = {'dev/anya/stellarmobs/config/StellarConfig$TraitRule.class',
              'dev/anya/stellarmobs/config/StellarConfig$EntityRule.class',
              'dev/anya/stellarmobs/config/StellarConfig$LootRule.class',
              'dev/anya/stellarmobs/config/StellarConfig$PotionRule.class',
              'dev/anya/stellarmobs/client/StellarAdminScreen$PetalButton.class'}


def without_debug_line_numbers(data):
    """Normalize only LineNumberTable line fields, retaining all code/pool/other data."""
    result = bytearray(data)
    assert result[:4] == b'\xca\xfe\xba\xbe'
    u2 = lambda p: struct.unpack_from('>H', result, p)[0]
    u4 = lambda p: struct.unpack_from('>I', result, p)[0]
    pool, cursor, index = {}, 10, 1
    sizes = {3: 4, 4: 4, 5: 8, 6: 8, 7: 2, 8: 2, 9: 4, 10: 4,
             11: 4, 12: 4, 15: 3, 16: 2, 17: 4, 18: 4, 19: 2, 20: 2}
    while index < u2(8):
        tag = result[cursor]; cursor += 1
        if tag == 1:
            length = u2(cursor); cursor += 2
            pool[index] = bytes(result[cursor:cursor + length]); cursor += length
        else:
            assert tag in sizes, f'Unknown constant-pool tag {tag}'
            cursor += sizes[tag]
            if tag in (5, 6):
                index += 1
        index += 1

    def attributes(position, count):
        for _ in range(count):
            name, length = pool[u2(position)], u4(position + 2)
            body = position + 6
            if name == b'LineNumberTable':
                assert length == 2 + 4 * u2(body)
                for entry in range(u2(body)):
                    # Keep start_pc, counts and attribute lengths exactly unchanged.
                    line = body + 2 + 4 * entry + 2
                    result[line:line + 2] = b'\0\0'
            elif name == b'Code':
                nested = body + 8 + u4(body + 4)
                nested += 2 + 8 * u2(nested)
                assert attributes(nested + 2, u2(nested)) == body + length
            position = body + length
        return position

    cursor += 6
    cursor += 2 + 2 * u2(cursor)
    for _ in range(2):  # fields, methods
        count = u2(cursor); cursor += 2
        for _ in range(count):
            cursor = attributes(cursor + 8, u2(cursor + 6))
    cursor = attributes(cursor + 2, u2(cursor))
    assert cursor == len(result)
    return bytes(result)


assert set(changed) <= allowed | debug_only, f'Unreviewed production differences: {set(changed) - allowed - debug_only}'
for name in debug_only:
    assert without_debug_line_numbers(before[name]) == without_debug_line_numbers(after[name]), f'Executable/pool data changed in {name}'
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
          'debugLineNumberOnlyEntries': sorted(set(changed) & debug_only),
          'priorPassingChecksReusedNotRerun': ['test.2 Apply/Reload and permissions', 'test.2 real natural-spawn rules and process restart', 'test.2 published legacy coexistence', 'original ordinary-inventory Disarm and safe-in-hand checks']}
Path('evidence-output/one-up-build.json').write_text(json.dumps(record, indent=2) + '\n')
Path('evidence-output/JAR-SHA256.txt').write_text(f"{record['sha256']}  {candidate.name}\n")
with Path(os.environ['GITHUB_ENV']).open('a') as env:
    env.write(f"STELLAR_TEST_JAR_SHA256={record['sha256']}\n")
print(json.dumps(record, indent=2))
