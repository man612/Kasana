"""Build one offline HTML. The default performs no network requests."""

import argparse
import base64
import hashlib
import json
from pathlib import Path
from time import sleep

HERE = Path(__file__).resolve().parent
SOURCE = HERE / "prototype"
ASSETS = SOURCE / "assets"
CATALOG = json.loads((ASSETS / "references.json").read_text(encoding="utf8"))


def text(file):
    return (SOURCE / file).read_text(encoding="utf8")


def encode(data):
    return base64.b64encode(data).decode("ascii")


def get_image(key, folder, fetch):
    path = folder / (key + ".png")
    meta = CATALOG[key]
    if path.exists():
        data = path.read_bytes()
    elif fetch:
        import requests

        for attempt in range(3):
            try:
                with requests.get(meta["source"], stream=True, timeout=12) as response:
                    response.raise_for_status()
                    data = response.raw.read(meta["bytes"] + 1, decode_content=True)
                    break
            except requests.RequestException as error:
                if attempt == 2:
                    print(f"Unavailable model {key}: {error}")
                    return None
                sleep(1 + attempt)
    else:
        return None
    if hashlib.sha256(data).hexdigest() != meta["sha256"]:
        raise ValueError(
            f"{key} changed. Check provenance and dimensions before updating references."
        )
    if not path.exists():
        path.parent.mkdir(exist_ok=True, parents=True)
        path.write_bytes(data)
    return "data:image/png;base64," + encode(data)


def build(folder, fetch, output):
    images = {}
    for key in CATALOG:
        images[key] = get_image(key, folder, fetch)
        if fetch and key.startswith("y") and images[key] is None:
            print("Skipping incomplete 360° sequence")
            fetch = False
    frames = [images[f"y{i}"] for i in range(1, 37)]
    art = [
        images["vario"],
        images["mpv"],
        frames if all(frames) else None,
        images["bp1"],
    ]
    app = (
        text("app.js")
        .replace("ICONS_JSON", text("assets/lucide.json"))
        .replace("ART_JSON", json.dumps(art))
    )
    css = text("layout.css").replace(
        "@studio",
        "data:image/png;base64," + encode((ASSETS / "studio.png").read_bytes()),
    )
    for font in ASSETS.glob("*.woff2"):
        css = css.replace("@" + font.stem, encode(font.read_bytes()))
    doc = (
        text("index.template.html")
        .replace("/* STYLE */", css)
        .replace("/* MOTION */", text("motion.js"))
        .replace("/* APP */", app)
    )
    doc += "\n<!-- " + text("assets/NOTICES.txt").replace("--", "—") + " -->\n"
    output.parent.mkdir(parents=True, exist_ok=True)
    output.write_text(doc, encoding="utf8")
    print(f"{output} · {sum(map(bool, art))}/4 reference models")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--assets", type=Path, default=HERE / ".local")
    parser.add_argument(
        "--fetch-references",
        action="store_true",
        help="Get missing study images from manufacturer URLs",
    )
    parser.add_argument("--output", type=Path, default=HERE / "garasi.html")
    args = parser.parse_args()
    build(args.assets, args.fetch_references, args.output)
