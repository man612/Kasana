"""Prepare Android resources locally. Keep manufacturer images out of the APK."""
import json
import shutil
import zipfile
import xml.etree.ElementTree as ET
from pathlib import Path

from fontTools.ttLib import TTFont
from fontTools.varLib.instancer import instantiateVariableFont
from build import ASSETS, CATALOG, HERE, get_image

target = HERE.parents[2] / "apps/android/app/src/lab"
for name in ["res/font", "res/drawable-nodpi", "res/drawable", "assets"]:
    (target / name).mkdir(exist_ok=True, parents=True)
for src, key, weights in [
    ("inter", "inter", [500, 575, 600]),
    ("plus-jakarta-sans", "jakarta", [500, 650, 730]),
    ("anton", "anton", [0]), ("archivo-black", "archivo", [0]),
    ("barlow-condensed", "barlow", [0])
]:
    for w in weights:
        font = TTFont(ASSETS / (src + ".woff2"))
        if w:
            instantiateVariableFont(font, {"wght": w}, inplace=True)
        font.flavor = None
        font.save(target / f"res/font/garage_{key}{w}.ttf")
shutil.copy(ASSETS / "studio.png", target / "res/drawable-nodpi/garage_studio.png")
for name in ["NOTICES.txt","references.json"]:
    shutil.copy(ASSETS / name,target / "assets" / ("garage_" + name))

def path(el):
    a = el.attrib
    if "d" in a:
        return a["d"]
    if "r" in a:
        x, y, r = map(float, (a["cx"], a["cy"], a["r"]))
        return f"M{x-r},{y}a{r},{r} 0 1,0 {2*r},0a{r},{r} 0 1,0 {-2*r},0"
    x,y,w,h = [float(a.get(k,0)) for k in ("x","y","width","height")]
    r = float(a.get("rx",0))
    return f"M{x+r},{y}h{w-2*r}q{r},0 {r},{r}v{h-2*r}q0,{r} {-r},{r}h{2*r-w}q{-r},0 {-r},{-r}v{2*r-h}q0,{-r} {r},{-r}z"

for key,svg in json.loads((ASSETS / "lucide.json").read_text()).items():
    xml = '<vector xmlns:android="http://schemas.android.com/apk/res/android" android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24">'
    weight = "2.4" if key == "check" else "1.8"
    for el in ET.fromstring(svg):
        xml += f'<path android:pathData="{path(el)}" android:strokeWidth="{weight}" android:strokeColor="#ffffff" android:strokeLineCap="round" android:strokeLineJoin="round"/>'
    (target / "res/drawable" / ("garage_"+key.replace("-","_")+".xml")).write_text(xml+"</vector>")
    if key == "check":
        (target / "res/drawable/garage_check_swatch.xml").write_text(xml.replace('strokeWidth="2.4"', 'strokeWidth="2.5"')+"</vector>")
    if key in {"motorbike", "car-front", "bike", "truck", "sailboat", "plane"}:
        (target / "res/drawable" / ("garage_type_"+key.replace("-","_")+".xml")).write_text(xml.replace('strokeWidth="1.8"', 'strokeWidth="1.6"')+"</vector>")
if all((HERE / ".local" / (k+".png")).exists() for k in CATALOG):
    with zipfile.ZipFile(HERE / ".local/Katalog-Garasi.zip","w") as z:
        for k in CATALOG:
            get_image(k,HERE / ".local",False)
            z.write(HERE / ".local" / (k+".png"),k+".png")
