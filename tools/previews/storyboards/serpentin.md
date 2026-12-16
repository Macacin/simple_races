# Serpentin — preview storyboards

Clips: `serpentin_feat` (Serpent Alchemy), `serpentin_pros` (Prey on the Weakened), `serpentin_cons` (Weak vs. Healthy Foes).
Mapping: `RaceCatalog.java:117-121` → `RaceSkillPreviewRenderer.java:67` (SERPENTIN_POTIONS/DEBUFF/CLEAN).

## Race setup (all three clips)

* Race is applied by `RaceSelectionManager.applyRace` (`RaceSelectionManager.java:235-254`, case at `:244`) →
  `SelectedSerpentinProcedure.execute` (`SelectedSerpentinProcedure.java:12-33`). It needs `!selected` (`:18`), so the
  director must `/classreset` first (`ClassresetCommand.java:20-24`). Max health is 20 (`:20-25`, config
  `SimpleRPGRacesConfiguration.java:237`).
* `/classreset` clears `keepRaceSkin` (`RaceStateCleanup.java:159`). The director must re-enable it, or the race skin
  (`RaceSkins.java:22`, `textures/entities/serpentin.png`) is not used (`AbstractClientPlayerSkinMixin.java:25-27`).
* Ability keys: **none**. Every trait is passive and event-driven:
  * drinking = `key.use` held → `LivingEntityUseItemEvent.Finish` (`RaceMechanicsProcedure.java:90-93`);
  * throwing a splash potion = `key.use` → `ProjectileImpactEvent` + `MobEffectEvent.Added` (`:95-103`);
  * dealing damage = `key.attack` → `LivingDamageEvent.Pre` / `AttackEntityEvent` (`:115-123`).
  * The mod's only KeyMapping is `key.simpleraces.open_select` (`SimpleracesModKeyMappings.java:24`).
* Per-tick work: `RaceDelegateDispatcher.java:38` → `SerpentinRaceMechanics.applyTick` (`:15-43`), which only migrates
  pre-existing debuffs.

## Mechanics (cited)

| Trait | Where | Value |
| --- | --- | --- |
| Drunk potion: every beneficial, non-instant effect re-applied with ×2 duration | `RaceLegacyStatusMechanics.java:34-68` (`:49-56`, `:66`) | `serpentin_potion_duration_multiplier` 2.0 (config `:240`) |
| …Strength +1 level, Speed +1, Jump Boost +2 | `:58-64` | config `:241-243` |
| Thrown splash: every non-instant effect it applies (to anyone, good or bad) ×2 duration | `:70-112` (tick-matched at `:78`, `:89-90`; re-added at `:94-111`) | ×2.0 |
| Immune to Poison and Wither (removed every tick) | `:122-128` | — |
| Harmful effects on the serpentin last half as long | `PlayerMixin.java:43-60` + `MobEffectDurationHelper` | ×0.5 |
| Any damage it deals: ×1.25 if the target has any non-beneficial effect, else ×0.65 | `RaceLegacyCombatEvents.java:80-94` | config `:238` / `:239` |
| Debuffs that its melee hits add are extended twofold | `RaceLegacyCombatEvents.java:193-205`, `:538-562` | — |

Notes that shape the clips:

* "Debuff" means `!isBeneficial()`, i.e. HARMFUL and also NEUTRAL effects. Poison, Slowness and Weakness all count.
* The ×1.25/×0.65 multiplier is applied in `LivingDamageEvent.Pre` (after armour). A vindicator has 0 armour, so the
  numbers are clean.
* Leaping proof: jump velocity is 0.42 + 0.1 × (amp + 1). Jump Boost I reaches ≈1.84 blocks, II ≈2.52, III ≈3.29. A
  plain Potion of Leaping (Jump Boost I) drunk by a serpentin becomes Jump Boost III, which clears a **3-block** wall that
  no other race can clear even with Strong Leaping.
* Combat runs through maledictom_combat. The netherite axe is tier 3 → stage 1 → axe `rare_combo`
  (`weapon_tiers/maledictom.json:433`; `weapon_classes/axe.json`): blow multipliers 1.1 / 1.0 / 1.1 / 0.82 / 1.6, windup
  8 ticks, ~1.0 s per blow. The combo restarts if the next blow starts more than 20 ticks after the last ended
  (`PlayerAttacks.java:244`). Netherite axe = 10 damage (vanilla kept by the pack's KubeJS).
* Kill math (vindicator 24 HP, 0 armour, poise 30 "brawler"):
  * debuffed: 10 × 1.1 × 1.25 = 13.75, then 10 × 1.0 × 1.25 = 12.5 → 26.25, so it **dies on blow 2**;
  * clean: 7.15 + 6.5 = 13.65, so **10.35 HP left** (it needs 4 blows);
  * poise after 2 blows: 12 × (1.1 + 1.0) = 25.2 < 30, so no stagger or ×2.5 execution inflates the result;
  * the same holds without the combat mod (12.5 + 12.5 ≥ 24 vs 6.5 + 6.5).
* Callout box covers the bottom-left 80 % × 30 % (`RaceSelectionScreen.java:698-725`), so `hud:false` everywhere. Effect
  durations are therefore text-only; amplifiers and debuff outcomes are proven in-world.

---

## serpentin_feat — "Serpent Alchemy"

**One line:** in a golden-hour swamp the serpentin downs a plain Potion of Leaping and springs **3 blocks** straight up
onto a mossy ruin with vindicators at its heels, then splashes Slowness IV down on them and they crawl.

* **Triggers:**
  * drinking a potion (`key.use` held 1.6 s) → `:34-68` turns Jump Boost I into III and doubles its duration;
  * throwing the splash (`key.use`) → `:70-112` doubles the Slowness on every vindicator hit.
* **Visual evidence:**
  * (1) potion swirl particles right after drinking;
  * (2) the apex of a jump whose feet clear a 3-block ledge, which is impossible with Leaping I/II (1.84 / 2.52 blocks);
  * (3) the splash burst on both vindicators, which then barely move (Slowness IV).
  * ×2 durations are text-only.
* **Location / set:** `swamp` (`/locate biome minecraft:swamp`), ideally with a swamp hut
  (`/locate structure minecraft:swamp_hut`) 10–15 blocks away in the background. Anchor = the dry ground surface at the
  take-off spot (ground blocks dy −1).
  * Prep builds a 5×3 mossy ruin foundation (x −2..2, z −3..−1) whose top is **exactly dy 3**. The number matters: it is
    the proof.
  * The take-off is at z 1.5, i.e. the hitbox front 1.2 blocks from the face. With that run-up the feet are above 3.0 by
    the time the body reaches the wall.
  * The south lane x −3..3, z 0..10 is flat and dry for the vindicators (prep fills water holes, strips grass/flowers).
* **Actor:** serpentin; hotbar 0 = Potion of Leaping, hotbar 1 = Splash Potion of Strong Slowness; health 20; hidden
  Resistance IV (only matters if the leap fails and a vindicator connects). `time 11300`, clear.
* **Shot list (output s; slow-mo 0.3× from 2.45 to 3.75; game = out up to 2.45, then out − 0.91):**
  * 0.0–1.8: 3/4 front, medium close, pushing in to a close-up as the serpentin drinks (0.1–1.7).
  * ~2.0: swirl particles appear; the serpentin turns to the wall; the vindicators are released (1.9) and charge from the
    south — **stop 1** (2.05).
  * 2.45–3.75: the camera swings to a side profile from the east (wall on the right third of the frame, ground at the
    bottom edge). The jump (game 2.3) rises in slow motion; at the apex (game 2.75) the feet are above the 3-block top —
    **stop 2** (3.45).
  * 3.75–4.4: crane up as it lands on the ledge (out ≈3.88), then settle over its shoulder looking down south.
  * 4.46: it throws the splash at v1 (game 3.55); the burst on both vindicators at out ≈4.7 — **stop 3** (4.75).
  * 4.75–7.0: slow pull-back and rise; the slowed vindicators crawl at the foot of the ruin.
* **Stops:** 2.05 / 3.45 / 4.75.
* **Focus:** actor (drinker), actor (apex), v1.
* **Grade:** warm.
* **Risks:**
  * 1-tick server delay between drink and boost (stop 1 may need +0.1 s);
  * the ledge must be exactly 3 blocks above the take-off and the space above it clear (no hut floor overhead);
  * mods that alter jump height would void the proof, so test the jump once with `/effect give @s jump_boost 30 0`: it
    must fail on the 3-block wall;
  * vindicator path/timing: release earlier or later so they reach the wall base just after the leap;
  * the splash aim at a target 4.6 blocks below, so check the impact lands within 4 blocks of both.

## serpentin_pros — "Prey on the Weakened"

**One line:** in a dark-oak clearing near a woodland mansion the serpentin ambushes two vindicators with a splash of
Poison, then cuts the first down in just two netherite-axe blows.

* **Triggers:** splash (`key.use`, `RaceLegacyStatusMechanics.java:70-112`) puts a debuff on the targets; every hit
  (`key.attack`) on a target with a debuff is ×1.25 (`RaceLegacyCombatEvents.java:80-94`).
* **Visual evidence:**
  * (1) green swirls on both vindicators;
  * (2) the first blow (13.75 of 24 HP);
  * (3) the second blow drops a full-health-class mob (26.25 ≥ 24) in slow motion.
  * `serpentin_cons` shows the same two blows failing on a clean vindicator.
* **Location / set:** `dark_forest` clearing near `/locate structure minecraft:mansion` (vindicators are mansion
  natives). Anchor = the ground surface where the serpentin stands. Flat open floor x −4..11, z −4..5 (prep strips
  grass/ferns; no huge mushrooms in the lane). Early afternoon (`time 7000`) for canopy light shafts.
* **Actor:** serpentin; hotbar 0 = Splash Potion of Poison, hotbar 1 = netherite axe; hidden Resistance IV (two
  vindicators deal 13 each on Normal; it doesn't touch the serpentin's outgoing damage). Mob drops are left on (no gamerule changes that would leak into other clips). v1 (x 5.5,
  z −0.5) and v2 (x 6.5, z 1.5) have iron axes and are summoned frozen, so the splash always lands; they are released at
  game 1.7.
* **Shot list (output s; slow-mo 0.3× from 3.4 to 4.7; game = out up to 3.4, then out − 0.91):**
  * 0.0–1.15: profile 2-shot from the south; the serpentin eyes the two vindicators and uncorks the flask.
  * 1.15: the throw; the burst on v1/v2 at ≈1.7 — **stop 1** (1.75: green swirls).
  * 1.7–2.7: they charge; it swaps to the axe (1.9); blow 1 lands on v1 (≈2.65) — **stop 2** (2.7).
  * 2.7–4.25: tight low side angle; blow 2 (impact game ≈3.65 → out ≈4.23) drops v1 in slow motion — **stop 3** (4.25).
  * 4.7–7.5: it turns on v2 (blows at ≈4.65 and ≈5.7 game: 13.75 + 10.25 + poison ≥ 24, so v2 also falls); camera pulls back.
* **Stops:** 1.75 / 2.7 / 4.25.
* **Focus:** v1 throughout.
* **Grade:** dramatic.
* **Risks:**
  * reach: the axe arc is 2.6 blocks, so if v1 is not in range at blow 1, release the AI earlier;
  * splash aimed flat lands ~5 blocks out; keep v1 at ≤5.5;
  * the arc may also clip v2 (fine: v2 just dies sooner);
  * retime the stops from `meta.json` (hitstop, AI);
  * check vindicator HP (`/data get … Health` = 24) for pack scaling.

## serpentin_cons — "Weak vs. Healthy Foes"

**One line:** a fair trial on a sunny plain: two identical vindicators stand side by side, one marked with Slowness.
The serpentin fells the marked one in two blows, but the very same two blows barely dent its clean twin, which wakes up
and smashes the serpentin back.

* **Mechanic:** ×0.65 damage vs targets without any non-beneficial effect (`RaceLegacyCombatEvents.java:90-92`,
  config `:239`); ×1.25 with one (`:238`).
* **Triggers:** `key.attack` on each twin; the combo is reset between twins (>20 ticks), so both take axe blows 1+2
  (×1.1, ×1.0): identical input.
* **Visual evidence:** vB (Slowness swirls) dies on blow 2 (26.25 ≥ 24); vA (no particles) takes the same two blows and
  keeps standing (13.65 → 10.35 HP left); vA's retaliation (scripted `/damage … by vA` for determinism) knocks the
  serpentin back. Slowness rather than Poison keeps damage-over-time out of the comparison.
* **Location / set:** bright `plains` (or savanna) near `/locate structure minecraft:pillager_outpost` at noon (illager
  country, clear readability). Anchor = flat ground where the serpentin stands. Open floor x −4..8, z −5..6 (prep strips
  grass). Twins at (3.5, −1.5) = vA "clean", (3.5, 2.5) = vB "marked", 4 blocks apart so one swing can't touch both.
* **Actor:** serpentin, netherite axe, health 20, hidden Resistance III (the retaliation stays visible: red flash and
  knockback, HP is not shown). Twins frozen (NoAI, iron axes); only vA is released, after the test.
* **Shot list (output s; slow-mo 0.3× from 5.25 to 6.55; game = out up to 5.25, then out − 0.91):**
  * 0.0–2.4: wide over-the-shoulder from the south-west; the twins side by side, only vB swirling; the serpentin steps
    to vB; blow 1 (≈1.35); blow 2 (≈2.35) kills vB — **stop 1** (2.4).
  * 2.4–3.9: reframe on vA as the serpentin turns and steps in (combo resets).
  * 3.9–6.1: blow 1 on vA (≈4.5); blow 2 (game ≈5.5 → out ≈6.08) in slow motion, vA rocks but stands — **stop 2** (6.1).
  * 6.1–6.9: vA is released (5.6) and its axe blow lands (game 5.95 → out ≈6.86): red flash, knockback — **stop 3** (6.9).
  * 6.9–8.0: the serpentin backs off; pull-back.
* **Stops:** 2.4 / 6.1 / 6.9.
* **Focus:** vB's spot, vA, actor.
* **Grade:** neutral.
* **Risks:**
  * frozen twins read as a "trial", which is intended for fairness;
  * if the vA AI swings before the scripted hit, keep whichever lands first and retime stop 3;
  * make sure the combo really restarts (blow 1 on vA must start >20 ticks after blow 2 on vB ended): if the third swing
    shows the step-3 animation, delay the vA attacks;
  * Slowness particles are light blue, so they read better against grass than Weakness (dark gray).

---

## Proposed text replacements (do not apply automatically)

| Key | EN | RU | Why |
| --- | --- | --- | --- |
| `ponder.serpentin_feat.0.title` | Serpent Brew | Змеиный отвар | — |
| `ponder.serpentin_feat.0.desc` | Every potion a Serpentin drinks lasts twice as long. | Любое выпитое серпентином зелье действует вдвое дольше. | concrete ×2 (`:56`) |
| `ponder.serpentin_feat.1.title` | Stronger Brews | Зелья крепче | old "+25% Potency" is wrong (25% is the debuff damage bonus) |
| `ponder.serpentin_feat.1.desc` | Strength and Swiftness gain +1 level, Leaping +2: a 3-block jump. | Сила и Стремительность +1 уровень, Прыгучесть +2: прыжок на 3 блока. | actual amplifiers (`:58-64`) |
| `ponder.serpentin_feat.2.title` | Splash for All | Взрывные зелья | beat 3 = splash |
| `ponder.serpentin_feat.2.desc` | Your splash potions last twice as long on every creature hit. | Ваши взрывные зелья действуют вдвое дольше на всех задетых. | `:70-112` |
| `ponder.serpentin_pros.0.title` | Venom First | Сначала яд | — |
| `ponder.serpentin_pros.0.desc` | Mark prey with any harmful effect: poison, slowness, weakness. | Пометьте добычу любым негативным эффектом: яд, замедление, слабость. | old "Melee attacks inflict lingering poison" is false: no on-hit poison exists |
| `ponder.serpentin_pros.1.title` | +25% vs the Afflicted | +25% по ослабленным | adds the number |
| `ponder.serpentin_pros.1.desc` | Every hit on a foe with a negative effect deals 25% more damage. | Каждый удар по цели с негативным эффектом наносит на 25% больше. | any debuff, not only poison/weakness (`:80-94`) |
| `ponder.serpentin_pros.2.title` | Swift Execution | Быстрая расправа | — |
| `ponder.serpentin_pros.2.desc` | Poisoned foes melt — this vindicator falls in just two blows. | Отравленный враг тает: поборник падает всего от двух ударов. | describes the shown kill |
| `ponder.serpentin_cons.0.title` | The Marked Twin | Меченый близнец | old "Dependent on Buffs" blames the serpentin's own buffs; the penalty depends on the target |
| `ponder.serpentin_cons.0.desc` | With a debuff on it, this vindicator falls in two blows. | С негативным эффектом этот поборник падает от двух ударов. | baseline of the trial |
| `ponder.serpentin_cons.1.title` | -35% vs Clean Foes | -35% по «чистым» | old "Cold-Blooded" / frost is not a mechanic |
| `ponder.serpentin_cons.1.desc` | Its clean twin takes the same two blows and keeps standing. | Его «чистый» близнец выдерживает те же два удара. | `:90-92` (×0.65) |
| `ponder.serpentin_cons.2.title` | Always Prepare | Готовьтесь заранее | EN unchanged; RU shortened |
| `ponder.serpentin_cons.2.desc` | Unprepared, you trade blows and lose. Debuff first, then strike. | Без подготовки размен проигран. Сначала дебафф, потом удар. | old "elixirs on hand" points at self-buffs; what matters is debuffing the foe |
