# Exact test.7 operator setting through a normal server restart

**Passed on the first attempt:** [run 46996184446](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46996184446),
fixture commit `c329cf45bc4bad8a9631bbb6bdc9b2bde2a74bbe`, job `143876107459`.
This closes only the native operator setting persistence gap. The previous
natural-spawn and UI results were retained; all ten unrelated jobs were skipped.

## Exact unchanged package and runtime

| Item | Identity |
| --- | --- |
| JAR | `stellar-mobs-0.1.0-test.7.jar` |
| Size | 142,368 bytes |
| JAR SHA-256 | `79cf5657cc147433eba8eca2b9badf571cefcacb5b924229b307cf3614ae2e4b` |
| Production source | `401e9ea856f76876bb1ec240996140aac5c3d327` |
| Original build | [46985598570](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46985598570) |
| Original JAR artifact | [15663125373](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46985598570/artifacts/15663125373) |
| New evidence artifact | [15667685977](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46996184446/artifacts/15667685977) |
| Evidence ZIP size | 528,703 bytes |
| Evidence ZIP SHA-256 | `de3c79d219b38743d3b1fbf8e23669ed1bb66b847e9ac95eec3cf0591eb2736d` |

The workflow downloaded the retained production JAR without rebuilding it.
Both clients and both dedicated-server JVMs verified that exact loaded hash.
Runtime pins were Minecraft **1.21.1**, NeoForge **21.1.249** and Java
**21.0.13.1+2-LTS**, standalone with only Stellar and its separate evidence mod.
The authorized isolated branch selected one standard GitHub-hosted
`ubuntu-24.04` job. No production code, preset, asset or JAR bytes changed.

## One setting, then a read-only reopened editor

The synthetic account had exactly operator level 2. On boot one, it opened the
production editor with its registered **K** mapping, clicked **Spawn chance**,
entered **0.375** using native Home/Delete/character input, and clicked **Apply**
once. The production server returned `Saved.` and revision **1**. Active rules
and the on-disk configuration matched the genuine acknowledged snapshot.

| Observation | Spawn chance | Revision | New spawn rules |
| --- | --- | --- | --- |
| Packaged initial preset | 0.06666666666666667 | 0 | Off |
| Native Apply and saved config | 0.375 | 1 | Off |
| Second server JVM, before editor opens | 0.375 | 1 | Off |
| Reopened native editor and final saved config | 0.375 | 1 | Off |

Full configuration comparisons excluded only the deliberately changed
`spawnChance` and its save `revision`. Every other field remained equal,
including the packaged per-entity rules, legacy safeguard and safety caps.
Spawning stayed paused throughout this persistence-only experiment.

Boot two used a fresh client process with the same synthetic identity. It
opened **K**, observed the actual field value and revision, captured the
production screen, and clicked **Close**. It made **no Apply, Reload or text
edit**. Both server boots provided four authoritative observations each.

The saved configuration SHA-256 was identical after Apply, after the first
normal server exit, before/after reopening the second editor, and after the
second normal exit:

```text
470723278264ac62a8aea904a7d0f0092b3b99932f6383c9bcc44b8f6b53dfc1
```

## Clean restart and same generated world

The fixture requested Minecraft's normal dedicated-server halt after client
evidence completed. The shell required normal process exit with status zero,
the normal-stop marker and chunk-save logs before starting the next server.
Forced-kill cleanup is not accepted as a passing restart.

The server processes were **3541** and **4347**, with different boot nonces and
a later JVM start time on boot two. The first normal save contained **26 world
files**. Their complete name/size/hash inventory was identical immediately
before the next JVM started; the world and config were not recreated, copied
back from an artifact or rewritten by the fixture. The second normal save had
27 files as ordinary world/player saving continued; the Stellar config bytes
remained identical.

The server independently checked the same world path and seed, advancing saved
game time, the same synthetic player identity, and a first-boot gold-block
marker loaded on boot two. Scene generation and marker placement are skipped
on boot two. Only hashes of generated world files are uploaded, not world or
player binaries. The fixture never calls `ConfigStore.apply` or `ConfigStore.load`
and never writes `serverconfig/stellarmobs.json`; production native Apply and
ordinary production startup own those operations.

## Original rendered evidence and server logs

Both original **1280 × 960** PNGs at GUI scale **2** were downloaded,
SHA-256-verified and visually reviewed. Spawn chance **0.375**, **Server · r1**,
the unchanged Off/On rule values and world margins are visible. The first frame
shows the production Saved acknowledgment; the second shows Server rules loaded
after reopening the editor in the new server/client processes. No image was
edited or synthesized.

| Original file | SHA-256 |
| --- | --- |
| `persistence/boot-1/client/screenshots/persistence-01-native-applied.png` | `88767917c375e232df6b416f2856d1ebfdd0d16e0e8bff14b4536bc347bb43d3` |
| `persistence/boot-2/client/screenshots/persistence-02-native-restored.png` | `b6e8da87bb196f1a604c5f1502790a0022735d8712048d52447c3a970f7a7099` |

`operator-persistence-manifest.json` records the successful result. Each boot's
client report includes native input and real production replies. Server reports,
normal-save inventories, the pre-restart inventory and process logs establish
disk persistence and process/world identity independently of the screenshots.
The screenshots are visual evidence of the actual native editor; the server
and shell assertions remain log evidence.

## Retained evidence and limits

The [test.7 natural-spawn allow/disable/cap evidence](operator-natural-spawn.md)
and [compact banner evidence](editor-banner.md) were not rerun. This check used
one setting and one normal restart, with no scale/help/permission matrix or
spawn trial. The JAR remained unchanged, so no fix or replacement candidate was
needed. This does not establish crash recovery, filesystem-failure handling,
full Unyielding/legacy replacement parity or new integration/backpack coverage.
The [existing compatibility and cutover gaps](compatibility.md) remain.
No TEST/live/PC testing, instance change, paid runner, merge, install, release
or cutover was performed.
