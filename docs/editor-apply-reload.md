# Editor Apply → Reload: focused hosted evidence

Review date: **2026-12-01 (UTC−6)**.

**The delivered test.1 JAR reproduced a rapid-interaction defect in both clean hosted profiles.** A paced Apply → Reload saved correctly. Reload followed immediately by Apply caused the server to silently ignore the write inside its shared five-tick request window. This establishes a defect in the tested sequence; it does not establish Anya's actual TEST timing or configuration.

## Exact baseline and environment

| Item | Recorded identity |
| --- | --- |
| Production subject | `stellar-mobs-0.1.0-test.1.jar`, 131,877 bytes |
| Subject SHA-256 | `924cb0ea761e2e8b2329052a7b187e6ea135f4fd91b1fa58b93576fe494dc9ad` |
| Original production build | [Run 46576709888](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46576709888), source `f73eef6be87abcad336e8b8515c2e21e64c9f791` |
| Focused reproduction | [Run 46810033434](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46810033434), fixture commit `66842f855a9889879f379b95296269151b88251a` |
| Runtime | Minecraft 1.21.1, NeoForge 21.1.249, Java `21.0.13.1+2-LTS` |
| Profiles | Standalone; standalone plus official OPAC 0.33.0 |

Both the real client and disposable dedicated server verified the loaded production JAR's hash. The separately compiled evidence mod was excluded from that JAR. OPAC's observed binary was 1,903,256 bytes, SHA-256 `77eadbbb7cbd7298d9a99070ebde552b765dd91bdad5054c9f845a17d2931765`.

Original evidence: [standalone artifact 15571380339](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46810033434/artifacts/15571380339) and [OPAC artifact 15571505155](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46810033434/artifacts/15571505155). Each contains nine original 1280×960 framebuffer PNGs at GUI scale 2, interaction records, configuration observations and server logs.

## Observed baseline behavior

The synthetic operator had exactly permission level 2. Through the production K shortcut, buttons and text-field input, the client changed automatic spawning from **Off**, chance **1/15** (approximately 0.0666667), revision **0**, to **On**, chance **1.0**.

The paced Apply received a real **Saved** acknowledgment at revision **1**. Server memory and the persisted JSON agreed; Reload retained the values and revision. The saved file's SHA-256 was `cbc4491c1732dec46671195497fef12b25c2ae239b0295fa08f3bc7903bf0fa9` in both profiles.

An ordinary no-NBT client `/summon` produced a fresh zombie through observed `COMMAND` finalization and join events. It received Stellar traits and the normal miniboss HUD without a server restart. An existing join-only control remained unassigned and unchanged.

The client then restored Off / 1/15 through an actual Apply, reaching revision **2**, before attempting the rapid sequence:

| Profile | Reload observer tick | Apply observer tick | Existing deadline |
| --- | ---: | ---: | ---: |
| Standalone | 1277 | 1279 | 1282 |
| OPAC 0.33.0 | 1220 | 1222 | 1225 |

Both Apply requests arrived two observed server ticks after Reload, inside the five-tick window. Neither received an acknowledgment or changed the revision, active rules or saved file. The production client timed out; a subsequent paced Reload showed **Off / 1/15 / revision 2**. Read-only deadline observations supported the throttle attribution. The evidence gate classified this as `BASELINE_RAPID_APPLY_DEFECT_REPRODUCED` and failed the job after collecting the controls.

After the account was de-opped to level 0, actual Apply from its already-open editor and a subsequent K request were denied. Active configuration and disk contents remained unchanged. The legacy safeguard stayed enabled throughout.

## Narrow correction

The reviewed network change keeps permission checks first, handles empty snapshot requests before the write throttle, and reserves the existing five-tick budget for save attempts. A throttled write receives an explicit unsaved error; the existing client error handler preserves its draft and clears its waiting state. Parsing, expected-revision checks, validation and persistence are unchanged. No gameplay or legacy-guard behavior is changed.

## Corrected candidate — both profiles passed

Candidate `0.1.0-test.2`, source commit [`deaf09de74e8d03ebca263518fb8d08c3aa5b272`](https://github.com/WeepingAngeIs/zSteller-mobs-/commit/deaf09de74e8d03ebca263518fb8d08c3aa5b272), passed both focused profiles in [run 46811157201, attempt 1](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46811157201). Both manifests report `FOCUSED_CHECKS_PASSED`, with no validation failures or server-observer errors.

The [exact production artifact 15571366234](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46811157201/artifacts/15571366234) contains **`stellar-mobs-0.1.0-test.2.jar`, 131,967 bytes**, SHA-256 **`ac18b3a21bd16e5c75e120bacc0143d8cdeee96e016779fc60dfcdc2f45626a1`**. The downloaded JAR and both independently built runtime subjects have this same hash. Client and server reports match the run, attempt and source commit. Runtime versions, including the OPAC binary hash, match the baseline profiles.

The paced On / 1.0 Apply again advanced revision 0 to 1, persisted, and survived Reload. The rapid Apply now received a genuine Saved reply at revision 3. A further Reload was clicked immediately from that reply through the actual editor control:

| Profile | Reload before Apply | Accepted Apply | Immediate Reload | Write deadline | Saved / reloaded revision |
| --- | ---: | ---: | ---: | ---: | --- |
| Standalone | 1144 | 1146 | 1148 | 1151 | 3 / 3 |
| OPAC 0.33.0 | 1082 | 1085 | 1087 | 1090 | 3 / 3 |

These are server observer ticks. Both immediate Reloads succeeded inside the unchanged write deadline, with separate Saved and Reload acknowledgments, matching active/disk configuration and no timeout. Fresh normal-command assignment without restart, the unchanged existing control, and both level-0 permission denials also passed. Only enabled, spawn chance and revision changed in the fixture configuration; the legacy safeguard and all other rules stayed unchanged.

New original evidence is in [standalone artifact 15570079013](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46811157201/artifacts/15570079013) and [OPAC artifact 15571241878](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46811157201/artifacts/15571241878). Each has nine original framebuffer captures. The saved/reloaded editor, baseline timeout/reversion, fresh miniboss and permission-denial views were inspected directly; controls and status text are readable. PNG hashes and dimensions are checked by the hosted evidence gate.

An archive-entry comparison found no added or removed entries. Only `StellarNetwork.class`, its three nested payload classes, `META-INF/MANIFEST.MF` and production mod version metadata differ from test.1. Every other class, preset and asset entry is byte-identical. The evidence fixture is absent from the production JAR.

## Coverage limits

This is automated input through a real Minecraft client and production UI/network handlers. Dedicated-server configuration and spawn assertions are log evidence, not additional screenshots. The world and account are synthetic; this is neither a TEST copy nor a full-pack reproduction. No legacy Infernal binary was loaded, so unchanged safeguards do not establish real legacy-presence integration.

The new explicit rejection message for two save attempts inside five ticks was source-reviewed; this fixture did not separately submit that pair. Fresh spawning here uses the real `COMMAND` finalization path. Natural spawning, process-restart persistence, Windows filesystem behavior, and the actual TEST mod/config/world state were not exercised by this focused run.

Earlier mechanics and GUI-scale-3/4 evidence belongs to original test.1 run 46576709888. Those checks were not rerun here and are not new candidate passes. Nothing was installed in TEST or live; no merge, release or legacy-JAR removal occurred. Full replacement parity and cutover remain blocked; see [compatibility](compatibility.md).
