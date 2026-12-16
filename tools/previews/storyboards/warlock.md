# Warlock: preview storyboards

These are drafts for the Preview Director (`tools/previews/SCENE_FORMAT.md`). The scene files are:

- `scenes/warlock_feat.json`
- `scenes/warlock_pros.json`
- `scenes/warlock_cons.json`

Every scene uses the placeholder anchor `[0, 64, 0]`, and every other position is relative to it. The actor stands on the anchor facing north (yaw 180, toward −Z), so x+ is east. All times are in seconds. "Game" is game time from the start of recording, and "out" is video time.

All paths below are relative to `src/main/java/net/simpleraces/` unless they say otherwise.

## The race in code (shared facts)

| Fact | Value | Source |
| --- | --- | --- |
| Max health | 16 (8 hearts) | `procedures/SelectedWarlockProcedure.java:26-28`, `procedures/AttributeDeathFixProcedure.java:150` |
| Counting kills | The killer is `findResponsiblePlayer(source.getEntity())`, the root owner of projectiles and summons. The victim must be a Player or in the MONSTER category, and must not be the warlock's own pet or summon. Nothing is counted at 6 souls | `procedures/race/WarlockRaceMechanics.java:127-152, 440-442`, `procedures/race/RaceTargetingHelper.java:76-80` |
| Souls | 6 kills = 1 soul, up to 6 | `WarlockRaceMechanics.java:52-53, 137-140` |
| Soul lifetime | With 1 to 5 souls, the whole stack expires 66 s (1320 t) after the last soul gained, all at once | `:54, 100-104, 142` |
| Sixth soul | Harvest deadline = now + 333 t (16.65 s), WITHER_SPAWN sound, and **35 SOUL_FIRE_FLAME particles around the warlock's chest**. This is the only soul event visible in the world | `:143-148` |
| Passive attributes | +20 % blood and +20 % eldritch spell power. Per soul: +6.66 % max mana, +6.66 % mana regen, +3.666 % cast speed. −3.33 % spell power per **missing** soul. All are ADD_MULTIPLIED_TOTAL | `:319-339, 444-449` |
| Harvest ready | `souls == 6 && now < deadline` | `:313-317` |
| Empowered cast | On `SpellOnCastEvent` while ready: souls are consumed and the cast is protected. One tick later, mana is restored to its pre-cast value, the spell's cooldown is removed, SOUL_ESCAPE plays, and the actionbar shows `harvest_success` | `:172-214` |
| Mana and cooldown bypass | The ISS `canBeCastedBy` mana and cooldown checks are redirected while ready, and `onCast` is wrapped in a begin/end capture | `mixin/IronsSpellHarvestMixin.java:26-56` |
| Cannot be interrupted | Incoming damage cannot break a protected cast | `WarlockRaceMechanics.java:164-170, 251-258` |
| Harvest damage | ×(1.20 / 0.8002) = ×1.4996, which compensates the 0-soul penalty that already applies. Then the **same amount** is applied once to every other living entity within 2.0 of the primary target's bounding box | `:216-249` |
| Other damage rules | ×0.934 to non-undead. Magic-sword melee gets +3.66 % per soul | `:299-311` |
| Failed Harvest | When the deadline passes at 6 souls: souls are lost, a 333 t penalty starts, mana ×0.34, **Weakness I + Slowness I** for 333 t (visible particles), and the actionbar shows `harvest_failed` | `:105-107, 356-365` |
| Penalty attributes | Mana regen −66.6 %, spell power −33.3 %, cast speed −33.3 % | `:334-338` |
| Holy bane | Holy damage taken ×1.333, but the check comes after `if (caster == null) return;`, so it applies **only when a player cast the holy spell** | `:219-225` |
| Death | Souls and kill progress reset | `:154-162` |
| HUD | The soul bar frame is always drawn. With 1–5 souls it shows one segment per soul, with a shared lifetime fill. At 6 souls it shows a static layer plus the **text** `harvest_ready`, and a full-screen `warlock_runes` animation plays. Nothing is drawn when the GUI is hidden | `client/renderer/OverlayRenderer.java:38, 48-50, 89-90, 321-322, 420-467` |
| Status icons | SOUL_POWER (amplifier souls−1) and MISSING_SOULS: infinite, no particles, icon shown | `procedures/race/RaceStatusEffectHandler.java:37-41, 59-60` |

### Iron's Spells facts used

These come from the jar `irons_spellbooks 1.21.1-3.16.2` (`build.gradle:144-145`).

- **`/cast <casters> <spell> [level]`.** For a player this calls `attemptInitiateCast(..., CastSource.COMMAND, ...)`. COMMAND casts use no mana and set no cooldown, but `castSpell` still posts `SpellOnCastEvent`, so the Harvest runs normally.
- **Casting requirements.** `canBeCastedBy` blocks eldritch spells that have not been learned, and can block casting in adventure mode. The scenes therefore use prep `/learnSpell learn irons_spellbooks:eldritch_blast` and `gamemode survival`.
- **`eldritch_blast`:**
  - base power 15, +0 per level, 15 s cooldown
  - instant raycast, range 30, hits only the **first** entity
  - purple beam visual
  - damage = spell power = base × `SPELL_POWER` × eldritch power × config multiplier
- **`blood_slash`:**
  - base 10, +1 per level, 10 s cooldown, instant
  - fires a crescent from the eyes along the look direction at 1 block per tick
  - radius grows from 0.6 to 3.0
  - passes through creatures and stops on blocks
- **`blood_staff`:**
  - +5 % spell power, +15 % blood spell power, +10 % summon damage (ADD_MULTIPLIED_BASE), 7 attack damage
  - Better Combat parent `bettercombat:mace`, which maledictom maps to its `mace` class (wind-up 9 t). This is not used here because every kill is a spell.

### Damage numbers the scenes rely on (blood staff in hand, level 1)

| Cast | Calculation | Damage | Result on a full-health zombie (20 HP) |
| --- | --- | --- | --- |
| Normal Eldritch Blast at 6 souls | 15 × 1.05 × 1.2 | 18.9 | Survives |
| **Empowered** Eldritch Blast | 15 × 1.05 × 0.8002 × 1.2 × 1.4996 | **22.7**, and the same again on each neighbour | Dies |
| After a failed Harvest | 15 × 1.05 × 0.8002 × 0.667 × 1.2 | **10.1** | Survives at half health |

## Ability keys

The race has no key of its own. `init/SimpleracesModKeyMappings.java:24` defines only `key.simpleraces.open_select` (M).

Spells go through Iron's Spells inputs:

- `key.irons_spellbooks.spellbook_cast` (cast selected, V)
- `key.irons_spellbooks.spell_wheel` (R) and `key.irons_spellbooks.spell_wheel_toggle`
- `key.irons_spellbooks.spell_quick_cast_1` … `_15`
- `key.irons_spellbooks.spell_bar_modifier`
- `key.use` on a scroll
- melee: `key.attack`

The scenes use the `/cast` command (a `cmd` action) instead of keys. It needs no spellbook or scroll and gives frame-exact timing, while still triggering the Harvest through `SpellOnCastEvent`.

## Race setup (director, server side, before prep)

1. Run `/classreset`, which calls `DeselectProcedure.execute(player, true)` (`command/ClassresetCommand.java:20-28`).
2. Run `/selectwarlock` (`command/SelectWarlockCommand.java:16-23`). It calls `SelectedWarlockProcedure.execute`, which selects the race, sets max health to 16, heals to 16, and refreshes attributes (`procedures/SelectedWarlockProcedure.java:15-32`; the menu path is the same `RaceSelectionManager.java:249`). It prints an actionbar line and command feedback, so feedback should be off.
3. Set `keepRaceSkin = true` and sync. The reset clears it (`procedures/race/RaceStateCleanup.java:159`), and the skin needs it (`mixin/client/AbstractClientPlayerSkinMixin.java:25`).
4. The race state must start at **0 souls and 0 progress**. A fresh `/classreset` guarantees this through `WarlockRaceMechanics.clear` (`:341-354`). The prep kills then set an exact count.

## Shared filming rules

- **Exact soul counts.** Prep makes player-credited kills with silverfish and `damage … by @a[tag=sr_actor,limit=1]`:
  - Markers at 5 to 7 different spots keep at most 5 silverfish per spot, so entity cramming never steals a kill.
  - `doMobLoot false` stops XP orbs.
  - The kills happen before the warm-up, so their poof particles are long gone when recording starts.
- **Light the skin.** The skin is near black (average RGB 13,7,9) with red accents, so it needs a bright background or lanterns.
- **No HUD at six souls.** `hud: true` is never used while the warlock has 6 souls, because the soul bar would show the `harvest_ready` text and the runes animation.

---

## warlock_feat: Grand Harvest

**In one line:** a blood-slash kill becomes the sixth soul and a cyan soul-fire flare bursts around the warlock. The next spell, a single-target Eldritch Blast, hits one zombie, and its echo drops the whole pack at once.

**Mechanics shown:**

- The sixth soul and its flare (`WarlockRaceMechanics.java:137-148`).
- The empowered cast (`:172-214`, `IronsSpellHarvestMixin.java:26-56`).
- ×1.4996 damage plus the 2-block echo (`:216-249`).
- +20 % eldritch power (`:329`).

**Trigger:** the 36th player-credited enemy kill, then any spell cast within 333 t.

**Visual proof:**

- Beat 1: the burst of 35 cyan soul-fire flames on the warlock.
- Beat 2: a single beam, yet four zombies flash on the same tick and fall. Eldritch Blast alone can only hit one target.
- These are full-health zombies, which a normal cast (18.9) would not one-shot.

**Location and set:**

- Biome: badlands or eroded_badlands (`/locate biome minecraft:badlands`), on a flat red-sand floor about 12×10, with mesas behind the pack.
- Time and weather: 12700 (the sun just set, the sky still orange, zombies do not burn), clear.
- The dark warlock reads against the bright sky. Keep the camera low.

**Actor:** warlock, 16 HP, `irons_spellbooks:blood_staff`, at (0,0,0), yaw 180, pitch 12 (aimed at the `last` zombie's torso).

**Prep:**

- `/learnSpell learn irons_spellbooks:eldritch_blast`
- 35 fodder kills, leaving 5 souls and 5/6 progress

**Mobs (all rooted):**

| Tag | Position | HP |
| --- | --- | --- |
| `last` | (0,−3) | 1 |
| `pack` | 2×2 at (6..7, −2..−3), 1 block apart | 20 |
| `primary` | (6,−2), the pack zombie nearest the actor | 20 |

The pack is about 69° off the slash line, so the crescent (r ≤ 3, aimed 12° down, hits the ground about 7.5 blocks out) cannot touch it.

**Timeline (game):**

| Game | Event |
| --- | --- |
| 0.9 | `/cast @s irons_spellbooks:blood_slash 1`. Kills `last` at ~1.0 → 6th soul → flare |
| 1.8 | Turns to `tag:primary` (0.7 s) |
| 2.7 | `/cast @s irons_spellbooks:eldritch_blast 1`. Empowered: 22.7 on `primary` and 22.7 echoed on the other three |

**Shot list (output time):**

| Out | Camera | On screen |
| --- | --- | --- |
| 0.0–1.2 | Low side two-shot from the west at 3.9 m, fov 46 → 42 | Warlock (right) facing `last` (left). The red crescent kills it |
| 1.2–2.3 | Slow push onto the warlock | The cyan flare engulfs him (slow motion 0.4×) |
| 2.3–3.4 | Same spot, re-aimed over the left shoulder | Warlock turns toward the pack 7 blocks away |
| 3.4–6.4 | Bullet-time arc from over the shoulder to the beam's south side (linear) | Beam, four simultaneous hurt flashes, pack collapsing (0.3×) |
| 6.4–8.6 | Settles on the warlock, fov 42 | Fallen pack behind him |

**Stops:**

| # | Out (game) | On screen | Title |
| --- | --- | --- | --- |
| 0 | 1.8 (1.20) | The flare at its fullest around the warlock | *The Sixth Soul* |
| 1 | 4.2 (2.74) | The beam drawn to `primary`, the whole pack flashing red | *Empowered Cast* |
| 2 | 6.2 (3.34) | All four lying down mid-death | *Harvest Echo* |

**Slow motion:**

- 0.4× at output 0.8–2.3 (the flare)
- 0.3× at output 3.4–6.4 (the blast)
- 0.6× until 8.6

tickRate is 5, because the 0.3× segment requires it.

**Focus:**

- stop 0: the actor (+1.0)
- stop 1: `tag:primary` (+1.0)
- stop 2: the position (6.5, 0.4, −2.5), the pack centre. A fixed position is used because the bodies are removed 1 s after death.

**Risks:**

- **Kill count is off.** If the soul count is wrong (fodder not credited, a mob rebalance, or leftover progress), the flare fires at the wrong time or never. Check the soul bar once in a `--preview` run with the HUD on.
- **Damage tuning changed.** If ISS `power_multiplier` or mob spell resistance were changed in the pack config, 22.7 may no longer kill. In that case lower the pack HP (`Health:18.0f`); 18.9 must still be enough to survive a normal cast, so do not go below 19 if a comparison take is planned.
- **The raycast hits the wrong zombie.** `look lookAt` aims at the entity. Keep `primary` the nearest and in clear line of fire.
- **The echo misses a zombie.** The echo uses the team filter (`RaceTargetingHelper.canApplyNegativeRaceEffect`). No teams should be set on the mobs.
- **The skin reads too dark.** If the warlock is too dark against the terracotta, move the camera lower so the sky sits behind him.

---

## warlock_pros: Soul Harvester (HUD clip)

**In one line:** the soul bar is on the HUD. Two waves of six skeletons are wiped by blood slashes, each wave adding one soul (2 → 3 → 4 segments), and every new soul refills the whole bar's timer.

**Mechanics shown:**

- 6 kills = 1 soul (`WarlockRaceMechanics.java:137-142`).
- The lifetime refresh of the stack (`:142`, drawn at `OverlayRenderer.java:449-466`).
- Per-soul attribute growth (`:330-333`), visible as ISS max mana rising.
- Blood power +20 % (`:328`).

**Trigger:** every 6 enemy kills credited to the warlock.

**Visual proof:**

- The HUD soul bar is the **only** in-game sign of 1–5 souls. Its segments and their shared drain bar are language-neutral.
- The ISS mana number (113/113 → max 120 → 126) supports the "+6.66 % max mana" text.

**Location and set:**

- Biome: soul_sand_valley (`/locate biome minecraft:soul_sand_valley`), dimension `minecraft:the_nether`, on a flat soul-soil floor about 10×10 with basalt pillars and blue fog.
- White skeletons read against the dark floor, and the red slashes against the blue.
- Fallback: a dark_forest at night (18000) with zombies.

**Actor:** warlock, 16 HP, blood staff, yaw 180, pitch 10.

**Prep:**

- 12 fodder kills: exactly 2 souls, 0 progress.
- XP reset to 0, so no level number appears.
- **Warm-up 30 s**, so the two segments drain to about 55 % before recording and the refill is visible. Souls expire 66 s after the last gain.

**Mobs:** two rooted waves of six bow-less skeletons with 1 HP each:

| Tag | Positions | Area |
| --- | --- | --- |
| `wave1` | x −1..1, z −3..−4 | north |
| `wave2` | x 3..4, z −1..1 | east, outside the first slash's crescent |

**Timeline (game):**

| Game | Event |
| --- | --- |
| 1.8 | `/cast @s irons_spellbooks:blood_slash 3` north. Six kills at ~1.95 → 3 souls |
| 3.4 | Turns east (yaw −90) |
| 4.6 | Second slash. Six kills at ~4.75 → 4 souls |

**Shot list (output time).** Subjects stay in the upper three-quarters of the frame.

| Out | Camera | On screen |
| --- | --- | --- |
| 0.0–2.0 | Side two-shot from the west at 3.7 m, fov 48 → 46 | Warlock (right), wave 1 (left), bar showing 2 half-drained segments |
| 2.0–3.4 | Holds | Crescent rips through wave 1 (0.5×); bar jumps to 3 segments, all full |
| 3.4–4.6 | Swings north to frame the east wave | Warlock turns |
| 4.6–6.2 | Two-shot from the north | Second slash (0.5×); 4 segments |
| 6.2–8.4 | Push-in on the warlock, fov 42 | Bar at 4/6 |

**Stops:**

| # | Out (game) | On screen | Title |
| --- | --- | --- | --- |
| 0 | 1.3 (1.30) | Six foes waiting, bar at 2 segments | *Soul Harvest* |
| 1 | 2.9 (2.25) | Wave 1 collapsing, 3rd segment lit, bar refilled | *A Soul Bound* |
| 2 | 6.6 (5.10) | Wave 2 collapsing, 4th segment | *Blood Pact* |

**Slow motion:** 0.5× at output 1.6–3.2 and 5.2–6.8. tickRate is 10.

**Focus:**

- stop 0: the actor (+1.0)
- stop 1: the position (0, 0.5, −3.5), the centre of wave 1
- stop 2: the position (3.5, 0.5, 0), the centre of wave 2

**Risks:**

- **HUD hygiene.** Use GUI scale 4 at 2560×1440 (the bar is about 206 px wide in 720p and about 23 px on the 144×81 card). Turn off the diorama minimap, the maledictom stamina gauge, AppleSkin overlays and the ShoulderSurfing crosshair. The actionbar is cleared at t −0.2.
- **Six souls would show text.** If prep accidentally reaches 6 souls, the bar prints text. Check the count in a preview run.
- **The slash misses or over-reaches.** The crescent's growth rate is read from bytecode (radius 0.6 → 3). If wave 1's outer skeletons (x = ±1) survive, pull them in to x = ±0.6; decimal `~` offsets are allowed. If wave 2 is clipped by the first slash, move it to x 4..5.
- **Bad spawn spot.** Nether terrain varies. Pick a flat spot with at least 3 blocks of headroom, and make sure no lava is within 10 blocks.

---

## warlock_cons: Backlash (failed Harvest)

**In one line:**

1. The sixth soul flares.
2. The warlock waits too long (time-lapse), and the Harvest backfires: grey and blue Weakness/Slowness swirls rise as he slumps.
3. His weakened Eldritch Blast only wounds a zombie, which keeps coming.

**Mechanics shown:**

- The harvest deadline (`WarlockRaceMechanics.java:105-107, 143-145`).
- `failHarvest` (`:356-365`).
- Penalty attributes (`:334-338`).

**Trigger:** 6 souls, and no spell cast within 333 t (16.65 s).

**Visual proof:**

- Beat 1: the soul-fire flare.
- Beat 2: Weakness I and Slowness I swirls (about 1 particle per 4 ticks, lit by lanterns) and the slump.
- Beat 3: the same beam that one-shot a pack in `warlock_feat` (22.7) now does about 10. The zombie flinches, keeps walking, and ends about 2 blocks from the warlock.

**Not filmed:** the holy bane (×1.333). The code applies it only when a **player** casts the holy spell (`:219-225`), so no mob setup can show it. See the lang proposal for `ability.warlock.holy.summary`.

**Location and set:**

- Biome: a dark_forest clearing (`/locate biome minecraft:dark_forest`).
- Time and weather: midnight (18000), clear.
- Lighting: four dark-oak posts with lanterns, at (2,2), (2,−2), (−4,4) and (−5,−4), all off the camera path.
- No night vision, which would kill the mood.

**Actor:** warlock, 16 HP, blood staff, yaw 180, pitch 12.

**Prep:** 35 fodder kills (5 souls + 5/6 progress) and the eldritch blast learned.

**Mobs (rooted, AI on):**

| Tag | Position | HP | Notes |
| --- | --- | --- | --- |
| `last` | (0,−3) | 1 | |
| `z1` | (8,0), east | 20 | watches the actor the whole time; released later |

**Timeline (game → output):**

| Game | Output | Event |
| --- | --- | --- |
| 0.8 | 0.8 | `/cast … blood_slash 1` kills `last` at ~0.9 → 6th soul → flare. The deadline is ~17.55 |
| 1.8–17.15 | 2.4–4.4 | **Fast-forward ×7.675** while the warlock just stands there |
| ~17.55 | ~5.2 | `failHarvest`: souls lost, mana ×0.34, Weakness I and Slowness I |
| 17.75 | 5.9 | Slumps (sneak 0.9 s) |
| 18.5 | 6.75 | Turns to `z1` |
| 18.9 | 7.15 | `z1` released (speed 0.23) |
| 19.2 | 7.45 | `/cast … eldritch_blast 1`: about 10 damage; `z1` flinches at 10/20 HP and keeps walking |
| 21.55 | 9.8 | `z1` about 2 blocks away |

**Shot list (output time):**

| Out | Camera | On screen |
| --- | --- | --- |
| 0.0–2.4 | Low side two-shot from the west, as in `warlock_feat` | Slash and flare (0.4×) |
| 2.4–4.4 | Slow arc to a high three-quarter view from the SW, fov 40 | Time-lapse: lantern flicker, the idle warlock, `z1` staring in the background |
| 4.4–6.4 | Close-up, 3 m, high angle, fov 38 (0.5×) | Swirls start; the warlock crouches |
| 6.4–7.4 | Arcs behind the left shoulder, looking east | The turn |
| 7.4–9.8 | Over the shoulder, fov 42 → 40 | Weak beam, `z1` staggers and advances |

**Stops:**

| # | Out (game) | On screen | Title |
| --- | --- | --- | --- |
| 0 | 1.5 (1.11) | The flare | *Harvest Window* |
| 1 | 6.2 (18.05) | About 0.5 s after the backlash: swirls on the crouched warlock | *Backlash* |
| 2 | 8.2 (19.95) | `z1` hit but still coming, about 6 blocks out | *Faltering Magic* |

**Slow motion and time-lapse:**

- 0.4× at output 0.85–1.85
- **7.675× at output 2.4–4.4**
- 0.5× at output 4.4–6.4

tickRate is 10.

**Focus:**

- stop 0: the actor (+1.0)
- stop 1: the actor (+0.9)
- stop 2: `tag:z1` (+1.0)

**Risks:**

- **The director must support `timeRemap` speed > 1**, where each output frame advances speed/fps game seconds. Without it, the 16.65 s window cannot fit into 10 s.
- **The failure time shifts.** The failure time follows the slash's kill tick (±0.1 s). After the take, check `meta.json` and nudge `stops[1]` to about 0.5 s after the first grey swirl.
- **The particles read poorly.** The particles are sparse and dark. If they read poorly, add lanterns or brighten the night grade, or hold the close-up longer. Do not stage fake particles.
- **The ISS cast animation may be missing.** With `/cast`, the player's cast animation might not play. In that case the beam starts from the warlock's eye height, which is acceptable.
- **`z1` loses the actor.** If `z1` does not see the actor, it stays put. It must keep line of sight to the actor.

---

## Lang proposals (current strings in `src/main/resources/assets/simpleraces/lang/{en_us,ru_ru}.json`; line numbers are the same in both)

### Ponder steps (lines 756-773)

| Key | Current EN | Proposed EN | Proposed RU | Why |
| --- | --- | --- | --- | --- |
| `ponder.warlock_feat.0.title` | 6 Orbiting Souls | The Sixth Soul | Шестая душа | No orbiting souls exist; only the sixth soul flares |
| `ponder.warlock_feat.0.desc` | Slaying foes harvests glowing purple Souls around you. | Every 6 kills bind a soul; the sixth flares and opens a 16.65 s Harvest. | Каждые 6 убийств — душа; шестая вспыхивает и открывает Жатву на 16,65 с. | 6 kills per soul, 333 t window, soul-fire flare (WarlockRaceMechanics.java:137-148) |
| `ponder.warlock_feat.1.title` | Free Cast, No Cooldown | Empowered Cast | Усиленный каст | Covers all four bonuses |
| `ponder.warlock_feat.1.desc` | At 6 Souls, your next spell costs 0 mana with zero cooldown. | Next spell: no mana, no cooldown, no interruption, +20% damage. | Следующее заклинание: без маны, без КД, без прерывания, +20% урона. | Lines 172-214, 235, 251-258 |
| `ponder.warlock_feat.2.title` | AoE Burst +20% Dmg | Harvest Echo | Эхо жатвы | It is an echo of the hit, not a shockwave |
| `ponder.warlock_feat.2.desc` | Unleashes a +20% damage shockwave blasting every nearby foe. | Its full damage repeats on every foe within 2 blocks of the target. | Полный урон повторяется по всем врагам в 2 блоках от цели. | Echo radius is primary bbox +2.0 (lines 236-248) |
| `ponder.warlock_pros.0.title` | Soul Harvesting | Soul Harvest | Жатва душ | Name alignment |
| `ponder.warlock_pros.0.desc` | Every defeated enemy feeds a fresh Soul into your ring. | Every 6 monster kills bind a soul — up to 6, shown on the soul bar. | Каждые 6 убитых монстров дают душу — до 6, они видны на шкале душ. | It takes 6 kills per soul, not 1 (lines 52-53, 137-140) |
| `ponder.warlock_pros.1.title` | Arcane Surge | A Soul Bound | Душа поймана | Matches stop 1 (a new segment) |
| `ponder.warlock_pros.1.desc` | Stored souls passively boost mana regen and cast speed. | Each soul: +6.66% max mana and regen, +3.67% cast speed. | Каждая душа: +6,66% к макс. мане и регену, +3,67% к скорости каста. | Exact values (lines 58-60, 330-332) |
| `ponder.warlock_pros.2.title` | Snowball Caster | Blood Pact | Кровавый договор | Matches stop 2 (blood spell) |
| `ponder.warlock_pros.2.desc` | Active combat fuels nonstop empowered spell barrages. | Blood and Eldritch spells +20%; souls last 66 s, a new one refreshes all. | Магия крови и древняя магия +20%; души живут 66 с, новая обновляет все. | Lines 54, 142, 328-329; the old text promised nonstop empowerment |
| `ponder.warlock_cons.0.title` | Fragile Caster (8 ❤) | Harvest Window | Окно жатвы | The clip shows the countdown, not armour |
| `ponder.warlock_cons.0.desc` | Low armor leaves Warlocks vulnerable in close melee. | Six souls start a 16.65 s countdown: cast a spell before it ends. | Шесть душ запускают отсчёт 16,65 с: успейте применить заклинание. | Lines 105-107, 143-145; armour is not a race mechanic |
| `ponder.warlock_cons.1.title` | Empty Reserve Cost | Backlash | Расплата | Real penalty name |
| `ponder.warlock_cons.1.desc` | Without souls, spells drain your mana pool rapidly. | Miss it: souls are lost, mana drops to 34%, Weakness and Slowness hit. | Не успели — души сгорают, мана падает до 34%, Слабость и Замедление. | failHarvest (lines 356-365); missing souls cost spell power, not mana |
| `ponder.warlock_cons.2.title` | Keep Your Distance | Faltering Magic | Иссякшая магия | Matches stop 2 |
| `ponder.warlock_cons.2.desc` | Kite melee threats while building up to 6 souls. | For 16.65 s spell power and cast speed fall by 33.3% — the blast barely wounds. | 16,65 с сила и скорость заклинаний ниже на 33,3% — удар едва ранит. | Lines 334-338 |

### Ability cards (lines 519-524)

| Key | Proposed EN | Proposed RU | Why |
| --- | --- | --- | --- |
| `ability.warlock.harvest.summary` | At 6 souls, the next spell is free, skips cooldown, deals +20% and repeats on foes within 2 blocks. | На 6 душах следующее заклинание бесплатно, без КД, +20% урона и повторяется по врагам в 2 блоках. | "splashes in AoE" is vague. It is a full-damage echo around the first target (lines 236-248) |
| `ability.warlock.souls.summary` | +20% blood & eldritch power; every 6 kills bind a soul that raises mana, regen and cast speed. | +20% магии крови и древней магии; каждые 6 убийств дают душу: больше маны, регена и скорости каста. | The card never says how souls are earned |
| `ability.warlock.holy.summary` | 8 ♥. Missing souls weaken spells, a missed Harvest backfires, players' holy magic deals +33%. | 8 ♥. Без душ магия слабее, сорванная Жатва бьёт по вам, святая магия игроков — +33%. | Holy ×1.333 runs only after `caster != null` (lines 219-225), so mob holy spells do not trigger it. **Preferred alternative:** move the holy check above `if (caster == null) return;` and keep the current text. The same caveat applies to the legacy tooltip line 216 |

The legacy tooltips on lines 215-218 match the code apart from the holy caveat above.
