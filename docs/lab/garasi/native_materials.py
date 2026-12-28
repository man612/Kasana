"""Rasterize only CSS lighting and display glyph masks for Compose. No vehicle or UI pixels."""
from pathlib import Path
import os
import shutil

from playwright.sync_api import sync_playwright

here = Path(__file__).resolve().parent
target = here.parents[2] / "apps/android/app/src/lab/res/drawable-nodpi"
target.mkdir(parents=True,exist_ok=True)
with sync_playwright() as p:
    browser = p.chromium.launch(executable_path=os.getenv("CHROMIUM") or shutil.which("chromium"))
    view = browser.new_page(viewport={"width":390,"height":844}, device_scale_factor=2,
                            reduced_motion="reduce", offline=True)
    view.set_content((here / "garasi.html").read_text())
    view.evaluate("document.fonts.ready")
    view.add_style_tag(content="""
        html,body,main,.stage {background:transparent!important; box-shadow:none!important}
        .stage>*:not(.sky):not(.backtype),.surface,.halo,.orbit {display:none!important}
        .sky,.backtype {visibility:hidden}
        body.lights .sky,body.letter .backtype {visibility:visible}
        body.letter .sky {display:none!important}
        html:has(body.letter),html body.letter,body.letter *:has(.backtype),body.letter .backtype {background:transparent!important}
        body.letter .backtype b {color:white!important}
        [data-tone="4"] body.letter .backtype b {color:transparent!important;-webkit-text-stroke-color:white!important}
    """)
    def export(name, box):
        view.screenshot(path=target/("garage_"+name+".png"),clip=box,omit_background=True,animations="disabled")
    view.evaluate("select(0)")
    view.evaluate("document.body.className='lights'")
    for n in range(5):
        view.evaluate(f"tone({n})")
        export("sky"+str(n),view.locator(".stage").bounding_box())
    view.evaluate("document.body.className='letter'")
    for n,word in enumerate(["vario","stargazer","fazzio","urbano"]):
        view.evaluate(f"select({n})")
        view.evaluate("document.fonts.ready.then(stamp)")
        assert view.locator(".backtype b").text_content().lower()==word
        for outlined in (False,True):
            view.evaluate(f"tone({4 if outlined else 0})")
            export(("wire_" if outlined else "type_")+word,view.locator(".backtype").bounding_box())
    browser.close()
