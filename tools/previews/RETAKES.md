# Retakes for the next filming session

Updated 16 December 2026. Of 48 clips, 40 now use in-game footage. Eight still use the original 4x4 sprite sheets.
Three await filming and five need a new take. All nine Warlock, Cyclops and Selenite clips were filmed again.

`python3 tools/previews/film.py todo` films every clip that has no take in `takes.json`, which is exactly these eight.
Add `--preview` first for a fast check run, and `--rescout` where the set itself was the problem. After a take, look
at `review/<clip>_take_<N>.jpg`, then run `encode.py batch --only <clip>` and check `review/<clip>_sheet.jpg`. The
paused stops must show what their callout says, and the hearts, mobs and hits must agree with the text.

## Not filmed yet (placeholder)

| clip | note |
|---|---|
| `gargoyle_cons` | HUD clip. Set: `from [14200, 0, 3300]`, radius 56. |
| `halfdead_cons` | HUD clip. The actor died in an earlier attempt: hidden Resistance IV and Fire Resistance are in prep now. |
| `human_pros` | HUD clip. Set: `skip 1, radius 64, allowWet 0.03`. |

## Takes rejected after review (placeholder until refilmed)

These takes contradict their callouts or carry debug overlays. Their frames are kept in `frames/`.

| clip | rejected take | why | for the next take |
|---|---|---|---|
| `aracha_cons` | take_1 | The blaze fireball misses. She never burns, and the HUD shows 8 full hearts on all 237 frames, so all three cards are contradicted. A soul-fire block fills the right side from frame 135. | She stood a block below her mark: fix the floor or anchor height, or aim lower. Check that the hearts actually drop (16, then 8.5, then 2.5 HP). Keep her above the HUD band and away from the soul soil near local (3, 0, 2). |
| `dragon_feat` | take_1 | The Chloride FPS counter and the "Dynamic FPS disabled" toast are baked into every frame (filmed before the director hid them). Frames 0-212 are night-dark. | Shoot at golden hour (time 11800, already in the scene). Stop 0 needs a visible heat-gauge change, and the wither skeleton must not block the actor around frames 90-130. |
| `gargoyle_pros` | take_1 | Spirewing Glide never fires (a standing hop), and the actor never reaches the brute. The last 58 % shows an empty field. | Confirm the Spirewing stance before t=0: the airborne trident hit at t=-3.5 s comes with an aim-snap warning. Keep forward input through the double jump. Sneaking from 3.1 s stops the walk-off. |
| `merfolk_cons` | take_1 | The water-edge hop falls about 5 blocks short. The merfolk never reaches land and is off screen for frames 70-200. | Prep was changed (strip z -3..8, air up to dy 6). Verify the hop lands on the sand in a preview run. Fix the aim snap at 3.3 s. |
| `serpentin_pros` | take_1 | No vindicator falls (the callout says two blows). The first 2 s show only tree trunks, and a black trunk covers frames 183-224. | Release the vindicators' AI earlier or summon v1 within 2.5 blocks so both blows land. Keep the dark-oak trunks out of the camera path. |

## Shipped, but worth a retake

These are trimmed or re-stopped in `takes.json` and read well enough, but each misses part of its promise.

| clip | what is missing |
|---|---|
| `mechari_cons` | The axe blow never lands: hearts stay 8/8, so "a single blow nearly empties all 8 hearts" is only stated. Start the brute closer. |
| `serpentin_cons` | Neither twin dies, and one blow lands on each, not two. vB is still alive in the camera path from frame 166, so the clip ends there. |
| `werewolf_pros` | The pen gate was open: the sheep dies off screen, so the clip ends at 4.1 s on a bleed tick. The scene now closes the gate. |
| `fairy_cons` | The zombie swings from about 4 blocks away and never hits her. The actor was off her mark. |
| `dragon_cons` | He never climbs out of the water, and the middle 4 s are murky even with the exposure lift. The scene is now set in daylight (time 1200). |
| `orc_pros` | Only one vindicator appears (`tag:mid` was not found), and it survives the cleave. |
| `merfolk_pros` | No drowned visibly dies. The clip ends before the slow-motion close-up, which hid the merfolk. |
| `halfdead_feat` | The weak zombies and the victim are not killed. Dark dusk take, readable only with the gamma 1.79 lift. |
| `human_cons` | The punch does no visible damage. The zombie hides the human for about 1 s during the camera pass. |
| `elf_feat` | A birch trunk fills the right half during the deflection (the take predates the clearing fill). |
| `aracha_pros` | She ends hanging at the lip: the clip is trimmed at 186 because the wall top hides her afterwards. |
| `dragon_pros` | From frame 140, smoke from the fire band renders as large brown squares over the dragon. |
