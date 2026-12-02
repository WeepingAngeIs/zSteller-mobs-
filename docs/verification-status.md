# Verification status — original test.1 hosted baseline

The latest **test.4** [native worn-backpack follow-up](store-it-worn-fallback.md) passed in run **46867854508** with 28 actual-server observations, three real client attacks, a normal new-JVM reload and five original frames. It is a narrow plain-vanilla-item Store It adapter; previous loaded-bag and 1UP checks were retained without re-execution. The historical evidence below is not relabeled as test.4 coverage.

The later **test.2 Apply → Reload correction** passed its focused hosted client/server checks in [run 46811157201](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46811157201). See [the focused report](editor-apply-reload.md) for its exact JAR, source commit, reproduced baseline defect and coverage. The broader results below belong to test.1 and have not been relabeled as new test.2 passes.

Review date: **2026-11-30 (UTC−6)**.

**The retained candidate passed the hosted synthetic server/client checks and review of all 18 original screenshots. Full Unyielding replacement parity and cutover remain blocked. Keep Infernal Mobs and Infernal Iron Golems in the user's instances.**

## Exact retained build

| Item | Verified value |
| --- | --- |
| Repository | `WeepingAngeIs/zSteller-mobs-`, public |
| Approved isolated branch | `codex/stellar-mobs-20261130` |
| Tested source commit | [`f73eef6be87abcad336e8b8515c2e21e64c9f791`](https://github.com/WeepingAngeIs/zSteller-mobs-/commit/f73eef6be87abcad336e8b8515c2e21e64c9f791) |
| Successful hosted run | [46576709888, attempt 1](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46576709888) |
| Target | Minecraft **1.21.1**, NeoForge **21.1.249**, Java **21** |
| Runner | Standard GitHub-hosted `ubuntu-24.04`; no paid or self-hosted runner |
| Production JAR | `stellar-mobs-0.1.0-test.1.jar`, **131,877 bytes** |
| JAR SHA-256 | `924cb0ea761e2e8b2329052a7b187e6ea135f4fd91b1fa58b93576fe494dc9ad` |
| JAR Actions artifact | [15453590907](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46576709888/artifacts/15453590907) |
| Original evidence Actions artifact | [15453675574](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46576709888/artifacts/15453675574), **4,204,063 bytes** |
| Original evidence ZIP SHA-256 | `431792f58b412f9030bca106af37eca83bf94ab8b6dd25c61d1d869377dd789a` |
| Observed manifest status | `passed_synthetic_fixture_scope` |
| Default branch | `main` remains at `4cb454a574d50da0549e9c3d6d9987d8d1c0c6ac` |

The production JAR loaded by the standalone server, OPAC server, visual server and visual client was checked against the workflow's JAR SHA-256. The downloaded JAR and original Actions ZIPs were checked against the retained hashes. The production JAR contains only the production mod; the evidence mod, synthetic registry entries and test classes are excluded.

A subsequent documentation-only commit records these results. It does not change the tested production or evidence source. The tested commit above remains the identity of the build and screenshots.

## Headless results — logs, not screenshots

| Check | Observed result | Evidence in the original ZIP |
| --- | --- | --- |
| Source-audit Python checks | **7 passed** | `evidence-output/source-audit-tests.log` |
| Java unit checks | **28 passed**, zero failures/errors/skips: 12 core rules, 11 inventory transaction, five attempt gate | `build/test-results/test/TEST-*.xml` and HTML reports |
| Dedicated-server GameTests | **28 discovered, 28 completed; all required tests passed** | `evidence-output/gametest-standalone.log` and server logs |
| Exact OPAC 0.33.0 integration | **26 assertions across eight checks passed**, on one ordinary dedicated server scenario | `evidence-output/opac/result.json` and `opac-dedicated.log` |
| Artifact/coverage gate | Passed with matching packaged-JAR identity and complete capture manifest | `evidence-output/manifest.json` |

One of the 28 GameTest methods is the optional OPAC wrapper. It explicitly reports `NOT_EXECUTED` in the standalone suite because OPAC is absent there. That passing wrapper is not claims coverage. The separate ordinary-server OPAC result supplies the actual claims coverage; it is not a second execution of all GameTests.

The real server cases exercise all five movement directions, current-target restrictions, bounded chance/cooldown/force, obstructions, pairwise directional exclusions, spawn selection and saved-state normalization. They also exercise actual accepted-hit fading, event-replay suppression, success chaining, the persisted 600-tick failure deadline and preservation of original bonus health. Full timing-boundary cases are additionally covered by pure-rule tests.

Alchemist cases discover actual registered vanilla poison/regeneration and an evidence-only modded potion, reject invalid/empty/unsupported instant-effect entries, and apply bounded harmful/beneficial splashes to eligible victims. These prove the supported registry mechanism, not every potion installed in Unyielding.

Seven Disarm server cases include the genuine vanilla `Player.attack` → registered attack/damage events → inventory relocation path. Direct-service cases cover exact main/offhand objects and representative components, duplicate rejection, full-inventory lava/void refusal, creative/spectator/container rules, selected-slot exclusion and an in-memory player NBT roundtrip. Race injection, fault rollback, retry, reentrancy and capacity checks are separate deterministic Java model tests. They are not real logout, process restart, filesystem-failure, worn-backpack or durable-drop tests. See [Disarm safety](disarm-safety.md).

Spawn/golem and loot cases establish the specific synthetic behavior listed in [compatibility](compatibility.md). OPAC checks distinguish allowed and denied direct attacks, individual splash recipients, pickup policy and current-target movement across a synthetic claim boundary.

## Genuine client screenshots — separate visual demonstration

All **18 original 1280×960 framebuffer PNGs** belong to a separate real Minecraft client/server scene in the same hosted run. The world, account and actors are synthetic. The normal production HUD/editor and server permission request are used. No screenshot is generated, repainted or represented as a headless-test screenshot.

The complete capture manifest is `evidence-output/visual/visual-complete.json`. It records run/commit/attempt, client and scene-server JAR identity, screenshot SHA-256, GUI dimensions/scale, animation frame, scene traits, disabled traits and cursor position. Original images are under `evidence-output/visual/screenshots/`.

| Original file group | Demonstrated view | GUI scale |
| --- | --- | --- |
| `01-pink-active-frame0.png` through `04-pink-active-frame3.png` | One pink focus bar and four distinct animation frames; potion-only Alchemist and belly-led Yoink silhouettes | 2 |
| `05-alchemist-faded.png`, `06-yoink-faded.png` | Matching icons gray after actual deterministic server damage hits below 30% health; disabled state was not manually injected | 2 |
| `07-candy-hud.png`, `08-floral-golem-hud.png`, `09-elemental-hud.png` | Other three themes, including Push, a vanilla iron golem, and Blast Off | 2 |
| `10-editor-world-scale2.png`, `11-editor-golem-scale2.png` | Permission-checked editor, global settings, real golem portrait and per-entity statistics | 2 |
| `12-editor-yoink-scale3.png`, `13-editor-potions-scale3.png` | Trait browser and loaded potion registry controls | 3 |
| `14-editor-blastoff-scale4.png`, `14a-editor-left-scale4.png`, `14b-editor-right-scale4.png` | Upward and distinct sideways icons, fixed browser arrows and paginated form controls | 4 |
| `15-editor-visuals-scale4.png`, `16-hud-animation-off.png` | Presentation controls, then frame zero with ornaments off | 4 / 2 |

Review of all 18 originals confirmed sharp custom labels/icons/portrait, unobstructed controls and footer, no startup-toast or hover-tooltip obstruction, distinct movement arrows, visible gray fade states, four palettes and one focused bar. Actual scaled GUI sizes were **640×480**, **427×320** and **320×240**. All eight editor captures record the cursor outside the controls.

A nonblocking cosmetic wrap remains: the final `m` in the selected `minecraft:iron_golem` registry id wraps onto its own line in the scale-3 trait sidebar. It stays readable and does not overlap controls. A still image does not independently prove continued animation stoppage, every button interaction, every trait's four frames, arbitrary monitor scaling or full-pack rendering compatibility.

The earlier run [46575628918](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46575628918) passed automation but its image review exposed editor content being blurred after painting, startup notifications, and stale hover tooltips. Those captures were not accepted as the final visual evidence. The retained run above includes the production render-order fix, a normal startup wait, and reported-cursor gating, followed by new original captures and review.

## Preserved source intent and remaining cutover gaps

The archived Unyielding 1.0.14 overrides are the inspected source of intended defaults: nested rarity denominators **15 / 7 / 7**, health factor **1**, selected-effect damage cap **10**, forced iron-golem eligibility, golem base health **150**, exclusion of player-built golems and the eight golem denials. All 47 archived loot entries and source-class maps are retained. Current effective server settings are not inferred from that archive. See [source provenance](source-provenance.md).

Automatic assignment remains **off**. Legacy-mod presence blocks new assignment, legacy saved entities remain untouched, and unowned existing mobs are not enrolled on load. No automatic legacy migration is enabled.

Cutover still requires current effective configs/registry/integration inputs, resolution of 31 modded permission/forcing keys and 17 modded health mappings, representative existing mob saves, and copied-world migration/rollback and real restart evidence. No actual world or existing-mob save sample was present in the inspected archive.

The historical test.1 unavailable legacy traits were **Choke, Ender, Ghastly, Ninja, Rust and 1UP**. The retained [test.3 follow-up](legacy-traits-one-up.md) adds opt-in 1UP; the other five remain unavailable. Implemented legacy-style traits include deliberate bounded changes; Storm, Webber and Gravity are not exact legacy effects. Registry Alchemist, Disarm, the directional family and fading are deliberate custom behavior. Legacy random-enchantment augmentation is absent.

In this historical test.1 baseline, Disarm had no verified worn-backpack transaction, protected floating drop or durable recovery journal, and a full inventory left the exact stack in hand. The separately documented test.4 follow-up adds only the exact native Store It plain-item path; it does not add protected drops or a durable recovery journal. The automatic vanilla attack hook is disabled with Better Combat until its attacking-hand integration is verified. OPAC 0.33.0's fixture does not establish actual Unyielding policy or every protection provider. Full-pack golem/village/spawn/loot interactions remain unverified. These are explicit limits, not a replacement-parity pass.

## Authorization and untouched environments

The initial publication approval block was respected. Anya then expressly authorized the narrow public source/workflow push only to `codex/stellar-mobs-20261130` in the supplied repository, together with the free hosted tests. The source/diffs were reviewed for secrets, player/world data, private raw logs and unauthorized assets. No such material was uploaded. Original icons are authored in code; portraits use the installed vanilla renderer/assets.

After authorization, terminal credentials were unavailable and the connected GitHub account performed the branch writes. No approval rejection was routed around. Local work consisted of source editing/inspection and inspection/hash verification of hosted artifacts; no local Java/Gradle/Minecraft build or execution occurred. No model change, paid runner, live/TEST installation, merge/default-branch change, release, visibility change or legacy-JAR removal occurred.
