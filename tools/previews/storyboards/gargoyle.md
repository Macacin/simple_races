# Gargoyle - preview storyboards

Scenes: `tools/previews/scenes/gargoyle_feat.json`, `gargoyle_pros.json`, `gargoyle_cons.json`
(catalog slots: `client/gui/RaceCatalog.java:147-151` stances -> GARGOYLE_STANCES, parry -> GARGOYLE_PARRY, petrify -> GARGOYLE_PETRIFY).

Source shorthands (under `src/main/java/net/simpleraces/`): **GRM** `procedures/race/GargoyleRaceMechanics.java`,
**GCF** `client/GargoyleClientFlightHandler.java`, **OVL** `client/renderer/OverlayRenderer.java`.

Stances (GRM:26-29): 1 Stoneguard (RU Бастион), 2 Talon (Когти), 3 Spirewing (Шпиль), 4 Grotesque (Химера).
No mod KeyMapping exists for the race (`init/SimpleracesModKeyMappings.java:24` is only `key.simpleraces.open_select`).
Inputs that matter: `key.jump` double-tap in the air (glide, GCF:42,72-83), `key.sneak` (Grotesque, GRM:235),
`key.attack` (stance switches, marks, riposte, GRM:188-215), movement (Stoneguard break, GRM:121-128).

Actor setup: `/classreset` (-> `procedures/race/RaceStateCleanup.reset` :140-188), then
`SelectedGargoyleProcedure.execute(player)` (`procedures/SelectedGargoyleProcedure.java:12-34`: max health 16, stance 1,
stance ticks 0 at :29-30; needs `selected == false`), then `keepRaceSkin = true` (cleared at `RaceStateCleanup.java:159`,
gate `mixin/client/AbstractClientPlayerSkinMixin.java:25`). Gamemode survival: creative disables the glide (GRM:678-680, GCF:47).

Stance facts used below
- Standing still 6 s (120 ticks) -> Stoneguard (GRM:93-111). Any move in Stoneguard starts a 3-s break with Slowness III,
  then Talon (GRM:113-128, 548-554). Stoneguard: damage taken x0.6, dealt x0.6, speed -63 %, +4 max HP (GRM:219-220, 253-254, 290-295).
- Talon: +15 % speed (GRM:296-300), takes x1.15 (x1.2 more from unmarked attackers, GRM:221-229). First target gets
  Quarry Mark I 8 s with visible swirl particles (GRM:205-209, 493-503, 530-542; colour 0x5967C5 `effect/QuarryMarkEffect.java:8`).
  Hit on a marked target: <1 block x0.75, <=2.5 x1.0, 2.5-4.5 **Rake** x1.3 + vault 0.82 up (GRM:334-375, 592-602).
- Airborne non-sprint attack -> Spirewing (GRM:197-199): +45 % speed, -6 max HP, takes x1.3, no fall damage, glide on
  double jump (GRM:138-146, 223-224, 301-305, 649-676; GCF:72-83).
- Crouching, no attack for >30 ticks, then hit -> Grotesque: that hit x0.6 and a 20-tick riposte window (GRM:235-243, 476-487).
  Attacking the provoker inside the window = Stone Maw: knockback, Quarry Mark II 10 s, back to Talon (GRM:210-214, 377-394).
  Window missed -> Cracked Visage (Weakness I 5 s, Mining Fatigue II 5 s, Slowness II 3 s, all hidden) + forced Spirewing (GRM:130-136, 396-404).
- Petrification counts ticks in the current stance: 400 -> stage I (Slowness I), 800 -> stage II (+Weakness, Mining Fatigue,
  dealt x0.85) (GRM:57-58, 156-178, 262-264, 441-449). Max-health changes keep the health ratio (GRM:315-321).
- isSprintAttack = sprinting or horizontal speed^2 > 0.03 (GRM:544-546). maledictom clears sprint at swing start, so a
  "sprint hit" is unreliable; every clip enters Talon through the Stoneguard break instead.

maledictom notes: trident = spear class, combo steps 1-2 windup 5, active 2, recovery 7, step 0.4, box reach 3.5;
mobs pick a telegraphed attack every melee-goal tick from those whose range fits (`enemy/EnemyAttacks.java:110-200`):
vindicator (brawler) at 3-4.5 blocks can only `charge` (18-tick windup, 2-block lunge); zombie (fodder) at 2.8-3.2 can only
`maul` (26-tick windup, 1.4 lunge). Knockback inside player swings is x0.35 (`damage/DamageEvents.java:176-180`).

---

## gargoyle_feat - Stances: Stoneguard -> Talon -> Rake (hud: false)

**Trigger** stillness (warm-up), movement (break), two trident hits on a marked target at range.

**Visual evidence** crouched statue on a plinth; it turns its head, then crawls painfully slowly (Stoneguard -63 % + Slowness III);
the 3-s break ends in a sudden dash (Talon); hit 1 puts the blue-violet Quarry Mark swirl on the prey; hit 2 from range
launches the gargoyle ~4 blocks up and back (Rake).

**Location / set** `minecraft:stony_peaks` ridge, blue hour (13000), cool. 9x15 stone ledge; prep builds a chiseled stone brick
plinth at the anchor and two ruined pillars on the west side (east side free for the camera).
Cast: NoAI vindicator `sr_prey` (empty hands = crossed arms, 40 HP), side-on at dz 9.6 (no backstab, distance never changes).

**Actor** pos (0.2, 1, 0.5) on the plinth, trident, 20 HP (clamped to stance max). t -10.0 tp to (0.5, 1, 0.5) = deliberate
0.3-block move: break -> Talon (-6.95) -> 6 s still -> Stoneguard at about -0.95, so the take always opens in Stoneguard.

**Action timeline (game s)** -0.6 crouch 2.45 s; 0.9 head turns to the prey; 1.9 walk 3.15 s (crawl, break started);
~4.95 Talon; 5.05 sprint 0.5 s; 5.85 attack (hit ~6.1, ~3.0 blocks -> Mark I); 6.6 back-step 0.25 s;
7.0 attack (hit ~7.25, ~3.1 blocks -> Rake); apex ~7.75; lands ~8.3.

**Shot list (output s)**

| out | camera | content |
| --- | --- | --- |
| 0.0-1.8 | low south-east, looking up at the statue, push 40->36 deg | crouched gargoyle, head turns |
| 1.8-3.0 | arc to the east profile (time-lapse 2x) | stands, crawls off the plinth |
| 3.0-4.1 | travel south along the ledge, 46 deg two-shot | dash toward the prey |
| 4.1-5.6 | profile two-shot 42 deg | hit 1, swirl on the prey |
| 5.6-7.4 | crane up 48 deg, lookAt actor | back-step, hit 2, the vault |
| 7.4-8.8 | higher and wider | apex, landing |

**Stops** 1 = 1.60 / 1.60 crouched stone statue on the plinth (Stoneguard); 2 = 5.03 / 6.20 Quarry Mark swirl on the prey
after hit 1; 3 = 7.53 / 7.75 apex of the Rake vault.

**Slow motion** 1.0x, 2.0x crawl (out 1.9-3.4), 0.8x dash, 1.0x, 0.4x vault (out 6.0-8.0), 0.8x.
**Focus** stop 0 actor, stop 1 `tag:sr_prey` head, stop 2 actor.

**Risks** crawl/dash distances come from attribute math - after take 1 read the hit distances in meta.json and slide
`sr_prey` along z so hit 1 lands at 2.8-3.4 blocks and hit 2 at 2.7-3.6 (Rake needs >2.5); clicking while sprinting would
use the spear sprint opener (2-block step) - the dash ends 0.3 s before the click; never attack while airborne after the
vault (switches to Spirewing); the plain player model has no stance visuals, so stop 1 relies on the pose and the plinth.

**Viewer text** -> `gui.simpleraces.ponder.gargoyle_feat.*` (Stoneguard / Talon & Quarry Mark / Rake).

---

## gargoyle_pros - Spirewing glide, Grotesque parry, riposte (hud: false)

**Trigger** warm-up: tp (break -> Talon), standing jump + trident hit on a NoAI cow in the air -> Spirewing.
Clip: `key.jump` on the ledge edge, `key.jump` again 4 ticks later in the air (<= 7, GCF:77-81) -> glide; pitch steered
with `look`; crouch-walk (sneak, no attacks) toward the brute; its charge lands -> Grotesque; trident riposte inside 1 s.

**Visual evidence** the gargoyle leaves the cliff and soars in the horizontal elytra pose over the cherry grove, lands
without damage; braces crouched as the brute's telegraphed charge hits; strikes back: the brute is shoved off with the
Quarry Mark II swirl.

**Location / set** cliff edge above `minecraft:cherry_grove`, golden hour (11800), warm. Ledge top dy 0 ending at dz 1, clean
8-block drop, flat floor at dy -8 from dz ~14 to ~32, no trees on the glide line. Cast: NoAI cow `sr_perch` (warm-up only);
vindicator `sr_brute` with AI, iron axe, attack_damage base 0 (8 total, so the 10-HP Spirewing gargoyle survives the
parried charge: 8 x1.3 x0.6 = 6.2), hidden Slowness X, at (0.5, -8, 29.5), >12 blocks from the ledge.

**Actor** pos (0.5, 0, -1.9), trident, 20 HP (Spirewing max 10). Simulated vanilla elytra physics: landing ~21-23 blocks
out at about game 2.95, slide ~1.5 blocks.

**Action timeline (game s)** -7.0 tp (break); -3.6 jump; -3.5 attack `sr_perch` (airborne -> Spirewing); -2.6 cow to void;
-2.2 tp; 0.3 walk 0.45 s; 0.62 `key.jump`; 0.82 `key.jump` (glide); 0.9/1.35/2.45 pitch 24/32/12; ~2.95 land;
3.05 look at brute; 3.1 crouch-walk 1.2 s; 4.3 hold crouch 1.0 s; brute crosses 4.5 blocks ~4.1 -> `charge` -> hit ~5.0;
5.5 attack (strike ~5.8 = Stone Maw).

**Shot list (output s)**

| out | camera | content |
| --- | --- | --- |
| 0.0-0.9 | over-the-shoulder on the ledge, 52 deg, valley ahead | gargoyle walks to the edge |
| 0.9-1.6 | side of the edge | leap, second jump press |
| 1.6-3.2 | chase cam (actor offset 2.4/0.9/-3.0 -> side 3.2/0.4/-1.2 -> front-side) | glide over the grove |
| 3.2-4.3 | hand-off to a fixed ground camera | landing slide |
| 4.3-6.5 | ground two-shot, push 50->44 deg | crouch-walk, brute telegraph, the charge |
| 6.5-9.0 | push to 42 deg | riposte, shove, swirl |

**Stops** 1 = 2.08 / 1.55 mid-glide, body horizontal over the valley; 2 = 6.62 / 5.04 crouched gargoyle takes the charge
(Grotesque, riposte window open); 3 = 8.14 / 5.90 riposte lands, brute driven back with Quarry Mark II.

**Slow motion** 1.0x, 0.55x leap/glide start, 1.0x glide+approach, 0.6x telegraph, 0.3x hit (out 5.9-6.8), 0.6x riposte.
**Focus** stop 0 actor, stop 1 actor, stop 2 `tag:sr_brute`.

**Risks (critical tuning)** the riposte click must be T_hit + 0.5 s (strike T_hit + 0.8, after landing from the charge
knockback, inside the 20-tick window); after take 1 read the landing point and the brute's hit tick from meta.json,
move `sr_brute` ~6.5 blocks past the landing point, re-time the attack, the sneak release (T_hit + 0.3) and stops 2-3.
The warm-up jump must not be a sprint jump (sprint -> Talon). Stone Maw's "flee" order is usually overridden at once by the
vindicator's HurtByTargetGoal - expect a shove + swirl, not a run. Chase-cam offsets are assumed world-axis.

**Viewer text** -> `gui.simpleraces.ponder.gargoyle_pros.*` (Spirewing Glide / Grotesque Brace / Riposte).

---

## gargoyle_cons - Petrification, Cracked, fragile Spirewing (hud: true)

**Why HUD** petrification and Cracked Visage effects are hidden (no particles, no icons: `RaceEffects.refresh`
GRM:173-177, `procedures/race/RaceEffects.java:71-82`; `MobEffectInstance(..., false, false)` GRM:397-399); the only proof is the stance panel (face + two-stage bar, OVL:274-319), the stone border overlay
(OVL:85-86) and the hearts row.

**Trigger** 40 s in one stance (warm-up), crouch under a zombie blow and do nothing, then take the next blow standing.

**Visual evidence** bar completely filled, stone border, gargoyle crouched; the maul lands (Grotesque face), nothing
answers it, ~1 s later the face flips to Spirewing, the hearts row shrinks from 9 to 5 containers and the bar resets;
the next blow takes ~2 hearts (x1.3).

**Location / set** `minecraft:dripstone_caves` chamber, flat floor strip 12x5, dripstone behind; two floor lanterns
from prep are the practical lights (no night vision). Cast: adult zombie `sr_zed`, NoAI until -2.9, then AI held by
hidden Slowness X 7 blocks west, released at 1.3.

**Actor** pos (0.0, 0, 0.5), fists, 20 HP. t -48.2 tp to (0.5, 0, 0.5) = forced break -> Talon (-45.15) -> still 6 s
-> Stoneguard ~-39.15 (stance ticks 0) -> stage I ~-19.15 -> **stage II ~+0.85**.

**Action timeline (game s)** 1.2 crouch 3.8 s; 1.3 release the zombie; it crosses 3.2 blocks ~3.05 -> `maul` -> hit ~4.45
(Stoneguard x0.6, Grotesque x0.6); sneak released 5.0; Cracked + Spirewing ~5.5 (hit + 21 ticks); next blow ~6.9-7.8.

**Shot list (output s)**

| out | camera | content |
| --- | --- | --- |
| 0.0-1.3 | south-east 3/4 above, 50->44 deg, zombie far left | statue-still gargoyle, full bar |
| 1.3-3.6 | slide to the south profile (1.3x) | crouches, zombie walks in |
| 3.6-4.8 | two-shot 44 deg (0.5x) | maul telegraph and hit |
| 4.8-7.6 | track the gargoyle after the shove | crack: face and hearts change; next blow |
| 7.6-9.0 | slight pull-out | hearts nearly gone |

**Stops** 1 = 1.31 / 1.05 petrification stage II: both bar stages full, stone border; 2 = 6.02 / 5.75 Cracked: Spirewing
face, 5 heart containers; 3 = 7.62 / 7.35 next zombie blow takes ~2 hearts (**set from meta.json**: attack choice is random).

**Slow motion** 0.8x, 1.3x approach, 0.5x first blow (out 3.6-4.8), 1.0x.
**Focus** all three on the actor (chest).

**Risks** the OVL:69-73 per-tick throttle makes the stone border strobe - fix first; GUI scale 5-6 at 2560x1440;
49 game s warm-up with the actor perfectly still (no director nudges) or the stance timer restarts; the zombie must hit
while the gargoyle is crouched (sneak covers 1.2-5.0) and must hit again while it stands; Cracked resets the stance
timer, so the bar visibly empties at stop 2 (accurate, mention "forced into Spirewing").

**Viewer text** -> `gui.simpleraces.ponder.gargoyle_cons.*` (Petrification / Cracked / Fragile Wings).
