"""Package a shared/commonMain overlay. Never ship the verification host or demo models."""
from pathlib import Path
from zipfile import ZipFile, ZIP_DEFLATED
from hashlib import sha256
import argparse

root = Path(__file__).resolve().parents[1]
arg = argparse.ArgumentParser()
arg.add_argument("output",type=Path)
arg.add_argument("--host",type=Path,help="Read-only check of an existing Kasana shared source root")
arg.add_argument("--external-motion",action="store_true",help="Host already includes lajur.kit")
opts=arg.parse_args()
motion = root/"lajur"
if not motion.is_dir():
    motion = root.parent/"LajurMotion"/"lajur"
common = Path("src/commonMain/kotlin")
paths = {}
for name in ("Foundation","Controls","Financial","Cards","Glass","Wallet","Chart","Overview"):
    rel=Path("lajur/studio")/(name+".kt")
    paths[rel] = root/"design"/common/rel
paths[Path("id/lajur/mobile/StudioAdapter.kt")]=root/"integration/kasana/StudioAdapter.kt"
if not opts.external_motion:
    sources=list((motion/common/"lajur/kit").glob("*.kt"))
    assert sources, "Lajur Motion module missing"
    for src in sources:
        paths[src.relative_to(motion/common)] = src
if opts.host:
    contract=opts.host/"id/lajur/mobile/LajurUi.kt"
    def normalized(p):
        return p.read_text(encoding="utf-8-sig").strip()
    if not contract.is_file() or normalized(contract)!=normalized(root/"verification/contract/LajurUi.kt"):
        raise SystemExit("Expected existing LajurUi.kt from lab/aturan-komponen. Check changes before installing.")
    conflicts=[str(r) for r,p in paths.items() if (opts.host/r).exists() and normalized(opts.host/r)!=normalized(p)]
    if conflicts:raise SystemExit("Resolve collisions first: "+", ".join(conflicts))
opts.output.parent.mkdir(parents=True,exist_ok=True)
with ZipFile(opts.output,"w",compression=ZIP_DEFLATED) as z:
    for rel,src in sorted(paths.items()):
        z.write(src,(Path("apps/android/shared")/common/rel).as_posix())
with ZipFile(opts.output) as z:
    assert not z.testzip()
    assert not any(n.endswith(("/LajurUi.kt","/Dashboard.kt","/Panels.kt","/Records.kt")) for n in z.namelist())
    print(len(z.namelist()),"Kotlin sources",sha256(opts.output.read_bytes()).hexdigest())
