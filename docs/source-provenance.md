# Source provenance

This file distinguishes a reviewed source reference from the effective rules of a running pack. It is not a migration approval and does not establish parity by itself.

## Target and instructions

The owner supplied the repository `WeepingAngeIs/zSteller-mobs-` and the Stellar Mobs build brief on 2026-11-30. The intended target is Minecraft 1.21.1, NeoForge **21.1.249**, Java 21. The spelling of the repository is intentional. Stellar Mobs is an independently implemented replacement, with no required dependency on Infernal Mobs or Infernal Iron Golems.

The build brief explicitly changes Sticky to loss-safe Disarm, adds the low-health trait-fading rule, requests new UI/art, and forbids automatic changes to existing mobs without intent. These requirements take precedence over incidental behavior in legacy code.

## Reviewed primary sources

| Source | Pinned identity | What it establishes | Limits |
| --- | --- | --- | --- |
| [Infernal Mobs upstream](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/tree/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs) | Branch `1.21.1NF`, commit `e5e029972df3e454652436d52c7fdeb082adcbea` | Source-declared Infernal Mobs version **1.21.1.3NF**, configuration schema, trait names, save markers, default probabilities, and implementation behavior | Its source declares NeoForge 21.1.58. Reading this source does not prove the user's installed binary or pack config. |
| [Infernal Iron Golems source](https://github.com/WeepingAngeIs/Infernal-Iron-Golems-patch/tree/a1b496a7f37a4d7f8104c386f870792a04f954c5) | Branch `claude/focused-fermat-tupak9`, commit `a1b496a7f37a4d7f8104c386f870792a04f954c5` | Original addon id `infernalirongolems`, exact vanilla-golem targeting, inherited Infernal rules, configurable golem exclusions, save/load behavior | Private repository read through the owner's authorized connection. No original source, binaries, textures, or logs from it are bundled here. Its installed status is not established by the repository alone. |
| [Historical golem Actions run](https://github.com/WeepingAngeIs/Infernal-Iron-Golems-patch/actions/runs/38089530953) | Same golem commit, completed successfully | A prior hosted workflow and existing artifacts exist for the legacy addon | Not a Stellar Mobs test. No screenshot capture is declared by that workflow. Historical results must not be relabeled as current parity evidence. |

### Files inspected in the upstream snapshot

- [`gradle.properties`](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/blob/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs/gradle.properties): declared versions and mod id.
- [`InfernalMobsConfig.java`](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/blob/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs/src/main/java/atomicstryker/infernalmobs/common/InfernalMobsConfig.java): persistent config fields.
- [`InfernalMobsCore.java`](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/blob/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs/src/main/java/atomicstryker/infernalmobs/common/InfernalMobsCore.java): defaults, eligibility, nested rolls, pool filtering, legacy marker, loot selection, health application.
- [`EntityEventHandler.java`](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/blob/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs/src/main/java/atomicstryker/infernalmobs/common/EntityEventHandler.java): join, damage, death, drop, target, and tick integration.
- [`MobModifier.java`](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/blob/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs/src/main/java/atomicstryker/infernalmobs/common/MobModifier.java): modifier serialization, saved maximum health, target handling, and health initialization.
- [All 28 modifier files](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/tree/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs/src/main/java/atomicstryker/infernalmobs/common/mods): capability reference, including differences between comments and behavior.
- [`changelog.txt`](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/blob/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs/src/main/resources/changelog.txt): historical packet fixes and persistent-tag deny-list addition.

The golem snapshot's `GolemConfig`, `GolemEventHandler`, `GolemModifierRoller`, `InfernalMobsAccess`, mod metadata, README, license, and hosted workflow were inspected. The default branch of that repository contains only its initial README; the implementation is on the pinned isolated branch.

## Actual Unyielding input status

Uploaded server logs named `debug(3).log` and `latest(5).log`, inspected on 2026-11-30, corroborate installed version labels **Infernal Mobs 1.21.1.3NF**, **Infernal Iron Golems 1.0.0**, and **Sophisticated Backpacks 3.26.21.2249**. Version-label matching strengthens the source comparison, but does not establish binary hashes, the effective configuration, or worn-backpack transaction compatibility. No raw log, player information, or private path is included here.

The supplied archive **Cobblemon Unyielding-1.0.14.zip** was inspected selectively on 2026-11-30. Its manifest declares Minecraft 1.21.1, NeoForge 21.1.249, and 389 listed mod files. Its SHA-256 is `e8ca8063be848a7e7658eb7bc8cd0dc08da06cf5b8e33f7fe7e3ddac23f5e0a0` (315,700,449 bytes). This is an archived pack export; it is not automatically the current server's effective configuration.

| Archived input | SHA-256 | Relevant observation |
| --- | --- | --- |
| `overrides/config/infernalmobs.cfg` | `b68516abd3c485646ef7dc9a956400bc6408e9cccbc4fefb32e3b789cceb1c48` | 15/7/7 rarity; all 28 traits enabled; golems forced; custom health map |
| `overrides/config/infernalirongolems-common.toml` | `80a8ac5dfcc738bf78b3d2d4d703167f09c4b0ace007a6e48b5465cdf49c48bb` | Enabled; **player-built golems excluded**; eight-trait golem deny list |
| `overrides/config/openpartiesandclaims-server.toml` | `b1533dee52c09d8030f8dcc7289a3e664e8bb6b081637f0ff22506eb329134ea` | Existing protection policy must be obeyed by direct effects |
| `overrides/config/sophisticatedbackpacks-server.toml` | `74d7a0e2576ae5ed1077ec26a507509b5e97720fe8959a5cb55b18346e81156c` | Configuration presence does not establish a transactional worn-backpack integration |

The archive contains no `saves`/`world` entries or `.mca` region files. Existing mob NBT could therefore not be inspected from it. It contains 57 legacy class-name permission entries: 26 known vanilla identity candidates and 31 unresolved modded classes. Their settings are preserved in the source snapshot rather than silently omitted.

[`unyielding-1.0.14-source.json`](../src/main/resources/presets/unyielding-1.0.14-source.json) records the sanitized configuration intent, source hashes, unresolved mappings, and normalized component-free vanilla loot entries. [`unyielding-candidate.json`](../src/main/resources/presets/unyielding-candidate.json) is a runtime-format review candidate with automatic spawning disabled, current implemented abilities, explicit legacy gaps, and the archived vanilla settings. It is not an assertion of tested replacement parity.

Source-derived defaults and historical fixture configurations are not effective Unyielding rules. Cutover still requires all of the following, linked to their actual source and date:

1. Current `config/infernalmobs.cfg` and `config/infernalirongolems-common.toml`.
2. Exact installed legacy JAR hashes and relevant companion versions.
3. Entity registry and resolved class-name mappings from the actual loaded pack.
4. Relevant datapack, script, loot, spawn, health/armor, claim, and backpack overrides.
5. Redacted representative mob NBT from a copy of the world, including golems, ordinary `notInfernal` mobs, high-health elites, and unknown/custom trait examples if present.

Any missing input is a recorded compatibility gap. An editable reference preset may be offered for review, but must not be presented as an inspected export of the live server. No player data, world files, credentials, or third-party assets should be committed to this repository.

`ci/inspect_legacy.py` is a read-only offline audit for explicitly supplied copied configs and entity exports. It reads JSON `infernalmobs.cfg`, TOML golem config, and selected JSON or big-endian NBT entity exports. It reports only rule summaries, counts, unresolved mappings, and hashes. It never scans a live instance or writes a migration. It omits player names, UUIDs, coordinates, raw inventory/components, and private file paths. Run its tests in hosted CI; no local Minecraft or Java build is required by the audit itself.

## Optional Open Parties and Claims interface

Current supplied server logs identify **open-parties-and-claims-neoforge-1.21.1-0.33.0.jar**. The 0.33.0 shared API source was pinned at [`258aa698197792a6894f50b2043d5f94521a468b`](https://github.com/thexaero/open-parties-and-claims/tree/258aa698197792a6894f50b2043d5f94521a468b). Its public `OpenPACServerAPI.get(server).getChunkProtection()` entry point provides `onEntityInteraction(...)` and `onItemPickup(...)`; a true result means protection denies the operation. `CommonEvents.onLivingHurt` demonstrates the owner/direct-source argument order. Stellar's optional adapter calls those public interfaces without copying implementation code or requiring OPAC in standalone installations.

The official [NeoForge 1.21.1 / 0.33.0 release](https://modrinth.com/mod/open-parties-and-claims/version/yWmXD7GW) identifies Modrinth version `yWmXD7GW`, project `gF3BGWvG`, and Maven coordinate `maven.modrinth:gF3BGWvG:yWmXD7GW`. The [CurseForge release](https://www.curseforge.com/minecraft/mc-mods/open-parties-and-claims/files/9221991) is file `9221991`, project `636608`. A hosted integration fixture can retrieve the official dependency rather than redistribute a private pack JAR. Source review of the API must remain distinct from a completed hosted claims test.

## Legacy hosted evidence retained as historical only

The observed legacy run has two unexpired artifacts:

| Artifact | GitHub artifact id | Scope |
| --- | --- | --- |
| `infernalirongolems-jar` | `11683802801` | Historical addon binary |
| `test-logs` | `11683778748` | Historical dedicated-server and headless-client logs |

The legacy README states 48 passed checks on NeoForge 21.1.209 and a JAR SHA-256 of `33a346ba7a0428ceaab1aa60e6c2d86095bd102b21f519ed31e4dc18bd31ba37`. Those statements were read from the pinned README; they are not an independently rehashed artifact or current test result. The workflow does not capture UI/miniboss screenshots. No completed legacy job was rerun for this investigation.

## Original implementation and assets

The [upstream license](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/blob/e5e029972df3e454652436d52c7fdeb082adcbea/license%20atomicstryker.txt) is a custom AtomicStryker license, not a blanket MIT grant. The golem patch declares MIT, copyright 2026 Cobblemon Unyielding. Neither legacy implementation is included or repackaged in Stellar Mobs. The sources are behavior references, and the replacement's code and UI graphics must be original.

Entity portraits should render locally available Minecraft/mod resources at runtime. They do not grant permission to extract and redistribute those textures. Screenshots must come from the stated hosted test build, with authorized installed resources, and retain their original captures and scenario metadata.
