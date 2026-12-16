#!/usr/bin/env python3
"""Remote control for the Preview Director running on the filming PC.

Ops are JSON files dropped into <gameDir>/sr_director/inbox over SSH; results come back from outbox/<id>.json.

  dctl.py status                         live status.json
  dctl.py log [N]                        last N lines of director.log
  dctl.py op '{"op":"ping"}' [--wait S]  send an op and wait for its result
  dctl.py run <clip> [--preview] [--take N] [--anchor X,Y,Z] [--wait S]
                                         film a scene from tools/previews/scenes/<clip>.json (anchor from
                                         locations.json unless given)
  dctl.py push <clip>...                 upload scene files
  dctl.py pull <remote-subdir> <local-dir>   copy frames back (e.g. out/dwarf_feat/take_1)

Environment: SR_HOST (default bprol@192.168.1.111), SR_GAMEDIR (Windows path of .minecraft).
SR_LOCAL=<game dir> drives a director on this machine instead (e.g. the dev client: gradlew runClient
-PpreviewDirector, game dir simple_races/run); status, log, op, push and run work through local files.
UI-check ops: {"op":"screen"} (screen class, GUI size, widgets), {"op":"press","i":N|"text":".."},
{"op":"mouse","x":gx,"y":gy[,"click":0]} (GUI-scaled cursor), {"op":"key","key":"key.keyboard.f2"} (screenshot).
"""
import json
import os
import shutil
import subprocess
import sys
import tempfile
import time
import uuid

HOST = os.environ.get("SR_HOST", "bprol@192.168.1.111")
GAMEDIR = os.environ.get("SR_GAMEDIR", r"C:\Users\bprol\AppData\Roaming\PolyMC\instances\1.21.1\.minecraft")
ROOT_WIN = GAMEDIR + r"\sr_director"
ROOT_SCP = ROOT_WIN.replace("\\", "/")
HERE = os.path.dirname(os.path.abspath(__file__))
LOCAL = os.environ.get("SR_LOCAL")
LOCAL_ROOT = os.path.join(LOCAL, "sr_director") if LOCAL else None
CTL = os.path.join(tempfile.gettempdir(), "sr_director_ssh_%r@%h")
SSH_OPTS = ["-o", "BatchMode=yes", "-o", "ControlMaster=auto", "-o", "ControlPath=" + CTL, "-o", "ControlPersist=900"]


def ssh(cmd, check=True):
    r = subprocess.run(["ssh", *SSH_OPTS, HOST, cmd], capture_output=True)
    out = r.stdout.decode("utf-8", errors="replace")
    if check and r.returncode != 0:
        raise RuntimeError("ssh failed (%d): %s %s" % (r.returncode, out, r.stderr.decode("utf-8", "replace")))
    return out


def scp_to(local, remote):
    if LOCAL:
        dst = os.path.join(LOCAL_ROOT, remote[len(ROOT_SCP) + 1:]) if remote.startswith(ROOT_SCP + "/") else remote
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        shutil.copyfile(local, dst)
        return
    subprocess.run(["scp", "-q", *SSH_OPTS, local, HOST + ":" + remote], check=True)


def read_remote(rel):
    if LOCAL:
        p = os.path.join(LOCAL_ROOT, *rel.split("\\"))
        if not os.path.exists(p):
            return None
        with open(p, encoding="utf-8", errors="replace") as f:
            out = f.read()
        return out if out.strip() else None
    out = ssh('if exist "%s\\%s" type "%s\\%s"' % (ROOT_WIN, rel, ROOT_WIN, rel), check=False)
    return out if out.strip() else None


def send(op):
    op = dict(op)
    op.setdefault("id", time.strftime("%H%M%S") + "_" + op.get("op", "op") + "_" + uuid.uuid4().hex[:4])
    with tempfile.NamedTemporaryFile("w", suffix=".json", delete=False, encoding="utf-8") as f:
        json.dump(op, f)
        local = f.name
    if LOCAL:
        inbox = os.path.join(LOCAL_ROOT, "inbox")
        os.makedirs(inbox, exist_ok=True)
        shutil.move(local, os.path.join(inbox, op["id"] + ".tmp"))
        os.replace(os.path.join(inbox, op["id"] + ".tmp"), os.path.join(inbox, op["id"] + ".json"))
        return op["id"]
    tmp_remote = ROOT_SCP + "/inbox/" + op["id"] + ".tmp"
    scp_to(local, tmp_remote)
    os.unlink(local)
    ssh('move /Y "%s\\inbox\\%s.tmp" "%s\\inbox\\%s.json" >NUL' % (ROOT_WIN, op["id"], ROOT_WIN, op["id"]))
    return op["id"]


def wait(op_id, timeout):
    t0 = time.time()
    last_status = 0
    while time.time() - t0 < timeout:
        text = read_remote("outbox\\%s.json" % op_id)
        if text:
            try:
                return json.loads(text)
            except json.JSONDecodeError:
                pass
        if time.time() - last_status > 15:
            last_status = time.time()
            st = read_remote("status.json")
            if st:
                try:
                    s = json.loads(st)
                    d = s.get("detail", {})
                    print("  .. %s fps=%s %s" % (s.get("op"), s.get("fps"),
                                                 " ".join("%s=%s" % kv for kv in d.items())), flush=True)
                except json.JSONDecodeError:
                    pass
        time.sleep(1.0)
    return {"ok": False, "error": "timeout waiting for %s" % op_id}


def main(argv):
    if not argv:
        print(__doc__)
        return 1
    cmd = argv[0]
    wait_s = 600
    if "--wait" in argv:
        wait_s = float(argv[argv.index("--wait") + 1])
    if cmd == "status":
        print(read_remote("status.json"))
    elif cmd == "log":
        n = int(argv[1]) if len(argv) > 1 else 40
        if LOCAL:
            print("".join((read_remote("director.log") or "").splitlines(True)[-n:]))
            return 0
        print(ssh('powershell -NoProfile -Command "Get-Content -Tail %d \'%s\\director.log\'"' % (n, ROOT_WIN), check=False))
    elif cmd == "op":
        op = json.loads(argv[1])
        oid = send(op)
        print(json.dumps(wait(oid, wait_s), indent=2, ensure_ascii=False))
    elif cmd == "push":
        for clip in argv[1:]:
            if clip.startswith("--"):
                break
            scp_to(os.path.join(HERE, "scenes", clip + ".json"), ROOT_SCP + "/scenes/" + clip + ".json")
            print("pushed", clip)
    elif cmd == "run":
        clip = argv[1]
        scp_to(os.path.join(HERE, "scenes", clip + ".json"), ROOT_SCP + "/scenes/" + clip + ".json")
        op = {"op": "run", "scene": clip}
        locs_file = os.path.join(HERE, "locations.json")
        if "--anchor" in argv:
            op["anchor"] = [float(v) for v in argv[argv.index("--anchor") + 1].split(",")]
        elif os.path.exists(locs_file):
            with open(locs_file, encoding="utf-8") as f:
                locs = json.load(f)
            if clip in locs:
                op["anchor"] = locs[clip]
        if "--preview" in argv:
            op["preview"] = True
        if "--take" in argv:
            op["take"] = argv[argv.index("--take") + 1]
        if "--dry" in argv:
            op["dry"] = True
        oid = send(op)
        print(json.dumps(wait(oid, wait_s), indent=2, ensure_ascii=False))
    elif cmd == "pull":
        remote, local = argv[1], argv[2]
        os.makedirs(local, exist_ok=True)
        subprocess.run(["scp", "-q", "-r", *SSH_OPTS, HOST + ":" + ROOT_SCP + "/" + remote + "/*", local], check=True)
        print("pulled", remote, "->", local)
    else:
        print(__doc__)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
