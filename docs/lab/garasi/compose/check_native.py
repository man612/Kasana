"""Audit the Garasi usage index against Living Ledger without writing its locks."""
import json
import re
from pathlib import Path

here = Path(__file__).resolve().parent
root = here.parents[3]
index = json.loads((here / "components.json").read_text())
source = root / index["android"]["path"]
contract = (root / index["authority"]).read_text()
families = set(re.findall(r"^\| `(ds\.[\w-]+)`", contract, re.M))
symbols = set()
for component in index["native"]:
    name = component["symbol"]
    assert name not in symbols, name
    symbols.add(name)
    assert component["family"] in families, component
    code = (source / component["source"]).read_text()
    assert re.search(r"\bfun (?:\w+\.)?" + name + r"\(", code), name
    assert all(component[key] for key in (
        "usage", "layout", "states", "motion", "accessibility", "kotlin", "pdfPage"
    )), name
    assert name in component["kotlin"] and 1 <= component["pdfPage"] <= 24
for example in index["examples"]:
    location = example.get("source", index["source"])
    assert (here / location).is_file() or (root / location).is_file(), location
for key, symbol in index["contracts"].items():
    if key in index["tokens"] and isinstance(index["tokens"][key], str):
        assert f'{symbol} = pigment("{index["tokens"][key]}")' in (source / "GarageControls.kt").read_text()
assert (root / index["android"]["integrationTests"]).is_file()
assert (source / index["gallery"]).is_file()
print(f"Garasi: {len(symbols)} native usages linked to {len(families)} Living Ledger families")
