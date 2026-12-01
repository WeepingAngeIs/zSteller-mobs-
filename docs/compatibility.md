# Compatibility, parity, and cutover

**Cutover is blocked until current Unyielding inputs and real replacement parity are verified. Keep both old JARs in the user's instances.** This repository is a standalone test candidate, not an instruction to replace a live installation.

This document records source-level requirements and known differences. See [source provenance](source-provenance.md) for pinned sources. Test reports must identify the exact Stellar commit, JAR SHA-256, NeoForge version, hosted run, and scenario. An upstream source review is not a runtime pass.

## Inspected Unyielding 1.0.14 intent

The archived pack overrides were inspected, with hashes recorded in the provenance document. Its most important custom golem settings differ from the generic addon defaults:

| Setting | Archived Unyielding 1.0.14 value |
| --- | --- |
| Golem addon enabled | true |
| Player-built golems eligible | **false** |
| `entitiesalwaysinfernal.IronGolem` | **true** |
| `entitybasehealth.IronGolem` | **150** |
| Golem deny list | Ghastly, Storm, Alchemist, Webber, Blastoff, Fiery, Choke, Gravity |
| Global rarity denominators | 15 → 7 → 7, nested |
| Global health factor / capped effect damage | 1 / 10 |
| Legacy traits enabled | All 28 |
| Dimension exclusions | None |
| Persistent-data exclusions | `affixes` |
| Anti-farm behavior | Disabled |

Zombie, Creeper, and Skeleton base-health entries are 30; Pillager is 15. The source snapshot preserves all 40 configured base-health entries, including 17 unresolved modded classes, and all 57 eligibility/forcing entries. The candidate preserves the 26 vanilla identity candidates and retains unresolved settings separately. Automatic spawning remains off. Current-server settings and saved entities still require verification before cutover.

The archived loot contains 14 elite, 17 ultra, and 16 infernal entries, all vanilla items with counts and no extra components. Their normalized entries are retained in the source snapshot. Legacy loot selection, random enchantment behavior, additional XP, and player-kill gating require hosted parity tests before the old loot system can be removed.

## Legacy rules that an import must preserve

| Legacy field / behavior | Verified reference semantics | Safe import requirement |
| --- | --- | --- |
| `eliteRarity` | Default denominator 15 | Preserve the actual configured denominator and its meaning; do not mistake it for percent. |
| `ultraRarity`, `infernoRarity` | Defaults 7 and 7, applied consecutively after the first qualifying roll | Preserve nested probabilities. The second probability is conditional on the first tier upgrade. |
| Trait count | Initial 2–4; each successful upgrade adds 3–4, maximum 12 before pool limits | The source comment says 2–5 but executable arithmetic yields 2–4. Record any replacement cap/difference. |
| `modsEnabled` | Keys such as `MM_Bulwark`; missing entries are not enabled by the reference load filter | Import only recognized configured keys. Show unsupported/custom keys explicitly. |
| `permittedentities` | Entity-name permission map | Resolve against the actual pack. A registry name is not interchangeable with a Java simple class name. |
| `entitiesalwaysinfernal` | Forced eligibility for permitted entities | Preserve explicit entries, subject to spawn/migration safety checks. |
| `useSimpleEntityClassNames` | Defaults true; otherwise the reference uses a registry path without its namespace | Require an unambiguous mapping. Missing/ambiguous entries block that import, rather than guessing. |
| `entitybasehealth`, `modHealthFactor` | Maximum health = configured/observed base health × original trait count × factor | Do not multiply already-buffed health during load or migration. Preserve current health and other mods' attributes separately. |
| `maxDamage` | Default 10 for particular legacy bonus/reflected-damage paths | It is not a global cap on every vanilla attack. A replacement global cap must be documented as different. |
| `dimensionIDBlackList` | Empty by default; full dimension ids | Preserve actual entries and reject invalid ids. |
| `entityTagBlackList` | Default persistent-data key `affixes` | Treat these as entity persistent NBT keys, not entity-type tags. Respect pack exclusions. |
| Loot lists | Separate elite/ultra/infernal stack lists; tier chosen from actual trait count | Preserve actual items/components and drop eligibility, or list loot parity as unavailable. Do not replace custom pack loot with generic gear silently. |
| Anti-farm settings | Config exposes `antiMobFarm`, interval, damage threshold | Disabled by zero/default values in the reviewed constructor path. Custom enabled behavior needs separate auditing and tests. |

General Infernal Mobs automatic eligibility is `LivingEntity` implementing `Enemy`; its class-allow check excludes `TamableAnimal`. The golem patch provides a separate path only for exact vanilla `minecraft:iron_golem`. These observations do not authorize enabling Pokémon, pets, players, villagers, or arbitrary modded neutral entities.

## Iron golem behavior

The pinned golem addon defaults to enabled and permits player-built golems. It inherits global eligibility, probabilities, health settings, dimension/persistent-tag exclusions, and loot from Infernal Mobs. Its own configuration is `config/infernalirongolems-common.toml`.

The default golem deny list is:

`Ghastly`, `Storm`, `Alchemist`, `Webber`, `Blastoff`, `Fiery`, `Choke`, `Gravity`.

That list filters the candidate pool before assignment and affects only new rolls. Existing modified golems retain their saved traits. The addon keeps vanilla golem AI; it does not make peaceful golems hostile. Changes to an editable replacement preset must preserve that separation and must not rewrite existing golems on a reload.

Legacy behavior has a bystander hazard: the innermost modifier can acquire a nearby player even if the golem is peaceful, and Alchemist/Ghastly independently select nearby players. The original golem deny list reduces damage/fire/block risks, although its permitted Quicksand can still slow a nearby bystander. A replacement should derive offensive effects from the real valid target or actual attacker and explicitly record this safety correction, rather than claiming bug-for-bug equivalence.

Source-only coverage is not enough for village compatibility. Test village-summoned, world-generation, player-built, command, spawn-egg, and spawner creation paths; village reputation/retaliation; villagers and bystanders; player kills versus environmental farm kills; and reloads of each already-processed state. The prior golem workflow explicitly did not cover all of those paths or the full pack.

## Legacy trait catalogue

The serialized id is shown exactly, including capitalization. This is a reference catalogue, not a declaration that all 28 traits are implemented in Stellar Mobs. The runtime modifier browser and final evidence must label native, deliberately changed, unavailable, and unknown/custom capabilities accurately.

| Saved id | Reference behavior | Particular parity concern |
| --- | --- | --- |
| `1UP` | One restoration at below 25% of recorded maximum health | Usage state and healing must not reset across a replacement reload. |
| `Alchemist` | Throws harmful splash potions at a nearby player on a six-second interval | Area effects, targeting, projectile budget, golem exclusion. |
| `Berserk` | Increased outgoing damage with self-damage; bonus damage capped | Damage recursion and cross-mod event order. |
| `Blastoff` | Launches a target vertically, fifteen-second interval | Motion packets, fall risk, golem exclusion. |
| `Bulwark` | Incoming damage reduction with a one-point minimum | Reduction stage and interactions with armor/absorption. |
| `Choke` | Drains a steady visible target's air; hitting back restores some air | Target release, disconnect cleanup, golem exclusion. |
| `Cloaking` | Temporary invisibility, ten-second ability interval | Existing effects and behavior on trait disable. |
| `Darkness` | Blindness on attacker/victim | Only valid combat participants; effect duration/stage. |
| `Ender` | Teleports on being hit, cancels that damage, counter-damages attacker | Safe location, recursion, claim protection, farm containment. |
| `Exhaust` | Adds food exhaustion during combat | Real players only; creative/spectator treatment. |
| `Fiery` | Clears own fire and ignites attacker/victim | Fire propagation, pet/villager exposure, golem exclusion. |
| `Ghastly` | Large fireball attacks, six-second interval | Block damage, original targeting/position quirk, bounded entities, golem exclusion. |
| `Gravity` | Target knockback, five-second interval | Safe motion, network behavior, golem exclusion. |
| `LifeSteal` | Heals the attacking mob based on damage | Heal from committed damage, not duplicate/preliminary events. |
| `Ninja` | Teleport/counterattack with cosmetic explosion | Cosmetic effect must not become a real destructive explosion. |
| `Poisonous` | Poison on attacker/victim | Existing effect and damage-source semantics. |
| `Quicksand` | Repeated short slowness on visible steady target | Do not target neutral bystanders merely because they are close. |
| `Regen` | Periodic healing, suppressed while burning | Work budget; max-health clamp; disable and reload behavior. |
| `Rust` | Extra equipment durability damage | Custom components, exact hand/armor rules, break events. |
| `Sapper` | Hunger on attacker/victim | Reference contains a poison-effect guard; do not confuse that implementation detail with intended design. |
| `Sprint` | Alternates enhanced movement on a five-second cadence | Bound movement and preserve other attribute modifiers. |
| `Sticky` | Removes one selected main-hand item into an ordinary delayed-pickup drop | **Intentionally replaced by Disarm**, moving the exact attacking-hand stack safely. |
| `Storm` | Real lightning at an exposed target, twenty-five-second interval | Villager conversion, fire, world damage, golem exclusion. |
| `Unyielding` | Prevents damage knockback | Effect removal must restore only Stellar's own changes. |
| `Vengeance` | Reflects bounded damage to attacker | Recursion/double events and owner-protected drops. |
| `Weakness` | Weakness on attacker/victim | Existing effects and eligibility. |
| `Webber` | Places a cobweb near the target, fifteen-second interval | Claims, griefing, block restoration, bounded world changes, golem exclusion. |
| `Wither` | Wither effect on attacker/victim | Damage-stage and effect cleanup. |

Legacy configuration normally addresses these as `MM_...` class names. One notable spelling difference is `MM_Lifesteal` versus the saved `LifeSteal` id. Unknown names cannot safely be discarded during migration.

Declared legacy incompatible pairs are Webber/Blastoff, Webber/Gravity, and Sticky/Storm. Entity exclusions declared by those trait classes include Creeper for 1UP, Berserk, LifeSteal, and Sticky, and Spider for Cloaking. The old selection code has questionable direction/order checks; symmetric intended exclusions are a documented correction, not proof of identical probability distribution.

The editable candidate preserves the explicit Creeper exclusions, mapping Sticky deliberately to Disarm, and the exact vanilla Spider exclusion for Cloaking. These derive from pinned trait-class declarations, not fields in the archived configuration. Legacy selection calls `entity.getClass().isAssignableFrom(blockedClass)`, the reverse of a general subtype exclusion. Extending the Spider rule to CaveSpider or modded spider subclasses would change that matching behavior, so no broader exclusion is inferred. The unavailable `one_up` deny entry remains represented for compatibility.

### Candidate differences that remain cutover gaps

The standalone catalogue explicitly labels unavailable legacy abilities. Several implemented effects are deliberately bounded alternatives: Storm uses a focused magic strike, Webber uses slowing without placing blocks, and Gravity uses slowing rather than the original knockback. Alchemist's configurable registry-potion selection and the new directional movement family are custom capabilities. These entries must not be counted as exact legacy parity merely because they have similar names.

The candidate's active-mob, effect, health, duration, and target limits are deliberate new performance/safety limits. A high-health source entry such as 500 multiplied by 12 traits can exceed the candidate's 2,048-health cap; report that limit and its effect. Trait fading must not recalculate original bonus health from the remaining active trait count.

### Claims integration

`ProtectionChecks` uses OPAC 0.33.0's documented public API and fails closed if that version/signature cannot be checked. Every splash victim needs an independent protection check in addition to the normal attack/target eligibility checks. It does not grant full-protection passes. The actor and source are retained so checks do not reduce an owned interaction to anonymous damage. FTB Chunks and Flan are recognized as unsupported protection providers and block direct effect application until an adapter is verified. This detection list does not establish compatibility with every possible claims mod; normal cancellable events and an extension event remain required.

OPAC source review and a successful compile are not the same as a claim-boundary runtime test. The hosted integration fixture uses an ordinary isolated dedicated server with real profile services. Minecraft's specialized GameTest server has a null profile cache, which OPAC 0.33.0 dereferences during startup; that observed harness limitation is not worked around in the production mod. The integration outcome must verify allowed and denied targets, multiple splash targets, and pickup rules using the official matching dependency and the exact Stellar JAR.

### Hosted fixture scope

The following evidence-mod tests are separate from the distributable mod. They have not been built or executed locally. Source presence is not a passing result; see [verification status](verification-status.md) for observed hosted outcomes and exact run/JAR identity.

| Fixture | Assertions prepared | Practical limit |
| --- | --- | --- |
| `EngineGameTests` movement cases | All five directions on a real stone floor; current-target restriction; chance, active-state and cooldown gates; ceiling and side obstruction; wiring through an accepted melee damage event | Server motion checks do not prove client animation, latency, or full-pack interactions. |
| `EngineGameTests` potion cases | Real registry discovery of poison, regeneration, and an evidence-only registered potion; rejection of empty/missing/unsupported instant-effect entries and invalid weights; actual harmful/beneficial application with target/duration/amplifier caps | The synthetic modded potion establishes the supported API shape, not compatibility with every pack potion. |
| `EngineGameTests` assignment/persistence case | Admin assignment rejects every pair of directional traits; corrupt duplicate/multiple-direction NBT normalizes deterministically; rejected assignment leaves a mob unmodified | This is Stellar-state validation, not migration of an actual saved Unyielding mob. |
| `EngineGameTests` fading cases | Actual committed hits; one trait per successful hit; success can chain; the same event cannot roll again after healing; distinct same-tick hits with equal final health remain distinct; max-health bonus remains fixed; failure sets 600 ticks; ticks and rejected/environmental damage do not roll | The full 600-tick boundary is also a pure-rule test; the server fixture checks the persisted deadline and immediate suppression. |
| `SpawnGameTests` | Actual finalize/join events; once-only spawn decisions; forced golem eligibility, base health 150 and eight denials; player-created exclusion and explicit new-spawn opt-in; no automatic enrollment of unowned NBT; 24 seeded directional-exclusion rolls; legacy markers remain untouched | This is a synthetic event/NBT fixture, not every village, spawner, command, full-pack or copied-world creation path. |
| `ProtectionGameTests` optional OPAC case | Public API creates a synthetic protected chunk; direct attacks and item-pickup checks distinguish protected/unclaimed sides; an actual potion splash excludes a protected victim across the boundary | Requires the official matching OPAC fixture. It does not establish full-pack policy, owner-drop recovery, or a durable Disarm drop implementation. |

`ProtectionGameTests` prints `NOT_EXECUTED` when the optional dependency is absent. That baseline result must never be counted as claims coverage. The dedicated OPAC run must require the dependency and the `STELLAR_OPAC_CLAIM_TEST: EXECUTED_PASS` marker after all assertions. The fixture creates only synthetic hosted-world claims, refuses to replace a pre-existing claim, and removes its claim and entities before returning.

## Existing mob saves and migration

Known legacy persistent fields are `NeoForgeData.InfernalMobsMod` and `NeoForgeData.infernalMaxHealth`. `InfernalMobsMod` contains space-separated trait ids, or the exact marker `notInfernal`. The legacy maximum-health field protects against repeated health multiplication on restore.

A safe migration must be explicit, versioned, and reversible from a backup. Inspect a copied world's representative NBT first. Preserve entity UUID, type, position, AI/anger/owner state, equipment, current and maximum health, loot-related data, and all unrelated persistent fields. Record the original trait list and original source identity alongside the migration outcome.

Do not automatically migrate the following:

- Mobs already owned by either legacy mod while both systems are present.
- `notInfernal` mobs, which must not receive a new automatic roll.
- Unknown/custom trait ids, missing fields, malformed health, or an ambiguous entity mapping.
- Saved mobs that have no legacy marker. Absence is not permission to modify a pre-existing entity.
- Mobs with an active companion-system exclusion or unexplained attribute state.

The old golem addon rolled previously unmarked existing golems on load. The current owner's instruction explicitly supersedes that behavior. Loading an old world must not silently perform that roll in Stellar Mobs.

Legacy code does not serialize every modifier's internal cooldown/one-use state. Migrating a trait name alone cannot establish parity of its transient state. Such cases need an explicitly documented policy, a safe retained legacy state, or a blocked migration; never report them as lossless automatically.

## Disarm safety and compatibility gates

The requested fallback order is exact attacking-hand stack → eligible player inventory → verified worn-backpack API → durable protected recovery/drop. If a reliable transaction cannot be established, the safe result is to leave the item in hand.

Generic inventory capabilities do not prove that a container is a worn backpack or that an insert obeys its owner/rules. Until its actual installed version and supported API are checked, a backpack is unsupported. A visible floating entity alone is not durable recovery: it may unload, be removed, or be lost while saving. Protection must cover environmental damage, liquids, the void, owner rules, persistence, and a successful one-time pickup. All item components and counts must survive unchanged.

Required evidence covers: full and partial capacity; exact main/offhand origin; unsupported backpack; concurrent/repeated hit delivery; rollback and retry; logout; reload; save/recovery failure; lava/liquid/void; non-owner pickup; and pending-cap exhaustion without deleting contents. Where only a pure-logic harness was tested, say so and retain the Minecraft adapter gap. Never represent a synthetic fixture as a populated live-player scenario.

## Fading semantics

Fading applies server-side to committed eligible damage hits when the mob is strictly below 30% health. One eligible hit may roll once. A 25% successful roll disables one random currently active trait and keeps the next eligible hit immediately eligible. A failed roll blocks further rolls for 30 seconds. Ticks, duplicate event delivery, zero damage, and multiple callbacks for one hit must not provide extra rolls. Disabled icons are gray, and already-disabled traits are not candidates. Healing/reload behavior must be explicit and tested.

## Cutover checklist

1. Capture and validate actual Unyielding inputs and resolve every unknown mapping/capability.
2. Compare effective legacy and replacement presets; preserve intended global, entity, loot, and golem behavior.
3. Pass hosted dedicated-server, persistence, and full-stack Disarm scenarios on the exact target version.
4. Capture real hosted UI/HUD evidence at multiple GUI scales; retain originals and identify the tested JAR/run.
5. Exercise copied-world migration with audit output and rollback; prove no automatic changes to unrelated/existing mobs.
6. Document deliberate differences and remaining gaps. Only a later explicit owner-approved cutover may remove the legacy JARs.

Anya explicitly authorized source/workflow publication only to `codex/stellar-mobs-20261130` in the supplied public repository, and the free hosted build/evidence artifacts. No local build, live or TEST installation, default-branch merge, release, other publication, repository visibility change, or legacy-JAR removal is authorized by completing this checklist in documentation.
