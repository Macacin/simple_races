# Dwarf: ability preview storyboards

Clips: `dwarf_feat` (signature slot, re-themed to **Eyes of the Deep**), `dwarf_pros` (Lord of the Depths), `dwarf_cons` (Poor Archer • 5 ♥).
Scene drafts: `tools/previews/scenes/dwarf_feat.json`, `dwarf_pros.json`, `dwarf_cons.json`. All three use `anchor [0,64,0]` as a placeholder; every other coordinate is relative to it. Two of them need a specific absolute height, noted per clip.
Times below: **game** means game seconds from record start (the `actions` clock). **out** means video seconds (the camera, `stops` and `timeRemap` clock).
Paths are relative to `src/main/java/net/simpleraces/` unless they start with `src/`.

## Race setup (all dwarf clips)

* **Apply the race.** Run `/classreset` first (`command/ClassresetCommand.java:20-28` calls `DeselectProcedure.execute(player, true)`, which runs `RaceStateCleanup.reset`, `procedures/race/RaceStateCleanup.java:140-188`). Then call `SelectedDwarfProcedure.execute(player)` server-side (`procedures/SelectedDwarfProcedure.java:13-32`). It refuses when a race is already selected (`:18`, `:28-31`). This is the same call `RaceSelectionManager.applyRace` makes (`network/RaceSelectionManager.java:235-237`, private). It sets max health to 10 (`:20-25`, `DWARF_MAX_HEALTH` at `configuration/SimpleRPGRacesConfiguration.java:189`).
* **Set the skin.** Set `keepRaceSkin = true` after the reset, which clears it (`RaceStateCleanup.java:159`). The only setter is `network/SetRaceSkinPreferenceMessage.java:29-31`, so the director has to do the same. With `true`, `mixin/client/AbstractClientPlayerSkinMixin.java:25-50` renders the bearded dwarf skin (`client/RaceSkins.java:15`). No dwarf clip uses a helmet, so the beard stays readable.
* **Size.** Pehkui scales height and width to 0.8 (`procedures/ResizerProcedure.java:22-25`, `:38-39`). `compat/PehkuiCompat.java:30-36` only touches HEIGHT and WIDTH, so jump height and reach are unchanged. The dwarf stands about 1.44 blocks tall with his eye at about 1.30. The reset first puts the scale back to 1.0 (`RaceStateCleanup.java:185`); a warm-up of at least 2 s lets it settle. Camera distances below assume the small size.
* **No race keys.** Only `key.simpleraces.open_select` exists (`init/SimpleracesModKeyMappings.java:24`). Every dwarf mechanic runs off vanilla input:
  * movement (going underground or below Y=0);
  * `key.attack` (the `mine` action);
  * `key.use` (drawing a bow or loading a crossbow).
* **Tick wiring.** `RaceMechanicsProcedure.onPlayerTick` (`procedures/RaceMechanicsProcedure.java:46-63`) calls `execute` (`:182-189`), then `RaceDelegateDispatcher.handleEntity` (`procedures/race/RaceDelegateDispatcher.java:75-84`), then `DwarfRaceMechanics.execute` with the **feet** Y, every server tick.
* **Base numbers (all in `procedures/race/DwarfRaceMechanics.java` unless noted).**
  * Resistance I (20% less damage) is applied **always**, not only underground (`:51-57`, config `:190`).
  * **Underground** means two things:
    * no sky is visible from the eye block;
    * in the 5x5 columns around the eye, at least 15 columns have 4 or more blocks above, and the total depth is at least 150 (`:24-27`, `:71-103`).
  * Underground gives Speed I and Haste I (`:46-49`, `:66-68`).
  * Underground **and** feet Y < 0 gives Haste II and Night Vision (`:41-43`, `:59-64`).
    * Night Vision is applied for 260 ticks and topped up below 220, so it is always at full strength and never flickers.
    * It is removed the tick the condition fails (`procedures/race/RaceEffects.java:16-19`, `:62-69`).
  * All these effects are hidden: no particles, no icon (`RaceEffects.java:81`). The only visible markers are HUD-only:
    * the "Underground" effect icon, amplifier 1 below Y=0 (`procedures/race/RaceStatusEffectHandler.java:23-25`, `:31`, `:59-60`);
    * the rock-frame screen overlay (`client/renderer/OverlayRenderer.java:36`, `:79-80`).

    So every dwarf clip uses `hud: false` and proves its point in the world.
  * **Bow** (BowItem only): the draw charge is multiplied by 0.3 (`:105-118`). Vanilla power is (x² + 2x) / 3 with x = charge / 20:

    | draw | power | arrow speed |
    | --- | --- | --- |
    | 1.0 s | 0.23 | 0.69 b/t |
    | 1.8 s | 0.42 | 1.25 b/t |
    | normal full power | 1.00 | 3.00 b/t |

    A full-power dwarf shot needs a 67-tick draw (3.35 s). A draw under 10 ticks fires nothing.
  * Arrow spread: ±0.175 horizontal and ±0.1225 vertical is added to the velocity (`:120-153`). Crossbow bolts get x0.3 velocity and ±0.225 / ±0.135 spread (`:155-176`).
  * While drawing a bow or loading a crossbow (`:178-212`):
    * Nausea (80 ticks), re-applied every 5 ticks;
    * Mining Fatigue II (60 ticks), every 20 ticks;
    * a server-side aim jitter of ±4° yaw and ±2.5° pitch every 3 ticks. The dwarf's own client never sees the jitter; only his arrows do.
  * **Hooks** in `RaceMechanicsProcedure.java`:
    * `onDwarfShoot` at HIGH priority (`:191-194`);
    * arrow and crossbow spawn (`:196-205`);
    * aiming (`:217-220`).
* **Game mode** is `survival` in all three clips (mining, drops, damage).

## Flags for the owner

1. **Master Craftsman (the `smith` signature slot) is not implemented.**
   * There is no anvil, smithing or enchanting code anywhere in `src/main/java`. A grep for Anvil, AnvilUpdateEvent, AnvilRepairEvent and smithing finds only `compat/NtglCompat.java`'s "Gunsmithing" comment.
   * Three texts promise features that do not exist:
     * `ability.dwarf.smith.*`;
     * all three `ponder.dwarf_feat.*` steps;
     * the legacy tooltip `dwarf_select.tooltip_dwarves_are_stout_skilled_craft(.extended)` ("Unlimited anvil uses", "interchangeable enchants").
   * This storyboard re-themes the signature slot to the dwarf's strongest real and filmable mechanic: the darkness lifting below Y=0 (Night Vision, Speed, Haste II).
   * If smithing is implemented later, re-shoot `dwarf_feat`. Show the forged item in the world; an anvil GUI is not language-neutral.
2. `dwarf_feat` and `dwarf_pros` both use the "underground below Y=0" branch. They are split by proof:
   * feat: the cave lighting up the moment the feet cross Y=0;
   * pros: the Haste II mining rate.
3. `ponder.dwarf_cons.2.desc` claims a "lower jump height". This is false: Pehkui only scales HEIGHT and WIDTH (`compat/PehkuiCompat.java:30-36`).
4. `ponder.dwarf_cons.1` says "Cannot Use Bows". Bows work, at reduced power.
5. `effect.simpleraces.underground.description.1` "Increased damage resistance" sits on the underground icon. Resistance is unconditional; underground actually adds Speed I and Haste I.
6. `message.simpleraces.dwarf.no_bow` is never used in code.

---

## dwarf_feat: Eyes of the Deep (signature, re-themed)

**In one line:** a dwarf steps off a lantern-lit ledge into a black dripstone cave. The instant his feet drop below Y=0 the whole cavern lights up. He strides to an ore he can now see and cracks it in three ticks.

### Mechanics (code facts)

* Below Y=0 underground (`subzero`, `DwarfRaceMechanics.java:41-43`) he gains:
  * Night Vision (`:59-61`, applied by `RaceEffects.refreshNightVision`, `RaceEffects.java:62-65`);
  * Haste II (`:60`, `:66-68`).
* The test uses the feet Y passed in at `RaceMechanicsProcedure.java:62`. The first server tick with feet below 0 switches it on.
* The 260-tick Night Vision is above vanilla's 200-tick fade window, so its strength is 1.0 at once. Visually this is a **hard switch**, not a fade.
* Above Y=0 the same tick removes it (`DwarfRaceMechanics.java:62-63`, `RaceEffects.java:67-69`).
* Speed I is active the whole time underground (`:46-49`).
* Ore break: deepslate diamond ore (hardness 4.5) with a netherite Efficiency V pickaxe under Haste II mines at (9 + 26) x 1.4 = 49 speed. That is 0.36 per tick: **3 ticks**.

### Trigger and visual evidence

* **Trigger:** walking off the ledge (`move`, i.e. `key.forward`). No key or command fires the effect.
* **Evidence:**
  * the whole frame goes from black to fully lit in one frame;
  * the ore wall at z=8, invisible at stop 1, is plainly visible at stop 2;
  * the diamond ore pops after a single short swing.

### Location and set

* **Biome:** `/locate biome minecraft:dripstone_caves`. Pick a cavern that crosses Y=0.
* **`anchor.y` must be exactly 0 (absolute).** The ledge top is the anchor height, so the 2-block drop takes his feet to Y=-2.
* **Anchor x/z:** choose them so +Z points into the open cave and there are at least 4 blocks of rock overhead everywhere (the underground test above).
* **Prep builds the set** (repeatable every take):
  * air box above the ledge: x -4..4, y 0..3, z -5..0;
  * air box for the lower cave: x -4..4, y -2..3, z 1..7;
  * dripstone-block ledge with its top at 0, x -2..2, z -5..0;
  * tuff floor whose top is at -2;
  * deepslate wall at z=8 with diamond ore `[1,-1,8]`, gold `[-1,0,8]`, iron and redstone ore;
  * two stalagmites;
  * one lantern at `[-2,0,-2]`.
* **Light:** the lantern is the only light. It lights the ledge (level about 11 at the dwarf) and fades to 0 before the ore wall. Keep lava, glow lichen and torches out of the shot, or there is no dark baseline.

### Actor

* Dwarf (keepRaceSkin), 10 HP, no armor.
* Main hand: `netherite_pickaxe` with Efficiency 5.
* Start: `[0.5, 0, -0.5]`, yaw 0, pitch 15, 1.5 blocks from the ledge edge, facing the drop.

### Shot list

| out | game | actor | camera |
| --- | --- | --- | --- |
| 0.0-2.6 | 0.0-2.6 | Peers left (0.2), right (1.1), then down into the void (1.95-2.35). | Low front-3/4 from above the drop, slow push-in, fov 50 to 44. Lantern rim light behind him. |
| 2.6-4.8 (x0.35) | 2.6-3.37 | Steps off (2.6). Feet below 0 at about 2.95, Night Vision on (out about 3.6). Lands at about 3.35. | Eases back, then cranes up and wide to reveal the cavern (fov 58). |
| 4.8-6.5 | 3.37-5.07 | Turns to the ore (3.55). Walks about 3.5 blocks with Speed I (3.95-4.7). | Swings across the cave to a low side angle by the ore wall. |
| 6.5-7.7 (x0.4) | 5.07-5.55 | Mines the diamond ore (5.15, breaks about 5.30). The gem pops out. | Holds on the dwarf and the ore (fov 42). |
| 7.7-9.0 | 5.55-6.85 | Mines the gold ore (5.6), glances around the lit cave (6.0). | Slow drift, fov 40. |

### Stops, slow motion, focus

| stop | out (game) | on screen | callout (EN / RU) |
| --- | --- | --- | --- |
| 1 | 2.4 (2.40) | The dwarf on the lit ledge, looking down into black nothing. | **Into the Dark / Во тьму:** "Above Y=0 a dwarf sees no better than anyone: the cave is black." |
| 2 | 4.6 (3.30) | Just before landing. The whole cavern is lit: stalagmites, floor, the ore wall. | **Eyes of the Deep / Глаза глубин:** "Below Y=0 the darkness lifts at once: a dwarf gains Night Vision." |
| 3 | 7.15 (5.33) | The diamond ore has burst after one short swing; particles and the gem in the air. | **Nothing Hides / Ничто не скроется:** "Speed and Haste II: ore spotted in the dark is mined in moments." |

* **Slow motion:** x0.35 over the step-off and reveal (out 2.6-4.8); x0.4 over the ore break (6.5-7.7). `tickRate` 4, so the PC must render about 17 fps.
* **Focus:**
  * stop 1: the actor's chest;
  * stops 2 and 3: the diamond ore face `[1.5,-0.5,8.0]` ("now you can see it", then "gone in one swing").
* **Callout clearance:** all stop frames keep the dwarf's torso and head and the ore wall in the upper 70% of the frame, clear of the bottom-left callout.

### Risks and checks on set

* **Night Vision under shaders.**
  * Vanilla's lightmap reads Night Vision from `minecraft.player`, so the reveal works with any camera.
  * Iris computes its `nightVision` uniform from `getCameraEntity()`. If the director camera is not the actor (or not a LivingEntity), Photon may keep the cave dark.
  * Check on a test take. If the shader ignores it, film this clip without shaders; grade `dramatic` carries the mood.
* **Dark baseline.** Set video brightness to Moody. Under Photon, ambient light may lift light-0 areas: check stop 1 really reads as dark.
* **Anchor.** `anchor.y` must be 0. Too high and no Y<0 crossing happens; too low and Night Vision is already on at stop 1.
* **The drop.** It depends on walk momentum: he lands 1.3-1.8 blocks past the edge. The `mine` at 5.15 assumes he ends within reach (about 1.5 blocks) of `[1,-1,8]`.
* **Carving.** The prep air boxes may cut natural dripstone near the set; scout a cavern where that does not show.
* **Mining speed changes.** A modpack change to mining speed or block hardness (for example Apothic Attributes) changes the 3-tick break.

---

## dwarf_pros: Lord of the Depths

**In one line:** below Y=0 the dwarf hacks a 2x2 tunnel four blocks deep, one swing per block, 16 blocks in 1.8 s. He breaks into a glowing amethyst geode and steps in.

### Mechanics (code facts)

* Haste II below Y=0 underground (`DwarfRaceMechanics.java:41-43`, `:59-60`, `:66-68`). Haste I and Speed I anywhere underground (`:46-49`).
* Vanilla break speed for a netherite Efficiency V pickaxe is (9 + 26) x Haste. A block breaks instantly when speed / hardness / 30 >= 1:

  | | speed | hardness 1.5 (tuff, amethyst block) | smooth basalt (1.25), calcite (0.75) | per block |
  | --- | --- | --- | --- | --- |
  | Haste II (dwarf below Y=0) | 49 | 1.09 per tick: instant | instant | 1 tick |
  | Haste I (dwarf above Y=0) | 42 | 0.93: 2 ticks | | 2 ticks + 5-tick re-swing delay |
  | no Haste (any other race) | 35 | 0.78: 2 ticks | | 2 ticks + 5-tick re-swing delay, about 7 ticks |

  An instant break sets no re-swing delay, so the next block starts at once. So the 16-block tunnel takes about 1.8 s here and about 5.6 s for anyone else with the same pickaxe.
* Deepslate (3.0) gains almost nothing (2 vs 3 ticks). The callout therefore names tuff and basalt, not deepslate.

### Trigger and visual evidence

* **Trigger:** `key.attack` through 16 `mine` actions, 0.12 s apart.
* **Evidence:**
  * each block vanishes on its first swing, and the swing is visibly short (Haste II cuts the swing from 6 to 4 ticks);
  * the tunnel grows faster than a normal mining rhythm;
  * the breach reveals the purple geode.

### Location and set

* **Geode:** an amethyst geode with `anchor.y <= -10` absolute (geodes generate down to Y=-58).
  * Find one while scouting, or run `/place feature minecraft:amethyst_geode` once while scouting. It is random, so it never goes in prep.
* **Anchor:** choose it so the dwarf stands in an approach chamber with the geode wall straight south (+Z):
  * z=1: host rock;
  * z=2: smooth basalt;
  * z=3: calcite;
  * z=4: amethyst;
  * hollow from z=5 at x 0..1, y 0..1.
* **Prep:**
  * re-carves the 8x4x6 chamber (x -3..4, z -5..0) with a deepslate floor;
  * fills only air pockets around the tunnel (`keep`);
  * rebuilds the 2x2x4 plug: tuff, smooth basalt, calcite, amethyst block (all hardness 1.5 or less);
  * re-hangs an amethyst cluster and a large bud on the plug's inner face. They pop when their support is mined.
  * If the hollow starts at another depth, move the plug fills or the anchor.
* **Light:** amethyst buds glow (light 1-5), and below Y=0 the dwarf has Night Vision anyway, so the shot is bright.

### Actor

* Dwarf (keepRaceSkin), 10 HP, no armor.
* Main hand: `netherite_pickaxe` with Efficiency 5.
* Start: `[1.0, 0, 0.6]`, centred on the 2-wide plug, yaw 0.

### Shot list

| out | game | actor | camera |
| --- | --- | --- | --- |
| 0.0-0.9 | 0.0-0.9 | Sizes up the wall (look 0.3). | Rear-3/4 left, in the chamber (fov 46). |
| 0.9-3.0 (x0.3) | 0.9-1.53 | First four swings: z=1 gone, one block per swing (1.00-1.36). | Pushes in on the wall face (fov 40). |
| 3.0-5.2 (x0.6) | 1.53-2.85 | z=2, 3 and 4 gone (1.48-2.80). The last amethyst block breaks at 2.80 and the crystals pop. | Rises behind his shoulder, looking down the growing tunnel. |
| 5.2-6.6 (x0.3) | 2.85-3.27 | Breach open, purple light; steps in (3.05). | Swings onto the tunnel axis behind him. The opening frames him against the geode. |
| 6.6-8.5 | 3.27-5.17 | Walks about 2 blocks in, looks up into the geode (3.6). | Slow push toward the opening (fov 40). |

### Stops, slow motion, focus

| stop | out (game) | on screen | callout (EN / RU) |
| --- | --- | --- | --- |
| 1 | 1.5 (1.08) | First swing: the top-left tuff block has just vanished, debris flying, the pick at the end of a short swing. | **Below Y=0 / Ниже нуля:** "Deep underground below Y=0, a dwarf mines with Haste II." |
| 2 | 4.0 (2.13) | Mid-flurry: two layers gone, the third crumbling, the tunnel visibly deepening. | **Stone Melts / Камень тает:** "With an Efficiency V pickaxe, tuff and basalt break in one swing." |
| 3 | 5.35 (2.90) | The last amethyst block just broke. A purple hollow opens beyond the dwarf, framed by the tunnel. | **Breakthrough / Прорыв:** "A 2×2 tunnel four blocks deep in two seconds — straight into a geode." |

* **Slow motion:**
  * x0.3 over the first swings (out 0.9-3.0) and over the breach (5.2-6.6);
  * x0.6 over the flurry;
  * `tickRate` 4, about 20 fps needed.
* **Focus:**
  * stop 1: the first broken block `[0.5,1.5,1.0]`;
  * stop 2: the tunnel `[1.0,1.0,2.5]`;
  * stop 3: the breach `[1.0,1.0,5.0]`.

### Risks and checks on set

* **Mine re-aim time.** The `mine` action must re-aim within about 2 ticks. If it eases the aim, widen the spacing to 0.15-0.2 s and retime stop 2.
* **Below Y=0 is required.** Above it the plug takes 2 ticks plus the delay per block and the clip loses its point. Check the hidden Haste II with a test break before filming.
* **Modpack.** Mining-speed or hardness changes break the instant-mine threshold (needs speed/hardness/30 >= 1).
* **Geode alignment.** The hollow behind the plug may be uneven. Keep the tunnel floor level with the hollow's floor, or he bumps at the threshold.
* **Drops.** 16 item drops pop out. He walks over them (pickup animation); harmless.
* **Combat mods.** `maledictom_combat` and NotEnoughAnimations change the swing look, not the break logic. Confirm a pickaxe left-click on a block still mines.

---

## dwarf_cons: Poor Archer • 5 ♥

**In one line:** the dwarf and a skeleton face off with the same bow across 14 blocks. His view swims as he draws, and his weak arrow drops into the rock below the skeleton's feet. The skeleton's arrow flies straight and hits him.

### Mechanics (code facts)

* **The draw.**
  * The dwarf draws 1.8 s (36 ticks). x0.3 gives charge 10, power 0.42, so the arrow leaves at 1.25 b/t instead of the 3.0 b/t any other race gets (`DwarfRaceMechanics.java:105-118`).
  * If the release lands one tick late: charge 11, power 0.47, 1.40 b/t.
* **The miss.**
  * Random spread (`:146-152`) plus at most one server-side jitter step (`:206-211`) go on top.
  * Aimed at the skeleton's knees (14 blocks out, 4 up), the arrow meets the outcrop face 12.5 blocks out after about 11 ticks. It hits at y 1.2-2.0 nominally, about 3.9 in the worst case, always below the rock top at 4.
* **The sway.** Nausea every 5 ticks while drawing (`:194-197`) builds the vanilla screen warp. Intensity rises 1/150 per tick, to about 0.22 at release: a slow rotating stretch of about 4%. Mining Fatigue II is applied too (`:199-204`; not visible).
* **The counter-shot.**
  * The skeleton uses the vanilla bow on Hard: target pick, 20-tick draw, 1.6 b/t arrow, inaccuracy 2.
  * Damage is about 3-5. Resistance I (`:51-57`) leaves 2.4-4 of the dwarf's 10 HP.
* **Fairness.** The callout says a full-power shot needs a 3x longer draw (67 ticks). Bows are usable, just weak and wild; crossbows suffer the same (`:155-176`).

### Trigger and visual evidence

* **Trigger:** `key.use` held 1.8 s (`use` action). A slow 1.6 s aim drift during the draw keeps the client sending its rotation every tick. That bounds the server-side jitter to one step, so the arrow lands where the shot list needs it.
* **Evidence:**
  * the world warps while he draws (Nausea);
  * his arrow arcs low and sticks into the rock face under an untouched skeleton;
  * the skeleton's return arrow hits him: red flash, knockback.

### Location and set

* **Biome:** `minecraft:windswept_hills` (alt: `stony_shore`).
  * A naturally flat grassy lane runs 12 blocks east from the anchor to a rock outcrop (prep builds it: 3x5, grass top at y=4, andesite and cobble accents).
  * Late afternoon (time 10800). The sun is behind the dwarf and front-lights the skeleton.
* **Prep:**
  * trims everything above the lane (air fill) and patches holes (`keep`);
  * builds the outcrop;
  * summons the skeleton 14 blocks east on its top. It is tag `foe`, has a chainmail helmet so it does not burn, NoAI until game 1.4, `movement_speed 0`, knockback resistance 1 and follow range 32. With speed 0 it aims, draws and strafes in place and never leaves the rock.
  * `/difficulty hard`.

### Actor

* Dwarf (keepRaceSkin), 10 HP, no armor.
* Main hand: `bow`. 16 arrows in inventory slot 9 (`give` at game -1.0).
* Start: `[0.5, 0, 0.5]`, yaw -90 (east), pitch -8.

### Shot list

| out | game | actor | camera |
| --- | --- | --- | --- |
| 0.0-1.9 | 0.0-1.9 | Raises the bow (look 0.25). Draw starts at 0.5. Skeleton AI on at 1.4. | Low front-3/4, arcing round his side (out 1.4) to behind his right shoulder. |
| 1.9-5.3 (x0.3) | 1.9-2.92 | Full draw with the view swimming. Release at 2.3 (out 3.23). The arrow arcs low and sticks in the rock face at about 2.87 (out 5.13). The skeleton turns and draws. | Settles behind the right shoulder, then a slow long-lens push (fov 32 to 28). The dwarf sits centre-left, large; the rock, arrow and skeleton centre-right. |
| 5.3-9.0 | 2.92-6.62 | Skeleton fires. The hit lands at game 3.0-5.0, typically about 3.6 (out about 6.0). Dwarf flashes red and is knocked back. A second shot about 2 s later. | Same composition, slight pull-back to leave room for the knockback. Built to stay valid whenever the random hit lands. |

### Stops, slow motion, focus

| stop | out (game) | on screen | callout (EN / RU) |
| --- | --- | --- | --- |
| 1 | 3.0 (2.23) | Full draw a tick before release, frame visibly warped, skeleton on the rock beyond. | **Shaky Aim / Дрожащий прицел:** "Drawing a bow or crossbow makes a dwarf dizzy: his vision swims." |
| 2 | 5.25 (2.905) | The dwarf's arrow quivering in the rock face below the skeleton's feet; the dwarf large in the foreground. | **Falls Short / Недолёт:** "A normal draw fires a feeble, wandering arrow; full power takes 3× longer." |
| 3 | 6.0 (3.62), placeholder | The skeleton's arrow strikes the dwarf: red flash, knockback. | **Outgunned / Проигранная дуэль:** "With only 5 hearts, a dwarf loses ranged duels — close in instead." |

* **Slow motion:** x0.3 from just before the release to the arrow landing (out 1.9-5.3). Normal speed for the counter-shot, whose timing is random. `tickRate` 4.
* **Focus:**
  * stop 1: the actor (bow and head);
  * stop 2: the expected impact zone `[13.0,1.9,0.5]` (the arrow lands within ±1.7 blocks sideways);
  * stop 3: the actor.

### Risks and checks on set

* **Stop 3 timing.** The skeleton's target pick is random, so the hit lands at game 3.0-5.0. Retime stop 3 to the red-flash frame using `meta.json` game time. Retake if the skeleton misses twice.
* **Stop-1 proof.** The Nausea warp is subtle (about 4%) and needs the Distortion Effects slider at 100%. The director's camera must keep vanilla's projection warp: it is applied in `GameRenderer.renderLevel`, whatever the camera entity.
* **Overflight.** About 1-3% of takes, the arrow clears the rock top (top of the spread plus a late release). Retake.
* **Release tick.** A one-tick-late release (charge 11, 1.40 b/t) is still short of the top.
* **Combat mod.** `maledictom_combat` must not change bow handling or the `ArrowLooseEvent` charge.
* **Difficulty.** Hard must be set; on Normal the skeleton draws every 40 ticks.

---

## Text: proposed replacements (EN / RU)

The step texts are `gui.simpleraces.ponder.<clip>.<0|1|2>.title|desc`. The cards are `gui.simpleraces.ability.dwarf.<slot>.title|summary` (`client/gui/RaceCatalog.java:87-91`, `:180-189`). The lang files are not edited here.

Lengths are checked against the viewer:
* callout description: wrap at 230 px, 2 lines max (`client/gui/RaceSelectionScreen.java:698-703`);
* step title: about 180 px after "STEP n/3" (`:713-718`);
* card summary: 2 lines at 336 px (`:539-544`).

| key | EN | RU | why |
| --- | --- | --- | --- |
| `ability.dwarf.smith.title` | Eyes of the Deep | Глаза глубин | Smithing perks do not exist in code. Re-theme the signature to the real Y<0 effects (`DwarfRaceMechanics.java:41-68`). |
| `ability.dwarf.smith.summary` | Deep underground below Y=0, a dwarf gains Night Vision, Speed and Haste II. | Глубоко под землёй, ниже Y=0, дварф получает Ночное зрение, Скорость и Спешку II. | Anvils, durability and "subterranean edge" are all unimplemented. |
| `ability.dwarf.underground.summary` | Underground: Speed and Haste I, Haste II below Y=0. Always takes 20% less damage. | Под землёй — Скорость и Спешка I, ниже Y=0 Спешка II. Урон всегда меньше на 20%. | Resistance is unconditional (`:51-57`); Speed I was missing (`:46-49`). Night Vision moves to the signature. |
| `ability.dwarf.nobow.summary` | Only 5 hearts (80% scale). Aiming a bow or crossbow blurs vision; shots fall short. | Всего 5 сердец (рост 80%). Прицел из лука и арбалета мутит взгляд, стрелы не долетают. | Crossbows are hit too (`:155-176`, `:190`); the main effect is the x0.3 charge (`:115`). |
| `ponder.dwarf_feat.0.title` | Into the Dark | Во тьму | Stop 1 is the dark baseline. |
| `ponder.dwarf_feat.0.desc` | Above Y=0 a dwarf sees no better than anyone: the cave is black. | Выше Y=0 дварф видит не лучше других: в пещере темно. | Replaces the anvil text (no such feature). |
| `ponder.dwarf_feat.1.title` | Eyes of the Deep | Глаза глубин | |
| `ponder.dwarf_feat.1.desc` | Below Y=0 the darkness lifts at once: a dwarf gains Night Vision. | Ниже Y=0 тьма сразу отступает: дварф получает Ночное зрение. | `:59-61`. Hard switch, no fade (`RaceEffects.java:16-19`). |
| `ponder.dwarf_feat.2.title` | Nothing Hides | Ничто не скроется | |
| `ponder.dwarf_feat.2.desc` | Speed and Haste II: ore spotted in the dark is mined in moments. | Скорость и Спешка II — и найденная во тьме руда уже добыта. | 3-tick deepslate ore break, Speed I walk. |
| `ponder.dwarf_pros.0.title` | Below Y=0 | Ниже нуля | "Deep underground" alone is not enough: Haste II needs Y<0. |
| `ponder.dwarf_pros.0.desc` | Deep underground below Y=0, a dwarf mines with Haste II. | Глубоко под землёй, ниже Y=0, дварф копает со Спешкой II. | `:41-43`, `:60` |
| `ponder.dwarf_pros.1.title` | Stone Melts | Камень тает | |
| `ponder.dwarf_pros.1.desc` | With an Efficiency V pickaxe, tuff and basalt break in one swing. | С киркой «Эффективность V» туф и базальт ломаются с одного удара. | The old text says deepslate and ores shatter "far faster": deepslate gains 1 tick. The instant break needs Efficiency V and hardness 1.6 or less. |
| `ponder.dwarf_pros.2.title` | Breakthrough | Прорыв | Night Vision moved to `dwarf_feat`. |
| `ponder.dwarf_pros.2.desc` | A 2×2 tunnel four blocks deep in two seconds — straight into a geode. | Тоннель 2×2 на четыре блока за две секунды — прямо в жеоду. | What stop 3 shows: 16 blocks in 1.8 s. |
| `ponder.dwarf_cons.0.title` | Shaky Aim | Дрожащий прицел | |
| `ponder.dwarf_cons.0.desc` | Drawing a bow or crossbow makes a dwarf dizzy: his vision swims. | Натягивая лук или арбалет, дварф теряет фокус: взгляд плывёт. | Nausea while aiming (`:178-197`); the old "short stature" text describes nothing in code. |
| `ponder.dwarf_cons.1.title` | Falls Short | Недолёт | "Cannot Use Bows" is false. |
| `ponder.dwarf_cons.1.desc` | A normal draw fires a feeble, wandering arrow; full power takes 3× longer. | Обычный выстрел слаб и неточен; для полной силы тянуть втрое дольше. | x0.3 charge plus spread (`:105-153`). Full power at a 67-tick draw. |
| `ponder.dwarf_cons.2.title` | Outgunned | Проигранная дуэль | |
| `ponder.dwarf_cons.2.desc` | With only 5 hearts, a dwarf loses ranged duels — close in instead. | С 5 сердцами дварф проигрывает перестрелку — лучше сближаться. | Removes the false "lower jump height" (Pehkui scales only height and width). |
| `effect.simpleraces.underground.description.1` | • Speed I and Haste I | • Скорость I и Спешка I | The icon tooltip claims resistance, which is not tied to being underground. |

Other text errors found (legacy select tooltips; not changed here):
* `dwarf_select.tooltip_dwarves_are_stout_skilled_craft` and its `.extended` ("Masters of the Eternal Forge", "Unlimited anvil uses", "interchangeable enchants") describe unimplemented features. Rewrite with the signature above.
* `dwarf_select.tooltip_passive_mine_faster_in_dark.extended`: "bows elude their grasp forever" overstates the penalty; they work at x0.3 charge.
* The RU `effect.simpleraces.underground.description.5` uses "Ускорение добычи II", but vanilla RU calls Haste "Спешка".
