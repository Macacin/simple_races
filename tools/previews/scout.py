#!/usr/bin/env python3
"""Location scouting for preview scenes, driven through the Preview Director (see dctl.py).

  scout.py find <clip> --biome minecraft:x | --structure minecraft:x | --at X,Y,Z
                [--mode land|water|cave] [--from X,Y,Z] [--radius 40] [--count 3] [--depth 5,14]
                [--allow-wet 0.3] [--pick N] [--no-shots]
      Ranks anchor candidates around the located biome/structure using the scene's own footprint (actor, prep
      coordinates, camera keys), camera probes and camera->subject sight lines, teleports there and renders
      previsualisation shots from the scene's camera keys at the scene's time of day into a contact sheet.
  scout.py shots <clip> X,Y,Z         previs shots for a given anchor (no search)
  scout.py set <clip> X,Y,Z           store the anchor in locations.json (dctl.py run uses it)

Anchors live in tools/previews/locations.json ({clip: [x, y, z]}) so the scene files stay untouched.
"""
import json
import math
import os
import re
import sys

import dctl

HERE = os.path.dirname(os.path.abspath(__file__))
LOC_FILE = os.path.join(HERE, "locations.json")
SHOT_DIR = os.environ.get("SR_SCOUT_DIR", os.path.join(HERE, "review", "scout"))
REL = re.compile(r"@\(\s*(-?[0-9.]+)\s*,\s*(-?[0-9.]+)\s*,\s*(-?[0-9.]+)\s*\)")


def load_scene(clip):
    with open(os.path.join(HERE, "scenes", clip + ".json"), encoding="utf-8") as f:
        return json.load(f)


def load_locations():
    if os.path.exists(LOC_FILE):
        with open(LOC_FILE, encoding="utf-8") as f:
            return json.load(f)
    return {}


def save_location(clip, anchor):
    locs = load_locations()
    locs[clip] = anchor
    with open(LOC_FILE, "w", encoding="utf-8") as f:
        json.dump(locs, f, indent=1, sort_keys=True)
    print("anchor", clip, "=", anchor)


def rel_points(scene):
    """All anchor-relative points a scene uses: actor, prep @(..) coordinates, camera keys, focus positions."""
    pts = []
    actor = scene.get("actor") or {}
    if isinstance(actor.get("pos"), list):
        pts.append(actor["pos"])
    for c in scene.get("prep") or []:
        for m in REL.finditer(c):
            pts.append([float(m.group(1)), float(m.group(2)), float(m.group(3))])
    for a in scene.get("actions") or []:
        for k in ("pos", "block"):
            if isinstance(a.get(k), list):
                pts.append(a[k])
    for k in camera_keys(scene):
        if isinstance(k.get("pos"), list):
            pts.append(k["pos"])
    return pts


def camera_keys(scene):
    cam = scene.get("camera") or {}
    return [k for k in cam.get("keys") or [] if isinstance(k, dict)]


def footprint(scene):
    pts = [p for p in rel_points(scene) if abs(p[0]) < 40 and abs(p[2]) < 40]
    if not pts:
        return [-6, -6, 6, 6]
    xs = [p[0] for p in pts]
    zs = [p[2] for p in pts]
    clamp = lambda v: max(-14, min(14, v))
    box = [clamp(math.floor(min(xs))), clamp(math.floor(min(zs))), clamp(math.ceil(max(xs))), clamp(math.ceil(max(zs)))]
    # The actor/subject area must be at least 5x5.
    box[0] = min(box[0], -2)
    box[1] = min(box[1], -2)
    box[2] = max(box[2], 2)
    box[3] = max(box[3], 2)
    return box


def _key_pos(k, actor_pos):
    """A key's anchor-relative position; actor-relative keys are approximated from the actor's start position."""
    pos = k.get("pos")
    if isinstance(pos, list):
        return pos
    if isinstance(pos, dict) and pos.get("entity") == "actor" and isinstance(pos.get("offset"), list):
        o = pos["offset"]
        return [actor_pos[0] + o[0], actor_pos[1] + o[1], actor_pos[2] + o[2]]
    return None


def _in_view(pos, look, target, fov):
    """True when target lies inside a 16:9 frame from pos looking at look (fov = vertical degrees)."""
    d = [look[i] - pos[i] for i in range(3)]
    t = [target[i] - pos[i] for i in range(3)]
    dn = math.sqrt(sum(v * v for v in d)) or 1.0
    tn = math.sqrt(sum(v * v for v in t)) or 1.0
    cos = sum(d[i] * t[i] for i in range(3)) / (dn * tn)
    half_h = math.atan(math.tan(math.radians(fov) / 2) * 16 / 9)
    return cos > math.cos(half_h)


def probes_and_sight(scene, want):
    probes, sight = [], []
    actor = scene.get("actor") or {}
    a = actor.get("pos") if isinstance(actor.get("pos"), list) else [0.5, 0, 0.5]
    chest = [a[0], a[1] + 1.2, a[2]]
    for k in camera_keys(scene):
        pos = _key_pos(k, a)
        if pos is None:
            continue
        static = isinstance(k.get("pos"), list)
        if static:
            probes.append({"pos": pos, "want": want})
        look = k.get("lookAt")
        if isinstance(look, list) and static:
            sight.append([pos, look])
        # The hero must not be hidden behind a trunk or boulder: a sight line to the actor's start position from
        # every key that frames it (exact for static keys, approximate for actor-relative ones).
        if look == "actor" or (isinstance(look, list) and _in_view(pos, look, chest, k.get("fov", 60))):
            sight.append([pos, chest])
    if isinstance(actor.get("pos"), list):
        probes.append({"pos": [a[0], a[1] + 0.5, a[2]], "want": want})
        probes.append({"pos": [a[0], a[1] + 1.5, a[2]], "want": want})
    return probes, sight


def vec3(s):
    return [float(v) for v in s.split(",")]


def previs(clip, scene, anchor, tag):
    """Teleport near the anchor, set the scene's time and render shots from the scene's camera keys + an overview."""
    os.makedirs(SHOT_DIR, exist_ok=True)
    dim = scene.get("dimension", "minecraft:overworld")
    ax, ay, az = anchor
    dctl_op({"op": "cmd", "cmd": "/time set %d" % int(scene.get("time", 6000))})
    dctl_op({"op": "cmd", "cmd": "/weather %s" % scene.get("weather", "clear")})
    actor = scene.get("actor") or {}
    apos = actor.get("pos") or [0.5, 0, 0.5]
    dctl_op({"op": "tp", "dimension": dim, "pos": [ax + apos[0], ay + apos[1], az + apos[2]],
             "yaw": actor.get("yaw", 0), "pitch": 0})
    dctl_op({"op": "wait", "frames": 150}, wait=120)
    keys = camera_keys(scene)
    picks = []
    if keys:
        picks = [keys[0], keys[len(keys) // 2], keys[-1]]
    names = []
    for i, k in enumerate(picks):
        pos, look = k.get("pos"), k.get("lookAt")
        if not isinstance(pos, list):
            continue
        op = {"op": "shot", "name": "%s_%s_k%d" % (clip, tag, i), "pos": [ax + pos[0], ay + pos[1], az + pos[2]],
              "fov": k.get("fov", 60), "outWidth": 960, "waitFrames": 30 if i else 90}
        if isinstance(look, list):
            op["lookAt"] = [ax + look[0], ay + look[1], az + look[2]]
        r = dctl_op(op, wait=120)
        if r.get("ok"):
            names.append(op["name"])
    # Overview from high south-west and from north-east.
    for j, (dx, dz) in enumerate(((-14, 14), (14, -14))):
        name = "%s_%s_ov%d" % (clip, tag, j)
        r = dctl_op({"op": "shot", "name": name, "pos": [ax + dx, ay + 12, az + dz], "lookAt": [ax, ay, az],
                     "fov": 70, "outWidth": 960, "waitFrames": 20}, wait=120)
        if r.get("ok"):
            names.append(name)
    local = os.path.join(SHOT_DIR, "_pull")
    os.makedirs(local, exist_ok=True)
    for n in names:
        dctl.subprocess.run(["scp", "-q", *dctl.SSH_OPTS, dctl.HOST + ":" + dctl.ROOT_SCP + "/shots/" + n + ".jpg", local],
                            check=False)
    return sheet(clip, tag, [os.path.join(local, n + ".jpg") for n in names])


def sheet(clip, tag, files):
    from PIL import Image, ImageDraw
    imgs = [Image.open(f).convert("RGB") for f in files if os.path.exists(f)]
    if not imgs:
        return None
    w, h = 640, 360
    cols = 3
    rows = (len(imgs) + cols - 1) // cols
    out = Image.new("RGB", (cols * w, rows * h), (20, 20, 20))
    d = ImageDraw.Draw(out)
    for i, (im, f) in enumerate(zip(imgs, files)):
        im = im.resize((w, h), Image.LANCZOS)
        x, y = (i % cols) * w, (i // cols) * h
        out.paste(im, (x, y))
        d.text((x + 8, y + 6), os.path.basename(f)[:-4], fill=(255, 255, 0))
    path = os.path.join(SHOT_DIR, "%s_%s.jpg" % (clip, tag))
    out.save(path, quality=85)
    print("sheet", path)
    return path


def dctl_op(op, wait=300):
    oid = dctl.send(op)
    r = dctl.wait(oid, wait)
    if not r.get("ok", True) or r.get("error"):
        print("  !", op.get("op"), r.get("error"))
    return r


def main(argv):
    if len(argv) < 2:
        print(__doc__)
        return 1
    cmd, clip = argv[0], argv[1]
    args = {}
    i = 2
    while i < len(argv):
        a = argv[i]
        if a.startswith("--"):
            if i + 1 < len(argv) and not argv[i + 1].startswith("--"):
                args[a[2:]] = argv[i + 1]
                i += 2
            else:
                args[a[2:]] = True
                i += 1
        else:
            args.setdefault("_pos", []).append(a)
            i += 1
    scene = load_scene(clip)
    if cmd == "set":
        save_location(clip, [int(round(v)) for v in vec3(args["_pos"][0])])
        return 0
    if cmd == "shots":
        previs(clip, scene, [int(round(v)) for v in vec3(args["_pos"][0])], "manual")
        return 0
    if cmd != "find":
        print(__doc__)
        return 1
    mode = args.get("mode", "land")
    want = "water" if mode == "water" else "open"
    probes, sight = probes_and_sight(scene, want)
    op = {"op": "scout", "dimension": scene.get("dimension", "minecraft:overworld"), "mode": mode,
          "box": footprint(scene), "probes": probes, "sight": sight, "tp": True,
          "radius": int(args.get("radius", 40)), "count": int(args.get("count", 3))}
    for k in ("biome", "structure"):
        if k in args:
            op[k] = args[k]
    if "at" in args:
        op["at"] = vec3(args["at"])
    if "from" in args:
        op["from"] = vec3(args["from"])
    if "depth" in args:
        op["depth"] = [int(v) for v in args["depth"].split(",")]
    if "allow-wet" in args:
        op["allowWet"] = float(args["allow-wet"])
    print("scout", clip, "box", op["box"], "probes", len(probes), "sight", len(sight))
    r = dctl_op(op, wait=600)
    print(json.dumps({k: v for k, v in r.items() if k != "id"}, ensure_ascii=False))
    cands = r.get("candidates") or []
    if not cands:
        return 2
    pick = int(args.get("pick", 0))
    anchor = cands[min(pick, len(cands) - 1)]["anchor"]
    if not args.get("no-shots"):
        previs(clip, scene, anchor, "c%d" % pick)
    print("candidate anchor", anchor, "-> store with: scout.py set", clip, ",".join(map(str, anchor)))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
