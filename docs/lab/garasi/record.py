"""Capture a synthetic 390 × 844 interaction sequence using the four local reference models."""

import math
import os
import shutil
import subprocess
import sys
from pathlib import Path

from playwright.sync_api import sync_playwright

root = Path(__file__).resolve().parent
source = Path(sys.argv[1]) if len(sys.argv) > 1 else root / "garasi.html"
out = Path(sys.argv[2]) if len(sys.argv) > 2 else root / ".local" / "demo.mp4"
out.parent.mkdir(exist_ok=True, parents=True)
with sync_playwright() as p:
    b = p.chromium.launch(
        executable_path=os.getenv("CHROMIUM") or shutil.which("chromium")
    )
    pg = b.new_page(
        viewport={"width": 390, "height": 844},
        device_scale_factor=2,
        reduced_motion="no-preference",
    )
    pg.set_default_timeout(3200)
    pg.set_content(source.read_text(encoding="utf8"))
    pg.evaluate("document.fonts.ready")
    if not pg.evaluate("art.every(Boolean)"):
        raise SystemExit(
            "Run build.py --fetch-references for the complete demonstration."
        )
    pg.evaluate("""()=>{
 // Advance the carousel physics and Web Animations on the same video timeline.
 let frameTime=performance.now(),queue=new Map(),sequence=0;
 performance.now=()=>frameTime;
 window.requestAnimationFrame=fn=>{queue.set(++sequence,fn);return sequence};
 window.cancelAnimationFrame=id=>queue.delete(id);
 let native=Element.prototype.animate;
 window.clips=[];
 Element.prototype.animate=function(...args){let c=native.apply(this,args);c.pause();c.currentTime=0;window.clips.push(c);return c}
 window.seek=ms=>{frameTime+=ms;const frame=queue;queue=new Map();for(const run of frame.values())run(frameTime);for(let c of window.clips){if(c.playState==='finished')continue;let t=c.currentTime+ms;if(t>=c.effect.getComputedTiming().endTime)c.finish();else c.currentTime=t}
 window.clips=window.clips.filter(c=>c.playState!=='finished')}
 }""")
    pg.evaluate(
        """()=>{let a=document.createElement('div'); a.id='finger';a.style='position:fixed;width:32px;height:32px;border-radius:50%;background:#e2eefd55;box-shadow:0 0 0 1.2px #ffffffcc,0 0 15px #6db6ff90;pointer-events:none;display:none;z-index:100;transform:translate(-50%,-50%)';document.body.appendChild(a)}"""
    )

    def render(n=1):
        pg.evaluate("Promise.all(Array.from(document.images).map(i=>i.decode()))")
        f = pg.screenshot(type="jpeg", quality=95)
        for _ in range(n):
            proc.stdin.write(f)

    def live(n):
        for _ in range(n):
            pg.evaluate("seek(1000/24)")
            render()

    def touch(x=None, y=None):
        pg.evaluate(
            '([x,y])=>Object.assign(document.getElementById("finger").style,{display:x==null?"none":"block",top:y+"px",left:x+"px"})',
            [x, y],
        )

    def click(name, hold=10):
        l = pg.locator(
            '[data-a="' + name + '"]' if not name.startswith("!") else name[1:]
        ).first
        q = l.bounding_box()
        x = q["x"] + q["width"] / 2
        y = q["y"] + q["height"] / 2
        touch(x, y)
        render(3)
        touch()
        l.evaluate("(el)=>el.click()")
        pg.evaluate(
            """()=>{for(const a of document.getAnimations()){if(a instanceof CSSAnimation&&a.playState==='running'){a.pause();a.currentTime=0;clips.push(a)}}}"""
        )
        n = min(hold, 12)
        live(n)
        if hold > n:
            render(hold - n)

    def drag(a, b, y, steps, after):
        pg.mouse.move(a, y)
        pg.mouse.down()
        for i in range(steps + 1):
            x = a + (b - a) * (0.5 - 0.5 * math.cos(i / steps * math.pi))
            touch(x, y)
            pg.mouse.move(x, y)
            live(1)
        pg.mouse.up()
        assert not pg.evaluate("getSelection().toString()")
        touch()
        live(min(14, after))
        render(max(0, after - 14))

    proc = subprocess.Popen(
        [
            "ffmpeg",
            "-loglevel",
            "error",
            "-y",
            "-f",
            "image2pipe",
            "-framerate",
            "24",
            "-vcodec",
            "mjpeg",
            "-i",
            "-",
            "-c:v",
            "libx264",
            "-threads",
            "3",
            "-crf",
            "16",
            "-preset",
            "veryfast",
            "-pix_fmt",
            "yuv420p",
            "-movflags",
            "+faststart",
            str(out),
        ],
        stdin=subprocess.PIPE,
    )
    try:
        pg.wait_for_timeout(450)
        render(24)
        drag(240, 183, 275, 9, 18)
        drag(305, 85, 277, 19, 26)
        assert pg.evaluate("arrangement==1")
        click("basis1", 22)
        click("scene2", 24)
        click("scene0", 20)
        click("pick0", 25)
        drag(310, 85, 365, 26, 18)
        click("switch", 19)
        click("now", 12)
        click("compare", 21)
        click("now", 11)
        click("switch", 13)
        click("colors", 14)
        click("tone2", 22)
        click("tone3", 16)
        click("usecolor", 18)
        click("edit", 18)
        dial = pg.locator(".tuner").bounding_box()
        drag(245, 155, dial["y"] + 22, 18, 20)
        click("restore", 12)
        for key in ["1", "8", "000", "000"]:
            click('![data-key="' + key + '"]', 4)
        render(24)
        click("save", 27)
        click("pick2", 18)
        drag(73, 325, 190, 44, 16)
        click("fleet", 22)
        click("basis0", 26)
    finally:
        proc.stdin.close()
        proc.wait()
    if proc.returncode:
        raise SystemExit(proc.returncode)
