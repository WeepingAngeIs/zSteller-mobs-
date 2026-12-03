# Exact test.7 native per-entity exclusion

**Passed once**, using the unchanged packaged candidate, in [run 47031817830](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/47031817830), attempt 1, [job 143998260330](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/47031817830/job/143998260330). The fixture commit is `3f5dcb31d936b6df500889258594d4615ca41756`. This closes one native per-entity exclusion gap; reuse this evidence instead of rerunning it.

## Exact inputs

| Input | Verified value |
| --- | --- |
| Candidate | `stellar-mobs-0.1.0-test.7.jar`, 142,368 bytes |
| SHA-256 | `79cf5657cc147433eba8eca2b9badf571cefcacb5b924229b307cf3614ae2e4b` |
| Production source | `401e9ea856f76876bb1ec240996140aac5c3d327` |
| Retained build / artifact | [46985598570 / 15663125373](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46985598570/artifacts/15663125373) |
| Runtime | Minecraft 1.21.1, NeoForge 21.1.249, Java 21.0.13.1+2-LTS, Eclipse Adoptium |
| Profile | Standalone; only Minecraft, NeoForge, Stellar Mobs and the separate evidence mod |
| Runner | Standard GitHub-hosted `ubuntu-24.04`; loopback disposable dedicated server and Xvfb rendered client |

Both JVMs loaded the retained JAR and verified its SHA-256. No production rebuild, gameplay change, additional dependency, installation on a user instance, merge or release was involved. The fixture-only changes and this report remain on `codex/stellar-mobs-20261130`.

## Native setting and matched result

The real op-level-2 client used K, the native Mobs tab, its existing **Entity enabled** control for `minecraft:zombie`, and Apply. The observer never called config apply/load, assignment, roll, finalize or NaturalSpawner methods and never posted spawn events.

Global new-spawn rules were enabled at chance **1.0** once as setup before either observation, then held constant. Zombie spawn chance remained **-1**, inheriting that chance. The packaged cap remained **64** and was not edited. The second Apply changed only `entities["minecraft:zombie"].enabled` and the server revision.

| Matched observation | Excluded zombie | Allowed fresh zombie |
| --- | --- | --- |
| Entity enabled / revision | Off / 1 | On / 2 |
| UUID | `39845e31-9919-4720-8276-e9d00ffc7abf` | `e579a90a-997c-49d0-a071-1610f6e7b95d` |
| Entity ID | 20 | 28 |
| Natural birth game time | 1071 | 1109 |
| Original position | 44.5, 65, -12.5 | 73.5, 69, -37.5 |
| Active count before assignment | 4 / 64 | 4 / 64 |
| Global enabled / effective chance | true / 1.0 | true / 1.0 |
| Production eligibility | false, solely because this entity is disabled | true |
| Owned / checked after finalization | false / false | true / true |
| Traits | None | Weakness, Sprint |
| Health / maximum | 20 / 20, unchanged | 60 / 60 |

For each subject, uncanceled `FinalizeSpawnEvent` records before and after the production listener show `MobSpawnType.NATURAL` with `net.minecraft.world.level.NaturalSpawner` on the real stack, followed by normal join and an authoritative assessment four ticks later. All other applicable eligibility guards passed: live vanilla hostile, explicit entity rule, no old/new ownership, no checked tag, no legacy-install block, no denied dimension or persistent tag. Chance and a full active cap therefore cannot explain the excluded result.

The first excluded zombie remained unassigned after re-enabling the entity rule. The independent pre-existing join-only control also stayed unchanged. Both native Apply acknowledgments matched active server rules and saved config bytes. Twelve server snapshots retained validation, op2 permission, legacy protections and all unrelated preset fields.

| Saved config | SHA-256 |
| --- | --- |
| Revision 1, zombie Off | `cd2e6ea3e5f235d9da585b8450d52e98fd01ac00c85c7fd00e0eac33456116de` |
| Revision 2, zombie On | `b75b969c333856d179bc342ee5eca4f7b74ad58546cde27830c7b6a47b24290a` |

## Original evidence

[Evidence artifact 15683438664](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/47031817830/artifacts/15683438664) is **639,123 bytes**, ZIP SHA-256 `7b532824997ae14ad596157a3b293aedd257ee05c62e09f4f923e70bf63bf68c`.

The two original 1280×960 framebuffer PNGs were downloaded, checked against their recorded hashes and visually inspected. Neither was generated or edited after capture.

| Artifact-relative original | What it shows | SHA-256 |
| --- | --- | --- |
| `editor/client/screenshots/entity-01-excluded-editor.png` | Native Mobs tab: minecraft:zombie, Entity enabled Off, inherited chance -1, Server r1 and saved acknowledgment; readable controls and visible world margins at GUI scale 2 | `2fbd0713bd7732f525ef3b82f745ceae96d70f0a9fda65990630f093c8309adf` |
| `editor/client/screenshots/entity-02-matched-natural.png` | Both recorded natural subjects with short display labels; the allowed subject has the production focused HUD and two icons. The third, unlabeled mob is the unchanged join-only control, not a natural-spawn proof subject. | `c5bdea202220916611b050f64dc682ee0764e2b6d2e0d1db7437ef02797af873` |

Authoritative evidence is in `entity-exclusion-manifest.json`, `editor/server/entity-server.json`, `editor/server/entity-events.jsonl`, `editor/server/server.json` and `editor/client/editor-complete.json`. The logs establish natural birth and configuration causality; the world screenshot shows the same subjects after observation, not their moment of spawning.

The synthetic fixture uses a generated air-flat arena, a real survival-mode observer with invulnerability, and paused natural spawning between phases. Mobs are frozen only after normal finalization/join, then moved to the display area and labeled after assessment. There were 27 naturally spawned hostiles observed in total; the table contains the sole matched zombie comparison. Background natural mobs were discarded after observation, not used as extra policy tests.

## Retained coverage and limits

All eleven unrelated jobs were skipped. No global enable/disable comparison, cap boundary, restart, Reload, full UI matrix or prior Store It check was repeated. The [global-policy/cap evidence](operator-natural-spawn.md), [restart evidence](operator-setting-persistence.md) and [compact banner evidence](editor-banner.md) retain their original runs and scope.

This proves the existing vanilla-zombie exclusion through native input on exact test.7 in this approved standalone fixture. It does not establish modded-entity compatibility, legacy/Unyielding replacement parity, complete pack behavior, combat effects, or cutover readiness.
