# Compact informational banners

## Verified result

**Passed** in [run 46985598570, attempt 1](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46985598570),
[focused job 143838324591](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46985598570/job/143838324591),
from exact source/fixture commit `401e9ea856f76876bb1ec240996140aac5c3d327`.
The eight other jobs were skipped. The passed test.6 matrix was not rerun.

- [Candidate artifact 15663125373](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46985598570/artifacts/15663125373):
  `stellar-mobs-0.1.0-test.7.jar`, **142,368 bytes**, SHA-256
  `79cf5657cc147433eba8eca2b9badf571cefcacb5b924229b307cf3614ae2e4b`.
- [Original evidence artifact 15661409478](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46985598570/artifacts/15661409478):
  ZIP **960,801 bytes**, SHA-256
  `a214345722a857f8d2a532900f1c8439b85c08c9c49c8b7b265dfe313a88a26d`.
- Downloaded archive hashes, raw JAR hash and all four original PNG hashes were
  checked. The JAR matches the build report and both actually loaded client/server
  artifacts. Runtime: Minecraft **1.21.1**, NeoForge **21.1.249**, Java
  **21.0.13.1+2-LTS**, Eclipse Adoptium; standalone approved fixture.

The manifest reports `EDITOR_COMPACT_BANNER_PASSED`, no validation failures,
**four original 1280×960 captures**, **three passing side-strip pixel comparisons**
and **five server snapshots**. All four original frames were visually reviewed.
Both complete banners appear as two readable lines, including the previously
missing endings `enabling` and `rules`. The first setting labels start at GUI
y=97, three pixels below the caption's y=94 lower boundary. The panel remains
280×192 at (20,24) in the 320×240 GUI, with 30% of the window outside it. All
observed controls fit within the panel without overlap, and the footer is clear.

The actual K request, tab clicks, next-page arrow, mouse wheel, EditBox typing,
Reload and Close succeeded. A locally staged spawn-chance value of 0.5 was never
submitted; native Reload restored the actual server snapshot. Across all five
server observations, revision stayed **0**, active rules matched saved JSON,
the legacy safeguard and existing mob control were unchanged, and disk SHA-256
stayed `07f98c69280c7b419d65e9126473f52500a2868763342a1bf0e9ec582e0d02fe`.
No Apply/save or new non-op scenario was run.

Each pixel comparison used 30,720 untouched side-strip pixels against the same
session's world reference. All compared pixels were within four RGB levels;
the largest mean absolute RGB error was 0.03277. The prior strict gates were
retained. These are observations of exposed world strips, not an assertion that
every world pixel stays identical across time or separate fixture runs.

Original files under `editor/client/screenshots/`:

| File | SHA-256 |
| --- | --- |
| `banner-00-world.png` | `a0d5d9cc7d6eb79a5bc80b60acae100ee90b28c4fce2d85dd1dace32b90432a0` |
| `banner-01-world-warning.png` | `a291201c490ac4f081d219b3c26bfe69c2156c70b77aba582333294d6792165b` |
| `banner-02-visuals-info.png` | `90a41385ed9eaa01400d160d2f054ccb068a9e81361674a129faf7cb03531601` |
| `banner-03-native-reloaded.png` | `43dad239e1e3ce9d066225e34250dccf4dcd4a2165d9f874f3b249af7581872b` |

The byte comparison against exact test.6 passed. Changed archive entries are the
main editor class, the two version metadata entries, and the nested button class's
source line numbers only. All other entries, including gameplay/network/config,
Disarm/Store It, persistence, presets, HUD and assets, are byte-identical.
Production contains no evidence fixture. Remaining scope limits are below;
this pass does not establish full-pack parity or authorize cutover.

## Confirmed retained defect

Exact test.6 source `c1ba3de937723a314a0590b353859cceafbe6fc1` passed its
[focused editor matrix in run 46947059970](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46947059970).
The [original evidence artifact 15642057298](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46947059970/artifacts/15642057298)
nevertheless shows a bounded, concrete presentation defect at GUI scale 4:

| Original file under `editor/client/screenshots/` | Complete intended banner | Visible loss |
| --- | --- | --- |
| `scale4-01-world-editor.png` | New spawns paused · review preset before enabling | The last word ends at `enabli` |
| `scale4-05-visuals.png` | Your display · saved independently of server rules | The last word ends at `rul` |

The originals' SHA-256 values are
`685d0455093e3f2ff434716b5ea55a60fc90bf6df45177ca0a4c830a2a960396`
and `8f32fb928d451b4252c3f34af1d271c420f66c4cc80b33d4fb0addbb089c4552`
respectively. No new baseline run is needed. At the start of this work, the
authorized branch was `fa54d79f8bd6d1e4b63345138f132c811e462d8d`, with no
active/queued workflow run or open issue assignment.

## Narrow candidate

Verified **test.7** replaces those two one-line truncation calls with native word
wrapping. The first field starts three GUI pixels below the full caption height.
Panel size, world margins, footer, control behavior and wording are unchanged;
the World provenance hover follows the caption's complete height. There are no
gameplay, network, permission, persistence, preset, HUD or asset changes.

The hosted build compares the packaged candidate with the downloaded exact
`stellar-mobs-0.1.0-test.6.jar`: **142,264 bytes**, SHA-256
`bf400b09b5dd3df602b4a335daa78adbc88dc5fddf6acb5275b1ff9e8e27d35c`,
[artifact 15642521686](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46947059970/artifacts/15642521686).
Only the main editor class and version metadata may change; nested editor
classes may differ only in source line numbers. Every other archive entry must
remain byte-identical. The evidence fixture is not included in the candidate.

## One hosted rendered check

The existing push workflow selects only `[editor-banner]` on the authorized
`codex/stellar-mobs-20261130` branch, on standard `ubuntu-24.04`. Minecraft
**1.21.1**, NeoForge **21.1.249**, Java **21**, Gradle **8.14.3** and the existing
standalone loopback client/dedicated-server fixture are retained. No optional
dependency or private input is introduced.

One compact (GUI scale 4, 320×240 GUI, 1280×960 framebuffer) session opens the
actual permission-checked editor using K, captures both complete banners, clicks
the native tab and page controls, uses the mouse wheel and actual EditBox input,
then discards the unsubmitted draft with native Reload and closes the screen.
The server observer must retain the same revision, active rules, saved JSON,
legacy safeguard and existing mob control throughout. No Apply is submitted.

The four original frames are `banner-00-world.png`,
`banner-01-world-warning.png`, `banner-02-visuals-info.png` and
`banner-03-native-reloaded.png`. Read-only font and field-bound observations
check that the full text wraps into two lines without overlapping labels; actual
framebuffers establish visual readability. The same strict side-strip pixel
gates verify that the exposed world stays clear.

The world, account and automated input are synthetic; Minecraft rendering,
packaged mod behavior and server observations are real. This is not a manual
play session, full-pack test or headless GameTest run. Normal-scale, non-op,
Apply/save, compact help, gameplay, Store It and restart matrices retain their
previous evidence and are not repeated. No installation or cutover is authorized.

## Packaging failure retained as history

The first [run 46985090692](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46985090692),
source `37d987422808ebf1c06b0c41abbadd6c6e044fde`, compiled the production
code but the exact version gate rejected the archive: the Gradle/JAR version was
test.7 while both literal mod metadata declarations still said test.6. The
rendered client step was skipped and no successful candidate artifact or original
frame was delivered. Its [failure evidence artifact 15662070703](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46985090692/artifacts/15662070703)
is retained as failure. The correction changes only the two version declarations
and the evidence mod's dependency upper bound to include test.7. The exact
version and byte-identity gates remain unchanged; this is a diagnosed packaging
correction, not a blind retry or a repeated passing matrix.

The corrected package and completed rendered check are identified above. The
failed packaging attempt remains failed and contributes no runtime coverage.
