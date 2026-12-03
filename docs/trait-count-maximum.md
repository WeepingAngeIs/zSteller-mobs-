# Exact test.7 native base trait maximum

**Passed once** in [run 47050698037](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/47050698037), attempt 1, [job 144061594049](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/47050698037/job/144061594049). Fixture commit: `d85de2fcbabba95bf6c7ea7902f78ffb8aafd05d`. Reuse this exact-candidate proof rather than repeat the case.

## Candidate and scope

- `stellar-mobs-0.1.0-test.7.jar`, **142,368 bytes**; SHA-256 `79cf5657cc147433eba8eca2b9badf571cefcacb5b924229b307cf3614ae2e4b`.
- Production source `401e9ea856f76876bb1ec240996140aac5c3d327`; original [build 46985598570 / artifact 15663125373](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46985598570/artifacts/15663125373), reused without rebuilding.
- Minecraft **1.21.1**, NeoForge **21.1.249**, Java **21.0.13.1+2-LTS**. Standalone approved profile; only the framework, exact Stellar JAR and separate evidence mod loaded. Both server and client verified the JAR hash.
- Standard free GitHub-hosted `ubuntu-24.04`, loopback disposable dedicated server and rendered Xvfb client, authorized branch `codex/stellar-mobs-20261130`.

The native **Maximum traits** help describes a **base** maximum. The production roll adds Ultra/Infernal bonuses separately. This check isolates that documented setting with both tier chances at zero; it does not claim an absolute total-count limit while bonuses are enabled.

## Native setting and actual natural subjects

The op-level-2 real client opened the production editor with K, set global chance to 1.0, Ultra/Infernal chances to 0.0 and Maximum traits to 2, then clicked Apply. Minimum traits stayed at its packaged value 2. After the first natural subject, a second native K/Apply changed only Maximum traits to 3; the server also incremented revision. Entity rules, active cap 64, safeguards and all other rules stayed fixed.

| Observation | Maximum 2 | Matched maximum 3 |
| --- | --- | --- |
| Saved revision | 1 | 2 |
| Eligible entity type | `minecraft:zombie` | `minecraft:zombie` |
| UUID | `b63ca66a-8b96-4fcd-85bf-90e1a242f21b` | `87e18ee5-ff37-44a1-874d-282b25dedd5d` |
| Entity ID | 9 | 42 |
| Natural birth game time | 937 | 1043 |
| Original position | 89.5, 69, -11.5 | 86.5, 65, -31.5 |
| Active count / unchanged cap before assignment | 6 / 64 | 8 / 64 |
| Assigned count | **2** | **3** |
| Traits | Bulwark, Vengeance | Vengeance, Exhaust, Yoink |
| Health / maximum | 60 / 60 | 90 / 90 |

Both subjects were initially eligible and unowned. Their actual uncanceled `FinalizeSpawnEvent` chains carried `NATURAL` reason and the real `NaturalSpawner` stack, followed by join and authoritative assessment four ticks later. Global assignment chance was 100%, entity chance inherited it, and both had cap headroom. The observer never invoked assignment, roll, finalize or spawning methods and never posted a synthetic NATURAL event.

All observed natural zombies were audited, including any rolls below the control maximum. This run contained exactly two such zombies, with histogram `maximum_2_count_2: 1`, `maximum_3_count_3: 1`; neither exceeded its configured maximum. There were 37 observed natural hostile mobs in total; the other 35 were background arena spawns, not additional rule trials. The retained first zombie kept its original two traits after the setting increased. The separate pre-existing join-only control stayed unchanged.

Two native saved acknowledgments matched active and disk configuration. Twelve server snapshots preserved validation, op2 access and unrelated rules. Saved config SHA-256: revision 1 `fc36c9a79acb1e641ab730b51339e5b403ee9c957c262ea142b23bedef0d3d07`; revision 2 `1236467e1f97780feb9f7db7363e8e4962dc6bfc4961c9f2b0a17a77a06e63ae`.

## Original proof

[Evidence artifact 15692788265](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/47050698037/artifacts/15692788265): **943,075 bytes**, ZIP SHA-256 `81fb52fa075934018f30954e98cfa197b7ce6eb71cf0b7e780b4f85b18bab86d`.

Three original 1280×960 framebuffer captures were downloaded, byte-verified and visually reviewed. None was edited or generated after capture.

| Artifact-relative PNG | Observed content | SHA-256 |
| --- | --- | --- |
| `editor/client/screenshots/count-01-maximum-editor.png` | Native World editor: minimum/maximum 2, both tier chances 0, saved Server r1, readable controls and visible world margins at GUI scale 2 | `3fc78c1ff54d84de51e215d35c01916cde8dea922852e8c019cb5c96debdbced` |
| `editor/client/screenshots/count-02-natural-two.png` | Recorded natural subject and production focused HUD with two trait icons | `acc65f24a3aaae37842cf1b1dfcf54a321dce6bd29b0c4ba47aee18338da112f` |
| `editor/client/screenshots/count-03-natural-three.png` | Matched natural subject and production HUD with three icons; retained first subject visible beside it | `e88a946786d056b9620c41724cbce5f6f00b8c5b016e2dc790d6a2e370048106` |

The logs establish natural provenance and count causality; the world captures show these exact subjects moved to the display area only after assessment. The generated air-flat arena, synthetic invulnerable survival observer, pauses between phases, post-join freezing, display labels and background-mob cleanup are fixture setup. The extra unlabeled zombie visible to the left is the unchanged join-only control, not a natural proof subject.

Authoritative records: `trait-count-manifest.json`, `editor/server/count-server.json`, `editor/server/count-events.jsonl`, `editor/server/server.json`, and `editor/client/editor-complete.json`. They contain native inputs and replies, exact runtime and package identity, all natural observations, per-subject results and original capture hashes.

## Retained coverage

All **12 unrelated jobs were skipped**. No production fix was needed. The global-policy, per-entity exclusion, cap, restart, compact UI and Store It cases retain their earlier evidence. This check adds one base-maximum comparison and makes no full-pack, legacy replacement, modded-entity, combat or cutover claim. No TEST/live/PC instance was used or changed.
