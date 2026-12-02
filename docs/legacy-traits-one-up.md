# Six-trait review and opt-in 1UP candidate

## Status and provenance

This continuation targets Minecraft 1.21.1, NeoForge 21.1.249 and Java 21. Its regression baseline is the exact **test.2** JAR from [run 46811157201](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46811157201), SHA-256 `ac18b3a21bd16e5c75e120bacc0143d8cdeee96e016779fc60dfcdc2f45626a1`, 131,967 bytes. The new original implementation is **0.1.0-test.3**. Hosted execution is pending at preparation; this is not yet a pass report.

The six previously unavailable traits were reviewed against the already authorized public [Infernal Mobs snapshot](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/tree/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs), commit `e5e029972df3e454652436d52c7fdeb082adcbea`, source-declared 1.21.1.3NF. That establishes reference behavior, not installed binary identity or effective current Unyielding rules. Its custom license is recorded in [source provenance](source-provenance.md). No upstream code or assets are copied into this candidate.

| Trait and pinned source | Observed reference behavior | Decision and remaining gap |
| --- | --- | --- |
| [1UP](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/blob/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs/src/main/java/atomicstryker/infernalmobs/common/mods/MM_1UP.java) | Server update checks health strictly below one quarter of recorded maximum and a one-use boolean, then restores buffered health. Creepers are excluded. | Original opt-in recovery is the safest independent addition: no inventory transaction, target movement, air ownership, terrain edit or projectile. Usage and fade state must persist. |
| [Choke](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/blob/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs/src/main/java/atomicstryker/infernalmobs/common/mods/MM_Choke.java) | A steady visible target loses air. Hitting back adds 60 air, bounded to its maximum. Reset uses a sentinel and custom player synchronization. | Unavailable: air ownership/release, underwater behavior, multiple casters, fade, target changes and logout cleanup need verification. Setting a negative air value alone would not establish these rules. |
| [Ender](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/blob/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs/src/main/java/atomicstryker/infernalmobs/common/mods/MM_Ender.java) | Successful on-hit teleport leads to capped counter-damage and original-hit cancellation, with a 15-second wall-clock interval. | Unavailable: safe destinations, unloaded chunks, claims, farm boundaries and recursion must be verified before canceling damage. |
| [Ghastly](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/blob/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs/src/main/java/atomicstryker/infernalmobs/common/mods/MM_Ghastly.java) | A steady target gates a six-second check, but the victim is a nearby player. A power-one fireball is created; a position adjustment applies to the mob where a projectile offset would normally be expected. | Unavailable: incidental target/position quirks are not adopted. Current-target restrictions, projectile ownership, world damage, protection and entity budgets need a verified original implementation. |
| [Ninja](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/blob/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs/src/main/java/atomicstryker/infernalmobs/common/mods/MM_Ninja.java) | Teleport/counter-damage and original-hit cancellation at a 15-second interval. Departure explosion is sound/particles. | Unavailable: shared teleport/protection/recursion gaps. Cosmetic departure must not become a destructive explosion. |
| [Rust](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/blob/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs/src/main/java/atomicstryker/infernalmobs/common/mods/MM_Rust.java) | Direct non-creative player attacks incur four extra selected-main-hand durability damage; attacks against players also add armor wear through damage/break APIs. | Unavailable: exact attacking hand, component-bearing equipment and break semantics require verified companion inputs. Vanilla equipment tests cannot establish Store It conservation. |

The [base modifier](https://github.com/AtomicStryker/atomicstrykers-minecraft-mods/blob/e5e029972df3e454652436d52c7fdeb082adcbea/InfernalMobs/src/main/java/atomicstryker/infernalmobs/common/MobModifier.java) maintains buffered health with distinct initialization paths. The referenced 1UP boolean is not a portable migration record. Legacy entities remain legacy-owned; Stellar does not guess whether they already used their recovery.

## Original 1UP contract

- **Available but disabled by default.** Enabling the new trait requires an administrator's explicit choice. Both packaged Unyielding presets, existing settings, the Creeper deny entry, ordinary entities and legacy ownership guards remain intact.
- A living server mob can attempt recovery only **strictly below 25%** of its current maximum health and below the recovery ceiling. The ceiling is the lower of its actual maximum and the configured health cap, so recovery never lowers already higher health.
- Existing chance, cooldown, selection weight, entity allow/deny and shared per-level effect budget apply. A failed chance observes its retry cooldown. The editor omits range/strength for this self-recovery mechanic.
- Activation saves `oneUpSpent=true` and makes the trait inactive **before** the cancellable healing hook. Cancellation or a partial heal consumes the charge; re-entry cannot grant another use. An amplified healing event cannot exceed the activation's ceiling. Dead/removed mobs do not revive.
- Spending and hit-triggered fading gray the matching original heart/arrow icon. Optional readable detail says “inactive”; the normal focused bar adds no trait-name text. Fading an unused charge prevents recovery on later ticks and after loading.
- Usage persists through normal saves. Removing/reassigning a trait keeps spent history. An old or malformed unsupported `one_up` entry without the new typed usage marker never arms on load. No automatic legacy migration is introduced.

This is a bounded replacement contract, not exact legacy cached-health, timing, sound or reload parity. Re-enabling the global capability does not revive a spent/faded charge. Explicit administrator assignment can replace ordinary trait state as before, but cannot mint another spent 1UP charge on that saved entity.

## Focused hosted coverage

The `[one-up]` workflow selects only this new scope. It skips the previous broad, editor and lifecycle jobs. Standard `ubuntu-24.04` GitHub-hosted runners build the production JAR and compare every entry against the exact retained test.2 artifact. Only reviewed 1UP state/engine/catalogue, editor/HUD/icon and version changes are permitted. Network, config persistence, Disarm, protection, directional and potion classes and both presets must remain byte-identical.

Eight **headless GameTests** cover opt-in/denials, strict threshold/single-use/re-entry, chance/cooldown/disable, budget/health clamp, healing cancellation/death/removal, state serialization/reassignment, accepted-damage fade and the production assignment-pool entry. Their direct adapter inputs are not natural-spawn, human-play or screenshot evidence.

A separate **real client and disposable dedicated server** observes normal entity ticks, a real accepted damage event, normal save/shutdown and a new server JVM. Assignment, health and random seed are controlled fixture preparation. Spent, unused-faded and still-unused entities plus an ordinary control are retained. The next process verifies exact saved UUID/state/health/config and exercises the remaining unused charge. This scenario never calls the production tick method directly.

Original framebuffer captures cover four active animation frames, spent/faded gray icons, GUI scales 2/3/4, actual K → Traits → search input and actual Off/Reduced visual-option widgets. Apply/Reload is not repeated. Each frame records candidate hash, commit/run/attempt, process identity, server state, production HUD data and its original PNG checksum. Generated world/player files and dependency binaries are excluded from uploaded evidence.

Prior green evidence is retained for its exact tested candidate: [test.2 editor](editor-apply-reload.md), [test.2 natural rules/restart and published legacy coexistence](natural-spawn-restart.md), and [historical broad test.1 checks](verification-status.md). These are not newly executed test.3 passes.

## Exact-input and cutover gaps

No complete approved **Store It / Anya Storage** binary provenance and dependency set was recovered for this fixture. A version label or different historical artifact cannot substitute for the matching filename, hash, run/source and runtime-use authorization. Store It item conservation is **not tested** here.

A verified worn-backpack insertion API and durable protected-drop recovery journal are still unavailable. Disarm continues to leave the exact stack in hand when eligible ordinary inventory space is unavailable. Existing inventory and safe-in-hand passes are reused; they do not prove backpack insertion or protected drops. Those paths still need owner/capacity rules, environmental/void safety, logout/restart, retry/rollback and bounded pending-content storage.

An exact approved **Better Combat** binary plus complete dependency pins is unavailable for this fixture. Automatic Disarm stays guarded when Better Combat is loaded. A version guess or a service-level offhand check cannot establish attacking-hand integration.

Five legacy traits remain unavailable; 1UP is opt-in and deliberately bounded. Effective current Unyielding rules, installed legacy hashes, private golem behavior and representative actual mob saves remain cutover requirements. No old-JAR removal, TEST/live change, install, merge or release is part of this check.
