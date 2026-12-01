# Loot preservation and remaining enchantment gap

## Source and scope

The editable candidate preset carries the **actual 47 SNBT strings** from
`overrides/config/infernalmobs.cfg` in `Cobblemon Unyielding-1.0.14.zip`:
14 elite entries, 17 ultra entries and 16 infernal entries. The archive hash and
config hash are recorded in `presets/unyielding-1.0.14-source.json`. The archive is
historical pack evidence, not proof of the current server's effective rules.
The raw archive, player information and third-party binaries are not bundled.

`loot.enabled`, `loot.bonusExperience`, and the three SNBT arrays `loot.elite`,
`loot.ultra`, `loot.infernal` remain editable in the server preset. Automatic
Stellar assignment is still disabled pending parity/cutover review.

## Original implementation

Stellar reward hooks apply only to an entity with a valid owned `MobState`.
An entity also carrying the old `InfernalMobsMod` state is excluded for explicit
migration review. Loot requires the real event's recently-player-hit flag.
Experience requires a non-null player credit. Canceled events and `doMobLoot=false`
are respected.

The original assigned trait list stays intact when traits fade. Its count selects
one pool: up to five traits is elite, six through ten is ultra, and more than ten
is infernal. The number of uniform random draws is `ceil(original count / 5)`,
capped at three. Each draw is a copy of one validated configured stack. Fading all
traits does not downgrade loot.

Additional items are appended to `LivingDropsEvent.getDrops()`. The handler does
not separately spawn those items, clear vanilla drops, modify held equipment, or
replace the loot table. Experience adds the configured bonus (source value 25) to
the existing event amount. Independent persistent payout flags prevent duplicate
event callbacks and survive entity serialization; cached `MobState.save()` cannot
erase them. These guards are for ordinary save/event behavior, not arbitrary
external world rollback or deliberate NBT editing.

SNBT is decoded with Minecraft's registry-aware item-stack codec. Valid count and
components are preserved. Unknown item or component IDs, malformed SNBT,
overstacked items and count outside 1–64 are omitted as complete entries. Entries
are limited to 8 KiB, each table to 128 entries, and aggregate preset loot data to
64 KiB. No silent component stripping or count clamping occurs. Valid pools are
cached per server level and config revision; invalid entries produce one bounded
warning when rebuilding that pool.

## Random enchantments: cutover remains blocked

The original Infernal implementation additionally selects random enchantments
using the item's enchantability, the loaded `ON_RANDOM_LOOT` enchantment tag (or
the enchantment registry if the tag is absent), and a trait-strength-dependent
number of selected entries. That random augmentation has **not** been reproduced
or tested here. Stellar preserves enchantment components explicitly supplied in
SNBT, and does not invent replacement enchantments. In particular, a source
`enchanted_book` entry without stored enchantments remains a plain configured
enchanted-book stack; this is a known behavior gap, not completed loot parity.

The behavior reference is the pinned upstream Infernal source commit
`e5e029972df3e454652436d52c7fdeb082adcbea`, documented in `source-provenance.md`.
The Stellar Java implementation is original. Source loot values are data, and the
legacy Java implementation was not copied.

## Hosted evidence and its limits

`LootGameTests` covers actual loaded-registry parsing of all 47 source entries,
component/count preservation, malformed/unknown/oversized omission, original
trait tiers after all traits fade, appended vanilla drops, duplicate callbacks,
entity NBT guard roundtrips, canceled/no-player/unowned/mixed-legacy exclusions,
and additive experience. A separate batch uses a real lethal player hit on a
synthetic mob and checks the registered death pipeline and resulting world item.

These cases passed in the retained hosted dedicated-server suite; see
[verification status](verification-status.md) for the exact run, commit, JAR hash
and observed counts. They are headless cases with logs, separate from the client
screenshots. Entity NBT checks occur in memory and do not prove a process restart,
filesystem fault or arbitrary world rollback. Full-pack loot integration and the
random-enchantment augmentation above remain cutover gaps. No local build/test
or user-instance execution was used.
