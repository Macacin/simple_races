# Orc: ability preview storyboards

Clips: `orc_feat` (Battle Fervor), `orc_pros` (War Cry), `orc_cons` (Stupor & Anti-Magic).
Scene drafts: `tools/previews/scenes/orc_feat.json`, `orc_pros.json`, `orc_cons.json`. All three use `anchor [0,64,0]` as a placeholder; every other coordinate is relative to it.
Times below: **game** means game seconds from record start (the `actions` clock). **out** means video seconds (the camera, `stops` and `timeRemap` clock).
Paths are relative to `src/main/java/net/simpleraces/` unless they start with `src/`.

## Race setup (all orc clips)

* **Apply the race.** Run `/classreset` first (ClassresetCommand calls DeselectProcedure, which calls `RaceStateCleanup.reset`, `procedures/race/RaceStateCleanup.java:140-188`). Then call `SelectedOrcProcedure.execute(player)` server-side (`procedures/SelectedOrcProcedure.java:12-31`). That is the same call `RaceSelectionManager.applyRace` makes (`network/RaceSelectionManager.java:235-254`, orc at `:239`).
  The reset matters because it:
  * clears `orc_rage_strike` and `orc_fervor_debuff_ticks` (OWNED_TAGS, `RaceStateCleanup.java:63-80`);
  * resets `fervorStacks` and `lastTarget`;
  * sets `previousFoodLevel` to the current food (`:160-162`).
  Without it, a leftover armed cleave turns the first hit of a take into a x3 area blow, and leftover stacks put the orc into stupor during warm-up.
* **Set the skin.** Set `keepRaceSkin = true` after the reset, which clears it (`RaceStateCleanup.java:159`). No command can set it; the only setter is `network/SetRaceSkinPreferenceMessage.java:29-31`, so the director has to do the same. With `true`, `mixin/client/AbstractClientPlayerSkinMixin.java:25-50` renders the green orc race skin (`client/RaceSkins.java:17`). With `false` you get the account skin plus the Kleiders tusk overlay (`procedures/KleidersTestingProcedure.java:107-108`), which reads far less as an orc.
* **Size.** Pehkui scales the orc to 1.2 height and 1.1 width (`procedures/ResizerProcedure.java:34-35`), so he stands about 2.16 blocks tall. Camera distances below assume this.
* **No race keys.** Only `key.simpleraces.open_select` exists (`init/SimpleracesModKeyMappings.java:24`). Every orc mechanic runs off vanilla input: `key.attack` (the `attack` action), `key.use` (`use`, off hand) and movement.
* **Base numbers.**
  * Attack damage x0.5 (`procedures/race/OrcRaceMechanics.java:53-54`, config `ORC_DAMAGE_PENALTY` -0.5 at `configuration/SimpleRPGRacesConfiguration.java:175`). A netherite axe goes from 10 to 5 per hit.
  * Below 8 HP, damage x1.3 (`OrcRaceMechanics.java:73-77`), so 65% overall, not the 75% the legacy tooltip claims.
  * Iron's Spells spell power x0.25 (`:56-71`, config `:176`).
  * Exhaustion x1.05 (`mixin/FoodDataMixin.java:25-34`, `mixin/PlayerMixin.java:84-88`).
* **Game mode.** All scenes use `adventure`, so a stray use or attack cannot strip, break or open blocks (orc_pros holds the use key with an axe in hand). No PST perks on the actor: `pst_orc_*` tags change stack caps, stupor and freeze length.

---

## orc_feat: Battle Fervor

**In one line:** twelve axe blows on one ravager. The swing rhythm visibly doubles as Fervor stacks to 10, then the beast falls.

### Mechanics (code facts)

* Every attack click on a living target fires `AttackEntityEvent`, which runs `handleOrcAttack` (`procedures/RaceLegacyCombatEvents.java:172-209`, call at `:206-208`, body `:465-495`). Attack strength does not matter.
* **Same target as last time:** stacks +1, capped at 10 (13 with PST berserk), `:479-488`. **New target:** stacks reset to 1 and FERVOR is removed first.
* FERVOR is applied for 200 ticks with amplifier = stacks-1 and `ambient=false, visible=false` (`:491-492`), so it has **no particles and no HUD icon**.
* Each level adds +10% `ATTACK_SPEED` as `ADD_MULTIPLIED_TOTAL` (`effect/ModEffects.java:46-54`), so 10 stacks give x2.0.
* With a netherite axe (attack speed 1.0), the full-charge interval falls from 20 ticks at 0 stacks to 10 ticks at 10 stacks.

### Trigger and visual evidence

* **Trigger:** consecutive clicks on the same entity.
* **The only honest evidence is rhythm.** The gap between swings shrinks from 0.95 s to 0.55 s. The arm, the axe and the target must stay in one frame for the whole flurry. Do not add fake VFX.
* **Hit schedule (game s):** 1.00, 1.95, 2.85, 3.65, 4.40, 5.10, 5.75, 6.40, 7.00, 7.60, 8.15, 8.70.
  * This is the full-charge cadence for Fervor 1 to 10, plus one spare tick each.
  * Gaps never drop below 10 ticks, so the ravager's i-frames never swallow a blow.

### Location and set

* **Biome and light:** `minecraft:eroded_badlands` at golden hour (`time 11500`, sun about 20 degrees above the western horizon).
  * The orc faces south. The camera works the west and south-west side, so the low sun is behind it: warm front light and long shadows to the east.
  * Terracotta hoodoos form the backdrop.
* **Ground:** flat floor at x -6..5, z -3..8. Prep removes dead bushes and cacti.
* **Foe:** a ravager (`tag:foe`) centred 2.8 blocks south, facing the orc. It has a big readable silhouette and a 100 HP pool.
  * **Pinning:** it is held with `Slowness 255` because vanilla `Ravager.aiStep` rewrites its movement-speed base every tick (vanilla `Ravager.java:133-137`), so an attribute base of 0 does not hold.
  * **Stats:** `knockback_resistance 1`, `attack_damage 0`, `Health 57.5`. Eleven hits of 5 leave 2.5 HP and hit 12 kills.
  * **Spacing:** at 2.8 blocks it is outside its own reach (about 2.1) but inside the orc's 3-block reach.
* **Loot:** `doMobLoot false`, so no saddle or XP orbs in the kill shot.

### Actor

Orc with a netherite axe, no armor (keeps the skin readable), 20 HP, facing the ravager. Warm-up is 2 s, and `/effect clear @s` at -0.5 removes any stale stupor.

### Shot list

| out | game | beat | camera (one move per beat) | on screen |
| --- | --- | --- | --- | --- |
| 0.0-2.0 | 0-2.0 | establish | West side, eased push-in from 5.9 to 5.0 blocks, fov 50 to 48 | Orc and ravager square off, both near the centre. Blows 1 and 2 land at 1.00 and 1.95. |
| 2.0-8.4 | 2.0-8.4 | ability | One eased arc from west to south-west, about 5.3 blocks: the orc's front three-quarter, ravager flank on frame right | Hits 3 to 11. The gaps visibly shrink. Real time keeps the rhythm truthful. |
| 8.4-10.0 | 8.4-9.34 | payoff | Slow motion 0.4x (out 8.4 to 9.5). Camera drops low and pushes toward the ravager. | Blow 12 at game 8.70 (out 9.15). The ravager topples. The take ends before the death poof. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 1.05 (1.05) | First blow connects; red hurt flash | `actor +[0,1.5,0]` |
| 1 | 6.45 (6.45) | Blow 8 mid-flurry, swings now about 0.65 s apart | `actor +[0,1.6,0]` |
| 2 | 9.20 (8.72) | Killing blow; the ravager starts to tip | `tag:foe +[0,1.2,0]` |

### Risks and checks on set

* maledictom_combat or other combat-animation mods may lengthen windups or drop clicks made before the weapon is ready, and then stacks will not build. After hit 10, `/data get entity @s active_effects` should show `simpleraces:fervor` at amplifier 9. Stretch the schedule if clicks are lost.
* If the ravager dies early or late, the real damage differs from 5. Tune `Health` on set. The `/damage` at 8.75 only guarantees the kill.
* If the first blow takes 15 HP, a war cry was armed. The race was not reset, or hunger was refilled after the reset.
* Confirm the ravager never shuffles or reaches the orc. If it roars or stuns, move it to 3.0 blocks.
* Fervor has no visual indicator, so keep `shake` low (0.03) so the rhythm reads cleanly.

---

## orc_pros: War Cry

**In one line:** the orc finishes a porkchop as three vindicators charge. The full belly sets off a war cry that freezes them mid-stride, and one blow cleaves all three.

### Mechanics (code facts)

* **Trigger:** food goes from below 20 to exactly 20 (`OrcRaceMechanics.java:79-82`). `previousFoodLevel` is tracked at `:84-87`. This is the "Full belly" line of the tooltip.
* **`triggerRage`** (`OrcRaceMechanics.java:127-171`):
  * plays roar and rage sounds (`:128-129`);
  * hits every `LivingEntity` within the orc's bounding box inflated by 10, except himself, team allies and pets (`:131-135`, `procedures/race/RaceTargetingHelper.java:47-72`);
  * those targets get `Slowness 255` for 60 ticks (+40 with PST "dumb plan") with no particles and no icon (`:139-143`), so their speed is 0;
  * all harmful effects on the orc are removed (`:162-166`);
  * the stupor counter is cleared (`:169`) and `orc_rage_strike` is set (`:170`).
* **Next attack** (`RaceLegacyCombatEvents.java:466-477`): `ATTACK_DAMAGE x3` to every living entity within 3 blocks of the target's bounding box, target included. The damage source is `playerAttack`, so knockback applies. With the netherite axe that is 5 x 3 = 15.

### Trigger and visual evidence

* Off-hand eating animation with food particles (stop 0).
* The charge stops dead. The freeze has no particles by design, so the proof is the motion stopping. Because of that, stop 1 sits about 0.85 s after the freeze, not on its first frame.
* An acting beat (head thrown back) stands in for the roar, since there is no sound.
* One swing flashes, flings and kills all three (stop 2).

### Location and set

* **Biome and light:** `minecraft:old_growth_spruce_taiga` clearing at blue hour (`time 13200`), set up as an orc camp at the anchor.
* **Props (built in prep):**
  * lit campfire south-west of the orc, as warm key light on the camera side;
  * two stripped-log benches and two barrels;
  * three hidden light blocks: the lane at z -8, the stop zone at z -3, and orc fill.
* **Ground:** open podzol at x -4..4, z -12..4, with a clear 10-block lane north of the orc. Giant trunks frame the lane mouth.
  * No trunks, boulders or berry bushes in the lane: berries slow the charge. Prep clears `#minecraft:replaceable` and sweet berry bushes in the lane.
* **Horde:** three vindicators 10 blocks north, facing the orc.
  * **Tags:** all three carry `horde`, and the middle one also carries `mid`.
  * **Stats:** `Health 14` (the cleave's 15 kills all three), `attack_damage 0`, and iron axes with their attribute modifiers stripped. If they arrive early they still deal no damage.
  * **Speed:** `movement_speed 0.26`, about 3 blocks/s.
  * **Start:** they stand `NoAI` until t=0. A 0.01 `/damage ... by @p` at -0.6 sets them on the orc, so `HurtByTargetGoal` starts the charge on the first AI tick (deterministic). They should freeze about 4 blocks from the orc.
* **Loot:** `doMobLoot false`.

### Actor and the food setup

* The orc faces north, with a netherite axe in the main hand and one cooked porkchop in the off hand.
* **Food math:**
  * Prep `saturation 255` fills food to 20 and saturation to 20. If food was below 20 this fires an early war cry; that is harmless, and the cleave flag is spent only by the planned blow.
  * At -6.0, `hunger 255` for 4 s burns about 26 points: saturation 20 to 0, then food 20 to about 14.
  * The porkchop adds 8, which brings food back to 20 and triggers the war cry.
* **Eating timing:** eating takes 32 ticks. `use off` starts at 0.6, the eat completes at about 2.20 and the war cry fires at about 2.25.

### Shot list

| out | game | beat | camera | on screen |
| --- | --- | --- | --- | --- |
| 0.0-2.0 | 0-2.0 | establish | West side, wide (about 7.4 blocks, fov 52) easing in; aim settles on the orc | The horde bursts from the tree line on frame left. The orc calmly eats (from 0.6), off hand toward camera. |
| 2.0-3.9 | 2.0-3.4 | ability | 0.5x for out 2.0-3.0. The camera arcs north-west to the orc's front three-quarter with the horde frame-left. | Eat ends 2.20, war cry 2.25 (out 2.5): the charge stops dead mid-stride. Head thrown back (out 2.6), then he turns to `tag:mid` and steps in (3.05). |
| 3.9-7.5 | 3.4-5.95 | payoff | 0.3x for out 3.9-5.4. The camera drops low toward the frozen trio, then eases back. | Cleave at game 3.45 (out 4.07): three red flashes, all thrown north, all fall. The orc looks down over them. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 1.60 (1.60) | Porkchop at the mouth, food particles, horde charging behind | `actor +[0,1.9,0]` |
| 1 | 3.60 (3.10) | Horde frozen mid-stride for about 0.85 s, orc stepping in | `tag:mid +[0,1.2,0]` |
| 2 | 4.25 (3.505) | One tick after the cleave: all three flashing and lifting | `tag:mid +[0,1.0,0]` |

### Risks and checks on set

* **Food.** The cry needs food of 12 to 19 before the porkchop. Dry-run once and check `/data get entity @s foodLevel` at t=0. `hunger 255` burns about 6.7 points per second (0.25 s is about 1.7 food); tune the duration if needed.
* **Charge distance.** The horde must freeze 2.5 to 4.5 blocks from the orc. The orc must be within 3 blocks (eye to hitbox) of `tag:mid` at 3.45, or the click misses and no cleave happens. Tune speed (0.24-0.28) or the spawn distance.
* **Rage radius.** The horde must be within 10 blocks at 2.25. They will be about 4 away.
* **Use key with an axe in hand.** In adventure mode the axe cannot strip anything, but keep pitch at 0 or below while eating so the crosshair never lands on a barrel and opens its GUI.
* **maledictom_combat** may override off-hand use or the attack swing. Check the off-hand eat animation plays.
* **Text only.** The debuff purge (`:162-166`) is not shown on screen; it is mentioned in the step text only.

---

## orc_cons: Stupor and Anti-Magic

**In one line:** the orc cuts down a guard and charges the evoker. Fervor runs out, his sprint collapses into a crawl, and the evoker's fang line bites him for half his health.

### Mechanics (code facts)

* **Stupor** (`OrcRaceMechanics.java:89-114`): when FERVOR is gone and stacks > 0:
  * `Slowness` amplifier 3 (level 4, -60% speed) for 100 ticks, with visible particles and icon;
  * `orc_fervor_debuff_ticks` set to 100, stacks reset to 0, exhaustion sound;
  * config at `SimpleRPGRacesConfiguration.java:179-182`;
  * skipped only with `pst_orc_skip_stupor`.
* While the debuff ticks run, incoming damage is x1.3 (`RaceLegacyCombatEvents.java:141-146`, config `:183-184`).
* Damage tagged `neoforge:is_magic` is x1.3 (`:147-155`, config `:177`). Own spell power is x0.25 (`OrcRaceMechanics.java:56-71`). That needs Iron's Spells UI to show, so it is text only.
* Ownerless `evoker_fangs` deal 6 `magic` damage (vanilla `EvokerFangs.dealDamageTo`), so the bite is 6 x1.3 x1.3, about 10.1. The orc goes from 20 to about 9.9 HP and survives. Magic ignores armor, and there is no knockback without an attacker entity.

### Trigger and visual evidence

* **The real trigger is time:** FERVOR lasts 200 ticks after the last hit (`RaceLegacyCombatEvents.java:491-492`). The scene compresses that 10-s wait with `/effect clear @s simpleraces:fervor` at game 2.4. The code path is the real one: the same "no FERVOR and stacks > 0" check (`OrcRaceMechanics.java:89-90`) fires on the next tick. The step text therefore does not claim a duration on screen.
* **Stupor evidence:** the orc is already in a full sprint (from 2.1) when the stupor lands at 2.45. Speed drops from about 5.6 to about 2.2 blocks/s, and pale-blue Slowness swirls appear. They are sparse (one particle per 4 ticks), so the speed change carries the read.
* **Magic-weakness evidence:** a fang line ripples from the evoker toward the crawling orc and one bite gets a big hurt flash. The numbers (+30%) are in the caption.

### Location and set

* **Biome and light:** `minecraft:dark_forest` clearing (mansion-wood mood) with high morning sun (`time 4000`), cool grade.
* **Ground:** flat open grass at x -2..6, z -1..12 inside dark-oak walls. Prep clears plants and mushrooms and places two hidden light blocks.
  * The line from the orc to the evoker must be perfectly flat. The fangs are summoned at the evoker's height with no ground snap.
* **Guard:** a vindicator (`tag:foe`), centred 2.2 blocks south with AI on (raised-axe pose), pinned, `attack_damage 0`, `knockback_resistance 1`, 8 HP. It dies to the second 5-damage blow.
* **Caster:** a `NoAI` evoker (`tag:caster`) 9.2 blocks south-south-east, facing the orc.
* **Fang line:** at game 3.0 there are 8 commands of the form
  `execute at @e[tag=caster] facing entity @s feet run summon evoker_fangs ^ ^ ^N {Warmup:k}`,
  with N = 1.25..10 and k = 0..7. That is the vanilla pattern: 1.25 blocks per tick, spike at k+1 ticks, bite at k+8 ticks.
  * With the orc crawling toward the evoker, fang k=3 (N=5) should land at about game 3.55. Neighbouring fangs cover about +/-1.3 blocks of speed error, and i-frames stop double bites.

### Actor

* Orc, netherite axe, no armor, 20 HP, facing the guard. Full hunger at start.
* `/effect clear @s` at -0.5 drops any stale stupor.
* Actions:
  * 0.6 and 1.55: attack `tag:foe` (2 stacks);
  * 1.75: look at `tag:caster`;
  * 2.1 to 4.3: sprint forward;
  * 4.4: stagger look-down.

### Shot list

| out | game | beat | camera | on screen |
| --- | --- | --- | --- | --- |
| 0.0-2.2 | 0-2.2 | establish | South-east, about 8 blocks at fov 40 (orc about 40% of frame height), slow push to about 7 | Two blows kill the guard. The orc swings to the evoker and breaks into a sprint at 2.1. |
| 2.2-3.9 | 2.2-3.25 | ability | 0.5x for out 2.2-3.4. The camera pulls back past the evoker's shoulder; the evoker enters frame-left. | Stupor at 2.45 (out 2.7): the sprint collapses, swirls appear. The fangs start erupting at 3.05 (out 3.65). |
| 3.9-7.0 | 3.25-5.14 | payoff | 0.3x for out 3.8-5.6. Push-in from the evoker side, about 6 blocks, fov 38. | The fang line reaches the crawling orc. Bite at about 3.55 (out about 4.97), big flash, he staggers on. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 3.30 (2.75) | Collapsed sprint with slowness swirls, 0.3 s into the stupor | `actor +[0,1.2,0]` |
| 1 | 4.30 (3.35) | Fangs racing across the ground at the slowed orc | `actor +[0,1.0,0]` |
| 2 | 5.00 (3.56) | Jaws snap on the orc; hurt flash | `actor +[0,0.6,0]` |

### Risks and checks on set

* **Which fang lands** depends on the orc's real speed. Pehkui motion scaling or combat mods may change it. If no fang bites, shift the fang `t` by +/-0.1. If a fang hits the evoker, it is closer than 0.75 blocks (the first fang at 1.25 is safe).
* **Stop timing.** The bite time comes from the predicted fang. After a take, re-time stop 2 from `meta.json` if needed.
* **Particle visibility.** The slowness swirls are faint with some shaders. Dry-run to check visibility; the speed change must carry the read on its own.
* **The 30% figures** (stupor and magic) depend on the filming PC config matching the defaults.
* **Sprint start.** A sprint needs food above 6; start with a full bar, which also keeps the war cry from arming.

---

## Text: proposed replacements (EN / RU)

The step texts are `gui.simpleraces.ponder.<clip>.<0|1|2>.title|desc` and the cards are `gui.simpleraces.ability.orc.<slot>.title|summary` (`client/gui/RaceCatalog.java:102-106`, `:180-189`). The lang files are not edited here.

| key | EN | RU | why |
| --- | --- | --- | --- |
| `ability.orc.warcry.title` | War Cry | Боевой клич | No "brute force": orc melee is x0.5 (`OrcRaceMechanics.java:53-54`). |
| `ability.orc.warcry.summary` | A full belly sounds a war cry: nearby foes freeze, and the next blow cleaves for ×3. | Сытость рождает боевой клич: враги рядом цепенеют, а следующий удар бьёт по области ×3. | The current text (higher damage, huge carry capacity) is wrong. Capacity 22 is below the werewolf's 24. The real mechanic is at `:79-82`, `:127-171` and `RaceLegacyCombatEvents.java:466-477`. |
| `ponder.orc_feat.0.title` | First Strike | Первый удар | Stop 0 is the first stacking blow. |
| `ponder.orc_feat.0.desc` | Each hit on the same foe adds a Fervor stack for 10 s. | Каждый удар по одной цели даёт заряд Рвения на 10 секунд. | Explains what stop 0 proves (`:479-492`). |
| `ponder.orc_feat.1.desc` | +10% attack speed per stack: each swing comes sooner. | +10% к скорости атаки за заряд — каждый взмах всё быстрее. | Matches the visible rhythm at stop 1 (`ModEffects.java:46-54`). |
| `ponder.orc_feat.2.desc` | At 10 stacks the orc swings twice as fast; a new target resets it. | На 10 зарядах орк бьёт вдвое быстрее; смена цели всё сбрасывает. | The "raw force" claim is false (damage is x0.5). The reset rule is at `:482-484`. |
| `ponder.orc_pros.0.title` | Full Belly | Сытый желудок | All three current steps (10 hearts, shrugs off hits, knockback counters) describe nothing in code. |
| `ponder.orc_pros.0.desc` | Filling the hunger bar to the top sounds a war cry. | Полная шкала сытости вызывает у орка боевой клич. | `OrcRaceMechanics.java:79-82` |
| `ponder.orc_pros.1.title` | War Cry | Боевой клич | |
| `ponder.orc_pros.1.desc` | Foes within 10 blocks freeze for 3 s; his debuffs vanish. | Враги в радиусе 10 блоков замирают на 3 с, а дебаффы орка спадают. | `:131-143`, `:162-166` |
| `ponder.orc_pros.2.title` | Shattering Blow | Сокрушающий удар | |
| `ponder.orc_pros.2.desc` | The next hit deals triple damage to every foe within 3 blocks. | Следующий удар наносит тройной урон всем врагам в 3 блоках. | `RaceLegacyCombatEvents.java:466-477` |
| `ponder.orc_cons.0.title` | The Frenzy Fades | Рвение угасает | The clip shows stupor first; the current steps cover magic only. |
| `ponder.orc_cons.0.desc` | When Fervor runs out, the orc sinks into a stupor. | Когда Рвение иссякает, орк впадает в оцепенение. | No on-screen duration, because the clip compresses the 10-s fade. |
| `ponder.orc_cons.1.title` | Stupor | Оцепенение | |
| `ponder.orc_cons.1.desc` | For 5 s: -60% speed and 30% more damage taken. | 5 секунд: -60% скорости и на 30% больше входящего урона. | `OrcRaceMechanics.java:89-114`, `RaceLegacyCombatEvents.java:141-146` |
| `ponder.orc_cons.2.title` | Weak to Magic | Уязвим к магии | |
| `ponder.orc_cons.2.desc` | Magic hits him 30% harder; his own spell power is cut by 75%. | Магия бьёт по нему на 30% сильнее, а сила его чар ниже на 75%. | `:147-155`, `OrcRaceMechanics.java:56-71`. The legacy tooltip says "halved" / "в 2 раза". |

Other text errors found (legacy select tooltips; not changed here):
* `orc_select.tooltip_dwarves_are_stout_skilled_craft.extended`: "wits sharpen to 75%" should be 65% (0.5 x 1.3). Same in RU ("75%").
* `orc_select.tooltip_passive_mine_faster_in_dark.extended`: "halved in potency" / "в 2 раза слабее" should be -75% / "в 4 раза слабее".
