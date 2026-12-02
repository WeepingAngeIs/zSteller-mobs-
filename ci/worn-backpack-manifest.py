"""Accept only observed exact-byte runtime, actual attacks and a normal new JVM."""
import hashlib
import json
import os
import struct
from pathlib import Path

out = Path('evidence-output'); out.mkdir(exist_ok=True)
failures, checks, frames, reports = [], [], [], {}
def require(value, message):
    if not value: failures.append(message)
def read(path):
    try: return json.loads(path.read_text())
    except Exception as exc:
        failures.append(f'{path}: {exc}'); return {}
inputs = read(out/'worn-backpack-inputs.json')
build = read(out/'worn-backpack-build.json')
for step in ('INPUTS','BUILD','CLIENT'):
    require(os.getenv('STELLAR_OUTCOME_'+step) == 'success', f'{step} step did not pass')
sha = build.get('sha256')
required_pins = {p['modId']:p['sha256'] for p in inputs.get('inputs',[]) if p['modId'] != 'stellarmobs'}
require(set(required_pins) == {'anyastorage','accessories','owo'}, 'Exact native dependency pins absent')
for boot, expected_frames in ((1,3),(2,2)):
    root = out/f'worn-backpack/boot-{boot}'
    server = read(root/f'server/server-{boot}.json'); client = read(root/f'client/client-{boot}-complete.json'); saved = read(root/'normal-save.json')
    reports[str(boot)] = {'server':server,'client':client,'normalSave':saved}
    require(server.get('status') == 'passed' and not server.get('errors'), f'Server boot {boot} incomplete')
    require(client.get('status') == 'passed', f'Client boot {boot} incomplete')
    require(saved.get('normalServerProcessExit') and not saved.get('forcedKillUsedForRestart'), f'Boot {boot} did not stop/save normally')
    require(any(p.get('file','').startswith('playerdata/') and p.get('bytes',0)>0 for p in saved.get('files',[])), f'No saved player data hash for boot {boot}')
    for label, data in [('server',server.get('metadata',{})),('client',client)]:
        artifact = data.get('loadedProductionArtifact',{})
        require(sha and artifact.get('matchedWorkflowJar') and artifact.get('loadedJarSha256') == sha, f'{label} boot {boot} wrong production bytes')
        require(str(data.get('run')) == os.getenv('GITHUB_RUN_ID') and data.get('commit') == os.getenv('GITHUB_SHA'), f'{label} boot {boot} wrong provenance')
        for mod, digest in required_pins.items(): require(data.get('dependencies',{}).get(mod,{}).get('sha256') == digest, f'{label} boot {boot} wrong {mod} bytes')
    checks += server.get('checks',[])
    require(server.get('lastState',{}).get('attacks') == (3 if boot==1 else 0), f'Boot {boot} actual attack count wrong')
    require(server.get('lastState',{}).get('acceptedHits') == (3 if boot==1 else 0), f'Boot {boot} accepted hit count wrong')
    require(server.get('lastState',{}).get('logoutCount') == 1, f'Boot {boot} normal client logout not observed')
    captures = client.get('captures',[]); require(len(captures)==expected_frames, f'Boot {boot} screenshot count wrong')
    for capture in captures:
        path = root/'client'/capture['file']
        require(capture.get('originalFramebuffer') and not capture.get('diagnosticOnly'), f'Not an original passing frame: {path}')
        try:
            data=path.read_bytes()
            require(data[:8]==b'\x89PNG\r\n\x1a\n' and struct.unpack('>II',data[16:24])==(1280,960),f'Wrong framebuffer: {path}')
            require(hashlib.sha256(data).hexdigest()==capture.get('sha256'),f'Original screenshot hash mismatch: {path}')
        except Exception as exc: failures.append(str(exc))
        frames.append(str(path))
    require(len([e for e in client.get('events',[]) if e.get('kind')=='actual_mouse_attack_input'])==(3 if boot==1 else 0),f'Boot {boot} actual mouse input count wrong')
    if boot==2:
        restart=server.get('restartComparison',{})
        require(restart.get('inventoryAndComponentsEqual') and restart.get('beforePid')!=restart.get('afterPid') and restart.get('beforeNonce')!=restart.get('afterNonce'),'No verified new JVM worn-inventory comparison')
required = {'legacy_guard_and_global_spawn_defaults_preserved','native_worn_capacity_bounded','native_hotbar_protection_default_preserved',
            'real_native_bag_has_one_whole_stack_destination','protected_drop_stays_unavailable','actual_attack_await_protected',
            'native_protected_slot_refuses_without_mutation','capacity_control_full_native_bag_and_unprotected_source',
            'actual_attack_await_capacity','full_worn_bag_refuses_without_mutation','capacity_filler_retained_and_exact_destination_freed',
            'actual_attack_await_transfer','old_native_view_detects_external_commit','whole_stack_reaches_only_eligible_worn_slot',
            'all_other_player_slots_unchanged','all_other_bag_slots_and_outer_components_unchanged','fresh_native_handle_reads_seven_exact_components',
            'restart_exact_saved_player_inventory','restart_exact_stellar_config','restart_exact_worn_bag_identity_and_every_component',
            'restart_exact_transferred_stack','restart_native_slot_preference_persisted','restart_fixture_capacity_filler_preserved',
            'restart_one_stack_no_drop_no_duplicate','final_one_stack_all_components_offhand_and_no_drop','normal_client_logout_observed'}
observed = {c.get('check') for c in checks if c.get('passed')}; require(required<=observed,f'Missing controls: {sorted(required-observed)}')
manifest = {'outcome':'EXACT_NATIVE_WORN_TRANSFER_AND_RELOAD_PASSED' if not failures else 'INCOMPLETE_OR_FAILED',
            'run':os.getenv('GITHUB_RUN_ID'),'commit':os.getenv('GITHUB_SHA'),'attempt':os.getenv('GITHUB_RUN_ATTEMPT'),
            'build':build,'inputs':inputs,'checks':checks,'originalClientFrames':len(frames),'validationFailures':failures,'reports':reports,
            'coverage':{'actualVanillaClientAttacks':True,'nativeWornBag':True,'syntheticEquipmentAndPreferencesSetup':True,
            'nativePublicTransaction':True,'normalLogoutAndNewJvm':True,'nativeEquipOrHotkeyInput':False,
            'weaponsToolsModdedItems':False,'offhandFallback':False,'protectedDrops':False,'betterCombat':False,
            'fullPack':False,'crashInjectionOrFaultyRollback':False,'priorLoadedBagOrOneUpRepeated':False,'separateHeadlessGameTests':False}}
(out/'worn-backpack-manifest.json').write_text(json.dumps(manifest,indent=2)+'\n')
print(json.dumps({'outcome':manifest['outcome'],'checks':len(checks),'originalFrames':len(frames),'failures':failures},indent=2))
raise SystemExit(bool(failures))
