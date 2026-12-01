# Stellar Mobs

An original standalone Minecraft **1.21.1 / NeoForge 21.1.249 / Java 21** miniboss mod for Anya's Unyielding project. The repository spelling `zSteller-mobs-` is intentional.

## Current status

**Hosted verification is in progress on the approved isolated branch.** Anya explicitly approved public source publication only to `codex/stellar-mobs-20261130`, following the initial approval block. The first hosted run is [46569515608](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46569515608). No successful build, tested JAR, or screenshots are claimed until the hosted evidence is inspected. This is not a cutover-ready replacement. See [verification status](docs/verification-status.md).

Keep Infernal Mobs and Infernal Iron Golems in the user's instances. The candidate automatically blocks new assignment when either legacy mod is loaded and leaves legacy saved entities untouched. Automatic Stellar assignment starts disabled. Nothing in this repository installs, merges, releases, or deploys the mod.

## What the candidate contains

- A server-authorized admin editor, configurable **K** key, actual entity portraits, search, bounded pages, and fixed controls.
- Editable world preset with global and per-entity chances, health/damage/speed/armor, trait allow/deny, activation chance, cooldown, weights, and bounded effects.
- One focused animated pink/candy/floral/elemental HUD with original four-frame white-outlined pixel icons, gray disabled traits, animation controls, and optional readable detail.
- Strictly below 30% health: each accepted eligible hit rolls 25% to disable one random active trait. A success permits the next hit; a failure starts 600 server ticks of cooldown. Event replay is not another hit.
- **Yoink**, **Blast Off**, **Push**, **Leftward**, and **Rightward** form an exclusive movement family. One is allowed per mob across assignment, spawn selection, and saved-state normalization. Left/right are viewed from the mob toward the target. Grounded paths and obstructions are checked; only the current eligible target can move.
- **Alchemist** chooses validated actual registered potions, including supported installed-mod entries, then applies bounded noncollectible splashes. Poison and regeneration are examples in the registry, not the production pool's hard-coded contents. Unknown instant callbacks are excluded until verified. Its HUD icon is a potion symbol.
- **Disarm** relocates the exact verified attacking-hand stack to an eligible ordinary inventory slot. Unsupported worn-backpack and durable-drop transactions leave the item in hand. The generic vanilla attack hook is disabled with Better Combat until the hand integration is verified; the service can handle either explicitly verified hand.
- Original bounded implementations of additional legacy-style traits; unsupported and deliberately changed behavior is visible in the editor and [compatibility report](docs/compatibility.md).
- Archived source loot tables, component-preserving stack parsing, bounded trait-count rewards, and separate XP handling. Exact random-enchantment parity remains under review.
- Optional OPAC 0.33.0 public-API checks and a cancellable effect-target event. Source review does not substitute for the planned hosted claim-boundary test.

## Preset provenance and migration

The archived **Cobblemon Unyielding 1.0.14** overrides were inspected. They specify nested rarity denominators **15 / 7 / 7**, health factor **1**, effect-damage cap **10**, forced iron-golem eligibility, **150** golem base health, **no player-built golems**, and an eight-trait golem deny list. The shipped source snapshot records hashes and unresolved class-name mappings.

The preset file is `world/serverconfig/stellarmobs.json` when the mod is eventually run in an authorized environment. New spawn/stat settings affect future assignments; trait tuning and safety limits take effect live. Explicit `/stellar assign` is the only provided way to change an already-existing unowned entity. A preset reload does not reroll old mobs.

Modded class settings that cannot be mapped unambiguously remain unresolved. Automatic assignment does not silently apply those source class entries. No automatic legacy-save migration is enabled. No world/entity save sample was present in the inspected archive. See [source provenance](docs/source-provenance.md), [compatibility and cutover](docs/compatibility.md), and the read-only `ci/inspect_legacy.py` audit utility.

## Hosted evidence workflow

The workflow runs only on the isolated `codex/stellar-mobs-*` branches, on standard free hosted `ubuntu-24.04` runners. It is configured to:

1. Generate an original empty GameTest template, compile the production JAR, and run pure-logic/source-audit checks.
2. Load that packaged JAR with a separate evidence-only mod in real dedicated-server GameTests.
3. Repeat the compatibility scenarios with the official OPAC 0.33.0 fixture.
4. Run a separate real Minecraft client/server visual demonstration under Xvfb, including actual server-triggered fades and editor GUI scales 2, 3, and 4.
5. Verify the actual loaded production JAR hash in the headless and visual runs and collect original PNGs, scenario metadata, test reports and logs in `stellar-mobs-evidence-<commit>`.
6. Retain the exact production binary in `stellar-mobs-test-jar-<commit>`.

The evidence mod and its synthetic potion fixtures are excluded from the deliverable JAR. Headless tests have logs and no screenshots; visual demonstrations carry their own scenario scope. No user worlds, player data, credentials, or private dependency assets belong in the evidence artifacts.

## Admin commands

- `/stellar editor` — request the server-authorized editor; permission level 2 required.
- `/stellar status` — show automatic-assignment, legacy coexistence and protection-adapter status.
- `/stellar assign <targets> <comma-separated trait ids>` — explicit assignment, with compatibility checks and legacy ownership refusal.

These are documentation for the candidate. This task has not installed or run it on any user instance.
