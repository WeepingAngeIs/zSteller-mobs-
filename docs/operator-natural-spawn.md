# Exact test.7 operator settings to natural spawn results

**Passed:** [run 46992085143, attempt 1](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46992085143),
fixture commit `a0b3b56b70eebe62d12b958143d06cd7db72b948`, job `143861503424`.
This closes the missing native-operator-to-natural-spawn connection on exact test.7.
It does not establish full replacement parity.

## Unchanged production package

| Item | Exact identity |
| --- | --- |
| File | `stellar-mobs-0.1.0-test.7.jar` |
| Bytes | 142,368 |
| SHA-256 | `79cf5657cc147433eba8eca2b9badf571cefcacb5b924229b307cf3614ae2e4b` |
| Production source | `401e9ea856f76876bb1ec240996140aac5c3d327` |
| Original build | [46985598570](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46985598570) |
| Retained JAR artifact | [15663125373](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46985598570/artifacts/15663125373) |
| New evidence artifact | [15664947100](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46992085143/artifacts/15664947100) |
| Evidence ZIP bytes | 800,075 |
| Evidence ZIP SHA-256 | `9e68a1c9a327c709f5939f17a350a8c7e892e977a020553e9d20cf5c3decd777` |

The job downloaded the original package and compiled only the separate evidence
source set. Both real client and dedicated server verified the loaded production
JAR hash. No production source, preset, asset or candidate bytes changed.
Runtime versions were Minecraft **1.21.1**, NeoForge **21.1.249** and Java
**21.0.13.1+2-LTS**, with only Stellar and its separate fixture mod loaded.
The job used standard GitHub-hosted `ubuntu-24.04`, the authorized isolated
branch, a generated air-flat world and a loopback dedicated server.

## Operator input and authoritative outcomes

The synthetic account had exactly operator level 2. Its client opened the actual
production editor through the registered **K** key mapping. Native mouse clicks
and Home/Delete/character input set New spawn rules **On**, Spawn chance **1.0**,
Active mob cap **1**, and Health cap **24**, then clicked **Apply**. The production
acknowledgment said `Saved.` at revision **1**; active and on-disk configurations
matched. All packaged per-entity health/modifier rules and legacy protections
were preserved. Reload, scale, hover and menu-visibility regressions were not
repeated; these two operator saves are setup for the new natural-spawn result.

| Trial | Native operator rules | Authoritative natural result |
| --- | --- | --- |
| Allowed zombie | On, chance 1.0, revision 1, active count 0/1 | Assigned `webber`, `disarm`, `berserk`; owned and checked; 24/24 health |
| Matched cap control | Same On/1.0 rules and revision, active count 1/1 | Second natural zombie stayed unowned with no traits; checked once and refused at the cap |
| Matched disabled control | Off, chance still 1.0, revision 2, active count 0/1 | Fresh eligible natural zombie stayed unowned and unchecked, with no traits |

The allowed and cap-control zombies finalized in the **same game tick 1024**.
The first saw an empty active cap; the second saw one active mob. Maximum
observed active count was **1** throughout the run. The allowed zombie's actual
preset base health was 30; three traits at factor 1 would request **90** health,
which the configured health cap clamped to **24**.

After the allowed and cap frame, only the generated subjects were removed.
The observer verified active count **0** before the native operator disabled
New spawn rules and saved revision **2**. Thus the matched disabled result cannot
be explained by a full cap. Its real natural finalization occurred at game tick
**1129**, with inherited entity chance `-1`, effective global chance `1.0`, and
eligibility true before the production spawn hook.

The run assessed **29 natural spawns**: two in the enabled/cap phase and 27 in
the disabled phase. All assertions passed. The original join-only existing-mob
control retained its persistent data and maximum health. No existing mob was
automatically converted, and no legacy guard or unrelated preset rule changed.

| Saved preset | Revision | On-disk SHA-256 |
| --- | --- | --- |
| Enabled/capped | 1 | `8c85ad3ef78b42375bc508e9e1a34484e787c4986058dfa4204bfedc948fc6cd` |
| Disabled control | 2 | `4c7f4e3eb01f793bf365d2fa1bcdfe87d4e78f0ae18fa1448302cf573e339336` |

## Natural provenance and original visual evidence

For each proof subject, `editor/server/natural-events.jsonl` and
`editor/server/natural-server.json` retain uncanceled **NATURAL** before/after
finalization, an actual `net.minecraft.world.level.NaturalSpawner` call stack,
normal entity join, and a later server assessment. The fixture never calls
NaturalSpawner, finalizes a subject, posts spawn events, invokes Stellar
assignment/roll/state writers, or uses a command-spawn substitute. Non-NATURAL
passengers/reinforcements are excluded from proof.

The fixture creates the arena, pauses normal spawning between phases and gives
the synthetic survival observer invulnerability. After normal finalization/join
it freezes generated subjects for isolation, then moves the retained subjects
to the display area **after** the authoritative natural observations. Original
birth coordinates, UUIDs and event order remain in the logs. The other visible
zombie is a join-only existing-mob control; it is never counted as natural proof.

Two original **1280 × 960** real-client frames were downloaded, hash-verified and
visually reviewed. The first shows the center assigned zombie with one focused
Stellar HUD and three trait icons, plus the right-hand cap control. The second
shows the matched disabled zombie without a Stellar HUD. Two generated entity
name labels overlap in the first frame; this is a fixture-label limitation,
not new editor readability evidence. No image was edited or synthesized.

| Original file under `editor/client/screenshots/` | SHA-256 |
| --- | --- |
| `natural-01-allowed-and-cap.png` | `d14128a9ec1c7227760e6a82ae44fa9372b36b693a482f797871690ff4a16125` |
| `natural-02-disabled-matched.png` | `141e7045134931564f337042d4820f0d90189c6028dfe7ea81ea23f6a8893d86` |

The framebuffers show the resulting subjects and real production HUD. The
natural-spawn, config/disk, eligibility and cap assertions are authoritative
server logs, not conclusions inferred from screenshots. The artifact also
includes `operator-natural-manifest.json`, client native-input/reply events and
both process logs. No real player/world files or private inputs were uploaded.

## Retained incomplete attempt and scope limits

[Run 46991391587](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46991391587),
fixture `76662eadda2cecdf3ae190b3030ff342e9590054`, stopped **before enabling
natural spawning**. The observer incorrectly required an empty entity-rule map,
although the exact packaged preset already contains entity health/modifier
rules. Native Apply had correctly saved revision 1 without changing them.
[Artifact 15663899081](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46991391587/artifacts/15663899081)
retains that failure: 82,378 bytes, ZIP SHA-256
`d8e9b440e6bc4ef83144fc33740f8995ecd9c3ee34678b79a91016971bd1d0ec`.
It has no natural-spawn or screenshot pass. The correction changes only the
observer: each actual subject must inherit the global chance, and the health
comparison reads its real packaged base-health rule. No candidate fix was needed.

The earlier test.7 compact-banner evidence and test.6 editor matrix were reused.
The separate [test.2 natural/restart/coexistence evidence](natural-spawn-restart.md)
retains its original candidate scope; it is not relabeled as test.7 persistence
or full-pack coverage. This new standalone run does not test restart persistence,
modded entity types, combat/effect budgets, backpacks, live Unyielding inputs,
private golems or complete replacement parity. All [cutover gaps](compatibility.md)
remain applicable. No TEST/live/PC use, merge, release, cutover or instance change
was performed.
