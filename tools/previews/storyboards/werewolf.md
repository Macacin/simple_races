# Werewolf: ability preview storyboards

Clips: `werewolf_feat` (Beast Transformation), `werewolf_pros` (Rending Claws), `werewolf_cons` (Daybreak).
Scene drafts: `tools/previews/scenes/werewolf_feat.json`, `werewolf_pros.json`, `werewolf_cons.json`. All three use `anchor [0,64,0]` as a placeholder; every other coordinate is relative to it.
Times below: **game** means game seconds from record start (the `actions` clock). **out** means video seconds (the camera, `stops` and `timeRemap` clock).
Paths are relative to `src/main/java/net/simpleraces/` unless they start with `src/`.

## Race setup (all werewolf clips)

* **Apply the race.** Run `/classreset` first (`procedures/race/RaceStateCleanup.java:140-188`, which clears the form at `:155` and the transition tag via OWNED_TAGS at `:63-80`). Then call `SelectedWerewolfProcedure.execute(player)` server-side (`procedures/SelectedWerewolfProcedure.java:12-35`). That is the same call `network/RaceSelectionManager.java:245` makes. The result is max HP base 20, form cleared and human.
* **Keep `keepRaceSkin = false`** (it is false after the reset, `RaceStateCleanup.java:159`).
  * The human form must look human, so give the filming account a plain human skin.
  * With `true`, the human would also wear `werewolf.png` (`client/RaceSkins.java:23` via `mixin/client/AbstractClientPlayerSkinMixin.java:25-50`; the mixin steps aside only in beast form, `:28-31`). The transformation would then read only as a size change.
* **Beast visuals.**
  * The server keeps a `BEAST_FORM` marker effect on the player (`procedures/race/RaceStatusEffectHandler.java:27`).
  * Kleiders swaps in the beast model with `werewolf.png`: grey wolf head, red eyes (`procedures/KleidersTestingProcedure.java:114-124`).
  * Pehkui scales to 1.25 height and 1.2 width (`procedures/ResizerProcedure.java:51-56`; the client keys on `BEAST_FORM`, `:64-74`), so the beast stands about 2.25 blocks tall.
* **Form switch, every server tick:** night and human becomes beast; day and beast becomes human (`procedures/RaceLegacyStatusMechanics.java:129-134`).
  * `Level.isNight()` means skyDarken >= 4: in clear weather, dayTime 12542 to 23458.
  * The scenes drive it with `/time add` (the daylight cycle is frozen). `/time set` lands on day 0, which is a **full moon**.
* **Form stats** (`procedures/race/WerewolfRaceMechanics.java`):
  * beast `:33-57`: hidden Haste I, +20% damage (`:39`), +20% speed (`:46`), +4 max HP, so 12 hearts (`:53`);
  * human `:60-82`: -30% damage (`:65`), -30% speed (`:72`), -4 max HP, so 8 hearts (`:79`).
* **No race keys.** Only `key.simpleraces.open_select` exists (`init/SimpleracesModKeyMappings.java:24`). The clips use `key.attack`, movement keys and time commands.
* **Night scenes need warm-up of at least 6 s.** A freshly applied race is human, so a night take starts with a transformation and its 5-s agony, which must be over before recording.
* **Game mode** `adventure` in all scenes.

---

## werewolf_feat: Beast Transformation

**In one line:** on a snowy hilltop, the sky drains from sunset to night. The man throws his head back and swells into the beast, writhes through the change, then sprints down a pillager scout in one blow.

### Mechanics (code facts)

* **`transformToBeast`** (`entity/WerewolfState.java:59-67`):
  * sets the BEAST form and plays a wolf howl;
  * applies **Slowness V** (amplifier 4), **Weakness II** (amplifier 1, -8 attack, so hits do nothing) and **Jump Boost amplifier 128**, each for 100 ticks with visible particles.
  * Jump Boost 128 reaches the client as a VarInt amplifier, which means a mega-jump. **Never send a jump in this clip.**
* Then the beast stats above apply: 12 hearts, +20% speed and damage.
* **Second trigger** (not filmed): in human form, every hit taken has a 1-in-20 chance to start `WEREWOLF_TRANSFORMATION` for 400 ticks (`procedures/RaceLegacyCombatEvents.java:103-113`), which turns him at once (`effect/WerewolfTransformationEffect.java:14-19`).

### Trigger and visual evidence

* **Nightfall:** a dusk time-lapse of 24 x `/time add 31`, one per game tick, from dayTime 11800 to 12544 at game 1.20, plus `/time add 16` at 1.25 as a safety step.
* **The change:**
  * a howl pose;
  * the model swap to the Kleiders beast;
  * growth to 1.25x over about 1 s;
  * three-colour effect swirls during the 5-s agony (pale blue, grey, yellow), with hunched, twisting acting.
* **Power:** after the agony, a sprint at beast speed (about 6.7 blocks/s) and a one-hit kill.

### Location and set

* **Biome and light:** `minecraft:snowy_taiga` hilltop clearing, sunset glow in the west behind the camera, dramatic grade.
* **Eastern horizon:** it should be low (a frozen lake or valley to the east). When night starts (12542) the sun is about 4 degrees above the western horizon and the full moon about 4 degrees below the eastern one. Only its rim may peek over, so the sunset sky is the real "nightfall" cue and the moon is a bonus.
* **Ground:** flat snow at x -4..9, z -3..5, with the run line along z 0..1 free of trees. Snow layers stay; prep only clears ferns and berry bushes.
* **Lighting:** three hidden light blocks give fill. No night vision.
* **Prey:** a vindicator "scout" (`tag:prey`) 7 blocks east, facing the actor.
  * AI on, so it raises its axe at him.
  * Pinned at speed 0, `attack_damage 0`, axe stripped of modifiers.
  * `Health 6`: one sprint hit at 6 x 1.2 = 7.2 kills.

### Actor

* Werewolf in human form (account skin), iron sword, no armor, facing east.
* `/effect clear @s` at -1.0 removes a dawn reversion left over from a previous beast take.
* Actions:
  * 0.0: gaze up at the horizon;
  * 1.3: head thrown back (howl);
  * 2.0 to 5.2: four slow, writhing looks (doubled over, twisting);
  * 5.6: locks onto the prey;
  * 6.25 to 7.0: sprint;
  * 7.0: attack.

### Shot list

| out | game | beat | camera | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.6 | 0-1.2 | establish | Rear three-quarter from the south-west, about 4.7 blocks, slow push-in | A lone human facing east; the sky darkens fast. |
| 1.6-7.7 | 1.2-6.7 | ability | 0.35x for out 1.0-2.5, then real time. One eased arc round to his front-right three-quarter, about 3.8 blocks. | Night falls at game 1.2 (out 1.57): howl pose, beast model, growth. Agony: hunched, swirling particles, twisting. He fixes on the scout. |
| 7.7-9.5 | 6.7-7.8 | payoff | 0.3x from out 7.775. The camera trucks east into a side view of the strike. | Sprint from 6.25; strike at 7.0 (out 8.44); the scout drops. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 0.90 (0.90) | Human silhouette under the draining dusk sky, just before the change | `actor +[0,1.6,0]` |
| 1 | 3.70 (2.725) | Full-size beast mid-agony, swirls around it, about 1.5 s after the change | `actor +[0,1.8,0]` |
| 2 | 8.46 (7.006) | Sword connects at sprint; the scout flashes | `tag:prey +[0,1.2,0]` |

### Risks and checks on set

* **Night threshold.** If it differs (mods, rounding), the change slips. It is guaranteed by 12560 at 1.25. If it lands later, shift stop 1.
* **Moon.** It may not be visible at all with the chosen shader or terrain. The clip does not depend on it.
* **Kleiders model and head pitch.** The beast model may ignore head pitch, so the acting looks would not show; body yaw still turns. Check the howl pose.
* **Pehkui growth speed.** Stop 1 needs full size; it sits about 1.5 s game after the change.
* **Reach.** The strike assumes about 4.6 blocks of sprint in 0.75 s. If the click misses, move the prey 0.5 closer.
* **Hits during the agony.** Weakness II makes any hit before 6.25 deal 0, so keep the strike after the agony ends.
* **Time-lapse in slow motion.** Only the last 5 `/time add` steps fall inside the 0.35x section; check for visible sky stepping with shaders.
* **Sprint.** It needs food above 6; start with a full bar.

---

## werewolf_pros: Rending Claws

**In one line:** under the full moon the beast slinks into a sheep pen and lands one hit. The sheep bolts, but the wound keeps flashing it red every second until it drops.

### Mechanics (code facts)

* **Proc** (`procedures/RaceLegacyCombatEvents.java:250-273`): for any damage dealt by a werewolf player (either form; owned projectiles count), there is a 1-in-10 chance per hit.
  * The dot is 15% of the final damage, stored as `simpleraces_bleed_dot`.
  * `BLEEDING` is applied for 200 ticks (config `SimpleRPGRacesConfiguration.java:233`), ambient and visible.
* **Effect** (`effect/BleedingMobEffect.java`):
  * dark-red colour `0x8B0000` (`:9`);
  * every 20 ticks it applies `hurt(magic, dot)` (`:12-25`), falling back to 0.5 per level if no dot is stored;
  * the tick inside the hit's i-frames is swallowed, so damage lands at about +1, +2 and +3 s;
  * magic bypasses armor;
  * the dot tag is cleaned up at `RaceLegacyCombatEvents.java:275-288`.
* **Numbers:** beast iron sword 6 x 1.2 = 7.2, so the dot is 1.08 per second.

### Trigger and visual evidence

* **Forced proc.** The real proc is a 10% roll, so the scene forces it one tick after the hit with `/effect give @e[tag=prey] simpleraces:bleeding 10 0`.
  * The dot is preset to exactly what a real proc of this hit stores: `NeoForgeData:{simpleraces_bleed_dot:1.08f}`. The damage, timing and death are therefore identical.
  * **Disclosure:** the forced effect is non-ambient, so its swirls spawn about 4x more often than a real proc's. If that is unwanted, re-take until a natural proc (10% per take).
* **Evidence:**
  * the hit with a red flash;
  * the sheep panics (`player_attack` is in `#minecraft:panic_causes`) and runs;
  * red hurt flashes and dark-red swirls once per second **with nobody touching it**;
  * the sheep keels over on the third tick.

### Location and set

* **Biome and light:** `minecraft:meadow` at night (`time 16000` of day 0: full moon about 55 degrees up in the east, giving side light), night grade.
* **Pen (built in prep):** an oak-fence pen with interior x -3..3, z -3..2, an open gate at (0,0,3) facing the camera, two lanterns on corner posts, and three hidden light blocks. The flowers stay.
* **Prey:** a white sheep (`tag:prey`, `Color:0b`), max and current HP 10, `NoAI` until 1.75 so it stays put while stalked.
  * The hit leaves 2.8, the ticks leave 1.72 and then 0.64, and the third tick kills.

### Actor

* Werewolf, already a beast (warm-up 6.5 s covers the night change), iron sword, starting 3 blocks west of the sheep.
* Actions:
  * 0.2 to 1.5: creep forward crouched;
  * 1.55: aim;
  * 1.9: one attack;
  * 1.95: forced proc;
  * then he tracks the sheep with a look every 0.5-0.6 s and takes a short creep at 3.3.

### Shot list

| out | game | beat | camera | on screen |
| --- | --- | --- | --- | --- |
| 0.0-2.2 | 0-1.9 | establish | Outside the open gate, high (2.5), easing from 7 to 5.6 blocks; 0.35x from out 1.75 | The crouched beast creeps up on the still sheep. Hit at game 1.9 (out 2.18). |
| 2.2-5.15 | 1.9-4.7 | ability | Pan with the sheep (`lookAt tag:prey`), small truck right | The sheep bolts around the pen. Red flashes at game 3.0 and 4.0 (out 3.46 and 4.46) while the beast watches, creeping. |
| 5.15-7.1 | 4.7-5.8 | payoff | 0.35x for out 5.15-6.45, slow push-in, fov 40 | The third tick at game 5.0 (out 6.02) drops the sheep. The take ends before the corpse disappears (game 6.0). |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 2.22 (1.915) | Sword connects; the sheep flashes red | `tag:prey +[0,0.8,0]` |
| 1 | 3.50 (3.045) | First bleed tick mid-flight: red flash, no attacker near | `tag:prey +[0,0.8,0]` |
| 2 | 6.20 (5.062) | The sheep keels over from bleeding alone | `tag:prey +[0,0.5,0]` |

### Risks and checks on set

* **Random panic path.** Keys 3-4 track `tag:prey`; check it never hides behind the beast. The fence holds it.
* **Dot value.** If the real beast hit is not 7.2 (config or other mods), set the `NeoForgeData` dot to 15% of the real damage so the forced proc still matches a real one.
* **Panic tag.** If the modpack's `panic_causes` tag differs, the sheep may not run. The clip still reads, but stop 1 loses "even while it flees".
* **Sneak animation.** The Kleiders beast may not show a sneak pose. Fine either way.
* **Disclose the forced proc** in the PR or notes (see above).

---

## werewolf_cons: Daybreak

**In one line:** at sunrise the beast shrinks back into a frail, half-blind human. A pillager charges across the sunflower field and he can only shuffle away before the axe lands.

### Mechanics (code facts)

* At day with the BEAST form, `RaceLegacyStatusMechanics.java:129-134` calls **`transformToHuman`** (`entity/WerewolfState.java:69-76`):
  * it is skipped while `WEREWOLF_TRANSFORMATION` is active;
  * otherwise it sets the HUMAN form and applies **Blindness II, Hunger I and Slowness IV** for 200 ticks (10 s), all with visible particles.
* **Human form** (`WerewolfRaceMechanics.java:60-82`): -30% damage, -30% speed, 8 hearts.
  * Walking under Slowness IV: 0.1 x 0.7 x 0.4, about 1.2 blocks/s.
  * Blindness also blocks sprinting (vanilla).
* The **plant-food ban applies only in beast form** (`procedures/WerewolfFoodRestrictionProcedure.java:18-38`). It is not part of this clip, and the card text is wrong about it (see the text section).

### Trigger and visual evidence

* **Daybreak:** a time-lapse of 28 x `/time add 20` from 22900 to 23460 at game 1.40, plus `/time add 40` at 1.45. The day threshold is about 23458.
* **The reversion:**
  * shrink from 1.25x to 1.0x and the skin swap to a human;
  * black, olive and pale-blue swirls;
  * he doubles over.
* **Weakness in action:** a vindicator charges in, the human cannot get away, and one axe hit flashes and knocks him back. The 8-heart and -30% numbers are in the caption.

### Location and set

* **Biome and light:** `minecraft:sunflower_plains` at sunrise, warm grade.
  * The camera stands east of the actor and looks west: the dawn light comes from behind the camera, and the full moon sets low in the west right behind the beast's head (about 5 degrees up at 22900).
  * The sunflowers face east, so their faces look at the camera.
* **Ground:** flat grass at x -10..8, z -2..7. Prep clears sunflowers and tall grass only in the action lane (x -9..8, z -1..6); sunflower clusters stay in the background. Two hidden light blocks light the first, pre-dawn second.
* **Hunter:** a vindicator (`tag:hunter`) 8.5 blocks west-south-west, iron axe, `attack_damage 0`, so 8 damage per hit. It stays `NoAI` until game 2.0.
  * A 0.01 `/damage ... by @s` at -1.0 marks the actor as its attacker, so it charges on the first AI tick.
  * Any bleed proc from that touch is cleared at -0.95.

### Actor

* Werewolf, already a beast (warm-up 6.5 s), iron sword, facing east (toward the camera).
* Actions:
  * 0.0: watches the dawn;
  * 1.6: doubles over;
  * 2.4: looks back at the hunter;
  * 3.0: faces east again;
  * 3.15 to 4.75: walks away (no sprint, so the blindness fallback below changes nothing).
* At 4.4, `Weakness 255` on the hunter makes its second swing harmless.

### Shot list

| out | game | beat | camera | on screen |
| --- | --- | --- | --- | --- |
| 0.0-1.2 | 0-1.2 | establish | East of the actor, low (1.5), 5.3 blocks, fov 46 | The beast faces the rising light, the moon behind its head, the sky brightening. |
| 1.2-4.2 | 1.2-3.6 | ability | 0.4x for out 1.2-2.2. Slow push-in, then the camera pulls back and widens to take in the hunter. | Reversion at about game 1.4 (out 1.7): he shrinks into a man in swirling debuffs. The hunter starts at 2.0 (out 2.6). He looks back, turns, and shuffles toward camera. |
| 4.2-6.8 | 3.6-5.15 | payoff | 0.3x for out 4.2-5.7. The camera tightens on the human. | The axe hit at about game 3.7 (out about 4.53): flash and knockback toward camera. |

### Stops, slow motion, focus

| stop | out (game) | frame | focus |
| --- | --- | --- | --- |
| 0 | 2.05 (1.54) | Just-reverted human at dawn, still shrinking, swirls | `actor +[0,1.5,0]` |
| 1 | 3.60 (3.00) | Frail human turning from the charging hunter | `actor +[0,1.2,0]` |
| 2 | 4.75 (3.765) | Axe hit, hurt flash. **Re-time from `meta.json`.** | `actor +[0,1.0,0]` |

### Risks and checks on set

* **Blindness fog.** Vanilla fog follows `camera.getEntity()`. If the director renders from the player entity, Blindness blacks out everything past about 5 blocks.
  * **Fallback:** add `/effect clear @s minecraft:blindness` at about game 1.5 and keep blindness in the caption only. The actor does not sprint, so his motion stays the same.
* **AI timing.** Pathing jitter moves the hit by about +/-0.2 s, so re-time stop 2. The `Weakness 255` safety at 4.4 assumes the first hit lands before 4.4.
* **5% struck trigger.** A hit in human form has a 5% chance to start `WEREWOLF_TRANSFORMATION` (`RaceLegacyCombatEvents.java:103-113`). He would turn back into the beast after the hit. Re-take if that happens.
* **Survival.** 16 HP - 8 leaves 8. If the pack scales mob damage, lower the hunter's damage so he survives.
* **Day threshold.** It is guaranteed by 23500 at 1.45. If the reversion slips, shift stop 0.
* **Moon visibility** depends on the shader and terrain; it is decorative only.

---

## Text: proposed replacements (EN / RU)

The step texts are `gui.simpleraces.ponder.<clip>.<0|1|2>.title|desc` and the cards are `gui.simpleraces.ability.werewolf.<slot>.title|summary` (`client/gui/RaceCatalog.java:122-126`, `:180-189`). The lang files are not edited here. The steps not listed (`werewolf_feat.0` and `.2`, `werewolf_pros.0.title`, `werewolf_pros.1`) already match the storyboard.

| key | EN | RU | why |
| --- | --- | --- | --- |
| `ability.werewolf.beast.summary` | At night (or 5% of the time when hit), becomes a beast: 12 ♥, +20% speed and damage. | Ночью (или с шансом 5% от удара) становится зверем: 12 ♥, +20% к скорости и урону. | "or when struck" reads as always; it is 1/20 (`RaceLegacyCombatEvents.java:103-113`). |
| `ability.werewolf.day.title` | Curse of Daybreak | Проклятие рассвета | The cons clip shows the dawn reversion, not food. |
| `ability.werewolf.day.summary` | Daylight forces human form: 8 ♥, -30% damage and speed. The beast shuns plant food. | Днём — облик человека: 8 ♥, -30% урона и скорости. Зверь не ест растительную пищу. | The food ban is beast-only (`WerewolfFoodRestrictionProcedure.java:18-38`); the human penalties were missing (`WerewolfRaceMechanics.java:60-82`). |
| `ponder.werewolf_feat.1.title` | Beast Form | Облик зверя | Stop 1 shows the grown beast in agony. |
| `ponder.werewolf_feat.1.desc` | 12 ♥, +20% speed and damage — but the first 5 s are agony. | 12 ♥, +20% к скорости и урону — но первые 5 секунд мучительны. | "Leap power" is false: the jump boost is part of the 5-s transition (`WerewolfState.java:64-66`), not a night bonus. |
| `ponder.werewolf_pros.0.desc` | Every hit has a 10% chance to open a wound that bleeds for 10 s. | Каждый удар с шансом 10% открывает рану, что кровоточит 10 секунд. | Combos are not needed; it is a per-hit roll (`:250-273`). |
| `ponder.werewolf_pros.2.title` | Bled Dry | Обескровлен | "12 Lunar Hearts" does not appear in this clip. |
| `ponder.werewolf_pros.2.desc` | Bleeding is magic damage: armor won't stop it. | Кровотечение — магический урон: броня его не сдержит. | `BleedingMobEffect.java:12-20` (magic bypasses armor). |
| `ponder.werewolf_cons.0.title` | Daybreak | Рассвет | |
| `ponder.werewolf_cons.0.desc` | At sunrise the beast is forced back into human form. | С восходом солнца зверь против воли снова становится человеком. | `RaceLegacyStatusMechanics.java:129-134` |
| `ponder.werewolf_cons.1.title` | Painful Change | Болезненное превращение | |
| `ponder.werewolf_cons.1.desc` | The change back brings 10 s of blindness, hunger and slowness. | Обратное превращение — это 10 секунд слепоты, голода и замедления. | `WerewolfState.java:69-76` |
| `ponder.werewolf_cons.2.title` | Frail by Day | Днём уязвим | |
| `ponder.werewolf_cons.2.desc` | By day: 8 ♥, -30% damage and speed. Save big fights for night. | Днём: 8 ♥, -30% урона и скорости. Большие бои — только ночью. | `WerewolfRaceMechanics.java:60-82` |

Other text error found (legacy select tooltip; not changed here):
* `werewolf_select.tooltip_passive_mine_faster_in_dark.extended`: "Agonizing shifts seize control for 5 seconds". Only the night shift is 5 s; the dawn shift is 10 s (`WerewolfState.java:64-66` vs `:73-75`). Same in RU ("на 5 секунд").
