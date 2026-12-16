# Dragon (Dragonborn) - preview storyboards

Scenes: `tools/previews/scenes/dragon_feat.json`, `dragon_pros.json`, `dragon_cons.json`
(catalog slots: `client/gui/RaceCatalog.java:107-111` overheat -> DRAGON_HEAT, flame -> DRAGON_FLAME, water -> DRAGON_WATER).

Source shorthands (all under `src/main/java/net/simpleraces/`):

| tag | file |
| --- | --- |
| DRM | `procedures/race/DragonRaceMechanics.java` |
| RLC | `procedures/RaceLegacyCombatEvents.java` |
| CFG | `configuration/SimpleRPGRacesConfiguration.java:207-216` (drak_fire, drak_fire_res, water hurt, heat/attack 4, max heat 100, overheat 20 s) |
| OVL | `client/renderer/OverlayRenderer.java` |
| RSE | `procedures/race/RaceStatusEffectHandler.java` |

Race has **no ability key**: the only mod KeyMapping is `key.simpleraces.open_select`
(`init/SimpleracesModKeyMappings.java:24`). Everything is triggered by `key.attack` (melee hits) and by taking damage.

Actor setup for every clip (director, server side): `/classreset` (`command/ClassresetCommand.java:20-26` ->
`procedures/DeselectProcedure.java:18-25` -> `procedures/race/RaceStateCleanup.reset` `:140-188`, which also zeroes heat `:154,287-293`),
then `SelectedDragonProcedure.execute(player)` (`procedures/SelectedDragonProcedure.java:12-30`, max health 20; the public path
`network/RaceSelectionManager.applyRace` `:235-254` is private, case "dragon" `:241`), then set `keepRaceSkin = true`
(`RaceStateCleanup.java:159` clears it; skin is gated in `mixin/client/AbstractClientPlayerSkinMixin.java:25`;
`network/SetRaceSkinPreferenceMessage.java:29-30` sets it). Without that the dragon renders with the default player skin.

Combat engine on the filming pack is maledictom_combat: player blows land `windup` ticks after the click
(`player/attack/PlayerAttacks.java:555-575`, `target.invulnerableTime = 0` then `p.attack`), mobs use telegraphed attacks
chosen by distance every tick (`enemy/EnemyAttacks.java:110-200`). Iron sword = tier 0 -> plain combo (windup 6, arc r 2.8).

---

## dragon_feat - Inner Heat & Overheat (hud: true)

**Mechanics**
- Each melee hit the dragon deals adds 4 heat: `RLC:332-342` -> `applyHeat` `RLC:510-536`. At >= 100: overheated for 20 s, sound `RLC:526`.
- Hits taken add 2 heat but never start Overheat: `RLC:124-126`. No decay outside Overheat: `DRM:53-55`.
- While overheated every living attacker that damages the dragon is set on fire for 4 s: `RLC:120-123`.
- During Overheat: heat bar drains (`DRM:60-66`), 1 fire damage every 5 s (`DRM:74-76`), at the end heat 0 + extinguish (`DRM:77-87`).
- HUD: heat bar above the hotbar, overheat style + big flame icon (`OVL:104-141`), animated flame border (`OVL:81-82`),
  OVERHEAT effect icon (`RSE:32-33,57-60`, `effect/ModEffects.java:32`). In-world there is no overheat visual, so this clip needs the HUD.

**Trigger** two sword hits on a dummy foe after a warm-up that pre-loads 92 heat (23 hits on a NoAI cow, off camera).

**Visual evidence** heat bar 92 -> 96 -> overheat style + flame border + effect icon; then two zombies' first blows
make them burst into flames (they were never hit by the dragon).

**Location / set** `minecraft:eroded_badlands`, blue hour (time 13200), clear. Flat terracotta shelf, hoodoos to the west.
Prep: clear air, NoAI **wither skeleton** `sr_foe` (fire-immune on purpose: no flames on screen before the retaliation),
2 adult zombies `sr_amb` with AI held by hidden Slowness X (zombies, not husks: husk Hunger would add a HUD icon),
NoAI 1000 HP cow `sr_dummy` for the warm-up at dz 10.

**Actor** pos (0.5, 0, 0.5) yaw 180, iron sword, no armor, 20 HP.

**Action timeline (game s)** -30.5 tp to the dummy; -29.8 ... -3.4 23 attacks every 1.2 s; -2.4 dummy to the void; -1.8 tp back;
0.45 attack (hit ~0.75 -> 96); 1.65 attack (hit ~1.95 -> Overheat); 2.0 clear zombies' slowness; 2.35 look at them.
Zombies cross 3.2 blocks ~3.35 -> only `maul` fits (26-tick telegraph, 1.4 lunge) -> blows ~4.6-5.0.

**Shot list (output s)**

| out | camera | content |
| --- | --- | --- |
| 0.0-1.6 | east profile 3.4 m, 46->44 deg, slow push | dragon (left-centre) faces the wither skeleton; hit A |
| 1.6-3.4 | arc to the north-east "dirty single" past the foe, 38 deg | dragon face, hit B, HUD flips to Overheat |
| 3.4-5.0 | hold, then sweep round the east side (>= 3.2 m) | dragon turns west, zombies walk in |
| 5.0-7.4 | south side, two-shot, lookAt dragon offset west | maul telegraph, blow lands, zombie ignites |
| 7.4-9.0 | slight crane up | both burning zombies, dragon in centre |

**Stops** (out / game): 1 = 1.45 / 0.87 HUD bar at 96 % after hit A; 2 = 3.67 / 2.06 bar in overheat style, flame border + icon;
3 = 7.40 / 4.72 first zombie bursts into flames as its blow lands (**set from meta.json**).

**Slow motion** 0.6x open, 0.3x from out 2.4 (hit B), 1.0x walk-in, 0.4x from out 6.0 (blows).
**Focus** stop 0-1 actor chest, stop 2 `tag:sr_amb` (1.2 up).

**Risks**
- `OVL:69-73` draws the animated borders only on the first frame of each tick (`currentTick == lastRenderTick` return):
  at tickRate 5 / 30 fps the flame border strobes. Fix (remove the throttle) before filming, or disable ambient race effects.
- Heat persists between takes: the race must be re-applied after `/classreset` each take or the warm-up overshoots.
- A taken hit before hit B only shifts the bar (+2), never triggers Overheat early - safe. Zombie blow timing is random
  within ~0.4 s (attack weights) - stop 3 must be re-timed after take 1; fallback `/damage @s 2 minecraft:mob_attack by @e[tag=sr_amb,limit=1,sort=nearest]`.
- Config on the filming PC must match CFG (heat per attack 4, max 100, overheat 20 s).
- GUI scale 5-6 at the 2560x1440 framebuffer so the bar is legible when the viewer shows the clip ~640 px wide.

**Viewer text** -> textFixes `gui.simpleraces.ponder.dragon_feat.*` (Building Heat / Overheat / Burning Retaliation).

---

## dragon_pros - Draconic Scales (hud: false)

**Mechanics**
- Fire/lava (`DamageTypeTags.IS_FIRE`) damage x0.5: `RLC:115-118`, predicate `RLC:461-463`. The dragon still catches fire.
- Every direct melee hit ignites the target for 4 s when `drak_fire` (default true) or overheated: `RLC:336-340`.
- (Not shown: higher jump 0.57 / fall <= 4 blocks negated, `DRM:168-180`.)

**Trigger** walk through a fire band, then one sword hit.

**Visual evidence** dragon steps out of the flames burning and keeps going; the vindicator bursts into flames on the
blow and burns to death ~2 s later.

**Location / set** `minecraft:savanna_plateau`, sunset (12300), warm. 9x14 flat grass strip; prep places a 7x2 fire band
at dz 0..1 (doFireTick false), NoAI vindicator `sr_vin` (8 HP, iron axe, faces the dragon) at dz -4.2, doMobLoot false.

**Actor** pos (0.5, 0, 4.5) yaw 180, iron sword, 20 HP (no hidden resistance needed: ~3 HP lost to fire).

**Action timeline (game s)** 0.25 walk 1.55 s (in fire ~0.9-1.5); 1.95 attack (hit ~2.27); 2.6 back-step 0.25 s; 3.05 look at the foe; death ~4.35.

**Shot list (output s)**

| out | camera | content |
| --- | --- | --- |
| 0.0-1.6 | low (0.45 m) front-right, 40->44 deg, backing off | dragon walks through the wall of fire toward camera |
| 1.6-2.5 | rise and swing to east profile | dragon stops, vindicator enters frame |
| 2.5-3.7 | profile two-shot, push 42->38 deg | the blow; foe ignites |
| 3.7-5.3 | crane up behind the dragon's right shoulder | foe burning |
| 5.3-8.2 | over-the-shoulder, lookAt foe | foe collapses in flames, smoke poof |

**Stops** 1 = 2.03 / 1.62 dragon emerges burning; 2 = 3.81 / 2.32 foe ablaze right after the blow;
3 = 6.45 / 4.35 foe dies from the fire (**set from meta.json**).

**Slow motion** 0.8x walk, 0.35x out 2.2-4.1 (the blow), 1.0x, 0.5x from out 5.6 (death).
**Focus** stop 0 actor, stop 1 `tag:sr_vin`, stop 2 fixed pos (0.5, 0.6, -4.2).

**Risks** foe HP must equal blow damage + 2 (dies on impact -> raise HP; survives the fire -> lower HP);
config `drak_fire` must stay true on the filming PC; fire must sit on solid blocks; back-step kept short so the dragon
does not re-enter the band.

**Viewer text** -> `gui.simpleraces.ponder.dragon_pros.*` (Draconic Scales / Searing Blows / Up in Flames).

---

## dragon_cons - Water Aversion (hud: false)

**Mechanics**
- Only `player.isInWater()` counts - rain does nothing: `DRM:92`.
- First wet tick starts a 100-tick grace (`DRM:33,99-103`), then `hurt(generic, 1.0)` every 20 ticks (`DRM:34,106-110`).
- Leaving the water clears both tags immediately: `DRM:92-95`. Heat is untouched by water.
- (HUD-only extra: frost vignette alpha = exposure/100, `OVL:482-495`.)

**Trigger** walk into 1-block-deep water, stand, climb out.

**Visual evidence** splash on entry, 5 calm seconds, red hurt flash, the dragon turns and climbs out, a second flash
if still wet, then nothing on the bank.

**Location / set** `minecraft:frozen_river`, sunrise (23300), cool. Prep: snow bank dz -4..0, 7x8 channel (gravel floor dy -2,
water dy -1, air above) so depth is identical every take; randomTickSpeed 0 so it cannot freeze. Weather clear on purpose.

**Actor** pos (0.5, 0, -1.5) yaw 0, empty hands, 20 HP.

**Action timeline (game s)** 0.35 walk 1.15 s (first wet tick ~1.2); 2.9 / 4.6 looks down and up; first damage ~6.2;
6.4 turn back; 6.75 walk + jump 0.95 s (second damage ~7.2 if still wet); on the bank ~7.6.

**Shot list (output s)**

| out | camera | content |
| --- | --- | --- |
| 0.0-2.0 | low over the water, front-right, 46->42 deg | dragon steps down into the river |
| 2.0-4.6 | slow orbit to the left side at water level (time-lapse 1.5x) | waiting, looking at the water |
| 4.6-6.3 | push-in close-up 36->34 deg | hurt flash |
| 6.3-8.4 | crane up and back | turns, climbs out, safe on the snow |

**Stops** 1 = 1.78 / 1.60 wading, no damage yet; 2 = 5.63 / 6.22 first hurt flash (first wet tick + 5.00 s);
3 = 7.88 / 8.05 on the bank, no more damage.

**Slow motion** 0.9x, 1.5x grace (out 2.0-4.7), 0.4x hurt (out 4.7-6.33), 1.0x exit.
**Focus** stop 0 actor legs (0.4 up), stops 1-2 actor chest.

**Risks** the first wet tick may shift by a few ticks with the step-down - read it from meta.json and set stop 2 to it + 5.00 s;
water-exit with jump against the bank must be tested; HUD variant possible after the OVL strobe fix.

**Viewer text** -> `gui.simpleraces.ponder.dragon_cons.*` (Water Aversion / Scalding Water / Get Out to Stop It).
