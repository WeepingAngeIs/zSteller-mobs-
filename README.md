# Stellar Mobs

An original standalone Minecraft **1.21.1 / NeoForge 21.1.249 / Java 21** miniboss mod for Anya's Unyielding project. The repository spelling `zSteller-mobs-` is intentional.

## Current status

The current **test.6** candidate passed the focused **compact editor, wrapped help, world visibility and native Apply/Reload** check in existing [run 46947059970](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46947059970), exact source `c1ba3de937723a314a0590b353859cceafbe6fc1`. [The packaged JAR](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46947059970/artifacts/15642521686) is `stellar-mobs-0.1.0-test.6.jar`, **142,264 bytes**, SHA-256 `bf400b09b5dd3df602b4a335daa78adbc88dc5fddf6acb5275b1ff9e8e27d35c`. Seventeen original rendered frames, 30 server observations and 14 world-strip comparisons passed at GUI scales 2 and 4, including op-level-2 saves, immediate Reload and non-op denials. The [evidence report](docs/editor-world-visibility.md) records exact artifacts, observed limits and the stale queued suite superseded by the successful run; no retry was issued. Production changes are confined to editor presentation and version metadata; all gameplay, network, config, Store It, persistence, HUD and asset entries remain byte-identical to test.4. Prior successful gameplay evidence is retained, not rerun or relabeled. Full replacement parity and cutover remain blocked.

The retained **test.4** candidate passed the narrow native **Store It worn-backpack transfer and reload** check in [run 46867854508](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46867854508), source `d4d997b595397fa78e60774780c349df4d2c43cc`. It preserves native protected-slot preferences, refuses a full bag, and transfers one complete plain vanilla item stack through Store It’s public transaction API. Three real client attacks, 28 server observations, five original frames and a normal new-server-JVM reload passed. **Weapons/tools, enchanted or modded items and offhand fallback remain refused; protected drops remain disabled.** The [exact candidate, dependency pins, native API review and limits](docs/store-it-worn-fallback.md) distinguish this narrow pass from retained test.3 evidence. The old loaded-bag and 1UP checks were not rerun.

The unchanged **test.4** also passed the [ineligible worn-backpack identity check](docs/store-it-ineligible-worn.md) in [run 46934898623](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46934898623), fixture commit `80f565e843fb858c9f8954e180fb88ea6a659710`: two real client attacks and native backpack-key refusals across normal server reload, 32 passing server observations and four original frames. Two deliberately conflicting bag IDs caused safe refusal despite 26 free bag slots; the exact hand stack, both bags and all contents stayed unchanged. Production was not rebuilt, and passing full-bag/transfer, loaded-bag, 1UP and editor checks were not repeated.

The retained **test.3** candidate passed focused opt-in 1UP recovery, persistent usage/fade, real editor/HUD and server-restart checks in [run 46853413554](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46853413554). The [six-trait review](docs/legacy-traits-one-up.md) records source behavior, five remaining unavailable traits, exact companion-input provenance, blockers and hosted status. The separate [Store It conservation check](docs/store-it-conservation.md) passed on the same exact JAR in [run 46858630743](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46858630743): actual native backpack contents, real client attacks, full-inventory refusal, normal logout/restart and retry. Its combined evidence retains the already passed first transfer instead of repeating it. Test.2 remains the retained regression baseline below; no prior pass is relabeled as a new candidate pass.

**The focused Apply → Reload correction passed hosted real-client/dedicated-server checks in both standalone and OPAC 0.33.0 profiles.** The original test.1 JAR reproduced a silent rapid-Apply request loss; its paced save already passed. Corrected `stellar-mobs-0.1.0-test.2.jar` (**131,967 bytes**, SHA-256 `ac18b3a21bd16e5c75e120bacc0143d8cdeee96e016779fc60dfcdc2f45626a1`) passed rapid Apply, immediate Reload, persisted readback, fresh normal spawning without restart and non-op denials in [run 46811157201](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46811157201), source [`deaf09de74e8d03ebca263518fb8d08c3aa5b272`](https://github.com/WeepingAngeIs/zSteller-mobs-/commit/deaf09de74e8d03ebca263518fb8d08c3aa5b272). [Download the exact corrected test JAR](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46811157201/artifacts/15571366234). See the [focused report](docs/editor-apply-reload.md) for baseline proof, original screenshots and limits of the TEST comparison. Full replacement parity and cutover remain blocked.

### Natural-spawn and restart evidence

The same exact **test.2** JAR also passed the focused **real natural-spawn and normal process-restart checks** in [run 46838536818](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46838536818), fixture `cf8c25b9e770bde542500585eb370815dc968495`, with a previously green published-Infernal coexistence profile retained from [job 143304612756](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46836040555/job/143304612756). The retained evidence covers 98 actual natural spawns, three separate-process restarts and 14 original client frames. Rules, existing controls, health/attributes, traits, faded state and deadline persisted. Apply/Reload was not repeated and production code did not change. The [lifecycle report](docs/natural-spawn-restart.md) separates logs from screenshots, records two corrected harness failures, and explains why the official legacy binary does not prove byte identity with the installed Unyielding copy or private golem compatibility.

### Original broader test.1 evidence

Run [46576709888](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46576709888) passed the original build, seven source-audit checks, 28 Java unit checks, 28 required GameTest methods, the separate exact-version OPAC scenario and 18 original client captures. One GameTest method is the OPAC-absent wrapper; actual claims coverage comes from the separate ordinary-server scenario. These earlier results are retained and were not rerun or counted as new test.2 passes.

The original tested commit is [`f73eef6be87abcad336e8b8515c2e21e64c9f791`](https://github.com/WeepingAngeIs/zSteller-mobs-/commit/f73eef6be87abcad336e8b8515c2e21e64c9f791), on the approved isolated branch `codex/stellar-mobs-20261130`. The [original test JAR](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46576709888/artifacts/15453590907) is `stellar-mobs-0.1.0-test.1.jar` (**131,877 bytes**), SHA-256 `924cb0ea761e2e8b2329052a7b187e6ea135f4fd91b1fa58b93576fe494dc9ad`. The [original evidence bundle](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46576709888/artifacts/15453675574) keeps headless logs separate from the real client screenshots. See [original verification status](docs/verification-status.md) for exact scope, image review and remaining gates.

Keep Infernal Mobs and Infernal Iron Golems in the user's instances. The candidate automatically blocks new assignment when either legacy mod is loaded and leaves legacy saved entities untouched. Automatic Stellar assignment starts disabled. Nothing in this repository installs, merges, releases, or deploys the mod.

## What the candidate contains

- A server-authorized admin editor, configurable **K** key, actual entity portraits, search, bounded pages, and fixed controls.
- Editable world preset with global and per-entity chances, health/damage/speed/armor, trait allow/deny, activation chance, cooldown, weights, and bounded effects.
- One focused animated pink/candy/floral/elemental HUD with original four-frame white-outlined pixel icons, gray disabled traits, animation controls, and optional readable detail.
- Strictly below 30% health: each accepted eligible hit rolls 25% to disable one random active trait. A success permits the next hit; a failure starts 600 server ticks of cooldown. Event replay is not another hit.
- **Yoink**, **Blast Off**, **Push**, **Leftward**, and **Rightward** form an exclusive movement family. One is allowed per mob across assignment, spawn selection, and saved-state normalization. Left/right are viewed from the mob toward the target. Grounded paths and obstructions are checked; only the current eligible target can move.
- **Alchemist** chooses validated actual registered potions, including supported installed-mod entries, then applies bounded noncollectible splashes. Poison and regeneration are examples in the registry, not the production pool's hard-coded contents. Unknown instant callbacks are excluded until verified. Its HUD icon is a potion symbol.
- **Disarm** relocates the exact verified attacking-hand stack to an eligible ordinary inventory slot. If ordinary inventory is full, the [exact Store It adapter](docs/store-it-worn-fallback.md) can move an eligible plain vanilla main-hand item into one native worn bag, respecting its protected slots. All other worn-backpack and durable-drop paths leave the item in hand. The generic vanilla attack hook is disabled with Better Combat until the hand integration is verified; the service can handle either explicitly verified hand.
- Original bounded implementations of additional legacy-style traits; unsupported and deliberately changed behavior is visible in the editor and [compatibility report](docs/compatibility.md).
- Archived source loot tables, component-preserving stack parsing, bounded trait-count rewards, and separate XP handling. Legacy random-enchantment augmentation is not implemented; supplied enchantment components are preserved.
- OPAC 0.33.0 public-API checks and a cancellable effect-target event. One hosted ordinary-server claim-boundary scenario passed 26 assertions across eight checks; full-pack policies remain unverified.

## Preset provenance and migration

The archived **Cobblemon Unyielding 1.0.14** overrides were inspected. They specify nested rarity denominators **15 / 7 / 7**, health factor **1**, effect-damage cap **10**, forced iron-golem eligibility, **150** golem base health, **no player-built golems**, and an eight-trait golem deny list. The shipped source snapshot records hashes and unresolved class-name mappings.

The preset file is `world/serverconfig/stellarmobs.json` when the mod is eventually run in an authorized environment. New spawn/stat settings affect future assignments; trait tuning and safety limits take effect live. Explicit `/stellar assign` is the only provided way to change an already-existing unowned entity. A preset reload does not reroll old mobs.

Modded class settings that cannot be mapped unambiguously remain unresolved. Automatic assignment does not silently apply those source class entries. No automatic legacy-save migration is enabled. No world/entity save sample was present in the inspected archive. See [source provenance](docs/source-provenance.md), [compatibility and cutover](docs/compatibility.md), and the read-only `ci/inspect_legacy.py` audit utility.

## Hosted evidence workflow

The workflow runs on isolated `codex/stellar-mobs-*` branches, on standard free hosted `ubuntu-24.04` runners. Only `codex/stellar-mobs-20261130` was used and authorized for this task. The retained run completed these stages:

1. Generate an original empty GameTest template, compile the production JAR, and run pure-logic/source-audit checks.
2. Load that packaged JAR with a separate evidence-only mod in real dedicated-server GameTests.
3. Run one ordinary dedicated-server claim-boundary scenario with the official OPAC 0.33.0 fixture and real profile services.
4. Run a separate real Minecraft client/server visual demonstration under Xvfb, including actual server-triggered fades and editor GUI scales 2, 3, and 4.
5. Verify the actual loaded production JAR hash in the headless and visual runs and collect original PNGs, scenario metadata, test reports and logs in `stellar-mobs-evidence-<commit>`.
6. Retain the exact production binary in `stellar-mobs-test-jar-<commit>`.

The evidence mod and its synthetic potion fixtures are excluded from the deliverable JAR. Headless tests have logs and no screenshots; visual demonstrations carry their own scenario scope. No user worlds, player data, credentials, or private dependency assets belong in the evidence artifacts.

## Admin commands

- `/stellar editor` — request the server-authorized editor; permission level 2 required.
- `/stellar status` — show automatic-assignment, legacy coexistence and protection-adapter status.
- `/stellar assign <targets> <comma-separated trait ids>` — explicit assignment, with compatibility checks and legacy ownership refusal.

These are documentation for the candidate. This task has not installed or run it on any user instance.
