"""Validate the window boundaries without a phone or an APK."""
from pathlib import Path
import os
import runpy
from unittest.mock import patch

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

# Synthetic input plan. No real device calls in this test.
touch = runpy.run_path(str(Path(__file__).with_name("measure-touch.py")))
assert touch["target"].__globals__["PACKAGE"] == "id.lajur.lab.profile.g45"
measure_taps = touch["measure_taps"]
measure_taps.__globals__.update(sample=lambda: None, foreground=lambda: None,
    time=type("Clock", (), {"sleep": lambda _: None}), shell=commands.append,
    target=lambda labels, bottom: "tap " + labels[0])
sequence = {}
measure_taps(lambda label, command: sequence.update({label: command}))
assert len(sequence) == 40
assert list(sequence)[:2] == ["1-0-Akun", "1-0-Jurnal"]
assert list(sequence)[-1] == "2-Dasbor-naik"
actions = {}
touch["measure_actions"](lambda label, *args: actions.update({label: args}),
                         lambda label, a, b: actions.update({label: (a, b)}))
assert len(actions) == 18
assert actions["pull-pocket"] == (540, 1160)
assert actions["privacy-off"] == ("Tampilkan saldo dan tindakan",)
assert list(actions)[-1] == "select-expense"
touch["measure_actions"](lambda label, *args: actions.update({label: args}),
                         lambda *_: None, amount_only=True)
assert actions["privacy-on"] == ("Sembunyikan saldo",)
assert actions["privacy-off"] == ("Tampilkan saldo",)
print("G45-only input plan OK, 40 reference actions and 18 motion probes")

# The standalone build must use its own package and checksum, including touch queries.
with patch.dict(os.environ, LAJUR_G45_VARIANT="m22b"):
    separate = runpy.run_path(str(Path(__file__).with_name("measure-touch.py")))
    profile = separate["tool"]
    assert profile["PACKAGE"] == "id.lajur.lab.profile.g45.m22b"
    assert separate["target"].__globals__["PACKAGE"] == profile["PACKAGE"]
    assert profile["frames"].__globals__["PACKAGE"] == profile["PACKAGE"]
    assert list(profile["EXPECTED"].values()) == ["Motion22b"]
    assert not set(profile["EXPECTED"]).intersection(tool["EXPECTED"])
with patch.dict(os.environ, LAJUR_G45_VARIANT="unrecognized"):
    try:
        runpy.run_path(str(Path(__file__).with_name("measure-menus.py")))
    except RuntimeError as error:
        assert "Varian G45" in str(error)
    else:
        raise AssertionError("unexpected variant accepted")
