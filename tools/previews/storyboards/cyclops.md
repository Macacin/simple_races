# Cyclops: ability preview storyboards

Clips: `cyclops_feat` (One-Eyed Focus), `cyclops_pros` (Siege Stride, fast crossbow, full ranged damage), `cyclops_cons` (Blind Spot and the backstab).
Scene drafts: `tools/previews/scenes/cyclops_feat.json`, `cyclops_pros.json`, `cyclops_cons.json`. All three use `anchor [0,64,0]` as a placeholder; every other coordinate is relative to it.
Times below: **game** means game seconds from record start (the `actions` clock). **out** means video seconds (the camera, `stops` and `timeRemap` clock).
Paths are relative to `src/main/java/net/simpleraces/` unless they start with `src/` or name another repo.
Location recipes (already in `sets.json`, which matches these designs): `cyclops_feat` `{"biome": "minecraft:beach", "mode": "land", "allowWet": 0.15, "radius": 60}`, `cyclops_pros` `{"biome": "minecraft:savanna_plateau", "mode": "land"}` (windswept_savanna is rarely flat enough for its 22-block lane), `cyclops_cons` `{"biome": "minecraft:sparse_jungle", "mode": "land", "radius": 60}`.

## Race setup (all cyclops clips)

* **Apply the race.** The director's `ServerBridge.applyRace` (`src/director/java/net/simpleraces/director/ServerBridge.java:141-168`, cyclops at `:159`) runs `DeselectProcedure.execute(player, true)` and then `SelectedCyclopsProcedure.execute` (`procedures/SelectedCyclopsProcedure.java`):
  * `selectRace("cyclops")` (`:27`);
  * max health 22, that is 11 hearts (`:29-34`; config `configuration/SimpleRPGRacesConfiguration.java:282`);
  * `CyclopsRaceMechanics.refreshAttributes` (`:35`): spell power -35%, mana regen -25%, swim speed -20% (`procedures/race/CyclopsRaceMechanics.java:540-549`; config `:287-288`). None of these is filmed.
* **Inventory.** `resetActor` clears the inventory and all effects (`ServerBridge.java:182-198`); the director then gives `mainhand` and `hotbar`. Arrows come from a `give` action into slot 9.
* **Skin and size.** `keepRaceSkin` defaults to true (`ServerBridge.java:166`), so the take shows `textures/entities/cyclops.png` (`client/RaceSkins.java:30`). Pehkui scales him 1.10 / 1.12 (`procedures/ResizerProcedure.java:44-46`): 1.98 blocks tall, eyes at about 1.78. Camera distances below assume this.
* **No race keys.** Only `key.simpleraces.open_select` exists (`init/SimpleracesModKeyMappings.java:24`). Everything is `key.use`, the `use` action in scenes, with `dur` as the hold time:
  * a drawn bow (or a trident, or any non-crossbow projectile weapon) builds focus while it is being used (`CyclopsRaceMechanics.java:589-595`);
  * a loaded crossbow is hold-to-aim. RMB down is cancelled on the client and the server and starts the aim (`client/CyclopsClientHandler.java:45-64`; `CyclopsRaceMechanics.java:173-186`, `:213-225`). A heartbeat every 8 ticks keeps it alive, and RMB up fires the bolt through `handleClientAimPacket` (`CyclopsClientHandler.java:78-97`; `CyclopsRaceMechanics.java:188-210`).
* **Focus** (`CyclopsRaceMechanics.java:101-171`, ticked from `procedures/race/RaceDelegateDispatcher.java:45`):
  * +1 per tick while aiming, -4 per tick otherwise (`:126-133`). It locks at 50 ticks, 2.5 s (`:661-666`; config `:283`), with experience-orb and spyglass sounds (`:136-141`).
  * The lock target is the best living entity within 64 blocks inside a cone of about 20.8° around the look (`:143-154`, via `procedures/race/SeleniteRaceMechanics.java:771-799`; the cone is `dot >= 0.935` at `:785`).
  * The next projectile consumes the focus (`:243-331`):
    * speed x1.75, capped at 5.4 b/t for arrows (`:311-321`; config `:285`);
    * crit arrow (`:322-324`) and a trident-thunder sound (`:296-297`);
    * homing for up to 140 ticks with one CRIT particle per tick (`:333-392`; turn rate `:378`; trail `:390-391`).
  * On impact: x1.45 damage (`:402-409`; config `:284`). Non-boss mobs are also stunned (`:478-514`):
    * a crit burst and a flash at the eyes, plus an anvil sound;
    * Slowness VI for 35 ticks and Weakness II for 40;
    * navigation stopped, velocity x0.15, 40 poise damage.

    Bosses (boss tag or at least 150 max HP, `:672-677`) get only Slowness II for 25 ticks and poise damage.
* **What the camera can show.** The focus has no world-space visual:
  * the model does not change (`client/renderer/CyclopsModelRenderer.java` has no focus code);
  * the `CYCLOPS_FOCUS` effect is synced with particles off (`procedures/race/RaceStatusEffectHandler.java:44-45`, `:57-60`);
  * the reticle is a GUI overlay drawn at screen centre (`client/renderer/OverlayRenderer.java:369-414`), which would float meaninglessly over a third-person shot;
  * the sniper zoom (`CyclopsClientHandler.java:99-117`) is overridden by the director FOV (`src/director/java/net/simpleraces/director/PreviewDirector.java:194-198`).

  So all three clips run with `hud: false`. The proof is the held aim, the shot, its trail and the stun, and the callouts name the 2.5-s lock.
* **Ranged damage.** Player bow and crossbow hits go through `getRangedDamageMultiplier` (`procedures/RaceLegacyCombatEvents.java:323-330`, `:366-383`, `:385-400`): elves get a bonus, a Cyclops gets x1.0, and every other race gets x0.7.
* **Game rules.** Adventure mode, difficulty normal, `doMobLoot false`. `/summon` with NBT skips `finalizeSpawn`, so there are no jockeys and no random gear.

---

## cyclops_feat: One-Eyed Focus

**In one line:** the giant holds a loaded crossbow on a charging ravager for 2.5 s. The focused bolt bends off his aim line onto the beast and stops its charge dead.

### Mechanics (code facts)

* **Aim and lock.** The hold-to-aim crossbow and the focus timings are as in Race setup.
* **Aim point.** He aims 10° east of the lane. The ravager stays inside the 20.8° lock cone, so it becomes the lock target (`SeleniteRaceMechanics.java:771-799`), and the bolt is given that target (`CyclopsRaceMechanics.java:265-277`, `:303-309`).
* **Flight.** A crossbow arrow leaves at 3.15 b/t; x1.75 gives 5.5, capped at 5.4 b/t (`:318`). The homing turns 30% per tick toward the target's predicted position beyond 6 blocks and 48% within 6 (`:366-380`), leaving one CRIT particle per tick (`:390-391`).
* **Impact.**
  * x1.45 damage (`:408`).
  * The stun (`:478-514`): 16 crit particles and a FLASH at the eyes (`:482-487`), then Slowness VI for 35 ticks with visible swirls, Weakness II, navigation stop and velocity x0.15 (`:503-508`).
  * A ravager has 100 HP, so it is not a boss (`:672-677`).
* **Ravager speed.** About 3.9 b/s on the ground (movement speed 0.3).

### Trigger and visual evidence

* **Trigger:** `use` held on the loaded crossbow from game 0.6 to 3.6.
* **Evidence:**
  1. A long, perfectly still aim while the ravager charges down the lane: the 2.5-s lock.
  2. The bolt leaves along his aim line, then curves onto the ravager, trailing crit sparks. An unfocused bolt would miss by about 2 blocks.
  3. The crit burst and a white flash at the ravager's eyes, Slowness swirls, and the charge stopping dead.

### Location and set

* **Biome and light:** `minecraft:beach` at golden hour (`time 11800`), warm grade.
* **Ground:** a straight, flat sand lane at x -3..4, z -27..5, with no water, boats or sugar cane on it. The camera works at x 1.5..3.4 and later flies along the lane to z -6.6.
* **Ravager:** `sr_beast`, 24 blocks north and facing him, with `attack_damage 0`. It is pinned by hidden Slowness 255 until game 0.4; `Ravager.aiStep` rewrites its speed base, so only an effect holds it.

### Actor

Cyclops with 22 HP, facing north (yaw 180), a loaded crossbow (`charged_projectiles`) in the main hand. During warm-up he looks at (3.1, 1.0, -14.3).

### Shot list

| out | game | beat | camera (one move per beat) | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.5 | 0-1.5 | the eye | Low front three-quarter from his right (fov 44), drifting round to his right shoulder | He raises the loaded crossbow (0.6) and settles. Behind the camera the ravager starts its charge (0.4). |
| 1.5-3.9 | 1.5-3.15 | the wait | Rise and pull back to high behind him (fov 46 to 42). 0.5x from out 2.4. | He holds dead still while the ravager thunders down the lane. The focus locks at about game 3.1. |
| 3.9-5.35 | 3.15-3.71 | release | Slow push down the lane (fov 38). 0.2x from out 4.8. | RMB up at game 3.6: the bolt leaves along his aim line and starts bending onto the ravager. |
| 5.35-6.4 | 3.71-3.92 | impact | In-out-cubic flight along the lane to a telephoto beside the ravager (fov 30) | The bolt strikes at about game 3.75-3.8: crit burst, flash, swirls. The charge dies. |
| 6.4-9.0 | 3.92-5.16 | aftermath | 0.5x from out 6.6. The camera drifts on along the lane and widens (fov 40 to 44). | The ravager stands stunned, crawling under Slowness VI. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 3.90 (3.15) | Focus just locked: his still aim, the ravager mid-charge 13 blocks out | `tag:sr_beast +[0,1.3,0]` |
| 1 | 5.35 (3.71) | The focused bolt in flight, bending off his aim line with its crit trail | `nearest:minecraft:arrow +[0,0,0]` |
| 2 | 6.40 (3.92) | 1-3 ticks after impact: crit burst and flash at the ravager's eyes, its charge stopped | `tag:sr_beast +[0,1.6,0]` |

`timeRemap` (out time: speed): 0: 1.0, 2.4: 0.5, 4.8: 0.2 (game 3.6-3.96), 6.6: 0.5. Game end 5.16.

### Risks and checks on set

* **Release after the lock.** The focus locks at about game 3.1 and RMB goes up at 3.6, a 0.5-s margin. The release reaches the server a tick later, so the bolt spawns at about 3.65. Check that the take shows the crit trail and the flash; if not, start the `use` earlier.
* **Short flight.** The bolt is in the air for only 2-3 ticks, about 0.4-0.75 s of video at 0.2x. Stop 1 must show it mid-flight, and stop 2 must land 1-3 ticks after the hit; slide both inside the 0.2x window, game 3.6-3.96 (TUNE AFTER TAKE 1).
* **Lock cone.** The ravager stays about 10° off his aim while it closes, inside the 20.8° cone. Uneven ground adds vertical angle, so keep the lane flat.
* **Safety.** `attack_damage 0` keeps the ravager harmless, and it is still 12 blocks away at the release. Its stun lasts until about game 5.5, past the last frame.
* **The beach.** No water, turtles or boats in the lane. Mob spawning is off and entities within 48 blocks are cleared.
* **Reference.** `nearest:minecraft:arrow` resolves to the only arrow in the world; it is removed on impact.

---

## cyclops_pros: Siege Stride, fast crossbow, full damage

**In one line:** with a huge bow drawn the giant still creeps forward where other races stand rooted, then cranks and fires two crossbow bolts 1.65 s apart.

### Mechanics (code facts)

* **Siege Stride.** maledictom_combat roots any player drawing a huge bow, `k = 0` (`maledictom_combat/src/main/java/ru/maledictom/combat/client/ClientInput.java:1252-1253`). `iceandfire:dragonbone_bow` is a huge bow (`maledictom_combat/src/main/resources/data/maledictom_combat/tags/item/huge_bows.json:9`).
  * The Cyclops handler runs after that at LOWEST priority and restores an impulse of 0.38 (`client/CyclopsClientHandler.java:119-144`).
  * Vanilla then multiplies the impulses by 0.2 for item use (the order is noted at `ClientInput.java:1245-1247`).
  * So he creeps at about 7.6% of walking speed, roughly 0.33 b/s. See Code notes.
* **Faster crossbow.** While a Cyclops charges an unloaded crossbow, the server takes one extra use tick on every even tick (`CyclopsRaceMechanics.java:228-239`). The 25-tick charge completes in about 17 ticks: 0.85 s instead of 1.25 s. The crossbow loads when RMB is released.
* **Firing.** RMB on the loaded crossbow is hold-to-aim (Race setup). A short tap fires a plain, unfocused bolt.
* **Full ranged damage.** A Cyclops gets x1.0 where most races get x0.7 (`procedures/RaceLegacyCombatEvents.java:385-400`).

### Trigger and visual evidence

* **Triggers:**
  * `use` for 2.4 s plus `move forward` with the huge bow;
  * `hotbar 1`;
  * then twice: `use` for 0.95 s (crank) and `use` for 0.1 s (fire).
* **Evidence:**
  1. A drawn huge bow on a moving body: he passes a fixed acacia stump while the bow stays drawn.
  2. The crossbow goes from empty to loaded in under a second.
  3. Two bolts 1.65 s apart, the second striking the third husk.

### Location and set

* **Biome and light:** `minecraft:savanna_plateau` at golden hour (`time 12000`), warm grade.
* **Ground:** a flat shooting lane at x -4..18, z -4..6. Prep clears the grass and sets one acacia log "stump" at (1,0,-1), a fixed reference right beside his path.
* **Targets:** three husks 13-16 blocks east, tagged `sr_t` plus `sr_t1`, `sr_t2`, `sr_t3`. They are pinned by hidden Slowness 255 for the whole clip and never burn.

### Actor

Cyclops with 22 HP, facing east.
* Hotbar 0: `iceandfire:dragonbone_bow` (the huge bow).
* Hotbar 1: an empty crossbow.
* 32 arrows in slot 9.

### Shot list

| out | game | beat | camera (one move per beat) | on screen |
| --- | --- | --- | --- | --- |
| 0.0-2.5 | 0-2.5 | siege stride | Low, static side shot 4 blocks south (fov 40) | The huge bow is drawn at 0.3 with W held. He creeps about 0.8 blocks east past the stump. |
| 2.5-3.5 | 2.5-3.0 | loose | 0.5x. The camera lifts behind his right shoulder to look down the range (fov 44). | Release at 2.7, toward `sr_t1`: 48 ticks, 2 short of the lock, so a plain shot. |
| 3.5-5.0 | 3.0-4.5 | crank | Front-right medium shot on him (fov 42) | He swaps to the crossbow (3.0), turns to `sr_t2` and cranks from 3.45. It loads on release at 4.4. |
| 5.0-6.8 | 4.5-6.3 | volley | Holds front-right, then swings behind his right shoulder | Tap at 4.6: bolt 1 at `sr_t2`. He cranks again (4.9-5.85), turns to `sr_t3` and taps at 6.25. |
| 6.8-9.0 | 6.3-7.9 | hit | 0.5x until out 8.0. Looking down the range at `sr_t3`, then widen (fov 44 to 46). | Bolt 2 strikes the third husk. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 2.00 (2.00) | Mid-creep, the huge bow fully drawn, level with the stump | `actor +[0,1.0,0]` |
| 1 | 5.00 (4.50) | The crossbow already loaded, about a second after he started cranking | `actor +[0,1.45,0]` |
| 2 | 7.44 (6.62) | Bolt 2 lands on the third husk, 1.65 s after bolt 1 | `tag:sr_t3 +[0,1.2,0]` |

`timeRemap` (out time: speed): 0: 1.0, 2.5: 0.5, 3.5: 1.0, 6.8: 0.5, 8.0: 1.0. Game end 7.9.

### Risks and checks on set

* **Huge bow mods.**
  * `iceandfire:dragonbone_bow` needs Ice and Fire in the filming pack; otherwise use `alexscaves:dreadbow` (`huge_bows.json:10`).
  * maledictom's bow module must be on (`Bows.on()`, `ClientInput.java:1253`). Without it every race walks while drawing at the vanilla 20%, the beat proves nothing, and it should be cut.
* **The creep is small.** He moves about 0.8 blocks in 2.4 s. The low side shot and the stump make that readable, so do not widen it. If the 0.2 compensation is fixed in code (see Code notes), he will walk about 1.6 b/s (3.9 blocks) and the static shot must become a track.
* **Plain bow shot.** The release at 2.7 is 48 ticks into the draw, 2 short of the lock. A late press could shift it. A focused shot here does no harm but shows the feat early. If the take shows a crit trail, release at 2.6.
* **Crossbow taps.** A 0.1-s tap must fire. If a tap only starts the aim, lengthen it to 0.15. The crossbow only loads if RMB is held about 17 ticks; the scene holds 19.
* **Pull animation.** The speed-up is server-side, so the client's pull pose runs at vanilla speed and snaps to loaded at the release, about 3/4 drawn. This is expected and reads as a quick crank.
* **Targets.** The husks stay pinned all clip. Keep nothing between his bow and the husks.

---

## cyclops_cons: Blind Spot and the backstab

**In one line:** while the Cyclops holds his focus on a distant mark, an axe vindicator creeps up behind him and lands a flank charge for +30% damage.

### Mechanics (code facts)

* **Flank cone.** For every hit on a Cyclops, the code compares his horizontal look with the direction to the attacker.
  * Below `dot 0.35`, which is outside the ~140° front arc (`CyclopsRaceMechanics.java:66`), damage is multiplied by 1.3 (`:433-463`; config `configuration/SimpleRPGRacesConfiguration.java:286`).
  * Four DAMAGE_INDICATOR particles appear at his chest (`:464-468`). Vanilla spawns these dark hearts only when a player strikes, so here they mark the flank bonus.
* **Focus survives a hit from behind.** Only a frontal, non-spell hit breaks focus (`:469-472`; `breakFocus` `:516-536`, shield-break sound, focus reset).
* **The attacker.** In maledictom_combat the vindicator uses the `brawler` archetype (`maledictom_combat/src/main/resources/data/maledictom_combat/maledictom_combat/profiles/illagers.json:1-8`, `archetypes/brawler.json`). The attack is chosen by distance whenever the melee goal fires (`maledictom_combat/src/main/java/ru/maledictom/combat/enemy/EnemyAttacks.java:98-125`, `:152-159`; choice at `:172-191`).
  * Between 3 and 4.5 blocks only `charge` fits: x1.0 damage, windup 18, active 4, lunge 2, knockback x1.4, then recovery 16 and cooldown 30.
  * `overhead_heavy` (x1.75, at 3 blocks or less) would deal 13 x 1.75 x 1.3 = 29.6 and kill him.
* **Damage.** A vindicator with an iron axe hits for 13 on Normal; x1.3 gives 16.9, taking him from 22 to 5.1 HP.

### Trigger and visual evidence

* **Trigger:** `use` held from game 0.3, so the bow is drawn and the focus fills at about 2.8. The flanker is released at 0.8.
* **Evidence:**
  1. He aims north down the lane while the vindicator walks up behind him, plainly outside his view.
  2. The charge windup behind his back.
  3. The hit: hurt flash, a shove forward, and four dark-heart particles at his chest.
* **Fairness.** The vindicator's damage is untouched (vanilla 13 on Normal). Hidden Slowness III only paces its approach so the opener is the x1.0 charge and not a random x1.75 overhead. The clip shows the mildest real flank hit, not a worst case.

### Location and set

* **Biome and light:** `minecraft:sparse_jungle` at dusk (`time 12500`), dramatic grade.
* **Ground:** flat at x -7..7, z -20..12, with no jungle bushes or melons. Prep clears grass, ferns and small flowers. The camera path (x -4.6..-1.4, z -2.8..3.4) must be clear.
* **`sr_mark`:** a NoAI, silent pillager with a crossbow 18 blocks north, marking the lane he watches.
* **`sr_flanker`:** a vindicator 8 blocks behind him (south) with an iron axe and drop chance 0. It is pinned by hidden Slowness 255 until game 0.8, then given hidden Slowness III (about 1.6 b/s) so it creeps.

### Actor

Cyclops with 22 HP, facing north (yaw 180), a bow in hand and 16 arrows in slot 9. During warm-up he looks at the pillager, (0.5, 1.4, -17.5).

### Shot list

| out | game | beat | camera (one move per beat) | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.6 | 0-1.6 | the lane | Over his left shoulder, looking down the lane to the mark (fov 44) | He draws the bow at 0.3 and holds, his eye on the pillager. |
| 1.6-2.75 | 1.6-2.6 | behind you | Swing round his left side to the front-left, looking back past him (fov 44 to 40). 0.8x from out 2.0. | The vindicator creeps up behind him while he keeps aiming north. |
| 2.75-4.47 | 2.6-3.6 | wind-up | Track to a low side profile from the west (fov 42). 0.45x from out 3.4. | At 4.5 blocks the vindicator starts its charge windup, at about game 3.15. |
| 4.47-7.4 | 3.6-4.48 | the hit | 0.25x from out 5.2. Push into a tighter side two-shot (fov 40). | Lunge and axe hit at about game 4.1: hurt flash, a shove north, four dark hearts. |
| 7.4-9.0 | 4.48-5.6 | aftermath | 0.7x. Rise to a front-left angle looking back (fov 44). | He staggers forward; the vindicator is in recovery. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 2.75 (2.60) | He aims north; the vindicator is about 5 blocks behind him, outside his front arc | `tag:sr_flanker +[0,1.2,0]` |
| 1 | 4.47 (3.60) | The vindicator in its charge windup behind his back | `tag:sr_flanker +[0,1.6,0]` |
| 2 | 7.08 (4.40) | 0.2-0.4 s after the hit: dark-heart particles at his chest | `actor +[0,1.1,0]` |

`timeRemap` (out time: speed): 0: 1.0, 2.0: 0.8, 3.4: 0.45, 5.2: 0.25 (game 3.93-4.48), 7.4: 0.7. Game end 5.6.

### Risks and checks on set

* **Lethal opener.** The opener must be the charge. Never start the flanker closer than 4.5 blocks or let it move faster: under 3 blocks, the 1-in-3 `overhead_heavy` roll kills him.
* **Hit timing.** maledictom sets the hit time; it is expected at game 4.1. Stop 1 must fall inside the windup, and stop 2 0.2-0.4 s after the hit. Slide the 0.25x window with them (TUNE AFTER TAKE 1).
* **Safety.** From game 2.6 a poll gives the flanker hidden Weakness X the moment he is hurt, so there is no second blow. The charge's recovery and cooldown take 46 ticks anyway.
* **Knockback.** The charge's x1.4 knockback shoves him about a block north. Stop 2's framing allows for it.
* **Poise stagger.** maledictom may stagger him (charge poise damage 12) and cancel the draw. That is harmless for the clip, but then the "focus survives a hit from behind" point is not on screen; keep it out of the callout unless the take shows the bow still drawn.
* **HUD stays off.** The focus reticle would sit at screen centre.

---

## Text: proposed replacements (EN / RU)

The step texts are `gui.simpleraces.ponder.<clip>.<0|1|2>.title|desc`, and the card is `gui.simpleraces.ability.cyclops.<slot>.title|summary` (`client/gui/RaceCatalog.java:162-166`). The lang files are not edited here.

| key | current (EN) | EN | RU | why |
| --- | --- | --- | --- | --- |
| `ponder.cyclops_pros.0.title` | Heavy Arms Mobility | Siege Stride | Осадная поступь | Same name as the card's passive (`ability.cyclops.heavy`). |
| `ponder.cyclops_pros.0.desc` | Walk steadily while aiming greatbows and heavy firearms. | Drawing a huge bow roots other races in place; you can still edge forward. | С натянутым огромным луком другие расы стоят на месте, а вы можете понемногу идти вперёд. | "Walk steadily" overstates it: with a huge bow he moves at about 7.6% of walking speed (`ClientInput.java:1253` vs `CyclopsClientHandler.java:137-144`). |
| `ponder.cyclops_pros.1.desc` | Crossbows and guns reload noticeably quicker. | Crossbows load in about 0.85 s instead of 1.25 s. | Арбалет заряжается примерно за 0,85 с вместо 1,25 с. | Not wrong, but stop 1 proves exactly this number (`CyclopsRaceMechanics.java:228-239`). Guns are optional-mod content and are not shown. |
| `ponder.cyclops_pros.2.title` | 11 Giant Hearts | Full Ranged Damage | Полная сила выстрела | The clip has no HUD and never shows hearts; this pro is real and documented nowhere. |
| `ponder.cyclops_pros.2.desc` | Sturdy health pool lets you hold commanding firing lanes. | Bows and crossbows keep full damage; most races deal 30% less. | Луки и арбалеты бьют в полную силу (у большинства рас — на 30% слабее). | `RaceLegacyCombatEvents.java:385-400` |
| `ponder.cyclops_cons.0.title` | Rear Blindspot | Blind Spot | Слепая зона | Same name as the card (`ability.cyclops.blindspot`). |
| `ponder.cyclops_cons.0.desc` | One eye narrows peripheral vision — foes sneak behind you. | Any hit from outside your ~140° front arc counts as a flank hit. | Удары вне переднего сектора обзора (~140°) считаются ударами с фланга. | Nothing narrows the view. The mechanic is a 140° damage cone (`CyclopsRaceMechanics.java:66`, `:433-441`). |
| `ponder.cyclops_cons.2.desc` | Back/side hits deal +30% damage; head hits break Focus. | Back/side hits deal +30% damage; frontal hits break Focus. | (unchanged: «удар в лоб» is already right) | Any frontal non-spell hit breaks focus, not head hits (`:469-472`). |
| `ability.cyclops.focus.summary` | Hold-RMB aim on crossbows & guns. After 2.5s: homing, ×1.75 speed, ×1.45 damage, and stun. | Hold RMB to aim bows, crossbows & guns. After 2.5s: homing, ×1.75 speed, ×1.45 damage, and stun. | Прицел на ПКМ для луков, арбалетов и пушек. Через 2.5 с выстрел наводится, ускорен (×1.75), ×1.45 урона и стан. | Bows build focus too (`:589-595`), and `cyclops_cons` shows it. |

Unchanged:
* `cyclops_feat.0-2` match the code: the 2.5-s lock, x1.75 speed, homing, x1.45 damage and the stun.
* `cyclops_cons.1` describes stop 1.
* The `heavy` and `blindspot` card summaries match the code: about 33% shorter crossbow charge; -35% spell power, x1.5 blindness (`mixin/PlayerMixin.java:63`), -20% swim.

Code notes found while researching (not changed here):
* **Siege Stride speed.** `CyclopsClientHandler.java:137-144` sets the impulse to 0.38, but vanilla multiplies impulses by 0.2 afterwards while an item is in use. The effective march is therefore about 7.6% (0.33 b/s), not the 38% in the comment. maledictom compensates the same way for shields (`move / 0.2`, `ClientInput.java:1247`). If 38% is intended, use `0.38F / 0.2F` when the player is not a passenger.
* **Full ranged damage is undocumented.** No text mentioned the x1.0 vs x0.7 difference; the new `cyclops_pros.2` does.
* **Focus feedback is GUI-only.** A small world-space cue on lock (for example an eye glint particle) would make the 2.5-s lock visible in previews and to other players.
