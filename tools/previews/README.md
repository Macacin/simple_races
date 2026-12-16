# Preview videos

The race screen plays one short clip per race and section (`feat`, `pros`, `cons`): 48 clips, named after
`PreviewId` in `RaceSkillPreviewRenderer.java`. They are filmed in game by the Preview Director on the filming PC and
encoded on the Mac into `src/main/resources/assets/simpleraces/previews/`.

| file | role |
|---|---|
| `scenes/<clip>.json`, `SCENE_FORMAT.md` | what to film: actor, actions, camera, stops, focus, grade |
| `dctl.py` | remote control of the Director: `run` a scene, `pull` a take, `status`, `log` |
| `scout.py`, `film.py` | location scouting and unattended filming (film.py also pulls the take and records it) |
| `encode.py` | take -> `<clip>.json`, `<clip>_720.srv`, `<clip>_360.srv` (verified) + contact sheet |
| `verify/SrvVerify.java` | decodes every `.srv` with the mod's JCodec and compares it with ffmpeg |
| `takes.json` | the chosen take per clip; `encode.py batch` rebuilds every clip from it |
| `frames/`, `build/` | pulled takes, work files, compiled verifier (git-ignored) |
| `review/` | contact sheets (never shipped in the mod) |

## Pull -> encode -> review

From the repository root:

```sh
python3 tools/previews/dctl.py run orc_feat --take 3       # film; prints the result with the take dir
python3 tools/previews/dctl.py pull out/orc_feat/take_3 tools/previews/frames/orc_feat/take_3
python3 tools/previews/encode.py encode tools/previews/frames/orc_feat/take_3
open tools/previews/review/orc_feat_sheet.jpg
```

`film.py orc_feat` does the filming and the pull unattended (scouting a location first if needed) and records the take
in `takes.json`; then `encode.py batch --only orc_feat` encodes it.

`encode` refuses takes that ended with an error (`--force` encodes them anyway) and prints warnings for preview takes,
director warnings, late frames (stutter), focus points that are off screen and frames that are not 16:9 (centre crop).
Nothing is installed unless both renditions pass the checks and the verifier.

On the contact sheet (`review/<clip>_sheet.jpg`), check:

- the header: size and kbit/s per rendition, IDR frames, stops / poster / loop / focus, verifier PSNR and decode
  time, warnings;
- the large panels: every stop and the poster, the frames the player pauses on, with the focus ring drawn from the
  stop's `u`, `v`, `r`;
- the frame grid (every n-th frame plus every special frame, labelled `STOP n`, `POSTER`, `IDR`, `LOOP>`,
  `<LOOP END`): a good loop end flows into the loop start.

The sheet is decoded from the encoded 720p stream with the player's colour conversion, so it shows what the game shows.
When the take is good, record it (film.py already does): `"orc_feat": "frames/orc_feat/take_3"` in `takes.json`.

### Trim, loop, poster

- `--in F` / `--out-frame F` trim the take in source frames (`f_00012.jpg` is 12; `--out-frame` is the first frame
  dropped). Stops must stay inside the trim.
- `--loop A:B` (B exclusive) and `--poster F` are output frames, as numbered on the contact sheet. A scene may also set
  `"loop": [start, end]` and `"poster": t` in seconds. Defaults: the whole clip, and the first stop.
- Frame 0, every stop, the loop start and the poster are forced IDR frames, so the player can jump to them by
  starting a fresh decoder there. Where two of them (or the last one and the end of the clip) are more than `keyint`
  frames apart, encode.py adds evenly spaced IDRs, so no GOP is longer than `keyint`. x264 adds none of its own.

### takes.json

```json
{
  "orc_feat": "frames/orc_feat/take_3",
  "dwarf_feat": {"take": "frames/dwarf_feat/take_2", "in": 12, "outFrame": 282, "loop": "0:240", "poster": 40,
                 "grade": "cave", "crf720": 27}
}
```

Paths are relative to `tools/previews`. Object keys: `take` (required), `in`, `outFrame`, `stops`, `focus`, `loop`
(`"A:B"` or `[A, B]`), `poster`, `grade`, `exposure`, `force`, and the codec settings `crf720`, `crf360`,
`maxrate720`, `maxrate360`, `bufsize720`, `bufsize360`, `keyint`, `refs`, `preset`. film.py writes the plain path of a
new take, which drops the settings of an earlier take: add them again if they still apply.

`stops` replaces the director's three stops (source frame numbers, before `in` is subtracted), for example when a trim
would cut one or a stop shows the wrong moment. A stop that moved loses the director's focus; give it in `focus`:
`[{"stop": 2, "u": 0.48, "v": 0.55, "r": 0.18}]` (0-based stop index, `u`/`v` from the top left of the frame, `r`
relative to its height). A `focus` entry also replaces the director's focus of a stop that did not move.

```json
"aracha_pros": {"take": "frames/aracha_pros/take_1", "outFrame": 186, "stops": [73, 132, 166],
                "focus": [{"stop": 1, "u": 0.548, "v": 0.41, "r": 0.14}, {"stop": 2, "u": 0.426, "v": 0.9, "r": 0.095}]}
```

## Commands

```
encode.py encode <take_dir> [--clip ID] [--in F] [--out-frame F] [--grade G] [--exposure G] [--loop A:B] [--poster F]
encode.py batch [--only a,b]        re-encode every take in takes.json, then the size table
encode.py sheet <sheet.jpg> <clip>  placeholder from an old 4x4 sprite sheet
encode.py sheets [--only a,b]       placeholders for every old sheet (skips clips that have real footage installed)
encode.py report                    size table of the output folder
encode.py verify [file.srv ...]     verifier only (default: every .srv in the output folder)
encode.py selftest                  colour round trip through the whole pipeline (output in build/selftest)

common: --out DIR  --crf720 N --crf360 N  --maxrate720 K --maxrate360 K  --bufsize720 K --bufsize360 K
        --keyint K  --refs N  --preset P  --grade G  --min-psnr DB  --no-verify  --keep-temp
        --review/--no-review  --review-dir DIR  --force
```

Grades (scene `"grade"`, `--grade`, or `takes.json`): `none`, `neutral`, `warm`, `cool`, `night`, `dusk`, `cave`,
`nether`, `end`, `dramatic`; unknown names fall back to `neutral`. They are subtle on purpose: a light vignette,
a monotonic curve that keeps the black point and never pulls the toe down, tinted shadows by lifting a channel's toe
(never by pushing the others down), colour balance in mids/highlights only, and a luma-preserving saturation change.

Exposure (`exposure.py`): shader footage of night, cave and dusk scenes comes out with a median luma of 0.04-0.09,
too dark to read in a small preview. A take whose median (every 10th frame) is below 0.12 gets one constant gamma
lift towards 0.17, capped at gamma 2.1, as an 8-bit curve in front of the grade (no per-frame auto exposure, which
would pump). The toe below 1 % is linear, so the blacks stay black. `"exposure"` in `takes.json`, `--exposure` or the
scene's `"exposure"` (a gamma; `1` switches it off) beats the measured value; `python3 tools/previews/exposure.py
frames/<clip>/take_N` prints the median and the gamma. The lift costs bits: `halfdead_feat` (gamma 1.79) takes about
800 KB for both renditions, against about 430 KB without the lift.

## Output (what the player reads)

`<clip>.json` (one top-level key per line; this is the real `orc_feat`):

```json
{
  "clip": "orc_feat",
  "version": 1,
  "fps": 30,
  "frames": 300,
  "duration": 10.0,
  "renditions": [{"file": "orc_feat_720.srv", "width": 1280, "height": 720}, {"file": "orc_feat_360.srv", "width": 640, "height": 360}],
  "keyframeInterval": 60,
  "stops": [32, 194, 276],
  "focus": [{"stop": 0, "u": 0.3659, "v": 0.4473, "r": 0.2726}, {"stop": 1, "u": 0.4124, "v": 0.4287, "r": 0.3443}, {"stop": 2, "u": 0.4648, "v": 0.4726, "r": 0.2452}],
  "loop": {"start": 0, "end": 300},
  "poster": 32,
  "hud": false
}
```

Frames are 0-based, `loop.end` is exclusive, `focus` has at most one entry per stop (`u`, `v` in 0..1 from the top
left, `r` relative to the frame height, 0.02..0.5: the range `PreviewClip` accepts; the encoder clamps to it). `hud`
is true when the scene shows the player HUD (`"hud": true` in the scene): the hearts, hotbar and race bars along the
bottom are part of what the clip proves, so the player keeps its callout cards above that band.

`<clip>_<height>.srv`, big-endian:

| bytes | field |
|---|---|
| 0 | `"SRV1"` |
| 4 | u16 version = 1, u16 flags = 0 |
| 8 | u16 width, u16 height, u16 fpsNum, u16 fpsDen |
| 16 | u32 frameCount |
| 20 | u16 gopSize (nominal keyframe interval), u16 reserved = 0 |
| 24 | index: frameCount x (u32 absolute offset, u32 size; bit 31 of size = keyframe) |
| ... | payload: one Annex-B access unit per frame, back to back |

Every access unit starts with an AUD; keyframes carry SPS + PPS + IDR. H.264 High, 4:2:0 8-bit, no B-frames (decode
order = display order), one slice per frame, 4 reference frames (`--refs`), BT.709 limited (TV) range, VUI tags set.
Chroma is centre-sited (`chroma_sample_loc_type` 1, signalled in every clip): each chroma sample lies halfway between
two luma columns and two luma rows, not on the even columns as with the MPEG-2 ("left") siting that H.264 assumes when
nothing is signalled. No GOP is longer than `gopSize` (= `keyframeInterval` in the json).

## Size budget

The budget is 60-70 MB for all 48 clips with both renditions (MB = 2^20 bytes, here and in `encode.py report`). With
the scenes' average length of 8.5 s that is about 1.2-1.4 Mbit/s for 720p and 360p together; the 360p rendition takes
about a fifth of it.

x264 runs in CRF mode with a VBV cap per rendition. The CRF sets the quality of calm footage. Busy footage (fire,
particles, foliage while the camera moves) would cost two to three times as much at the same CRF, so for those clips
the cap decides both size and quality.

Defaults: **CRF 32 with a 2000k cap (4000k buffer) at 720p, CRF 32 with a 600k cap (1200k buffer) at 360p**. With
them the 42 real takes filmed so far projected to **64.3 MB** for 48 clips. After the review rejected six of them,
the 36 shipped takes project to **63.1 MB**; the mod holds 52.1 MB now, with 12 placeholders (`encode.py report`,
7 December).

How the defaults got there, at 720p on eight real takes. Each cell is KB per clip / VMAF against the lossless graded
source:

| clip | content | CRF 28, cap 1500k | CRF 30, cap 2000k | CRF 31, cap 2000k | **CRF 32, cap 2000k** |
|---|---|---|---|---|---|
| dragon_cons | dark, water | 588 / 87.4 | 469 / 85.3 | 420 / 83.8 | 378 / 82.3 |
| dragon_feat | night, HUD | 901 / 94.4 | 706 / 92.5 | 630 / 91.5 | 564 / 90.3 |
| dragon_pros | fire, foliage, fast camera | 1655 / 54.5 | 2194 / 64.0 | 2169 / 64.1 | 2127 / 64.0 |
| elf_feat | forest | 1690 / 80.5 | 1826 / 83.1 | 1604 / 79.9 | 1412 / 76.2 |
| elf_pros | night forest | 1010 / 84.0 | 786 / 78.9 | 698 / 75.8 | 624 / 73.0 |
| orc_feat | badlands, golden hour | 1244 / 87.3 | 973 / 83.2 | 867 / 80.9 | 779 / 78.3 |
| fairy_pros | crop field from above | | 2462 / 61.7 | 2446 / 61.7 | 2381 / 61.2 |
| human_feat | village yard, golden hour | | 2087 / 81.2 | 1796 / 78.0 | 1555 / 74.5 |
| **720p size, first six clips** | | 102 % | 100 % | 92 % | 85 % |
| **VMAF mean / worst, first six** | | 81.4 / 54.5 | 81.2 / 64.0 | 79.3 / 64.1 | 77.3 / 64.0 |
| **48 clips projected** | | | 71.0 MB (23 takes) | 73.8 MB (34 takes) | 64.3 MB (42 takes) |

The trade-off:

- The budget allows about 1.1 Mbit/s at 720p on average, and the clips are very uneven. A dark clip reaches VMAF 82
  with 0.37 Mbit/s, while `dragon_pros` still runs into a 3000k cap (CRF 30: 3235 KB, VMAF 75.1).
- CRF 28 with a 1500k cap (the first calibration, made on one calm take) starves the busy clips: `dragon_pros` scores
  54.5 and is visibly smeared while the camera moves.
- The 2000k cap lifts the busy clips to VMAF 61-64. The cap decides there, so CRF 30, 31 and 32 give them about the
  same size and quality. At CRF 32, three of the 42 real takes run into the 720p cap (`dragon_pros`, `fairy_feat`,
  `fairy_pros`); at CRF 31 there were five.
- Everything else is CRF-limited, so the CRF sets the total. Each CRF step takes 10-14 % off a calm clip's size and
  costs it 0.9-3.7 VMAF points at 720p (the most on foliage and at night). CRF 30 projected 71.0 MB on the first 23
  takes and CRF 31 brought those to 65.4 MB, but the next eleven (jungle, cherry grove, under water, dark forest,
  caves) were busier and the projection rose to 73.8 MB. Hence CRF 32 for both renditions.
- The 360p rendition moves with the 720p one: it is about a fifth of the bytes, and a CRF step trades about the same
  there (CRF 31 to 32: 8 % fewer bytes for 2.3 VMAF points on average, 76.0 to 73.6 on the eight clips). The player
  picks 360p for previews up to 400 px tall, so its artefacts are not scaled down. 360p VMAF is measured at 360p, so
  compare it only within the rendition.
- CRF 29 with a 2000k cap is better on every calm clip than CRF 30, but costs 9 % more at 720p.
- A cap of 3000k would let `dragon_pros` reach 75, at about 1 MB more for its 720p file alone. The budget cannot pay
  that for every busy clip; give a key clip `"maxrate720": 3000` in `takes.json` instead.
- Uncapped, the same CRF spends wildly different amounts per clip. `elf_feat` at CRF 28 is 2389 KB, VMAF 88.7, so
  without a cap a few busy scenes would decide the total.
- Earlier ladder on the calm `orc_feat` take (720p, uncapped, KB per 10 s / VMAF): CRF 23 2700 / 94.5, CRF 25
  1979 / 92.3, CRF 26 1718 / 90.9, CRF 27 1492 / 89.4, CRF 28 1299 / 87.6. The spec's CRF 23 would cost about
  155 MB for 48 clips.
- By eye, at 1:1, neighbouring CRFs are hard to tell apart (30 and 31 on `orc_feat` frame 150 and `elf_pros` frame
  120, 31 and 32 on `elf_feat` frame 110). All of them lose things the source has, and no CRF inside the budget brings
  them back: grass and dirt textures are smoothed, the pixel-art texture of a mob that moves late in a GOP turns into
  a blur (the ravager's head in `orc_feat`), and dark textures go flat at night. The paused stops are IDR frames,
  which x264 codes with a lower quantiser than P-frames (ipratio 1.4), so they stay sharp.
- `refs 4` instead of veryslow's 16 costs +0.6 % size (VMAF 89.25 against 89.36). A 720p JCodec decoder then holds
  about 9.5 MB of frames instead of 32 MB.
- `keyint 60` (2 s): `keyint 120` would save 3 %, and only the forced IDRs would save 4.6 %. But seeking (and the
  player's resume after a rendition switch) means decoding from the previous IDR, up to 59 frames or about 1 s at
  720p, and that time doubles with 120.
- encode.py plans every IDR itself (see "Trim, loop, poster"). x264's own keyint counter used to put an IDR 1-12
  frames before a forced one (frames 60 and 61 in `dragon_pros`), an I-frame that almost nothing referenced. The
  number of IDRs is the same either way, but the evenly spaced ones are used better: on two takes the planned layout
  was 1.0-1.4 % smaller at the same PSNR (`dragon_pros`, capped) and 1.0-1.6 % bigger for 0.16-0.2 dB more PSNR
  (`werewolf_cons`, CRF-limited), so the size budget does not change.
- `veryslow` against `slower`: slower is 6 % bigger at the same CRF, and the encode time does not matter here.

Use `encode.py report` for the current table. It projects the 48-clip total from the real clips installed so far
(placeholders are marked `*` and left out of the projection). If the full set runs over 70 MB, these are the next
steps (`encode.py batch` options, or `DEFAULTS` in encode.py):

- `--crf720 33 --crf360 33`: another 10-13 % off the calm clips, for roughly 2-4 VMAF points (not measured at 33).
- `--maxrate720 1800 --bufsize720 3600`: measured at CRF 31, 4.3 % off the eight clips at 720p, almost all of it on
  the capped clips, which lose about 3 points (`dragon_pros` 60.6, `fairy_pros` 58.9).

For a single clip, set `crf720` / `maxrate720` (and the 360p pair) in its `takes.json` entry instead of changing the
defaults.

## Verifier, and what the player must do the same way

`encode.py` runs `verify/SrvVerify.java` after every encode. It is compiled on the fly into `build/verify` against
`build/relocated/jcodec-h264-0.2.5-simpleraces.jar`, which comes from `gw --offline relocateJcodec`; encode.py runs
that task itself when the jar is missing. Per file the verifier does the following:

- checks the container (header, contiguous index, keyframe flags) and the stream rules above (AUD first, SPS + PPS
  before every IDR, one slice, I/P only, High 4:2:0 8-bit);
- decodes every frame with JCodec, using a fresh decoder per GOP, and compares it with ffmpeg's decode. The run fails
  below 38 dB PSNR (luma or chroma). In practice the two are bit-exact;
- times the decode and a plain-Java BT.709 limited-range YUV to RGBA conversion;
- checks that no decoder thread is left alive.

Every placeholder and every real take encoded so far decodes bit-exactly. Decode times on this Mac (Apple Silicon,
8 cores, measured while other jobs kept it busy, best of two passes) are as follows. At 720p JCodec needs 9-25 ms per
frame, with a median of 14.5 ms on placeholders and 15-18 ms on real takes (busy clips tend to be slower). Under heavy
load (load average above 20) single files took 30-90 ms; `merfolk_pros` went from 91 to 23 ms when re-timed. At 360p
it needs 2.2-6.6 ms, median 3.7-4.6 ms. The YUV to RGBA conversion adds about 3.5 ms at 720p and 0.9 ms at 360p.
Playing 720p at 30 fps therefore takes about 0.55-0.65 of a core, so decode on a worker thread, and expect it to fall
behind when the game itself keeps every core busy.

What the player has to know about JCodec 0.2.5:

- `H264Decoder.decodeFrame(ByteBuffer, byte[][])` unescapes NAL units **in place**: it rewrites the buffer it is
  given. Decoding the same bytes twice (a loop restart, a seek, a cached access unit) feeds it corrupted data, which can
  make it spin forever in `CABAC.readRefIdx`. Give it a fresh copy of the access unit every time.
- Use one decoder per GOP: create a new `H264Decoder` at the keyframe you start from and never carry one across an
  IDR.
- The constructor creates a fixed thread pool (field `tp`). Its threads only start for frames with more than one
  slice, which these streams never have. The verifier still sets `threaded = false` and calls `tp.shutdownNow()` by
  reflection.
- Output planes are signed bytes (`value = (b + 128) & 0xFF`), with the stride from `getPlaneWidth(i)`. Buffers:
  `y = new byte[align16(w) * (align16(h) + 16)]`, `u` and `v` are a quarter of that each.
- Colour: BT.709 limited range, in fixed point:
  `Y' = 1192 * (y - 16) + 512`, `R = (Y' + 1836 * v') >> 10`, `G = (Y' - 218 * u' - 546 * v') >> 10`,
  `B = (Y' + 2163 * u') >> 10` with `u' = u - 128`, `v' = v - 128`, each clamped to 0..255 (`SrvVerify.toRgba`).
- Chroma siting is centre, in both directions: output column `x` blends chroma column `j = x >> 1` 3:1 with its
  neighbour on the same side (`j - 1` for even `x`, `j + 1` for odd `x`, edges repeated), and rows likewise. Taking
  column `j` as it is on even columns (MPEG-2 siting) shifts all colour half a luma pixel to the left.
  `SrvVerify.toRgba` takes the nearest chroma sample: it only times the conversion.

## Placeholders

`encode.py sheets` turns each old 4x4 sprite sheet (`textures/previews/<clip>.jpg`, 16 frames of 640x360) into a
3.2 s clip: 30 fps, each sheet frame held for 0.2 s, with a two-frame crossfade into the next (the last one fades into
the first). Stops are on sheet frames 2, 8 and 13 (output frames 12, 48, 78), with no focus, the loop over the whole
clip, and the poster on the first stop. `sheets` skips any clip whose installed json is real footage, unless `--force`
is given. Placeholders are recognised by that layout (96 frames, stops 12/48/78, no focus).

Placeholders use their own rate settings (`PLACEHOLDER_RATE` in encode.py: CRF 28 / 29 with 1500k / 450k caps), so
they do not change when the defaults for real footage do. A new sheet frame every 0.2 s acts like a scene cut, so the
busier sheets run into the cap: 290-960 KB per clip, about 35 MB for all 48. They are temporary, and every committed
version stays in the git history. `--crf720 32 --crf360 33` makes them about 40 % smaller (tested on three sheets).

## Requirements

- Python 3 with numpy and Pillow.
- ffmpeg/ffprobe with libx264, from PATH or `/opt/homebrew/bin` (or set `SR_FFMPEG` / `SR_FFPROBE`).
- A JDK 17+ for the verifier: `SR_JAVA_HOME`, else Gradle's JDK 21 in `~/.gradle/jdks`, else `JAVA_HOME`.
- Gradle for `relocateJcodec` (`gw --offline relocateJcodec` by hand): encode.py runs the distribution the wrapper
  downloaded to `~/.gradle/wrapper/dists` (8.14.3 preferred), else `gradle` from PATH; `SR_GRADLE` overrides it.
