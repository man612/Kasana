"""Read the live browser boxes without saving images or private data."""

import json
import os
import shutil
import sys
from pathlib import Path

from playwright.sync_api import sync_playwright

path = (
    Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).with_name("garasi.html")
)
shots = {}
with sync_playwright() as p:
    browser = p.chromium.launch(
        executable_path=os.getenv("CHROMIUM") or shutil.which("chromium")
    )
    page = browser.new_page(
        viewport={"width": 390, "height": 844}, reduced_motion="reduce", offline=True
    )
    page.set_content(path.read_text(encoding="utf8"))
    page.evaluate("document.fonts.ready")

    def record(name, selectors):
        page.evaluate("Promise.all(Array.from(document.images).map(i=>i.decode()))")
        shots[name] = page.evaluate(
            """selectors=>Object.fromEntries(selectors.map(selector=>{
          const node=document.querySelector(selector);
          const r=node.getBoundingClientRect(),s=getComputedStyle(node);
          return [selector,[r.x,r.y,r.width,r.height,parseFloat(s.fontSize),Number(s.fontWeight)]
               .map(n=>Math.round(n*10)/10)];
        }))""",
            selectors.split(),
        )

    def click(a):
        page.locator('[data-a="' + a + '"]').first.click()

    record(
        "garasi",
        ".floor .banked .room .collection .ledgerbar .vehicleRow .thumb .rowname .rvalue .fleetfoot [data-a=new]",
    )
    record("total", ".banked>.value .chip .delta .mode")
    if page.evaluate("art.every(Boolean)"):
        record("motor", ".product0 .product2")
    click("pick0")
    record(
        "detail",
        ".stage .identity .surface .chronos .valuation #money>.value #mainact .rail",
    )
    click("colors")
    record("warna", ".paintbox .paints [data-a=tone0]>i")
    click("cancelcolor")
    click("edit")
    record("koreksi", '.sheet #nominal .tuner .newkeys [data-key="1"] [data-a=save]')
    browser.close()
print(json.dumps(shots, ensure_ascii=False, indent=2))
