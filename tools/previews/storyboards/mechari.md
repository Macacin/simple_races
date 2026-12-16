# Catfolk (mechari): ability preview storyboards

Clips: `mechari_feat` (Clockwork Mouse and Spring Net), `mechari_pros` (Calibrated Paws, Swift, Dive), `mechari_cons` (Light Frame and the recharge).
Scene drafts: `tools/previews/scenes/mechari_feat.json`, `mechari_pros.json`, `mechari_cons.json`. All three use `anchor [0,64,0]` as a placeholder; every other coordinate is relative to it.
Times below: **game** means game seconds from record start (the `actions` clock). **out** means video seconds (the camera, `stops` and `timeRemap` clock).
Paths are relative to `src/main/java/net/simpleraces/` unless they start with `src/` or name another repo.
Location recipes (already in `sets.json`, which matches these designs): `mechari_feat` `{"biome": "minecraft:desert", "mode": "land"}`, `mechari_pros` `{"biome": "minecraft:taiga", "mode": "land"}`, `mechari_cons` `{"biome": "minecraft:windswept_forest", "mode": "land", "radius": 60}`.

## Race setup (all mechari clips)

* **Apply the race.** The director's `ServerBridge.applyRace` (`src/director/java/net/simpleraces/director/ServerBridge.java:141-168`, mechari at `:157`) runs `DeselectProcedure.execute(player, true)` and then `SelectedMechariProcedure.execute` (`procedures/SelectedMechariProcedure.java`):
  * `selectRace("mechari")`, `mechariUpgradeTier = 0`, modules 0, cooldown 0 (`:30-33`);
  * max health 16 (`:35-37`);
  * `MechariInnateItemService.reconcile` hands out the First Mechanism (`:41-42`).
* **Inventory.** `resetActor` clears the inventory after `applyRace` (`ServerBridge.java:182-198`, clear at `:187`).
  * The reconcile in `MechariRaceMechanics.applyTick` runs every 10 ticks (`procedures/race/MechariRaceMechanics.java:30-33`, dispatched from `procedures/race/RaceDelegateDispatcher.java:43`).
  * It puts the First Mechanism back with `Inventory.add`, which takes the first free slot (`mechari/item/MechariInnateItemService.java:122-166`). That is hotbar slot 0 when `mainhand` is null.
  * So every scene leaves `mainhand` null and presses `hotbar 0` in the warm-up.
* **Skin.** `keepRaceSkin` defaults to true, so the take shows `textures/entities/mechari.png` (`client/RaceSkins.java:28`).
* **Size.** Pehkui scales the actor 0.85 / 0.85 (`procedures/ResizerProcedure.java:40-41`): about 1.53 blocks tall, eyes at about 1.3. Camera distances below assume this.
* **No race keys.** Only `key.simpleraces.open_select` exists (`init/SimpleracesModKeyMappings.java:24`).
  * Every ability is `key.use` on the First Mechanism (`mechari/item/FirstMechanismItem.java:28-50`).
  * Shift held at the moment of use picks the alternate action (`isShiftKeyDown()` at `:49`).
  * In scenes this is the `use` action, with a `move` that holds `sneak` for Shift.
* **Tier (important).** `applyRace` resets `mechariUpgradeTier` to 0, and nothing in a scene can raise it: it is a player attachment, not entity NBT. Tier gates:
  * tier 0 deploys the mouse;
  * Spring Net needs tier I (`mechari/MechariAbilityController.java:91`);
  * the Swift needs tier II (`:60`);
  * the Dive needs tier III (`:103`).

  The scenes press the real input. The arm swing shows, and the controller's "locked" action-bar line is a hidden GUI layer (`src/director/java/net/simpleraces/director/DirectorCamera.java:35-38`, `:139`). They then stage the exact result on the construct:
  * `/data merge` for `SpringNetwork`, `MechariTier` and `DiveMode`;
  * `/execute summon … MechariOwner` for the Swift, the same state `command()` and `spawnSwift` would set.

  Follow-up worth doing: a director field that sets the tier before the take (for example `actor.raceVars`) would let all three run through the real controller and remove the staging commands.
* **Base numbers.**
  * 16 HP (`MechariRaceMechanics.java:16`, `:35-39`).
  * Crouching on the ground adds +200% `ADD_MULTIPLIED_TOTAL` speed, so sneaking moves at about 90% of walking, roughly 3.9 b/s (`:17-22`, `:41-58`). This is off in water.
  * Fall damage x0.8 (`:23`, `:60-62`, hook at `RaceDelegateDispatcher.java:61`).
  * Deploy cooldown 30 / 26 / 22 s at tiers 0-II / III / IV (`MechariAbilityController.java:76`, `:114-122`).
  * Constructs auto-recall at 180 ticks and are removed at 200 (`entity/mechari/AbstractMechariConstructEntity.java:58-72`). They vanish at once without a living owner (`:51-56`).
* **Game rules.** Adventure mode, difficulty normal, `doMobLoot false`. `/summon` with NBT skips `finalizeSpawn`, so there are no baby zombies and no random gear.

---

## mechari_feat: Clockwork Mouse and Spring Net

**In one line:** the Catfolk drops a wind-up mouse and steps away. Three husks turn from her to the mouse, and a second click snaps a spark net that slows them all.

### Mechanics (code facts)

* **Deploy.** RMB without Shift and with no construct out calls `spawnMouse`. The mouse appears 0.8 blocks along the look direction (`entity/mechari/MechariFamiliarService.java:18-32`, position `:25`), and the 600-tick cooldown starts (`MechariAbilityController.java:66-76`).
* **The mouse** (`entity/mechari/ClockworkMouseEntity.java`):
  * 8 HP, speed 0.38 (`:59-65`), random strolls at 1.15x (`:54`).
  * Every 10 ticks `attractNearbyHostiles` makes every `Enemy` mob inside its box inflated by 8 target the mouse (`:106-108`, `:144-158`). With Resonant Lure the box is 12.
* **Spring Net.** RMB again with the mouse out goes to `commandActive` (tier I and up, `MechariAbilityController.java:88-100`), then `command("spring_net")`, then `setSpringNetworkMode(true)` (`ClockworkMouseEntity.java:138`).
  * The mouse stops and winds up for 12 ticks (`:92-99`). Its key spins fast (`client/model/ClockworkMouseModel.java:92-95`).
  * Then `deploySpringNetwork` fires (`:160-181`):
    * radius 3 + 0.5 x tier, so 3.5 at tier I;
    * Slowness III for 50 + 10 x tier ticks (3 s) on every `Enemy` inside (`:167`);
    * 24 `ELECTRIC_SPARK` particles spread over radius x 0.35 (`:174`), plus a tripwire click;
    * then `recall()`.
  * A recalling mouse runs home at 1.45x and is removed within 1.5 blocks of its owner (`:79-85`).
* **Speeds.** Mob ground speed is about 43.2 x s² b/s:
  * husk about 2.3 b/s, or 0.7 b/s under Slowness III;
  * mouse stroll about 8 b/s, mouse recall about 13 b/s.

### Trigger and visual evidence

* **Trigger:** `use` deploys the mouse, and a second `use` triggers the net. The net result is staged; see Race setup, Tier.
* **Evidence:**
  1. The mouse pops out in front of her.
  2. While she walks away north, the husks' paths bend toward the mouse instead of following her.
  3. The spark burst around the mouse, the husks' Slowness swirls and their sudden crawl, then the mouse sprinting home.

### Location and set

* **Biome and light:** `minecraft:desert` at `time 11600`: late afternoon, low sun in the west, warm grade.
* **Ground:** flat sand at x -4..15, z -9..6. Nothing taller than 1 block may stand between the camera path (x -3..2, z -9..3) and the husks. Prep clears dead bushes and cacti.
* **Husks:** three, facing west, pinned by hidden Slowness 255 until game 0.6.
  * The lead, `sr_lead`, is at (12,0,0); two flankers stand at (11,0,-3) and (11,0,2). All carry `sr_husk`.
  * Husks never burn and walk about 2.3 b/s once released.

### Actor

Catfolk with 16 HP and an empty main hand (the First Mechanism is in slot 0), facing east toward the husks. Warm-up is 2 s.

### Shot list

| out | game | beat | camera (one move per beat) | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.4 | 0-1.2 | establish, deploy | South-west three-quarter behind her, descending to a low angle (fov 48 to 46). Slow motion 0.5x from out 1.0. | The husks are released at 0.6. At 1.0 her arm swings and the mouse pops out 0.8 blocks ahead. |
| 1.4-3.1 | 1.2-2.7 | step away | Side track from the west while she walks 5.4 blocks north, then a swing round behind her | The husks' heading bends from her toward the mouse. |
| 3.1-5.9 | 2.7-4.1 | trap | Over-the-shoulder from the north. Slow zoom from fov 50 to 34 during the 0.3x windup. | She turns to the mouse (2.95) and clicks (3.45). The mouse's key spins (3.5-4.1) while the husks close in. |
| 5.9-7.0 | 4.1-4.32 | payoff | Locked telephoto over her shoulder at 0.2x | The spark net bursts. The husks get Slowness swirls and drop to a crawl. |
| 7.0-9.0 | 4.32-5.92 | release | Widen to fov 48 and lift, at 0.8x | The mouse sprints back and vanishes at her feet; the husks crawl. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 1.40 (1.20) | The mouse has just landed in front of her; the husks are far behind | `nearest:simpleraces:clockwork_mouse +[0,0.15,0]` |
| 1 | 3.60 (3.20) | She stands 5 blocks north while three husks converge on the mouse, not on her | `tag:sr_lead +[0,1.2,0]` |
| 2 | 6.40 (4.20) | Spark burst around the mouse; the husks inside are slowing | `nearest:simpleraces:clockwork_mouse +[0,0.3,0]` |

`timeRemap` (out time: speed): 0: 1.0, 1.0: 0.5 (deploy), 1.8: 1.0, 3.9: 0.3 (windup), 5.9: 0.2 (net), 7.0: 0.8.

### Risks and checks on set

* **Staged net.** At tier 0 the 3.45 click gets `net_locked`, so the 3.5 command sets exactly what tier I sets (`SpringNetwork 1b, SpringWindup 0, MechariTier 1`). The clip shows the real tier I result. Once a director tier option exists, delete that command.
* **Parked mouse.** `NoAI` parks the mouse from 1.15 to 4.25 so it stays on its mark. In play it scurries about (`RandomStrollGoal`). Its pull, windup and net all run in `tick()`, so parking does not change them. Say this if anyone asks; never film it with AI on, because it may run 8 blocks out of frame.
* **Sparks last 2-3 ticks.** Stop 2 must land one tick after the first spark frame (TUNE AFTER TAKE 1). The 0.2x segment covers game 4.1-4.32.
* **Husks arriving early.** maledictom fodder starts an 18-20-tick windup at 2.2-2.8 blocks. A husk hit (about 3 damage) does not kill the 8-HP mouse, but if one lands before the burst, start the husks 1 block further east.
* **Reference.** `nearest:` resolves client-side within 64 blocks, and this mouse is the only one.

---

## mechari_pros: Calibrated Paws, the Swift and its Dive

**In one line:** the Catfolk slinks at almost full speed past her workshop and unfolds a Swift ornithopter. It shoots the lead zombie, then she sends it into a ramming dive.

### Mechanics (code facts)

* **Crouch speed.** On the ground, sneaking gets +200% movement speed (`MechariRaceMechanics.java:17-22`, `:41-58`). Vanilla's x0.3 sneak input then gives about 90% of walking.
* **Launching the Swift.** Shift+RMB with no construct out, at tier II or higher, calls `spawnSwift` (`MechariAbilityController.java:59-65`; `entity/mechari/MechariFamiliarService.java:35-49`). Position `:42` is 1 block to her right and 0.8 above her eyes.
* **The Swift** (`entity/mechari/SwiftOrnithopterEntity.java`):
  * 6 HP, flying speed 0.72 (`:70-77`). Its first shot comes 20 ticks after spawn (`:48`).
  * Target order (`:232-248`): the owner's last hurt mob, else the mob that hurt the owner, else the nearest `Enemy` within 16 blocks.
  * Orbits its owner at radius 2.2, or 3.0 with a target, at eye height +1 (`:259-266`). The phase is `(tickCount + id x 13) x 0.105` (`:260`).
  * Fires when the cooldown is out and it has line of sight (`:131-137`): every 40 ticks, or 26 with Hunter Optics.
  * Arrow base damage 1.25 + 0.25 x tier (`:276`), speed 1.35, inaccuracy 1.5 (`:284`).
* **Dive.** RMB with the Swift out, at tier III, calls `command("dive")` and then `beginDive` (`:163`, `:178-184`). `tickDive` (`:186-221`):
  * flies at the target's eyes at 1.9x (`:201`);
  * on contact within 1.5 blocks deals 3 + 0.75 x tier damage, 5.25 at tier III (`:203`);
  * knockback 0.65 + 0.1 x tier (`:209`), 12 `CRIT` particles (`:212`), then recall;
  * gives up after 50 ticks (`:218`).

  The model folds into a dive pose (`client/model/SwiftOrnithopterModel.java:86-95`). With no travel override, a flying mob accelerates 0.02 per tick against 0.91 drag, so the dive tops out near 4.4 b/s, the same as the orbit. It reads through the pose and the straight line.

### Trigger and visual evidence

* **Triggers:** `move` with `sneak` (crouch walk); `use` while sneaking (Swift, staged); `use` (Dive, staged).
* **Evidence:**
  1. A crouched silhouette moving as fast as a walk. The tracking camera makes the workshop props stream past behind her.
  2. The arrow leaving the Swift toward the zombie, and the zombie's hurt flash.
  3. The Swift in its dive pose on a straight line at the zombie, then a crit burst and a shove of about 2 blocks.

### Location and set

* **Biome and light:** a `minecraft:taiga` clearing at sunset (`time 12600`; zombies do not burn), warm grade.
* **Ground:** x -8..15, z -4..5. Prep clears grass, ferns and berry bushes.
* **Workshop props** along the north edge of her path, none with text:
  * the Catfolk Paw-Calibrator (`simpleraces:mechari_upgrade_station`, no facing property) at (-1,0,-1);
  * a barrel facing up at (-2,0,-1);
  * a spruce fence with a lantern at (-3,0,-1).
* **Zombies:** `sr_z1` at (10,0,-1) and `sr_z2` at (12,0,2), tag `sr_z`, `CanPickUpLoot 0`.
  * They hold Slowness 255 through the warm-up.
  * From game 0.05 they get hidden Slowness II, about 1.1 b/s, so they approach slowly and stay in frame.

### Actor

Catfolk at x -4.5 facing east, with 16 HP and an empty main hand (the First Mechanism is in slot 0).

### Shot list

| out | game | beat | camera (one move per beat) | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.8 | 0-1.8 | paws | Follow camera 3.1-3.4 blocks to the south, locked to her | Crouch walk east at about 3.9 b/s past the calibrator, barrel and lantern |
| 1.8-3.0 | 1.8-2.4 | unfold | 0.5x; the camera slides to a low front-right angle | Still crouched, she clicks (1.9). The Swift unfolds at her right shoulder (1.95). |
| 3.0-4.3 | 2.4-3.1 | first shot | Pull back to a two-shot 6 blocks south; 0.35x from out 3.4 | The hovering Swift fires at about 2.95, and the arrow crosses to `sr_z1`. |
| 4.3-5.75 | 3.1-4.56 | escort | Wide and high, about 7.5 blocks south | The Swift circles her at radius 3 while the zombies close in. |
| 5.75-10.0 | 4.56-6.9 | dive | 0.55x, slow push | Her click (4.55), then the dive (pose, straight line), then the ram with crits and knockback |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 1.10 (1.10) | Mid-stride, crouched, passing the workshop | `actor +[0,0.6,0]` |
| 1 | 4.03 (3.02) | The arrow has just left the Swift for the zombie | `tag:sr_swift +[0,0.2,0]` |
| 2 | 6.36 (4.90) | The Swift in its dive pose, on a straight line at the zombie | `tag:sr_swift +[0,0.2,0]` |

`timeRemap` (out time: speed): 0: 1.0, 1.8: 0.5, 3.0: 1.0, 3.4: 0.35 (shot), 4.3: 1.0, 5.75: 0.55 until the end (game 6.9).

### Risks and checks on set

* **Swift staging.** The Swift is summoned by command because the actor is tier 0.
  * The owner is copied inside the same command, because a construct without an owner is removed on its first tick (`AbstractMechariConstructEntity.java:51-56`).
  * The recovery scan in `findActiveConstruct` (`MechariInnateItemService.java:232-235`, `:442-453`) finds the summoned Swift, so the 4.55 click reaches `commandActive` (`dive_locked`) instead of spawning a mouse. If a mouse appears at 4.55, the Swift was not found: check that it is alive and owned.
* **Hover.** `NoAI 1b` from 2.0 to 3.05 makes the first shot leave a known spot. Target choice and shooting run in `tick()` and do not need AI. In play the Swift starts orbiting at once; the 1-s hover is framing only.
* **Dive timing.** Contact time changes from take to take (orbit phase depends on the entity id): 0.4-1.9 s after the order, roughly game 5.0-6.5. Stop 2 deliberately sits on the dive in flight, so it never needs re-timing. Keep the wide framing so every possible start point stays in frame.
* **Zombie spacing.** The zombies must not get within 3 blocks of her before game 4.6, where fodder windups start. If they do, start them 1 block further east.
* **Arrow damage.** The Swift's arrows count as her bow damage and take the x0.7 multiplier every non-elf, non-cyclops race gets (`procedures/RaceLegacyCombatEvents.java:323-330`, `:385-399`). The zombie survives everything here, which is fine.
* **Held-item state.** The mechanism's held-item state may not switch to "Swift deployed", because `markConstructDeployed` is skipped for a command-summoned Swift. It is hardly visible in a 7-block shot.

---

## mechari_cons: Light Frame and the recharge

**In one line:** one vindicator axe blow takes the Catfolk from 8 hearts to 1.5. She drops the decoy mouse and backs away while the hotbar shows the First Mechanism locked on a 30-s recharge.

### Mechanics (code facts)

* **Health.** 16 HP (`MechariRaceMechanics.java:16`, `:35-39`; `SelectedMechariProcedure.java:35-37`). Nothing in the race code reduces incoming damage. The old texts' armor plating and water/shock weakness do not exist.
* **The brute.** A vindicator with an iron axe has 5 + 8 = 13 attack damage, x1.0 on Normal.
* **maledictom_combat brawler** (`maledictom_combat/src/main/resources/data/maledictom_combat/maledictom_combat/archetypes/brawler.json`; vindicator in `profiles/illagers.json`):
  * The attack is chosen by distance every tick, from `MeleeAttackGoal.tick` (`ru/maledictom/combat/enemy/EnemyAttacks.java:98-116`, `:150-191`).
  * At 3-4.5 blocks only `charge` fits: x1.0, windup 18, lunge 2, then recovery 16 and cooldown 30.
  * The others need closer range: `chop` x1.1 at 2.6 blocks or less, `kick` x0.7 at 2.2 or less, `overhead_heavy` x1.75 at 3 or less. `overhead_heavy` would kill her: 22.75 damage.
* **Recharge.** A deploy sets a 600-tick cooldown at tiers 0-II (`MechariAbilityController.java:76`, `:114-122`).
  * The hotbar slot shows a vertical sweep and a readiness rail (`client/FirstMechanismCooldownDecorator.java:16-47`).
  * The remaining seconds are mirrored at `MechariInnateItemService.java:383-406`.

### Trigger and visual evidence

* **Trigger:** none from her for the hit; she stands still. `use` deploys the decoy.
* **Evidence:** `hud: true` is the clearest proof here.
  * The hearts drop from 8 to 1.5.
  * The slot-0 sweep starts at the deploy.
  * The mouse draws the brute while she walks off.
  * The director shows only vanilla bars, effects and `simpleraces:*` layers. Action-bar and item-name text are not allowed layers.

### Location and set

* **Biome and light:** `minecraft:windswept_forest` in the morning (`time 2500`), cool grade.
* **Ground:** flat grass at x -10..8, z -3..5, open to the east and west. Prep clears grass and ferns.
* **Brute:** vindicator `sr_brute` 6 blocks east, with an iron axe and drop chance 0, pinned by hidden Slowness 255 until game 1.1.

### Actor

Catfolk with 16 HP (8 hearts) and an empty main hand (the First Mechanism is in slot 0), facing east. HUD on. Use GUI scale 3 or more on the filming PC so the hearts and the sweep read at 720p.

### Shot list

| out | game | beat | camera (one move per beat) | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.4 | 0-1.4 | standoff | South-west three-quarter behind her, slight push | 8 full hearts. The brute is released at 1.1 and strides in. |
| 1.4-4.2 | 1.4-2.54 | the blow | 0.45x, then 0.3x from out 3.4; dolly to a side view from the south | The charge windup (from about 1.45), the lunge, the hit at about 2.4. The hearts drop to 1.5. |
| 4.2-5.4 | 2.54-3.5 | decoy | 0.8x, the camera swings west | The mouse pops out (2.85). The slot sweep starts. She turns away (3.0) and walks west (3.25). |
| 5.4-7.0 | 3.5-5.1 | retreat | 1.0x; the camera backs away ahead of her | She walks toward the camera, the brute goes for the mouse, 1.5 hearts, sweep running |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 1.00 (1.00) | Standoff, 8 full hearts on the HUD | `actor +[0,0.9,0]` |
| 1 | 4.10 (2.51) | Just after the axe lands: 1.5 hearts | `actor +[0,0.9,0]` |
| 2 | 5.80 (3.90) | Walking away while the mouse draws the brute; slot 0 recharging | `actor +[0,0.8,0]` |

`timeRemap` (out time: speed): 0: 1.0, 1.4: 0.45, 3.4: 0.3 (hit), 4.2: 0.8, 5.4: 1.0.

### Risks and checks on set

* **Hit timing.** The hit time comes from maledictom; the opener is deterministic and expected at about game 2.4. Find the frame where the hearts drop and put stop 1 one or two ticks after it (TUNE AFTER TAKE 1).
* **Lethal opener.** If the brute ever starts its attack within 3 blocks of her, `overhead_heavy` can roll and kill her. Never start it closer than 6 blocks.
* **Safety.** From game 1.6 a poll gives the brute hidden Weakness X the moment she is hurt; at 5.0 it is applied unconditionally.
  * This changes nothing on screen: after the charge the brute is in recovery and cooldown for 46 ticks, so its next swing comes after the last frame.
  * Keep both, so nothing can kill the actor in a batch run.
* **Mouse AI.** The mouse keeps its AI in this clip (honest), so it may dart about. Stop 2 only needs it near the brute.
* **Clean HUD.** The actor carries no effects, so the effects layer stays empty.

---

## Text: proposed replacements (EN / RU)

The step texts are `gui.simpleraces.ponder.<clip>.<0|1|2>.title|desc`, and the card is `gui.simpleraces.ability.mechari.<slot>.title|summary` (`client/gui/RaceCatalog.java:142-146`). The lang files are not edited here.

All nine current mechari steps describe things that do not exist:
* a hovering construct, arc lightning and auto fire;
* chassis calibration that "reinforces armor", and heavy plating;
* short-circuit, water and shock weakness.

The race has no armor or damage reduction (`MechariRaceMechanics.java`), no water hook, and its familiar is a mouse decoy plus a Swift.

| key | EN | RU | why |
| --- | --- | --- | --- |
| `ponder.mechari_feat.0.title` | Clockwork Mouse | Заводная мышь | The current text "a hovering construct that fights beside you" is wrong: the mouse is a ground decoy (`MechariFamiliarService.java:18-32`). |
| `ponder.mechari_feat.0.desc` | RMB with the First Mechanism sends out a wind-up decoy mouse. | ПКМ с Первомеханизмом выпускает заводную мышь-приманку. | Stop 0 is the deploy (`FirstMechanismItem.java:28-50`). |
| `ponder.mechari_feat.1.title` | Decoy | Приманка | Arc lightning does not exist. |
| `ponder.mechari_feat.1.desc` | Every half second it pulls hostile mobs within 8 blocks onto itself. | Каждые полсекунды мышь переманивает на себя враждебных мобов в радиусе 8 блоков. | `ClockworkMouseEntity.java:106-108`, `:144-158` |
| `ponder.mechari_feat.2.title` | Spring Net (Tier I) | Пружинная сеть (ур. I) | There is no auto fire. |
| `ponder.mechari_feat.2.desc` | RMB again: the mouse snaps a spark net that slows foes around it (Slowness III), then runs back. | Повторный ПКМ: мышь раскидывает искрящую сеть, замедляя врагов вокруг (Замедление III), и бежит назад. | `:160-181`; tier gate at `MechariAbilityController.java:91` |
| `ponder.mechari_pros.0.title` | Calibrated Paws | Откалиброванные лапы | "Reinforces armor" is false. |
| `ponder.mechari_pros.0.desc` | Even crouching, a Catfolk keeps about 90% of walking speed. | Даже крадучись, кошколюд сохраняет около 90% скорости шага. | `MechariRaceMechanics.java:17-22`, `:41-58` |
| `ponder.mechari_pros.1.title` | Swift Ornithopter (Tier II) | Стриж-орнитоптер (ур. II) | "Heavy Protection" is false. |
| `ponder.mechari_pros.1.desc` | Shift+RMB launches the Swift: it circles you and shoots the nearest enemy every 2 s. | Shift+ПКМ запускает Стрижа: он кружит рядом и раз в 2 секунды стреляет в ближайшего врага. | `SwiftOrnithopterEntity.java:131-137`, `:232-266` |
| `ponder.mechari_pros.2.title` | Dive (Tier III) | Пике (ур. III) | "High armor" is false. |
| `ponder.mechari_pros.2.desc` | RMB sends the Swift into a ramming dive with knockback, then it flies back. | ПКМ отправляет Стрижа в пике: таранный удар с отбрасыванием, после чего он возвращается. | `:178-221` |
| `ponder.mechari_cons.0.title` | Light Frame • 8 ♥ | Хрупкий каркас • 8 ♥ | There is no water weakness. Uses the card's wording. |
| `ponder.mechari_cons.0.desc` | Only 8 hearts at 85% height: every hit counts. | Всего 8 сердец при росте 85% — каждый удар на счету. | `MechariRaceMechanics.java:16`, `ResizerProcedure.java:40-41` |
| `ponder.mechari_cons.1.title` | One Heavy Blow | Один тяжёлый удар | There is no shock damage. |
| `ponder.mechari_cons.1.desc` | A single axe blow nearly empties all 8 hearts. | Один удар топора почти опустошает все 8 сердец. | Stop 1: 13 damage of 16 HP |
| `ponder.mechari_cons.2.title` | Familiar on Cooldown | Фамильяр на перезарядке | "Stay out of water" has no basis in code. |
| `ponder.mechari_cons.2.desc` | The decoy buys time to back off, then the Mechanism recharges for 30 s. | Приманка даёт время отступить, но затем механизм перезаряжается 30 секунд. | `MechariAbilityController.java:76`, `:114-122`, hotbar sweep |
| `ability.mechari.familiars.summary` | RMB: a decoy mouse that pulls enemies; Shift+RMB (Tier II): the Swift, an escort that shoots. | ПКМ — мышь-приманка, отвлекающая врагов; Shift+ПКМ (ур. II) — Стриж, стреляющий спутник. | "Scouting" is not a mechanic. The card should name the two inputs the clips show. |

The other mechari card texts (`calibrator`, `fragile`) and the select tooltip (`mechari_select.tooltip_dwarves_are_stout_skilled_craft.extended`: 10 s, 8 blocks, tier gates) match the code. No change.

Code notes found while researching (not changed here):
* **Tier staging.** No scene can set `mechariUpgradeTier`, so these clips stage the tier I-III results by NBT (see Race setup). A director option for it would make the clips run through the real controller.
* **Swift arrow damage.** The Swift's arrows get the generic x0.7 ranged multiplier (`RaceLegacyCombatEvents.java:385-399`), because their owner is the Catfolk player. If familiars should not be penalised, exclude arrows whose direct shooter is a `MechariConstructEntity`.
