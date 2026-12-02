"""Keep headless checks, controlled server behavior and original frames distinct."""
import hashlib
import json
import os
import re
import struct
from pathlib import Path

ROOT = Path('evidence-output')
failures = []


def require(value, message):
    if not value:
        failures.append(message)


def read(path):
    try:
        return json.loads(path.read_text())
    except (OSError, ValueError) as exc:
        return {'coverage': 'MISSING_OR_INCOMPLETE', 'reason': str(exc)}


def digest(data):
    return hashlib.sha256(data).hexdigest()


ROOT.mkdir(exist_ok=True)
build = read(ROOT / 'one-up-build.json')
jar = Path('build/libs/stellar-mobs-0.1.0-test.3.jar')
data = jar.read_bytes() if jar.exists() else b''
subject = digest(data)
require(bool(data) and build.get('sha256') == subject == os.environ.get('STELLAR_TEST_JAR_SHA256'), 'Candidate build and exact JAR hash missing or different')
require(build.get('productionOnly') is True and build.get('allOtherEntriesByteIdentical') is True, 'Production scope/baseline comparison is incomplete')
outcomes = {k: os.environ.get('STELLAR_OUTCOME_' + k.upper()) for k in ('build', 'headless', 'client')}
require(all(v == 'success' for v in outcomes.values()), 'One or more required focused steps did not pass')
log = ROOT / 'one-up-gametest.log'
headless = log.read_text(errors='replace') if log.exists() else ''
expected = {'opt_in_and_denials', 'quarter_boundary_single_use_reentry', 'chance_cooldown_disable',
            'effect_budget_and_health_cap', 'healing_cancel_dead_removed', 'persistence_and_reassignment_latch',
            'accepted_damage_fade_disables_one_up', 'explicit_pool_opt_in'}
observed = re.findall(r'STELLAR_ONE_UP_HEADLESS_PASS name=(\w+) assertions=(\d+)', headless)
require(len(observed) == 8 and {name for name, count in observed} == expected and all(int(count) > 0 for name, count in observed), 'Eight focused headless adapter checks are not all observed')
discovered = re.findall(r'\b(\d+) tests are now running\b', headless)
completed = re.findall(r'\b(\d+) GAME TESTS COMPLETE IN\b', headless)
require(bool(discovered) and bool(completed) and all(int(n) == 8 for n in discovered + completed), 'Focused GameTest discovery/completion count differs')
require(not any(int(n) for n in re.findall(r'\b(\d+) (?:required|optional) tests? failed\b', headless)), 'GameTest reports a failure')
require(bool(re.search(r'STELLAR_GAMETEST_PRODUCTION_JAR: VERIFIED file=\S+ sha256=' + subject + r' workflowHashMatched=true\b', headless)), 'Headless checks did not verify the packaged candidate')
reports = {}
all_captures = []
for boot in (1, 2):
    folder = ROOT / f'one-up/boot-{boot}'
    client = read(folder / f'client/client-{boot}-complete.json')
    server = read(folder / f'server/server-{boot}.json')
    saved = read(folder / 'normal-save.json')
    reports[str(boot)] = {'client': client, 'server': server, 'normalSave': saved}
    require(client.get('status') == server.get('status') == 'passed' and server.get('errors') == [], f'Boot {boot} is incomplete or failed')
    require(client.get('boot') == server.get('boot') == boot, f'Boot {boot} identity differs')
    meta = server.get('metadata', {})
    for identity in (client, meta):
        require(identity.get('commit') == os.environ.get('GITHUB_SHA') and identity.get('run') == os.environ.get('GITHUB_RUN_ID')
                and identity.get('attempt') == os.environ.get('GITHUB_RUN_ATTEMPT'), f'Boot {boot} run/commit/attempt differs')
        require(identity.get('loadedProductionArtifact', {}).get('loadedJarSha256') == subject
                and identity.get('loadedProductionArtifact', {}).get('matchedWorkflowJar') is True,
                f'Boot {boot} did not verify the exact packaged candidate')
        require(identity.get('javaRuntime', '').startswith('21'), f'Boot {boot} Java runtime differs')
    for mod, version in [('minecraft', '1.21.1'), ('neoforge', '21.1.249'), ('stellarmobs', '0.1.0-test.3')]:
        require(meta.get('versions', {}).get(mod) == version, f'Boot {boot} wrong {mod} version')
    state = server.get('lastState', {})
    require(state.get('stage') == 'complete' and state.get('config', {}).get('blockWhenLegacyInstalled') is True,
            f'Boot {boot} incomplete or missing legacy guard')
    require(state.get('config', {}).get('enabled') is False and state.get('config', {}).get('traits', {}).get('one_up', {}).get('enabled') is True,
            f'Boot {boot} explicit fixture opt-in/global defaults differ')
    count = 11 if boot == 1 else 2
    require(client.get('expectedScreenshots') == count and len(client.get('captures', [])) == count,
            f'Boot {boot} original capture sequence is incomplete')
    names = set()
    for capture in client.get('captures', []):
        relative = Path(capture.get('file', ''))
        require(relative.parts and relative.parts[0] == 'screenshots' and '..' not in relative.parts and not relative.is_absolute(), f'Boot {boot} unsafe capture path')
        if not relative.parts or relative.parts[0] != 'screenshots' or '..' in relative.parts or relative.is_absolute():
            continue
        require(str(relative) not in names, f'Boot {boot} duplicate original frame'); names.add(str(relative))
        try:
            frame = (folder / 'client' / relative).read_bytes()
            require(frame[:8] == b'\x89PNG\r\n\x1a\n' and struct.unpack('>II', frame[16:24]) == (1280, 960), f'Boot {boot} {relative} is not the original framebuffer size')
            require(digest(frame) == capture.get('sha256') and capture.get('originalFramebuffer') is True
                    and capture.get('diagnosticOnly') is False, f'Boot {boot} {relative} has missing/different original-frame proof')
        except (OSError, struct.error) as exc:
            failures.append(f'Boot {boot} {relative}: {exc}')
        require(capture.get('guiScaleActual') in (2, 3, 4), f'Boot {boot} unexpected GUI scale')
        observation = capture.get('latestServerObservation', {})
        require(observation.get('nonce') == meta.get('nonce'), f'Boot {boot} frame refers to another process')
        if capture.get('screen') == 'in-game':
            hud = capture.get('latestProductionHud', {})
            target = observation.get('selected', {})
            require(all(hud.get(k) == target.get(k) for k in ('entityId', 'traits', 'disabled', 'health', 'maxHealth')),
                    f'Boot {boot} production HUD does not match observed server subject')
        else:
            require(capture.get('screen') == 'dev.anya.stellarmobs.client.StellarAdminScreen'
                    and capture.get('mouseAtCapture', {}).get('parkedInMargin') is True, 'Editor controls are obscured or screen is not production')
            require(capture.get('latestProductionEditorReply', {}).get('config') == observation.get('config') == observation.get('disk', {}).get('config'), 'Editor read-only reply differs from server/disk')
            widgets = [w for w in capture.get('visibleWidgets', []) if w.get('visible')]
            require({'Apply', 'Close'} <= {w.get('text') for w in widgets}, 'Fixed editor controls missing')
            require(any(w.get('text') == 'Search Traits' and w.get('value') == '1UP' for w in widgets), 'Normal trait-search input was not retained')
            width, height = 1280 / capture['guiScaleActual'], 960 / capture['guiScaleActual']
            require(all(0 <= w['x'] and 0 <= w['y'] and w['x'] + w['width'] <= width and w['y'] + w['height'] <= height for w in widgets), 'Editor widget leaves GUI bounds')
            for i, left in enumerate(widgets):
                for right in widgets[i + 1:]:
                    overlap = (left['x'] < right['x'] + right['width'] and left['x'] + left['width'] > right['x']
                               and left['y'] < right['y'] + right['height'] and left['y'] + left['height'] > right['y'])
                    require(not overlap, 'Editor browser/control hit boxes overlap')
        all_captures.append({'boot': boot, **capture})
    require(saved.get('normalServerProcessExit') is True and saved.get('forcedKillUsedForRestart') is False, f'Boot {boot} did not exit/save normally')
    files = {f.get('file'): f for f in saved.get('files', [])}
    require(all(files.get(n, {}).get('bytes', 0) > 0 for n in ['level.dat', 'serverconfig/stellarmobs.json'])
            and any(f.get('file', '').startswith('entities/') and f.get('bytes', 0) >= 8192 for f in files.values()),
            f'Boot {boot} actual world/config/entity save is missing')

first, second = reports['1']['server'], reports['2']['server']
require(first.get('metadata', {}).get('pid') is not None and first.get('metadata', {}).get('pid') != second.get('metadata', {}).get('pid')
        and first.get('metadata', {}).get('nonce') != second.get('metadata', {}).get('nonce'), 'No separate server process observed')
require(second.get('restartComparison', {}).get('passed') is True, 'Exact persisted state comparison missing')
checkpoint = first.get('checkpoint', {})
require(checkpoint.get('config') == second.get('initialConfig') and checkpoint.get('disk', {}).get('sha256') == second.get('lastState', {}).get('disk', {}).get('sha256'), 'Persisted configuration changed')
expected_checks = {'packaged_default_does_not_enable_new_trait', 'omitted_rule_cannot_implicitly_assign',
                   'real_editor_opt_in_only_changes_new_trait_and_revision', 'normal_ticks_hold_exact_quarter_boundary',
                   'normal_entity_ticks_consume_one_charge', 'actual_accepted_hit_fades_unused_trait',
                   'normal_ticks_keep_faded_unused_charge_inactive', 'normal_ticks_do_not_recover_spent_subject_again',
                   'ordinary_control_not_assigned', 'restart_exact_used', 'restart_exact_faded', 'restart_exact_armed',
                   'restart_exact_old', 'restart_spent_faded_and_unused_states',
                   'spent_and_faded_charges_do_not_reset_on_process_restart', 'unused_saved_charge_activates_once_after_restart'}
found_checks = [c for server in (first, second) for c in server.get('checks', [])]
require(expected_checks <= {c.get('check') for c in found_checks} and all(c.get('passed') is True for c in found_checks), 'Normal server-tick/restart checks are missing or failed')
active = [c for c in all_captures if '-active-frame-' in c.get('file', '')]
require([c.get('frame') for c in active] == [0, 1, 2, 3] and all(c.get('animationMode') == 2 and c.get('latestProductionHud', {}).get('disabled') == [] for c in active), 'All four active original animation frames are not proven')
require(any(c.get('animationMode') == 0 and c.get('frame') == 0 for c in all_captures)
        and any(c.get('animationMode') == 1 and c.get('frame') == 1 for c in all_captures), 'Off/Reduced animation observations missing')
require({c.get('guiScaleActual') for c in all_captures} >= {2, 3, 4}, 'New-icon GUI scale coverage missing')
inventory = []
for path in sorted(ROOT.rglob('*')):
    if path.is_file() and path.name != 'one-up-manifest.json':
        require(path.suffix not in ('.jar', '.mca', '.dat'), 'World/player/dependency binary entered evidence output')
        inventory.append({'file': str(path.relative_to(ROOT)), 'bytes': path.stat().st_size, 'sha256': digest(path.read_bytes())})
record = {'coverageOutcome': 'MISSING_OR_INCOMPLETE' if failures else 'FOCUSED_ONE_UP_CHECKS_PASSED',
          'run': os.environ.get('GITHUB_RUN_ID'), 'attempt': os.environ.get('GITHUB_RUN_ATTEMPT'), 'commit': os.environ.get('GITHUB_SHA'),
          'build': build, 'stepOutcomes': outcomes, 'validationFailures': failures,
          'headless': {'checks': [{'name': n, 'assertions': int(c)} for n, c in observed], 'directAdapterInputs': True, 'screenshots': False},
          'realServer': {'normalEntityTicks': True, 'controlledHealthAndSeedAndAssignment': True, 'naturalSpawnsClaimed': False,
                         'humanCombatClaimed': False, 'observedChecks': found_checks, 'separateProcessRestart': second.get('restartComparison', {})},
          'originalClientFrames': len(all_captures), 'reports': reports, 'files': inventory,
          'notCovered': ['Remaining Choke/Ender/Ghastly/Ninja/Rust mechanics', 'actual Store It contents/conservation',
                         'verified worn-backpack insert', 'durable protected-drop recovery', 'exact approved Better Combat hand integration',
                         'actual installed legacy binary/private golem behavior', 'copied Unyielding saves or cutover'],
          'reusedEvidence': ['46811157201: test.2 editor/permissions', '46838536818: test.2 natural rules/restart',
                             '46836040555 job 143304612756: retained published legacy coexistence', '46576709888: historical broad test.1 coverage']}
(ROOT / 'one-up-manifest.json').write_text(json.dumps(record, indent=2) + '\n')
print(json.dumps({'outcome': record['coverageOutcome'], 'headlessChecks': len(observed),
                  'serverChecks': len(found_checks), 'originalFrames': len(all_captures), 'failures': failures}, indent=2))
if failures:
    raise SystemExit(1)
