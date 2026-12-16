# Merfolk — preview storyboards

Clips: `merfolk_feat` (Grace of the Depths), `merfolk_pros` (Aquatic Predator), `merfolk_cons` (Land Vulnerability • 5 ♥).
Mapping: `RaceCatalog.java:97-101` → `RaceSkillPreviewRenderer.java:63` (MERFOLK_SWIM/COMBAT/LAND).

## Race setup (all three clips)

* Race is applied by `RaceSelectionManager.applyRace` (`RaceSelectionManager.java:235-254`, case at `:240`) →
  `SelectedMerfolkProcedure.execute` (`SelectedMerfolkProcedure.java:13-33`). It only works when `!selected`
  (`:19`), so the director must `/classreset` first (`ClassresetCommand.java:20-24`). Base max health is set to
  `merfolk_max_health_surface` = 10 (`:21-25`, config `SimpleRPGRacesConfiguration.java:200`).
* `/classreset` clears `keepRaceSkin` (`RaceStateCleanup.java:159`); the director must turn it back on after the race
  is applied, otherwise the actor films with the account skin (`AbstractClientPlayerSkinMixin.java:25-27`).
* **Underwater skin (blocker to check before filming):** the race skin is deliberately skipped while the merfolk is in
  water (`AbstractClientPlayerSkinMixin.java:32-34`); the water look comes from the Kleiders overlay
  `merfolk.png` (`KleidersTestingProcedure.java:111-113`, needs `merfolk_form`=true, config `:295`). The filming PC has
  `Kleiders Custom Renderer API 7.2.0 1.21.1.jar`, but the integration disables itself on any linkage error
  (`KleidersTestingProcedure.java:43-50`, compiled against an old API: `build.gradle:114-115`). Check `latest.log` for
  "Kleiders renderer integration was disabled". If it is disabled, every underwater frame shows the account skin, as in
  the old `merfolk_feat.jpg` — fix (or add a director-only bypass of the mixin's water early-return) before filming
  `merfolk_feat` / `merfolk_pros`.
* Ability keys: **none**. Every merfolk trait is passive and re-evaluated each server tick from `player.isInWater()`:
  `RaceMechanicsProcedure.java:46-64` → `RaceDelegateDispatcher.java:31` → `MerfolkRaceMechanics.apply` (`:24-73`).
  The mod's only KeyMapping is `key.simpleraces.open_select` (`SimpleracesModKeyMappings.java:24`), which is not an ability.

## Mechanics (cited)

| Trait | Where | Value |
| --- | --- | --- |
| In water: max health ×2, ratio kept (5 → 10 ♥) | `MerfolkRaceMechanics.java:35`, `:75-101`, `:84-85` | `merfolk_water_health_boost` 1.0 (config `:202`) |
| In water: +20% attack damage (ADD_MULTIPLIED_TOTAL) | `:37-41` | `merfolk_water_damage` 0.2 (config `:199`) |
| In water: Night Vision (own, hidden refresh) | `:44` | — |
| In water: Conduit Power II (breathing, underwater vision) | `:45-47` | `merfolk_conduit_effect` (config `:197`) |
| In water: swim speed ×2.5 (SWIM_SPEED +1.5) | `:49`; attribute added to players at `RaceMechanicsProcedure.java:73-76` | `merfolk_swim_speed` 2.5 (config `:196`) |
| In water: Haste I | `:51-54` | config `:203` |
| On land: Night Vision removed, health back to 10 | `:58-59` | — |
| On land: −33% attack damage | `:61-66` | `merfolk_surface_penalty` −0.33 (config `:198`) |
| On land: −33% movement speed | `:68` | `merfolk_surface_speed` −0.33 (config `:201`) |

Notes that shape the clips:

* "In water" is `isInWater()` (touching water), not submersion. Standing waist-deep in the shallows already counts.
* The damage bonus is an ATTACK_DAMAGE modifier, so it only affects melee. A thrown trident deals fixed vanilla damage
  and gets no bonus.
* HUD hearts and the air bar sit in the bottom 30 % of the frame, which the viewer's callout box always covers
  (`RaceSelectionScreen.java:698-725`: 248×≤47 px box at the bottom-left of the 320×180 viewport). So all clips use
  `hud:false`, prove things in-world, and keep subjects in the upper two-thirds or the centre.
* Combat runs through maledictom_combat on the filming instance. The trident is weapon tier 3 → stage 1 → spear
  `rare_combo` (`maledictom_combat/.../weapon_tiers/maledictom.json:437`; `weapon_classes/spear.json`): jab multipliers
  0.9 / 0.9 / 0.9 / 0.8 (circle) / 1.4 (thrust); windups 5/5/7/7/9 ticks; the combo continues if the next blow starts
  ≤16 ticks after the last one ends (`PlayerAttacks.java:244`). Vanilla weapons keep vanilla damage under the pack's
  KubeJS (`zz_weapon_damage_by_tier.js` header): trident = 9.
* Kill math (drowned and husk: 20 HP, 2 armor):
  * in water a jab deals 9 × 1.2 × 0.9 = 9.72 (9.56 after armour), so 3 jabs kill a drowned (2 jabs leave ~0.9 HP);
  * on land a jab deals 9 × 0.67 × 0.9 = 5.43 (5.34 after armour), so 3 jabs = 16 and the husk survives with ~4 HP.
  * The same 3-jab sequence therefore kills in `merfolk_pros` and fails in `merfolk_cons`, which makes a fair pair.
  * Without the combat mod, a merfolk in water kills a drowned in 2 trident hits (10.6 + 10.6).

---

## merfolk_feat — "Grace of the Depths"

**One line:** at dusk the merfolk dives off a sea stack; the instant it hits the water the dark sea lights up (Night
Vision), it torpedoes along the reef faster than the camera can follow, and settles calmly on the deep floor.

* **Triggers:** entering water (`isInWater`) → NV + Conduit Power + swim ×2.5 + health ×2 on the next server tick.
* **Visual evidence:** (1) before/after brightness: the frame is a dusk-dark ocean until the splash, then fully lit
  underwater, which is Night Vision; (2) swim speed: the sprint-swim at ~9.8 b/s against vanilla ~4 b/s, with the
  follow camera "losing" the actor and the reef streaming past; (3) a calm hover at the deep floor (endless breath).
  The 10 ♥ is text-only (HUD hidden by the callout).
* **Location / set:** `warm_ocean` coral reef 9–10 deep (`/locate biome minecraft:warm_ocean`), ideally near an islet.
  Anchor = the air block just above the sea surface at the dive rock (water at dy ≤ −1, reef floor blocks at dy −10).
  Prep builds a 2×3 mossy sea stack (x −1..0, z −1..1) up to dy 2 (actor stands at dy 3); drop it if a natural rock
  3–4 blocks above the water exists, then re-measure. Swim lane: x 1..32, z −2..5, dy −9..−1 cleared of coral blocks and
  kelp (prep). Tropical fish and a turtle sit on the north side as background. No dolphins: Dolphin's Grace would fake the
  speed (spawning is off and entities are cleared, so just don't summon any).
* **Actor:** merfolk, empty hands, no armour (skin visible), health 10 (on land), dusk `time 13400`, clear.
* **Shot list (output s; slow-mo 0.3× from 1.1 to 2.3, so game = out up to 1.1, then out − 0.84 after 2.3):**
  * 0.0–0.9: low angle from the water surface (south-east, ~7→4.5 blocks); the merfolk on the stack against the dusk
    sky, steps and leaps east (game 0.55).
  * 0.9–1.5: the camera skims the surface and plunges under it before the actor lands.
  * 1.5–2.4: underwater, looking up at the entry point. The merfolk crashes in (out ≈1.93) in slow motion and the water
    goes from dusk-dark to bright as NV kicks in (out ≈2.0–2.1).
  * 2.4–3.3: close follow from the south as it turns nose-down (pitch 40) and starts sprint-swimming (game 1.5).
  * 3.3–5.2: side tracking along the reef. The camera starts slightly ahead (offset +1.6), then falls behind (−2.8), so the
    merfolk visibly overtakes it.
  * 5.2–8.0: it stops at the floor (~x 26–28, dy −9), turns to the camera (yaw −48); the camera arcs to a low 3/4
    front and pushes in slowly. Fish scatter in the background.
* **Stops:** 2.55 (first bright underwater frame: NV + Conduit Power); 4.7 (mid-torpedo, x≈21, near the floor);
  7.2 (calm on the deep floor, facing the camera).
* **Focus:** actor (+0.3 / +0.3 / +1.0).
* **Grade:** cool.
* **Risks:**
  * underwater skin (see setup);
  * Photon may treat NV differently, so the light-up must be checked on take 1;
  * underwater fog is dense for ~30 s after a dive (vanilla `waterVisionTime`), so keep the camera ≤4 blocks from the actor;
  * if the dive is shallow, sprint-swim (needs eyes under water) starts late;
  * actor path ±3 blocks, so the camera follows the entity after 2.4 s;
  * coral blocks left in the lane stop the swim or put the camera inside a block.

## merfolk_pros — "Aquatic Predator"

**One line:** in a sunlit warm-ocean ruin the merfolk spears a drowned to death in three jabs, then spins and impales a
second one with the trident's finishing thrust in slow motion.

* **Mechanic:** +20% melee damage while in water (`MerfolkRaceMechanics.java:37-41`), plus double health and NV.
* **Triggers:** `isInWater` (whole clip); input = `key.attack` (director `attack` actions).
* **Visual evidence:** jab 1 lands (stop 1); the drowned drops on jab 3 (stop 2: in water 3 jabs = 28.7 dmg ≥ 20); the
  second drowned dies to the ×1.4 finisher (8.5 + 14.9 = 23.4 ≥ 20). `merfolk_cons` repeats the same 3 jabs on land and
  they don't kill (16 < 20), which is the comparison.
* **Location / set:** `/locate structure minecraft:ocean_ruin_warm`, 7–10 deep, flat sand floor west of the ruin.
  Anchor = the water block on the floor where the fight happens (actor stands at dy 0, floor blocks dy −1). Lane x −4..9,
  z −5..3, dy 0..4 open water (prep strips kelp/tall seagrass). Ruin walls behind the drowned (north/east) as the
  backdrop. Morning sun (`time 5000`) for light shafts.
* **Actor:** merfolk, `minecraft:trident`, health 20 (max in water), hidden Resistance II for safety (doesn't change
  outgoing damage). Drowned d1 (x 5.5) and d2 (6.5, z −2.5) are summoned frozen (NoAI) and released by the timeline,
  so jab 1 always lands. No gamerule changes (they would persist into other races' takes).
* **Shot list (output s; slow-mo 0.3× from 5.0 to 6.3; game = out up to 5.0, then out − 0.91):**
  * 0.0–1.6: wide establishing shot from the south: the merfolk walks east along the floor (swim ×2.5 makes it quick);
    d1 wakes at game 0.8 and swims at it.
  * 1.6: jab 1 lands (combo step 1, impact ≈ game 1.6) — **stop 1**.
  * 1.6–3.1: medium 2-shot from the side; jab 2 (≈2.3), jab 3 (≈3.1) kills d1 — **stop 2**.
  * 3.1–4.3: over-the-shoulder swing to the north-east as d2 is released (3.2) and the merfolk turns to it; circle jab
    (step 4, ≈4.1).
  * 4.3–5.7: low close side angle; the ×1.4 thrust (step 5) impales d2 in slow motion (impact game ≈5.2 → out ≈5.67) —
    **stop 3**.
  * 6.3–8.4: the merfolk turns to the camera; slow pull-out.
* **Stops:** 1.62 / 3.12 / 5.7.
* **Focus:** d1 chest, d1, d2.
* **Grade:** cool.
* **Risks:**
  * underwater skin (see setup);
  * d1 has ~0.9 HP left after jab 2, so any extra damage source kills it on jab 2: then move stop 2 to that frame and
    drop the third click;
  * hitstop and AI movement shift impacts by ±0.15 s, so retime the stops from `meta.json` after take 1;
  * drowned AI may drift out of the 3.5-block reach; if so, release later;
  * mob HP could be scaled by the pack (maledictom_difficulty / global-rebalance): check with
    `/data get entity @e[tag=d1,limit=1] Health` before the take.

## merfolk_cons — "Land Vulnerability • 5 ♥"

**One line:** the merfolk rockets toward a desert beach underwater, climbs out and immediately slows to a trudge; the
same three trident jabs that killed a drowned now leave a husk standing, the husk hits back, and the merfolk turns for
the sea.

* **Mechanics:** on land: −33% move speed (`:68`), −33% damage (`:61-66`), max health back to 10 (`:59`, `:75-101`).
* **Triggers:** leaving the water (`isInWater` false), with the switch on the next tick; input `key.attack`.
* **Visual evidence:**
  * speed: the same continuous shot goes from a ~9.8 b/s sprint-swim to a ~2.9 b/s walk (−33% of 4.3), with the follow
    camera slowing with it;
  * damage: 3 jabs = 16 dmg, so the husk keeps standing (pros: the same 3 jabs kill);
  * the husk's counter-hit (scripted `/damage` so it's deterministic) shows the actor exposed.
  * "5 ♥" itself is text-only.
* **Location / set:** a desert coast on a warm ocean at noon (`/locate biome minecraft:warm_ocean`, pick a desert or
  beach shore). Anchor = the first dry sand surface at the waterline (beach top dy 0, sea surface flush). Prep
  normalises a strip z −3..4: sea floor dy −4 (3-deep water) for x −14..−1, sand from x 0, air above the beach to x 13.
  The merfolk leaves the water at x 0 via the vanilla water-edge hop. Husks are desert natives.
* **Actor:** merfolk, `minecraft:trident`, starts on the sea floor at x −8.5 (in water, so 20/20 → 10/10 on landing),
  hidden Resistance III (only protects against extra AI hits; HP isn't shown). Husk frozen at x 9.5, released at game
  2.0, meets the merfolk around x 6.
* **Shot list (output s; slow-mo 0.3× from 4.85 to 6.15; game = out up to 4.85, then out − 0.91):**
  * 0.0–1.2: underwater follow from the south; the merfolk sprint-swims east toward the shore, the sea floor streaming.
  * 1.2–1.95: the camera surfaces with it at the shoreline; it hops out onto the sand — **stop 1** (1.95: dripping on the
    sand, sea behind).
  * 1.95–3.4: low side 2-shot; the merfolk plods east (visibly slow); the husk shambles in from the right.
  * 3.4–5.5: jab 1 (≈3.55), jab 2 (≈4.25); slow motion on jab 3 (game ≈5.05 → out ≈5.52), and the husk staggers but stands —
    **stop 2**.
  * 6.5: the husk's blow lands (game 5.6 → out 6.51) — **stop 3**.
  * 6.6–8.2: the merfolk turns west and trudges back toward the surf; the camera pulls back with the sea in frame.
* **Stops:** 1.95 / 5.55 / 6.55.
* **Focus:** actor; husk; actor.
* **Grade:** warm.
* **Risks:**
  * the climb-out timing depends on the shoreline (±0.3 s): retime stop 1;
  * the husk AI may land its own blows earlier, which is fine (Resistance III);
  * poise: 3 jabs deal 7 × (0.8 + 0.8 + 0.9) = 17.5 poise against the fodder archetype's 20, so there is no stagger and
    no ×2.5 execution blow (the same holds for d1 in pros). If a profile change ever lets the jabs stagger the husk, an
    execution blow could kill it and the land/water comparison would break, so re-check after combat-mod updates;
  * desert sun: make sure the anchor area is not shaded so the "dry" feel reads; verify husk HP 20 before the take.

---

## Proposed text replacements (do not apply automatically)

Limits: title ≤ ~28 chars, desc ≤ 2 lines at 230 px (EN ≤ ~75, RU ≤ ~70 chars).

| Key | EN | RU | Why |
| --- | --- | --- | --- |
| `ponder.merfolk_feat.0.title` | Into the Depths | В родной стихии | beat 1 = entering water |
| `ponder.merfolk_feat.0.desc` | In water the Merfolk instantly gains Night Vision and Conduit Power. | В воде мерфолк сразу получает Ночное зрение и Силу источника. | names the actual effects (`:44-47`) |
| `ponder.merfolk_feat.1.title` | Swift as a Current | Быстрее течения | beat 2 = speed |
| `ponder.merfolk_feat.1.desc` | Swims 2.5x faster than other races — nothing in the sea keeps up. | Плавает в 2,5 раза быстрее других рас — в море его не догнать. | gives the number (`:49`) |
| `ponder.merfolk_feat.2.title` | Endless Breath | Бездонный вдох | old "Home Advantage" had no mechanic |
| `ponder.merfolk_feat.2.desc` | Never needs air, and in water max health doubles to 10 hearts. | Не нуждается в воздухе, а в воде здоровье удваивается до 10 сердец. | breathing + health (`:35`, `:45-47`) |
| `ponder.merfolk_pros.0.title` | Strike from the Deep | Удар из глубины | old "Full Sea Vitality" belongs to the depths ability |
| `ponder.merfolk_pros.0.desc` | While in water, every melee blow deals +20% damage. | Пока мерфолк в воде, каждый удар вблизи наносит на 20% больше. | the actual pros mechanic (`:37-41`) |
| `ponder.merfolk_pros.1.title` | Trident Fury | Ярость трезубца | — |
| `ponder.merfolk_pros.1.desc` | Melee jabs get the bonus, thrown tridents don't. Drowned drop fast. | Бонус — для ударов вблизи, не для броска. Утопленники падают быстро. | old text implied thrown tridents are boosted |
| `ponder.merfolk_pros.2.title` | Rule the Ruins | Хозяин руин | old "Fluid Combat" claims a non-existent mechanic |
| `ponder.merfolk_pros.2.desc` | Flooded ruins and monuments are your arena — pull fights into water. | Затопленные руины и монументы — ваша арена. Ведите бой в воду. | "zero swing penalties" is not a mod feature |
| `ponder.merfolk_cons.0.title` | Out of Water | Без воды | — |
| `ponder.merfolk_cons.0.desc` | The moment it leaves water, the Merfolk moves 33% slower. | Стоит выйти из воды — мерфолк двигается на 33% медленнее. | old "rapidly drains" implied a gradual drain; it is instant (`:58-72`) |
| `ponder.merfolk_cons.1.title` | Blunted Strikes | Слабые удары | beat 2 = damage |
| `ponder.merfolk_cons.1.desc` | On land melee damage drops by 33% — the same jabs no longer kill. | На суше урон вблизи падает на 33% — те же удары уже не убивают. | `:61-66` |
| `ponder.merfolk_cons.2.title` | Only 5 Hearts | Всего 5 сердец | old "Sluggish Steps" title vs. tip text mismatch |
| `ponder.merfolk_cons.2.desc` | On land max health halves to 5 hearts. Retreat to the water! | На суше здоровье падает вдвое, до 5 сердец. Отступайте в воду! | `:59`, `:75-101` |
| `ability.merfolk.combat.summary` (optional) | Deals +20% melee damage while in water — even standing in the shallows. | +20% к урону в ближнем бою, пока мерфолк в воде — даже на мелководье. | EN "underwater" is too narrow: `isInWater` counts the shallows |
