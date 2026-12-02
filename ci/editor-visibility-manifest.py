"""Validate original rendered client evidence; no generated or edited screenshots."""
import hashlib
import json
import os
import struct
import zlib
from pathlib import Path

root = Path('evidence-output')
root.mkdir(exist_ok=True)
failures, pixels = [], []


def require(condition, message):
    if not condition:
        failures.append(message)


def read(path):
    try:
        return json.loads(path.read_text())
    except (OSError, ValueError) as exc:
        failures.append(f'{path}: {exc}')
        return {}


def png(path):
    """Read lossless RGB/RGBA framebuffer bytes with only the Python standard library."""
    data = path.read_bytes()
    assert data[:8] == b'\x89PNG\r\n\x1a\n'
    pos, compressed, dimensions = 8, bytearray(), None
    while pos < len(data):
        size = struct.unpack_from('>I', data, pos)[0]
        kind, body = data[pos + 4:pos + 8], data[pos + 8:pos + 8 + size]
        if kind == b'IHDR':
            width, height, depth, color, compression, filtering, interlace = struct.unpack('>IIBBBBB', body)
            assert depth == 8 and color in (2, 6) and compression == filtering == interlace == 0
            dimensions = (width, height, 3 if color == 2 else 4)
        elif kind == b'IDAT':
            compressed.extend(body)
        pos += size + 12
    assert dimensions is not None
    width, height, channels = dimensions
    stride = width * channels
    raw = zlib.decompress(compressed)
    assert len(raw) == (stride + 1) * height
    previous, rows = bytearray(stride), []
    for y in range(height):
        start = y * (stride + 1)
        mode, row = raw[start], bytearray(raw[start + 1:start + 1 + stride])
        assert mode in range(5)
        for x in range(stride):
            left = row[x - channels] if x >= channels else 0
            above = previous[x]
            corner = previous[x - channels] if x >= channels else 0
            if mode == 1:
                prediction = left
            elif mode == 2:
                prediction = above
            elif mode == 3:
                prediction = (left + above) // 2
            elif mode == 4:
                estimate = left + above - corner
                distances = abs(estimate - left), abs(estimate - above), abs(estimate - corner)
                prediction = left if distances[0] <= min(distances[1:]) else above if distances[1] <= distances[2] else corner
            else:
                prediction = 0
            row[x] = (row[x] + prediction) & 255
        rows.append(row)
        previous = row
    return width, height, channels, rows


build = read(root / 'editor-visibility-build.json')
inputs = read(root / 'editor-visibility-inputs.json')
client = read(root / 'editor/client/editor-complete.json')
server = read(root / 'editor/server/server.json')
first_root = root / 'retained/first'
first_client = read(first_root / 'editor/client/manifest.json')
first_server = read(first_root / 'editor/server/server.json')
for step in ('INPUTS', 'CLIENT'):
    require(os.getenv('STELLAR_OUTCOME_' + step) == 'success', f'{step} did not complete successfully')
require(build.get('gameplayNetworkConfigDisarmAndPresetsByteIdentical') is True, 'Gameplay byte-identity gate missing')
require(inputs.get('sha256') == build.get('sha256') and inputs.get('productionRebuilt') is False
        and inputs.get('normalScaleRerun') is False, 'Exact retained candidate inputs missing')
require(client.get('status') == 'complete' and client.get('editorVisibilityScenario') is True and client.get('compactOnly') is True,
        'Rendered compact visibility client incomplete')
require(server.get('status') == 'observed' and server.get('observationsOnly') is True and server.get('errors') == [], 'Dedicated observer incomplete')
require(first_client.get('status') == 'failed' and first_client.get('error') == 'java.lang.IllegalStateException: Step timed out: capture_scale4-01-world-editor.png',
        'Retained partial fixture failure was not the reviewed capture gate')
require(first_server.get('status') == 'running' and first_server.get('observationsOnly') is True and first_server.get('errors') == [],
        'Retained observer reports a different failure')
for observed_client, observed_server, run, commit, attempt in (
        (client, server, os.getenv('GITHUB_RUN_ID'), os.getenv('GITHUB_SHA'), os.getenv('GITHUB_RUN_ATTEMPT')),
        (first_client, first_server, '46939003395', 'd08e46377a103922b760595a7c5b9ebdc6df729b', '1')):
    metadata = observed_server.get('metadata', {})
    for report, commit_key in ((observed_client, 'fixtureCommit'), (metadata, 'commit')):
        require(report.get('githubRunId') == run and report.get(commit_key) == commit
                and report.get('githubRunAttempt') == attempt, 'Runtime provenance differs')
        identity = report.get('loadedProductionArtifact', {})
        require(identity.get('matchedWorkflowJar') is True and identity.get('loadedJarSha256') == build.get('sha256'), 'Wrong runtime candidate bytes')
        require(report.get('profile') == 'standalone', 'Unexpected dependency profile')
    require(metadata.get('versions', {}) == {'minecraft': '1.21.1', 'neoforge': '21.1.249', 'stellarmobs': '0.1.0-test.5', 'stellarmobsevidence': '0.1.0-test.5'},
            'Unexpected versions or dependency substitution')
    require(str(metadata.get('javaRuntime', '')).startswith('21.'), 'Java 21 runtime missing')
require(client.get('expectedScreenshots') == client.get('capturedScreenshots') == len(client.get('captures', [])) == 8, 'Expected eight new original compact frames')
require('visibilityScale2' not in client.get('results', {}), 'Passing normal-scale runtime was repeated')
retained_captures = {c['file']: c for c in first_client.get('captures', []) if c.get('file', '').startswith('screenshots/scale2-')}
captures = {**retained_captures, **{c['file']: c for c in client.get('captures', [])}}
require(len(retained_captures) == 7 and len(captures) == 15, 'Expected seven retained and eight new original frames')
capture_roots = {name: first_root / 'editor/client' if name in retained_captures else root / 'editor/client' for name in captures}
for name, capture in captures.items():
    try:
        path = capture_roots[name] / name
        assert name.startswith('screenshots/') and '..' not in Path(name).parts
        data = path.read_bytes()
        require(hashlib.sha256(data).hexdigest() == capture.get('sha256'), f'{name}: original hash differs')
        require(data[:8] == b'\x89PNG\r\n\x1a\n' and struct.unpack('>II', data[16:24]) == (1280, 960), f'{name}: wrong original resolution')
        require(capture.get('originalFramebuffer') is True and capture.get('guiScaleActual') in (2, 4), f'{name}: original scale metadata missing')
        if capture.get('screen') != 'in-game':
            layout = capture.get('layout', {})
            require(layout.get('controlsWithinPanel') is True and layout.get('controlsDoNotOverlap') is True
                    and layout.get('coveredFraction', 1) <= .75, f'{name}: panel/control geometry failed')
    except (OSError, ValueError, AssertionError) as exc:
        failures.append(f'{name}: {exc}')

for scale in (2, 4):
    scale_client = first_client if scale == 2 else client
    observations = scale_client.get('observations', {})
    result = scale_client.get('results', {}).get(f'visibilityScale{scale}', {})
    require(result.get('status') == 'passed' and result.get('nativeTabsSearchPagingAndWheel') is True, f'Scale {scale}: native navigation/save incomplete')
    require(result.get('savedRevision') == result.get('reloadedRevision') and result.get('reloadReplySerial', 0) > result.get('savedReplySerial', 0)
            and result.get('savedDiskSha256') == result.get('reloadedDiskSha256') and 0 <= result.get('observedServerTickGap', 99) < 5,
            f'Scale {scale}: immediate Reload did not retain a distinct Saved acknowledgment')
    saved = observations.get(f'snapshot:visibility_saved_{scale}', {})
    reloaded = observations.get(f'snapshot:visibility_reloaded_{scale}', {})
    require(saved.get('permissionLevel') == 2 and saved.get('active', {}).get('enabled') is True and saved.get('active', {}).get('spawnChance') == 1,
            f'Scale {scale}: op2 On / 1.0 edit not observed')
    require(saved.get('active') is not None and saved.get('active') == reloaded.get('active') == saved.get('disk', {}).get('config') == reloaded.get('disk', {}).get('config'),
            f'Scale {scale}: accepted rules/disk/Reload mismatch')
    try:
        reference_name = f'screenshots/scale{scale}-00-world.png'
        assert captures[reference_name]['screen'] == 'in-game'
        width, height, channels, reference = png(capture_roots[reference_name] / reference_name)
        seen_tabs = set()
        for suffix in ('01-world-editor', '02-mobs', '03-traits', '04-potions', '05-visuals', '06-reloaded'):
            name = f'screenshots/scale{scale}-{suffix}.png'
            capture = captures[name]
            assert capture['guiScaleActual'] == scale
            layout = capture['layout']; seen_tabs.add(layout['tab'])
            w, h, count, current = png(capture_roots[name] / name)
            assert (w, h, count) == (width, height, channels)
            left, right = round(layout['x'] * scale), round((layout['x'] + layout['width']) * scale)
            # Both exposed side strips contain only the rendered scene, away
            # from the crosshair, held hand, hotbar, chat and cursor. No pixels
            # are edited; the exact rectangles/metrics are retained below.
            regions = [(8, int(height * .27), left - 8, int(height * .52)),
                       (right + 8, int(height * .27), width - 8, int(height * .52))]
            errors, close, total, colors = 0, 0, 0, set()
            for x0, y0, x1, y1 in regions:
                assert x1 > x0 and y1 > y0
                for y in range(y0, y1):
                    for x in range(x0, x1):
                        index = x * channels
                        original = reference[y][index:index + 3]; observed = current[y][index:index + 3]
                        deltas = [abs(a - b) for a, b in zip(original, observed)]
                        errors += sum(deltas); close += max(deltas) <= 4; total += 1; colors.add(bytes(original))
            record = {'frame': name, 'reference': reference_name, 'scale': scale,
                      'run': scale_client.get('githubRunId'), 'fixtureCommit': scale_client.get('fixtureCommit'),
                      'retained': scale == 2, 'rectangles': regions, 'pixels': total,
                      'distinctReferenceColors': len(colors), 'fractionWithin4Rgb': close / total, 'meanAbsoluteRgbError': errors / (total * 3)}
            record['passed'] = total >= 1000 and len(colors) >= 12 and close / total >= .95 and errors / (total * 3) <= 2
            pixels.append(record)
            require(record['passed'], f'{name}: exposed world differs from the original scene; see pixel comparison')
        require(seen_tabs == {'WORLD', 'MOBS', 'TRAITS', 'POTIONS', 'VISUALS'}, f'Scale {scale}: a tab lacks original evidence')
    except (OSError, ValueError, KeyError, AssertionError, zlib.error) as exc:
        failures.append(f'Scale {scale}: pixel evidence incomplete: {exc}')

for observation in first_server.get('snapshots', []) + server.get('snapshots', []):
    require(observation.get('activeMatchesDisk') is True and observation.get('validation') == [] and observation.get('safeguardsUnchanged') is True
            and observation.get('unexpectedChangedFields') == [] and observation.get('safeguards', {}).get('blockWhenLegacyInstalled') is True,
            'An observed preset/legacy safeguard changed unexpectedly')
    require(observation.get('existingControl', {}).get('unchanged') is True, 'Existing mob control changed')
observations = client.get('observations', {})
before = observations.get('snapshot:nonop_before', {})
for name in ('snapshot:compact_nonop_after', 'finish'):
    after = observations.get(name, {})
    require(after.get('permissionLevel') == 0 and after.get('active') == before.get('active') and after.get('disk', {}).get('sha256') == before.get('disk', {}).get('sha256'),
            f'{name}: non-op request changed active or saved rules')
require(client.get('results', {}).get('permissionChecks') == 'passed', 'Permission negative control missing')
record = {'outcome': 'EDITOR_WORLD_VISIBILITY_PASSED' if not failures else 'INCOMPLETE',
          'run': os.getenv('GITHUB_RUN_ID'), 'attempt': os.getenv('GITHUB_RUN_ATTEMPT'), 'commit': os.getenv('GITHUB_SHA'),
          'candidateSourceCommit': build.get('commit'), 'candidateBuildRun': build.get('run'),
          'build': build, 'inputs': inputs, 'client': client, 'server': server,
          'retainedNormalScale': {'run': '46939003395', 'workflowConclusion': 'failure',
                                  'scope': 'Completed scale-two evidence only; compact failure and diagnostic are retained without claiming a pass.',
                                  'clientReport': 'retained/first/editor/client/manifest.json', 'serverReport': 'retained/first/editor/server/server.json',
                                  'result': first_client.get('results', {}).get('visibilityScale2'), 'originalFrames': len(retained_captures)},
          'originalFrames': len(captures), 'newOriginalFrames': len(client.get('captures', [])), 'pixelComparisons': pixels, 'validationFailures': failures,
          'coverage': {'actualRenderedClient': True, 'nativeTabsSearchPagingWheelApplyReload': True, 'guiScales': [2, 4],
                       'syntheticWorldAndOpAccount': True, 'separateHeadlessGameTests': False, 'serverRestartRerun': False,
                       'storeItOrGameplayRerun': False, 'opacProfileRerun': False, 'fullPack': False}}
(root / 'editor-visibility-manifest.json').write_text(json.dumps(record, indent=2) + '\n')
print(json.dumps({'outcome': record['outcome'], 'originalFrames': len(captures), 'pixelComparisons': len(pixels), 'failures': failures}, indent=2))
raise SystemExit(bool(failures))
