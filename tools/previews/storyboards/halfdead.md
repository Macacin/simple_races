# Halfdead: preview storyboards

These are drafts for the Preview Director (`tools/previews/SCENE_FORMAT.md`). The scene files are:

- `scenes/halfdead_feat.json`
- `scenes/halfdead_pros.json`
- `scenes/halfdead_cons.json`

Every scene uses the placeholder anchor `[0, 64, 0]`. Every other position is relative to it. The actor stands on the anchor facing north (yaw 180, toward −Z), so x+ is to the actor's right (east). All times are in seconds. "Game" is game time from the start of recording, and "out" is video time.

All paths below are relative to `src/main/java/net/simpleraces/` unless they say otherwise.

## The race in code (shared facts)

| Fact | Value | Source |
| --- | --- | --- |
| Max health | 26 (13 hearts) | `configuration/SimpleRPGRacesConfiguration.java:260`, `procedures/SelectedHalfdeadProcedure.java:20-25`, `procedures/AttributeDeathFixProcedure.java:146` |
| Healing received | ×0.2 on every `LivingHealEvent`: potions, food regen, Regeneration, and the aura-kill heal | `procedures/RaceLegacyCombatEvents.java:242-248`, config `:261` |
| Kill heal (kill credited to the player) | +10 % of the victim's max HP, applied with `setHealth`, so the ×0.2 does not apply | `RaceLegacyCombatEvents.java:290-299, 503-508` |
| Death Mark on a kill | Goes to the **first** living non-player entity in the victim's bounding box inflated by 10. Effect `DEATH_MARK` for 600 t, plus the wither-spawn sound | `RaceLegacyCombatEvents.java:301-320`, config `:266`, `:270` |
| What the mark does | A marked attacker deals ×0.67. A marked victim takes ×1.33 from any source | `RaceLegacyCombatEvents.java:344-349`, config `:268-269` |
| Undead bonus | ×1.3 against MONSTER + UNDEAD when the damage source entity is the halfdead | `RaceLegacyCombatEvents.java:350-356`, config `:267` |
| Aura pulse | Every 100 **player** ticks (5 s). The phase is the player's own `tickCount`, so it cannot be scripted | `procedures/race/HalfdeadRaceMechanics.java:26-29`, dispatched from `procedures/race/RaceDelegateDispatcher.java:39` |
| Aura area | AABB ±5 on all three axes. It is a cube, so it reaches 7 blocks along diagonals | `HalfdeadRaceMechanics.java:31` |
| Aura targets | Alive, non-player, MONSTER category or `Enemy`, passing the team/pet filter | `HalfdeadRaceMechanics.java:32-40, 67-69` |
| Aura damage | 2.0 by default (the legacy key `halfdead_heal_on_kill` is used when the new key is left at 2). ×0.2 without line of sight | `SimpleRPGRacesConfiguration.java:134-140, 262-265`, `HalfdeadRaceMechanics.java:43-46, 71-80` |
| Aura damage source | Direct entity = the player, causing entity = null. Result: no player kill credit, no `onMobKilled` heal, no undead bonus, no XP | `init/SimpleracesDamageTypes.java:26-32`, `RaceLegacyCombatEvents.java:291` |
| How the aura looks | Vanilla hurt flash and 0.4 knockback away from the player, then the aura's own 0.25 knockback toward the player. Net result: a red flash and a ~0.4 hop with almost no shove | `HalfdeadRaceMechanics.java:48, 53-63` |
| Aura kill | Heal of 10 % of the victim's max HP (2 % after ×0.2), plus a Death Mark on a neighbour | `HalfdeadRaceMechanics.java:49-51, 82-104` |
| Drain when hit | 15 % chance: 30 % of the incoming damage goes back to the attacker as magic damage, and the halfdead heals drain×10 (then ×0.2) | `RaceLegacyCombatEvents.java:158-168` |
| How the Death Mark looks | HARMFUL, colour 0x550000, no tick logic. Only the vanilla effect swirl shows it, at about 1 particle per 4 ticks | `effect/DeathMarkEffect.java:7-21` |

The following features do not exist in code, so they are not filmed:

- undead ignoring the halfdead
- poison or wither immunity (that belongs to Serpentin, `procedures/RaceLegacyStatusMechanics.java:122-127`)
- any sunlight weakness

The current ponder text claims all three. See the lang proposals at the end of this file.

## Ability keys

There are none. Every halfdead mechanic is passive.

The mod defines a single key mapping, `key.simpleraces.open_select` (M), in `init/SimpleracesModKeyMappings.java:24`. Melee kills use the vanilla `key.attack` through the director's `attack` action.

## Race setup (director, server side, before prep)

1. Call `DeselectProcedure.execute(player, true)`. This is what `/classreset` does (`command/ClassresetCommand.java:20-28`).
2. Call `SelectedHalfdeadProcedure.execute(player)` (`procedures/SelectedHalfdeadProcedure.java:13-32`, also the `RaceSelectionManager.applyRace` case at `network/RaceSelectionManager.java:243`). It selects the race, sets max health to 26, heals to 26, and prints an actionbar line.
3. Set `vars.keepRaceSkin = true` and call `vars.syncPlayerVariables(player)`. The reset clears this flag (`procedures/race/RaceStateCleanup.java:159`), and the skin renders only when `selected && keepRaceSkin` (`mixin/client/AbstractClientPlayerSkinMixin.java:25`).
4. Apply `actor.health` **after** step 2. `halfdead_cons` needs 8.2. Then clear the actionbar.

## Shared filming rules

- **Light the skin.** The skin is dark grey (average RGB 49,49,49). Always put lanterns or soul lanterns near the actor, or a bright sky behind it.
- **Times that keep undead from burning.** At 13000 and 23000, zombies and strays do not burn. `isDay` is false from about 12560 to 23400.
- **Mob spawns.** Every mob is summoned with NBT, so vanilla `finalizeSpawn` is skipped (no random armour, babies or weapons). The NBT `attributes` entry sets movement speed 0, which roots a mob while its AI keeps running: arms stay raised and the head tracks the actor.
- **Clean ground.** `doMobLoot false` keeps the ground free of drops and XP orbs.
- **Scythe timing.** The maledictom_combat scythe class has a wind-up of 11 t, an active phase of 3 t, and an arc of r 3.4 / 230° (`maledictom_combat/.../weapon_classes/scythe.json`). The hit lands about 0.55 s after the `attack` action, and every timing below includes this delay.
- **Check the filming instance's config.** All HP and heart numbers assume the defaults in `config/simpleraces-common.toml`: `halfdead_max_health` 26, `halfdead_heal_multiplier` 0.2, `halfdead_aura_damage` 2, mark ×1.33 / ×0.67, radius 10, 600 t (`SimpleRPGRacesConfiguration.java:260-270`). The deprecated `halfdead_heal_on_kill` key is the aura damage too, and a non-default value there wins while the new key is 2 (`:134-140`). An old config with 3 (the value the current tooltip still quotes) would kill the 6 HP zombies in `halfdead_cons` after two pulses and break the feat's HP tiers.

---

## halfdead_feat: Aura of Decay

**In one line:** a ring of zombies closes in. One aura pulse makes the whole ring flinch on the same frame, and the three weakest drop dead without being touched. Then the halfdead reaps the last weakened survivor.

**Mechanics shown:**

- Aura pulse (`HalfdeadRaceMechanics.java:26-64`), 2 damage (`SimpleRPGRacesConfiguration.java:134-140`), cube ±5 (`:31`).
- Aura-kill Death Mark on a survivor (`:82-104`).
- Scythe finisher with +30 % against undead (`RaceLegacyCombatEvents.java:350-356`) and the +10 % kill heal (`:290-299`).

**Trigger:** hostile mobs inside the ±5 cube at the tick where `tickCount % 100 == 0`, with line of sight to the halfdead (otherwise damage is ×0.2). The phase cannot be set by command.

**Visual proof:**

- All six zombies flash red and hop on the same frame.
- The three 2 HP zombies fall although nothing touched them.
- Afterwards, a maroon Death Mark swirl appears on a survivor.

**Location and set:**

- Biome: swamp or mangrove_swamp (`/locate biome minecraft:swamp`), on a dry, flat 17×17 patch.
- Time and weather: dusk (13000), clear, with the sky glowing behind the ring.
- Lighting: four mangrove fence posts with soul lanterns at (±8, ±8) give cyan fill on the grey skin.
- Grass inside the ring is cleared in prep, so feet and falling bodies read clearly.

**Actor:** halfdead, 26 HP, `simplyswords:netherite_scythe`, no armour, at (0,0,0), yaw 180.

**Mobs (prep):** six zombies on a square ring at max-norm 6, which is outside the aura cube:

| Tag | Position | HP | Role |
| --- | --- | --- | --- |
| `victim` | (0,−6), N | 6 | survives one or two pulses (worst case with marks: 0.68 HP left) |
| `withered` | (6,−3) NE, (0,6) S, (−6,−3) NW | 2 | dies at the first pulse |
| `strong` | (6,3) SE, (−6,3) SW | 20 | survives everything |

All six are rooted and carry the `horde` tag.

**Timeline (game time; output time is the same until 7.2):**

| Game | Event |
| --- | --- |
| 0.6 | Horde released (speed 0.23) and walks in |
| ~1.1 | All six cross into the aura cube |
| 1.7 / 1.9 / 2.1 | Root every zombie already within 3.9 blocks |
| 2.3 | Root the rest. The ring rests at ~3.4–3.9 blocks, outside zombie reach (~1.4) |
| 1.15–6.15 | **Exactly one aura pulse lands somewhere in this window** |
| 2.6 / 4.2 | Halfdead slowly scans left and right (yaw 150, then 210) |
| 6.0 | Looks at the victim |
| 6.6 | Steps in (0.3 s, about 1.2 blocks) |
| 6.95 | Scythe swing. Hit at about 7.5 game = 7.8 output |

**Shot list (output time):**

| Out | Camera | On screen |
| --- | --- | --- |
| 0.0–1.4 | Crane 7.5 m above the NE side, fov 58, descending (inSine) | Halfdead centred, the six zombies at the edges starting to move |
| 1.4–6.2 | One continuous linear orbit NE → E → SE, r ≈ 6, h 3.6 → 3.0, fov 50 → 48, looking at the actor | Horde walks in and freezes in a ring. The pulse fires and the withered fall |
| 6.2–7.4 | Swings behind the actor's right shoulder (outSine) | Halfdead turns to the victim |
| 7.4–8.4 | Over-the-shoulder push-in, fov 44 → 42 | Step and scythe sweep, in slow motion |
| 8.4–9.6 | Settles, fov 40 | Victim folds. A surviving zombie gets the maroon swirl |

**Stops:**

| # | Out | On screen | Title |
| --- | --- | --- | --- |
| 0 | 1.0 | The horde starts to close in. This is before any pulse is possible | *Aura of Decay* |
| 1 | 3.7 (placeholder) | **Set after the take** to the first frame where the ring flashes and hops together, + 0.25 s, so the withered are mid-collapse | *Withering Pulse* |
| 2 | 8.2 | Scythe connects; the victim flashes and folds | *Reaper's Harvest* |

**Slow motion:** 0.5× from output 7.2 to 8.6 (game 7.2 to 7.9), around the scythe hit only. There is no slow motion on the pulse because its time is unknown. tickRate is 10.

**Focus:**

- stop 0: the actor (+1.0)
- stop 1: the actor's feet (+0.1), as the centre of the aura
- stop 2: `tag:victim` (+1.0)

**Risks:**

- **Pulse lands too early.** The phase is random on every take. If the pulse lands in game 1.09–1.15, only the N and S zombies are inside the cube. The NE and NW withered then die at the next pulse (~6.1), which is still on camera but loses the "all at once" beat. Re-shoot.
- **Rooting fails.** Check that the `attributes` NBT (1.21.1 format: `attributes:[{id,base}]`) actually roots the zombies. The fallback is `execute as @e[tag=horde] run attribute @s minecraft:generic.movement_speed base set 0` in prep. If rooting fails, the zombies reach the actor at about game 2.6, causing a hurt flash and possibly a drain proc.
- **maledictom mob AI** (wind-up attacks, circling) may reach further than vanilla. The ring stops at 3.4 blocks or more.
- **Scythe classification.** The scythe class and its arc come from maledictom data. Simply Swords can roll a `scythe_execute` implicit (`SimplySwords/.../api/WeaponImplicitRegistry.java:87`), which only makes the finishing kill more certain.
- **Mob rebalance mods** (for example health scaling on join) can change the 2 HP and 6 HP values. Verify with `/data get entity @e[tag=withered,limit=1] Health` in a `--preview` run.
- **Entity-based camera rig.** If the director's camera is a LivingEntity, it can take the aura or the Death Mark.

---

## halfdead_pros: Death Mark

**In one line:** killing one zombie brands a stray six blocks behind it with the Death Mark (dark maroon swirls). The halfdead sprints over and drops the stray with a single sweep.

**Mechanics shown:**

- `onMobKilled` → Death Mark on the first nearby candidate, 600 t (`RaceLegacyCombatEvents.java:290-320`; radius 10, duration 600 from `SimpleRPGRacesConfiguration.java:266, 270`).
- The marked target takes ×1.33 (`:347-349`), stacking with the undead ×1.3 (`:350-356`).
- The particle colour comes from `DeathMarkEffect.java:9`.

**Trigger:** a kill credited to the halfdead (the source entity is the player). The candidate must be alive, not a player, and within the victim's bounding box inflated by 10.

**Visual proof:**

- The zombie dies.
- Maroon swirls start on the stray (about 5 per second, readable against white snow).
- The one-hit kill on a 12 HP stray (≈ 9 × 1.3 × 1.33 = 15.6 damage) shows the extra damage.

**Location and set:**

- Biome: snowy_slopes (`/locate biome minecraft:snowy_slopes`), on a flat snow ledge about 4×13 blocks running north, with no powder snow on the path.
- Time and weather: blue-hour dawn (23000), clear. Undead do not burn.
- Lighting: two spruce posts with lanterns, west of the actor at (−2,−1) and beside the stray at (−2,−8). From the east-side camera they act as a rim light.

**Actor:** halfdead, 26 HP, netherite scythe, (0,0,0), yaw 180.

**Mobs:**

| Tag | Mob | Position | HP | Notes |
| --- | --- | --- | --- | --- |
| `first` | zombie | (0,−3) | 6 | rooted |
| `marked` | stray | (0,−9) | 12 | rooted, `HandItems:[{},{}]` (no bow) |

The stray is 6 blocks from the zombie and 9 from the actor, so it is outside the aura cube. It must be the only living non-player entity within 10 blocks of the zombie.

**Timeline (game):**

| Game | Event |
| --- | --- |
| 0.5 | Small step forward |
| 1.0 | Scythe swing on `first` (hit ~1.55): kill, then the mark goes to the stray |
| 2.6 | Looks at the stray |
| 3.2–4.25 | Sprints about 5.5 blocks |
| 4.35 | Scythe swing on the stray (hit ~4.9): kill |

**Shot list (output time):**

| Out | Camera | On screen |
| --- | --- | --- |
| 0.0–1.8 | Side two-shot from the east at 3.4 m, low, fov 46 → 44 | Halfdead (left) faces the zombie (right) |
| 1.8–4.3 | Slow push and rack toward the stray, telephoto fov 36 | Zombie falls in the foreground and swirls start on the stray (slow motion) |
| 4.3–7.0 | Camera tracks north beside the path | Halfdead enters from frame-left at a sprint and sweeps |
| 7.0–9.0 | Settles three blocks from the halfdead, fov 42 | Stray collapses. The halfdead stands over it |

**Stops:**

| # | Out (game) | On screen | Title |
| --- | --- | --- | --- |
| 0 | 2.1 (1.70) | The zombie is struck and starts to fall | *Kill to Mark* |
| 1 | 4.1 (3.00) | The stray, centred, with maroon swirls accumulated over about 1.4 s of game time | *Marked for Death* |
| 2 | 7.3 (5.08) | The single sweep lands; the stray flashes and folds | *Swift Execution* |

**Slow motion:**

- 0.5× at output 1.3–2.5 (the first kill)
- 0.5× at output 3.1–4.3 (swirls building)
- 0.4× at output 5.6–7.4 (the second kill)

tickRate is 10.

**Focus:**

- stop 0: `tag:first` (+1.0)
- stop 1: `tag:marked` (+1.2)
- stop 2: `tag:marked` (+1.0)

**Risks:**

- **The mark goes to the wrong entity.** The mark goes to `findFirst()` of an unsorted entity list. Any other living non-player entity (an armor stand, a pet, an entity-based camera) could take it instead.
- **The particles are sparse.** If they read poorly, hold stop 1 later (4.3) or add the `cool` grade lift. Do not fake particles.
- **The stray survives the sweep.** Scythe damage depends on Simply Swords/maledictom tuning. If the stray survives, lower its Health to 10.
- **A sprint opener changes the attack.** The `move` ends 0.1 s before the swing, which cancels sprint. Check that maledictom does not trigger its sprint opener.
- **Powder snow or a slope** puts the stray at the wrong height. `~` summons use the actor's y.

---

## halfdead_cons: Withered Flesh (HUD clip)

**In one line:** with the HUD on, a Healing II potion barely moves the 13-heart bar (+0.5 heart shown). One zombie kill gives +1 heart, and a triple sweep gives +3 hearts.

**Mechanics shown:**

- ×0.2 on every heal event (`RaceLegacyCombatEvents.java:242-248`).
- Kill heal of +10 % of the victim's max HP via `setHealth`, which is not reduced (`:299, 503-508`).
- Max health 26 (`SelectedHalfdeadProcedure.java:20-25`).

**Trigger:** any `LivingHealEvent` on the halfdead (the potion), and kills credited to the halfdead.

**Visual proof (HUD hearts):** the HUD shows `ceil(health)` in half hearts.

| Event | Health | Hearts shown |
| --- | --- | --- |
| Start | 8.2 | 4.5 |
| After drinking Healing II (8 × 0.2 = 1.6) | 9.8 | 5 (a normal player would gain 4 hearts) |
| After the lone zombie kill (+2) | 11.8 | 6 |
| After the triple kill (+6) | 17.8 | 9 |

**Location and set:**

- Biome: an old_growth_spruce_taiga clearing (`/locate biome minecraft:old_growth_spruce_taiga`).
- Time and weather: dusk (13000), clear.
- A tiny graveyard: mossy wall "headstones" east of the actor (behind the trio) and one cobblestone wall to the NW.
- Lighting: two lantern posts at (−5,1) and (−1,3), placed so the camera never clips them.

**Actor:**

- halfdead with **health 8.2**
- netherite scythe in the main hand
- **Strong Healing potion in the off hand**, so no hotbar switch is needed. Changing slots prints the item's name above the hotbar, which is text.
- `naturalRegeneration false` and XP set to 0 in prep

**Mobs:** four zombies with 6 HP, rooted, AI on:

| Tag | Position |
| --- | --- |
| `lone` | 3 blocks west (−3,0) |
| `trio` | NE (2,−2), E (3,0), SE (2,2), each 2.8–3.0 blocks away |

The 230° arc facing west leaves the 25–155° sector uncovered, so the first sweep cannot reach the trio. The east sweep catches all three. Every zombie stays more than 2.6 blocks away and cannot hit the actor.

**Timeline (game; output is the same until 6.1):**

| Game | Event |
| --- | --- |
| 0.3–2.05 | Drinks from the off hand. The heal lands at ~1.9 |
| 2.6 | Turns west |
| 3.3 | Swing (hit ~3.85): `lone` dies and the mark jumps to a trio zombie |
| 4.8 | Turns east |
| 5.8 | Swing (hit ~6.35): all three trio zombies die |

**Shot list (output time).** The subject is kept in the upper three-quarters of the frame because the HUD fills the bottom.

| Out | Camera | On screen |
| --- | --- | --- |
| 0.0–2.2 | Front-left medium shot at 3.8 m, fov 44 → 42 | The halfdead drinks; hearts go 4.5 → 5 |
| 2.2–4.6 | Drifts north into a profile two-shot with `lone` | Turn and kill; hearts 5 → 6 |
| 4.6–5.6 | Swings to behind the left shoulder, looking east (inOutCubic) | Turn to the trio |
| 5.6–9.0 | Over-the-shoulder at 3 m, graves in the background | Triple sweep (slow motion); hearts 6 → 9 |

**Stops:**

| # | Out | On screen | Title |
| --- | --- | --- | --- |
| 0 | 2.4 | Potion finished; only half a heart was added | *Withered Flesh* |
| 1 | 4.4 | `lone` is folding; +1 heart | *Life From Death* |
| 2 | 7.2 | All three trio zombies falling; the hearts jump to 9 | *Kill to Survive* |

**Slow motion:** 0.5× at output 6.1–7.7 (game 6.1–6.9). tickRate is 10. Warm-up is 3 s so the item-name popup and the actionbar have faded.

**Focus:**

- stop 0: the actor (+1.2)
- stop 1: `tag:lone` (+0.6)
- stop 2: the actor (+1.2)

**Risks:**

- **Health set too early.** The director must set `actor.health` after the race procedure, which sets 26. Verify that ceil(health) is 9 before the drink and 10 after. A 0.1 drift can show +1 heart instead of +0.5.
- **The scythe takes the use input.** If the main-hand scythe consumes right-click (for example a maledictom guard or parry), the off-hand potion is never drunk. The fallback is `/effect give @s minecraft:instant_health 1 1` at game 1.9. It is less visual but numerically identical.
- **Aura pulses** hit the rooted zombies at an unknown time (flash and hop). That is honest background noise. HP 6 survives two pulses even when marked (6 − 2 − 2.66).
- **The actor gets hit.** A zombie hit or a drain proc changes the hearts. Keep every zombie at 2.6 blocks or more, and re-shoot if hit.
- **HUD clutter.** Use GUI scale 4 at 2560×1440. Turn off the diorama minimap, the maledictom stamina gauge, AppleSkin overlays and the ShoulderSurfing crosshair. The `neutral` grade keeps the hearts true red.

---

## Lang proposals (do not apply blindly; the current strings are in `src/main/resources/assets/simpleraces/lang/{en_us,ru_ru}.json` at the same line numbers in both files)

### Ponder steps (lines 738-755)

| Key | Current EN | Proposed EN | Proposed RU | Why |
| --- | --- | --- | --- | --- |
| `ponder.halfdead_feat.0.title` | Necrotic Aura | Aura of Decay | Аура распада | Match the ability name and the clip |
| `ponder.halfdead_feat.0.desc` | A pulsing ring of decay radiates around the Halfdead. | Every 5 s the aura strikes all hostile mobs within 5 blocks. | Каждые 5 с аура бьёт всех враждебных мобов в радиусе 5 блоков. | The aura has no visual ring. It pulses every 100 ticks in a ±5 box (HalfdeadRaceMechanics.java:27, 31) |
| `ponder.halfdead_feat.1.title` | Wither Drain | Withering Pulse | Волна увядания | It is a pulse, not a drain |
| `ponder.halfdead_feat.1.desc` | All nearby enemies suffer steady necrotic damage. | 2 damage per pulse (20% through walls) — the weak drop dead. | 2 урона за импульс (сквозь стены — 20%): слабые падают замертво. | Exact numbers (config :134-140; ×0.2, lines 44-46); matches stop 1 |
| `ponder.halfdead_feat.2.title` | Dark Sustain | Reaper's Harvest | Жатва жнеца | Stop 2 is a scythe finisher |
| `ponder.halfdead_feat.2.desc` | Drained vitality flows back to restore your health. | Finishing blows restore 10% of the foe's max HP; +30% vs undead. | Добивание возвращает 10% макс. здоровья врага; +30% урона по нежити. | The aura does not lifesteal. The kill heal is in RaceLegacyCombatEvents.java:299 and the undead bonus in :350-356 |
| `ponder.halfdead_pros.0.title` | Kin to the Undead | Kill to Mark | Убей — и пометь | No code makes undead ignore the halfdead |
| `ponder.halfdead_pros.0.desc` | Common undead like zombies and skeletons ignore you. | A kill brands a foe within 10 blocks with the Death Mark for 30 s. | Убийство вешает Метку смерти на врага в 10 блоках на 30 секунд. | Real mechanic: RaceLegacyCombatEvents.java:301-320 |
| `ponder.halfdead_pros.1.title` | 13 Hearts Vitality | Marked for Death | Обречённый | Stop 1 shows the marked stray |
| `ponder.halfdead_pros.1.desc` | Massive base health pool plus immunity to poison. | The marked foe takes 33% more damage and deals 33% less. | Помеченный враг получает на 33% больше урона и наносит на 33% меньше. | Poison immunity belongs to Serpentin (RaceLegacyStatusMechanics.java:122-127). Mark values: :344-349 |
| `ponder.halfdead_pros.2.title` | Crypt Walker | Swift Execution | Быстрая расправа | Matches stop 2 |
| `ponder.halfdead_pros.2.desc` | Explore dark dungeons freely amidst undead hordes. | Finish the marked foe — each new kill passes the mark on. | Добейте помеченного — каждое убийство передаёт метку дальше. | Describes the actual chain |
| `ponder.halfdead_cons.0.title` | No Natural Regen | Withered Flesh | Увядшая плоть | All healing is cut, not only natural regen |
| `ponder.halfdead_cons.0.desc` | Full hunger does not heal you — sustain via your aura. | Potions, food and regen heal only 20% — Healing II gives under 1 heart. | Зелья, еда и реген лечат лишь на 20% — Исцеление II даёт меньше сердца. | ×0.2 on every heal (:242-248). Regen still works at 20% |
| `ponder.halfdead_cons.1.title` | Sunlight Drain | Life From Death | Жизнь из смерти | There is no sunlight mechanic |
| `ponder.halfdead_cons.1.desc` | Harsh daylight and holy effects weaken your body. | A kill restores 10% of the victim's max HP — no healing penalty. | Убийство возвращает 10% макс. здоровья жертвы — без штрафа к лечению. | setHealth bypasses the ×0.2 (:503-508) |
| `ponder.halfdead_cons.2.title` | Combat Healing | Kill to Survive | Убивай, чтобы жить | Matches stop 2 |
| `ponder.halfdead_cons.2.desc` | Stay engaged with enemies to fuel your necrotic drain. | Three zombies, three hearts: only kills keep you standing. | Три зомби — три сердца: на ногах держат только убийства. | The aura gives no meaningful sustain (2%); kills do |

### Ability cards (lines 515-518)

| Key | Proposed EN | Proposed RU | Why |
| --- | --- | --- | --- |
| `ability.halfdead.mark.summary` | A kill brands one nearby foe with Death Mark: it deals 33% less and takes 33% more damage. | Убийство вешает Метку смерти на одного врага рядом: он бьёт на 33% слабее и получает +33% урона. | Only one foe is marked (`findFirst`). The EN text says "foes" |
| `ability.halfdead.noregen.summary` | All healing — potions, food, regen — works at 20%; kills are your real cure. | Любое лечение — зелья, еда, реген — работает лишь на 20%; лучшее лекарство — убийства. | "restore only 20% HP" reads as "heal to 20%". The real rule is a ×0.2 multiplier |

`ability.halfdead.devour.*` (lines 513-514) is accurate and needs no change.

### Legacy race-select tooltips (lines 110-111)

**`halfdead_select.tooltip_dwarves_are_stout_skilled_craft.extended`**

- Proposed EN: `- Vast §a13 hearts§r endure\n- Healing diminished by §c80%§r\n- Slay to reclaim §e10%§r of foe's max life\n- §cMiasma wounds§r hostiles with §e2§r damage every §e5 seconds§r in §b5-block§r radius`
- Proposed RU: `- Огромный запас здоровья (§a13 сердец§r)\n- Лечение ослаблено на §c80%§r\n- Убийство врага восстанавливает §e10%§r его максимального здоровья\n- Зловоние наносит §e2§r урона врагам в радиусе §b5 блоков§r каждые §e5 секунд§r`
- Why: the code gives 26 HP = 13 hearts and 2 aura damage. The aura damage type has no magic tag (`data/simpleraces/damage_type/halfdead_aura.json`).

**`halfdead_select.tooltip_passive_mine_faster_in_dark.extended`**

- Proposed EN: `- §e30%§r more fury against undead\n- A kill marks a foe within §b10 blocks§r with §4Death Mark§r for §e30 seconds§r:\n- Marked suffer §c33%§r extra harm\n- Marked deal §c33%§r less`
- Proposed RU: `- Наносит нежити на §e30%§r больше урона\n- Убийство моба накладывает §4метку смерти§r на врага в радиусе §b10 блоков§r на §e30 секунд§r:\n* Моб с меткой получает на §c33%§r больше урона\n* Моб с меткой наносит на §c33%§r меньше урона`
- Why: the code marks the first entity found, not the nearest (RaceLegacyCombatEvents.java:303-312). The alternative is to sort candidates by distance in code and keep "nearest".
