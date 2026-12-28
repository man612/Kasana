"""Pixel-level invariants for the fixed 390 dp synthetic Compose fixtures."""
from PIL import Image


def surface_checks(renders, *, appearance_page=False):
    def load(name):
        with Image.open(renders / (name + ".png")) as image:
            if image.size != (390, 844):
                raise ValueError(f"Unexpected 390 dp fixture {name}: {image.size}")
            return image.convert("RGB")

    receipt = None
    curves = []
    for preset in ("Classic", "Soft", "Round"):
        sheet = load("sheet-corners-" + preset + "-390")
        paper = load("paper-" + preset)
        if appearance_page:
            # CP46 keeps the old fixture name for comparison. Appearance is
            # now a page. Check the actual sheet against the same 10 px inset.
            if len({sheet.getpixel((x, 843)) for x in range(390)}) != 1:
                raise ValueError(f"Appearance page does not reach the edges at {preset}")
            sheet = paper
        # Test the entire last scanline, not just a semantic container's bounds.
        bottom = [sheet.getpixel((x, 843)) for x in range(390)]
        if len(set(bottom[10:380])) != 1 or bottom[10] in (bottom[9], bottom[380]):
            raise ValueError(f"Sheet floor or side gap changed at {preset}")

        pixels = paper.crop((26, 150, 364, 482)).tobytes()
        if receipt is not None and receipt != pixels:
            raise ValueError(f"Receipt changed at {preset}")
        receipt = pixels
        # CP43 and CP44 already put the perforation on these two lines.
        # Retain the legacy check for historical comparisons.
        for y in ((416, 417) if appearance_page else (479,)):
            edge = [paper.getpixel((x, y)) != paper.getpixel((24, y)) for x in range(26, 364)]
            transitions = sum(a != b for a, b in zip(edge, edge[1:]))
            if transitions < 50 or (appearance_page and transitions != 66):
                raise ValueError(f"Unexpected perforation at {preset}, y={y}: {transitions}")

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
