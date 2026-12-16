# Selenite: ability preview storyboards

Clips: `selenite_feat` (Star Beacons & Homing), `selenite_pros` (Star Sickness), `selenite_cons` (Fragile Stars).
Scene drafts: `tools/previews/scenes/selenite_feat.json`, `selenite_pros.json`, `selenite_cons.json`. All three use `anchor [0,64,0]` as a placeholder; every other coordinate is relative to it.
Times below: **game** means game seconds from record start (the `actions` clock). **out** means video seconds (the camera, `stops` and `timeRemap` clock). The out/game pairs are computed with the ramps, as `Scene.java` integrates them.
Paths are relative to `src/main/java/net/simpleraces/` unless they start with `src/` or `EnigmaticLegacy/`. `SRM` means `procedures/race/SeleniteRaceMechanics.java`.

## Race setup (all selenite clips)

* **Apply the race.** Scene `"race": "selenite"`. The director runs `ServerBridge.applyRace` (`src/director/java/net/simpleraces/director/ServerBridge.java:141-168`):
  * first `DeselectProcedure.execute(player, true)`, which calls `RaceStateCleanup.reset` (`procedures/race/RaceStateCleanup.java:140-188`, including `SeleniteRaceMechanics.clear` at `:149`);
  * then `SelectedSeleniteProcedure.execute(player)` (`procedures/SelectedSeleniteProcedure.java:16-40`): race `selenite`, max HP 14 (7 hearts), mana bonus.
  * This is the same call the selection screen makes (`network/RaceSelectionManager.java:251`).
* **Skin and body.** `keepRaceSkin` defaults to true (`src/director/.../Take.java:275`): dark navy robes, gold trim, pale cyan accents. It needs snow and fill light at night.
  * Pehkui 0.9 (`procedures/ResizerProcedure.java:42-43`), about 1.62 blocks tall; eye about 1.46.
* **Config** (`configuration/SimpleRPGRacesConfiguration.java:274-278`): 14 HP, +50 mana, a star every 15 s, at most 3 stars, radius 2.0.
* **Star timer** (`SRM:106-154`):
  * the timer counts to 300 ticks;
  * when it is ready **and she is not near a star**, a star drops 0.55 behind her look direction at y+1.05 with a chime and 14 END_ROD (`SRM:709-736`), and the timer resets to 0;
  * while she stands in a star's aura the timer **holds at ready** (anti-stacking, `SRM:128-134`). The next star drops on the exact tick she steps out.
  * "Near" means her centre (feet + 1) is within radius + 0.35 = 2.35 of the star (`SRM:755-768`).
* **Spells.** All casts in the scenes are `cmd` `/cast @s irons_spellbooks:<spell> 1`.
  * Iron's Spellbooks `CastCommand` calls `attemptInitiateCast` with the COMMAND source: no mana, no cooldown, and the cast animation still plays.
  * Its `castSpell` is where `IronsSpellHarvestMixin` hooks `SeleniteRaceMechanics.beginCastCapture` (`mixin/IronsSpellHarvestMixin.java:41-56`, `SRM:233-247`), so star empowerment applies exactly as with the cast keys.
  * In real play the input is `key.irons_spellbooks.spellbook_cast` or the quick-cast keys; the race itself has no key (`init/SimpleracesModKeyMappings.java:24`, only `key.simpleraces.open_select`). Movement uses `key.forward` and `key.back` (the `move` action).
* **Spell choice.**
  * `guiding_bolt` (golden, 1.3 b/tick) shows the curve best.
  * `icicle` (1.4 b/tick) has no homing of its own, so it is the fair A/B shot in the cons clip.
  * Both are single, fast projectiles that read clearly on camera; no other spell is needed.
* **Prop:** `irons_spellbooks:ice_staff` in the main hand, for silhouette.
* **Mutation flags.** `pst_selenite_*` (Enigmatic Legacy stones) are cleared by the reset (`RaceStateCleanup.java:102-103`, `:274`), but owned stones may re-apply them. Use an account without them:
  * `fourth_star` gives radius 3, 12 s and 4 stars;
  * `astral_ward` and `starlight_step` change the shatter (`SRM:543-555`);
  * `shattered_mind` and `star_gravity` change stacking, Lunacy and damage (`SRM:448`, `:511-514`, `:635-641`, `:658-668`).
* **Game mode** `adventure` in all scenes. Warm-ups longer than 12 ticks run at 20 TPS (`Take.java` RATE phase), so the long warm-ups below cost about real time only.

### Location recipes (as now in `sets.json`)

| clip | recipe |
| --- | --- |
| `selenite_feat` | `{"biome": "minecraft:ice_spikes", "mode": "land"}` |
| `selenite_pros` | `{"biome": "minecraft:snowy_plains", "mode": "land"}` |
| `selenite_cons` | `{"biome": "minecraft:snowy_taiga", "mode": "land", "radius": 60}` (HUD clip: overlays off, see below) |

---

## selenite_feat: Star Beacons & Homing

**In one line:** under a full moon among ice spikes, the robed mage steps forward and a golden star blinks into being behind her. Facing well away from a zombie, she fires a golden bolt that swerves in mid-air and strikes it, leaving a puff of starlight.

### Mechanics (code facts)

* **Star drop:** see Race setup (`SRM:106-154`, `:709-736`). The star is a `simpleraces:selenite_star` entity: 3-minute lifetime, no physics, client ring particles every 6 ticks (`entity/selenite/SeleniteStarEntity.java:31-76`).
  * It is drawn as an emissive golden billboard (`client/renderer/SeleniteStarRenderer.java:42-63`).
  * The 2-block ground ring is drawn for the owner only, as thin lines (`:65-95`).
* **Empowered cast** (`SRM:216-247`): casting near a star opens a 15-tick empowered window and captures a look target. The look target must be within about 20.8 degrees (dot >= 0.935, `SRM:771-799`).
* **Tagging and homing:**
  * every projectile spawned during the cast is star-tagged (`SRM:261-298`);
  * on each tick it steers toward a target (`SRM:315-394`); without a captured target it retargets mid-flight within 10 blocks and a 75-degree cone (dot >= 0.25, `SRM:397-430`);
  * END_ROD trail every 2 ticks (`SRM:390-393`).
* **Sickness on hit** (`SRM:435-452`): a star-cast hit adds one Star Sickness stack (END_ROD 3+n puff, `SRM:643-651`).

### Trigger and visual evidence

* **Hidden-star trick.** Star #1 drops during the warm-up (300 ticks after the race is applied), and the timer then holds at ready.
  * At t=-1.0, `tp` moves star #1 underground, centred 1.8 below hers. She still counts as near it, but nothing shows.
  * On camera she walks, and after about 1.51 blocks she leaves the hidden aura: **star #2 drops behind her on cue** (game about 1.45-1.55).
  * This is the real drop rule: a fresh star appears the moment she leaves the previous aura.
* **Homing evidence.** She casts while facing due east; the zombie is about 30 degrees off her aim, 7.9 blocks away, outside the 20-degree lock. The bolt leaves straight, then visibly bends (trail) and hits.
  * A homing simulation of `SRM:315-430` hits in 7 ticks with about 1.4 blocks of sideways bend.

### Location and set

* **Biome and light:** `minecraft:ice_spikes` at night, time 13800. The full moon is about 27 degrees up in the east, behind the target; night grade.
* **Ground:** flat snow blocks at least x -4..11, z -5..5, with packed-ice spikes in the background to the east and north-east and none inside the set.
  * Under the actor the ground must be opaque full blocks 2 deep, so the hidden star, its ring and its particles stay invisible.
  * prep turns air and cave_air at dy=-2 into dirt, and plain ice at dy=-1 into snow.
* **Mark:** a zombie `tag:mark` at (9.5, -3.5) facing her. Pinned, 0 attack, AI on (arms up).
* **Light:** three light blocks (13/11/10) at the actor, the mark and between them; no night vision.

### Actor

* Selenite, ice staff, at x 0.5 facing due east (yaw -90).
* warmup 28 s guarantees a ready timer even with the shortest pre-roll (50 ticks): it needs 600 ticks after the race is applied by the time she exits.
* Actions:
  * -1.0: hide star #1;
  * 1.0: walk forward 0.5 s (about 2.1 blocks; she stops about 1.1 blocks past star #2, inside its aura);
  * 2.4: cast guiding bolt;
  * 3.1: turns her head to the mark.

### Shot list

| out | game | beat | camera | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.3 | 0-1.3 | establish | Low angle from the south-west, 4.3 blocks, looking up past her toward the moon and the far zombie (fov 52) | A lone mage under the moon among ice spikes; no star anywhere. She starts walking (1.0). |
| 1.3-2.9 | 1.3-1.85 | the drop | 0.3x from out 1.3 (ramp 0.2). The camera trucks east with her to a side view 4 blocks south (fov 46). | Star #2 pops into being behind her at about out 1.55-1.9 (chime, sparkle); the golden ring appears around it. |
| 2.9-5.8 | 1.85-2.97 | the curve | Real time, then 0.25x from out 3.44. The camera rises to an elevated over-the-shoulder shot looking down her line of fire (y 2.8, fov 48). | She casts at out 3.55; the bolt leaves straight east, bends left (north) with a white trail, and hits the zombie at about out 4.94-5.14. |
| 5.8-7.0 | 2.97-4.06 | payoff | Real time, slow drift (fov 46) | The zombie flashes, with blue sickness swirls and a starlight puff; she turns her head to it. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 2.13 (1.62) | Side view: the new star glowing just behind her, its sparkle burst still in the air | `pos [1.6,1.2,0.5]` |
| 1 | 4.39 (2.62) | Over her shoulder: the bolt mid-curve, trail bending toward the zombie off her aim line | `pos [7.6,1.15,-0.8]` (expected bolt position) |
| 2 | 5.39 (2.87) | Impact: zombie flashing red with a starlight puff; she and her star in the foreground | `tag:mark +[0,1.2,0]` |

### Risks and checks on set

* **Hidden star must stay hidden.** Check one frame at out 0.5 for a glow or ring through the ground. The billboard top stays at least 0.07 below the surface.
  * If a crack shows, raise the snow fill to dy=-1 over x -3..4, z -3..4.
* **Ring visibility.** The owner ring is `RenderType.lines`: thin, and Iris may skip or darken it. The billboard star and the sparkles carry the beat anyway.
* **Drop timing.** The drop moves +/-1 tick with input latency. If stop 0 catches the star before it appears, move stop 0 to out 2.2.
* **Bolt path.** Mid-curve at stop 1 depends on the 0-1 tick server latency (bolt 3-4 ticks into flight). Check the trail is between her and the mark; the focus ring is approximate.
* **Guided effect.** The guiding bolt applies Iron's `Guided` to the mark. That is harmless here: no second projectile follows.
* **Mutation flags** change the radius and interval: use an account without Enigmatic Legacy selenite stones.

---

## selenite_pros: Star Sickness

**In one line:** a vindicator charges across moonlit snow at a mage standing by her star. Bolt after bolt of homing light slows it, until at the eighth hit it freezes mid-stride in a starlit trance, and her next icicle shatters the trance with a burst of light.

### Mechanics (code facts)

* **Stack** (`SRM:614-652`):
  * each star-cast spell hit (`SRM:435-452`) adds one Star Sickness level for 12 s;
  * it is debounced to one stack per 8 ticks per victim (`SRM:625-631`);
  * END_ROD 3+n puff (`SRM:646-650`).
* **Sickness effect:** pale blue `0x8BB8FF` swirls, and -3% movement speed per level (`effect/StarSicknessEffect.java:16-27`). The victim also deals -3% damage per stack and has a 3% per stack chance to forget an attack (`SRM:455-494`).
* **Lunacy at 8** (`SRM:654-706`):
  * resonate and allay sounds, 28 END_ROD and 24 ENCHANT;
  * normal mobs (below 150 HP and not bosses, `SRM:809-814`) get `STAR_LUNACY` for 60 ticks, their target cleared and navigation stopped;
  * while it lasts, `effect/StarLunacyEffect.java:31-55` every tick clears the target, stops navigation and sheds stardust every 3 ticks. It also sets head pitch -78 (the intended sky gaze), but vanilla `LookControl.tick` resets xRot to 0 later in the same tick (`resetXRotOnTick`), so the clip does not count on a raised head;
  * with no target the vindicator's `MeleeAttackGoal` stops and clears the aggressive flag, so it lowers the axe and folds its arms (vanilla `Vindicator.getArmPose`).
* **Wake-up** (`SRM:503-524`): the first damaging hit at least 3 ticks into Lunacy removes it and deals x1.25 + 5, with an amethyst crack and 18 END_ROD.

### Trigger and visual evidence

* 8 casts every 0.5 s, alternating guiding bolt and icicle, all locked onto the prey (she tracks it; it is inside the 20-degree cone).
* Hits arrive 8.8-10 ticks apart (the bolt and icicle speeds differ and the prey closes in), always at least 8, so every hit stacks.
* **Evidence:**
  * the swirls thickening;
  * the charge visibly slowing (speed is about (1-0.03n)^2 of the base);
  * at 8: the burst, the dead stop, the axe lowered and the arms folded, stardust trickling from its head;
  * the wake-up burst.
* **Not relied on.** The client-side "warp" (`client/renderer/StarLunacyClientRenderer.java:31-96`) reads the effect on the client. Vanilla sends effects added mid-fight only to passengers (`LivingEntity.onEffectAdded` -> `sendEffectToPassengers`), so it will probably not show on a mob.

### Location and set

* **Biome and light:** `minecraft:snowy_plains` at night, time 14200, clear, night grade; open flat snow at least x -4..13, z -3..4, low horizon.
* **Prey:** a vindicator `tag:prey` at x 11.5 facing her.
  * 100 HP (8 hits plus the wake-up stay well below it; below the 150-HP boss line), 0 attack, `knockback_resistance 1`, `follow_range 24`, iron axe with its attack modifiers stripped.
  * Pinned during warm-up; released at t=0 with movement_speed 0.2, about 1.8 b/s.
* **Star:** star #1 drops behind her during warm-up (warmup 14 s > 300 ticks). She never moves, so no second star drops (the hold).
* **Light:** three light blocks (13/10/11).

### Actor

* Selenite, ice staff, at x 0.5 facing east.
* Actions:
  * 0.0: releases the prey and tracks it;
  * 0.45-3.95: casts every 0.5 s (bolt, icicle, ...);
  * 5.6: icicle (the wake-up).

### Shot list

| out | game | beat | camera | on screen |
| --- | --- | --- | --- | --- |
| 0.0-2.3 | 0-2.3 | barrage | From her north-west, 3.7 blocks, looking down the field (fov 50), then swinging behind her south-west shoulder (fov 42) | The axe-man charges across the snow; golden bolts and icicles stream from her, all hitting; swirls grow and its stride slows. |
| 2.3-5.1 | 2.3-4.3 | breaking point | Over-the-shoulder, slow push (fov 41 to 40). 0.35x from out 3.75 (ramp 0.2). | Hits 5-8; at about out 4.71 the 8th hit erupts (sparkle burst, chime); it stops dead, lowers the axe and folds its arms. |
| 5.1-6.4 | 4.3-4.75 | trance | Still 0.35x, the camera eases right | Frozen with folded arms, stardust trickling from its head |
| 6.4-9.05 | 4.75-6.62 | wake-up | Real time, then 0.4x from out 7.3 (ramp 0.15) for the strike, then real time | Icicle cast at out 7.35, hit at about out 7.82: an amethyst crack and a burst of light; it staggers awake. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 2.3 (2.3) | 4 stacks: a bolt hitting, the charging vindicator wrapped in blue swirls, already slower | `tag:prey +[0,1.4,0]` |
| 1 | 5.14 (4.30) | About 3 ticks after the 8th hit: the eruption burst around it, stopped mid-charge, arms folding | `tag:prey +[0,1.6,0]` |
| 2 | 7.94 (5.85) | 1-2 ticks after the wake-up icicle: bright burst at its chest, hurt flash | `tag:prey +[0,1.2,0]` |

### Risks and checks on set

* **A missed stack means no Lunacy.** Each hit must land at least 8 ticks after the previous one; the cadence gives 8.8-10.
  * If maledictom or any mod changes projectile speed, check the stack count; Iron's `Guided` from the bolts only helps the hits.
  * Fallback, disclosed: pre-stack with `/effect give @e[tag=prey] simpleraces:star_sickness 12 3` at t=-0.5.
* **Spell power.** The ice staff adds spell power to the icicle. 100 HP leaves room for 9 hits even at high power.
* **Approach path.** Snow layers and bumps are fine; a tree or hole on the line z 0..1 breaks the charge.
* **Warp effect.** It probably will not render on the mob (see above); the server-side cues carry the beat.
* **No sky gaze.** The -78 head pitch is overwritten by vanilla look control in the same tick, so expect a level head. The beat rests on the burst, the dead stop and the folded arms; the step text below does not promise a skyward look. If the arms do not fold by stop 1 (the goal re-check runs every other tick), move stop 1 to out 5.3.

---

## selenite_cons: Fragile Stars (HUD clip)

**In one line:** a mage's icicle curves into a distant brute, but a zombie lurks right behind her and her star. She steps back, takes one claw swipe, and the star bursts like glass. Her next icicle, aimed the same way, flies dead straight and misses by three blocks.

### Mechanics (code facts)

* **Shatter on damage** (`SRM:528-573`): at LOWEST priority on `LivingDamageEvent.Pre`, any damage above 0 to the selenite while a star is near shatters the nearest star.
  * The shatter (`entity/selenite/SeleniteStarEntity.java:103-111`): amethyst-cluster crack and chime, 24 END_ROD, 18 ENCHANT.
  * Mutations aside, the star timer is **not** reset (`SRM:543-555`); a new star waits for the normal 15 s.
* **Without a star:** no empowered window and no tag (`SRM:216-247`, `:261-298`), so spells fly as Iron's Spellbooks shoots them. The icicle has no homing of its own.
* **HUD pill** (`client/renderer/OverlayRenderer.java:326-367`, drawn after the hotbar layer, `:91-97`):
  * star pips;
  * a gold pulsing border while near a star;
  * a cooldown bar;
  * no text.
* **Hearts:** 7 (`SimpleRPGRacesConfiguration.java:274`).

### Trigger and visual evidence

* **Fair A/B.** Same spell (`icicle 1`), same aim offset (about 25 degrees off the brute), same distance. With the star it curves and hits; after the star breaks it misses by about 3.3 blocks.
* **Damage source.** A real zombie swipe (default 3 on normal) as she backs into its reach. Its reach box grows sideways by 0.828, so contact comes after about 1.0 block of backing (game about 1.9-1.95).
* **HUD:**
  * before: pip lit, gold border;
  * after: pip dark, grey border, cooldown bar near the start;
  * hearts: 7 to 5.5 at the swipe.
* **Timer control.** warmup 30 s lets the timer reach ready again. Then `/kill` at -1.0 removes star #1, so the next tick drops a fresh star at a known spot and resets the timer. No replacement star can drop before game about 14.
* **Natural regeneration is left on** (fair): the hearts recover about 1.5 HP by the end.

### Location and set

* **Biome and light:** `minecraft:snowy_taiga` clearing at night, time 13800, night grade.
* **Ground:** flat snow x -4..12, z -5..4. No trees on the line z 0..2 out to x 16 (the missed icicle flies on); spruces around the edges for depth. prep clears ferns and berry bushes.
* **Brute:** a vindicator `tag:brute` at (8.5, -2.5) facing her: 60 HP, pinned, 0 attack, `knockback_resistance 1`.
* **Lurker:** a zombie `tag:lurker` 2.4 blocks behind her at x -1.9, facing her back. Pinned at speed 0, default damage, AI on (arms raised; it already targets her).
* **Light:** three light blocks (12/10/10).
* **HUD:** GUI scale 5 at 2560x1440: the scene sets `"guiScale": 5`, which `Scene.java:110` reads (`SCENE_FORMAT.md` does not document the field yet). Keep AppleSkin, the minimap and stamina overlays off.
  * At scale 5 the pill sits at y -0.47..-0.58 in the middle of the frame and the hearts at y -0.73..-0.79, left of centre.
  * Every stop frame keeps the subjects above the pill or off-centre.

### Actor

* Selenite, ice staff, at x 0.5, yaw -85.6 (aim about 25 degrees right of the brute, to the south).
* Actions:
  * -1.0: kill star #1 (a fresh star drops behind her next tick);
  * 0.6: icicle;
  * 1.6: back 0.35 s (about 1.5 blocks; she reaches about x -1.0);
  * 2.3: forward 0.35 s, out of reach before the zombie's next swing (20 ticks later);
  * 2.9: re-aim yaw -86.8 (the same 25 degrees off from her new spot);
  * 3.4: icicle.

### Shot list

| out | game | beat | camera | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.79 | 0-1.0 | homing works | 0.35x from out 0.5. Wide two-shot from the south-east (fov 50), sliding left to reveal the lurker (fov 48). | Icicle cast at out 0.65; it curves into the brute (about out 1.72). The camera reveals the zombie right behind her and her star. |
| 1.79-3.47 | 1.0-2.0 | the shatter | Real time to out 2.65, then 0.3x. Push in on her, the star and the lurker (4.4 blocks, fov 46). | She backs into the zombie; its swipe lands about out 3.14-3.31; the star bursts into shards of light. The pill goes dark and the hearts drop to 5.5. |
| 3.47-5.64 | 2.0-3.4 | regroup | Still 0.3x to out 4.47. The camera swings behind her shoulder toward the brute. | She steps clear and raises the staff the same way as before. |
| 5.64-7.35 | 3.4-4.41 | the miss | 0.4x from out 5.64 (ramp 0.15). Over-the-shoulder, 3.5 blocks (fov 46). | The icicle flies dead straight and passes about 3.3 blocks wide of the untouched brute (about out 6.15), on into the dark. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 1.79 (1.0) | Triangle: the zombie (left, arms up) behind her, the gold star by her shoulder, the brute just hit (right); pip lit, gold border | `tag:lurker +[0,1.2,0]` |
| 1 | 3.47 (2.0) | Shatter burst where the star was, her hurt flash, the zombie's arm out; pip dark, hearts 5.5 | `pos [-0.05,1.2,0.46]` |
| 2 | 6.41 (3.75) | The icicle beyond and wide of the brute, the brute untouched; HUD shows no star | `tag:brute +[0,1.2,0]` |

### Risks and checks on set

* **Swipe timing.** It lands +/-1 tick around game 1.9-1.95 (client movement reaches the server a tick late).
  * If it misses, lengthen the back move to 0.4 s.
  * If knockback carries her clear and she is hit twice, she still has at least 8 HP; re-take for tidiness.
* **Timer.** If the take's pre-roll is shorter than 50 ticks, the timer may not be ready at -1.0: no star appears and nothing shatters. warmup 30 s covers it; check the pill shows one lit pip at out 0.
* **Homing on the first icicle** relies on the in-flight retarget (25 degrees is outside the 20.8-degree cast lock). The simulation hits in 6-7 ticks at 20-30 degrees. If it misses, reduce the offset to 20 degrees (`yaw -90.6` start, `-91.8` re-aim; the brute sits at yaw about -110.6 from the start spot).
* **HUD clutter and scale:** see Location. The pill and hearts must not cover her or the zombie.
* **Mutation flags** (`astral_ward`, `starlight_step`) change the shatter (absorption, speed, timer): use an account without them.

---

## Text: proposed replacements (EN / RU)

The step texts are `gui.simpleraces.ponder.<clip>.<0|1|2>.title|desc` and the cards are `gui.simpleraces.ability.selenite.<stars|sickness|shatter>.title|summary` (`client/gui/RaceCatalog.java:157-160`, `:180-189`). Line numbers refer to `src/main/resources/assets/simpleraces/lang/en_us.json` (same in `ru_ru.json`). The lang files are not edited here. Widths were checked against the viewer limits (title 180 px / 1 line, desc 230 px / 2 lines, summary 336 px / 2 lines). Steps not listed already match the storyboard: `selenite_feat.0.title`, `selenite_feat.1`, `selenite_feat.2`, `selenite_pros.0`, `selenite_pros.1.title`, `selenite_cons.0` and `selenite_cons.1`.

| key | EN | RU | why |
| --- | --- | --- | --- |
| `ponder.selenite_feat.0.desc` (:851) | Every 15 s a Star drops behind her (max 3), once she leaves the old aura. | Раз в 15 с за ней падает Звезда (до 3), как только она выйдет из прежней ауры. | The drop waits until she leaves the current aura (`SRM:128-134`), and that is exactly what stop 0 shows. |
| `ponder.selenite_pros.1.desc` (:859) | At 8 stacks the foe freezes for 3 s and forgets its target. | На 8 стаках враг на 3 с застывает и забывает о цели. | "Visibly warp" relies on a client effect mobs do not receive, and the sky gaze is undone by vanilla look control. What shows is the 60-tick stop with the target cleared (`StarLunacyEffect.java:31-55`). |
| `ponder.selenite_pros.2.title` (:860) | Wake-Up Strike | Удар-пробуждение | "Mind-Broken Prey" / "spin" do not happen; stop 2 is the wake-up hit. |
| `ponder.selenite_pros.2.desc` | The next hit breaks the trance and deals heavy bonus damage. | Следующий удар прерывает транс и наносит большой бонусный урон. | x1.25 + 5 (`SRM:503-524`) |
| `ponder.selenite_cons.2.title` (:866) | No Star, No Homing | Без звезды — без наводки | Stop 2 shows the straight miss after the shatter. |
| `ponder.selenite_cons.2.desc` (:867) | Spells fly straight until the next Star drops. Only 7 ♥ to spare. | До новой Звезды заклинания летят прямо. Всего 7 ♥ в запасе. | No star means no tag or homing (`SRM:216-298`); 7 hearts (config `:274`). |
| `ability.selenite.sickness.summary` (:460) | Clouds enemy minds (-3% spd/dmg, attack fizzle). At 8 stacks: a 3 s trance (boss burst + poise). | Ослабляет врагов, заставляет забывать удары. На 8 стаках — транс на 3 с (боссам — взрыв + poise). | Drops "warp" (not visible on mobs) and states the 3-s length. |
| `ability.selenite.stars.summary` (:458), optional | Drops a star every 15 s (max 3) once she leaves the old aura. Within 2 blocks of it, offensive spells home in. | Раз в 15 с оставляет звезду (до 3), если вышла из прежней ауры. В 2 бл. от звезды заклинания наводятся сами. | Adds the hold rule players will meet when standing still. |

Other text notes (not changed here):

* `ponder.selenite_cons.2.title` uses "❤" while the cards use "♥"; the proposal above uses "♥".
* `ponder.selenite_feat.2.desc`, "Spells curve around misses": acceptable. The curve is an in-flight retarget toward a target within 10 blocks and about 75 degrees (`SRM:397-430`), not a second attempt after a miss.
