#!/usr/bin/env python3
"""Exposure lift for dark takes (dusk/night/cave scenes rendered with shaders come out at a median luma of 0.04-0.07).

A constant per-clip gamma is used (no per-frame auto exposure, which would pump): the clip's median luma is measured
over every 10th frame and lifted towards TARGET. Bright clips (median >= THRESHOLD) are left alone.

  exposure.py <frames_dir>...       print median luma and the gamma that would be applied

encode.py calls lift_for_take() and adds curve_filter() in front of the grade.
"""
import glob
import math
import os
import sys

TARGET = 0.17
THRESHOLD = 0.12
MAX_GAMMA = 2.1
POINTS = (0.0, 0.01, 0.02, 0.035, 0.05, 0.075, 0.1, 0.15, 0.2, 0.3, 0.45, 0.6, 0.8, 1.0)


def median_luma(frames_dir, step=10):
    from PIL import Image
    files = sorted(glob.glob(os.path.join(frames_dir, "f_*.jpg")))[::step]
    values = []
    for f in files:
        im = Image.open(f).convert("L").resize((320, 180))
        hist = im.histogram()
        total = sum(hist)
        values.append(sum(i * n for i, n in enumerate(hist)) / (255.0 * total))
    if not values:
        return None
    values.sort()
    return values[len(values) // 2]


def gamma_for(median):
    if median is None or median >= THRESHOLD or median <= 0:
        return 1.0
    g = math.log(median) / math.log(TARGET)
    return round(max(1.0, min(MAX_GAMMA, g)), 2)


def lift_for_take(frames_dir, override=None):
    """Gamma for a take folder; override (from the scene's "exposure" field) wins when given."""
    if override is not None:
        return float(override)
    return gamma_for(median_luma(frames_dir))


def curve_points(gamma):
    """pchip control points of y = x^(1/gamma) with a linear toe below 0.01 (no noise blow-up in the blacks)."""
    toe = 0.01 ** (1.0 / gamma) / 0.01
    pts = []
    for x in POINTS:
        y = x * toe if x <= 0.01 else x ** (1.0 / gamma)
        pts.append("%g/%.4f" % (x, min(1.0, y)))
    return " ".join(pts)


def curve_filter(gamma):
    """ffmpeg filter for 16-bit RGB (after format=gbrp16le), or None for gamma 1."""
    if gamma is None or abs(gamma - 1.0) < 0.02:
        return None
    return "curves=interp=pchip:all='%s'" % curve_points(gamma)


if __name__ == "__main__":
    for d in sys.argv[1:]:
        m = median_luma(d)
        print("%-60s median %.3f gamma %.2f" % (d, m if m is not None else -1, gamma_for(m)))
