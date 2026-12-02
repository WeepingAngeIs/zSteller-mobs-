# Exact test.4: ineligible native worn-backpack identity

## Purpose and retained evidence

The full native worn-bag refusal, protected-source refusal, successful transfer and normal reload already passed in [run 46867854508](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46867854508). They are retained without re-execution. The [previous report](store-it-worn-fallback.md) records their exact scope and original images.

This follow-up selects the previously uncovered **ambiguous native bag identity** guard. It reuses the exact `stellar-mobs-0.1.0-test.4.jar` (**142,180 bytes**, SHA-256 `cedafcdc1168a58d2ed891586d7f94fb1ec407b8121c16bb1dc109479bf42e12`), built from source `d4d997b595397fa78e60774780c349df4d2c43cc` in run `46867854508`, artifact `15596059896`. Production is not changed or rebuilt. Fixture source and runtime evidence have their own later commit/run identities.

Target remains Minecraft **1.21.1**, NeoForge **21.1.249**, Java **21**. Exact approved inputs remain Store It `0.3.0-beta.9-camera` (`7c4efed5b7cc3f93db029ba235d153366848fb33a3cf6b018dd7343281562912`), Accessories `1.1.0-beta.53+1.21.1` (`10017a3da78ea63e9ece27a1ca32f8cf490362f348778cf8cb759e7282f3beb0`), and owo `0.12.15.5-beta.1+1.21` (`de6ed336bd80154b7241a7b3276694befc1c94550add8bcdfe7f82e5172fd13d`). Public provenance and API review are linked in the previous report. No dependency is substituted or redistributed.

## Concrete ineligible condition

The exact native [`BackpackAccess.unique`](https://github.com/WeepingAngeIs/zSortange/blob/5a8c11702aacf920d67b5e5e0720e229b06c42a3/src/main/java/dev/anya/storage/BackpackAccess.java) checks carried native `BagId` uniqueness. The Stellar adapter checks this before opening a destination or constructing a transaction; false returns `BACKPACK_RULE`. Its native [`BagInventory.valid`](https://github.com/WeepingAngeIs/zSortange/blob/5a8c11702aacf920d67b5e5e0720e229b06c42a3/src/main/java/dev/anya/storage/BagInventory.java) also refuses ambiguous identity.

The fixture starts two distinct bags with different contents: five named amethyst shards in the physical native worn bag and three named gold ingots in an ordinary inventory bag. A deliberately synthetic setup changes only the carried bag's ID to match the worn bag, using the public native data API. No contents are cloned or deleted. Both initialized bags and all original components are snapshotted.

The main inventory is full, the attacking hand contains seven plain vanilla diamonds with custom name/lore/glint/data, native backpacks are enabled, and only the fixture's source slot is explicitly unprotected. The worn bag has free slots that accept the complete hand stack. These conditions distinguish identity rejection from the previously passing source-protection and capacity controls.

## Actual entry points and conservation

One normal client mouse attack in each of two server boots must produce exactly one actual attack event and accepted hit, with the real production Disarm cooldown updated. The native uniqueness result must be false; every player slot, both entire bag stacks, their different contents and the exact attacking-hand reference must remain unchanged. The independent item count must still be seven diamonds, two pre-existing bags, five amethysts and three gold ingots, with the offhand preserved and no item entity nearby.

The real client then activates the installed native `key.anyastorage.bag` key mapping. Its actual [`Client`](https://github.com/WeepingAngeIs/zSortange/blob/5a8c11702aacf920d67b5e5e0720e229b06c42a3/src/main/java/dev/anya/storage/Client.java) handler sends the native packet; [`StorageItem.openFirst`](https://github.com/WeepingAngeIs/zSortange/blob/5a8c11702aacf920d67b5e5e0720e229b06c42a3/src/main/java/dev/anya/storage/StorageItem.java) must produce the duplicate-identity warning and leave the menu closed. The fixture observes the actual incoming chat event; it does not insert the warning or directly call the native open method. If another loaded key conflicts, only this disposable client's native binding may be moved to a verified unused function key, with that synthetic preference change logged.

After original inventory and warning screenshots, the client logs out normally, the dedicated server saves and exits, and a new JVM reloads the same disposable world. Full inventory, both bag identities and every component, source preference and Stellar configuration are compared. Another actual attack and native key attempt verify the same invalid state remains safely refused after reload. Nothing automatically repairs or re-identifies a bag.

The guard log is an actual native API observation. The named production return status is an inference from that guard and the unchanged source/complete inventory, not an injected direct-service result.

## Evidence scope and restrictions

Only the `[worn-ineligible]` job on `codex/stellar-mobs-20261130` is selected, on standard free `ubuntu-24.04`. It retrieves the exact existing candidate and compiles only the separate evidence fixture. Passing full-bag, transfer, loaded-bag, 1UP, editor and other matrices are skipped.

Synthetic equipment, identity, subject and preference setup is labeled. Mouse attacks and the native bag key use the real client input/packet paths. Four original 1280×960 GUI-scale-2 frames are requested, with hashes and matching client/server runtime JAR identities. Server assertions have logs; no separate headless GameTest suite runs and no screenshot is attributed to one.

This case does not prove other ineligible causes, malformed payload recovery, arbitrary item callbacks, concurrent-player stress, injected rollback/save failures, crash durability, protected drops, Better Combat or full-pack parity. Existing candidate restrictions remain. No TEST/live/PC use, new dependency publication, installation, paid runner, merge, release or cutover is authorized.

## Exact result

**Passed on the unchanged test.4 candidate:** [run 46934898623](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46934898623), [job 143653748684](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46934898623/job/143653748684), attempt 1, fixture commit [`80f565e843fb858c9f8954e180fb88ea6a659710`](https://github.com/WeepingAngeIs/zSteller-mobs-/commit/80f565e843fb858c9f8954e180fb88ea6a659710). The only selected job completed on standard GitHub-hosted `ubuntu-24.04`; the other six jobs were skipped. No additional run or production correction was needed.

The exact [candidate artifact 15596059896](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46867854508/artifacts/15596059896) remains the 142,180-byte JAR and source commit recorded above. Both clients and both dedicated-server processes verified its SHA-256, Minecraft 1.21.1, NeoForge 21.1.249, Java 21, and all three exact dependency hashes. The observed Java runtime was `21.0.13.1+2-LTS`.

The new [original evidence artifact 15637495591](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46934898623/artifacts/15637495591) is **857,220 bytes**, ZIP SHA-256 `ab8bf9dfa2c6de880ac8e88e6ff8125b24165425541af629bba900b32978a938`. Its manifest reports `EXACT_TEST4_INELIGIBLE_WORN_IDENTITY_PASSED`, **32 passing server observations**, **four original client frames**, and no validation failures. The downloaded ZIP and each screenshot were hash-verified and the four frames visually inspected.

Observed before and after reload:

- One real client attack produced one accepted damage hit and advanced the production Disarm cooldown in each boot.
- Exactly one physical worn source was found. Its 27-slot bag had **26 eligible empty slots**, the ordinary inventory was full, native backpacks were enabled and the selected source slot was unprotected. The native uniqueness check returned false because the worn and carried bag IDs matched.
- The exact attacking-hand reference and all seven diamonds, their custom name/lore/glint/data, all 41 player slots, both complete bag stacks, five named amethysts, three named gold ingots and the offhand shield remained unchanged. No item entity was created nearby.
- The real native **B** key remained conflict-free; no rebinding was necessary. Its handler produced the actual duplicate-backpack-identity warning and kept the menu closed without changing any contents.
- Normal logout, save and process exit succeeded. The new server JVM changed PID **3753 → 4491** and nonce. The complete inventory, both bags and contents, native source preference and Stellar configuration matched the checkpoint. A second attack and native key attempt were safely refused in that reloaded state.

The observed native guard and production code identify `BackpackAccess.unique(owner, wornStack) == false` as the refusal condition. `BACKPACK_RULE` remains a source-based inference; this fixture did not intercept or fabricate the production return value.

### Original frames inside the artifact

All frames are untouched 1280×960 captures at the fixture's GUI scale 2. They show the retained seven-item hand stack and the native warning beside the production miniboss HUD. The server records, rather than screenshots alone, establish worn-slot identity and component conservation.

| Boot | Frame under `worn-ineligible/boot-N/client/screenshots/` | SHA-256 |
| --- | --- | --- |
| 1 | `00-ineligible-worn-bag-keeps-exact-hand.png` | `73365a654c81e0d344433e242efb847a92093ec9ca38ad2c10dc4bca26a00fda` |
| 1 | `01-native-duplicate-identity-warning.png` | `2a09a3e3facc3cbbad71a40dadaaf1d7fa02a8cd9ce27abd0eeeca27a55ed580` |
| 2 | `00-ineligible-worn-bag-keeps-exact-hand.png` | `c7c1361fca73d23c8fdc72be67bd88ca240df482a7e186bf01159b26613d2b25` |
| 2 | `01-native-duplicate-identity-warning.png` | `7df9163b582b18a34b0540e14b2144229e58930bb5ab616273a0b29a2cefc707` |

This is real-client and dedicated-server evidence with deliberately synthetic invalid-bag setup, not a separate headless GameTest result. The passing full-bag/transfer, loaded-bag, 1UP and editor results were reused without re-execution. Other ineligible causes, concurrency, crash/rollback faults, protected drops, Better Combat and full-pack parity remain outside this result; it does not authorize cutover.
