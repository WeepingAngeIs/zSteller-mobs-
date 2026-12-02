# Stellar Mobs client interface

The client opens the editor with the configurable **K** key only by requesting a
server snapshot. The server is responsible for permission checks both when opening
and when applying. There is no local config-screen shortcut that grants authority.
Editor responses use `{"config": {...}, "message": "..."}` or `{"error": "..."}`.
The accepted revision remains part of every submitted draft for optimistic
concurrency checking. A denied response never opens the screen.

## Layout and controls

The verified test.6 editor removes the full-screen backdrop and keeps clear world
margins around its bounded panel. The exact change, retained evidence and hosted
verification status are recorded in [the world-visibility audit](editor-world-visibility.md).
The test.7 follow-up wraps the World/Visuals informational captions and places
their first setting label below the complete text, retaining the same panel
size, world margins and footer. See [compact banner evidence](editor-banner.md).

- **World:** automatic-spawn enable, global and nested chances, trait counts,
  health/damage caps, health factor, active/effect budgets, player-built golems,
  legacy safeguard, and server-selected theme.
- **Mobs:** searchable installed entity registry, one lazily instantiated portrait,
  base health, health/damage/speed multipliers, armor bonus, per-entity spawn chance
  and enable, and a link to that entity's modifier filters.
- **Traits:** searchable catalog with previous/next arrows and mouse-wheel
  selection, visible original icon, global state, selected-entity whitelist/deny
  entry, proc chance, cooldown, weight, range and strength. Unavailable capabilities
  are gray and have a readable explanation.
- **Potions:** searchable loaded potion registry entries with real registered
  effects, per-entry pool allow/deny and weight, plus splash radius, recipient,
  duration and amplifier bounds. This is a view of installed registry content,
  not a hard-coded vanilla list. The server revalidates its own registry.
- **Visuals:** local full/reduced/off four-frame animation, full/reduced/off
  ornaments, the focused HUD toggle, and optional Shift-held trait-name detail.

The small fixed header, tabs, content rectangle, validation line and footer occupy
separate areas. Field pages adapt to available scaled height. Browser arrows sit
in their own row above fields. Apply/Close and field-page arrows remain outside
scrollable content. The layout computes coordinates in Minecraft's scaled GUI
space. The hosted review includes a 320×240 scaled GUI. Actual framebuffer
captures establish the reviewed rendering; static layout reasoning alone is not
screenshot evidence.

Numbers are staged locally. Invalid number fields block Apply; server validation
remains authoritative. Tooltips explain units, -1 inheritance, allow-list semantics
and unsafe/unavailable capabilities. Vanilla accessible buttons and edit boxes
retain keyboard focus and narration. Readable trait names and explanations live
in the editor; the default miniboss HUD uses only icons.

## Artwork and focus bar

`TraitIcons` authors 16×16 pixel masks in Java, with four cached frames per trait
and a one-pixel white outline. There are no downloaded or copied art assets.
Alchemist is a potion vial. Yoink has a leading belly and trailing head/limbs.
Blast Off, Push and left/right side movement use distinct directional silhouettes.
Faded traits use the same silhouette and outline with gray fills; animation mode
Off uses the first frame. Themes use original blush-pink stars, lavender candy,
green floral crosses and blue elemental glints.

One server-selected `HudSnapshot` renders one focused bar; the client does not
create a boss bar per mob. Stale snapshots expire after three seconds and are
cleared on disconnect. Up to twelve icons fit in the focus row. Local ornament
Off removes decorative emissions; Reduced shows one still ornament; Full shows
both animated ornaments. The production server emits no ambient particles by
default. Optional Shift detail is off by default.

Entity portraits use the installed Minecraft entity renderer and currently loaded
resource packs. Only the selected portrait is constructed/cached, and unsupported
renderers produce a text fallback. Third-party models/textures are not bundled.

## Hosted evidence hooks

`showTab`, `selectEntity` and `selectTrait` change presentation on an already-open
screen. They do not request, authorize, save, or bypass server rules. A hosted
client harness should first use the normal permission-checked network request,
then these hooks to capture consistent scenarios. Actual run/commit/JAR details
belong in the named consolidated evidence artifact.

API references consulted: NeoForged's versioned 1.21.1 screen and key-mapping
documentation, and the upstream 1.21.1 `RegisterGuiLayersEvent`, `ClientTickEvent`
and `ClientPlayerNetworkEvent` source. No legacy mod UI or artwork was copied.

## Reviewed hosted captures

Test.7 source `401e9ea856f76876bb1ec240996140aac5c3d327` passed one compact
banner/native-input session in [run 46985598570](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46985598570).
All four original frames were reviewed: a world reference, full World warning,
full Visuals information and the native Reload result. Both captions wrap into
two complete lines without covering field labels or footer controls; 30% of the
window remains outside the panel. Server rules and saved JSON remain unchanged.
The broader test.6 matrix below is retained without being repeated.

Exact test.6 source `c1ba3de937723a314a0590b353859cceafbe6fc1` passed the focused
world-visibility and native editor flow in
[run 46947059970](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46947059970).
All 17 original frames were reviewed: all five tabs at scales 2 and 4, two
untouched world references, two intentional wrapped-help hovers, two native
Reload results and the compact non-op denial. The world remains unblurred around
the bounded panel, captured field labels are readable, and footer controls stay
separate. Compact browser fields use one column. Long information banners
truncate in those test.6 images (fixed in test.7 above), and not every individual
field page has its own capture. The exact
JAR hash, original filenames, strict pixel comparisons, permission checks and
limits are in the [world-visibility report](editor-world-visibility.md).
Gameplay/network/config/HUD/assets retain exact test.4 bytes; this UI check does
not relabel prior gameplay evidence as a fresh test.6 runtime pass.

Run [46576709888](https://github.com/WeepingAngeIs/zSteller-mobs-/actions/runs/46576709888) produced 18 original 1280×960 framebuffer captures. All were inspected. The editor's custom labels, icons and golem portrait are sharp; browser and footer controls remain separated at GUI scales 2, 3 and 4. That test.1 screen drew Minecraft's background blur before custom content, preventing the subsequent widget pass from blurring those labels and portraits. Its full-screen backdrop is superseded by the test.6 world-visibility change above. Startup toasts and hover tooltips do not cover the retained captures.

The reviewed HUD scenes show four pink animation frames, four theme palettes, a single focused bar, the potion-only Alchemist symbol and actual server-triggered Alchemist/Yoink gray states. The upward/left/right and belly-led pull icons are readable in their captured views. The scale-3 trait sidebar has a minor final-letter wrap in the selected iron-golem registry id, without overlap. Captures demonstrate these views and scales; they are not a complete interaction, accessibility or full-pack integration test. The original files, scene scope and exact JAR hash are identified in [verification status](verification-status.md).
