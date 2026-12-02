"""Hosted build scope check against the exact retained test.3 binary."""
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
baseline = Path('baseline/stellar-mobs-0.1.0-test.3.jar')
candidate = Path('build/libs/stellar-mobs-0.1.0-test.4.jar')
old = baseline.read_bytes()
assert len(old) == 132738 and hashlib.sha256(old).hexdigest() == 'be5011315ad96b222ba5e7480d9b48a4433aad433a480222a1fa7389e8ea3a69'
with zipfile.ZipFile(baseline) as z:
    before = {n: z.read(n) for n in z.namelist() if not n.endswith('/')}
with zipfile.ZipFile(candidate) as z:
    after = {n: z.read(n) for n in z.namelist() if not n.endswith('/')}
meta = tomllib.loads(after['META-INF/neoforge.mods.toml'].decode())
assert [m['modId'] for m in meta['mods']] == ['stellarmobs'] and meta['mods'][0]['version'] == '0.1.0-test.4'
assert not any('/evidence/' in n or 'stellarmobsevidence' in n for n in after)
changed = sorted(n for n in before.keys() | after.keys() if before.get(n) != after.get(n))
allowed = {'META-INF/MANIFEST.MF', 'META-INF/neoforge.mods.toml',
           'dev/anya/stellarmobs/disarm/DisarmService.class', 'dev/anya/stellarmobs/disarm/DisarmService$1.class',
           'dev/anya/stellarmobs/disarm/DisarmResult.class', 'dev/anya/stellarmobs/disarm/DisarmResult$Status.class',
           'dev/anya/stellarmobs/disarm/StoreItBackpackAdapter.class', 'dev/anya/stellarmobs/disarm/StoreItBackpackAdapter$Api.class'}
debug_only = {'dev/anya/stellarmobs/disarm/DisarmService$VanillaInventoryPort.class'}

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


assert set(changed) <= allowed | debug_only, f'Unexpected production changes: {set(changed)-allowed-debug_only}'
for name in debug_only:
    assert without_debug_line_numbers(before[name]) == without_debug_line_numbers(after[name]), f'Ordinary inventory executable code changed: {name}'
for prefix in ('dev/anya/stellarmobs/network/', 'dev/anya/stellarmobs/client/', 'dev/anya/stellarmobs/config/', 'dev/anya/stellarmobs/core/', 'presets/'):
    assert all(before[n] == after.get(n) for n in before if n.startswith(prefix)), f'Out-of-scope change: {prefix}'
for name in ('InventoryTransaction', 'AttemptGate'):
    assert before[f'dev/anya/stellarmobs/disarm/{name}.class'] == after[f'dev/anya/stellarmobs/disarm/{name}.class']
data = candidate.read_bytes()
record = {'candidate': candidate.name, 'bytes': len(data), 'sha256': hashlib.sha256(data).hexdigest(),
          'commit': os.environ['GITHUB_SHA'], 'run': os.environ['GITHUB_RUN_ID'], 'attempt': os.environ['GITHUB_RUN_ATTEMPT'],
          'baseline': baseline.name, 'baselineSha256': hashlib.sha256(old).hexdigest(),
          'baselineSourceCommit': '5a694a23d49d54f3cc958657be58954c3515eb94', 'baselineRun': '46853413554',
          'productionOnly': True, 'changedEntries': changed, 'allOtherEntriesByteIdentical': True,
          'debugLineNumberOnlyEntries': sorted(set(changed) & debug_only),
          'priorPassingChecksReusedNotRerun': ['Apply/Reload', '1UP', 'loaded/carried Store It bag', 'natural spawn and restart', 'published legacy coexistence']}
Path('evidence-output/worn-backpack-build.json').write_text(json.dumps(record, indent=2) + '\n')
Path('evidence-output/JAR-SHA256.txt').write_text(f"{record['sha256']}  {candidate.name}\n")
with Path(os.environ['GITHUB_ENV']).open('a') as env:
    env.write(f"STELLAR_TEST_JAR_SHA256={record['sha256']}\n")
print(json.dumps(record, indent=2))
