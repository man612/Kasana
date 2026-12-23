"""Validate the window boundaries without a phone or an APK."""
from pathlib import Path
import runpy

tool = runpy.run_path(str(Path(__file__).with_name("measure-menus.py")))
summarize = tool["summarize_sweep"]
commands = []
tool["frames"].__globals__["shell"] = lambda cmd: commands.append(cmd) or (
    "Flags,_,IntendedVsync,_,_,_,_,_,_,FrameDeadline,_,_,_,_,_,_,FrameCompleted,_,_,_,_,DisplayPresentTime"
)
assert tool["frames"]() == {}
assert commands == ["dumpsys gfxinfo id.lajur.lab.profile.g45 framestats"]
assert tool["runner"]["foreground"].__globals__["PACKAGE"] == "id.lajur.lab.profile.g45"
marks = []
samples = {}
for i in range(100):
    t = 1_000_000_000 + i * 20_000_000
    marks.append(f"panel-{i},{t},{t+20_000_000},Dashboard,Directory")
    frame = [0] * 23
    frame[2] = t
    frame[9] = t + 8_333_333
    frame[11] = 8_333_333
    frame[16] = t + (9_000_000 if i % 2 else 7_000_000)
    samples[t] = frame
marks.append("done")
rows = summarize(marks, samples)
assert len(rows) == 100
assert all(row[1] == 1 and row[2] == i % 2 and row[-1] == "Directory" for i, row in enumerate(rows))
for broken in (marks[:-1], marks[:1] + marks[:-2] + ["done"], marks[1:]):
    try:
        summarize(broken, samples)
    except RuntimeError:
        pass
    else:
        raise AssertionError("accepted incomplete or duplicate timeline")
print("100 windows OK, partial and duplicate markers rejected")
