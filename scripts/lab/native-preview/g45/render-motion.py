"""Encode the Compose host tour at the captured clock rate. No generated frames."""
import argparse
import hashlib
from pathlib import Path
import subprocess

SCENES = [
    ("journal", 24), ("activity", 24), ("list", 24), ("pocket", 24),
    ("stretch", 18), ("spill", 24), ("recover", 16), ("accounts", 24),
    ("hero", 24), ("deck", 24), ("veil", 24), ("unveil", 24),
    ("menu", 24), ("dismiss", 24), ("add", 24), ("transfer", 24),
    ("income", 24), ("edit", 34),
]


def frames(folder):
    for scene, count in SCENES:
        paths = [folder / f"tour-{scene}-{i:02}.png" for i in range(1, count+1)]
        if len({hashlib.sha256(f.read_bytes()).digest() for f in paths}) < 2:
            raise ValueError(f"No visual change in {scene}")
        yield from paths
        # Short reading pause between the independent test actions.
        if scene not in {"stretch", "spill"}:
            yield from [paths[-1]] * 8


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("captures", type=Path)
    parser.add_argument("video", type=Path)
    args = parser.parse_args()
    ordered = list(frames(args.captures))
    with subprocess.Popen([
        "ffmpeg", "-loglevel", "error", "-n", "-f", "image2pipe", "-framerate", "125/4",
        "-vcodec", "png", "-i", "-", "-an", "-codec:v", "libx264", "-threads", "2",
        "-pix_fmt", "yuv420p", "-crf", "16", "-movflags", "+faststart", str(args.video),
    ], stdin=subprocess.PIPE) as video:
        for frame in ordered:
            video.stdin.write(frame.read_bytes())
        video.stdin.close()
        if video.wait():
            raise SystemExit("FFmpeg could not encode the tour")
    print(f"{len(SCENES)} scenes, {sum(n for _, n in SCENES)} captures, {len(ordered)} frames")
