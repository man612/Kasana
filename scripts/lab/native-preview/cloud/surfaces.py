"""Pixel-level invariants for the fixed 390 dp synthetic Compose fixtures."""
from PIL import Image


def surface_checks(renders):
    def load(name):
        with Image.open(renders / (name + ".png")) as image:
            if image.size != (390, 844):
                raise ValueError(f"Unexpected 390 dp fixture {name}: {image.size}")
            return image.convert("RGB")

    receipt = None
    curves = []
    for preset in ("Classic", "Soft", "Round"):
        sheet = load("sheet-corners-" + preset + "-390")
        # Test the entire last scanline, not just a semantic container's bounds.
        bottom = [sheet.getpixel((x, 843)) for x in range(390)]
        if len(set(bottom[10:380])) != 1 or bottom[10] in (bottom[9], bottom[380]):
            raise ValueError(f"Sheet floor or side gap changed at {preset}")

        paper = load("paper-" + preset)
        pixels = paper.crop((26, 150, 364, 482)).tobytes()
        if receipt is not None and receipt != pixels:
            raise ValueError(f"Receipt changed at {preset}")
        receipt = pixels
        edge = [paper.getpixel((x, 479)) != paper.getpixel((24, 479)) for x in range(26, 364)]
        if sum(a != b for a, b in zip(edge, edge[1:])) < 50:
            raise ValueError(f"Missing perforation at {preset}")

        sleeve = load("sleeve-" + preset)
        corners = [next((x for x in range(80)
                         if sleeve.getpixel((abs(start - x), y)) != sleeve.getpixel((start, y))), -1)
                   for y in (64, 330) for start in (0, 389)]
        if min(corners) <= 16 or max(corners) - min(corners) > 2:
            raise ValueError(f"Uneven portfolio outline at {preset}: {corners}")
        curves.append(corners)
    if any(max(a) >= min(b) for a, b in zip(curves, curves[1:])):
        raise ValueError(f"Portfolio radius did not follow display settings: {curves}")
    print("Sheet floor, receipt and four portfolio corners OK:", curves)
