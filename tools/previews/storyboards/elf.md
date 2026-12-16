# Elf: ability preview storyboards

Clips: `elf_feat` (Forest Spirits), `elf_pros` (Bowmaster of the Woods), `elf_cons` (Meat Is Poison).
Scene drafts: `tools/previews/scenes/elf_feat.json`, `elf_pros.json`, `elf_cons.json`. All three use `anchor [0,64,0]` as a placeholder; every other coordinate is relative to it.
Times below: **game** means game seconds from record start (the `actions` clock). **out** means video seconds (the camera, `stops` and `timeRemap` clock).
Paths are relative to `src/main/java/net/simpleraces/` unless they start with `src/` or `tools/`.

## Race setup (all elf clips)

* **Apply the race.** `"race": "elf"` makes the director call `ServerBridge.applyRace` (`src/director/java/net/simpleraces/director/ServerBridge.java:103-130`). That runs `DeselectProcedure`, which runs `RaceStateCleanup.reset` (`procedures/race/RaceStateCleanup.java:140-188`), and then `SelectedElfProcedure.execute` (`procedures/SelectedElfProcedure.java:12-32`). It is the same call `network/RaceSelectionManager.java:238` makes.
  The reset matters because it refills all three Forest Spirits (`RaceStateCleanup.java:163-164`). A take that starts with a spirit on cooldown dodges less often (elf_feat) or keeps a spirit that can dodge a poison tick (elf_cons).
* **Set the skin.** `actor.keepRaceSkin` is `true` in all three scenes. That is also the director default (`Take.java:263`). `ServerBridge.java:128` writes it after the reset has cleared it (`RaceStateCleanup.java:159`).
  * With `true`, the elf wears the elf race skin (`client/RaceSkins.java:16`).
  * With `false`, you get the account skin plus the ear overlay (`procedures/KleidersTestingProcedure.java:109-110`), which reads far less as an elf.
* **Size.** Pehkui sets height 1.0 and width 0.9 (`procedures/ResizerProcedure.java:36-37`, config `elf_resize`). The elf is 1.8 blocks tall and 0.54 wide. Camera distances below assume this.
* **No race keys.** Only `key.simpleraces.open_select` exists (`init/SimpleracesModKeyMappings.java:24`). Every elf mechanic is either passive (the dodge, the forest buffs) or runs off vanilla `key.use`: drawing a vanilla bow, or eating.
* **Base numbers** (defaults, `configuration/SimpleRPGRacesConfiguration.java:162-171`).
  * 16 HP (8 hearts), set in `SelectedElfProcedure.java:20-25`.
  * 3 Forest Spirits at 15% each, so 45% to dodge with all three (`procedures/RaceLegacyCombatEvents.java:223-227`).
  * A dodge costs one spirit for 30 s (`:228-235`), or 15 s near dense trees (`procedures/race/ElfRaceMechanics.java:92-97`).
  * Bow and crossbow hits: x1.35 for elves, x1.0 for cyclops, x0.7 for every other race (`RaceLegacyCombatEvents.java:323-330`, `:366-400`).
  * Near dense trees: Night Vision, +20% movement speed and x2 spirit recharge (`ElfRaceMechanics.java:43-65`).
* **Game mode.** All scenes use `survival`: a bow needs arrows and food can only be eaten below a full bar. No use click hits a block. The bows aim at entities, and the steak is eaten while the crosshair rests on a campfire, which has no recipe for cooked beef and passes the click on to eating.
* **HUD and composition.** All three clips use `hud:false`.
  * The viewer draws the step card on every frame (`client/gui/RaceSelectionScreen.java:697-725`). It is 248 of 320 px wide and 47 px tall at the bottom left, so it covers x 2.5-80% and y 70-96% of the picture.
  * Hearts, the spirit bar (`client/renderer/OverlayRenderer.java:188-273`) and the effect icons would sit under it, so no step relies on the HUD.
  * Every subject that proves a step stays in the upper 70% of the frame.
* **Filming config.** `elf_feat` and `elf_cons` need `elf_dodge_chance_per_spirit = 1.0` in `config/simpleraces-common.toml` (COMMON, reloads live). Restore `0.15` after filming. `elf_pros` does not depend on it.

---

## elf_feat: Forest Spirits

**In one line:** in bullet time, a crossbow bolt flies straight at the elf's chest and bounces off without a scratch. She turns and draws on the shooter.

### Mechanics (code facts)

* `onLivingAttack` handles `LivingIncomingDamageEvent` (`procedures/RaceLegacyCombatEvents.java:211-240`).
  * It skips fire and bypass-invulnerability damage (`:217`), so melee, arrows and magic all qualify.
  * The chance is 0.15 x available spirits (`:223-226`): 45% with three.
  * On success the event is cancelled (`:227`), so there is no damage, no knockback and no red flash.
  * One spirit goes on a 600-tick cooldown (`:228-235`) and the `ELF_DODGE` sound plays (`:236`).
* **The spirits have no world model.** They exist only as the HUD bar (`OverlayRenderer.java:188-273`). The legacy text "orbit around the Elf" / "flashes" has nothing in code behind it.
* **Vanilla turns a cancelled arrow hit into a bounce.** `AbstractArrow.onHitEntity` deflects the arrow in REVERSE (x-0.5) and then scales its velocity by 0.2. The bolt rebounds at about a tenth of its speed and drops at the elf's feet.

### Trigger and visual evidence

* **Trigger:** any qualifying hit. A summoned arrow is deterministic (fixed spawn tick, position and velocity); a live pillager's shot is not.
* **Evidence:** the bolt visibly reaches the chest and bounces back, and the elf does not flinch: no red tint, no knockback. Without the HUD this is the only honest proof, so do not add spirit VFX.
* **The bolt:**
  * at game 3.3, a `cmd` action summons an arrow 0.7 blocks in front of the pillager at y +1.42, with `Motion [-2.4, 0.06, 0]`, `crit`, `damage 2`, `pickup 0`;
  * it reaches the elf's chest (y about 1.43) on its 4th tick, at game 3.5;
  * in the same tick as the spawn, the pillager's charged crossbow is swapped for an empty one, so the spawn reads as the shot.

### Location and set

* **Biome and light:** a `minecraft:birch_forest` glade at golden hour (`time 11500`). The low western sun is behind the opening camera; white trunks frame the background.
* **Ground:** flat grass at x -5..10, z -1..8. No trees, and no flowers or tall grass above knee height. Birch trunks only as backdrop beyond z -3 and east of x 11.
* **Bolt lane:** x 1..9 along z 0, clear 1-2 blocks up. Prep only removes leaves, so pick a spot without logs or fences in the lane.
* **Shooter:** a pillager (`tag:shooter`) 9 blocks east, facing west, with `NoAI`, `Invulnerable` and `Silent`. Holding a crossbow keeps it in the crossbow-aim pose. NoAI mobs do not move at all (vanilla `Mob.isEffectiveAi`), so it stays on its mark.
* **Scouting:** `tools/previews/scout.py find elf_feat --biome minecraft:birch_forest`, then `scout.py set elf_feat X,Y,Z`.

### Actor

The elf holds a bow and has 4 arrows. No armor, which keeps the race skin readable. 16 HP, facing south, three spirits ready.

### Shot list

| out | game | beat | camera (one move per beat) | on screen |
| --- | --- | --- | --- | --- |
| 0.0-2.4 | 0-2.4 | establish | South-west. Eased push-in from 7.4 to 4.7 blocks, fov 48 to 42. | The elf alone in the glade, bow in hand. The pillager is small at the right edge. |
| 2.4-4.2 | 2.4-3.4 | action | Slow motion 0.2x from out 3.2. One lateral glide east to a wide profile of the lane. | The crossbow snaps empty (out 3.7). The bolt crosses from the pillager (right) toward the elf (left). |
| 4.2-5.6 | 3.4-3.68 | proof | Swoop in to 3 blocks off the elf's chest, fov 40. | Impact at out 4.7: the bolt bounces off and tumbles. The elf is untouched. |
| 5.6-8.6 | 3.68-6.68 | payoff | Real time. Slow arc behind the elf's shoulder, ending at fov 34 on the shooter. | She turns (game 3.85) and draws (game 4.5). Her bow makes the pillager glow. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 2.4 (2.4) | The calm elf, centre frame at 4.7 blocks | `actor +[0,1.0,0]` |
| 1 | 4.2 (3.4) | The bolt mid-flight, halfway between the pillager and the elf | `nearest:minecraft:arrow` |
| 2 | 5.2 (3.6) | Two ticks after impact: the bolt bouncing off, the elf unhurt | `actor +[0.3,1.35,0]` |

The `timeRemap` runs at 0.2x from out 3.2 to 5.6 (game 3.2 to 3.68), so the 0.2-s flight lasts a full second of video. `tickRate` is 3.

### Risks and checks on set

* **Random dodge.** At the default 0.15 per spirit, only 45% of takes bounce. A failed take shows a red flash and an arrow stuck in the elf. Film with `elf_dodge_chance_per_spirit = 1.0` (every hit is dodged) and restore 0.15 afterwards, or keep retaking until the bolt bounces.
* **Spirits must be full.** applyRace refills them. A manual retake without the director reset may start with one spirit on cooldown.
* **Bolt path.** Logs, fences or low branches in the lane stop the bolt. If it lands at the head or the legs, nudge the spawn height `~1.42` or the `Motion` y.
* **Bolt focus.** `nearest:minecraft:arrow` needs the bolt to be the only arrow entity within 64 blocks. The director clears entities, and the elf's arrows are inventory items.
* **The glow at the end** is the elf_pros mechanic: bow sight reaches 10 blocks and the pillager stands at 9. Set `elf_bow_sight = false` for a pure dodge clip; the draw still reads as a counter.
* **Shaders.** Some packs hide the glow outline. It only matters for the last second here.

---

## elf_pros: Bowmaster of the Woods

**In one line:** at night the elf draws on a spider in the ferns. Her bow outlines it in white and two arrows drop it. As she sprints for the forest, the night lights up.

### Mechanics (code facts)

* **Bow sight** (`procedures/ElvenBowProcedure.java:24-48`).
  * It fires on `LivingEntityUseItemEvent.Start` when a vanilla bow is in the main hand (`:38`).
  * It runs `effect give @e[type=!player, distance=..10] glowing 2 1 true` (`:44`): every non-player entity within 10 blocks glows for 2 s, renewed on every draw.
  * Config `elf_bow_sight` (`SimpleRPGRacesConfiguration.java:163`).
* **Ranged bonus** (`RaceLegacyCombatEvents.java:323-330`, `:366-400`).
  * Bow or crossbow projectile damage is x1.35 for elves (config `elf_bow_multiplyer` 0.35), x0.7 for most races and x1.0 for cyclops.
  * A full-draw arrow does ceil(3.0 x 2) = 6, plus a crit bonus of 0-4. After x1.35 that is 8.1-13.5.
  * A spider has 16 HP, so it always takes exactly two elf shots. Most other races need three.
* **Forest buffs** (`procedures/race/ElfRaceMechanics.java:43-65`, `:127-195`).
  * The scan runs every 5 ticks (`:138-149`). It samples the block under the elf and 8 points 5 blocks around it (`:151-168`). Each sample needs at least 20 leaves and 6 logs in an 11x11 column, from 1 block below to 8 above (`:170-195`).
  * As a result, the buffs switch on up to about 10 blocks before the first trees.
  * While active, plus 20 ticks of grace (`:127-136`), the elf gets:
    * Night Vision when the sky is visible (`:49-53`): 260 ticks, renewed below 220, hidden (`procedures/race/RaceEffects.java:18-19`, `:62-63`);
    * +20% movement speed (`:55-65`);
    * x2 spirit recharge (`:92-97`).
  * Night Vision sits on the local player, and the client lightmap follows `minecraft.player`. The whole frame brightens even though the camera is free. The duration never drops below 200 ticks, so there is no flicker.

### Trigger and visual evidence

* **Glow:** drawing the bow (`use` action). The spider gets a white outline through the ferns, which reads very strongly at night.
* **Damage:** two shots, a red flash, and the spider dies on the second. The number itself cannot be shown; the step text carries it.
* **Forest:** the sprint toward the treeline. The dark night scene lights up and the elf accelerates.
* **No HUD:** the FOREST_BLESSING icon (`procedures/race/RaceStatusEffectHandler.java:28-29`) and the green screen-edge overlay (`OverlayRenderer.java:77`) are hidden, so the clip relies on the lightmap.

### Location and set

* **Biome and light:** a meadow at the edge of a dense forest. `time 18000` (midnight) on day 0 gives a full moon. A clear sky.
* **Meadow:** flat, open grass from z +6 to z -11 and x -8..9. **No tree within 10 blocks of the anchor in any direction**; otherwise the buffs are already on when the take starts.
* **Treeline:** oak or dark oak at z -12..-14, straight ahead (north), with dense canopy behind it.
* **Lane:** a flat, walkable lane through the trees at x 0..1 out to z -24, with no logs, bushes or holes.
* **Prey:** a NoAI spider (`tag:prey`) 8 blocks ahead at (1.5, 0, -7.5), inside the 10-block glow radius. Prep places three ferns around it for texture. `doMobLoot false` hides string and XP orbs.
* **Scouting:** `scout.py find elf_pros --biome minecraft:forest --count 6`. From the contact sheet, pick a candidate with open ground to the south and trees about 12 blocks to the north. Or hand-pick a forest edge and run `scout.py shots elf_pros X,Y,Z`.

### Actor

The elf holds a bow and has 16 arrows. No armor, 16 HP, facing north.

### Shot list

| out | game | beat | camera (one move per beat) | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.2 | 0-1.2 | establish | Over the elf's right shoulder. Push-in, fov 46 to 42. | The bow is drawn at 0.4. The spider, 8 blocks ahead, lights up with a white outline among the ferns. |
| 1.2-3.3 | 1.2-3.3 | action | The same push-in continues, fov 40. | Shot 1 releases at 1.7 and hits at about 1.85 (red flash). The second draw at 2.3 renews the glow. |
| 3.3-4.9 | 3.3-3.78 | proof | Slow motion 0.3x. The camera flies alongside the second arrow and ends 3.5 blocks from the spider, about 1 block off the ground. | Release at game 3.5 (out 3.97), kill at about 3.65 (out 4.46). The spider flashes red and topples. |
| 4.9-9.3 | 3.78-8.18 | payoff | Real time. The camera lifts off the kill spot, then trails the elf from behind-right at about 4 blocks. | She turns north (4.0) and sprints (4.35). Near the treeline the night brightens, and she runs into the trees 20% faster. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 1.2 (1.2) | Bow drawn; the spider outlined 8 blocks ahead | `pos [1.5,0.5,-7.5]` |
| 1 | 4.8 (3.75) | The second arrow has landed; the spider is red and tipping over | `pos [1.5,0.4,-7.5]` |
| 2 | 8.5 (7.38) | The elf among the trees, the forest lit by Night Vision | `actor +[0,1.0,0]` |

* **Slow motion:** 0.3x from out 3.3 to 4.9. `tickRate` is 4.
* **Why fixed positions for the spider:** stops 0-1 and the camera keys to 4.8 use fixed points, because `tag:` refs only stay cached while the entity `isAlive()` (`src/director/.../Take.java:855-861`). A dying spider would make the reference flicker.

### Risks and checks on set

* **Where the forest trigger fires.** It depends on how dense the treeline is. With the trees at z -12 it should fire as the elf passes z -2..-4 (game 4.8-5.3, out 5.9-6.4). Dry-run, and if the brightening comes too early or too late, move the anchor 2-3 blocks along the lane. The light must not be on at stop 0.
* **Shaders.** Some shader packs drop the vanilla glowing outline or handle night vision differently. Dry-run stop 0 with the pack you film with.
* **Two shots.** The aim snaps to the spider at 60% of its height. If shot 1 misses (ferns or grass do not block arrows; leaves or logs would), lower the camera-side clutter. If the spider survives shot 2, the take is still honest, but stop 1 needs re-timing from `meta.json`.
* **Stop 1 timing.** The kill depends on the arrow flight (3 ticks predicted). Stop 1 sits 2 ticks after the predicted hit; if `meta.json` shows the hit later, move it.
* **The sprint lane** must be walkable for 20+ blocks. A bump stops the sprint and kills the "+20% speed" read.

---

## elf_cons: Meat Is Poison

**In one line:** at a dusk campfire the elf eats a steak. Seconds later the poison bites, and she doubles over as it hits again every 1.25 s.

### Mechanics (code facts)

* `ElfEatsMeatProcedure` (`procedures/ElfEatsMeatProcedure.java:24-41`) fires on `LivingEntityUseItemEvent.Finish`.
  * If the item is in `#minecraft:meat` (`:38`), it applies Poison I for 100 ticks with no particles and no icon (`:40`). Config `elf_meat_restrict`.
  * The tag covers raw and cooked beef, pork, mutton, chicken, rabbit and rotten flesh. Fish are not in it.
* Eating succeeds: the food and saturation are gained normally. There is no "recoil", refusal or nausea in code.
* **Vanilla Poison I** deals 1 damage every 25 ticks while health is above 1. With 100 ticks that is 4 damage, 2 hearts, and it never kills.
* **Poison is magic damage**, so a Forest Spirit can dodge it. Prep spends all three spirits first, so every tick lands.

### Trigger and visual evidence

* **Trigger:** holding `use` with cooked beef for 1.6 s (32 ticks), from game 2.0 to 3.6.
* **Evidence:**
  * the eating particles and the steak vanishing from the hand;
  * then a red hurt flash at game ~3.65, 4.9, 6.15 and 7.4 with nothing else hitting her;
  * the elf doubles over (pitch 55) after the first tick and slowly straightens.
* The poisoned hearts would be the textbook proof, but the step card covers them. The step texts name the poison.

### Location and set

* **Biome and light:** plains or meadow at dusk (`time 12600`, orange sky just after sunset). **No trees within 12 blocks.** Otherwise Night Vision brightens the dusk and spirits recharge twice as fast.
* **Ground:** flat grass at x -5..4, z -2..7.
* **Props (prep):**
  * a lit campfire 2 blocks south of the elf with raw beef and mutton on the grill. Cooking takes 600 ticks, so they never finish in the take, and the smoke rises past the elf;
  * a spruce log as a seat at (-2, 0, 2), so the shot reads as a camp.
* **Scouting:** `scout.py find elf_cons --biome minecraft:meadow` (or `minecraft:plains`).

### Actor and the food setup

* The elf holds one cooked steak. No armor, 16 HP, facing the campfire.
* **Hunger:** `effect give @s hunger 3 255 true` burns 76.8 exhaustion in 3 s. That is saturation 5 to 0 and food 20 to about 6. The effect ends during the 4-s warm-up.
  * The steak (+8) then leaves food at about 14, below 18, so natural regeneration cannot hide the poison damage.
* **Spirits:** three `/damage @s 1 minecraft:generic` in prep, with the dodge chance at 1.0, are each dodged and each cost a spirit. No damage is taken, and no spirit returns before the take ends (30 s cooldown).

### Shot list

| out | game | beat | camera (one move per beat) | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.6 | 0-1.6 | establish | South-east, low, push-in from 5.8 to 4.9 blocks, fov 44. | Dusk camp. Raw meat sizzles on the campfire; the elf looks down at the steak in her hand. |
| 1.6-2.9 | 1.6-2.9 | action | One arc around her front to the west side, ending 3 blocks off her face, fov 36. | She eats from game 2.0: particles at the mouth. |
| 2.9-4.3 | 2.9-3.82 | proof | Slow motion 0.4x from out 3.45. Slight push toward the face. | She finishes at game 3.6 (out 3.83). The first poison tick hits at ~3.65 (out 3.95): red flash. |
| 4.3-8.6 | 3.82-8.12 | payoff | Real time. Slow pull back and up to about 6.5 blocks, fov 44. | She doubles over (game 4.1) and straightens (5.4). Red flashes at out 5.38, 6.63 and 7.88. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 1.6 (1.6) | The steak in her hand above the campfire with raw meat | `actor +[-0.35,0.85,0.15]` (her right hand) |
| 1 | 2.9 (2.9) | Mid-bite: eating particles at the mouth | `actor +[0,1.5,0.2]` |
| 2 | 4.3 (3.82) | 2-3 ticks after the first poison tick, still red | `actor +[0,1.1,0]` |

The slow motion is 0.4x from out 3.45 to 4.25. `tickRate` is 5.

### Risks and checks on set

* **Dodged poison ticks.** If a spirit survives the prep, the first poison tick may be dodged: no flash, a wasted stop. Check that the config is at 1.0 and that the prep output shows three dodges (no damage). Restore 0.15 afterwards.
* **Food level.** If the steak cannot be eaten (food still 20), the hunger effect did not apply; check the prep output. If food is 18 or more after eating, regeneration may heal between ticks. That is harmless without the HUD but less honest.
* **Stop 2.** It assumes the Finish event at game 3.6. If eating starts a tick late, the first flash moves too; re-time from `meta.json` to 2-4 frames after the flash.
* **Forest nearby** turns on Night Vision and spoils the dusk grade. Keep 12+ blocks from trees.
* **Campfire smoke** can blow across the face close-up. The camera keeps west of the smoke column; if it drifts into frame, move the campfire one block east.

---

## Text: proposed replacements (EN / RU)

Step texts are `gui.simpleraces.ponder.<clip>.<0|1|2>.title|desc`. Cards are `gui.simpleraces.ability.elf.<slot>.title|summary`. The lang files are not edited here.

Width checks: each desc wraps at 230 px and shows at most 2 lines (`RaceSelectionScreen.java:698-700`). A title gets about 180 px after the "STEP n/3" badge. A summary wraps at 336 px, 2 lines (`:540-541`). Every line below fits by an estimate from the default font's glyph widths; the tightest are about 225 px.

| key | EN | RU | why |
| --- | --- | --- | --- |
| `ponder.elf_feat.0.desc` | Up to 3 Forest Spirits; each gives a 15% chance to dodge a hit. | До 3 духов леса; каждый даёт 15% шанс увернуться от удара. | Spirits do not orbit; they are a HUD bar. 15% per spirit (`RaceLegacyCombatEvents.java:223-226`). |
| `ponder.elf_feat.1.desc` | Melee, arrows, magic: any hit except fire and void damage... | Удар, стрела, магия: любой урон, кроме огня и пустоты... | Not only mob swings: everything except IS_FIRE and BYPASSES_INVULNERABILITY (`:217`). |
| `ponder.elf_feat.2.desc` | No damage, no knockback; the spirit returns in 30 s (15 s in forests). | Ни урона, ни отбрасывания; дух вернётся через 30 с (в лесу за 15 с). | There is no flash, only a sound (`:236`). Cooldown `:231`, forest x2 `ElfRaceMechanics.java:92-97`. |
| `ponder.elf_pros.0.desc` | Drawing a bow outlines all creatures within 10 blocks for 2 s. | Натянутый лук на 2 с подсвечивает всех существ в 10 блоках. | The glow comes from the draw, reaches 10 blocks (not "distant") and lasts 2 s (`ElvenBowProcedure.java:38-44`). |
| `ponder.elf_pros.1.desc` | Bow and crossbow hits deal +35% damage; most races deal -30%. | Луки и арбалеты наносят +35% урона; у большинства рас -30%. | Not tied to a full draw; crossbows count; no accuracy bonus (`RaceLegacyCombatEvents.java:366-400`). |
| `ponder.elf_pros.2.desc` | Among dense trees: night vision, +20% speed, spirits recharge 2x faster. | Среди деревьев: ночное зрение, +20% скорости, духи вдвое быстрее. | Triggered by tree density, not biome. There is no regeneration (`ElfRaceMechanics.java:43-65`, `:92-97`, `:151-195`). |
| `ponder.elf_cons.0.title` | Meat Is Poison | Мясо — яд | The elf can eat meat; it poisons her. |
| `ponder.elf_cons.0.desc` | Any meat, raw or cooked, poisons the Elf. Fish and plants are safe. | Любое мясо, даже жареное, отравляет эльфа. Рыба и растения безопасны. | `#minecraft:meat` (`ElfEatsMeatProcedure.java:38`); fish are not in the tag. |
| `ponder.elf_cons.1.title` | (keep: Eating Meat) | Съесть мясо | It is not an "attempt": the steak is eaten. |
| `ponder.elf_cons.1.desc` | The steak still fills hunger, but Poison I sets in for 5 seconds. | Стейк утоляет голод, но сразу вызывает Отравление I на 5 секунд. | There is no recoil: Poison 100 ticks, amplifier 0 (`:40`). |
| `ponder.elf_cons.2.title` | (keep: Sickness Penalty) | Отравление | No nausea is applied. |
| `ponder.elf_cons.2.desc` | Poison hits every 1.25 s, up to 2 hearts. Stick to bread, crops and fish. | Яд бьёт каждые 1,25 с, до 2 сердец. Ешьте хлеб, овощи и рыбу. | Matches stop 2 (vanilla Poison I: 4 ticks of 1 damage in 5 s). |
| `ability.elf.spirits.summary` | Up to 3 Forest Spirits, each a 15% chance to fully dodge a hit; a spent spirit returns in 30 s. | До 3 духов леса, каждый — 15% шанс полностью увернуться; потраченный дух вернётся через 30 с. | "High chance" is at most 45% by default. |
| `ability.elf.bow.summary` | +35% bow and crossbow damage; a drawn bow reveals foes within 10 blocks; +20% speed in forests. | +35% урона луков и арбалетов; натянутый лук подсвечивает врагов в 10 блоках; +20% скорости в лесу. | No regeneration in code; the glow is 10 blocks on draw. |
| `ability.elf.meat.summary` | Only 8 hearts of health, and any meat poisons the Elf for 5 seconds. | Всего 8 сердец здоровья, а любое мясо отравляет эльфа на 5 секунд. | There is no heavy-armor penalty anywhere in code. |

Other text errors found (legacy select tooltip; not changed here):
* `elf_select.tooltip_passive_mine_faster_in_dark.extended`: "§bStruck foes shimmer§r, revealed in ethereal light" and RU "Попадание стрелой подсвечивает врага" are wrong. The glow comes from **drawing** the bow, not from hits.
  * EN: "- §bDrawing a bow makes creatures within 10 blocks glow§r for 2 s"
  * RU: "- Натянутый лук подсвечивает существ в 10 блоках на 2 с (§bGlowing§r)"
