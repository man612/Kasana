"""Exercise a compiled study in headless Chromium. No HTTP server required."""

import os
import shutil
import sys
from pathlib import Path

from playwright.sync_api import sync_playwright

html = Path(
    sys.argv[1] if len(sys.argv) > 1 else Path(__file__).with_name("garasi.html")
)
with sync_playwright() as playwright:
    browser = playwright.chromium.launch(
        executable_path=os.getenv("CHROMIUM") or shutil.which("chromium")
    )

    def exercise(motion):
        page = browser.new_page(
            viewport={"width": 390, "height": 844}, reduced_motion=motion, offline=True
        )
        page.set_default_timeout(4000)
        errors = []
        page.on("pageerror", lambda e: errors.append(str(e)))
        page.set_content(html.read_text(encoding="utf8"))
        js = page.evaluate
        js("document.fonts.ready")
        assert js("fleet && vehicles.length===4")
        assert "237.950.000" in page.inner_text(".banked")

        def click(a):
            page.locator(f'[data-a="{a}"]').first.click()

        def drag(x, end, y=260):
            page.mouse.move(x, y)
            page.mouse.down()
            page.mouse.move(end, y, steps=14)
            page.mouse.up()

        def rest():
            page.wait_for_function("!document.querySelector('.neighbor')")

        page.wait_for_timeout(300)
        drag(297, 99)
        assert js("arrangement===1 && fleet")
        rest()
        if js("art[1]!==null"):
            assert page.locator(".product1 img").count() == 1
        page.mouse.move(219, 260)
        page.mouse.down()
        page.mouse.move(150, 260, steps=9)
        if motion == "no-preference":
            assert (
                abs(
                    js(
                        "new DOMMatrix(getComputedStyle(document.querySelector('.turntable')).transform).m41"
                    )
                    + 69
                )
                < 1
            )
        page.mouse.move(212, 260, steps=6)
        page.mouse.up()
        rest()
        assert js("arrangement===1")
        js("rearrange(2);rearrange(0);rearrange(1);rearrange(0)")
        rest()
        assert js(
            "arrangement===0 && document.querySelectorAll('.turntable').length===1"
        )
        click("basis1")
        assert "27,3%" in page.inner_text(".banked")
        assert "6.750.000" in page.inner_text(".vehicleRow .rvalue")
        click("basis0")
        click("pick0")
        click("colors")
        click("tone2")
        click("tone3")
        click("cancelcolor")
        assert js("v.tone===0")
        click("edit")
        dial = page.locator(".tuner").bounding_box()
        drag(240, 150, dial["y"] + 20)
        assert js("amount==='18250000'")
        click("restore")
        page.keyboard.type("18000000")
        assert "750.000" in page.inner_text("#hint")
        click("save")
        assert js("v.current===18000000")
        click("undo")
        assert js("v.current===17250000")
        # A photo can finish decoding after the user cancels and changes vehicles.
        click("photo")
        js("""() => {
            const decode = Image.prototype.decode;
            Image.prototype.decode = function () {
                Image.prototype.decode = decode;
                return new Promise(resolve => { window.finishDecode = resolve; });
            };
        }""")
        page.locator("#file").set_input_files(
            Path(__file__).parent / "prototype/assets/studio.png"
        )
        page.keyboard.press("Escape")
        click("pick1")
        click("logs")
        js("finishDecode()")
        assert js("!vehicles.some(t => t.photo)")
        assert page.get_by_role("dialog", name="Riwayat nilai").is_visible()
        click("close")
        click("fleet")
        click("hide")
        assert "237.950.000" not in page.inner_text("body")
        click("hide")
        for width, height in [(320, 640), (360, 740), (390, 844), (430, 932)]:
            page.set_viewport_size({"width": width, "height": height})
            assert js("document.documentElement.scrollWidth<=innerWidth")
            assert js("Array.from(document.images).every(i=>i.naturalWidth>0)")
        js(
            "for(let j=4;j<25;j++)vehicles.push({...vehicles[1],name:'Aset '+j});render()"
        )
        page.locator(".lookup input").fill("Aset 23")
        assert page.locator(".vehicleRow:visible").count() == 1
        page.locator(".lookup input").fill("tidak ada")
        assert page.locator(".empty").is_visible()
        rest()
        if motion == "reduce":
            assert js("document.getAnimations().length===0")
        assert not errors, errors
        print(motion, "OK")
        page.close()

    for setting in ["reduce", "no-preference"]:
        exercise(setting)
    browser.close()
