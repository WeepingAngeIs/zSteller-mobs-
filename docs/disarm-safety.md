# Disarm safety and current coverage

## Implemented behavior

`DisarmService.tryDisarm(ServerPlayer, InteractionHand)` accepts the exact attacking
hand selected by the verified combat path. The caller remains responsible for the
active trait, chance, cooldown, successful eligible attack and protection checks.
The service additionally rejects client/off-thread calls, dead/removed players,
creative and spectator players, non-inventory containers, and source slots that
deny removal.

The entire held stack moves into one empty ordinary inventory slot. Main storage
slots 9–35 are preferred, followed by other hotbar slots. The selected hotbar slot,
armor slots and offhand are never destinations. Both the container's permission and
its item-specific capacity must accept the whole stack. The service does not merge,
split, auto-equip, select another hotbar slot, reconstruct item components, or mutate
backpack NBT.

The successful destination receives the **same ItemStack object**. A component/count
snapshot and destination check precede both writes. The writes are direct, synchronous
assignments to the player's ordinary inventory lists, with no callbacks, save calls,
events, asynchronous work or external store between them. Failure during the pair
restores both original references. Notifications happen only after the pair.

A bounded per-player gate rejects a second attempt during the same server tick and
rejects reentrant calls even if a caller supplies another tick. It retains at most
4096 ids/ticks, not item contents. Old completed tick entries are removed. Its
cleanup on logout or server stop cannot delete an item or a recovery record.

## Explicit safe fallback and cutover gaps

**A full inventory leaves the exact stack in its original hand in this build.**
This follows the approved fallback when durable recovery cannot be made reliable.

| Path | Status |
| --- | --- |
| Empty eligible ordinary inventory slot | Implemented |
| Worn Sophisticated Backpack | Not verified; no writes attempted |
| Other or unsupported backpack | Unsupported; no writes attempted |
| Protected floating world drop | Not enabled; no unsafe drop is spawned |
| Recovery journal / retry queue | None; no item leaves the original save unit |
| Full inventory at lava, liquids, void or unsafe position | Stack remains in hand |

The latest available pack log identified Sophisticated Backpacks
`1.21.1-3.26.21.2249`, but a log entry does not establish a transactional worn-backpack
adapter. Public upstream source inspected at
[`b1ab2f89be3ed43ca5fce6a7883edfafd5d7a42d`](https://github.com/P3pp3rF1y/SophisticatedBackpacks/tree/b1ab2f89be3ed43ca5fce6a7883edfafd5d7a42d)
offers `PlayerInventoryProvider` and `BackpackWrapper` access. Its
[`BackpackStorage`](https://github.com/P3pp3rF1y/SophisticatedBackpacks/blob/b1ab2f89be3ed43ca5fce6a7883edfafd5d7a42d/src/main/java/net/p3pp3rf1y/sophisticatedbackpacks/backpack/BackpackStorage.java)
is a separate level `SavedData` store keyed by UUID. This inspected branch is not
asserted to match the installed `.2249` binary. Simulation of insertion would not,
by itself, make transfer between player data and that store crash-atomic.

NeoForge's inspected 1.21.1
[`PlayerDataStorage` patch](https://github.com/neoforged/NeoForge/blob/2ffbdab6d4ef41bce895fbeb14cca0795af239f0/patches/net/minecraft/world/level/storage/PlayerDataStorage.java.patch)
shows exceptions caught around file replacement and the player-saving event. A
normal returning save call is therefore not a reliable commit acknowledgement.
[`SavedData.setDirty`](https://docs.neoforged.net/docs/1.21.1/datastorage/saveddata/)
marks data for later persistence; it does not atomically commit a separate player
file and world entity. A protected ItemEntity plus a copied stack in SavedData is
insufficient to prove exactly-once recovery after a crash. No such path is exposed
as an allegedly safe feature.

Enabling backpack relocation or protected drops requires an exact-version adapter
and an acknowledged transfer/recovery protocol, tested against interruption at
each persistence boundary, pickup retries, owner access, external inventory
interaction, logout/reload and save restoration. Until then this is a cutover gap.

## Verification scope

`InventoryTransactionTest` authors checks for main-hand and offhand identity,
components/counts, selected-slot exclusion, full inventory with an unsupported
backpack, capacity and permission rejection, occupied-destination/source-change
races, overstack rejection, four fault-injected mutation boundaries and successful
retry. `AttemptGateTest` authors checks for repeated same-tick hits, reentrancy,
capacity, distinct players and cleanup. These tests run only in hosted CI.

The snapshot test proves the model's before/after conservation, not operating-system
crash durability or a real Minecraft logout/reload. Hosted server tests, when
reported, must identify their exact JAR/commit/run and distinguish an NBT roundtrip
from an actual restarted server. No local or user instance is involved.
