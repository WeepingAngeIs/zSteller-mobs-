# Disarm safety and current coverage

The ordinary-inventory path and safe-in-hand fallback have demonstrated hosted
coverage. Historical exact run, commit and JAR identity are recorded in
[verification status](verification-status.md). The separate [Store It report](store-it-conservation.md)
records the newer exact-test.3 native item and real client/restart evidence. These results do not establish
full Unyielding compatibility or any unavailable backpack/protected-drop path.

The test.4 [native worn-backpack follow-up](store-it-worn-fallback.md) now adds one exact-version, plain-item transfer path with real client and normal process-restart evidence. It does not enable weapons/tools, enchanted or modded items, offhand fallback, generic backpacks or protected drops. Earlier passing evidence below remains tied to its original candidate.

## Ordinary-inventory behavior

`DisarmService.tryDisarm(ServerPlayer, InteractionHand)` accepts the exact attacking
hand selected by the verified combat path. The caller remains responsible for the
active trait, chance, cooldown, successful eligible attack and protection checks.
The service additionally rejects client/off-thread calls, dead/removed players,
creative and spectator players, non-inventory containers, and source slots that
deny removal.

The production vanilla attack hook verifies the main hand through the registered
attack and accepted-damage events. It is disabled when Better Combat is loaded
until that combat integration can identify the attacking hand reliably. The
service accepts either explicitly verified hand; a direct offhand service test
does not prove an offhand attack path supplied by another combat mod.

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

**A full ordinary inventory first tries the narrowly gated native Store It path in test.4.** Otherwise the exact stack stays in its original hand. Native hotbar protection is on by default; this adapter never unprotects it. The supported transaction and exact case are documented in the [worn-backpack report](store-it-worn-fallback.md).

| Path | Status |
| --- | --- |
| Empty eligible ordinary inventory slot | Implemented; real hosted vanilla-attack and direct-service cases passed |
| Exact Store It + native Accessories worn bag | Plain vanilla main-hand items only; native protected/full refusals, one transfer and normal reload passed in test.4 |
| Worn Sophisticated Backpack | Not verified; no writes attempted |
| Other or unsupported backpack | Unsupported; no writes attempted |
| Protected floating world drop | Not enabled; no unsafe drop is spawned |
| Recovery journal / retry queue | None; ordinary items and supported native worn contents belong to the same player; no world drops or external escrow |
| Full inventory at lava, liquids, void or unsafe position | Prior unavailable-backpack safe-in-hand fixtures passed; no world drop is added. Exact native worn transfer at these locations has not been exercised |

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

Full replacement/cutover coverage still requires testing the exact adapter and
transfer/recovery protocol against interruption at each persistence boundary,
pickup retries, owner access, external inventory interaction, logout/reload and
save restoration. The test.4 normal-reload case is a bounded step toward those
gates; it does not establish interrupted writes or protected-drop recovery.

## Verification scope

### Actual hosted Minecraft cases

All seven `DisarmGameTests` cases have passed with the packaged production mod in
an isolated dedicated-server fixture. One calls the real vanilla `Player.attack`
method on a synthetic `FakePlayer` and observes exactly one `AttackEntityEvent`
and one accepted damage event through the registered production handlers. With
the configured activation chance fixed to one for the scenario, the same held
stack moves once to ordinary inventory and the non-attacking offhand remains
unchanged. No attack-memory, damage-handler or Disarm service call is injected in
that case. A non-damageable stack with custom components separates the transfer
check from ordinary weapon durability changes.

The other cases exercise the service using actual Minecraft player inventories
and `ItemStack` objects: main-hand and offhand relocation, component/count and
object-identity preservation, repeated same-tick rejection, full inventories at
lava and below the world, creative/spectator and open-container refusal, and
selected-slot exclusion. The offhand cases call the service directly with an
explicit hand; they do not demonstrate an offhand combat-mod hook.

The player persistence case calls Minecraft's `saveWithoutId` and `load` on NBT in
memory, then checks the one preserved destination stack and empty source hand.
This is an actual Minecraft NBT save/load roundtrip, **not** a real logout,
disconnect/reconnect, server restart, disk-write acknowledgement or crash test.
Synthetic actors also do not establish remote-client packet handling or
simultaneous real-player stress coverage.

### Exact native Store It follow-up

The test.3 [Store It conservation check](store-it-conservation.md) loaded the approved
`anya-storage-plus-0.3.0-beta.9-camera.jar` with verified source/run/hash, alongside
Minecraft 1.21.1 and NeoForge 21.1.249. Production Disarm bytes did not change.
Actual normal client left-click input caused the real attack/damage events;
no fixture call to DisarmService or manual damage event was used. The native
bag was filled through its public Container API with named, potion, durability
and custom-data controls. Exact components/counts, same live stack reference,
old/new handle validity, ordinary-slot transfer and full-inventory safe refusal
passed. Normal logout/save and a new server JVM preserved the player's entire
inventory and all 27 occupied native bag slots; a later actual attack succeeded
after one eligible slot was freed without deleting the filler.

The combined evidence records 24 server-control observations and six original
client frames across two scoped fixtures. Nine passing controls and one frame
were retained from a run that later failed in screenshot cursor parking; the
follow-up ran only the unfinished full-inventory/restart/retry sequence. The
failed diagnostic is separately labeled. Native API controls are actual server
API calls, while only the documented input cases are real client interactions.
No worn-backpack insertion, protected drop, concurrent real-player stress,
crash/save-failure recovery or Better Combat result is inferred from these passes.

### Pure-rule transaction and gate cases

The hosted `InventoryTransactionTest` unit tests passed checks for main-hand and
offhand identity, component/count conservation, selected-slot exclusion, whole-
stack capacity and permission refusal, overstack rejection, occupied-destination
and replaced-source changes injected during permission checks, four injected
mutation-failure boundaries, and successful retry after rollback. These are
deterministic model/port tests. They do not inject faults into Minecraft's file
storage or prove recovery from an operating-system interruption.

The test labelled as an unverified backpack uses a synthetic model stack whose
item-id string resembles a Sophisticated Backpacks item. It verifies that the
ordinary-inventory algorithm refuses a full inventory without touching the
modelled stack. Sophisticated Backpacks is not installed or worn in that test,
and no supported backpack API or external content store is exercised.

The hosted `AttemptGateTest` unit tests passed repeated-tick, reentrancy,
capacity, distinct-owner, cleanup and retry cases. Gate capacity counts active
attempt identifiers; it is not a pending-item journal or protected-drop capacity
test. Cleanup carries no item contents. The before/after snapshot test establishes
conservation in the transaction model only.

Generic worn-backpack transfer, protected drops, owner pickup and crash recovery remain
unavailable. Real logout/restart, save-failure and interruption/recovery evidence
is still required before those paths can be enabled. The tested safe fallback
keeps the stack in its original hand. No local build/test or user instance was
involved in the demonstrated hosted checks.
