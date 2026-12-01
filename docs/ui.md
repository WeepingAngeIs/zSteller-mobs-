# Stellar Mobs client interface

The client opens the editor with the configurable **K** key only by requesting a
server snapshot. The server is responsible for permission checks both when opening
and when applying. There is no local config-screen shortcut that grants authority.
Editor responses use `{"config": {...}, "message": "..."}` or `{"error": "..."}`.
The accepted revision remains part of every submitted draft for optimistic
concurrency checking. A denied response never opens the screen.

## Layout and controls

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
space, including the normal minimum 320×180 GUI size. Hosted screenshots are
required to verify actual rendering; static layout reasoning is not screenshot
evidence.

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
