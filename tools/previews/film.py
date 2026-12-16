#!/usr/bin/env python3
"""Unattended filming of preview scenes on the filming PC (Preview Director, see dctl.py / scout.py).

  film.py <clip>... [--preview] [--rescout] [--take N] [--settle N] [--until HH:MM]
  film.py todo                      clips with a scene + set recipe and no recorded take yet

--until HH:MM starts no new clip after that local time (the filming PC is borrowed for a fixed window).

Per clip: find an anchor if locations.json has none (sets.json recipe -> scout op, first candidate that is at least
24 blocks from every anchor already used), film a take, pull the frames to frames/<clip>/<take>, write a contact
sheet review/<clip>_<take>.jpg, record the take in takes.json and print a short report.
"""
import json
import os
import subprocess
import sys
import time

import dctl
import scout

HERE = os.path.dirname(os.path.abspath(__file__))
SETS = os.path.join(HERE, "sets.json")
TAKES = os.path.join(HERE, "takes.json")
ERR_WORDS = ("Неизвестн", "Некоррект", "шибк", "Unknown", "Incorrect", "expected", "Invalid", "Неверн", "<--[",
             "не найден", "not found", "Нельзя", "Cannot")


def load(path, default):
    if os.path.exists(path):
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    return default


def save(path, data):
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=1, sort_keys=True, ensure_ascii=False)


def find_anchor(clip, scene, spec):
    used = [v for k, v in scout.load_locations().items() if k != clip]
    mode = spec.get("mode", "land")
    want = "water" if mode == "water" else "open"
    probes, sight = scout.probes_and_sight(scene, want)
    op = {"op": "scout", "dimension": scene.get("dimension", "minecraft:overworld"), "mode": mode,
          "box": scout.footprint(scene), "probes": probes, "sight": sight, "tp": True, "radius": 40, "count": 5}
    for k in ("biome", "structure", "depth", "allowWet", "headroom", "from", "radius", "skip", "searchRadius", "at"):
        if k in spec:
            op[k] = spec[k]
    r = scout.dctl_op(op, wait=900)
    cands = r.get("candidates") or []
    print("  scout:", r.get("error") or "", "center", r.get("center"), "dist", r.get("distance"), "locate ms",
          r.get("locateMs"), "candidates", len(cands))
    for c in cands:
        a = list(c["anchor"])
        if spec.get("anchorY") == "surface" and "surfaceY" in c:
            a[1] = c["surfaceY"]
        if all(abs(a[0] - u[0]) >= 24 or abs(a[2] - u[2]) >= 24 for u in used):
            print("  anchor", a, {k: v for k, v in c.items() if k not in ("anchor",)})
            scout.save_location(clip, a)
            return a
    return None


def contact_sheet(clip, take, local, meta):
    from PIL import Image, ImageDraw
    frames = meta.get("frames", 0)
    stops = meta.get("stops") or []
    idx = sorted(set(list(range(0, frames, max(1, frames // 15))) + list(stops)))[:18]
    w, h, cols = 320, 180, 6
    rows = (len(idx) + cols - 1) // cols
    out = Image.new("RGB", (cols * w, rows * h), (16, 16, 16))
    d = ImageDraw.Draw(out)
    for k, i in enumerate(idx):
        p = os.path.join(local, "f_%05d.jpg" % i)
        if not os.path.exists(p):
            continue
        x, y = (k % cols) * w, (k // cols) * h
        out.paste(Image.open(p).convert("RGB").resize((w, h), Image.LANCZOS), (x, y))
        if i in stops:
            d.rectangle([x, y, x + w - 1, y + h - 1], outline=(255, 60, 60), width=3)
        d.text((x + 5, y + 3), str(i), fill=(255, 255, 0))
    os.makedirs(os.path.join(HERE, "review"), exist_ok=True)
    path = os.path.join(HERE, "review", "%s_%s.jpg" % (clip, take))
    out.save(path, quality=82)
    return path


def film(clip, args):
    scene = scout.load_scene(clip)
    sets = load(SETS, {})
    spec = sets.get(clip, {})
    locs = scout.load_locations()
    anchor = locs.get(clip)
    if anchor is None or "rescout" in args:
        if spec.get("manual") and "rescout" not in args:
            print("  %s needs a manual location (sets.json manual=true); skipped" % clip)
            return False
        if not spec:
            print("  no sets.json recipe for", clip)
            return False
        anchor = find_anchor(clip, scene, spec)
        if anchor is None:
            print("  no usable anchor for", clip)
            return False
    dctl.scp_to(os.path.join(HERE, "scenes", clip + ".json"), dctl.ROOT_SCP + "/scenes/" + clip + ".json")
    op = {"op": "run", "scene": clip, "anchor": anchor}
    if "preview" in args:
        op["preview"] = True
    for k in ("take", "settle"):
        if k in args:
            op[k] = int(args[k])
    t0 = time.time()
    r = scout.dctl_op(op, wait=1800)
    dt = time.time() - t0
    bad = []
    for p in r.get("prep") or []:
        for line in p.get("out") or []:
            if any(w in line for w in ERR_WORDS):
                bad.append("%s -> %s" % (p.get("cmd", "")[:90], line[:120]))
    print("  %s %s in %.0fs: frames %s late %s (max %s) rate %s settle %s frameMs %s" % (
        clip, "OK" if r.get("ok") else "FAILED " + str(r.get("error")), dt, r.get("written"), r.get("lateFrames"),
        r.get("maxLateTicks"), r.get("tickRate"), r.get("settle"), r.get("frameMs")))
    for w in (r.get("warnings") or [])[:8]:
        print("   warn:", w)
    for b in bad[:8]:
        print("   prep:", b)
    if not r.get("ok") or not r.get("dir"):
        return False
    take = os.path.basename(r["dir"])
    local = os.path.join(HERE, "frames", clip, take)
    os.makedirs(local, exist_ok=True)
    subprocess.run(["scp", "-q", "-r", *dctl.SSH_OPTS, dctl.HOST + ":" + dctl.ROOT_SCP + "/" + r["dir"] + "/*", local],
                   check=True)
    with open(os.path.join(local, "meta.json"), encoding="utf-8") as f:
        meta = json.load(f)
    sheet = contact_sheet(clip, take, local, meta)
    if "preview" not in args:
        takes = load(TAKES, {})
        takes[clip] = os.path.relpath(local, HERE)
        save(TAKES, takes)
    print("  sheet", sheet)
    return True


def alive():
    """The game answers a ping within a minute (it does not while frozen or after a crash)."""
    for _ in range(2):
        try:
            r = dctl.wait(dctl.send({"op": "ping"}), 60)
        except Exception as e:  # ssh down
            print("  ping failed:", e)
            r = {}
        if r.get("ok", False) and not r.get("error"):
            return True
    return False


def main(argv):
    if not argv:
        print(__doc__)
        return 1
    args, clips = {}, []
    i = 0
    while i < len(argv):
        a = argv[i]
        if a.startswith("--"):
            key = a[2:]
            if key in ("take", "settle", "until") and i + 1 < len(argv):
                args[key] = argv[i + 1]
                i += 2
                continue
            args[key] = True
        else:
            clips.append(a)
        i += 1
    if clips == ["todo"]:
        sets = load(SETS, {})
        takes = load(TAKES, {})
        clips = sorted(c for c in sets if not c.startswith("_") and c not in takes
                       and os.path.exists(os.path.join(HERE, "scenes", c + ".json")) and not sets[c].get("manual"))
        print("todo:", " ".join(clips))
    ok = 0
    for clip in clips:
        print("==", clip, time.strftime("%H:%M:%S"), flush=True)
        if args.get("until") and time.strftime("%H:%M") >= args["until"]:
            print("  past --until %s; batch stopped before %s" % (args["until"], clip))
            break
        if not alive():
            print("  director does not answer a ping; batch stopped before", clip)
            break
        try:
            if film(clip, args):
                ok += 1
        except Exception as e:  # keep the batch going
            print("  ERROR", clip, e)
        sys.stdout.flush()
    print("done %d/%d" % (ok, len(clips)))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
