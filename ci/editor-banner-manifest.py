"""One compact banner session; reuse the passed test.6 matrix without rerunning it."""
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


assert os.environ.get('GITHUB_ACTIONS') == 'true'
assert os.environ.get('RUNNER_ENVIRONMENT') == 'github-hosted'
assert os.environ.get('GITHUB_REPOSITORY') == 'WeepingAngeIs/zSteller-mobs-'
assert os.environ.get('GITHUB_REF') == 'refs/heads/codex/stellar-mobs-20261130'
build = read(root / 'editor-banner-build.json')
client = read(root / 'editor/client/editor-complete.json')
server = read(root / 'editor/server/server.json')
for step in ('BUILD', 'CLIENT'):
    require(os.getenv('STELLAR_OUTCOME_' + step) == 'success', f'{step} did not complete successfully')
require(build.get('candidate') == 'stellar-mobs-0.1.0-test.7.jar'
        and build.get('baselineSha256') == 'bf400b09b5dd3df602b4a335daa78adbc88dc5fddf6acb5275b1ff9e8e27d35c'
        and build.get('baselineRun') == '46947059970'
        and build.get('gameplayNetworkConfigDisarmAndPresetsByteIdentical') is True
        and build.get('allOtherEntriesByteIdentical') is True, 'Exact test.6 scope gate missing')
require(build.get('commit') == os.getenv('GITHUB_SHA') and build.get('run') == os.getenv('GITHUB_RUN_ID')
        and build.get('attempt') == os.getenv('GITHUB_RUN_ATTEMPT'), 'Build provenance differs')
require(client.get('status') == 'complete' and client.get('bannerOnly') is True and client.get('compactOnly') is True,
        'Focused compact banner client incomplete')
require(server.get('status') == 'observed' and server.get('observationsOnly') is True and server.get('errors') == [],
        'Dedicated server observation incomplete')
metadata = server.get('metadata', {})
for report, commit_key in ((client, 'fixtureCommit'), (metadata, 'commit')):
    require(report.get('githubRunId') == os.getenv('GITHUB_RUN_ID') and report.get(commit_key) == os.getenv('GITHUB_SHA')
            and report.get('githubRunAttempt') == os.getenv('GITHUB_RUN_ATTEMPT'), 'Runtime provenance differs')
    identity = report.get('loadedProductionArtifact', {})
    require(identity.get('matchedWorkflowJar') is True and identity.get('loadedJarSha256') == build.get('sha256'),
            'Runtime did not load the packaged candidate')
    require(report.get('profile') == 'standalone', 'Unexpected fixture dependency profile')
require(metadata.get('versions') == {'minecraft': '1.21.1', 'neoforge': '21.1.249',
        'stellarmobs': '0.1.0-test.7', 'stellarmobsevidence': '0.1.0-test.7'}, 'Runtime version substitution')
require(str(metadata.get('javaRuntime', '')).startswith('21.'), 'Java 21 required')
require(metadata.get('dedicatedServer') is True and metadata.get('serverIp') == '127.0.0.1', 'Disposable dedicated fixture missing')
expected = {
    'screenshots/banner-00-world.png': None,
    'screenshots/banner-01-world-warning.png': ('WORLD', 'New spawns paused · review preset before enabling'),
    'screenshots/banner-02-visuals-info.png': ('VISUALS', 'Your display · saved independently of server rules'),
    'screenshots/banner-03-native-reloaded.png': ('WORLD', 'New spawns paused · review preset before enabling'),
}
captures = {c['file']: c for c in client.get('captures', [])}
require(client.get('expectedScreenshots') == client.get('capturedScreenshots') == len(captures) == 4
        and captures.keys() == expected.keys(), 'Expected exactly four original focused frames')
for name, capture in captures.items():
    try:
        assert name in expected
        path = root / 'editor/client' / name
        data = path.read_bytes()
        require(hashlib.sha256(data).hexdigest() == capture.get('sha256'), f'{name}: original hash mismatch')
        require(data[:8] == b'\x89PNG\r\n\x1a\n' and struct.unpack('>II', data[16:24]) == (1280, 960), f'{name}: wrong resolution')
        require(capture.get('originalFramebuffer') is True and capture.get('guiScaleActual') == 4
                and capture.get('guiWidth') == 320 and capture.get('guiHeight') == 240, f'{name}: original compact metadata missing')
        if expected[name] is None:
            require(capture.get('screen') == 'in-game', 'Reference includes a menu')
            continue
        require(capture.get('mouseAtCapture', {}).get('parkedInMargin') is True
                and capture.get('intentionalHelpHover') is False, f'{name}: unintended help hover')
        layout, banner = capture.get('layout', {}), capture.get('banner', {})
        require([layout.get(k) for k in ('x', 'y', 'width', 'height')] == [20, 24, 280, 192]
                and layout.get('coveredFraction') == .7 and layout.get('controlsWithinPanel') is True
                and layout.get('controlsDoNotOverlap') is True, f'{name}: panel/control clearance changed')
        tab, text = expected[name]
        require(layout.get('tab') == tab and banner.get('text') == text
                and ' '.join(banner.get('wrappedLines', [])) == text and len(banner.get('wrappedLines', [])) == 2
                and banner.get('completeText') is True and banner.get('fieldLabelsClear') is True
                and banner.get('firstSettingLabelY', 0) >= banner.get('bottom', 999) + 3,
                f'{name}: complete two-line caption or field clearance missing')
    except (OSError, ValueError, KeyError, AssertionError) as exc:
        failures.append(f'{name}: {exc}')

# Same unmodified RGB gates as the retained visibility check, on this single compact session.
try:
    reference_name = 'screenshots/banner-00-world.png'
    width, height, channels, reference = png(root / 'editor/client' / reference_name)
    for name, kind in expected.items():
        if kind is None:
            continue
        w, h, count, current = png(root / 'editor/client' / name)
        assert (w, h, count) == (width, height, channels)
        layout = captures[name]['layout']
        left, right = round(layout['x'] * 4), round((layout['x'] + layout['width']) * 4)
        regions = [(8, int(height * .27), left - 8, int(height * .52)),
                   (right + 8, int(height * .27), width - 8, int(height * .52))]
        errors, close, total, colors = 0, 0, 0, set()
        for x0, y0, x1, y1 in regions:
            assert x1 > x0 and y1 > y0
            for y in range(y0, y1):
                for x in range(x0, x1):
                    index = x * channels
                    original, observed = reference[y][index:index + 3], current[y][index:index + 3]
                    deltas = [abs(a - b) for a, b in zip(original, observed)]
                    errors += sum(deltas); close += max(deltas) <= 4; total += 1; colors.add(bytes(original))
        record = {'frame': name, 'reference': reference_name, 'scale': 4, 'rectangles': regions, 'pixels': total,
                  'distinctReferenceColors': len(colors), 'fractionWithin4Rgb': close / total,
                  'meanAbsoluteRgbError': errors / (total * 3)}
        record['passed'] = total >= 1000 and len(colors) >= 12 and close / total >= .95 and errors / (total * 3) <= 2
        pixels.append(record)
        require(record['passed'], f'{name}: exposed world obscured')
except (OSError, ValueError, KeyError, AssertionError, zlib.error) as exc:
    failures.append(f'Original pixel evidence incomplete: {exc}')

observations = client.get('observations', {})
initial = observations.get('snapshot:initial', {})
require(initial.get('permissionLevel') == 2 and initial.get('active', {}).get('enabled') is False, 'Exact op2 baseline absent')
for observation in server.get('snapshots', []):
    require(observation.get('active') == initial.get('active') == observation.get('disk', {}).get('config')
            and observation.get('disk', {}).get('sha256') == initial.get('disk', {}).get('sha256'), 'Server rules or saved preset changed')
    require(observation.get('activeMatchesDisk') is True and observation.get('validation') == []
            and observation.get('safeguardsUnchanged') is True and observation.get('unexpectedChangedFields') == []
            and observation.get('safeguards', {}).get('blockWhenLegacyInstalled') is True
            and observation.get('existingControl', {}).get('unchanged') is True, 'Legacy safeguard or existing mob changed')
require(all(name in observations for name in ('snapshot:banner_unsaved_draft', 'snapshot:banner_after_reload', 'finish')),
        'Missing native draft/reload/final server observations')
result = client.get('results', {}).get('compactBanner', {})
require(result.get('status') == 'passed' and result.get('nativeTabsPageWheelTextReloadClose') is True
        and result.get('serverConfigAndDiskUnchanged') is True and result.get('noApplyOrGameplayRerun') is True
        and result.get('retainedMatrixRun') == '46947059970', 'Focused native compact input incomplete')
try:
    events = [json.loads(line) for line in (root / 'editor/client/events.jsonl').read_text().splitlines() if line]
    completed = {event.get('data', {}).get('name') for event in events if event.get('kind') == 'step_completed'}
    required = {'banner_open_k', 'banner_visuals_native_tab', 'banner_world_native_tab', 'banner_next_page',
                'banner_wheel_back', 'banner_native_draft_input', 'banner_native_reload_discards_draft', 'banner_native_close'}
    require(required <= completed, 'Native action completion record missing')
    require(not any(event.get('kind') == 'mouse_input' and event.get('data', {}).get('text') == 'Apply' for event in events),
            'Previously passed Apply matrix was unexpectedly repeated')
    require(not any(event.get('kind') == 'client_command' for event in events), 'Unexpected gameplay command')
except (OSError, ValueError) as exc:
    failures.append(f'Native event log unavailable: {exc}')
record = {'outcome': 'EDITOR_COMPACT_BANNER_PASSED' if not failures else 'INCOMPLETE',
          'run': os.getenv('GITHUB_RUN_ID'), 'attempt': os.getenv('GITHUB_RUN_ATTEMPT'), 'commit': os.getenv('GITHUB_SHA'),
          'build': build, 'client': client, 'server': server, 'originalFrames': len(captures),
          'pixelComparisons': pixels, 'validationFailures': failures,
          'coverage': {'actualRenderedClient': True, 'syntheticWorldAccountAndInput': True, 'guiScales': [4],
                       'nativeTabsPageWheelTextReloadClose': True, 'applyMatrixRerun': False, 'normalScaleRerun': False,
                       'nonopMatrixRerun': False, 'gameplayOrStoreItRerun': False, 'headlessGameTests': False,
                       'fullPack': False, 'retainedMatrixRun': '46947059970',
                       'textEvidence': 'Read-only font/field bounds plus unedited framebuffer captures for visual review'}}
(root / 'editor-banner-manifest.json').write_text(json.dumps(record, indent=2) + '\n')
print(json.dumps({'outcome': record['outcome'], 'originalFrames': len(captures), 'pixelComparisons': len(pixels), 'failures': failures}, indent=2))
raise SystemExit(bool(failures))
