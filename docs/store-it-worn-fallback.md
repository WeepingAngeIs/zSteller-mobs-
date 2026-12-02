# Store It: narrowly gated worn-backpack fallback

## Scope and reviewed inputs

This follow-up targets Minecraft 1.21.1, NeoForge 21.1.249 and Java 21. It adds an optional adapter to the same standalone Stellar Mobs candidate, on the existing authorized `codex/stellar-mobs-20261130` branch. Hosted results are pending until an exact run and JAR digest are recorded below. No instance installation or cutover is authorized.

| Input | Exact approved version | SHA-256 / provenance |
|---|---|---|
| Retained regression baseline | Stellar Mobs 0.1.0-test.3 | `be5011315ad96b222ba5e7480d9b48a4433aad433a480222a1fa7389e8ea3a69`; [run 46853413554](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46853413554) |
| Store It | `anya-storage-plus-0.3.0-beta.9-camera.jar` | `7c4efed5b7cc3f93db029ba235d153366848fb33a3cf6b018dd7343281562912`; [public artifact source](https://github.com/WeepingAngeIs/zSortange/actions/runs/46172436835), commit `5a8c11702aacf920d67b5e5e0720e229b06c42a3` |
| Accessories | `1.1.0-beta.53+1.21.1` | `10017a3da78ea63e9ece27a1ca32f8cf490362f348778cf8cb759e7282f3beb0`; [already approved fixture pin](https://github.com/WeepingAngeIs/zInventory-Flow/blob/76c658e430ef9a35c49763b1edf7b0af8f7e0a16/scripts/prepare_compat_fixtures.py) |
| owo | `0.12.15.5-beta.1+1.21` | `de6ed336bd80154b7241a7b3276694befc1c94550add8bcdfe7f82e5172fd13d`; [already approved fixture pin](https://github.com/WeepingAngeIs/zInventory-Flow/blob/76c658e430ef9a35c49763b1edf7b0af8f7e0a16/scripts/prepare_parity_fixtures.py) |

The native fixture needs Accessories and owo, not the separate Compatibility Layer or the old movement-mod dependencies. No external JARs, external implementation source, images or other assets are redistributed with Stellar Mobs. The source adapter uses reflection over public methods only, after matching all three versions and complete JAR digests. Checks are cached once per server lifetime.

## Why this API is usable

The exact Store It source exposes:

- [`BackpackAccess.equipped`](https://github.com/WeepingAngeIs/zSortange/blob/5a8c11702aacf920d67b5e5e0720e229b06c42a3/src/main/java/dev/anya/storage/BackpackAccess.java): sources for actual worn bags, plus live source identity and uniqueness checks.
- [`AccessoriesBridge`](https://github.com/WeepingAngeIs/zSortange/blob/5a8c11702aacf920d67b5e5e0720e229b06c42a3/src/main/java/dev/anya/storage/compat/AccessoriesBridge.java): the owner's physical native `back` inventory; cosmetic and Curios containers are not traversed.
- [`BagInventory`](https://github.com/WeepingAngeIs/zSortange/blob/5a8c11702aacf920d67b5e5e0720e229b06c42a3/src/main/java/dev/anya/storage/BagInventory.java): bounded capacity, whole live-stack validity, nesting restrictions and immediate component persistence on the actual bag.
- [`Transactions.Plan`](https://github.com/WeepingAngeIs/zSortange/blob/5a8c11702aacf920d67b5e5e0720e229b06c42a3/src/main/java/dev/anya/storage/Transactions.java): server-thread snapshots, permission/current-state rechecks, exact component/count conservation, destination checks, readback, native receipt tracking and rollback/quarantine on failure.
- [`Profiles.PlayerState.protectedSlot`](https://github.com/WeepingAngeIs/zSortange/blob/5a8c11702aacf920d67b5e5e0720e229b06c42a3/src/main/java/dev/anya/storage/Profiles.java): native automatic-movement preferences. The default protects all nine hotbar slots (`511`); production never clears this mask.

Raw writes to the bag's container components would bypass Store It's receipt tracking. The adapter instead stages one empty bag slot and the attacking main-hand slot in the public transaction, with no split, merge, partial acceptance or alternate recovery copy.

## Deliberately narrow eligibility

Ordinary inventory relocation still runs first. This optional fallback then requires the same server thread, player, attacking stack reference and complete component snapshot; the player's normal inventory menu; an eligible source slot; exactly one unambiguous worn native bag; initialized identity/tier/capacity; unique carried identity; enabled native backpacks; unchanged configuration and profile permissions; and one empty native slot large enough for the entire stack. The existing per-player same-tick/reentrancy gate covers both paths. Native scans and transaction snapshots are bounded to 36 main slots and at most 216 bag slots.

For this candidate the fallback accepts only main-hand, plain vanilla `Item` instances without damageability or enchantment callbacks. Store It's transaction copies stacks, while a weapon/tool attack can invoke `hurtEnemy` later on the previous hand reference. That lifecycle has not been verified, so weapons, tools, enchanted items, item subclasses, modded items and offhand fallback remain unavailable. A damaged item, different API/version/hash, protected source, unavailable/full bag, nested container, ambiguous identity or incomplete bag retains the refusal path. The adapter never initializes or repairs an existing bag automatically.

Native transaction failure does not cause an extra insertion, raw-component restoration or item-entity drop. If native rollback/readback cannot be verified, the adapter disables itself for that server lifetime and logs a recovery warning while retaining Store It's state. This uses the native API's rollback contract; it is not a new durable escrow or proof against arbitrary third-party callback failure or machine crashes.

Protected drops remain disabled. No pending drop queue or item deletion is added.

## Focused hosted check

The `[worn-backpack]` marker selects only the new standard `ubuntu-24.04` job. It builds test.4 on GitHub and checks the candidate's byte differences against exact test.3. Editor, configuration, presets, protection checks, mob mechanics, icons, and ordinary inventory transaction code must stay byte-identical (ordinary inventory port debug line numbers are normalized separately).

A clean dedicated server and real client use a synthetic fixture player. The fixture equips a native bag through the public Accessories container, fills the main inventory, and gives a seven-item diamond stack with name, lore, glint and custom data. Three ordinary client mouse attacks exercise:

1. Native hotbar protection refuses insertion despite a free bag slot, with no item change.
2. An explicit fixture preference change unprotects only slot zero; a full native bag still refuses without mutation.
3. A fixture capacity filler moves back into a saved barrel without deletion; the next attack transfers the whole seven-item stack into the only empty worn-bag slot.

The fixture verifies all other player slots, all other bag slots, outer bag metadata, offhand and exact item/components. It then captures original native UI frames, closes the menu, logs out normally and waits for a normal dedicated-server save/exit. A second server JVM reloads the same fixture save and compares the complete inventory, worn bag and identity, transferred stack, native preference, filler and Stellar configuration. No new attack is needed on the second boot.

Equipment setup, profile changes, capacity preparation and native screen opening are synthetic fixture actions and are labeled in logs/manifests. Attacks use real client mouse input and vanilla server packets. Screenshots come from the actual game framebuffer; none are generated or composited. These are not manual human-play or native equip/hotkey-input tests. No separate headless GameTests, crash injection, arbitrary rollback fault injection, Better Combat, full pack or protected-drop claims are made.

The [loaded/carried-bag evidence](store-it-conservation.md), [1UP evidence](legacy-traits-one-up.md), previous Apply/Reload and other green results are retained without re-execution.

## Exact result

Pending hosted build and execution. A prepared source adapter is not passing runtime evidence.
