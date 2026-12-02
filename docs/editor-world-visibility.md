# Admin editor: clear world margins

The separate [test.7 compact-banner follow-up](editor-banner.md) fixes the two
informational captions that truncate in these retained test.6 captures. Its one
compact session does not repeat or replace this passing matrix.

## Verified test.6 result

**Passed** in existing [run 46947059970, attempt 1](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46947059970),
[job 143698204783](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46947059970/job/143698204783),
from exact source and fixture commit
`c1ba3de937723a314a0590b353859cceafbe6fc1`.

- [Packaged candidate, artifact 15642521686](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46947059970/artifacts/15642521686):
  `stellar-mobs-0.1.0-test.6.jar`, **142,264 bytes**, SHA-256
  `bf400b09b5dd3df602b4a335daa78adbc88dc5fddf6acb5275b1ff9e8e27d35c`.
- [Original evidence, artifact 15642057298](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46947059970/artifacts/15642057298):
  evidence ZIP **4,191,634 bytes**, SHA-256
  `003df4533d9056dd4eda0fbe1c455651c8f0d20096c66cdb74ab5e44d39a296e`.
- The downloaded JAR matches the build report and both actual loaded client and
  dedicated-server JAR hashes. The production-only archive gate passed against
  exact test.4: only `StellarAdminScreen`, two version metadata entries and the
  nested button class's source line numbers differ. All other entries are
  byte-identical, including gameplay, networking, config, persistence, Store It,
  Disarm, presets, HUD and assets.

The requested old suite **126967743971** still reported queued with no jobs at
recheck. Later suite **126976836391** completed successfully for the same exact
commit. The actual workflow run was complete and the branch had no active or
queued workflow runs. No trigger, retry, rebuild or repeated test was issued
while harvesting this result. The seven unrelated jobs in this focused run were
skipped. This documentation update does not change the tested source or JAR.

### Observed results

The consolidated manifest reports `EDITOR_WORLD_VISIBILITY_PASSED`, no validation
failures, **17 original 1280×960 PNG frames**, **30 server observations** and
**14 passing world-strip comparisons**. All 17 original images were reviewed.
The unchanged pixel gates require at least 95% of compared pixels within four
RGB levels and mean absolute error no greater than two. The observed worst
results were 96.345% and 1.222 respectively.

| Check | Normal GUI scale 2 | Compact GUI scale 4 |
| --- | --- | --- |
| Scaled window | 640×480 | 320×240 |
| Centered panel | 560×340 at (40,70) | 280×192 at (20,24) |
| Window area outside panel | About 38% | 30% |
| Five tabs, search, next arrows and wheel input | Passed | Passed |
| Deliberate potion-pool help hover | Fully wrapped and readable | Fully wrapped and readable |
| Saved / immediate Reload revision | 1 / 1 | 3 / 3 |
| Distinct Saved / Reload reply serials | 3 / 4 | 9 / 10 |
| Observed server ticks between those replies | 0 | 0 |

At both scales, New spawn rules On and chance 1.0 matched the active server
configuration, saved JSON and immediate native Reload. Saved/reloaded disk
SHA-256 was `cbc4491c1732dec46671195497fef12b25c2ae239b0295fa08f3bc7903bf0fa9`
at scale 2 and `64881ec3fa6fbae80a1e33a7f7e9a7bb95ec25113518473edab759a2ad22fb2c`
at scale 4. Baseline values were restored through the UI between scales and at
completion. The account had permission level exactly 2. De-opped Apply and K
requests were denied without changing authoritative server or disk state.
The legacy safeguard and existing join-only mob control stayed unchanged.

All observed widgets fit within the panel without overlaps. The compact browser's
single field column preserves the captured labels; the browser and footer stay
separate. Ordinary captures park the observed pointer in a margin. Two deliberate
hover captures show the complete wrapped help. Long informational banners still
truncate in the compact layout; not every individual field page has a separate
capture. This evidence does not claim otherwise.

Original files are under `editor/client/screenshots/` inside the evidence artifact:

| Original file | Evidence |
| --- | --- |
| `scale2-06-reloaded.png` | Normal editor after native Reload, revision 1 |
| `scale4-06-reloaded.png` | Compact editor after native Reload, revision 3 |
| `scale4-02-mobs.png` | Compact golem portrait and full-width Base health field |
| `scale4-03-traits.png` | Compact full-width trait field and separate controls |
| `scale2-07-wrapped-help.png` | Normal deliberate help hover |
| `scale4-07-wrapped-help.png` | Compact deliberate help hover |
| `99-compact-permission-denied.png` | Visible non-op denial; staged draft is not saved |

Runtime identity is Minecraft **1.21.1**, NeoForge **21.1.249**, Java
**21.0.13.1+2-LTS** (Eclipse Adoptium), with the standalone approved fixture.
The client is actually rendered; the world, accounts and automated input are
synthetic. Inputs use GLFW plus the production `MouseHandler.onMove` callback,
without mouse-field, rendering or configuration overrides. Logs and manifests
record server behavior; screenshots record the actual framebuffer. This is not
a manual play session or a new headless GameTest pass. No full-pack, OPAC,
restart, Store It, resource-pack/shader or cutover matrix was repeated.

## Audited condition and narrow change

The retained test.4 editor calls the vanilla full-screen background blur, adds a
full-screen dark fill, and sizes its panel to within four scaled pixels of the
window at compact GUI sizes. The earlier captures establish readable controls,
but do not satisfy the December 2 requirement to keep the world visible.

Verified candidate **0.1.0-test.6** changes only `StellarAdminScreen` presentation:
remove the full-screen blur/dim calls and cap the centered panel at 560×340 GUI
pixels, leaving at least 20 horizontal and 24 vertical GUI pixels at the reviewed
320×240 minimum. The panel, labels and controls keep their readable local backing.
Existing paging adapts to the smaller content area; actions stay in their footer.
The compact browser uses a single field column to retain complete labels. Custom
label help is word-wrapped instead of drawing a screen-wide single line.
Neither the server editor protocol nor any gameplay, permission, configuration,
Store It, persistence, trait, HUD or preset implementation is changed.

## Exact retained baseline

- `stellar-mobs-0.1.0-test.4.jar`, **142,180 bytes**, SHA-256
  `cedafcdc1168a58d2ed891586d7f94fb1ec407b8121c16bb1dc109479bf42e12`.
- Production source `d4d997b595397fa78e60774780c349df4d2c43cc`,
  [build run 46867854508](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46867854508),
  [artifact 15596059896](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46867854508/artifacts/15596059896).
- [Worn Store It transfer/full-bag/protection/reload](store-it-worn-fallback.md)
  and [duplicate-identity refusal/reload](store-it-ineligible-worn.md) remain
  retained evidence. They are not rerun or relabeled as new gameplay passes.

The hosted build gate compares all production archive entries with those exact
test.4 bytes. Only the main editor class and version metadata may change. Nested
editor classes may differ only in source line numbers. All other entries,
including network, config, gameplay, Disarm, Store It, presets and assets, must
remain byte-identical. The independent evidence fixture is excluded from the JAR.

## Focused hosted verification

Only the authorized branch's `[editor-visible]` job runs on standard free
`ubuntu-24.04`. It builds the candidate there, then compiles a separate fixture
against that packaged JAR. Target: Minecraft **1.21.1**, NeoForge **21.1.249**,
Java **21**. The existing approved standalone fixture needs no optional mod JARs;
no neighboring dependency version or private pack data is substituted.

Disposable dedicated servers and actual rendered clients exercise GUI scales
**2** (640×480 GUI) and **4** (320×240 GUI) at a 1280×960 framebuffer. Native K,
tab clicks, entity search, next arrows, wheel input, Apply and Reload use production
handlers. All five tabs have original captures. Read-only widget/layout
observations check margins and overlapping controls; paired untouched world and
editor frames compare textured side strips for unintended blur or dimming.

At each scale, the op-level-2 account stages New spawn rules On / chance 1.0,
receives a Saved acknowledgment, immediately clicks Reload, and verifies distinct
replies, revision, active server rules and persisted JSON. Original values are
restored through the same UI. A compact de-opped Apply and subsequent K request
must be rejected without changing server/disk state. Legacy protections and the
existing join-only mob control must remain unchanged.

The world, permission setup and GUI-scale selection are synthetic. The rendered
frames, input paths and production server responses are actual runtime evidence.
No separate headless GameTest suite, restart, Store It, full-pack, OPAC or gameplay
matrix is repeated. This does not authorize installation or cutover.

## Earlier test.5 attempts retained as history

The exact candidate was built in
[run 46939003395](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46939003395)
from source `d08e46377a103922b760595a7c5b9ebdc6df729b`:
`stellar-mobs-0.1.0-test.5.jar`, **142,166 bytes**, SHA-256
`4b4ff0effbb1bb7b2eab7601e93102d0127a4cd51c306c215ded6f8d09e49fc3`.
The byte comparison passed: the main screen class and two version metadata
entries changed; the nested button class differs only in source line numbers.
Every other entry is identical to exact test.4.

That workflow concluded **failure**, not a complete UI pass. Its actual client
completed all five tabs, native paging/search/wheel input, op-level-2 Apply and
immediate Reload at scale 2, and restored the baseline. Both acknowledgments
retained revision 1 and the same saved config hash, with zero observed server
ticks between save/reload observations. Its seven original scale-two frames
and complete observations are retained in artifact `15638461832`.

The subsequent scale-four screenshot timed out because the fixture required a
cached bottom-right mouse position after a GUI resize. Its diagnostic shows the
production editor, but does not establish a completed compact sequence. The
follow-up changes only this fixture capture precondition, keeps native GLFW
cursor parking, records actual cursor coordinates, and captures the original
framebuffer for manual review. It downloads the same candidate from artifact
`15639480541`, verifies fixed candidate/report hashes and runs only scale four
plus the compact non-op control. It does not rebuild production or rerun the
completed scale-two sequence. The combined manifest keeps the two runs' source
and fixture provenance separate and excludes the first compact diagnostic from
passing evidence.

The compact-only [run 46941707057](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46941707057)
completed native navigation, Apply/Reload and both non-op denials, producing eight
original frames. Its manifest correctly failed three world-strip checks: the
unchanged center cursor hovered labels and exposed a real presentation flaw,
custom help rendered as an unwrapped line across the screen. Compact browser
labels were also clipped by two narrow field columns. These are not passing
visual evidence. The complete inputs, captures and logs are retained in artifact
`15640243795`; neither failed run is relabeled green.

Test.6 addresses only those screen-layout issues. The fixture now feeds
cursor movement through the actual Minecraft `MouseHandler.onMove` callback as
well as GLFW, records the input route and requires the observed pointer to be
parked before ordinary captures. It also deliberately hovers the potion-pool
label for one original wrapped-help capture per scale. No mouse fields, production
configuration, or rendering helpers are overridden. The original side-strip
pixel gates remain strict. Because presentation code changed, the new packaged
candidate receives a fresh focused two-scale interaction check; no gameplay or
Store It suite is repeated. The completed verification is recorded above.
