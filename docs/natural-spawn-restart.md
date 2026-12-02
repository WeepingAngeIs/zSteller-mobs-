# Exact test.2 natural-spawn and restart regression

This focused fixture reuses the unchanged `stellar-mobs-0.1.0-test.2.jar` from [run 46811157201](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46811157201), production source `deaf09de74e8d03ebca263518fb8d08c3aa5b272`. Its size is **131,967 bytes** and SHA-256 is **`ac18b3a21bd16e5c75e120bacc0143d8cdeee96e016779fc60dfcdc2f45626a1`**. The workflow downloads those retained bytes; it does not rebuild the production subject. Client and server verify the loaded artifact independently.

The previous passing Apply/Reload, permission and command-spawn results remain in [the editor report](editor-apply-reload.md). No production source changes are part of this fixture. The actual K entry point is used only for a read-only snapshot of persisted rules; Apply and Reload are not repeated.

## Hosted scope

Only the authorized `codex/stellar-mobs-20261130` branch can select the `[lifecycle]` job. It uses standard free GitHub-hosted `ubuntu-24.04`, Minecraft 1.21.1, NeoForge 21.1.249, Java 21 and Gradle 8.14.3. A fresh generated world, synthetic account and loopback dedicated server are created for each profile:

| Profile | Runtime dependency |
| --- | --- |
| `standalone` | Exact retained test.2 only |
| `opac033` | Exact retained test.2 plus official Open Parties and Claims 0.33.0 |
| `infernal12113` | Exact retained test.2, OPAC 0.33.0 and the official published Infernal Mobs 1.21.1.3NF binary |

OPAC is pinned to Modrinth version `yWmXD7GW`, SHA-256 `77eadbbb7cbd7298d9a99070ebde552b765dd91bdad5054c9f845a17d2931765`, previously observed in the passing editor fixture.

Infernal Mobs is the author-published [CurseForge file 6130429](https://www.curseforge.com/minecraft/mc-mods/atomicstrykers-infernal-mobs/files/6130429), `infernalmobs-1.21.1.3NF.jar`, **141,468 bytes**, SHA-256 `331ce9d68ca4b1358368a825532666a8cf3ca2a0de2f09c953ebe8ba86b58738`. Independent official-CDN and CurseMaven retrievals matched. The workflow retrieves the official CDN input directly into its disposable workspace. It does not commit, upload, bundle, copy source/assets from, or independently redistribute that binary. The [author's download and licensing page](https://atomicstryker.github.io/) identifies CurseForge as the binary source and permits nonprofit modpack use while prohibiting standalone redistribution.

The published version matches the previously verified installed version label. **The installed Unyielding binary's hash is unavailable, so byte identity with that installed copy is not established.** The private Infernal Iron Golems input has no supplied exact authorized binary/hash and is excluded. This profile cannot establish full-pack or private golem coexistence.

## Assertions and evidence boundaries

The server creates an empty-air flat fixture with a real dark spawning platform at normal spawning distance from the real client. It does not call `NaturalSpawner`, `finalizeSpawn`, `rollNew`, `assign`, `/summon`, or post synthetic spawn events. Observers record the actual `NATURAL` finalization reason, the `NaturalSpawner` call stack, uncanceled before/after finalization, normal entity join and subsequent assignment state.

Fixture preset transitions explicitly use `ConfigStore.apply` as setup, not editor coverage. The standalone and OPAC profiles observe packaged Off defaults, global chance zero, and global chance one with a positive zombie override, zombie allow/deny, skeleton chance zero, disabled creepers and inherited spider rules. An unassigned zombie from the Off phase remains an existing-mob control. The legacy profile keeps the legacy guard enabled with Stellar enabled/chance one, observes blocked Stellar processing, and retains a genuinely modified natural mob produced by the actual published Infernal Mobs mod.

A naturally assigned zombie is retained for normal persistence. Two real accepted server damage events prepare nontrivial fade state and a failed-roll deadline; deterministic fixture RNG seeds make that preparation reproducible. The fixture never writes the disabled set, deadline or Stellar persistent tag. This preparation is not a new claim of comprehensive fade coverage.

After original framebuffer capture, the first server saves and stops normally. The shell requires normal process termination and save logs, records hashes of generated world/config/entity-region files, and launches a second dedicated-server JVM with the same generated world. A new client connects normally. The second boot reads persisted configuration and loads the saved mob UUIDs without reconstructing or assigning them. It compares configuration bytes, UUID/type, health, max health, attributes, persistent data, traits, faded state, cooldown deadline and the unchanged existing control. Process IDs and independent boot nonces must differ.

Server rules and persistence assertions are **log/JSON evidence**. Original real-client PNGs show the natural subject, before/after restart HUD and read-only production editor at 1280×960, GUI scale 2. Each frame records its hash, run, fixture commit, server boot, subject and production HUD snapshot. Failure diagnostics are labeled and never counted as successful screenshots. Earlier GUI scales 3/4 coverage remains historical test.1 evidence.

The validator fails closed on missing reports, mismatched bytes, incomplete natural cases, same-process restarts, state changes, missing original frames or dependency/world binaries in uploaded output. Evidence artifacts contain generated observations and logs; no user worlds, player data, private inputs, recordings, credentials or legacy JARs are uploaded. There is no install, staging, cutover, merge or release.

## Result

The first focused [run 46835162731](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46835162731), fixture `cbd428770271e7dfe6561f3b2880aea98083ac5d`, completed first-boot natural assertions and original captures in all profiles: 42 standalone, 32 OPAC and 36 actual-legacy natural spawns were assessed; eight original PNGs were captured. It stopped after normal first-server shutdown because the shell inventory incorrectly asserted that every entity-region file must be nonempty. Empty region files from cleaned-up observed mobs are now recorded, while nonempty level/config data and at least one nonempty entity region remain mandatory. The second boot still must prove actual saved UUID/state recovery. This was a fixture bookkeeping failure, not a production-JAR change or a completed restart result.

A complete two-boot hosted result is required before restart coverage can be called passed. The fixture must recreate its generated first world because world/player files are deliberately not uploaded for reuse.

[Run 46836040555](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46836040555), fixture `dde9c0d045706cd8608f216956b194c93251d04a`, then passed both boots of the published-legacy profile: 23 natural spawns, the same legacy-modified skeleton UUID/health/attributes/tags after restart, unchanged config and no Stellar assignment or focused HUD. Its [artifact 15582826230](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46836040555/artifacts/15582826230) has four original PNGs. This green profile is retained without repeating it.

The standalone and OPAC jobs in that run completed their first-boot checks but falsely rejected fractional health during second-boot comparison. Both saved and reloaded health snapshots were `16.335`, exact float bits `0x4182ae14`. The observer compared a live `JsonPrimitive(Float)` against a parsed decimal. [Gson 2.10.1 numeric equality](https://github.com/google/gson/blob/gson-parent-2.10.1/gson/src/main/java/com/google/gson/JsonPrimitive.java) promotes both to doubles, yielding `16.334999084472656` and `16.335`; they are not equal as doubles. The observer now compares the exact Minecraft float bits, with no tolerance, and records a hosted same-snapshot JSON roundtrip control. Production code and the candidate are unchanged. A follow-up `[lifecycle-remaining]` job selects only standalone and OPAC; their original run remains marked incomplete.
