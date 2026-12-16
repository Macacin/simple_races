# Arachna: ability preview storyboards

Clips: `aracha_feat` (Venomous Fangs), `aracha_pros` (Arachnid Agility / wall climbing), `aracha_cons` (Fire Vulnerability). The UI and lang keys say `arachna`; the clip names and the race id say `aracha`.
Scene drafts: `tools/previews/scenes/aracha_feat.json`, `aracha_pros.json`, `aracha_cons.json`. All three use `anchor [0,64,0]` as a placeholder; every other coordinate is relative to it.
Times below: **game** means game seconds from record start (the `actions` clock). **out** means video seconds (the camera, `stops` and `timeRemap` clock). The out/game pairs are computed with the ramps, as `Scene.java` integrates them.
Paths are relative to `src/main/java/net/simpleraces/` unless they start with `src/` or `EnigmaticLegacy/`.

## Race setup (all arachna clips)

* **Apply the race.** Scene `"race": "aracha"` ("arachna" is accepted too). The director runs `ServerBridge.applyRace` (`src/director/java/net/simpleraces/director/ServerBridge.java:141-168`):
  * first `DeselectProcedure.execute(player, true)`, which calls `RaceStateCleanup.reset` (`procedures/DeselectProcedure.java:25`, `procedures/race/RaceStateCleanup.java:140-188`);
  * then `SelectedArachaProcedure.execute(player)` (`procedures/SelectedArachaProcedure.java:12-33`): race `aracha`, max HP 16.
  * This is the same call the selection screen makes (`network/RaceSelectionManager.java:246`).
* **Skin.** `keepRaceSkin` defaults to true (`src/director/.../Take.java:275`, applied at `ServerBridge.java:166`), so the actor wears the arachna skin: dark slate, cream accents, red eyes. It needs warm, bright backgrounds.
* **Body.** Pehkui scales her to 0.75 (`procedures/ResizerProcedure.java:49-50`), so she is about 1.35 blocks tall. Only height and width change (`compat/PehkuiCompat.java:17-34`), so she walks at normal speed and keeps normal reach.
* **Stats** (config `configuration/SimpleRPGRacesConfiguration.java:247-257`):
  * 8 hearts (`:247`);
  * +25% attack speed, a transient modifier refreshed every tick (`procedures/race/ArachaRaceMechanics.java:37-38`, `:254`);
  * fire damage x1.5 (`procedures/RaceLegacyCombatEvents.java:99-102`, `:253`);
  * armor weight x1.2 (`ArachaRaceMechanics.java:41-54`, `:256-257`);
  * Slowness III in water (`ArachaRaceMechanics.java:23-35`, `:248-249`).
* **No race keys.** Only `key.simpleraces.open_select` exists (`init/SimpleracesModKeyMappings.java:24`). The clips use `key.attack` (the `attack` action) and `key.forward`, `key.back`, `key.sprint` (the `move` action). Climbing has no key: it is walking into a wall.
* **State between takes.**
  * The bite counter and its cooldown live in the PlayerPersisted tag and are cleared by the reset (`RaceStateCleanup.java:280-284`). Every take starts at 0 hits.
  * The Enigmatic Legacy mutation flags `pst_aracha_*` (stones in `EnigmaticLegacy/src/main/java/com/aizistral/enigmaticlegacy/atonement/mutation/stone/aracha/`) are **not** in the reset list (`RaceStateCleanup.java:63-106`). The filming account must not own those stones:
    * `mandible_cunning` makes every 2nd hit bite (`RaceLegacyCombatEvents.java:420-422`);
    * `venom_fangs` adds an extra hit and longer poison (`:436-447`);
    * `spider_magic` adds Weakness and Slowness (`:450-453`).
* **Game mode** `adventure` in all scenes.

### Location recipes (as now in `sets.json`)

| clip | recipe |
| --- | --- |
| `aracha_feat` | `{"biome": "minecraft:savanna", "mode": "land"}` |
| `aracha_pros` | `{"biome": "minecraft:badlands", "mode": "land", "note": "the climbable mesa face is built in prep (banded terracotta block x 2..10, y 0..7)"}` |
| `aracha_cons` | `{"biome": "minecraft:nether_wastes", "mode": "cave", "headroom": 6}` (HUD clip: overlays off, see below) |

---

## aracha_feat: Venomous Fangs

**In one line:** on golden-hour savanna, the small spider-woman lands three quick sword cuts on a vindicator. On the third, spectral fangs burst from the ground under it and snap shut, and green poison keeps flashing it red after she steps back.

### Mechanics (code facts)

* **Trigger** (`procedures/RaceLegacyCombatEvents.java:63-72`): any damage whose direct entity is the arachna player. Melee only; projectiles do not count.
* **Bite** (`handleArachaAttack`, `:402-459`):
  * a 4-s cooldown blocks counting entirely (`:416-418`; 80 ticks, `:58`);
  * the hit count rises by 1 per hit; the threshold is 3 (config `:250`), or 2 with the mutation (`:420-428`);
  * at the threshold the count resets and the 4-s cooldown starts (`:430-431`);
  * `EvokerFangs` spawn at the target's feet with no warm-up and the player as owner (`:432`, `:497-501`). In vanilla they bite 8 ticks after spawning; the jaws rise and snap over about 20 ticks.
  * Poison for round(40 x 1.5) = 60 ticks, amplifier 0 (`:434-449`). Poison I hurts when the remaining duration is a multiple of 25, so here at +10 and +35 ticks.
  * A bee-sting sound and 10 CRIT particles at the target (`:455-458`).
* **Attack speed** +25% (`ArachaRaceMechanics.java:37-38`): an iron sword recharges in 10 ticks instead of 12.5.

### Trigger and visual evidence

* Three full-charge hits 12 ticks apart. That is outside the 10-tick hurt cooldown, so all three register and count.
* **Fangs:** the vanilla evoker-fang model rises from the ground around the vindicator's feet and snaps.
* **Poison:** green swirl particles on the vindicator; it flashes red on the poison ticks while nobody touches it.
* **Not claimed:** the fang damage itself (6 magic) lands 8 ticks after the 3rd sword hit, still inside the target's hurt cooldown. It only adds damage above that hit's damage, so usually nothing with a sword. The clip shows the fangs as an effect, not as a damage number.

### Location and set

* **Biome and light:** `minecraft:savanna` at golden hour, time 11800. The low sun sits due west, directly behind her; warm grade. The yellow savanna grass is the warm, bright background her dark skin needs.
* **Ground:** flat grass (solid at dy=-1) at least x -6..5, z -3..5, with no acacia trunks, bushes or slopes inside. Acacias stay in the far background to the east and north.
  * prep clears short and tall grass in that box, so the fangs read at ground level and nothing sits in front of the low lens.
* **Prey:** a vindicator `tag:prey` at x 2.5 facing her.
  * AI on, so it raises its axe.
  * Pinned at speed 0, `attack_damage 0`, `knockback_resistance 1` (no knockback between hits).
  * 40 HP so the combo cannot kill it; axe stripped of modifiers.

### Actor

* Arachna (race skin), iron sword, no armor, at x -1.5 facing east, pitch -5.
* Actions:
  * 0.5: steps in for 0.45 s and stops at about x 0.43, 1.8 blocks from the prey (reach is unchanged by the scale);
  * 1.0: locks on to the prey;
  * 1.5, 2.1, 2.7: attacks;
  * 3.4: backs off 0.3 s (about 1.3 blocks);
  * 3.8: watches the prey.

### Shot list

| out | game | beat | camera | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.3 | 0-1.3 | establish | Low rear three-quarter from the south-west, about 5 blocks, slow push-in (fov 50 to 46) | She advances on the vindicator; it raises its axe. Both in the central third. |
| 1.3-2.3 | 1.3-2.3 | rhythm | Push in to about 4 blocks, side-on from the south (fov 44) | Hit 1 at 1.5, hit 2 at 2.1: short, fast swings |
| 2.3-5.5 | 2.3-3.55 | bite | 0.3x from out 2.3 (ramp 0.25). The camera sinks to knee height (y 0.5) 3.7 blocks south and slides east. | Hit 3 at out 3.34: bee sting and CRIT burst; the fangs erupt under the vindicator, rise and snap (about out 4.7). The first poison flash is about out 5.0. |
| 5.5-7.3 | 3.55-5.04 | payoff | Real time from out 5.51 (ramp 0.3). The camera arcs to the prey's front-left, 3.7 to 4.7 blocks. | She steps back (3.4) and watches; green swirls; the second poison tick flashes it red (about out 6.7). |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 2.15 (2.15) | Hit 2 lands: mid-swing, the vindicator flashing red, both large in the central third | `actor +[0,0.8,0]` |
| 1 | 4.68 (3.10) | Low side view: fang jaws risen around the vindicator's feet and closing, CRIT stars and green swirls on it | `tag:prey +[0,0.3,0]` |
| 2 | 6.77 (4.51) | She stands back; the poisoned vindicator flashes red from a poison tick nobody dealt | `tag:prey +[0,1.2,0]` |

### Risks and checks on set

* **Mutation flags.** A `pst_aracha_*` flag on the account changes the rhythm or the visuals (see Race setup). Check `/data get entity @s NeoForgeData` before the take.
* **maledictom_combat.** If it changes melee (combo timing, swing cancel, poise), check that hits 1-3 still land 0.6 s apart and count. Each must be a real hit with the player as the direct entity.
* **Aim snap.** The `attack` action snaps the aim to 0.6 x the prey's height and warns if the snap exceeds 8 degrees. The look at 1.0 keeps tracking, so the snaps stay small.
* **Fang timing.** The jaws close about 8-10 ticks after hit 3 (server latency up to 1 tick). If stop 1 shows the jaws still low, move it to out 4.75-4.8.
* **Poison tick.** It falls at game 4.45-4.50 (out 6.71-6.75), and stop 2 (game 4.51) sits 0-1 tick after it. The red flash lasts 10 ticks, so it is safe, but check it.
* **Golden hour with shaders.** The low sun is behind her, so her front may go dark. If it does, add a `light[level=10]` block at `@(-1,2,3)`.

---

## aracha_pros: Wall Climbing

**In one line:** chased across a mesa floor by a vindicator, she sprints straight at a sheer terracotta cliff and walks up it like a spider. The axe-man skids to a stop at the base, and from the lip she looks down at him, out of reach.

### Mechanics (code facts)

* **Climb** (`mixin/PlayerMixin.java:34-41`): `onClimbable()` returns true for an arachna while `horizontalCollision` is set, so any wall she walks into acts as a ladder.
  * Vanilla ladder physics: she rises about 2.35 blocks/s while pushing into it.
  * With no push there is no collision and she falls: she cannot hang. No vines, cobwebs or special blocks are needed.
* **No cobweb mechanic exists.** No code mentions cobwebs or `makeStuckInBlock` for any race, so the "cobweb" texts are wrong (see Text).
* **Pursuer limits:** vanilla melee reach grows the attacker's box sideways only (by 0.828). A mob on the ground cannot hit a target 2+ blocks up a wall, and it cannot path up a vertical face.

### Trigger and visual evidence

* **Trigger:** holding `key.forward` into the wall; no key or item.
* **Evidence:**
  * she runs into the cliff and keeps rising with nothing on the wall (no ladder, no vines);
  * the chaser arrives at the base and can only look up;
  * she steps onto the top and looks down at it.

### Location and set (face built in prep)

* **Biome and light:** `minecraft:badlands` (or `wooded_badlands`) at golden hour, time 11800, warm grade. The low western sun lights the west-facing cliff and its orange bands.
* **Wall:** a sheer, vertical terracotta face on the plane x=2 (solid blocks at x>=2).
  * At least 8 blocks tall (dy 0..7), with a flat, clear top at dy=8 for x 2..6, z -2..4.
  * No vines, ledges, overhangs or slopes in the climb lane z 0..1.
  * No natural face was scouted, so prep builds one: a terracotta block x 2..10, z -7..9, y -1..7 with orange, yellow, white, orange and red bands at dy 0, 2, 4, 5 and 7, air above it to dy 16, red sand under the floor (`keep`). The old lane patch (`fill ... keep`) is now redundant but harmless.
* **Floor:** flat (solid at dy=-1) for x -12..1, z -2..3. prep clears dead bushes and cacti.
* **Chaser:** a vindicator `tag:chaser` at x -9.5, 5 blocks behind her.
  * Pinned at speed 0 during warm-up, `attack_damage 0`, `follow_range 24`, axe stripped; AI on, so it already has her as target.
  * Released at t=0 with `/attribute ... movement_speed base set 0.27`, about 3.2 b/s with its 1.0 chase modifier.

### Actor

* Arachna, empty hands (both arms free), at x -4.5 facing the wall, pitch -10.
* Actions:
  * 0.0-1.2: sprint; wall contact about game 1.2;
  * 1.15-4.55: keep walking forward. She climbs from about 1.2 and steps onto the top about 4.35.
  * 4.9: turns round (yaw 90) and looks down 40 degrees at the chaser.

### Shot list

| out | game | beat | camera | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.2 | 0-1.15 | chase | South of the run, about 5 blocks. It starts looking west at her and the chaser behind her, then whip-pans east with her sprint. | She bolts for the cliff; the vindicator charges, axe up. |
| 1.2-3.0 | 1.15-1.85 | onto the wall | 0.4x from out 1.0 (ramp 0.2). Side three-quarter 5 blocks south-west of the wall foot (fov 48). | She hits the cliff and, instead of stopping, starts walking up it. |
| 3.0-5.0 | 1.85-3.8 | climb | Crane up with her to y 9 (fov 56), looking down the wall | She climbs steadily; the chaser arrives below (about out 4.7) and stops at the foot. |
| 5.0-7.5 | 3.8-6.29 | high ground | The camera rises over the lip (y 11) to a high shot behind her on the plateau (fov 50). | She steps onto the top (about out 5.55), turns and looks down at the tiny vindicator staring up. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 2.42 (1.63) | She is on the vertical face, feet about 0.9 above the floor, still pushing up; bare terracotta all around her | `actor +[0,0.7,0]` |
| 1 | 5.015 (3.80) | High three-quarter looking down the wall: her about 6 blocks up (upper half of the frame), the chaser stopped at the foot (lower edge) | `actor +[0,0.7,0]` |
| 2 | 6.915 (5.70) | Over her shoulder on the lip: she looks down, the vindicator far below looking up | `tag:chaser +[0,1.2,0]` |

### Risks and checks on set

* **The wall is the set.** prep builds it, so the lane is clean and the top is flat at dy 8; check that the scouted ground under the block is level (a slope west of x=2 changes where she meets the wall) and that no natural terrain pokes above dy 8 near the lip.
* **Climb height at stop 1.** The height varies about +/-0.5 block with contact timing. The stop-1 framing was checked for 5.6-6.6 blocks (`fov 56`, she stays inside 0.10-0.89 of the frame).
* **Chaser timing and path.** Arrival varies about +/-0.5 s. If natural terrain within its 24-block follow range reaches the top of the built block (dy 8), it may walk around: check the surroundings, or lower `follow_range`.
* **No climb animation.** She floats up in the walk pose; vanilla has none. The slow-motion entry and the low side angle sell the contact.
* **Sprint into the wall.** The sprint ends on collision. If she bounces or stops short, start the plain `move` earlier (overlapping holds merge, `InputSim.java:77-84`).

---

## aracha_cons: Fire Vulnerability (HUD clip)

**In one line:** in the Nether, a blaze's single fireball slams into her, and the heart bar collapses from 8 to just over 4. She keeps burning, and each second of flame chews off another heart and a half until barely one heart is left.

### Mechanics (code facts)

* **Fire multiplier** (`procedures/RaceLegacyCombatEvents.java:96-102`): for an arachna target, any damage tagged `#minecraft:is_fire` is x1.5 (config `:253`). That covers fireballs, burning, lava and campfires.
* **Fireball:** a vanilla `small_fireball` with no owner deals 5 damage (`unattributed_fireball`, in `#is_fire`) and sets the target on fire for 5 s.
  * An unattributed source is not difficulty-scaled.
  * Here: 5 x 1.5 = **7.5**, so 16 drops to 8.5 HP.
* **Burning:** 1 damage x1.5 = **1.5** every 20 ticks for 5 s.
  * The first burn tick falls inside the hurt cooldown of the 7.5 hit and is swallowed.
  * Then 4 ticks remain, leaving 8.5 - 6 = **2.5 HP (1.25 hearts)**.
* **Also true but not filmed:** armor weight x1.2 (`ArachaRaceMechanics.java:41-54`).

### Trigger and visual evidence

* **Fireball:** a `/summon minecraft:small_fireball` with `Motion` aimed at her chest, from right in front of a NoAI blaze. It accelerates and hits about 7 ticks later.
* **Evidence:**
  * the hearts on the HUD (the proof);
  * the impact flash;
  * her burning body, flinching away;
  * the hearts blinking down on every burn tick.
* **Staging, disclosed.** Hunger 255 from -2.4 to -0.8 burns off the 5 saturation and about 5 food (food about 15, below 18). Natural regeneration therefore cannot refill hearts during the clip (`resetActor` sets food 20 and saturation 5, `ServerBridge.java:192-193`).
  * No damage number changes. With regeneration she would end near 2.5 hearts.
  * The food bar shows 7.5 drumsticks.

### Location and set

* **Biome:** `minecraft:the_nether`, nether_wastes, cave mode, headroom at least 6; dramatic grade.
* **Floor:** flat netherrack x -8..4, z -4..5, with a lava sea or glowstone in the background for depth.
* **prep:** removes fire blocks and adds two light blocks for fill.
* **Blaze:** `tag:caster`, summoned with `NoAI` and `NoGravity` at x -5.5, hovering with its feet at y 1.5, facing her. Without AI its rods still spin and it still smokes; it does not shoot.
* **HUD:** GUI scale 5 at 2560x1440 (the hearts are legible at the viewer size).
  * The scene sets `"guiScale": 5`, which `Scene.java:110` reads; `SCENE_FORMAT.md` does not document the field yet.
  * Turn off colorfulhearts heart restyling, AppleSkin, the minimap and stamina overlays.
  * Arachna has no race HUD element.

### Actor

* Arachna with an iron sword at x 0.5 facing west, pitch -8.
* Actions:
  * 0.3: looks at the blaze;
  * 1.2: the fireball is summoned;
  * 2.3: flinches away (yaw -60, pitch 20).

### Shot list

| out | game | beat | camera | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.3 | 0-1.2 | threat | Behind her left shoulder, about 4 blocks, looking past her at the blaze (fov 50 to 46) | The blaze smoulders in front of her; the full heart bar (8) is on the HUD. |
| 1.3-2.8 | 1.2-1.66 | hit | 0.3x from out 1.05 (ramp 0.2). The camera swings round to her front-left, 3.7 blocks, knee to head (fov 44). | The fireball streaks in and hits about out 2.5-2.65; flash, flames. Hearts drop from 8 to 4.25. |
| 2.8-5.6 | 1.66-3.66 | burning | Still in slow motion until out 3.8, then real time. The camera arcs back to her right side (`lookAt actor`). | She flinches away (out 4.27), on fire; burn ticks at about out 4.57 and 5.57 blink the hearts down. |
| 5.6-7.9 | 3.66-5.93 | aftermath | Slow drift, 4.5 blocks, actor centred above the HUD band | Burns at about out 6.57 and 7.57; 1.25 hearts left, still smoking. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 2.817 (1.66) | Just after impact: she is ablaze, the hearts just fell to 4.25 of 8 (blinking) | `actor +[0,0.8,0]` |
| 1 | 5.622 (3.66) | Just after a burn tick: still burning, 2.75 hearts | `actor +[0,0.8,0]` |
| 2 | 7.622 (5.66) | Just after the 4th burn tick: 1.25 hearts | `actor +[0,0.8,0]` |

### Risks and checks on set

* **Death.** It is very unlikely: the worst case is a crit-free 7.5 + 4 x 1.5 = 13.5 of 16.
  * If a mod adds fire damage (Iris has none) or the first burn tick lands outside the hurt cooldown, she could drop to 1 HP.
  * `doImmediateRespawn` is on; re-take if it happens.
* **HUD band.** At GUI scale 5 the hearts sit at y -0.73..-0.79 of the frame (left of centre) and the hotbar below -0.85. All stop frames keep her feet above y -0.6.
* **Fireball path.** It assumes she stands still at x 0.5; the hit is at tick 7. If she drifts, it misses and lights the floor (`doFireTick` is off): re-take.
* **colorfulhearts.** It may recolor or stack the hearts; turn it off or check that 8 containers still read.
* **Nether fog with shaders.** Keep the blaze within 6 blocks (it is) and check that the lava background does not blow out under the `dramatic` grade.
* **The blaze does not animate an attack** (NoAI). The fireball spawning in front of it reads as its shot; acceptable.

---

## Text: proposed replacements (EN / RU)

The step texts are `gui.simpleraces.ponder.<clip>.<0|1|2>.title|desc` and the cards are `gui.simpleraces.ability.arachna.<fangs|climb|fire>.title|summary` (`client/gui/RaceCatalog.java:152-155`, `:180-189`). Line numbers refer to `src/main/resources/assets/simpleraces/lang/en_us.json` (same in `ru_ru.json`). The lang files are not edited here. Widths were checked against the viewer limits (title 180 px / 1 line, desc 230 px / 2 lines, summary 336 px / 2 lines). Steps not listed already match: `aracha_pros.0`, `aracha_pros.2`, and the `aracha_cons.0/1/2` titles in EN.

| key | EN | RU | why |
| --- | --- | --- | --- |
| `ability.arachna.climb.summary` (:550) | Climbs any vertical wall just by walking into it. Smaller body: 75% scale. | Взбирается по любой отвесной стене — достаточно идти в неё. Рост 75%. | There is no cobweb mechanic anywhere in the code; climbing is `PlayerMixin.java:34-41`. |
| `ability.arachna.fangs.summary` (:548) | Every 3rd melee hit summons fangs and poisons for 3 s (once per 4 s). +25% attack speed. | Каждый 3-й удар призывает жвалы и травит цель 3 с (раз в 4 с). Скорость атаки +25%. | Optional precision: poison 60 ticks and a 4-s lockout (`RaceLegacyCombatEvents.java:430-449`). |
| `ponder.aracha_feat.0.title` (:832) | Swift Strikes | Быстрые удары | "High Ambush" (perching) is neither a mechanic nor in the clip. |
| `ponder.aracha_feat.0.desc` | Attacks are 25% faster, and every melee hit charges the bite. | Атаки на 25% быстрее, и каждый удар заряжает укус. | Stop 0 shows hit 2 of the counter (`ArachaRaceMechanics.java:37-38`, `RaceLegacyCombatEvents.java:420-428`). |
| `ponder.aracha_feat.1.title` | Third Hit: Fangs | Третий удар — жвалы | "Predator Pounce": no leap mechanic exists. |
| `ponder.aracha_feat.1.desc` | Every third hit makes fangs burst from the ground under the foe. | Каждый третий удар вызывает жвалы из-под земли прямо под врагом. | `:432`, `:497-501` |
| `ponder.aracha_feat.2.title` | Venom | Яд | |
| `ponder.aracha_feat.2.desc` (:837) | The bite poisons for 3 s, then needs 4 s to recharge. | Укус отравляет на 3 с, затем 4 с перезаряжается. | "Snare foes in webs" is false; poison 3 s and cooldown 4 s are `:430-449`. |
| `ponder.aracha_pros.1.title` (:840) | No Ladder Needed | Без лестниц | "Web Mobility" is false (no cobweb code). |
| `ponder.aracha_pros.1.desc` (:841) | Just keep walking into the wall to climb; stop and you fall. | Чтобы лезть, просто идите в стену; остановитесь — и упадёте. | The climb needs horizontal collision every tick (`PlayerMixin.java:37`). |
| `ponder.aracha_cons.0.desc` (:845) | One blaze fireball burns away almost half of her 8 hearts. | Один огненный шар ифрита выжигает почти половину из 8 сердец. | Matches stop 0: 7.5 of 16 HP. "Chitinous armor" is not a mechanic. |
| `ponder.aracha_cons.1.title` (:846) | Lethal Burns (unchanged) | Смертельные ожоги | The RU title "Повышенный урон огнём" does not match the EN title. |
| `ponder.aracha_cons.1.desc` | All fire damage is +50%: every second of burning bites deeper. | Весь урон от огня +50%: каждая секунда горения ранит сильнее. | Stop 1 shows burn ticks of 1.5 (`RaceLegacyCombatEvents.java:99-102`). |
| `ponder.aracha_cons.2.desc` (:849) | One fireball and the burning leave barely a heart. Keep away from fire. | Шар и горение — и остаётся едва одно сердце. Держитесь подальше от огня. | Stop 2 shows 1.25 hearts. |

Other text errors found (legacy select tooltips; not changed here):

* `arachna_select.tooltip_dwarves_are_stout_skilled_craft.extended` (:103).
  * EN "Armor weighs an additional +15%": the config is x1.2, so +20% (`SimpleRPGRacesConfiguration.java:256-257`).
  * RU "Тяжёлая броня замедляет сильнее (-20% скорости)" is a different claim: it is +20% armor weight, not -20% speed.
  * "Cling endlessly" / "неограниченно ползать": she cannot hang; she climbs only while pushing into the wall.
* `arachna_select.tooltip_passive_mine_faster_in_dark.extended` (:104).
  * "Deals bonus damage": the fangs bite 8 ticks after the 3rd hit, inside the target's hurt cooldown, so they rarely add damage.
  * "potent poison": it is Poison I.
