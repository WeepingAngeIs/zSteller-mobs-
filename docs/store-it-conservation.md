# Exact Store It item conservation

## Inputs and scope

This focused fixture is prepared for standard free GitHub-hosted Actions in the already authorized Stellar branch. The first [run 46857644783](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46857644783), fixture `279438aa947db5bb9bfd4fc4b7b95f9385075952`, verified exact inputs and passed nine server controls, including one actual client attack transferring the exact native bag with all components, invalidation of the old handle, and successful reopening. One original native-container frame was saved. The run then failed because the screenshot helper waited for vanilla InventoryScreen to park its cursor in a margin; its diagnostic frame shows the expected bag in slot 9. That diagnostic is not relabeled as a passing capture. No full-inventory or restart pass is claimed from that run. The fixture-only correction records the actual cursor position without requiring it to move. The follow-up retains the first nine controls and original frame from artifact `15591392929` (ZIP SHA-256 `92e5d3758f43b5951eb11d5ac00c76f95f0ff3e124e1cc27ccf385d61ef1a167`) and runs only the unfinished full-inventory/restart/retry sequence. Both production JARs are unchanged. It does not rebuild production or repeat 1UP, Apply/Reload, natural-spawn or legacy-coexistence checks.

| Input | Exact identity |
| --- | --- |
| Stellar candidate | `stellar-mobs-0.1.0-test.3.jar`, 132,738 bytes, SHA-256 `be5011315ad96b222ba5e7480d9b48a4433aad433a480222a1fa7389e8ea3a69` |
| Stellar source/build | Commit `5a694a23d49d54f3cc958657be58954c3515eb94`, [run 46853413554](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46853413554), artifact `15590801467` |
| Exact approved Store It build | `anya-storage-plus-0.3.0-beta.9-camera.jar`, 9,138,204 bytes, SHA-256 `7c4efed5b7cc3f93db029ba235d153366848fb33a3cf6b018dd7343281562912` |
| Public Store It provenance | `WeepingAngeIs/zSortange`, source `5a8c11702aacf920d67b5e5e0720e229b06c42a3`, [run 46172436835](https://github.com/WeepingAngeIs/zSortange/actions/runs/46172436835), artifact `15274681386` |
| Runtime | Minecraft 1.21.1, NeoForge 21.1.249, Java 21 |

The upstream artifact ZIP was verified against GitHub's digest `a1e33b6e23da6df9596c55e2e913882c05e6f79eb0ab80d879effdca8d4a3895`. Its production JAR declares `anyastorage` version `0.3.0-beta.9-camera` and only Minecraft/NeoForge as required dependencies. Despite the variant name, it includes the actual `anyastorage:backpack` item and native storage implementation. No alternate historical build is substituted. The hosted workflow reads that existing public artifact with its ordinary read-only token; inability to read it is an input blocker, not permission to re-publish the binary or use private signed URLs. The dependency is runtime-only and is never included in the Stellar JAR or evidence upload.

## Native API review

The exact public [BagInventory](https://github.com/WeepingAngeIs/zSortange/blob/5a8c11702aacf920d67b5e5e0720e229b06c42a3/src/main/java/dev/anya/storage/BagInventory.java) implements Minecraft's `Container` API. Its public `(ServerPlayer, int)` constructor opens the actual carried bag, validates capacity, and stores contents in `DataComponents.CONTAINER`. Changes commit to the item immediately. Validity requires the same live source stack, unique carried identity and unchanged observed contents. Nested native backpacks, nested container contents and out-of-range indices are denied by `canPlaceItem`.

[BackpackAccess](https://github.com/WeepingAngeIs/zSortange/blob/5a8c11702aacf920d67b5e5e0720e229b06c42a3/src/main/java/dev/anya/storage/BackpackAccess.java) distinguishes ordinary carried sources from native worn sources. The equipped list is empty without Accessories. **This minimal fixture does not establish a worn-backpack insertion adapter.** The exact approved accessory dependency set is not available here.

The fixture invokes those public native APIs; it does not copy their implementation or claim a synthetic model stack is a real backpack. Production Disarm remains byte-identical to the retained baseline.

## Focused observations required

The generated fixture uses one non-op survival client, one explicitly assigned Disarm mob and a native backpack containing named stacks, a registered potion, durability and custom-data controls. The native bag is filled to its actual capacity. Public native API controls check bounds, nesting denial and handle validity. Those controls are server API observations, not mouse interactions.

The real client opens the native bag through normal right-click input, attacks through a single normal left-click input, and opens the vanilla inventory through E. The fixture never calls DisarmService, posts synthetic attack events, or invokes mob damage directly. Actual server attack events and accepted damage events must each match the number of client attacks.

The first hit must move the **same stack object** into eligible ordinary slot 9 with all native contents and components unchanged. The old native handle must become invalid and a newly opened handle must read the same contents. A second hit with all ordinary slots full must leave the exact item in hand and every slot unchanged; no item entity is created. Offhand is a separate untouched control.

After normal client logout, normal server save/stop and a second server JVM, the player's entire saved inventory, bag identity, components, capacity and config must match. A fixture filler is explicitly transferred to a saved barrel to free one slot without deleting it. A later real attack must relocate the same loaded bag successfully. Original native-container and inventory framebuffers, hashes, runtime identities and process comparison accompany the server observations. Generated world/player files are not uploaded; only their save hashes are retained.

## Remaining gaps

No worn-backpack insertion, protected-drop/recovery journal, Better Combat integration, Rust durability behavior, full-pack interaction or cutover is claimed. The exact approved Better Combat JAR and complete dependencies remain unavailable. Full ordinary inventory continues to leave the stack in hand. Existing lava/void safe-in-hand and model race/rollback evidence remains separately scoped; it is not new native-backpack/drop evidence. No TEST/live installation, legacy removal, merge or release occurs.
