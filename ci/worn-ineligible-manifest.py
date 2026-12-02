"""Verify exact test.4, actual user-entry packets, identity refusal and reload."""
import hashlib
import json
import os
import struct
from pathlib import Path

out=Path('evidence-output');out.mkdir(exist_ok=True)
failures,checks,frames,reports=[],[],[],{}
def require(value,message):
    if not value:failures.append(message)
def read(path):
    try:return json.loads(path.read_text())
    except Exception as exc:failures.append(f'{path}: {exc}');return {}
inputs=read(out/'worn-ineligible-inputs.json')
for step in ('INPUTS','CLIENT'):require(os.getenv('STELLAR_OUTCOME_'+step)=='success',f'{step} step did not pass')
sha='cedafcdc1168a58d2ed891586d7f94fb1ec407b8121c16bb1dc109479bf42e12'
source='d4d997b595397fa78e60774780c349df4d2c43cc'
required_pins={p['modId']:p['sha256'] for p in inputs.get('inputs',[]) if p['modId']!='stellarmobs'}
require(set(required_pins)=={'anyastorage','accessories','owo'},'Exact approved native inputs absent')
require(inputs.get('productionRebuilt') is False and inputs.get('previousFullWornBagAndTransferCasesRepeated') is False,'Unchanged candidate/reuse scope not recorded')
for boot in (1,2):
    root=out/f'worn-ineligible/boot-{boot}'
    server=read(root/f'server/server-{boot}.json');client=read(root/f'client/client-{boot}-complete.json');saved=read(root/'normal-save.json')
    reports[str(boot)]={'server':server,'client':client,'normalSave':saved}
    require(server.get('status')=='passed' and not server.get('errors'),f'Server boot {boot} incomplete')
    require(client.get('status')=='passed',f'Client boot {boot} incomplete')
    require(saved.get('normalServerProcessExit') and not saved.get('forcedKillUsedForRestart'),f'Boot {boot} lacked normal save/exit')
    require(any(p.get('file','').startswith('playerdata/') and p.get('bytes',0)>0 for p in saved.get('files',[])),f'No saved player-data hash for boot {boot}')
    for label,data in [('server',server.get('metadata',{})),('client',client)]:
        artifact=data.get('loadedProductionArtifact',{})
        require(artifact.get('matchedWorkflowJar') and artifact.get('loadedJarSha256')==sha,f'{label} boot {boot} wrong production bytes')
        require(str(data.get('run'))==os.getenv('GITHUB_RUN_ID') and data.get('commit')==os.getenv('GITHUB_SHA'),f'{label} boot {boot} wrong fixture provenance')
        for mod,digest in required_pins.items():require(data.get('dependencies',{}).get(mod,{}).get('sha256')==digest,f'{label} boot {boot} wrong {mod} bytes')
    require(server.get('metadata',{}).get('candidateSourceCommit')==source and server.get('metadata',{}).get('productionRebuilt') is False,f'Boot {boot} candidate source incorrect')
    checks+=server.get('checks',[])
    state=server.get('lastState',{});guard=state.get('observedGuard',{})
    require(state.get('attacks')==1 and state.get('acceptedHits')==1,f'Boot {boot} lacks one actual attack/hit')
    require(state.get('conserved') and state.get('unchanged'),f'Boot {boot} final state changed or counts differ')
    require(state.get('logoutCount')==1,f'Boot {boot} normal client logout missing')
    require(guard.get('nativeUnique') is False and guard.get('sameNativeBagId') is True and guard.get('equippedSources')==1,f'Boot {boot} wrong identity guard')
    require(guard.get('eligibleEmptyBagSlots',0)>0 and guard.get('sourceProtected') is False and guard.get('ordinaryInventoryFull') is True and guard.get('nativeBackpacksEnabled') is True,f'Boot {boot} has a confounding capacity/source guard')
    require('BackpackAccess.unique' in guard.get('productionGuard',''),f'Boot {boot} concrete guard not recorded')
    warning=client.get('actualNativeWarning','');require('Duplicate backpack identity detected.' in warning,f'Boot {boot} lacks actual native denial message')
    for kind in ('actual_mouse_attack_input','actual_native_bag_key_input','actual_native_identity_warning'):
        require(len([e for e in client.get('events',[]) if e.get('kind')==kind])==1,f'Boot {boot} wrong native input/event count: {kind}')
    captures=client.get('captures',[]);require(len(captures)==2,f'Boot {boot} wrong screenshot count')
    for capture in captures:
        path=root/'client'/capture['file'];require(capture.get('originalFramebuffer') and not capture.get('diagnosticOnly'),f'Not an original passing frame: {path}')
        try:
            data=path.read_bytes();require(data[:8]==b'\x89PNG\r\n\x1a\n' and struct.unpack('>II',data[16:24])==(1280,960),f'Wrong framebuffer dimensions: {path}')
            require(hashlib.sha256(data).hexdigest()==capture.get('sha256'),f'Original screenshot hash mismatch: {path}')
        except Exception as exc:failures.append(str(exc))
        if 'warning' in capture['file']:require(capture.get('actualNativeWarning')==warning and capture.get('screen')=='in-game',f'Warning screenshot lacks observed native denial: {path}')
        frames.append(str(path))
    if boot==2:
        restart=server.get('restartComparison',{})
        require(restart.get('completeInventoryAndBothBagsEqual') and restart.get('beforePid')!=restart.get('afterPid') and restart.get('beforeNonce')!=restart.get('afterNonce'),'No verified new-JVM full inventory/both-bag comparison')
required={'eligible_hand_and_free_native_capacity_isolate_identity_guard','native_unique_false_and_both_ids_equal',
          'native_view_invalid_without_item_mutation','one_actual_client_attack_one_accepted_hit','production_disarm_activation_and_cooldown_observed',
          'ineligible_worn_bag_retains_exact_attacking_reference','all_player_slots_and_both_bags_every_component_unchanged',
          'seven_stars_two_bags_distinct_contents_no_item_drop','duplicate_native_identity_remains_rejected',
          'native_bag_key_keeps_menu_closed','native_bag_key_preserves_every_stack','final_seven_stars_two_bags_and_all_contents_unchanged',
          'normal_client_logout_observed','reload_complete_player_inventory_and_carried_bag_equal','reload_stellar_config_equal',
          'reload_both_bags_every_component_and_identity_equal','reload_attacking_hand_seven_original_components',
          'reload_native_preference_retained','reload_duplicate_identity_not_repaired_or_copied'}
observed={c.get('check') for c in checks if c.get('passed')};require(required<=observed,f'Missing controls: {sorted(required-observed)}')
manifest={'outcome':'EXACT_TEST4_INELIGIBLE_WORN_IDENTITY_PASSED' if not failures else 'INCOMPLETE_OR_FAILED',
          'fixtureRun':os.getenv('GITHUB_RUN_ID'),'fixtureCommit':os.getenv('GITHUB_SHA'),'attempt':os.getenv('GITHUB_RUN_ATTEMPT'),
          'candidate':{'name':'stellar-mobs-0.1.0-test.4.jar','bytes':142180,'sha256':sha,'sourceCommit':source,'sourceRun':'46867854508','artifactId':15596059896,'rebuilt':False},
          'inputs':inputs,'checks':checks,'originalClientFrames':len(frames),'validationFailures':failures,'reports':reports,
          'coverage':{'actualClientAttacks':True,'actualNativeBagKeyAndWarning':True,'nativeDuplicateBagIdentity':True,
          'syntheticEquipmentIdentityAndPreferencesSetup':True,'normalLogoutAndNewJvm':True,'fullBagOrSuccessfulTransferRepeated':False,
          'oneUpOrLoadedBagRepeated':False,'separateHeadlessGameTests':False,'concurrentPlayers':False,'crashInjection':False,
          'otherIneligibleCauses':False,'protectedDrops':False,'betterCombat':False,'fullPack':False}}
(out/'worn-ineligible-manifest.json').write_text(json.dumps(manifest,indent=2)+'\n')
print(json.dumps({'outcome':manifest['outcome'],'checks':len(checks),'originalFrames':len(frames),'failures':failures},indent=2))
raise SystemExit(bool(failures))
