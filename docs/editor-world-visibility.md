# Admin editor: clear world margins

## Audited condition and narrow change

The retained test.4 editor calls the vanilla full-screen background blur, adds a
full-screen dark fill, and sizes its panel to within four scaled pixels of the
window at compact GUI sizes. The earlier captures establish readable controls,
but do not satisfy the December 2 requirement to keep the world visible.

Prepared candidate **0.1.0-test.6** changes only `StellarAdminScreen` presentation:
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

## Result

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

Prepared test.6 addresses only those screen-layout issues. The fixture now feeds
cursor movement through the actual Minecraft `MouseHandler.onMove` callback as
well as GLFW, records the input route and requires the observed pointer to be
parked before ordinary captures. It also deliberately hovers the potion-pool
label for one original wrapped-help capture per scale. No mouse fields, production
configuration, or rendering helpers are overridden. The original side-strip
pixel gates remain strict. Because presentation code changed, the new packaged
candidate receives a fresh focused two-scale interaction check; no gameplay or
Store It suite is repeated. Final verification remains pending.
