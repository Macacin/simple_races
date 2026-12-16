# Fairy: ability preview storyboards

Clips: `fairy_feat` (Fae Flight), `fairy_pros` (Nature's Blessing), `fairy_cons` (Fragile Form).
Scene drafts: `tools/previews/scenes/fairy_feat.json`, `fairy_pros.json`, `fairy_cons.json`. All three use `anchor [0,64,0]` as a placeholder; every other coordinate is relative to it.
Times below: **game** means game seconds from record start (the `actions` clock). **out** means video seconds (the camera, `stops` and `timeRemap` clock).
Paths are relative to `src/main/java/net/simpleraces/` unless they start with `src/` or `tools/`.

## Race setup (all fairy clips)

* **Apply the race.** `"race": "fairy"` makes the director call `ServerBridge.applyRace` (`src/director/java/net/simpleraces/director/ServerBridge.java:103-130`). That runs `DeselectProcedure`, which runs `RaceStateCleanup.reset` (`procedures/race/RaceStateCleanup.java:140-188`), and then `SelectedFairyProcedure.execute` (`procedures/SelectedFairyProcedure.java:12-36`). It is the same call `network/RaceSelectionManager.java:242` makes.
  The reset matters because it:
  * clears the flight state tags `fairy_flight_ticks`, `fairy_falling_ticks` and the exhausted/landed flags (OWNED_TAGS, `RaceStateCleanup.java:64-65`);
  * lets `SelectedFairyProcedure` zero the flight counter and set 8 max HP (`:22-28`).
  A leftover exhausted flag would ground her: no `mayfly` until she has stood for 10 s.
* **Set the skin.** `actor.keepRaceSkin` is `true` in all three scenes. That is also the director default (`Take.java:263`). `ServerBridge.java:128` writes it after the reset has cleared it (`RaceStateCleanup.java:159`).
  * With `true`, she wears the pastel-pink fairy skin (`client/RaceSkins.java:20`).
  * Without it she is a half-size copy of the account skin, which reads as a child, not a fairy.
  * The skin is a plain 64x64 player skin with no wing model, so flight has to read through motion and height.
* **Size.** Pehkui sets height 0.5 and width 0.5 (`procedures/ResizerProcedure.java:47-48`). She is 0.9 blocks tall and 0.3 wide, eye height about 0.81. Cameras stay 3-5 blocks away and low so she stays large in frame.
* **No race keys.** Only `key.simpleraces.open_select` exists (`init/SimpleracesModKeyMappings.java:24`). Flight is vanilla flight: the mechanic grants `mayfly` every tick while she has budget (`procedures/race/FairyRaceMechanics.java:132-141`). The director drives it with `key` actions:
  * double-tapping `key.jump` within 7 ticks toggles flying;
  * holding `key.jump` climbs at flyingSpeed x3 per tick;
  * holding `key.sneak` descends; `key.sprint` flies faster;
  * touching the ground ends flight.
* **Base numbers** (defaults, `configuration/SimpleRPGRacesConfiguration.java:219-223`).
  * 8 HP (4 hearts), the lowest of any race by default.
  * **Flight budget:** 10 s of actual flying. It only counts while she flies (`FairyRaceMechanics.java:63`, `:76-83`). Fly speed is 0.025, half of creative (`:139`).
  * **Exhaustion:** when the budget runs out (`:87-89`), flight is removed and she gets Slow Falling until she lands (`:97-119`), with fall damage cancelled until then (`:154-160`). The bar refills only after 10 s on the ground (`:121-131`).
  * **Falls:** otherwise x0.75 (`:161`), and none at all while she may fly (vanilla `mayfly`).
  * **Crop aura:** every 24 ticks, one extra random tick for every listed plant in a 12-block circle, 4 blocks up and down, around the block 2 below her (`:229-283`; plants `:368-390`).
    * Vanilla random tick speed 3 reaches a given block about once per 1365 ticks, so crops near her grow about 58x as fast.
  * **Animals:** they do not target her unless she struck them in the last 15 s (`:164-220`).
* **Game mode.** `survival`. Creative bypasses the budget entirely (`:150-152`).
* **HUD and composition.** All three clips use `hud:false`.
  * The viewer draws the step card on every frame (`client/gui/RaceSelectionScreen.java:697-725`). It covers x 2.5-80% and y 70-96% of the picture.
  * The flight bar (`client/renderer/OverlayRenderer.java:143-187`) and the hearts would sit under it, so no step relies on the HUD.
  * Every subject that proves a step stays in the upper 70% of the frame.
* **No deaths on camera.** The director sets `doImmediateRespawn true` (`Take.java:213-217`), so a dead actor vanishes to spawn mid-take. fairy_cons uses a blow that leaves 1 HP; fairy_feat's vindicator is defanged as a safety net.

---

## fairy_feat: Fae Flight

**In one line:** a vindicator charges a tiny fairy in a flower meadow. She double-taps into the air, hovers just out of its reach while it flails below, and strikes down at it.

### Mechanics (code facts)

* **Flight on:** with budget left, the fairy has `mayfly` (`FairyRaceMechanics.java:132-141`). Vanilla `LocalPlayer` toggles flying when jump is pressed again within 7 ticks.
* **Hover height:** holding jump after the toggle adds 0.075 per tick (vertical drag 0.6). Holding 6 / 7 / 8 / 10 ticks parks her feet at about 2.54 / 2.73 / 2.91 / 3.29 blocks. The scene holds 8, for about 2.9.
* **Out of reach:** vanilla mob melee range comes from `Mob.getAttackBoundingBox`, which inflates the attacker's box by 0.828 horizontally and **0 vertically**. A 1.95-tall vindicator cannot touch a target whose feet are above 1.95.
* **Striking down:** player reach is 3 blocks. Her eyes are at about 3.7 and the vindicator's head at about 1.9, well within it. `onAttackEntity` (`:207-220`) only marks the target, so the hit is a plain sword blow.
* **Budget used:** about 6 s of 10 (flying from game 1.1 to the end at 7.16).

### Trigger and visual evidence

* **Trigger:** `key.jump` at game 0.9 (0.1 s, a normal jump), then again at 1.1 (0.4 s). The two presses are 4 ticks apart, inside the 7-tick window.
* **Evidence:**
  * she leaves the ground and stays up with no block under her;
  * the vindicator stands right under her, axe raised, unable to connect;
  * her blow lands from above (red flash on the vindicator).
* Flight has no particles or wings in this mod. Do not add them; the empty air under her feet is the proof.

### Location and set

* **Biome and light:** a flat flower meadow (`minecraft:meadow` or a `minecraft:flower_forest` clearing) in the afternoon (`time 9000`). The sun is in the west, behind the opening camera, and gives side light later.
* **Ground:** flat grass at x -4..10, z -2..9.
  * No tall grass or bushes: a 0.9-block fairy vanishes in them.
  * Low flowers are fine, but keep pink ones out from directly behind her pastel skin.
  * A dark-oak or spruce edge as backdrop beyond z -4.
* **Foe:** a vindicator (`tag:brute`) 8 blocks east, facing west, with an iron axe and no drops. It is pinned by Slowness 255 until game 1.8, then charges at about 5.4 m/s.
  * **Safety net:** it has `attack_damage 0` and an axe with its attribute modifiers stripped. A misfired take (she fails to lift off) cannot kill the actor, which would trigger the director's immediate respawn. In a good take it never connects, so nothing on screen changes.
* **Scouting:** `scout.py find fairy_feat --biome minecraft:meadow`.

### Actor

The fairy holds an iron sword. No armor, 8 HP, facing east toward the vindicator, full flight budget.

### Shot list

| out | game | beat | camera (one move per beat) | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.5 | 0-1.5 | establish | Ground level from the south-west, 4 blocks out, tilting up as she rises, fov 50. | The tiny fairy with her sword, the vindicator far behind. Double-tap at 0.9 / 1.1: she lifts off. |
| 1.5-3.9 | 1.5-3.9 | action | One swing south to a side profile at about 7 blocks, fov 52. | The vindicator charges from 1.8 and arrives under her at about 3.4, axe raised, short of her feet. |
| 3.9-5.5 | 3.9-4.66 | proof | Slow motion 0.3x from out 4.3. The camera drops to a low angle under the pair, fov 48. | She looks down (3.7) and strikes at game 4.5 (out 5.0). The vindicator flashes red. |
| 5.5-8.0 | 4.66-7.16 | payoff | Real time. Crane up to a high three-quarter view, fov 50. | Second strike at game 5.6 (out 6.44). The vindicator still flails below her. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 1.5 (1.5) | Lift-off: feet about 2 blocks up, the vindicator still far | `actor +[0,0.45,0]` |
| 1 | 3.9 (3.9) | The vindicator right under her, axe raised, open air between its head and her feet | `tag:brute +[0,2.3,0]` (the gap) |
| 2 | 5.1 (4.54) | Her blow from above has landed; the vindicator flashes red | `tag:brute +[0,1.75,0]` |

The slow motion is 0.3x from out 4.3 to 5.5. `tickRate` is 4.

### Risks and checks on set

* **Lift-off.** If the first press does not register as a jump, or the second falls outside the 7-tick window, she stays on the ground. The vindicator then walks up and swings for 0 damage. Retake, and check `director.log` for the `key` actions.
* **Hover height.** Below about 2.0 the vindicator's box overlaps hers and it can hit her. 2.9 gives almost a block of margin. If the take shows her lower, raise the second press `dur` to 0.45.
* **Pathing.** The vindicator paths to the ground under her. If it stops 1-2 blocks short, stop 1 still shows it out of reach, but less dramatically. Keep the meadow flat and free of flowers taller than 1 block on its path.
* **Sun.** At time 9000 the opening looks east with the sun behind the camera. With shaders, check that the low-angle shot at 5.1 does not catch the sun disc.

---

## fairy_pros: Nature's Blessing

**In one line:** the fairy settles on a hay bale in a field of green sprouts. In a sun-sweeping time-lapse the wheat around her turns gold, and the crane-up reveals a perfect golden circle, 12 blocks across, in a green field.

### Mechanics (code facts)

* **Aura timing:** `onServerTick` (`FairyRaceMechanics.java:229-249`) fires for each fairy when `(gameTime + playerId) % 24 == 0` (`:237`). That is every 1.2 s, whether she stands or flies.
* **Area:** the centre is the block 2 below her (`:243`). `boostWorldPlants` (`:251-283`) walks a circle `dx² + dz² <= 144` (`:259-261`), dy -4..+4.
* **Boost:** each listed plant (`:368-390`: wheat, carrots, potatoes, beetroots, stems, berries, cocoa, nether wart, sugar cane, cave vines, Farmer's Delight crops) gets one extra `randomTick` (`:349-366`).
* **Wheat odds:** for wheat on moist farmland in a full field, vanilla growth speed is 10, halved to 5 by same-crop neighbours. Each random tick advances a stage with p = 1/6.
  * **Inside the circle:** after about 57 aura ticks (game 3 to 69), age 1 to 7 is reached by about 93% of the crops.
  * **Outside:** vanilla gives about one random tick in the same 66 s, roughly 0.17 stages, so the crops stay at age 1-2.
  * Crops need light 9 or more; raw sky light is 15 by day.

### Trigger and visual evidence

* **Trigger:** none; the aura is passive. The clip only needs her to stay in one place.
* **Evidence:**
  * the time-lapse shows the colour change spreading around her;
  * the top-down frame shows the hard round edge at 12 blocks with green wheat beyond it. That edge is something no vanilla effect produces.
* `doDaylightCycle true` in prep lets the sun and shadows sweep during the 66 game seconds, which sells the time-lapse. The director turns the cycle off again at the next take's stage 1.

### Location and set

* **Biome and light:** flat open plains (`minecraft:plains` or `minecraft:sunflower_plains`) in the morning (`time 4000`, sun high in the east behind the opening camera).
* **Ground:** at least 35x35 blocks of flat ground around the anchor. No trees or hills within about 20 blocks: the top-down frame at 38 blocks sees about 70 blocks across.
* **Prep builds the field:**
  * clears x/z ±17, y 0..5;
  * moist farmland (moisture 7 lasts far longer than a take) planted with wheat at age 1, 33x33;
  * a hay bale at the centre;
  * removes dropped items;
  * teleports the fairy onto the bale.
* **Scouting:** `scout.py find fairy_pros --biome minecraft:plains`. scout.py clamps the footprint to ±14, so check the contact sheet for flat ground out to 17.

### Actor

The fairy has empty hands. No armor, 8 HP, standing on the hay bale facing south-south-west.

* During warm-up she double-taps jump (-2.4 / -2.2) and hovers about 2.5 blocks above the bale.
* At game 1.9 she holds sneak for 0.85 s and sinks back onto the bale at about 2.65. Landing ends flight, so the budget used is about 5 s.
* A 40-s head turn (`look` from game 3.4) keeps her alive during the time-lapse.

### Shot list

| out | game | beat | camera (one move per beat) | on screen |
| --- | --- | --- | --- | --- |
| 0.0-2.7 | 0-2.7 | establish | Low, south-east, looking up at her over the young wheat. Push-in, fov 42 to 38. | She hovers above the bale and looks around (0.3), then sinks onto it (1.9-2.65). |
| 2.7-6.3 | 2.7-69 | action | Time-lapse x20 from out 3.0. One rising pull-back from 3 to 20 blocks. | The wheat around her ripens from green to gold while the shadows sweep. |
| 6.3-9.5 | 69-72.2 | proof | Real time. Crane up to a top-down view 38 blocks high, fov 58. | A golden disc of radius 12 inside the green 33x33 square, centred on her bale. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 2.7 (2.7) | She has just settled on the bale amid green sprouts | `actor +[0,0.45,0]` |
| 1 | 4.6 (35) | Mid time-lapse: wheat around her yellowing, about 5 of 6 stages | `pos [3.5,0.4,-2.5]` (wheat beside her) |
| 2 | 9.0 (71.7) | Top-down: ripe circle against the green field | `pos [12.5,0.2,0.5]` (the circle's east edge) |

* **Speed-up, not slow motion:** the `timeRemap` runs at x20 from out 3.0 to 6.3. `tickRate` 10 is only an upper bound; the director picks the actual rate from the frame time (`Take.java:336-357`).
* **Render time:** the time-lapse needs about 13 game ticks per output frame, so 99 frames take about 2-3 minutes of real time.

### Risks and checks on set

* **Random tick speed.** The contrast assumes `randomTickSpeed 3`. A world with a different value changes how green the outside stays.
* **Off-centre circle.** If she drifts during the hover and lands off the bale, the circle centres on her new spot. Check the top-down frame; the stop 2 focus assumes the bale.
* **Daylight cycle.** If a shader flickers with the moving sun, drop `/gamerule doDaylightCycle true` from prep. The circle still reads.
* **Unripe patches.** About 7% of the crops inside the circle may still be a stage short at out 6.3. That speckle is honest; do not paint it out.
* **Late frames.** Lateness of about a tick during the x20 segment is invisible, because growth is per-tick anyway.

---

## fairy_cons: Fragile Form

**In one line:** a zombie with a stone sword lunges at the half-height fairy. One blow takes 7 of her 8 HP and knocks her back. She scrambles into the air, out of reach.

### Mechanics (code facts)

* 8 max HP (`SelectedFairyProcedure.java:22-28`, config `fairy_max_health`), the lowest pool of any race by default.
* There is no incoming-damage modifier for fairies. The only fairy combat hook is outgoing (`procedures/RaceLegacyCombatEvents.java:183-185`). "Fragile" is the small HP pool.
* **The blow:** zombie base attack 3, plus 4 from the stone sword, is 7. On Normal difficulty that is unchanged.
  * It leaves her at 1 HP, half a heart.
  * Hard (x1.5 = 10.5) would kill her; Easy (4.5) would undersell it.
* She regenerates afterwards: full food and saturation 5 give vanilla fast regeneration. The clip does not claim she stays at half a heart.

### Trigger and visual evidence

* **Trigger:** the zombie is released at game 1.4 and lands its first swing as soon as it is in reach, at about game 2.0-2.2.
* **Evidence:**
  * the size gap (she is half its height);
  * the swing, a long red flash and the knockback;
  * then her retreat into the air.
* Hearts would be the textbook proof, but the step card covers them. The step texts carry the numbers.
* **Safety:** at game 2.35 the zombie is frozen again. A second blow (its attack cooldown ends near game 3.06) would kill her and trigger the immediate respawn. After the knockback she is about 2.3 blocks away, beyond its 1.28-block contact reach anyway.

### Location and set

* **Biome and light:** plains or village outskirts at dusk (`time 13000`). The sun is down, so the zombie does not burn; the iron helmet is a second guard. A village silhouette or a lone tree on the north-west horizon is welcome.
* **Ground:** flat grass at x -6..3, z -5..5. Nothing taller than ankle height: the opening camera sits 0.2 blocks off the ground.
* **Foe:** an adult zombie (`tag:brute`) 2.5 blocks south, facing her. It has a stone sword, attack_damage base 3, no loot pickup and no drops. It is pinned by Slowness 255 until game 1.4.
* **Scouting:** `scout.py find fairy_cons --biome minecraft:plains`, or `--structure minecraft:village_plains` for the outskirts.

### Actor

The fairy holds a wooden sword (a weak, honest prop). No armor, **8 HP** (`actor.health` pins it). Facing south, looking up at the zombie.

### Shot list

| out | game | beat | camera (one move per beat) | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.3 | 0-1.3 | establish | Ground level behind her right shoulder, slow push-in, fov 44 to 42. | She looks up at a zombie twice her height, 2.5 blocks away. |
| 1.3-4.15 | 1.3-2.35 | action and proof | Slow motion 0.25x from out 1.75. One arc to her west side, about 4.5 blocks, fov 40. | The zombie lunges; its sword lands at game 2.0-2.2 (out 2.75-3.55). Red flash, and she is knocked back. |
| 4.15-7.8 | 2.35-6.0 | payoff | Real time. The camera rises and pulls back to look slightly up at her, fov 52. | The zombie freezes. She double-taps (2.5 / 2.7) and climbs about 3 blocks, out of reach. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 1.3 (1.3) | Size gap: the tiny fairy before a full-size zombie | `actor +[0,0.45,0]` |
| 1 | 3.6 (2.21) | The blow has landed: red flash, knocked back | `actor +[0,0.45,0]` |
| 2 | 6.6 (4.8) | Hovering above the zombie, out of reach | `actor +[0,0.45,0]` |

* **Slow motion:** 0.25x from out 1.75 to 4.15. `tickRate` is 4.
* **Stop 1 timing:** out 3.6 (game 2.21) shows the red flash for any blow between game 2.0 and 2.21, because the flash lasts 10 ticks. If `meta.json` shows the blow later, move the stop 2-4 frames past it.

### Risks and checks on set

* **Difficulty must be Normal.** Prep sets it. Any mod that adds mob damage (attribute mods, difficulty scaling packs) can make the blow lethal; check `/attribute @e[tag=brute,limit=1] minecraft:generic.attack_damage get` on a dry run.
* **Hit timing.** The blow lands ±0.15 s around game 2.1, depending on the zombie's acceleration and the knockback geometry. Retake if it lands after 2.3: the re-freeze at 2.35 would then stop it mid-swing.
* **A second blow is lethal.** If the zombie reaches her again before the re-freeze, she dies and the actor respawns elsewhere. Retake.
* **Low camera.** At 0.2 blocks, grass tufts in front of the lens block the view. Prep does not clear them; scout a mown-looking spot.

---

## Text: proposed replacements (EN / RU)

Step texts are `gui.simpleraces.ponder.<clip>.<0|1|2>.title|desc`. The lang files are not edited here.

Width checks: each desc wraps at 230 px and shows at most 2 lines (`RaceSelectionScreen.java:698-700`). A title gets about 180 px after the "STEP n/3" badge. Every line below fits by an estimate from the default font's glyph widths.

| key | EN | RU | why |
| --- | --- | --- | --- |
| `ponder.fairy_feat.0.desc` | Double-tap jump to fly: up to 10 seconds before the wings tire. | Двойной прыжок — и фея в воздухе: до 10 секунд, пока крылья не устанут. | The current text explains neither how to fly nor the 10-s budget (`FairyRaceMechanics.java:63`, `:76-89`). |
| `ponder.fairy_pros.0.desc` | Every 1.2 s, crops within 12 blocks of the Fairy get a bonus growth tick. | Раз в 1,2 с посевы в 12 блоках от феи получают лишний такт роста. | Works standing or flying, and boosts plants, not farmland (`:229-283`). |
| `ponder.fairy_pros.1.title` | (keep: Rapid Ripening) | Быстрый рост | "Мгновенный" overstates it: wheat still needs about a minute. |
| `ponder.fairy_pros.1.desc` | (keep) | Посевы вокруг феи созревают в десятки раз быстрее обычного. | "в разы" understates a factor of about 58. |
| `ponder.fairy_pros.2.title` | Blessed Circle | Круг благословения | Stop 2 shows the 12-block edge of the aura. "Tiny Hitbox" is shown in no fairy clip, and "dodging projectiles much easier" is not a coded effect (only the 0.5 scale, `ResizerProcedure.java:47-48`). |
| `ponder.fairy_pros.2.desc` | The blessing ends 12 blocks out; crops beyond grow at normal speed. | Благословение действует в 12 блоках; дальше посевы растут как обычно. | Circular radius 12 (`:48`, `:259-261`). |

* `fairy_feat` steps 1-2 and all three `fairy_cons` steps match their clips and the code. Keep them.
* The fairy ability summaries (`gui.simpleraces.ability.fairy.*`) are accurate. Keep them.

Other text errors found (legacy select tooltip; not changed here):
* RU `fairy_select.tooltip_passive_mine_faster_in_dark.extended`: "(§a+150%§r)" should be "(§aв ~58 раз§r)": an extra random tick every 24 ticks versus vanilla's 3/4096 per tick.
