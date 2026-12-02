"""Hosted-only exact presentation scope and artifact identity; retained baselines are never rebuilt."""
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
banner_only = os.environ.get('STELLAR_EDITOR_BANNER_ONLY') == 'true'
version = '0.1.0-test.7' if banner_only else '0.1.0-test.6'
baseline = Path('baseline/stellar-mobs-0.1.0-test.6.jar' if banner_only else 'baseline/stellar-mobs-0.1.0-test.4.jar')
candidate = Path(f'build/libs/stellar-mobs-{version}.jar')
old = baseline.read_bytes()
baseline_bytes = 142264 if banner_only else 142180
baseline_sha = 'bf400b09b5dd3df602b4a335daa78adbc88dc5fddf6acb5275b1ff9e8e27d35c' if banner_only else 'cedafcdc1168a58d2ed891586d7f94fb1ec407b8121c16bb1dc109479bf42e12'
assert len(old) == baseline_bytes and hashlib.sha256(old).hexdigest() == baseline_sha
with zipfile.ZipFile(baseline) as z:
    before = {n: z.read(n) for n in z.namelist() if not n.endswith('/')}
with zipfile.ZipFile(candidate) as z:
    after = {n: z.read(n) for n in z.namelist() if not n.endswith('/')}
assert before.keys() == after.keys(), 'Production entries were added or removed'
meta = tomllib.loads(after['META-INF/neoforge.mods.toml'].decode())
assert [m['modId'] for m in meta['mods']] == ['stellarmobs'] and meta['mods'][0]['version'] == version
assert not any('/evidence/' in n or 'stellarmobsevidence' in n for n in after)
changed = sorted(n for n in before if before[n] != after[n])
allowed = {'META-INF/MANIFEST.MF', 'META-INF/neoforge.mods.toml', 'dev/anya/stellarmobs/client/StellarAdminScreen.class'}
debug_only = {n for n in before if n.startswith('dev/anya/stellarmobs/client/StellarAdminScreen$') and n.endswith('.class')}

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

assert set(changed) <= allowed | debug_only, f'Unreviewed production changes: {set(changed)-allowed-debug_only}'
for name in debug_only:
    assert without_debug_line_numbers(before[name]) == without_debug_line_numbers(after[name]), f'Nested editor executable code changed: {name}'
for prefix in ('dev/anya/stellarmobs/network/', 'dev/anya/stellarmobs/disarm/', 'dev/anya/stellarmobs/config/', 'dev/anya/stellarmobs/core/', 'presets/'):
    assert all(before[n] == after[n] for n in before if n.startswith(prefix)), f'Gameplay or persistence changed: {prefix}'
data = candidate.read_bytes()
record = {'candidate': candidate.name, 'bytes': len(data), 'sha256': hashlib.sha256(data).hexdigest(),
          'commit': os.environ['GITHUB_SHA'], 'run': os.environ['GITHUB_RUN_ID'], 'attempt': os.environ['GITHUB_RUN_ATTEMPT'],
          'baseline': baseline.name, 'baselineSha256': hashlib.sha256(old).hexdigest(),
          'baselineSourceCommit': 'c1ba3de937723a314a0590b353859cceafbe6fc1' if banner_only else 'd4d997b595397fa78e60774780c349df4d2c43cc',
          'baselineRun': '46947059970' if banner_only else '46867854508',
          'productionOnly': True, 'changedEntries': changed, 'allOtherEntriesByteIdentical': True,
          'debugLineNumberOnlyEntries': sorted(set(changed) & debug_only),
          'gameplayNetworkConfigDisarmAndPresetsByteIdentical': True,
          'priorPassingChecksReusedNotRerun': (['test.6 editor visibility, native Apply/Reload, non-op and compact help run 46947059970'] if banner_only else []) + ['test.4 worn Store It transfer/full-bag/protection/reload', 'test.4 duplicate worn identity/reload run 46934898623', 'test.3 loaded-bag and 1UP', 'natural-spawn/restart and authorized legacy coexistence'],
          'newScope': 'One compact banner wrapping/native input session; no Apply or full editor matrix' if banner_only else 'Editor-only world visibility, native navigation and Apply/Reload at normal/compact scales; standalone fixture'}
Path('evidence-output/' + ('editor-banner-build.json' if banner_only else 'editor-visibility-build.json')).write_text(json.dumps(record, indent=2) + '\n')
Path('evidence-output/JAR-SHA256.txt').write_text(f"{record['sha256']}  {candidate.name}\n")
with Path(os.environ['GITHUB_ENV']).open('a') as env:
    env.write(f"STELLAR_TEST_JAR_SHA256={record['sha256']}\n")
print(json.dumps(record, indent=2))
