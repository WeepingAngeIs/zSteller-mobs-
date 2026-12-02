# Compact informational banners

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

Prepared **test.7** replaces those two one-line truncation calls with native word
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

The four planned original frames are `banner-00-world.png`,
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

## Result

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

Hosted packaging and the single rendered check are pending. This prepared source
is not yet a verified JAR. Results must identify the exact source, JAR digest,
run, original captures and any remaining coverage limits.
