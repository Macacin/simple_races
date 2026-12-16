# Preview scene format (Preview Director)

Race ability previews are filmed in-game by the **Preview Director**, a dev-only
client tool that is compiled into the mod only with `-PpreviewDirector`. It
stages a scene, drives a free cinematic camera, and captures frames at a fixed
output frame rate while the game runs slowed down (`/tick rate`), so the video
is perfectly smooth no matter how fast the filming PC renders.

One JSON file describes one clip (`scenes/<clip>.json`, e.g. `dwarf_feat.json`).

## Coordinates

* `anchor` is the absolute world origin of the set. **Every other position in
  the file is relative to the anchor** (`[dx, dy, dz]`), so a scene can be moved
  to another location by changing only the anchor.
* Inside command strings, `@(dx,dy,dz)` is replaced with the absolute block
  coordinates `anchor + d` (integers). Example: `/setblock @(2,0,1) minecraft:anvil`.
* Yaw follows Minecraft: 0 = south (+Z), 90 = west (-X), 180 = north (-Z),
  -90 = east (+X). Pitch: positive looks down.

## Entity references

Used by `lookAt`, `attack`, `focus` and camera targets:

* `"actor"` — the filming player (the race being shown).
* `"tag:<name>"` — the nearest entity carrying scoreboard tag `<name>`
  (give it with `Tags:["<name>"]` in `/summon`).
* `"nearest:<entity_type>"` — nearest entity of that type, e.g. `nearest:minecraft:zombie`.

## Top-level fields

```jsonc
{
  "clip": "dwarf_feat",          // PreviewId clip name: <race>_feat | <race>_pros | <race>_cons
  "fps": 30,                     // output frame rate
  "duration": 8.0,               // output (video) length in seconds, 6–10 s typical
  "tickRate": 5,                 // MAXIMUM game tick rate while recording; the director measures the real cost
                                 // of one output frame (CALIB phase) and picks a slower rate when needed
  "settle": 2,                   // extra identical renders before each captured frame (lets TAA/temporal shader
                                 // effects converge); 0 in --preview takes
  "anchor": [0, 64, 0],          // absolute set origin; normally left as a placeholder: the real anchor comes from
                                 // tools/previews/locations.json (scout.py / film.py) and is passed with the run op
  "dimension": "minecraft:overworld",
  "time": 6000,                  // /time set value (daylight cycle is frozen while filming)
  "weather": "clear",            // clear | rain | thunder
  "race": "dwarf",               // race applied to the actor before the take
  "gamemode": "survival",        // survival | adventure | creative (spectator is NOT allowed)
  "actor": {
    "pos": [0, 0, 0], "yaw": 0, "pitch": 0,
    "mainhand": "minecraft:iron_pickaxe",           // optional item ids (components allowed)
    "offhand": null,
    "armor": { "head": null, "chest": null, "legs": null, "feet": null },
    "health": 20,                                    // optional
    "hotbar": ["minecraft:bread", null],             // optional hotbar slots 0..8
    "keepRaceSkin": true                             // default true: show the race skin, not the account skin
  },
  "clearRadius": 48,             // entities (except players) removed around the anchor before the take
  "keepHanging": true,           // keep paintings/item frames when clearing
  "hudLayers": [],               // extra GUI layer ids allowed when "hud" is true (vanilla bars + simpleraces:* by default)
  "prep": [ "/effect give @s minecraft:night_vision 600 0 true" ],  // run in order before warm-up
  "warmup": 1.5,                 // game seconds simulated before recording (lets mobs settle)
  "actions": [ ... ],            // timeline in GAME seconds from record start (t < 0 = during warm-up)
  "camera": { ... },             // keyframes on OUTPUT (video) seconds
  "timeRemap": [ ... ],          // optional slow motion
  "stops": [1.8, 4.0, 6.6],      // OUTPUT seconds where the in-game viewer pauses for step 1/2/3
  "focus": [ ... ],              // optional point of interest per stop (on-screen highlight)
  "grade": "neutral",            // post colour grade: neutral | warm | cool | night | dramatic
  "hud": false                   // true shows the vanilla HUD (hearts, hotbar, effect icons) — use only
                                 // when a HUD element is the clearest proof (e.g. "only 5 hearts");
                                 // chat is always hidden. The video itself must stay language-neutral:
                                 // no signs/books with text, all explanations live in the viewer callouts.
}
```

`prep` commands run as the actor with op rights; `@s` is the actor and `~ ~ ~`
is the actor position *after* it was placed at `actor.pos`. The director always
starts a take with: mob spawning, daylight and weather cycles off, command
feedback off, `/effect clear`, inventory cleared, entities other than players
within 48 blocks of the anchor removed. Put every block change a take needs
(rebuilding a mined wall, placing an anvil) into `prep` so takes are repeatable.

## Actions (game time)

All actions have `t` (game seconds since recording started; use negative
values to act during warm-up). The actor's view and hands are driven through
normal input handling, so other mods (combat animations, race key handlers)
react exactly as in real play.

| type | fields | effect |
| --- | --- | --- |
| `cmd` | `cmd` | run a command as the actor (supports `@(dx,dy,dz)`) |
| `look` | `yaw`,`pitch` **or** `lookAt` (entity ref or `[dx,dy,dz]`), `dur`, `ease` | turn the actor's head/body smoothly over `dur` seconds |
| `move` | `forward` (-1..1), `strafe` (-1..1), `sprint`, `sneak`, `jump`, `dur` | hold movement keys for `dur` seconds |
| `jump` | — | single jump |
| `attack` | `target` (entity ref) or `block` `[dx,dy,dz]` | one attack click aimed at the target (swing + hit) |
| `use` | `hand` (`main`/`off`), `dur`, optional `target`/`block` | hold the use key for `dur` seconds (bows, eating, potions, shields) |
| `mine` | `block` `[dx,dy,dz]`, optional `face` | hold attack on a block until it breaks |
| `key` | `key` (KeyMapping name, e.g. `key.jump`), `dur` | press any key binding (race ability keys) |
| `hotbar` | `slot` 0–8 | select hotbar slot |
| `tp` | `pos`, `yaw`, `pitch` | teleport the actor (relative to anchor) |
| `give` | `item`, `count`, `slot` | put an item into an inventory slot |

## Camera (output time)

```jsonc
"camera": {
  "interp": "catmull",            // catmull (smooth spline through keys) | linear
  "keys": [
    { "t": 0.0, "pos": [6, 2.5, -4], "lookAt": "actor", "lookOffset": [0, 1.2, 0], "fov": 50, "roll": 0 },
    { "t": 3.0, "pos": [3, 1.8, -2], "lookAt": [0, 1, 0], "fov": 40, "ease": "inOutSine" },
    { "t": 6.0, "pos": [1.5, 1.6, 3], "yaw": 160, "pitch": 8, "fov": 45 }
  ],
  "orbit": null,                  // optional: { "center": "actor"|[..], "radius": 4, "height": 1.6, "startDeg": 0, "degPerSec": 12 }
  "shake": 0.0                    // optional handheld noise amplitude (0–0.3)
}
```

* `pos` is the camera position relative to the anchor; it may follow an entity
  instead: `"pos": {"entity": "actor", "offset": [2, 1.5, -3]}`.
* `"pos": {"entity": "actor", "offset": [..], "relative": true}` rotates the offset
  with the entity's body yaw (a follow camera that stays behind/beside it).
* `"cut": true` on a key starts a new shot: no interpolation across the cut.
* Orientation per key: `lookAt` (entity ref or `[dx,dy,dz]`, plus `lookOffset`)
  or explicit `yaw`/`pitch`. `roll` in degrees. `fov` is the vertical FOV in degrees.
* `ease` on a key shapes the motion *into* that key. Supported: `linear`,
  `inSine`, `outSine`, `inOutSine`, `inCubic`, `outCubic`, `inOutCubic`,
  `inOutQuad`, `inOutQuint`.

## Slow motion

`timeRemap` is a list of segments in output seconds: `{"at": 3.2, "speed": 0.3}`
means from 3.2 s of video on, game time advances at 0.3× (until the next entry).
Camera keys stay on output time, so the camera keeps gliding through slow motion
(bullet-time). `"ramp": 0.4` eases into the new speed over 0.4 output seconds
(smoothstep) instead of switching instantly. The tick rate is derived from the
slowest speed in the clip, so very low speeds make the whole take slower to film.

## Stops and focus (in-game viewer)

The in-game ability viewer plays the clip, pauses ~3 s at each of the three
`stops` and shows the step title/description for that step
(`gui.simpleraces.ponder.<clip>.<0|1|2>.title|desc` in the lang files). Put each
stop on the frame that best *proves* that step (the hit landing, the effect
icon appearing, the ore breaking). `focus` lets the viewer draw a highlight ring:

```jsonc
"focus": [ { "stop": 0, "entity": "actor", "offset": [0, 1.0, 0] }, { "stop": 2, "pos": [3, 1, 0] } ]
```

## Output and tools

A take writes `sr_director/out/<clip>/take_<n>/f_00000.jpg …` (default 1280×720,
Lanczos-downscaled from the 2560×1440 framebuffer; `--preview` takes go to
`preview_<n>` at 640×360) plus `meta.json` (per-frame game time, rendered time,
partial tick, lateness, camera pose; stops as frame indices; focus projected to
normalized `u, v, r`; warnings; the scene).

Mac-side tools in `tools/previews/`:

* `dctl.py` – raw remote control (status, log, ops, run, pull).
* `scout.py` – finds anchors (`scout` op: /locate + flat-patch search using the
  scene's own footprint, camera probes and sight lines) and renders previs shots.
* `sets.json` – per-clip location recipe; `locations.json` – chosen anchors.
* `film.py` – unattended batch: anchor → take → pull to `frames/` → contact sheet
  in `review/` → `takes.json`.
* `encode.py` – grades and encodes takes into `assets/simpleraces/previews/`
  (`<clip>_720.srv`, `<clip>_360.srv`, `<clip>.json`).
