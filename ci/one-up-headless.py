"""Fail immediately if Gradle exits zero without actual focused GameTest execution."""
import hashlib
import json
import os
import re
from pathlib import Path

root = Path('evidence-output')
text = (root / 'one-up-gametest.log').read_text(errors='replace')
expected = {'opt_in_and_denials', 'quarter_boundary_single_use_reentry', 'chance_cooldown_disable',
            'effect_budget_and_health_cap', 'healing_cancel_dead_removed', 'persistence_and_reassignment_latch',
            'accepted_damage_fade_disables_one_up', 'explicit_pool_opt_in'}
checks = re.findall(r'STELLAR_ONE_UP_HEADLESS_PASS name=(\w+) assertions=(\d+)', text)
discovered = re.findall(r'\b(\d+) tests are now running\b', text)
completed = re.findall(r'\b(\d+) GAME TESTS COMPLETE IN\b', text)
failures = []
if len(checks) != 8 or {n for n, c in checks} != expected or not all(int(c) > 0 for n, c in checks):
    failures.append('Not all eight focused checks actually executed and passed')
if not discovered or not completed or any(int(n) != 8 for n in discovered + completed):
    failures.append('Actual GameTest discovery/completion counts differ')
if any(int(n) for n in re.findall(r'\b(\d+) (?:required|optional) tests? failed\b', text)):
    failures.append('GameTest reported a failure')
subject = os.environ.get('STELLAR_TEST_JAR_SHA256', '')
if not subject or not re.search(r'STELLAR_GAMETEST_PRODUCTION_JAR: VERIFIED file=\S+ sha256=' + subject + r' workflowHashMatched=true\b', text):
    failures.append('Actual runtime did not verify the packaged candidate')
result = {'status': 'failed' if failures else 'passed', 'checks': [{'name': n, 'assertions': int(c)} for n, c in checks],
          'failures': failures, 'candidateSha256': subject,
          'logSha256': hashlib.sha256((root / 'one-up-gametest.log').read_bytes()).hexdigest(),
          'run': os.environ['GITHUB_RUN_ID'], 'commit': os.environ['GITHUB_SHA'], 'attempt': os.environ['GITHUB_RUN_ATTEMPT'],
          'headless': True, 'screenshots': False, 'directAdapterInputs': True}
(root / 'one-up-headless.json').write_text(json.dumps(result, indent=2) + '\n')
print(json.dumps(result, indent=2))
if failures:
    raise SystemExit(1)
