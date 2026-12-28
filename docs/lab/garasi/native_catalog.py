"""Pack only registered studio images for local Android testing."""
import argparse
from pathlib import Path
from tempfile import TemporaryDirectory
from zipfile import ZipFile

from build import CATALOG, HERE, get_image


def pack(folder, fetch=False):
    folder.mkdir(exist_ok=True, parents=True)
    output = folder / "Katalog-Garasi.zip"
    with TemporaryDirectory(dir=folder) as work:
        staged = Path(work) / output.name
        with ZipFile(staged, "w") as archive:
            for key, spec in CATALOG.items():
                if get_image(key, folder, fetch) is None:
                    raise FileNotFoundError(f"Missing registered photo {key}.png")
                image = folder / f"{key}.png"
                if image.stat().st_size != spec["bytes"]:
                    raise ValueError(f"Unexpected image size for {image.name}")
                archive.write(image, image.name)
        staged.replace(output)
    return output


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--assets", type=Path, default=HERE / ".local")
    parser.add_argument("--fetch-references", action="store_true",
                        help="Download missing references directly from the listed manufacturers")
    options = parser.parse_args()
    print(pack(options.assets, options.fetch_references))
