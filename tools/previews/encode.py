#!/usr/bin/env python3
"""Encodes the race ability preview videos for the in-game player (Mac side of the Preview Director pipeline).

A take filmed by the Preview Director (f_00000.jpg, f_00001.jpg ... + meta.json) becomes

    src/main/resources/assets/simpleraces/previews/<clip>.json      fps, frames, stops, focus, loop, poster, renditions
    src/main/resources/assets/simpleraces/previews/<clip>_720.srv   1280x720 H.264 + per-frame index ("SRV1")
    src/main/resources/assets/simpleraces/previews/<clip>_360.srv   640x360, same format
    tools/previews/review/<clip>_sheet.jpg                         contact sheet for review (never in mod resources)

Right after encoding, every .srv is decoded with the JCodec copy the mod ships (verify/SrvVerify.java, a fresh
decoder per GOP) and compared with ffmpeg's decode of the same stream; the run fails below 38 dB PSNR and nothing is
installed. See README.md for the whole flow:

    python3 tools/previews/dctl.py run orc_feat --take 2
    python3 tools/previews/dctl.py pull out/orc_feat/take_2 tools/previews/frames/orc_feat/take_2
    python3 tools/previews/encode.py encode tools/previews/frames/orc_feat/take_2
    open tools/previews/review/orc_feat_sheet.jpg
    then add "orc_feat": "frames/orc_feat/take_2" to tools/previews/takes.json so `batch` can rebuild it

Commands
    encode <take_dir> [--clip ID] [--in F] [--out-frame F] [--grade G] [--exposure G] [--loop A:B] [--poster F]
    sheet <sheet.jpg> <clip>   placeholder clip from an old 4x4 sprite sheet (2560x1440, 16 frames of 640x360)
    sheets [--only a,b]        placeholders for every old sheet; clips with real footage installed are skipped
    batch [--only a,b]         re-encode every take listed in takes.json
    report                     size table of everything in the output folder
    verify [file.srv ...]      JCodec verifier only (default: every .srv in the output folder)
    selftest                   colour round trip: encode test patches, decode them like the player, compare

Encoding options (all commands that encode)
    --out DIR                  output folder (default: the mod's assets/simpleraces/previews)
    --crf720 / --maxrate720 / --bufsize720, --crf360 / --maxrate360 / --bufsize360   (kbit/s; defaults below)
    --keyint K (60)  --refs N (4)  --preset P (veryslow)  --min-psnr DB (38)  --no-verify  --keep-temp
    --review / --no-review     contact sheet (default: on for takes, off for placeholders)

Frame numbers: --in / --out-frame count source frames (f_00012.jpg is 12; out-frame is the first frame NOT kept).
--loop START:END (END exclusive) and --poster use output frame numbers, as printed on the contact sheet. A scene may
set "loop": [start, end] and "poster": t in seconds, like "stops"; defaults are the whole clip and the first stop.
Every stop, the loop start and the poster are forced IDR frames; evenly spaced IDRs fill any gap longer than --keyint,
and x264 adds none of its own (Plan.keyframes).

Grades (scene "grade"): none, neutral, warm, cool, night, dusk, cave, nether, end, dramatic; unknown = neutral.

Exposure (exposure.py): a dark take (median luma below 0.12, as night, cave and dusk shots with shaders come out) gets
one constant gamma lift towards a median of 0.17 in front of the grade. takes.json "exposure", --exposure or the
scene's "exposure" (a gamma; 1 switches it off) beats the measured value.

takes.json may replace the director's "stops" (source frame numbers, e.g. after a trim) and give "focus" entries
({"stop": i, "u", "v", "r"}); a stop that moved loses the director's focus unless "focus" has one for it. A scene with
"hud": true is marked "hud": true in <clip>.json: the player keeps its callouts off the bottom HUD band.

Rate control (see README.md "Size budget"): x264 veryslow, CRF per rendition plus a VBV cap. The CRF decides the
quality of calm footage; the cap decides size and quality of busy shots (fire, particles, foliage in motion) and keeps
48 clips near the 60-70 MB budget. A clip that needs more can get its own crf/maxrate in takes.json.

Tools: ffmpeg/ffprobe from PATH or /opt/homebrew/bin (SR_FFMPEG, SR_FFPROBE); a JDK 17+ for the verifier
(SR_JAVA_HOME, else the Gradle-provisioned JDK 21, else JAVA_HOME); Gradle runs relocateJcodec when
build/relocated/jcodec-h264-0.2.5-simpleraces.jar is missing (SR_GRADLE overrides the Gradle command).
"""

from __future__ import annotations

import argparse
import json
import math
import os
import re
import shlex
import shutil
import struct
import subprocess
import sys
import time
import zipfile
from dataclasses import dataclass, field
from pathlib import Path
from typing import Callable, Iterator, Optional

try:
    import numpy as np
    from PIL import Image, ImageDraw, ImageFont
except ImportError as exc:  # pragma: no cover
    sys.exit("encode.py needs numpy and Pillow (%s)" % exc)

import exposure  # tools/previews/exposure.py (the script's own folder is on sys.path)

HERE = Path(__file__).resolve().parent
REPO = HERE.parents[1]
ASSETS = REPO / "src" / "main" / "resources" / "assets" / "simpleraces"
DEFAULT_OUT = ASSETS / "previews"
OLD_SHEETS = ASSETS / "textures" / "previews"
PREVIEW_ENUM = REPO / "src" / "main" / "java" / "net" / "simpleraces" / "client" / "gui" / "RaceSkillPreviewRenderer.java"
REVIEW = HERE / "review"
BUILD = HERE / "build"
TAKES = HERE / "takes.json"
VERIFY_SRC = HERE / "verify" / "SrvVerify.java"
JCODEC_JAR = REPO / "build" / "relocated" / "jcodec-h264-0.2.5-simpleraces.jar"
JCODEC_JAR_DIRECTOR = REPO / "build-director" / "relocated" / "jcodec-h264-0.2.5-simpleraces.jar"

RENDITIONS = ((1280, 720), (640, 360))  # (width, height); files are <clip>_<height>.srv
FOCUS_R = (0.02, 0.5)  # focus radius range PreviewClip accepts (relative to the frame height)
SWS_FLAGS = "lanczos+accurate_rnd+full_chroma_int+full_chroma_inp"
# 4:2:0 chroma siting: centre, each chroma sample halfway between two luma columns and two luma rows (H.264
# chroma_sample_loc_type 1). It is swscale's default, pinned here so that another ffmpeg cannot change it silently, and
# signalled in every clip's VUI (the placeholders signalled nothing, which in H.264 means "left").
CHROMA_POS = 128  # scale out_h_chr_pos / out_v_chr_pos, in 1/256 of a luma sample
CHROMA_LOC = "center"  # ffmpeg -chroma_sample_location / ffprobe chroma_location
BUDGET_MB = (60, 70)  # all 48 real clips, both renditions
EXPECTED_CLIPS = 48

# Rate control, tuned on the real takes (README.md "Size budget"): the CRF sets the quality of calm footage, the VBV
# cap decides size and quality of busy footage (fire, particles, foliage while the camera moves), which would cost two
# to three times as much at the same CRF. The caps keep the busy clips at VMAF ~61-64 (720p) instead of 54 with the
# first calibration (CRF 28, 1500k). Most real takes are CRF-limited, so the CRF sets the total: with CRF 31 the first
# 34 real takes projected 73.8 MB for 48 clips; each CRF step takes 10-13 % off a calm clip for 1.3-3.7 VMAF points
# (720p, a little more at 360p). The spec's CRF 23 would cost ~155 MB.
# ref=4 instead of veryslow's 16: +0.6 % size, but a JCodec decoder then holds ~9.5 MB instead of ~32 MB.
DEFAULTS = {
    "crf720": 32.0, "maxrate720": 2000, "bufsize720": 4000,
    "crf360": 32.0, "maxrate360": 600, "bufsize360": 1200,
    "keyint": 60, "refs": 4, "preset": "veryslow", "min_psnr": 38.0,
}

# Placeholder clips made from the old 4x4 sprite sheets.
SHEET_SIZE = (2560, 1440)
# Rate settings of the placeholders, independent of DEFAULTS: a new sheet frame every 0.2 s works like a scene cut, so
# the VBV cap alone decides their size (about 35 MB for all 48 with these values). They are temporary stand-ins.
PLACEHOLDER_RATE = {"crf720": 28.0, "maxrate720": 1500, "bufsize720": 3000,
                    "crf360": 29.0, "maxrate360": 450, "bufsize360": 900}
SHEET_GRID = (4, 4)
SHEET_FPS = 30
SHEET_HOLD = 6  # output frames per sheet frame (0.2 s) ...
SHEET_FADE = 2  # ... the last two of which crossfade into the next sheet frame (the last one fades into the first)
SHEET_STOP_TILES = (2, 8, 13)

# Subtle looks for Minecraft shader footage, applied in RGB at the source size before scaling:
#   vignette  ffmpeg vignette angle (cos^4 falloff, corner factor = cos(angle)^4), 8-bit, without dither noise
#   curve     master curve in 16-bit RGB, pchip (monotonic). The black point stays at 0 and the toe (x <= 0.06) is
#             never pulled down, so the deep blacks and the shadow detail shaders render are not crushed.
#   rgb       per-channel toe lifts for tinted shadows. They only add (y >= x), unlike colorbalance's shadow
#             range, which with preserved lightness pushes the other channels of near-black pixels towards 0.
#   balance   colorbalance midtones/highlights only (its weights are zero for dark pixels). Not with pl=1: in ffmpeg 7
#             "preserve lightness" turns every pixel with a channel at 0 or full scale grey (fire, lava, sand, red
#             armour); the shifts are 0.045 at most, so lightness moves by 1-3 % without it.
#   sat       saturation through a luma-preserving (BT.709 weights) channel mixer
# eq is not used: in this ffmpeg it only runs on YUV (one more matrix/range round trip) and its contrast pivots on
# mid-grey, which pushes shadows under black.
GRADES = {
    "none": {},
    "neutral": {"vignette": 0.2, "curve": "0/0 0.06/0.062 0.25/0.248 0.5/0.505 0.75/0.758 1/1", "sat": 1.03},
    "warm": {"vignette": 0.22, "curve": "0/0 0.06/0.062 0.25/0.248 0.5/0.506 0.75/0.762 1/1",
             "balance": {"rm": 0.02, "bm": -0.025, "rh": 0.03, "gh": 0.008, "bh": -0.035}, "sat": 1.05},
    "cool": {"vignette": 0.22, "curve": "0/0 0.06/0.062 0.25/0.248 0.5/0.504 0.75/0.756 1/1",
             "rgb": {"blue": "0/0.008 0.12/0.13 1/1"}, "balance": {"rm": -0.012, "bm": 0.02, "bh": 0.012}, "sat": 0.98},
    "night": {"vignette": 0.16, "curve": "0/0 0.04/0.052 0.15/0.17 0.4/0.41 0.75/0.75 1/1",
              "rgb": {"blue": "0/0.01 0.15/0.165 1/1"}, "balance": {"rm": -0.015, "bm": 0.025}, "sat": 0.9},
    "dusk": {"vignette": 0.22, "curve": "0/0 0.06/0.063 0.25/0.249 0.5/0.505 0.75/0.762 1/1",
             "rgb": {"red": "0/0.004 0.15/0.155 1/1", "blue": "0/0.009 0.15/0.162 1/1"},
             "balance": {"rh": 0.045, "gh": 0.01, "bh": -0.04}, "sat": 1.04},
    "cave": {"vignette": 0.16, "curve": "0/0 0.05/0.064 0.2/0.226 0.5/0.515 0.8/0.81 1/1",
             "rgb": {"blue": "0/0.006 0.15/0.157 1/1"}, "balance": {"rh": 0.03, "bh": -0.02}, "sat": 1.0},
    "nether": {"vignette": 0.2, "curve": "0/0 0.06/0.064 0.3/0.3 0.6/0.61 1/1",
               "balance": {"rm": -0.01, "rh": 0.015, "bh": -0.015}, "sat": 0.94},
    "end": {"vignette": 0.2, "curve": "0/0 0.05/0.058 0.25/0.255 0.6/0.605 1/1",
            "rgb": {"red": "0/0.005 0.15/0.157 1/1", "blue": "0/0.01 0.15/0.165 1/1"}, "balance": {"gm": -0.012},
            "sat": 0.97},
    "dramatic": {"vignette": 0.26, "curve": "0/0 0.06/0.062 0.25/0.242 0.5/0.51 0.75/0.775 0.94/0.95 1/1",
                 "rgb": {"blue": "0/0.006 0.15/0.156 1/1"}, "balance": {"rh": 0.03, "bh": -0.03}, "sat": 1.03},
}

NAL_SLICE, NAL_IDR, NAL_SPS, NAL_PPS, NAL_AUD = 1, 5, 7, 8, 9


class EncodeError(Exception):
    pass


def log(msg: str = "") -> None:
    print(msg, flush=True)


def rel(p: Path) -> str:
    try:
        return str(Path(p).resolve().relative_to(REPO))
    except ValueError:
        return str(p)


# ====================================================================================================== tools

def find_tool(name: str) -> str:
    env = os.environ.get("SR_" + name.upper())
    if env:
        return env
    found = shutil.which(name)
    if found:
        return found
    for cand in ("/opt/homebrew/bin/" + name, "/usr/local/bin/" + name):
        if os.path.exists(cand):
            return cand
    raise EncodeError("%s not found (install it or set SR_%s)" % (name, name.upper()))


_tools: dict = {}


def tool(name: str) -> str:
    if name not in _tools:
        _tools[name] = find_tool(name)
    return _tools[name]


def jdk_tool(home: Path, name: str) -> Path:
    return home / "bin" / (name + ".exe" if os.name == "nt" else name)


def java_home() -> Path:
    if "java_home" in _tools:
        return _tools["java_home"]
    cands = []
    if os.environ.get("SR_JAVA_HOME"):
        cands.append(Path(os.environ["SR_JAVA_HOME"]))
    jdks = Path.home() / ".gradle" / "jdks"
    if jdks.is_dir():
        for pattern in ("*21*/*/Contents/Home", "*21*/Contents/Home", "*21*"):
            cands += sorted(jdks.glob(pattern), reverse=True)
    if os.environ.get("JAVA_HOME"):
        cands.append(Path(os.environ["JAVA_HOME"]))
    try:
        out = subprocess.run(["/usr/libexec/java_home", "-v", "17+"], capture_output=True, text=True)
        if out.returncode == 0 and out.stdout.strip():
            cands.append(Path(out.stdout.strip()))
    except OSError:
        pass
    for home in cands:
        if jdk_tool(home, "javac").exists() and jdk_tool(home, "java").exists():
            _tools["java_home"] = home
            return home
    raise EncodeError("no JDK 17+ found for the verifier (set SR_JAVA_HOME)")


def gradle_command() -> list:
    if os.environ.get("SR_GRADLE"):
        return shlex.split(os.environ["SR_GRADLE"])
    dists = Path.home() / ".gradle" / "wrapper" / "dists"
    found = {}
    for g in dists.glob("gradle-*-bin/*/gradle-*/bin/gradle" + (".bat" if os.name == "nt" else "")):
        m = re.match(r"gradle-([\d.]+)$", g.parent.parent.name)
        if m:
            found[tuple(int(x) for x in m.group(1).split("."))] = g
    # 8.14.3 is what the project builds with on this Mac (the repo's gradlew has CRLF line endings).
    for ver in sorted(found, key=lambda v: (v == (8, 14, 3), v[0] == 8, v), reverse=True):
        return [str(found[ver])]
    if shutil.which("gradle"):
        return ["gradle"]
    raise EncodeError("Gradle not found; build the jar with relocateJcodec or set SR_GRADLE")


def jar_ok(jar: Path) -> bool:
    try:
        with zipfile.ZipFile(jar) as z:
            return "net/simpleraces/shadow/jcodec/codecs/h264/H264Decoder.class" in z.namelist()
    except (OSError, zipfile.BadZipFile):
        return False


def jcodec_jar() -> Path:
    if jar_ok(JCODEC_JAR):
        return JCODEC_JAR
    jh = java_home()
    cmd = gradle_command() + ["--offline", "-Dorg.gradle.java.home=%s" % jh, "relocateJcodec"]
    env = dict(os.environ, JAVA_HOME=str(jh))
    for attempt in range(1, 4):
        log("relocated JCodec jar missing: %s (attempt %d)" % (" ".join(cmd), attempt))
        r = subprocess.run(cmd, cwd=REPO, env=env, stdin=subprocess.DEVNULL)
        if r.returncode == 0 and jar_ok(JCODEC_JAR):
            return JCODEC_JAR
        time.sleep(15)  # another Gradle (e.g. the director build) may hold the lock
    if jar_ok(JCODEC_JAR_DIRECTOR):
        log("WARNING: using the director build's relocated jar " + rel(JCODEC_JAR_DIRECTOR))
        return JCODEC_JAR_DIRECTOR
    raise EncodeError("could not build " + rel(JCODEC_JAR))


def verifier_classes(jar: Path) -> Path:
    out = BUILD / "verify"
    cls = out / "SrvVerify.class"
    newest = max(VERIFY_SRC.stat().st_mtime, jar.stat().st_mtime)
    if not cls.exists() or cls.stat().st_mtime < newest:
        if out.exists():
            shutil.rmtree(out)
        out.mkdir(parents=True)
        javac = jdk_tool(java_home(), "javac")
        r = subprocess.run([str(javac), "-encoding", "UTF-8", "-nowarn", "-cp", str(jar), "-d", str(out), str(VERIFY_SRC)])
        if r.returncode != 0:
            raise EncodeError("javac failed for " + rel(VERIFY_SRC))
    return out


def run_verifier(files: list, min_psnr: float, passes: int = 2) -> tuple:
    """Runs SrvVerify on the files; returns (ok, [result dicts])."""
    jar = jcodec_jar()
    classes = verifier_classes(jar)
    cmd = [str(jdk_tool(java_home(), "java")), "-Dstdout.encoding=UTF-8", "-Xmx1g", "-cp", os.pathsep.join([str(jar), str(classes)]), "SrvVerify",
           "--ffmpeg", tool("ffmpeg"), "--min-psnr", str(min_psnr), "--passes", str(passes), "--warmup"]
    cmd += [str(f) for f in files]
    try:
        # A 10 s 720p clip takes ~25 s (ffmpeg reference + warm-up + timed passes); hangs end in the timeout.
        p = subprocess.run(cmd, stdout=subprocess.PIPE, encoding="utf-8", stdin=subprocess.DEVNULL,
                           timeout=300 + 120 * len(files))
    except subprocess.TimeoutExpired:
        return False, [{"file": str(f), "ok": False, "errors": ["verifier timed out"]} for f in files]
    results = []
    for line in p.stdout.splitlines():
        if line.startswith("RESULT "):
            results.append(json.loads(line[7:]))
        else:
            log("  | " + line)
    ok = p.returncode == 0 and len(results) == len(files) and all(r.get("ok") for r in results)
    return ok, results


# ====================================================================================================== clip plan

@dataclass
class Plan:
    clip: str
    fps: int
    frames: int
    stops: list
    focus: list
    loop: tuple
    poster: int
    grade: str
    source: str
    src_size: tuple = (0, 0)
    trim: Optional[tuple] = None
    exposure: float = 1.0  # gamma of the exposure lift, 1 = none
    hud: bool = False  # the clip shows the player HUD along the bottom
    warnings: list = field(default_factory=list)

    def keyframes(self, keyint: int) -> list:
        """Every IDR frame. Frame 0, the stops, the loop start and the poster are forced; where two of them (or the last
        one and the end of the clip) are more than keyint frames apart, evenly spaced IDRs fill the gap, so no GOP is
        longer than keyint. x264 places no keyframes of its own: with its keyint=60 counter the automatic IDR often
        landed 1-12 frames before a forced one, an I-frame almost nothing referenced."""
        forced = sorted({0, self.loop[0], self.poster, *self.stops})
        keys = []
        for a, b in zip(forced, forced[1:] + [self.frames]):
            parts = -(-(b - a) // keyint)
            keys += [a] + [a + round(k * (b - a) / parts) for k in range(1, parts)]
        return keys


@dataclass
class Source:
    input_args: list
    prefix: str  # filters from [0:v] to full-range RGB24
    feeder: Optional[Callable[[], Iterator[bytes]]] = None


@dataclass
class Codec:
    crf: dict
    maxrate: dict
    bufsize: dict
    keyint: int
    refs: int
    preset: str
    min_psnr: float
    verify: bool = True
    keep_temp: bool = False

    def describe(self) -> str:
        parts = ["%dp crf %g max %dk" % (h, self.crf[h], self.maxrate[h]) for _, h in RENDITIONS]
        ref = ", ref %d" % self.refs if self.refs else ""
        return "%s, keyint %d, %s%s" % (", ".join(parts), self.keyint, self.preset, ref)


def codec_from(args, per_clip: Optional[dict] = None, base: Optional[dict] = None) -> Codec:
    """Codec settings: per-clip values (takes.json) beat command line options, which beat base, then DEFAULTS."""
    per_clip = per_clip or {}
    base = dict(DEFAULTS, **(base or {}))

    def pick(key):
        if key in per_clip:
            return per_clip[key]
        v = getattr(args, key, None)
        return base[key] if v is None else v

    keyint = int(pick("keyint"))
    if not 1 <= keyint <= 65535:
        raise EncodeError("keyint must be 1..65535")
    return Codec(
        crf={h: float(pick("crf%d" % h)) for _, h in RENDITIONS},
        maxrate={h: int(pick("maxrate%d" % h)) for _, h in RENDITIONS},
        bufsize={h: int(pick("bufsize%d" % h)) for _, h in RENDITIONS},
        keyint=keyint, refs=int(pick("refs")), preset=str(pick("preset")), min_psnr=float(pick("min_psnr")),
        verify=not getattr(args, "no_verify", False), keep_temp=bool(getattr(args, "keep_temp", False)))


def known_clips() -> list:
    try:
        return re.findall(r'\("([a-z]+_(?:feat|pros|cons))"\)', PREVIEW_ENUM.read_text("utf-8"))
    except OSError:
        return []


def parse_range(text: str, what: str) -> tuple:
    m = re.fullmatch(r"\s*(\d+)\s*[:,]\s*(\d+)\s*", str(text))
    if not m:
        raise EncodeError("%s must look like START:END, got %r" % (what, text))
    return int(m.group(1)), int(m.group(2))


def scene_seconds_range(value) -> Optional[tuple]:
    if value is None:
        return None
    if isinstance(value, dict):
        return float(value["start"]), float(value["end"])
    if isinstance(value, (list, tuple)) and len(value) == 2:
        return float(value[0]), float(value[1])
    raise EncodeError("scene 'loop' must be [start, end] or {start, end} in seconds")


def finish_plan(plan: Plan, loop_arg, poster_arg, scene: dict, shift: int) -> None:
    """Resolves loop and poster (CLI in output frames, scene in seconds) and validates the timeline."""
    n = plan.frames
    if loop_arg is not None:
        loop = parse_range(loop_arg, "--loop") if not isinstance(loop_arg, (list, tuple)) else tuple(map(int, loop_arg))
    elif scene.get("loop") is not None:
        a, b = scene_seconds_range(scene.get("loop"))
        loop = (round(a * plan.fps) - shift, round(b * plan.fps) - shift)
    else:
        loop = (0, n)
    loop = (max(0, loop[0]), min(n, loop[1]))
    if loop[1] - loop[0] < 2:
        raise EncodeError("loop %d:%d (after clamping to the clip) is shorter than 2 frames" % loop)
    if poster_arg is not None:
        poster = int(poster_arg)
    elif scene.get("poster") is not None:
        poster = round(float(scene["poster"]) * plan.fps) - shift
    else:
        poster = plan.stops[0] if plan.stops else loop[0]
    if not 0 <= poster < n:
        raise EncodeError("poster frame %d outside 0..%d" % (poster, n - 1))
    plan.loop = loop
    plan.poster = poster


def plan_from_take(take: Path, args, settings: dict) -> tuple:
    meta_path = take / "meta.json"
    if not meta_path.exists():
        raise EncodeError("%s has no meta.json" % take)
    meta = json.loads(meta_path.read_text("utf-8"))
    scene = meta.get("scene") or {}
    warnings = []
    if meta.get("error") and not settings.get("force"):
        raise EncodeError("take ended with an error: %s (use --force to encode anyway)" % meta["error"])
    if meta.get("error"):
        warnings.append("take error: " + meta["error"])
    if meta.get("preview"):
        warnings.append("preview take (fast settings, %spx wide)" % meta.get("width"))
    for w in meta.get("warnings") or []:
        warnings.append("director: " + w)
    if meta.get("lateFrames"):
        warnings.append("%d late frames (max %.2f ticks): motion may stutter" % (meta["lateFrames"], meta.get("maxLateTicks", 0)))

    clip = settings.get("clip") or meta.get("clip") or scene.get("clip")
    if not clip or not re.fullmatch(r"[a-z0-9_]+", clip):
        raise EncodeError("bad clip id %r (use --clip)" % clip)
    files = sorted(take.glob("f_*.jpg"))
    idx = [int(p.stem[2:]) for p in files if p.stem[2:].isdigit()]
    total = int(meta.get("frames") or len(files))
    if idx[:total] != list(range(min(total, len(idx)))) or len(idx) < total:
        missing = sorted(set(range(total)) - set(idx))
        raise EncodeError("take has %d of %d frames (missing e.g. %s)" % (len(idx), total, missing[:5]))
    sizes = set()
    for p in files[:total]:
        with Image.open(p) as im:
            sizes.add(im.size)
    if len(sizes) != 1:
        raise EncodeError("frames have different sizes: %s" % sorted(sizes))
    sw, sh = sizes.pop()
    fps = int(round(float(meta.get("fps") or scene.get("fps") or 30)))

    in_f = int(settings.get("in") or 0)
    out_f = int(settings["out_frame"]) if settings.get("out_frame") is not None else total
    if not 0 <= in_f < out_f <= total:
        raise EncodeError("trim %d..%d outside the take (0..%d)" % (in_f, out_f, total))
    n = out_f - in_f

    meta_stops = [int(s) for s in meta.get("stops") or []]
    stops_src = [int(s) for s in settings["stops"]] if settings.get("stops") is not None else meta_stops
    if stops_src != meta_stops:
        warnings.append("stops %s replace the director's %s" % (stops_src, meta_stops))
    if stops_src != sorted(set(stops_src)):
        raise EncodeError("stops %s are not strictly ascending (fix the scene)" % stops_src)
    stops = [s - in_f for s in stops_src]
    bad = [s for s in stops_src if not in_f <= s < out_f]
    if bad:
        raise EncodeError("trim %d..%d cuts stop frames %s" % (in_f, out_f, bad))

    given = {}
    for e in settings.get("focus") or []:
        given[int(e["stop"])] = dict(e, stop=int(e["stop"]), visible=True)
    focus_in = []
    for e in meta.get("focus") or []:
        s = e.get("stop")
        if s in given:
            continue
        if (isinstance(s, int) and stops_src != meta_stops and 0 <= s < len(meta_stops)
                and (s >= len(stops_src) or meta_stops[s] != stops_src[s])):
            warnings.append("stop %d moved: the director's focus for it is dropped" % (s + 1))
            continue
        focus_in.append(e)
    focus_in += [given[k] for k in sorted(given)]
    focus, seen = [], set()
    for e in focus_in:
        s = e.get("stop")
        if not isinstance(s, int) or not 0 <= s < len(stops):
            continue
        if not e.get("visible", True) or e.get("u") is None:
            warnings.append("focus for stop %d is off screen, dropped" % (s + 1))
            continue
        if s in seen:
            warnings.append("more than one focus for stop %d, kept the first" % (s + 1))
            continue
        u, v, r = float(e["u"]), float(e["v"]), float(e.get("r", 0.1))
        if not FOCUS_R[0] <= r <= FOCUS_R[1]:
            warnings.append("focus ring for stop %d: r=%.3f clamped to %g..%g (the player's range)" % (s + 1, r, *FOCUS_R))
        seen.add(s)
        focus.append({"stop": s, "u": round(min(max(u, 0.0), 1.0), 4), "v": round(min(max(v, 0.0), 1.0), 4),
                      "r": round(min(max(r, FOCUS_R[0]), FOCUS_R[1]), 4)})
    focus.sort(key=lambda f: f["stop"])

    grade = settings.get("grade") or meta.get("grade") or scene.get("grade") or "neutral"
    if grade not in GRADES:
        warnings.append("unknown grade %r, using neutral" % grade)
        grade = "neutral"

    prefix = "scale=in_color_matrix=bt601:in_range=full:flags=%s,format=rgb24" % SWS_FLAGS
    if sw * 9 != sh * 16:
        cw, ch = (sh * 16 // 9, sh) if sw * 9 > sh * 16 else (sw, sw * 9 // 16)
        cw, ch = cw & ~1, ch & ~1
        prefix += ",crop=%d:%d:%d:%d" % (cw, ch, (sw - cw) // 2, (sh - ch) // 2)
        warnings.append("frames are %dx%d, centre-cropped to %dx%d (16:9)" % (sw, sh, cw, ch))
    if min(sw, sh * 16 // 9) < RENDITIONS[0][0]:
        warnings.append("frames are only %dx%d: the 720p rendition is upscaled" % (sw, sh))

    gamma_override = settings.get("exposure")
    if gamma_override is None:
        gamma_override = scene.get("exposure")
    gamma = exposure.lift_for_take(str(take), gamma_override)
    if not 0.5 <= gamma <= 3.0:
        raise EncodeError("exposure gamma %.2f outside 0.5..3" % gamma)

    plan = Plan(clip=clip, fps=fps, frames=n, stops=stops, focus=focus, loop=(0, n), poster=0, grade=grade,
                source=rel(take), src_size=(sw, sh), trim=(in_f, out_f) if (in_f, out_f) != (0, total) else None,
                exposure=gamma, hud=bool(scene.get("hud")), warnings=warnings)
    finish_plan(plan, settings.get("loop"), settings.get("poster"), scene, in_f)
    pattern = str(take).replace("%", "%%") + "/f_%05d.jpg"
    source = Source(["-framerate", str(fps), "-start_number", str(in_f), "-i", pattern], prefix)
    return plan, source


def plan_from_sheet(sheet: Path, clip: str, args) -> tuple:
    with Image.open(sheet) as im:
        img = im.convert("RGB")
    if img.size != SHEET_SIZE:
        raise EncodeError("%s is %dx%d, expected %dx%d" % (sheet, img.size[0], img.size[1], *SHEET_SIZE))
    cols, rows = SHEET_GRID
    tw, th = SHEET_SIZE[0] // cols, SHEET_SIZE[1] // rows
    tiles = [np.asarray(img.crop((c * tw, r * th, (c + 1) * tw, (r + 1) * th)), dtype=np.float32)
             for r in range(rows) for c in range(cols)]
    count = len(tiles)

    def feeder():
        for k in range(count):
            a, b = tiles[k], tiles[(k + 1) % count]
            for j in range(SHEET_HOLD):
                fade = j - (SHEET_HOLD - SHEET_FADE) + 1
                if fade <= 0:
                    yield a.astype(np.uint8).tobytes()
                else:
                    t = fade / (SHEET_FADE + 1)
                    yield np.rint(a * (1.0 - t) + b * t).astype(np.uint8).tobytes()

    n = count * SHEET_HOLD
    stops = [t * SHEET_HOLD for t in SHEET_STOP_TILES]
    grade = getattr(args, "grade", None) or "none"
    if grade not in GRADES:
        raise EncodeError("unknown grade %r" % grade)
    plan = Plan(clip=clip, fps=SHEET_FPS, frames=n, stops=stops, focus=[], loop=(0, n), poster=stops[0], grade=grade,
                source="placeholder from " + rel(sheet), src_size=(tw, th))
    source = Source(["-f", "rawvideo", "-pix_fmt", "rgb24", "-s", "%dx%d" % (tw, th), "-framerate", str(SHEET_FPS),
                     "-i", "-"], "format=rgb24", feeder)
    return plan, source


# ====================================================================================================== ffmpeg

def saturation_mixer(s: float) -> str:
    weights = (0.2126, 0.7152, 0.0722)
    terms = []
    for i, out_ch in enumerate("rgb"):
        for j, in_ch in enumerate("rgb"):
            terms.append("%s%s=%.5f" % (out_ch, in_ch, weights[j] * (1.0 - s) + (s if i == j else 0.0)))
    return "colorchannelmixer=" + ":".join(terms)


def grade_filters(name: str) -> list:
    g = GRADES[name]
    out = []
    if g.get("vignette"):
        out.append("vignette=angle=%.3f:eval=init:dither=0" % g["vignette"])
    if g.get("curve") or g.get("rgb") or g.get("balance") or g.get("sat", 1.0) != 1.0:
        out.append("format=gbrp16le")
    if g.get("curve") or g.get("rgb"):
        points = dict(g.get("rgb") or {})
        if g.get("curve"):
            points["master"] = g["curve"]
        out.append("curves=interp=pchip:" + ":".join("%s='%s'" % kv for kv in points.items()))
    if g.get("balance"):
        out.append("colorbalance=" + ":".join("%s=%.4f" % kv for kv in g["balance"].items()))
    if g.get("sat", 1.0) != 1.0:
        out.append(saturation_mixer(g["sat"]))
    return out


def filter_graph(source: Source, grade: str, gamma: float = 1.0) -> str:
    # The exposure lift is one 8-bit LUT on the 8-bit source (the same values a 16-bit pass would round to), in front
    # of the grade so the vignette and the look apply to the corrected image.
    lift = exposure.curve_filter(gamma)
    chain = ",".join([source.prefix] + ([lift] if lift else []) + grade_filters(grade))
    n = len(RENDITIONS)
    graph = "sws_flags=%s;[0:v]%s,split=%d%s" % (SWS_FLAGS, chain, n, "".join("[s%d]" % i for i in range(n)))
    for i, (w, h) in enumerate(RENDITIONS):
        graph += (";[s%d]scale=%d:%d:flags=%s:out_color_matrix=bt709:out_range=tv:out_h_chr_pos=%d:out_v_chr_pos=%d,"
                  "format=yuv420p,setparams=color_primaries=bt709:color_trc=bt709:colorspace=bt709[v%d]" % (i, w, h, SWS_FLAGS, CHROMA_POS, CHROMA_POS, h))
    return graph


def encode_command(plan: Plan, source: Source, codec: Codec, work: Path) -> list:
    force = "expr:" + "+".join("eq(n,%d)" % k for k in plan.keyframes(codec.keyint))
    cmd = [tool("ffmpeg"), "-hide_banner", "-loglevel", "error", "-stats", "-y"]
    cmd += source.input_args
    cmd += ["-filter_complex", filter_graph(source, plan.grade, plan.exposure)]
    for w, h in RENDITIONS:
        # Every IDR is forced (Plan.keyframes); keyint=infinite keeps x264 from adding its own.
        params = "keyint=infinite:scenecut=0:aud=1:repeat-headers=1:slices=1:aq-mode=3:colorprim=bt709:transfer=bt709:colormatrix=bt709"
        if codec.refs:
            params += ":ref=%d" % codec.refs
        cmd += ["-map", "[v%d]" % h, "-frames:v", str(plan.frames),
                "-c:v", "libx264", "-preset", codec.preset, "-profile:v", "high", "-pix_fmt", "yuv420p", "-bf", "0",
                "-crf", "%g" % codec.crf[h], "-maxrate", "%dk" % codec.maxrate[h], "-bufsize", "%dk" % codec.bufsize[h],
                "-x264-params", params, "-forced-idr", "1", "-force_key_frames", force,
                "-colorspace", "bt709", "-color_primaries", "bt709", "-color_trc", "bt709", "-color_range", "tv",
                "-chroma_sample_location", CHROMA_LOC, "-f", "h264", str(work / ("%d.h264" % h))]
    return cmd


def run_ffmpeg(cmd: list, feeder=None) -> None:
    if feeder is None:
        r = subprocess.run(cmd, stdin=subprocess.DEVNULL)
        if r.returncode != 0:
            raise EncodeError("ffmpeg failed (exit %d)" % r.returncode)
        return
    p = subprocess.Popen(cmd, stdin=subprocess.PIPE)
    try:
        for chunk in feeder():
            p.stdin.write(chunk)
        p.stdin.close()
    except BrokenPipeError:
        pass
    except BaseException:
        p.kill()
        raise
    if p.wait() != 0:
        raise EncodeError("ffmpeg failed (exit %d)" % p.returncode)


def probe(path: Path) -> dict:
    out = subprocess.run([tool("ffprobe"), "-v", "error", "-f", "h264", "-select_streams", "v:0", "-show_entries",
                          "stream=profile,pix_fmt,width,height,has_b_frames,color_range,color_space,color_transfer,"
                          "color_primaries,chroma_location", "-of", "json", str(path)], capture_output=True, text=True)
    streams = json.loads(out.stdout or "{}").get("streams") or [{}]
    return streams[0]


# ====================================================================================================== Annex-B / SRV

def split_access_units(data: bytes) -> list:
    """Splits an Annex-B stream at AUD NAL units. Each AU: {start, end, nals: [(header_pos, type)]}."""
    nals = []
    pos, n = 0, len(data)
    while True:
        j = data.find(b"\x00\x00\x01", pos)
        if j < 0 or j + 3 >= n:
            break
        start = j - 1 if j > 0 and data[j - 1] == 0 else j
        nals.append((start, j + 3, data[j + 3] & 0x1F))
        pos = j + 3
    if not nals or nals[0][2] != NAL_AUD or nals[0][0] != 0:
        raise EncodeError("stream does not start with an access unit delimiter (aud=1 missing?)")
    aus = []
    for start, hdr, t in nals:
        if t == NAL_AUD:
            aus.append({"start": start, "nals": []})
        aus[-1]["nals"].append((hdr, t))
    for k, au in enumerate(aus):
        au["end"] = aus[k + 1]["start"] if k + 1 < len(aus) else n
    return aus


def slice_header(data: bytes, hdr: int, end: int) -> tuple:
    """(first_mb_in_slice, slice_type) of the slice NAL whose header byte is at hdr."""
    raw, zeros = bytearray(), 0
    for b in data[hdr + 1:min(end, hdr + 24)]:
        if zeros >= 2 and b == 3:
            zeros = 0
            continue
        raw.append(b)
        zeros = zeros + 1 if b == 0 else 0
    bits = "".join(format(b, "08b") for b in raw)
    vals, i = [], 0
    for _ in range(2):
        lz = 0
        while i + lz < len(bits) and bits[i + lz] == "0":
            lz += 1
        vals.append(int(bits[i + lz:i + 2 * lz + 1], 2) - 1)
        i += 2 * lz + 1
    return vals[0], vals[1]


def check_access_units(data: bytes, aus: list, plan: Plan, keyint: int, label: str) -> list:
    errors, keys = [], []
    if len(aus) != plan.frames:
        errors.append("%s: %d access units for %d frames" % (label, len(aus), plan.frames))
    for i, au in enumerate(aus):
        types = [t for _, t in au["nals"]]
        slices = [(h, t) for h, t in au["nals"] if t in (NAL_SLICE, NAL_IDR)]
        idr = NAL_IDR in types
        keys.append(idr)
        if len(slices) != 1:
            errors.append("%s frame %d: %d slices" % (label, i, len(slices)))
            continue
        first = types.index(slices[0][1])
        if idr and not (NAL_SPS in types[:first] and NAL_PPS in types[:first]):
            errors.append("%s frame %d: IDR without SPS+PPS" % (label, i))
        first_mb, stype = slice_header(data, slices[0][0], au["end"])
        if first_mb != 0 or stype % 5 not in (0, 2):
            errors.append("%s frame %d: slice type %d at mb %d (only whole-frame I/P allowed)" % (label, i, stype, first_mb))
    planned = plan.keyframes(keyint)
    for k in planned:
        if k < len(keys) and not keys[k]:
            errors.append("%s frame %d should be an IDR frame" % (label, k))
    extra = sorted(set(i for i, key in enumerate(keys) if key) - set(planned))
    if extra:
        errors.append("%s: IDR frames %s were not planned (GOPs must follow Plan.keyframes)" % (label, extra[:10]))
    if errors:
        raise EncodeError("\n".join(errors[:12]))
    return keys


def write_srv(path: Path, width: int, height: int, fps: int, gop: int, data: bytes, aus: list, keys: list) -> None:
    n = len(aus)
    header = struct.pack(">4sHHHHHHIHH", b"SRV1", 1, 0, width, height, fps, 1, n, gop, 0)
    assert len(header) == 24
    index = bytearray()
    off = 24 + 8 * n
    for au, key in zip(aus, keys):
        size = au["end"] - au["start"]
        if size >= 1 << 31 or off + size >= 1 << 32:
            raise EncodeError("access unit too large for the SRV index")
        index += struct.pack(">II", off, size | (0x80000000 if key else 0))
        off += size
    with open(path, "wb") as f:
        f.write(header)
        f.write(index)
        for au in aus:
            f.write(data[au["start"]:au["end"]])


def clip_json_text(plan: Plan, codec: Codec) -> str:
    obj = {
        "clip": plan.clip,
        "version": 1,
        "fps": plan.fps,
        "frames": plan.frames,
        "duration": round(plan.frames / plan.fps, 3),
        "renditions": [{"file": "%s_%d.srv" % (plan.clip, h), "width": w, "height": h} for w, h in RENDITIONS],
        "keyframeInterval": codec.keyint,
        "stops": plan.stops,
        "focus": plan.focus,
        "loop": {"start": plan.loop[0], "end": plan.loop[1]},
        "poster": plan.poster,
        "hud": plan.hud,
    }
    lines = ["  %s: %s" % (json.dumps(k), json.dumps(v, ensure_ascii=False)) for k, v in obj.items()]
    return "{\n" + ",\n".join(lines) + "\n}\n"


def install(src: Path, dst: Path) -> None:
    dst.parent.mkdir(parents=True, exist_ok=True)
    try:
        os.replace(src, dst)
    except OSError:
        tmp = dst.with_name("." + dst.name + ".tmp")
        shutil.copyfile(src, tmp)
        os.replace(tmp, dst)


# ====================================================================================================== encode

def encode_plan(plan: Plan, source: Source, codec: Codec, out_dir: Path, review_dir: Optional[Path]) -> dict:
    """Encodes both renditions, checks and verifies them, installs them into out_dir. Returns stats."""
    log("== %s: %d frames @ %d fps (%.2f s), grade %s%s%s, %s" % (
        plan.clip, plan.frames, plan.fps, plan.frames / plan.fps, plan.grade,
        ", exposure gamma %.2f" % plan.exposure if plan.exposure != 1.0 else "", ", HUD" if plan.hud else "",
        plan.source))
    log("   stops %s, poster %d, loop %d..%d, IDR at %s; %s" % (plan.stops, plan.poster, plan.loop[0], plan.loop[1],
                                                                plan.keyframes(codec.keyint), codec.describe()))
    for w in plan.warnings:
        log("   WARNING " + w)
    work = BUILD / "work" / ("%s-%d" % (plan.clip, os.getpid()))  # per process: two runs never share a folder
    if work.exists():
        shutil.rmtree(work)
    work.mkdir(parents=True)
    t0 = time.time()
    run_ffmpeg(encode_command(plan, source, codec, work), source.feeder)
    encode_s = time.time() - t0

    stats = {"clip": plan.clip, "frames": plan.frames, "fps": plan.fps, "renditions": {}, "encodeSeconds": encode_s}
    srv_files = []
    for w, h in RENDITIONS:
        h264 = work / ("%d.h264" % h)
        data = h264.read_bytes()
        aus = split_access_units(data)
        keys = check_access_units(data, aus, plan, codec.keyint, "%dp" % h)
        info = probe(h264)
        expect = {"profile": "High", "pix_fmt": "yuv420p", "width": w, "height": h, "has_b_frames": 0,
                  "color_range": "tv", "color_space": "bt709", "color_transfer": "bt709", "color_primaries": "bt709",
                  "chroma_location": CHROMA_LOC}
        wrong = {k: info.get(k) for k, v in expect.items() if info.get(k) != v}
        if wrong:
            raise EncodeError("%dp stream properties differ from the contract: %s" % (h, wrong))
        srv = work / ("%s_%d.srv" % (plan.clip, h))
        write_srv(srv, w, h, plan.fps, codec.keyint, data, aus, keys)
        srv_files.append(srv)
        size = srv.stat().st_size
        stats["renditions"][h] = {"bytes": size, "kbps": size * 8 / 1000.0 / (plan.frames / plan.fps),
                                  "keyframes": [i for i, k in enumerate(keys) if k]}

    verify_ok, results = True, []
    if codec.verify:
        log("   verifying with the mod's JCodec ...")
        verify_ok, results = run_verifier(srv_files, codec.min_psnr)
        stats["verify"] = {r.get("height", 0) or 0: r for r in results}
    if review_dir is not None:
        sheet = review_dir / ("%s_sheet.jpg" % plan.clip)
        contact_sheet(plan, work / ("%d.h264" % RENDITIONS[0][1]), stats, results, sheet)
        stats["sheet"] = sheet
        log("   contact sheet " + rel(sheet))
    if not verify_ok:
        raise EncodeError("verification failed; nothing installed, files kept in " + rel(work))

    for srv in srv_files:
        install(srv, out_dir / srv.name)
    json_tmp = work / (plan.clip + ".json")
    json_tmp.write_text(clip_json_text(plan, codec), "utf-8")
    install(json_tmp, out_dir / json_tmp.name)
    log("   installed %s/%s{.json,_720.srv,_360.srv} in %.0f s" % (rel(out_dir), plan.clip, time.time() - t0))
    if not codec.keep_temp:
        shutil.rmtree(work, ignore_errors=True)
    return stats


# ====================================================================================================== contact sheet

def load_font(size: int):
    for p in ("/System/Library/Fonts/Menlo.ttc", "/System/Library/Fonts/SFNSMono.ttf", "DejaVuSansMono.ttf",
              "/Library/Fonts/Arial.ttf"):
        try:
            return ImageFont.truetype(p, size)
        except OSError:
            continue
    try:
        return ImageFont.load_default(size=size)
    except TypeError:
        return ImageFont.load_default()


def yuv420_to_rgb(buf: bytes, w: int, h: int) -> np.ndarray:
    """BT.709 limited range to RGB with the coefficients the in-game player uses."""
    y = np.frombuffer(buf, np.uint8, w * h).reshape(h, w).astype(np.float32)
    u = np.frombuffer(buf, np.uint8, w * h // 4, w * h).reshape(h // 2, w // 2).astype(np.float32)
    v = np.frombuffer(buf, np.uint8, w * h // 4, w * h * 5 // 4).reshape(h // 2, w // 2).astype(np.float32)
    u = u.repeat(2, 0).repeat(2, 1) - 128.0
    v = v.repeat(2, 0).repeat(2, 1) - 128.0
    yy = 1.164 * (y - 16.0)
    rgb = np.stack([yy + 1.793 * v, yy - 0.213 * u - 0.533 * v, yy + 2.112 * u], axis=-1)
    return np.clip(rgb + 0.5, 0, 255).astype(np.uint8)


def decode_frames(h264: Path, w: int, h: int, wanted: list) -> dict:
    expr = "+".join("eq(n\\,%d)" % i for i in wanted)
    cmd = [tool("ffmpeg"), "-nostdin", "-v", "error", "-f", "h264", "-i", str(h264), "-vf", "select=" + expr,
           "-fps_mode", "passthrough", "-f", "rawvideo", "-pix_fmt", "yuv420p", "-"]
    raw = subprocess.run(cmd, capture_output=True, check=True).stdout
    fb = w * h * 3 // 2
    if len(raw) != fb * len(wanted):
        raise EncodeError("contact sheet decode returned %d bytes for %d frames" % (len(raw), len(wanted)))
    return {i: yuv420_to_rgb(raw[k * fb:(k + 1) * fb], w, h) for k, i in enumerate(wanted)}


def draw_focus(d: ImageDraw.ImageDraw, f: dict, x0: int, y0: int, w: int, h: int, width: int) -> None:
    cx, cy, r = x0 + f["u"] * w, y0 + f["v"] * h, max(3.0, f["r"] * h)
    d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=(80, 230, 255), width=width)
    d.line([cx - 6, cy, cx + 6, cy], fill=(80, 230, 255), width=max(1, width - 1))
    d.line([cx, cy - 6, cx, cy + 6], fill=(80, 230, 255), width=max(1, width - 1))


def tag(d: ImageDraw.ImageDraw, xy: tuple, text: str, font, fg, bg=(0, 0, 0), anchor="la") -> None:
    box = d.textbbox(xy, text, font=font, anchor=anchor)
    d.rectangle([box[0] - 3, box[1] - 2, box[2] + 3, box[3] + 2], fill=bg)
    d.text(xy, text, font=font, fill=fg, anchor=anchor)


def contact_sheet(plan: Plan, h264: Path, stats: dict, results: list, out: Path) -> None:
    w, h = RENDITIONS[0]
    n = plan.frames
    step = max(1, math.ceil(n / 64))
    grid = sorted(set(range(0, n, step)) | set(plan.stops) | {plan.poster, plan.loop[0], plan.loop[1] - 1, n - 1})
    panels = list(plan.stops) + ([plan.poster] if plan.poster not in plan.stops else [])
    frames = decode_frames(h264, w, h, sorted(set(grid) | set(panels)))
    keyframes = set(stats["renditions"][h]["keyframes"])
    focus = {f["stop"]: f for f in plan.focus}

    f_head, f_lab, f_small = load_font(24), load_font(17), load_font(14)
    tw, th, cols, gap = 320, 180, 8, 8
    pw, ph = 640, 360
    sheet_w = cols * (tw + gap) + gap
    trim = "   trim: source frames %d..%d" % (plan.trim[0], plan.trim[1] - 1) if plan.trim else ""
    sizes = "   ".join("%dp %.0f KB %.0f kbps" % (hh, r["bytes"] / 1024, r["kbps"]) for hh, r in stats["renditions"].items())
    focus_text = ", ".join("stop %d (%.2f, %.2f) r %.2f" % (f["stop"] + 1, f["u"], f["v"], f["r"]) for f in plan.focus)
    lines = ["%s   %d frames @ %d fps = %.2f s   grade %s%s%s" % (
                 plan.clip, n, plan.fps, n / plan.fps, plan.grade,
                 "   exposure gamma %.2f" % plan.exposure if plan.exposure != 1.0 else "", "   HUD" if plan.hud else ""),
             "source %s (%dx%d)%s" % (plan.source, plan.src_size[0], plan.src_size[1], trim),
             sizes + "   IDR " + ",".join(str(k) for k in sorted(keyframes)),
             "stops %s   poster %d   loop %d:%d (frames %d..%d)   focus %s" % (
                 plan.stops, plan.poster, plan.loop[0], plan.loop[1], plan.loop[0], plan.loop[1] - 1, focus_text or "none")]
    for r in results:
        if "minPsnrY" in r:
            lines.append("verify %s: PSNR-Y min %s dB, bit-exact %d/%d, JCodec %.1f ms/frame + RGBA %.1f ms" % (
                Path(r["file"]).name, "inf" if r["minPsnrY"] >= 100 else "%.2f" % r["minPsnrY"], r["exactFrames"],
                r["frames"], r["decodeMs"], r["convertMs"]))
        elif r.get("errors"):
            lines.append("verify %s: %s" % (Path(r["file"]).name, "; ".join(r["errors"])[:150]))
    lines += ["WARNING " + x for x in plan.warnings]
    head_h = 16 + 30 * len(lines)
    panel_cols = max(1, min(len(panels), (sheet_w - gap) // (pw + gap)))
    panel_rows = math.ceil(len(panels) / panel_cols) if panels else 0
    panel_h = panel_rows * (ph + 34 + gap)
    grid_rows = math.ceil(len(grid) / cols)
    sheet = Image.new("RGB", (sheet_w, head_h + panel_h + grid_rows * (th + gap) + gap), (24, 24, 28))
    d = ImageDraw.Draw(sheet)
    for k, line in enumerate(lines):
        d.text((gap + 4, 10 + 30 * k), line, font=f_head, fill=(255, 190, 90) if line.startswith("WARNING") else (235, 235, 235))

    y = head_h
    for k, fr in enumerate(panels):
        x = gap + (k % panel_cols) * (pw + gap)
        yy = y + (k // panel_cols) * (ph + 34 + gap)
        is_stop = fr in plan.stops
        title = ("STOP %d" % (plan.stops.index(fr) + 1) if is_stop else "POSTER") + "  frame %d  %.2f s" % (fr, fr / plan.fps)
        if is_stop and fr == plan.poster:
            title += "  (poster)"
        d.text((x, yy + 4), title, font=f_lab, fill=(255, 170, 60) if is_stop else (255, 110, 220))
        im = Image.fromarray(frames[fr]).resize((pw, ph), Image.LANCZOS)
        sheet.paste(im, (x, yy + 30))
        if is_stop and plan.stops.index(fr) in focus:
            draw_focus(d, focus[plan.stops.index(fr)], x, yy + 30, pw, ph, 3)
        d.rectangle([x - 2, yy + 28, x + pw + 1, yy + 30 + ph + 1], width=2,
                    outline=(255, 170, 60) if is_stop else (255, 110, 220))

    y += panel_h
    for k, fr in enumerate(grid):
        x = gap + (k % cols) * (tw + gap)
        yy = y + (k // cols) * (th + gap)
        sheet.paste(Image.fromarray(frames[fr]).resize((tw, th), Image.LANCZOS), (x, yy))
        tag(d, (x + 4, yy + 3), str(fr), f_small, (255, 255, 255))
        if fr in keyframes:
            tag(d, (x + tw - 4, yy + 3), "IDR", f_small, (0, 0, 0), (255, 220, 60), anchor="ra")
        labels = []
        if fr in plan.stops:
            s = plan.stops.index(fr)
            labels.append(("STOP %d" % (s + 1), (255, 170, 60)))
            if s in focus:
                draw_focus(d, focus[s], x, yy, tw, th, 2)
            d.rectangle([x - 3, yy - 3, x + tw + 2, yy + th + 2], outline=(255, 170, 60), width=4)
        if fr == plan.poster:
            labels.append(("POSTER", (255, 110, 220)))
            if fr not in plan.stops:
                d.rectangle([x - 2, yy - 2, x + tw + 1, yy + th + 1], outline=(255, 110, 220), width=3)
        if fr == plan.loop[0]:
            labels.append(("LOOP>", (110, 230, 110)))
        if fr == plan.loop[1] - 1:
            labels.append(("<LOOP END", (110, 230, 110)))
        lx = x + 4
        for text, color in labels:
            tag(d, (lx, yy + th - 4), text, f_small, color, anchor="ld")
            lx += int(d.textlength(text, font=f_small)) + 12
    out.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(out, quality=85, optimize=True)


# ====================================================================================================== report

def clip_rows(out_dir: Path, clips: Optional[list] = None) -> list:
    rows = []
    for jp in sorted(out_dir.glob("*.json")):
        try:
            meta = json.loads(jp.read_text("utf-8"))
            if clips is not None and meta["clip"] not in clips:
                continue
            row = {"clip": meta["clip"], "frames": meta["frames"], "seconds": meta["frames"] / float(meta["fps"]),
                   "bytes": {}, "placeholder": is_placeholder(meta)}
            for r in meta["renditions"]:
                p = out_dir / r["file"]
                if p.exists():
                    row["bytes"][r["height"]] = p.stat().st_size
            rows.append(row)
        except (KeyError, ValueError, TypeError):
            continue
    return rows


def is_placeholder(meta: dict) -> bool:
    """True for the clips `sheet` makes (fixed 96-frame layout, stops on sheet frames 2/8/13, no focus)."""
    return (meta.get("frames") == SHEET_GRID[0] * SHEET_GRID[1] * SHEET_HOLD and not meta.get("focus")
            and meta.get("stops") == [t * SHEET_HOLD for t in SHEET_STOP_TILES])


def mean_scene_seconds() -> float:
    durations = []
    for p in (HERE / "scenes").glob("*.json"):
        try:
            durations.append(float(json.loads(p.read_text("utf-8")).get("duration", 8.0)))
        except (OSError, ValueError, AttributeError, TypeError):
            continue
    return sum(durations) / len(durations) if durations else 8.5


def print_report(rows: list, title: str) -> None:
    if not rows:
        log("%s: no clips" % title)
        return
    heights = [h for _, h in RENDITIONS]
    log("")
    log(title)
    head = ("  %-18s %6s %6s" % ("clip", "frames", "sec") + "".join("  %8s %6s" % ("%dp KB" % h, "kbps") for h in heights)
            + "  %9s" % "total KB")
    log(head)
    log("  " + "-" * (len(head) - 2))
    tot = {h: 0 for h in heights}
    secs = 0.0
    for r in rows:
        line = "  %-18s %6d %6.2f" % (r["clip"] + (" *" if r["placeholder"] else ""), r["frames"], r["seconds"])
        for h in heights:
            b = r["bytes"].get(h, 0)
            tot[h] += b
            line += "  %8.1f %6.0f" % (b / 1024, b * 8 / 1000 / r["seconds"])
        log(line + "  %9.1f" % (sum(r["bytes"].values()) / 1024))
        secs += r["seconds"]
    log("  " + "-" * (len(head) - 2))
    line = "  %-18s %6s %6.1f" % ("TOTAL %d clips" % len(rows), "", secs)
    for h in heights:
        line += "  %8.1f %6.0f" % (tot[h] / 1024, tot[h] * 8 / 1000 / secs if secs else 0)
    total = sum(tot.values())
    log(line + "  %9.1f" % (total / 1024))
    log("  = %.2f MB (%s); budget for %d real clips: %d-%d MB" % (
        total / 1048576, ", ".join("%dp %.2f MB" % (h, tot[h] / 1048576) for h in heights), EXPECTED_CLIPS, *BUDGET_MB))
    real_rows = [r for r in rows if not r["placeholder"]]
    if len(real_rows) < len(rows):
        log("  * placeholder made from an old sprite sheet (%d of %d clips)" % (len(rows) - len(real_rows), len(rows)))
    if real_rows:
        real_bytes = sum(sum(r["bytes"].values()) for r in real_rows)
        real_secs = sum(r["seconds"] for r in real_rows)
        avg_s = mean_scene_seconds()
        log("  real footage: %d clips, %.0f kbit/s for both renditions -> %.1f MB projected for %d clips of %.1f s"
            " (average scene length)" % (len(real_rows), real_bytes * 8 / 1000 / real_secs,
                                         real_bytes / real_secs * avg_s * EXPECTED_CLIPS / 1048576, EXPECTED_CLIPS, avg_s))


# ====================================================================================================== commands

def out_dir_of(args) -> Path:
    return Path(args.out).resolve() if getattr(args, "out", None) else DEFAULT_OUT


def review_dir_of(args, default_on: bool) -> Optional[Path]:
    on = default_on if args.review is None else args.review
    if not on:
        return None
    d = Path(args.review_dir).resolve() if getattr(args, "review_dir", None) else REVIEW
    try:
        d.relative_to(REPO / "src")
        raise EncodeError("review files never go into the mod sources: " + str(d))
    except ValueError:
        return d


def take_settings(args) -> dict:
    return {"clip": args.clip, "in": args.in_frame, "out_frame": args.out_frame, "grade": args.grade,
            "exposure": args.exposure, "loop": args.loop, "poster": args.poster, "force": args.force}


def cmd_encode(args) -> int:
    take = Path(args.take).resolve()
    plan, source = plan_from_take(take, args, take_settings(args))
    if plan.clip not in known_clips():
        log("WARNING: %s is not a PreviewId clip in %s" % (plan.clip, rel(PREVIEW_ENUM)))
    out_dir = out_dir_of(args)
    encode_plan(plan, source, codec_from(args), out_dir, review_dir_of(args, True))
    print_report(clip_rows(out_dir, [plan.clip]), "this run")
    print_report(clip_rows(out_dir), "all clips in " + rel(out_dir))
    return 0


def cmd_sheet(args) -> int:
    plan, source = plan_from_sheet(Path(args.sheet).resolve(), args.clip, args)
    out_dir = out_dir_of(args)
    encode_plan(plan, source, codec_from(args, base=PLACEHOLDER_RATE), out_dir, review_dir_of(args, False))
    print_report(clip_rows(out_dir, [plan.clip]), "this run")
    return 0


def only_filter(args, clips: list) -> list:
    if not getattr(args, "only", None):
        return clips
    wanted = [c.strip() for c in args.only.split(",") if c.strip()]
    unknown = [c for c in wanted if c not in clips]
    if unknown:
        raise EncodeError("unknown clips in --only: %s" % unknown)
    return [c for c in clips if c in wanted]


def cmd_sheets(args) -> int:
    enum = known_clips()
    sheets = {p.stem: p for p in sorted(OLD_SHEETS.glob("*.jpg"))}
    for c in enum:
        if c not in sheets:
            log("WARNING: no old sheet for %s" % c)
    clips = only_filter(args, [c for c in (enum or sorted(sheets)) if c in sheets])
    out_dir = out_dir_of(args)
    done, failed, skipped = [], [], []
    t0 = time.time()
    for clip in clips:
        installed = out_dir / (clip + ".json")
        if installed.exists() and not args.force:
            try:
                real = not is_placeholder(json.loads(installed.read_text("utf-8")))
            except ValueError:
                real = False
            if real:
                skipped.append(clip)
                continue
        try:
            plan, source = plan_from_sheet(sheets[clip], clip, args)
            encode_plan(plan, source, codec_from(args, base=PLACEHOLDER_RATE), out_dir, review_dir_of(args, False))
            done.append(clip)
        except (EncodeError, OSError, subprocess.CalledProcessError, ValueError) as e:
            log("FAILED %s: %s: %s" % (clip, type(e).__name__, e))  # e.g. an unreadable sheet fails only its own clip
            failed.append(clip)
    log("")
    log("placeholders: %d encoded, %d failed %s, %d skipped (real footage installed) %s, %.0f s" % (
        len(done), len(failed), failed or "", len(skipped), skipped or "", time.time() - t0))
    print_report(clip_rows(out_dir, done), "placeholders encoded in this run")
    return 1 if failed else 0


def load_takes() -> dict:
    if not TAKES.exists():
        return {}
    try:
        takes = json.loads(TAKES.read_text("utf-8"))
    except ValueError as e:
        raise EncodeError("%s: %s" % (rel(TAKES), e))
    if not isinstance(takes, dict):
        raise EncodeError("%s must be an object {clip: take_dir | {take: ...}}" % rel(TAKES))
    return takes


TAKE_KEYS = {"take", "in", "outFrame", "stops", "focus", "grade", "exposure", "loop", "poster", "crf720", "crf360",
             "maxrate720", "maxrate360", "bufsize720", "bufsize360", "keyint", "refs", "preset", "force"}


def cmd_batch(args) -> int:
    takes = load_takes()
    if not takes:
        log("%s lists no takes yet" % rel(TAKES))
        return 0
    clips = only_filter(args, sorted(takes))
    out_dir = out_dir_of(args)
    done, failed = [], []
    t0 = time.time()
    for clip in clips:
        try:
            entry = takes[clip]
            if not isinstance(entry, (str, dict)):
                raise EncodeError("takes.json entry for %s must be a take path or an object" % clip)
            entry = {"take": entry} if isinstance(entry, str) else dict(entry)
            unknown = set(entry) - TAKE_KEYS
            if unknown or "take" not in entry:
                raise EncodeError("takes.json entry for %s: unknown keys %s or no 'take'" % (clip, sorted(unknown)))
            take = (HERE / entry["take"]).resolve()
            settings = {"clip": clip, "in": entry.get("in"), "out_frame": entry.get("outFrame"),
                        "stops": entry.get("stops"), "focus": entry.get("focus"),
                        "grade": entry.get("grade") or args.grade, "exposure": entry.get("exposure"),
                        "loop": entry.get("loop"), "poster": entry.get("poster"),
                        "force": entry.get("force", args.force)}
            codec_keys = {k: entry[k] for k in ("crf720", "crf360", "maxrate720", "maxrate360", "bufsize720",
                                                "bufsize360", "keyint", "refs", "preset") if k in entry}
            plan, source = plan_from_take(take, args, settings)
            encode_plan(plan, source, codec_from(args, codec_keys), out_dir, review_dir_of(args, True))
            done.append(clip)
        except (EncodeError, OSError, subprocess.CalledProcessError, KeyError, ValueError, TypeError) as e:
            log("FAILED %s: %s: %s" % (clip, type(e).__name__, e))  # a bad takes.json entry fails only its own clip
            failed.append(clip)
    log("")
    log("batch: %d encoded, %d failed %s, %.0f s" % (len(done), len(failed), failed or "", time.time() - t0))
    print_report(clip_rows(out_dir, done), "this run")
    print_report(clip_rows(out_dir), "all clips in " + rel(out_dir))
    return 1 if failed else 0


def cmd_report(args) -> int:
    out_dir = out_dir_of(args)
    print_report(clip_rows(out_dir), "all clips in " + rel(out_dir))
    return 0


def cmd_verify(args) -> int:
    files = [Path(f).resolve() for f in args.files] or sorted(out_dir_of(args).glob("*.srv"))
    if not files:
        log("nothing to verify")
        return 0
    ok, results = run_verifier(files, args.min_psnr if args.min_psnr is not None else DEFAULTS["min_psnr"])
    bad = [Path(r["file"]).name for r in results if not r.get("ok")]
    dec = [r["decodeMs"] for r in results if "decodeMs" in r and r.get("height") == 720]
    log("verified %d files: %s%s" % (len(results), "all OK" if ok else "FAILED " + ", ".join(bad),
                                     "; 720p JCodec decode %.1f-%.1f ms/frame" % (min(dec), max(dec)) if dec else ""))
    return 0 if ok else 1


SELFTEST_COLORS = [(0, 0, 0), (16, 16, 16), (64, 64, 64), (128, 128, 128), (192, 192, 192), (255, 255, 255),
                   (255, 0, 0), (0, 255, 0), (0, 0, 255), (255, 255, 0), (0, 255, 255), (255, 0, 255),
                   (200, 120, 60), (60, 120, 200), (40, 90, 30), (250, 210, 160), (120, 40, 140), (30, 30, 60),
                   (230, 80, 40), (90, 200, 120), (10, 40, 90), (245, 245, 200), (100, 70, 40), (180, 30, 30)]


SATURATED = [(255, 0, 0), (255, 200, 60), (60, 0, 0), (0, 0, 200), (250, 210, 160), (230, 80, 40), (40, 90, 30)]


def greyed_by_grades() -> list:
    """Runs saturated patches through every grade; lists those whose chroma falls below half (a grade bug)."""
    src = bytes(c for rgb in SATURATED for c in rgb)
    bad = []
    for name in GRADES:
        chain = ",".join(["format=rgb24"] + grade_filters(name) + ["format=rgb24"])
        out = subprocess.run([tool("ffmpeg"), "-hide_banner", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgb24",
                              "-s", "%dx1" % len(SATURATED), "-i", "-", "-vf", chain, "-frames:v", "1",
                              "-f", "rawvideo", "-pix_fmt", "rgb24", "-"], input=src, capture_output=True, check=True).stdout
        for k, c in enumerate(SATURATED):
            got = tuple(out[3 * k:3 * k + 3])
            if max(got) - min(got) < (max(c) - min(c)) / 2:
                bad.append("%s: %s -> %s" % (name, c, got))
    return bad


def cmd_selftest(args) -> int:
    """Encodes flat colour patches (no grade) and decodes them the way the player does (BT.709 limited range)."""
    sw, sh, cols, rows = 1920, 1080, 6, 4
    frame = np.zeros((sh, sw, 3), np.uint8)
    pw, ph = sw // cols, sh // rows
    for k, c in enumerate(SELFTEST_COLORS):
        frame[(k // cols) * ph:(k // cols + 1) * ph, (k % cols) * pw:(k % cols + 1) * pw] = c
    n = 30
    plan = Plan(clip="selftest", fps=30, frames=n, stops=[10, 20], focus=[], loop=(5, n), poster=12, grade="none",
                source="selftest colour patches", src_size=(sw, sh))
    source = Source(["-f", "rawvideo", "-pix_fmt", "rgb24", "-s", "%dx%d" % (sw, sh), "-framerate", "30", "-i", "-"],
                    "format=rgb24", lambda: (frame.tobytes() for _ in range(n)))
    out_dir = BUILD / "selftest"
    codec = codec_from(args)
    encode_plan(plan, source, codec, out_dir, None)
    meta = json.loads((out_dir / "selftest.json").read_text("utf-8"))
    worst_all = 0
    for w, h in RENDITIONS:
        srv = (out_dir / ("selftest_%d.srv" % h)).read_bytes()
        count = struct.unpack(">I", srv[16:20])[0]
        off, size = struct.unpack(">II", srv[24 + 8 * 15:24 + 8 * 16])
        stream = b"".join(srv[o:o + (s & 0x7FFFFFFF)] for o, s in
                          (struct.unpack(">II", srv[24 + 8 * i:32 + 8 * i]) for i in range(count)))
        tmp = BUILD / "selftest" / ("decode_%d.h264" % h)
        tmp.write_bytes(stream)
        rgb = decode_frames(tmp, w, h, [15])[15].astype(int)
        tmp.unlink()
        worst = 0
        qw, qh = w // cols, h // rows
        for k, c in enumerate(SELFTEST_COLORS):
            cy, cx = (k // cols) * qh + qh // 2, (k % cols) * qw + qw // 2
            got = rgb[cy - qh // 4:cy + qh // 4, cx - qw // 4:cx + qw // 4].reshape(-1, 3).mean(axis=0)
            err = float(np.abs(got - np.array(c)).max())
            if err > 4:
                log("   %dp patch %s decoded as %s" % (h, c, tuple(int(round(x)) for x in got)))
            worst = max(worst, err)
        log("   %dp: worst patch error %.2f levels (player conversion, BT.709 limited range)" % (h, worst))
        worst_all = max(worst_all, worst)
    ok = worst_all <= 4 and meta["stops"] == [10, 20] and meta["loop"] == {"start": 5, "end": n} and meta["poster"] == 12
    greyed = greyed_by_grades()
    for g in greyed:
        log("   grade turns a saturated colour grey: " + g)
    log("   %d grades keep saturated colours: %s" % (len(GRADES), "yes" if not greyed else "NO"))
    ok = ok and not greyed
    log("selftest %s" % ("OK" if ok else "FAILED"))
    return 0 if ok else 1


def main(argv: list) -> int:
    common = argparse.ArgumentParser(add_help=False)
    common.add_argument("--out", help="output folder (default %s)" % rel(DEFAULT_OUT))
    for _, h in RENDITIONS:
        common.add_argument("--crf%d" % h, type=float, help="x264 CRF for %dp (default %g)" % (h, DEFAULTS["crf%d" % h]))
        common.add_argument("--maxrate%d" % h, type=int, help="VBV max rate kbit/s (default %d)" % DEFAULTS["maxrate%d" % h])
        common.add_argument("--bufsize%d" % h, type=int, help="VBV buffer kbit (default %d)" % DEFAULTS["bufsize%d" % h])
    common.add_argument("--keyint", type=int, help="nominal GOP length (default %d)" % DEFAULTS["keyint"])
    common.add_argument("--refs", type=int, help="x264 reference frames (default %d; 0 = the preset's)" % DEFAULTS["refs"])
    common.add_argument("--preset", help="x264 preset (default %s)" % DEFAULTS["preset"])
    common.add_argument("--min-psnr", type=float, help="verifier threshold in dB (default %g)" % DEFAULTS["min_psnr"])
    common.add_argument("--no-verify", action="store_true", help="skip the JCodec verifier (not for release)")
    common.add_argument("--keep-temp", action="store_true", help="keep tools/previews/build/work/<clip>-<pid>")
    common.add_argument("--grade", help="grade preset: " + ", ".join(GRADES))
    common.add_argument("--review", dest="review", action="store_true", default=None, help="write the contact sheet")
    common.add_argument("--no-review", dest="review", action="store_false", help="no contact sheet")
    common.add_argument("--review-dir", help="contact sheet folder (default %s)" % rel(REVIEW))
    common.add_argument("--force", action="store_true",
                        help="encode takes that ended with an error; let sheets overwrite real footage")

    ap = argparse.ArgumentParser(description="Race preview video encoder (see the module docstring and README.md).")
    sub = ap.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("encode", parents=[common], help="encode a Preview Director take")
    p.add_argument("take")
    p.add_argument("--clip", help="clip id (default: from meta.json)")
    p.add_argument("--in", dest="in_frame", type=int, help="first source frame kept")
    p.add_argument("--out-frame", dest="out_frame", type=int, help="first source frame dropped (exclusive end)")
    p.add_argument("--exposure", type=float, help="gamma lift for a dark take (default: measured; 1 = off)")
    p.add_argument("--loop", help="loop range START:END in output frames (END exclusive)")
    p.add_argument("--poster", type=int, help="poster frame (output frame number)")
    p.set_defaults(fn=cmd_encode)
    p = sub.add_parser("sheet", parents=[common], help="placeholder clip from an old 4x4 sprite sheet")
    p.add_argument("sheet")
    p.add_argument("clip")
    p.set_defaults(fn=cmd_sheet)
    p = sub.add_parser("sheets", parents=[common], help="placeholders for every old sprite sheet")
    p.add_argument("--only", help="comma-separated clip ids")
    p.set_defaults(fn=cmd_sheets)
    p = sub.add_parser("batch", parents=[common], help="re-encode every take in takes.json")
    p.add_argument("--only", help="comma-separated clip ids")
    p.set_defaults(fn=cmd_batch)
    p = sub.add_parser("report", parents=[common], help="size table of the output folder")
    p.set_defaults(fn=cmd_report)
    p = sub.add_parser("verify", parents=[common], help="run the JCodec verifier")
    p.add_argument("files", nargs="*")
    p.set_defaults(fn=cmd_verify)
    p = sub.add_parser("selftest", parents=[common], help="colour/format round trip of the pipeline")
    p.set_defaults(fn=cmd_selftest)
    args = ap.parse_args(argv)
    try:
        return args.fn(args)
    except EncodeError as e:
        log("ERROR: %s" % e)
        return 1
    except KeyboardInterrupt:
        log("interrupted")
        return 130


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
