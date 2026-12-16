# Human: ability preview storyboards

Clips: `human_feat` (Adaptive Mastery), `human_pros` (Human Endurance), `human_cons` (No Innate Magic).
Scene drafts: `tools/previews/scenes/human_feat.json`, `human_pros.json`, `human_cons.json`. All three use `anchor [0,64,0]` as a placeholder; every other coordinate is relative to it.
Times below: **game** means game seconds from record start (the `actions` clock). **out** means video seconds (the camera, `stops` and `timeRemap` clock).
Paths are relative to `src/main/java/net/simpleraces/` unless they start with `src/`.

## Race setup (all human clips)

* **Apply the race.** Run `/classreset` first (`command/ClassresetCommand.java:20-28` → `DeselectProcedure` → `RaceStateCleanup.reset`, `procedures/race/RaceStateCleanup.java:140-188`). Then call `SelectedHumanProcedure.execute(player)` server-side (`procedures/SelectedHumanProcedure.java:12-37`). This is the same call `RaceSelectionManager.applyRace` makes (`network/RaceSelectionManager.java:248`).
  * It refuses when a race is already selected (`:19`, `:34-36`).
  * It sets the race (`:20-22`) and max health 20 with a full heal (`:23-30`).
  * It prints "Selected Human" on the action bar (`:31-33`). That is language text on the HUD for about 3 s. It only matters in the `hud: true` clip (`human_pros`), whose warm-up of 7 s outlasts it.
* **Set the skin.** Set `keepRaceSkin = true` after the reset, which clears it (`RaceStateCleanup.java:159`). The only setter is `network/SetRaceSkinPreferenceMessage.java:29-31`, so the director has to do the same. Then `mixin/client/AbstractClientPlayerSkinMixin.java:25-50` draws the human skin (`client/RaceSkins.java:26`). No human clip uses a helmet, so the face stays readable.
* **Size.** Vanilla. `procedures/ResizerProcedure.java` has no human branch, and the reset sets the scale to 1.0 (`RaceStateCleanup.java:185`).
* **No race keys.** Only `key.simpleraces.open_select` exists (`init/SimpleracesModKeyMappings.java:24`). Everything runs off vanilla input:
  * `key.forward` + `key.sprint` for sprinting;
  * `key.jump` while sprinting;
  * `key.attack` on mobs and blocks;
  * `key.use` with a bow.
* **No tick logic.** `HumanRaceMechanics.applyTick` is empty (`procedures/race/HumanRaceMechanics.java:31-34`, dispatched at `procedures/race/RaceDelegateDispatcher.java:42`). The human has no penalty anywhere in code. Everything happens at vanilla call sites and events:
  * **Sprint costs nothing.**
    * `mixin/ServerPlayerMixin.java:11-20` turns the 0.1-per-metre sprint exhaustion in `ServerPlayer.checkMovementStatistics` into 0 for humans.
    * `mixin/PlayerMixin.java:91-101` turns the 0.2 sprint-jump exhaustion in `Player.jumpFromGround` into 0 while a human sprints. A jump without sprinting still costs the vanilla 0.05.
    * In vanilla, 4.0 exhaustion costs 1 saturation point, or 1 food point (half a drumstick) once saturation is 0. So any other race pays one drumstick per 80 blocks of sprinting, plus 0.2 per sprint-jump.
  * **Adaptive Mastery** (`HumanRaceMechanics.java`). Three counters:
    * **Melee.** Fired on `LivingDamageEvent.Pre` when the human hits directly (`procedures/RaceLegacyCombatEvents.java:63-77`).
      * Damage x (1 + min(0.04, hits in that weapon category x 0.00001)) (`:21`, `:24`, `:72-81`). Then the hit is counted (`:83-95`).
      * Categories come from the item class (`:171-208`): sword, axe, trident, pickaxe, shovel and hoe; dagger, polearm and blunt by class name; a generic category for items without a use animation.
      * **An empty hand has no category and counts nothing** (`:172-174`).
    * **Ranged.** Every arrow, bolt or trident the human launches is counted and its velocity is multiplied by 1 + min(0.05, shots x 0.000015) (`:22`, `:25`, `:97-121`; hook `procedures/RaceMechanicsProcedure.java:196-200`). Shots count, not hits.
    * **Mining.** Every block broken in survival with hardness above 0 is counted (`:53-70`). Break speed is multiplied by 1 + min(0.03, blocks x 0.0000025) (`:20`, `:23`, `:36-46`, `:123-125`; hooks `RaceMechanicsProcedure.java:207-215`).
    * **Caps.**
      * +4% melee per category after 4,000 hits;
      * +5% arrow speed after about 3,334 shots;
      * +3% mining after 12,000 blocks.
    * The counters persist in the player variables:
      * fields `network/SimpleracesModVariables.java:271-273`;
      * saved `:328-330`;
      * loaded `:382-384`.

      `RaceStateCleanup.reset` does not clear them. They sync every 20 actions (`:165-169`).
* **Game mode** is `survival` in all three clips.

## Flags for the owner

1. **The mastery bonus is invisible at preview scale.** One hit adds 0.001% damage, and the cap is reached after thousands of actions. `human_feat` therefore shows the three habits that are counted. The callouts give the honest numbers; no fake "power-up" effects are used.
2. **The HUD is under the callout in `human_pros`.** This is the one clip with `hud: true`, because the hunger bar is the proof. The viewer always draws the step callout at the bottom-left (`client/gui/RaceSelectionScreen.java:698-703`): 248 of 320 px wide and about 47 of 180 px tall. That covers exactly where the food bar sits. **This clip needs the callout at the top** (or a per-clip callout position).
3. **Director needs for `hud: true`:**
   * hide the crosshair, the first-person hand and the actor's own name tag;
   * let the "Selected Human" action-bar text expire (warm-up 7 s);
   * keep XP at 0 so no level number is drawn.
4. **Text errors** (table at the end):
   * `ponder.human_pros.0.desc` promises a sprint-**speed** bonus that does not exist.
   * `ability.human.stamina.summary` says "reduced" sprint exhaustion; it is zero.
   * `ponder.human_feat.0.desc` mentions spells; nothing human touches spells.
   * RU `ponder.human_feat.1` says progress is "быстрее" (faster).
   * `ability.human.mastery.summary` leaves out arrows.
   * The RU mastery title "Разгон мастерства" reads like a short combat ramp-up.

---

## human_feat: Adaptive Mastery (signature)

**In one line:** in a village training yard at golden hour, a human runs through three habits, each one an action Adaptive Mastery counts:
* two sword cuts on a pumpkin-headed scarecrow;
* a full-draw arrow into a target that lights the lamp above it;
* iron ore cracked out of a boulder.

### Mechanics (code facts)

* **Sword hits** go through `LivingDamageEvent.Pre` (`RaceLegacyCombatEvents.java:63-77`). They count towards the "sword" category (`HumanRaceMechanics.java:83-95`, `:177-179`) and get the category bonus (`:72-81`).
  * The target must be a real mob. An armor stand's `hurt` never reaches `actuallyHurt`, so it fires no `LivingDamageEvent` and would not count.
* **The arrow** is counted when it spawns and its speed is scaled (`:97-121`).
* **The ore** is counted on break (`:53-70`). Break speed is scaled (`:36-46`).
* **Timing (vanilla).**
  * The two sword hits are 0.65 s apart. An iron sword recharges in 0.625 s, so both are full-strength (with a sweep).
  * The bow is drawn 22 ticks, which is full power: the arrow leaves at 3 b/t and hits the target 6.5 blocks away in about 3 ticks.
  * The target block gives a 20-tick signal to the lamp on top. The lamp switches off 4 ticks after the signal ends.
  * Iron ore (hardness 3) under an iron pickaxe (speed 6) takes 15-16 ticks and drops raw iron.

### Trigger and visual evidence

* **Trigger:** `key.attack` on the scarecrow (twice), `key.use` held 1.1 s with the bow, `key.attack` held on the ore.
* **Evidence:**
  * the scarecrow flashes red, with a sweep arc;
  * the arrow thunks into the target and the redstone lamp above flashes on;
  * the ore pops and raw iron flies out.
* The callouts state honestly that the gain is slow and small.

### Location and set

* **Place:** the outskirts of a `plains` village (alt: `meadow`), on a flat 14x10 patch (x -4..9, z -4..5).
* **Light:** golden hour (time 10600). The low western sun is behind every camera position (all on the west, -X, side) and front-lights the target to the east.
* **Prep:**
  * clears the patch and patches the grass;
  * builds a 3x2x2 cobblestone boulder 2 blocks north of the actor (mossy cobble, stone and andesite accents) with iron ore at eye level `[0,1,-2]`;
  * puts a target block on a hay bale 6.5 blocks east `[7,1,0]` with a redstone lamp on top, and two more hay bales;
  * builds an oak fence line behind the scarecrow (z=5);
  * summons the scarecrow at `[0.5,0,2.7]`, 2.2 blocks south of the actor. It is a zombie with:
    * tag `dummy`, NoAI, silent, 200 HP, knockback-proof;
    * a carved pumpkin head, which also stops sun-burning;
    * a brown dyed leather tunic.

### Actor

* Human (keepRaceSkin), 20 HP, no armor.
* Inventory: iron sword in slot 0, bow in slot 1, iron pickaxe in slot 2, 16 arrows in slot 9 (the `give` actions run at game -1.0).
* Start: `[0.5,0,0.5]`, yaw 0 (facing the scarecrow), pitch 5.

### Shot list

| out | game | actor | camera |
| --- | --- | --- | --- |
| 0.0-0.95 | 0.0-0.95 | Faces the scarecrow (0.2). First cut at 0.5: red flash, sweep. | West side, front-3/4 on the human with the scarecrow beyond, fov 46. |
| 0.95-2.2 (x0.35) | 0.95-1.39 | Second cut at 1.15 (out 1.52). | Slow push-in, fov 42. |
| 2.2-3.9 | 1.39-3.09 | Bow in hand (1.75), turns east to the target (1.75-2.15), draws from 2.2 (out 3.01). | Drifts to his left-rear, keeping him centred. |
| 3.9-5.7 (x0.3) | 3.09-3.63 | Releases at 3.3 (out 4.61). Arrow hits at about 3.45 (out 5.11); the lamp lights. | Long lens over his shoulder toward the target, fov 36. |
| 5.7-7.0 | 3.63-4.93 | Pickaxe (3.85), turns to the boulder (3.9-4.45), starts mining the ore at 4.55 (out 6.62). | Swings round to his front-right. |
| 7.0-8.4 (x0.4) | 4.93-5.49 | The ore cracks at about 5.30-5.40 (out 7.93-8.18); raw iron pops out. | Close on the boulder face, fov 40. |
| 8.4-9.5 | 5.49-6.59 | Glances down at the drop (5.7). | Gentle settle, fov 38. |

### Stops, slow motion, focus

| stop | out (game) | on screen | callout (EN / RU) |
| --- | --- | --- | --- |
| 1 | 1.7 (1.21) | The second cut just landed: scarecrow red, sweep arc, sword at the end of its swing. | **Blade Drill / Выучка клинка:** "Each hit trains that weapon type: +4% damage after 4,000 hits." |
| 2 | 5.5 (3.57) | The arrow quivering in the target, the lamp above it lit, the human lowering the bow. | **Archer's Habit / Рука лучника:** "Each shot makes later arrows faster: +5% after about 3,300 shots." |
| 3 | 8.35 (5.47) | An empty socket in the boulder, raw iron in the air, pickaxe at the end of its swing. | **Miner's Hands / Руки шахтёра:** "Each block broken speeds up mining: +3% after 12,000 blocks." |

* **Slow motion:**
  * x0.35 on the second cut;
  * x0.3 on the release and impact;
  * x0.4 on the ore break;
  * `tickRate` 4, so about 20 fps of rendering is needed.
* **Focus:**
  * stop 1: the scarecrow's chest (`tag:dummy` +1.3);
  * stop 2: the target `[7.0,1.5,0.5]`;
  * stop 3: the boulder face `[0.5,1.5,-1.0]`.
* **Callout clearance:** all three stop frames keep the action in the upper 70% of the frame.

### Risks and checks on set

* **Stop 3 timing.** The ore break time (15-16 ticks) depends on the client mining loop. If a take breaks later than game 5.45, retime stop 3 from `meta.json` to just after the break.
* **Combat mods.** Check that `maledictom_combat` and NotEnoughAnimations leave the vanilla attack cooldown and the sweep alone.
* **No armor stand.** A NoAI zombie is required (see Mechanics). Its pumpkin head stops it burning at 10600; without the pumpkin it burns.
* **Aim.** The arrow aim point `[7.0,1.55,0.5]` is the centre of the target's west face. Full-power spread at 6.5 blocks is far smaller than the block.
* **Drops.** `doTileDrops` must be on (raw iron is part of the proof).
* **Persistent counters.** They carry over between takes and earlier play. The bonus stays invisible either way.

---

## human_pros: Human Endurance (`hud: true`)

**In one line:** at sunset a human sprints and sprint-jumps about 50 blocks across a meadow. On the HUD the hunger bar never moves, even though it was set up so that any sprint cost would show.

### Mechanics (code facts)

* Sprint exhaustion is 0 for humans (`ServerPlayerMixin.java:11-20`), and so is sprint-jump exhaustion (`PlayerMixin.java:91-101`).
* Any other race pays:
  * 0.1 per block sprinted, which is one drumstick per 80 blocks once saturation is 0;
  * 0.2 per sprint-jump (orcs pay more, through their exhaustion multiplier at `PlayerMixin.java:77-89`).
* 10 hearts come from `SelectedHumanProcedure.java:23-29`. There is no racial weakness: `applyTick` is empty (`HumanRaceMechanics.java:31-34`).
* There is **no** sprint-speed bonus (`ponder.human_pros.0.desc` claims one).
* **Fair start: food 20 and saturation 0 at t=0, so nothing hides a cost.** The warm-up does this:
  * Saturation (1 s) fills food and saturation to 20.
  * Hunger 255 for 4 s (1.28 exhaustion per tick) burns all 20 saturation and about 5 food.
  * A one-off bread with nutrition 20, saturation 0 and `eat_seconds` 0.05 refills food to 20 while saturation stays 0.
* No other exhaustion source is active:
  * health is full, so there is no regeneration cost;
  * difficulty is normal (peaceful never drains food);
  * there is no combat.

### Trigger and visual evidence

* **Trigger:** `key.forward` + `key.sprint` (3.15 s), then the same plus `key.jump` held (3.0 s), then sprint only (2.4 s).
* **Evidence (HUD):**
  * 10 full hearts and 10 full drumsticks, unchanged through about 50 blocks of sprinting and about 5 sprint-jumps;
  * the XP bar is empty (level 0, no number);
  * the hotbar is empty (the bread was eaten).
* **Honest limit:** over 50 blocks another race would lose about half a drumstick. The proof is an absence; the callouts carry the comparison numbers.

### Location and set

* **Place:** `minecraft:meadow` (alt: `plains`) at sunset (time 12000). A straight, flat run of at least 60 blocks going **west** from the anchor. The actor faces the setting sun (yaw 90).
* **Ground:**
  * no solid obstacles;
  * no 1-block steps in the first 17 and the last 15 blocks (no jump key there);
  * flowers and grass may stay (no collision).
* **Prep:** sets difficulty normal and XP to 0. No block changes; pick a naturally clean run.

### Actor

* Human (keepRaceSkin), 20 HP, no armor, empty hands.
* Start: `[0.5,0,0.5]`, yaw 90 (west), pitch 0.

### Shot list

| out | game | actor | camera |
| --- | --- | --- | --- |
| 0.0-2.2 | 0.0-2.2 | Breaks into a sprint at 0.25. | Tracking front-3/4 that follows the actor, about 4 blocks ahead and to the left, fov 44 to 42. |
| 2.2-4.2 | 2.2-4.2 | Keeps sprinting. Sprint-jumping from 3.4 (out 3.4). | Swings side-on (out 3.3), then hands over to fixed side keys predicted at 7.1 b/s. |
| 4.2-5.4 (x0.5) | 4.2-4.8 | Airborne mid sprint-jump at stop 2. | Fixed side-on keys along the run (x -22 to -26), fov 40. |
| 5.4-8.4 | 4.8-7.8 | Sprint-jumps until 6.4 (out 7.0), then a plain sprint. | Fixed keys glide ahead (x -31.8 at out 6.5). Back to following from behind and above at out 7.6. |
| 8.4-9.6 (x0.6) | 7.8-8.52 | Sprinting into the sunset. | Cranes up behind him (offset `[4.4,3.0,1.4]` to `[4.8,3.3,1.2]`), fov 46-47. |

### Stops, slow motion, focus

| stop | out (game) | on screen | callout (EN / RU) |
| --- | --- | --- | --- |
| 1 | 2.2 (2.2) | Mid-sprint, about 11 blocks in, large in a front-3/4. HUD: 10 hearts, 10 full drumsticks. | **Tireless Sprint / Неутомимый бег:** "Others lose a drumstick per 80 blocks of sprinting; a human, none." |
| 2 | 4.3 (4.25) | Airborne in a sprint-jump, side-on, the meadow streaming past. Food bar unchanged. | **Free Jumps / Прыжки даром:** "Sprint-jumps are free too; other races pay hunger for every one." |
| 3 | 9.0 (8.16) | About 48 blocks later, still sprinting toward the sun. Hearts and food bar still full. | **10 Hearts, No Flaws / 10 сердец без изъянов:** "Still full after the run: 10 hearts and no racial weaknesses." |

* **Slow motion:** only light: x0.5 on the jump (stop 2) and x0.6 on the final crane. `tickRate` 6, so about 18 fps of rendering is needed.
* **Focus:** the actor at all three stops (chest). The HUD cannot be a focus point.

### Risks and checks on set

* **The callout covers the food bar** (Flag 2). Move the callout to the top for this clip, or the proof is hidden.
* **HUD hygiene:**
  * hide the crosshair, hand and own name tag;
  * the action-bar text must have expired;
  * with combat or stamina mods that add HUD bars, hide them or check they do not drain.
  * If AppleSkin is in the pack, its exhaustion underlay staying empty makes the proof stronger. Keep it.
* **Check the start state.** Before filming, check at t=0 that `/data get entity @s foodSaturationLevel` gives 0.0f and `foodLevel` gives 20.
* **Absolute camera keys.** The beat-2 keys are predicted from a 5.6 b/s sprint and a 7.1 b/s sprint-jump. Predicted actor x:

  | game | 3.4 | 4.25 | 4.8 | 6.4 |
  | --- | --- | --- | --- | --- |
  | x | -16.4 | -22.4 | -26.3 | -37.7 |

  After a test take, shift the keys by the real offset. Camera keys that follow the actor are used only while he sprints without jumping, so the jump bob does not shake the camera.
* **The ground.** A hidden 1-block step in a sprint-only stretch makes him stop or hop. Walk the line once.
* **The last move.** It runs past the clip end (harmless; it is cut at 9.6 s).

---

## human_cons: No Innate Magic (weakness)

**In one line:** at dusk on a forest edge, a human in iron armour fights a zombie. His worn sword shatters on the second hit, his bare fist barely tickles, and the zombie hits back. There is no racial power to fall back on.

### Mechanics (code facts)

* **No active ability.** The human has no race key (`SimpleracesModKeyMappings.java:24`) and no tick logic (`HumanRaceMechanics.java:31-34`). His power is his gear.
* **Mastery does not help the fist.** An empty hand has no weapon category (`HumanRaceMechanics.java:172-174`), so a punch gets no bonus and is not counted.
* **Vanilla numbers.**
  * Iron sword: 250 durability. Damage 248 leaves 2 uses: hit 1 leaves 1 use, hit 2 breaks it (fragments and a break sound).
  * Fist: 1 damage.
  * Zombie on Normal: 3 damage. His iron chest, legs and boots (13 armour) reduce it to about 1.6. The proof is the red flash and knockback, not the number.
* **Zombie set-up.**
  * It stands 1.25 blocks away, already inside its melee reach (box inflated 0.83 sideways), so it never has to walk.
  * The punch (2.35) lands before its AI is switched on (2.4). So `HurtByTargetGoal` picks the human on the first AI tick, and `MeleeAttackGoal`'s first check passes at once and it strikes in the same tick: **counter-hit at game 2.40-2.45**.

### Trigger and visual evidence

* **Trigger:** `key.attack` three times: two sword hits, one punch.
* **Evidence:**
  * the zombie flashes red;
  * the sword bursts into fragments, leaving an empty hand;
  * the punch does nothing visible;
  * the zombie's blow turns the human red and knocks him back.

### Location and set

* **Place:** a small clearing at the western edge of a `minecraft:dark_forest` (alt: `old_growth_spruce_taiga`), flat 7x7 around the anchor. It is open to the west, so the last sunlight (time 12300) rims both fighters. Grade `dramatic`, light camera shake 0.02.
* **Prep:**
  * difficulty normal;
  * removes only grass, ferns and flowers in the fight box (`#minecraft:replaceable`);
  * summons the zombie at `[0.5,0,1.75]`, facing north. It is tag `foe`, NoAI until game 2.4, 40 HP, knockback-proof, no reinforcements, with a chainmail helmet against the sun.

### Actor

* Human (keepRaceSkin), 20 HP.
* Iron chestplate, leggings and boots; no helmet, so the face is visible.
* Main hand: `iron_sword[minecraft:damage=248]`.
* Start: `[0.5,0,0.5]`, yaw 0 (facing the zombie), pitch 8.

### Shot list

| out | game | actor | camera |
| --- | --- | --- | --- |
| 0.0-1.2 | 0.0-1.2 | Squares up (0.3). First hit at 0.9: red flash, sweep. | Side-on from the east, slow push-in, fov 46 to 42. |
| 1.2-3.0 (x0.3) | 1.2-1.74 | Winds up for the next swing. | Arcs round behind the zombie's shoulder (out 2.2). |
| 3.0-4.6 (x0.25) | 1.74-2.14 | Second hit at 1.75 (out 3.04): the sword shatters, the hand is empty. | Over the zombie's shoulder onto his face and hand, fov 36. |
| 4.6-5.2 (x0.6) | 2.14-2.50 | Bare-fist punch at 2.35 (out 4.95). Zombie AI on at 2.4 (out 5.03); it strikes back at 2.40-2.45 (out 5.03-5.12). | Opens wider to the west side, fov 44. |
| 5.2-6.6 (x0.35) | 2.50-2.99 | Red flash, knocked back. | Holds both fighters, fov 42. |
| 6.6-9.0 | 2.99-5.39 | Backs off (3.2-3.8). The zombie follows; a second blow about 1 s later. | Slow pull-back and rise, fov 46. |

### Stops, slow motion, focus

| stop | out (game) | on screen | callout (EN / RU) |
| --- | --- | --- | --- |
| 1 | 1.0 (1.0) | The first sword hit landing: zombie red, sweep arc, the human's face in the low sun. | **Steel, Not Magic / Сталь, а не магия:** "A human's power is the gear in hand: no racial magic or active skills." |
| 2 | 3.3 (1.815) | The sword just shattered: fragments around an empty hand, the zombie unmoved. | **Blade Breaks / Клинок сломан:** "When the weapon breaks, nothing racial takes its place." |
| 3 | 5.65 (2.658) | The zombie's counter-blow, 4-5 ticks after it lands: the human red and recoiling after a useless punch. | **Bare Hands / Голые руки:** "A fist deals 1 damage: no claws, spells or wings to fall back on." |

* **Slow motion:**
  * x0.3 before the break;
  * x0.25 on the shatter;
  * x0.6 on the punch;
  * x0.35 on the counter-hit;
  * `tickRate` 3, so about 18 fps of rendering is needed.
* **Focus:**
  * stop 1: the actor's chest;
  * stop 2: the sword hand (actor +`[-0.35,1.1,0.45]`);
  * stop 3: the actor.

### Risks and checks on set

* **Durability per hit.** If `maledictom_combat` changes durability per hit or the attack cooldown, the sword may break on hit 1. In that case use damage 247.
* **Counter-hit timing.** It depends on the zombie staying inside reach. It is knockback-proof and the human does not move before 3.2. If a take differs, retime stop 3 to the red flash from `meta.json`.
* **Fairness.** The weakness is an absence: no active or magic racial power (the card's own claim). The clip shows exactly that moment: gear gone, nothing racial left.

---

## Text: proposed replacements (EN / RU)

The step texts are `gui.simpleraces.ponder.<clip>.<0|1|2>.title|desc`. The cards are `gui.simpleraces.ability.human.<slot>.title|summary`; the slots are `mastery`, `stamina` and `blank` (`client/gui/RaceCatalog.java:137-140`). The lang files are not edited here.

All lengths are checked against the viewer:
* callout description: 2 lines at 230 px;
* step title: about 180 px;
* card summary: 2 lines at 336 px.

| key | EN | RU | why |
| --- | --- | --- | --- |
| `ability.human.mastery.title` | Adaptive Mastery (unchanged) | Мастерство привычки | "Разгон мастерства" reads like a short combat ramp-up. The bonus is permanent and very slow (`HumanRaceMechanics.java:20-25`). |
| `ability.human.mastery.summary` | Each hit, shot and mined block slowly trains you: up to +4% melee, +5% arrow speed, +3% mining. | Каждый удар, выстрел и блок понемногу тренируют: до +4% урона, +5% к скорости стрел, +3% к добыче. | The old text leaves out arrows (`:97-121`) and gives no scale. These are the real caps (`:20-22`). |
| `ability.human.stamina.summary` | Balanced 10 ♥; sprinting and sprint-jumps cost no hunger at all. | Сбалансированные 10 ♥; спринт и прыжки на бегу не тратят сытость. | It is not "reduced" but zero (`ServerPlayerMixin.java:11-20`, `PlayerMixin.java:91-101`). |
| `ponder.human_feat.0.title` | Blade Drill | Выучка клинка | |
| `ponder.human_feat.0.desc` | Each hit trains that weapon type: +4% damage after 4,000 hits. | Каждый удар тренирует тип оружия: +4% урона за 4000 ударов. | The old text mentions spells; mastery is per weapon category (`:72-95`). |
| `ponder.human_feat.1.title` | Archer's Habit | Рука лучника | |
| `ponder.human_feat.1.desc` | Each shot makes later arrows faster: +5% after about 3,300 shots. | Каждый выстрел ускоряет следующие стрелы: +5% примерно за 3300. | `:97-121`. RU "быстрее" claimed faster progress, which is not in code. |
| `ponder.human_feat.2.title` | Miner's Hands | Руки шахтёра | |
| `ponder.human_feat.2.desc` | Each block broken speeds up mining: +3% after 12,000 blocks. | Каждый добытый блок ускоряет добычу: +3% за 12 000 блоков. | `:36-70`. Replaces the vague "any playstyle". |
| `ponder.human_pros.0.title` | Tireless Sprint | Неутомимый бег | |
| `ponder.human_pros.0.desc` | Others lose a drumstick per 80 blocks of sprinting; a human, none. | За 80 блоков спринта другие теряют деление голода, человек — ничего. | There is no sprint-**speed** bonus. The perk is zero sprint exhaustion. |
| `ponder.human_pros.1.title` | Free Jumps | Прыжки даром | |
| `ponder.human_pros.1.desc` | Sprint-jumps are free too; other races pay hunger for every one. | Прыжки на бегу тоже бесплатны, а другим каждый стоит сытости. | `PlayerMixin.java:91-101`. Stop 2 is a sprint-jump. |
| `ponder.human_pros.2.title` | 10 Hearts, No Flaws | 10 сердец без изъянов | Keeps the old "10 hearts" idea for the final stop. |
| `ponder.human_pros.2.desc` | Still full after the run: 10 hearts and no racial weaknesses. | После забега шкала полна: 10 сердец и никаких расовых слабостей. | What stop 3 shows on the HUD. |
| `ponder.human_cons.0.title` | Steel, Not Magic | Сталь, а не магия | |
| `ponder.human_cons.0.desc` | A human's power is the gear in hand: no racial magic or active skills. | Сила человека — в снаряжении: ни расовой магии, ни активных умений. | "Flight or stars" names other races' abilities, and the viewer sees neither. |
| `ponder.human_cons.1.title` | Blade Breaks | Клинок сломан | The EN and RU titles disagreed ("Gear-Driven Power" / "Без бесплатных баффов"). |
| `ponder.human_cons.1.desc` | When the weapon breaks, nothing racial takes its place. | Когда оружие ломается, заменить его нечем. | What stop 2 shows. |
| `ponder.human_cons.2.title` | Bare Hands | Голые руки | |
| `ponder.human_cons.2.desc` | A fist deals 1 damage: no claws, spells or wings to fall back on. | Кулак наносит 1 урона: ни когтей, ни заклинаний, ни крыльев. | An empty hand gets no mastery bonus either (`:172-174`). |

`ability.human.blank.*` ("No Innate Magic") is accurate; keep it.

Other text notes (not changed here):
* The human select tooltips reuse dwarf-named keys: `human_select.tooltip_dwarves_are_stout_skilled_craft` and `tooltip_passive_mine_faster_in_dark` (`RaceCatalog.java:138-140`). This is cosmetic but confusing for translators. The texts themselves are accurate ("sprinting does not consume hunger").
* `gui.simpleraces.role.human` RU "Универсальный мастер" and EN "Versatile Adventurer" differ in meaning. Both are fine; align them if consistency matters.
