"""Replay the Windows measurement runner without touching ADB or a phone."""
import runpy, pathlib, tempfile, hashlib, csv
from unittest.mock import patch
f = runpy.run_path(str(pathlib.Path(__file__).with_name('measure-g45.py')))
summarize = f['summarize']
raw = [0, 347821075, 377248329944479, 377248329944479, 0, 377248330601193, 377248330602495, 377248330603120, 377248330677391, 377248360091965, 377248330596922, 8333982, 377248331462599, 377248331529109, 377248331809526, 377248336938276, 377248343614578, 27500, 205104, 377248343614578, 377248337549318, 377248362314474, 377248336938276]

def later(a, offset):
    return [i + offset if i > 100000000000 else i for i in a]
late = later(raw, 8333333)
late[16] = late[2] + 60000000
t = summarize('test', [raw, late, [1] + late[1:]])
assert t[1:4] == [2, 1, 1] and t[10:14] == [2, 1, 1, 8.33], t
with tempfile.TemporaryDirectory() as td:
    d = pathlib.Path(td)
    apk = d / 'sample.apk'
    apk.write_bytes(b'sample')
    digest = hashlib.sha256(apk.read_bytes()).hexdigest()
    (d / 'signed.sha256').write_text(digest)
    main = f['main']
    g = main.__globals__
    calls = []

    def adb(*args):
        calls.append(args)
        if args[0] == 'devices':
            return 'abc device model:moto_g45_5G transport_id:4'
        if args[0] == 'install':
            return 'Success'
        c = args[1]
        if c == 'wm size':
            return 'Physical size: 720x1600'
        if c.startswith('dumpsys power'):
            return 'mWakefulness=Awake'
        if c.startswith('pm path') and any((a[0] == 'install' for a in calls)):
            return 'package:/data/app/~~abc==/' + g['PACKAGE'] + '-X==/base.apk'
        if c.startswith('sha256sum'):
            return digest + '  /data/app/base.apk'
        if c.startswith('dumpsys window |'):
            return g['PACKAGE'] + '/id.lajur.lab.MainActivity'
        if c.startswith('f='):
            return '<hierarchy>' + ''.join((f'''<node package="{g['PACKAGE']}" text="{n}" bounds="[1,1489][120,1560]" />''' for n in ['Jelajahi data contoh', 'Akun', 'Jurnal', 'Analisis', 'Dasbor'])) + '</hierarchy>'
        if c.startswith('dumpsys gfxinfo'):
            head = [''] * 23
            for i, label in [(0, 'Flags'), (2, 'IntendedVsync'), (9, 'FrameDeadline'), (16, 'FrameCompleted'), (21, 'DisplayPresentTime')]:
                head[i] = label
            return ','.join(head) + '\n' + ','.join(map(str, later(raw, len(calls) * 8333333))) + ','
        return ''
    g.update(ROOT=d, APK=apk, adb=adb, ADB='test')
    with patch('time.sleep'), patch('builtins.print'):
        main()
    with next(d.glob('*.csv')).open() as rows:
        assert len(list(csv.DictReader(rows))) == 40
    assert sum((args[0] == 'install' for args in calls)) == 1
    print('Offline replay OK: 40 scenarios, frame intervals, late counts, selection, signed hash check')
