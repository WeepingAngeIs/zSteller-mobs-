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
client = read(root / 'editor/client/editor-complete.json')
server = read(root / 'editor/server/server.json')
for step in ('BUILD', 'CLIENT'):
    require(os.getenv('STELLAR_OUTCOME_' + step) == 'success', f'{step} did not complete successfully')
require(build.get('gameplayNetworkConfigDisarmAndPresetsByteIdentical') is True, 'Gameplay byte-identity gate missing')
require(client.get('status') == 'complete' and client.get('editorVisibilityScenario') is True, 'Rendered visibility client incomplete')
require(server.get('status') == 'observed' and server.get('observationsOnly') is True and server.get('errors') == [], 'Dedicated observer incomplete')
metadata = server.get('metadata', {})
for report, commit_key in ((client, 'fixtureCommit'), (metadata, 'commit')):
    require(report.get('githubRunId') == os.getenv('GITHUB_RUN_ID') and report.get(commit_key) == os.getenv('GITHUB_SHA')
            and report.get('githubRunAttempt') == os.getenv('GITHUB_RUN_ATTEMPT'), 'Runtime provenance differs')
    identity = report.get('loadedProductionArtifact', {})
    require(identity.get('matchedWorkflowJar') is True and identity.get('loadedJarSha256') == build.get('sha256'), 'Wrong runtime candidate bytes')
    require(report.get('profile') == 'standalone', 'Unexpected dependency profile')
versions = metadata.get('versions', {})
require(versions == {'minecraft': '1.21.1', 'neoforge': '21.1.249', 'stellarmobs': '0.1.0-test.6', 'stellarmobsevidence': '0.1.0-test.6'}, 'Unexpected versions or dependency substitution')
require(str(metadata.get('javaRuntime', '')).startswith('21.'), 'Java 21 runtime missing')
require(client.get('expectedScreenshots') == client.get('capturedScreenshots') == len(client.get('captures', [])) == 17, 'Expected seventeen original frames')
captures = {c['file']: c for c in client.get('captures', [])}
for name, capture in captures.items():
    try:
        path = root / 'editor/client' / name
        assert name.startswith('screenshots/') and '..' not in Path(name).parts
        data = path.read_bytes()
        require(hashlib.sha256(data).hexdigest() == capture.get('sha256'), f'{name}: original hash differs')
        require(data[:8] == b'\x89PNG\r\n\x1a\n' and struct.unpack('>II', data[16:24]) == (1280, 960), f'{name}: wrong original resolution')
        require(capture.get('originalFramebuffer') is True and capture.get('guiScaleActual') in (2, 4), f'{name}: original scale metadata missing')
        if capture.get('screen') != 'in-game':
            require(capture.get('intentionalHelpHover') is True or capture.get('mouseAtCapture', {}).get('parkedInMargin') is True,
                    f'{name}: unintended tooltip hover was not cleared through the input callback')
            layout = capture.get('layout', {})
            require(layout.get('controlsWithinPanel') is True and layout.get('controlsDoNotOverlap') is True
                    and layout.get('coveredFraction', 1) <= .75, f'{name}: panel/control geometry failed')
    except (OSError, ValueError, AssertionError) as exc:
        failures.append(f'{name}: {exc}')

observations = client.get('observations', {})
for scale in (2, 4):
    result = client.get('results', {}).get(f'visibilityScale{scale}', {})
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
        width, height, channels, reference = png(root / 'editor/client' / reference_name)
        seen_tabs = set()
        for suffix in ('01-world-editor', '02-mobs', '03-traits', '04-potions', '05-visuals', '06-reloaded'):
            name = f'screenshots/scale{scale}-{suffix}.png'
            capture = captures[name]
            assert capture['guiScaleActual'] == scale
            layout = capture['layout']; seen_tabs.add(layout['tab'])
            w, h, count, current = png(root / 'editor/client' / name)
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
            record = {'frame': name, 'reference': reference_name, 'scale': scale, 'rectangles': regions, 'pixels': total,
                      'distinctReferenceColors': len(colors), 'fractionWithin4Rgb': close / total, 'meanAbsoluteRgbError': errors / (total * 3)}
            record['passed'] = total >= 1000 and len(colors) >= 12 and close / total >= .95 and errors / (total * 3) <= 2
            pixels.append(record)
            require(record['passed'], f'{name}: exposed world differs from the original scene; see pixel comparison')
        require(seen_tabs == {'WORLD', 'MOBS', 'TRAITS', 'POTIONS', 'VISUALS'}, f'Scale {scale}: a tab lacks original evidence')
        help_name = f'screenshots/scale{scale}-07-wrapped-help.png'
        help_capture = captures[help_name]
        require(help_capture.get('intentionalHelpHover') is True and help_capture.get('layout', {}).get('tab') == 'POTIONS',
                f'Scale {scale}: deliberate wrapped-help evidence missing')
        # Keep the original side-strip gates above unchanged. This additional
        # intentional tooltip frame must leave the textured world above the
        # panel visible; its readable wrapped text is reviewed in the original.
        w, h, count, current = png(root / 'editor/client' / help_name)
        assert (w, h, count) == (width, height, channels)
        region = (8, 8, width - 8, round(help_capture['layout']['y'] * scale) - 8)
        errors, close, total, colors = 0, 0, 0, set()
        x0, y0, x1, y1 = region
        for y in range(y0, y1):
            for x in range(x0, x1):
                index = x * channels
                original = reference[y][index:index + 3]; observed = current[y][index:index + 3]
                deltas = [abs(a - b) for a, b in zip(original, observed)]
                errors += sum(deltas); close += max(deltas) <= 4; total += 1; colors.add(bytes(original))
        record = {'frame': help_name, 'reference': reference_name, 'scale': scale, 'intentionalHelpHover': True,
                  'rectangles': [region], 'pixels': total, 'distinctReferenceColors': len(colors),
                  'fractionWithin4Rgb': close / total, 'meanAbsoluteRgbError': errors / (total * 3)}
        record['passed'] = total >= 1000 and len(colors) >= 12 and close / total >= .95 and errors / (total * 3) <= 2
        pixels.append(record)
        require(record['passed'], f'{help_name}: world above the panel is obscured')
    except (OSError, ValueError, KeyError, AssertionError, zlib.error) as exc:
        failures.append(f'Scale {scale}: pixel evidence incomplete: {exc}')

for observation in server.get('snapshots', []):
    require(observation.get('activeMatchesDisk') is True and observation.get('validation') == [] and observation.get('safeguardsUnchanged') is True
            and observation.get('unexpectedChangedFields') == [] and observation.get('safeguards', {}).get('blockWhenLegacyInstalled') is True,
            'An observed preset/legacy safeguard changed unexpectedly')
    require(observation.get('existingControl', {}).get('unchanged') is True, 'Existing mob control changed')
before = observations.get('snapshot:nonop_before', {})
for name in ('snapshot:compact_nonop_after', 'finish'):
    after = observations.get(name, {})
    require(after.get('permissionLevel') == 0 and after.get('active') == before.get('active') and after.get('disk', {}).get('sha256') == before.get('disk', {}).get('sha256'),
            f'{name}: non-op request changed active or saved rules')
require(client.get('results', {}).get('permissionChecks') == 'passed', 'Permission negative control missing')
record = {'outcome': 'EDITOR_WORLD_VISIBILITY_PASSED' if not failures else 'INCOMPLETE',
          'run': os.getenv('GITHUB_RUN_ID'), 'attempt': os.getenv('GITHUB_RUN_ATTEMPT'), 'commit': os.getenv('GITHUB_SHA'),
          'build': build, 'client': client, 'server': server, 'originalFrames': len(captures), 'pixelComparisons': pixels, 'validationFailures': failures,
          'coverage': {'actualRenderedClient': True, 'nativeTabsSearchPagingWheelApplyReload': True, 'guiScales': [2, 4],
                       'syntheticWorldAndOpAccount': True, 'separateHeadlessGameTests': False, 'serverRestartRerun': False,
                       'storeItOrGameplayRerun': False, 'opacProfileRerun': False, 'fullPack': False}}
(root / 'editor-visibility-manifest.json').write_text(json.dumps(record, indent=2) + '\n')
print(json.dumps({'outcome': record['outcome'], 'originalFrames': len(captures), 'pixelComparisons': len(pixels), 'failures': failures}, indent=2))
raise SystemExit(bool(failures))
