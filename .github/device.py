"""Run only against a disposable Android emulator. Capture real views and frame statistics."""
from subprocess import check_output, run
from pathlib import Path
import re, time, xml.etree.ElementTree as ET

out = Path('review')
out.mkdir(exist_ok=True)
def adb(*args):
    return check_output(['adb',*map(str,args)],timeout=40)
def sh(*args):
    return adb('shell',*args).decode()
def snap(name):
    time.sleep(.8)
    (out/(name+'.png')).write_bytes(adb('exec-out','screencap','-p'))
def tap(title):
    print('Selecting',title,flush=True)
    time.sleep(.35)
    for _ in range(3):
        sh('uiautomator dump /sdcard/screen.xml')
        doc=ET.fromstring(adb('exec-out','cat','/sdcard/screen.xml'))
        for node in doc.iter('node'):
            if node.get('text','')==title:
                a,b,c,d=map(int,re.findall(r'\d+',node.get('bounds')))
                if d>b and c>a:
                    sh('input tap',(a+c)//2,(b+d)//2)
                    return
    snap('missing')
    raise RuntimeError((title,[i.get('text') for i in doc.iter('node')]))
assert sh('getprop ro.kernel.qemu').strip()=='1' or sh('getprop ro.boot.qemu').strip()=='1'
adb('install','-r','app/build/outputs/apk/debug/app-debug.apk')
(out/'startup.txt').write_text(sh('am start -W -S -n dev.velocity.v54/dev.velocity.MainActivity'))
print((out/'startup.txt').read_text())
time.sleep(2)
snap('idle')
sh('dumpsys gfxinfo dev.velocity.v54 reset')
# Sample the guest framebuffer on the host. Android screenrecord can exhaust
# the software encoder on hosted devices. Preserve actual capture timestamps.
def sample(folder,seconds):
    folder=Path(folder)
    folder.mkdir(exist_ok=True)
    start=time.monotonic()
    while time.monotonic()-start<seconds:
        frame=adb('exec-out','screencap','-p')
        assert frame.startswith(b'\x89PNG')
        (folder/f'{time.monotonic():.6f}.png').write_bytes(frame)
        time.sleep(.10)

def encode(folder):
    files=sorted(Path(folder).glob('*.png'))
    manifest=Path(folder)/'frames.txt'
    manifest.write_text(''.join(f"file '{a.name}'\nduration {float(b.stem)-float(a.stem)}\n" for a,b in zip(files,files[1:]))+f"file '{files[-1].name}'\n")
    run(['ffmpeg','-loglevel','error','-f','concat','-safe','0','-i',str(manifest),
        '-vf','scale=480:-2,fps=15','-pix_fmt','yuv420p','-c:v','libx264',str(out/(folder+'.mp4'))],check=True)
try:
    for name in ['Gaming','Stability','Wi-Fi','Network','History','Settings','Light']:
        tap(name)
        sample('reviewVideo',.65)
        snap(name)
        if name=='Network':
            tap('Device')
            snap('path-device')
            tap('Internet')
    tap('Full accuracy test')
    snap('full-profile')
    tap('Quick test')
    # Verify directory discovery without starting a community transfer.
    def find_row(label):
        for _ in range(5):
            sh('uiautomator dump /sdcard/picker.xml')
            doc=ET.fromstring(adb('exec-out','cat','/sdcard/picker.xml'))
            for node in doc.iter('node'):
                if node.get('text')==label:
                    a,b,c,d=map(int,re.findall(r'\d+',node.get('bounds')))
                    if 200<b and d<2040 and d>b:
                        sh('input tap',(a+c)//2,(b+d)//2)
                        return
            sh('input swipe 510 1630 510 935 420')
        raise RuntimeError('Missing '+label)
    find_row('LibreSpeed')
    find_row('Browse community servers')
    time.sleep(5)
    sh('input swipe 510 1700 510 1100 400')
    snap('directory')
    sh('uiautomator dump /sdcard/picker.xml')
    (out/'picker.xml').write_bytes(adb('exec-out','cat','/sdcard/picker.xml'))
    encode('reviewVideo')
    # Profile a warm route with the recorder off.
    sh('dumpsys gfxinfo dev.velocity.v54 reset')
    for destination in ['Network','History','Settings']:
        tap(destination)
    tap('Test')
    tap('Speed')
    snap('light-idle')
    (out/'navigation.txt').write_text(sh('dumpsys gfxinfo dev.velocity.v54 framestats'))
    print('Navigation', (out/'navigation.txt').read_text()[:530])
    sh('dumpsys gfxinfo dev.velocity.v54 reset')
    tap('Start test')
    sample('testVideo',.5)
    snap('testing')
    sample('testVideo',1.2)
    snap('active')
    sample('testVideo',12)
    # Quick limits payload, not elapsed wall time. Wait for the app's
    # terminal state before navigating, even when the hosted link is slow.
    for _ in range(10):
        sh('uiautomator dump /sdcard/screen.xml')
        doc=ET.fromstring(adb('exec-out','cat','/sdcard/screen.xml'))
        if not any(i.get('text')=='Stop test' for i in doc.iter('node')):
            break
        time.sleep(1)
    snap('outcome')
    (out/'speed.txt').write_text(sh('dumpsys gfxinfo dev.velocity.v54 framestats'))
    print('Measurement', (out/'speed.txt').read_text()[:530])
    sh('uiautomator dump /sdcard/screen.xml')
    doc=ET.fromstring(adb('exec-out','cat','/sdcard/screen.xml'))
    print('Test outcome', [i.get('text') for i in doc.iter('node') if i.get('text')])
    encode('testVideo')
    labels=[i.get('text','') for i in doc.iter('node')]
    assert 'Connection quality' in labels,labels
    if 'Connection quality' in labels:
        tap('Connection quality')
        snap('score')
        tap('Connection quality')
        sh('input swipe 510 1680 510 480 380')
        sh('uiautomator dump /sdcard/screen.xml')
        doc=ET.fromstring(adb('exec-out','cat','/sdcard/screen.xml'))
        route=next((i.get('text') for i in doc.iter('node') if i.get('text','').startswith('Test route')),None)
        if route:
            tap(route)
            snap('route')
            tap(route)
        snap('benchmarks')
        sh('input swipe 510 1680 510 480 380')
        snap('activities')
        # Test restores scroll position across destinations. Return to the
        # mode selector before leaving so Stability is visible on return.
        for _ in range(3):
            sh('input swipe 540 510 540 1770 310')
            time.sleep(.6)
    tap('History')
    snap('after')
    tap('Test')
    tap('Stability')
    tap('Test stability')
    sample('stabilityVideo',4)
    encode('stabilityVideo')
    snap('monitoring')
    sh('input swipe 510 1720 510 1080 280')
    tap('Stop test')
    sh('cmd connectivity airplane-mode enable')
    sh('svc wifi disable')
    sh('svc data disable')
    tap('Test')
    tap('Gaming')
    snap('offline')
    sh('uiautomator dump /sdcard/screen.xml')
    assert b'Open internet settings' in adb('exec-out','cat','/sdcard/screen.xml')
    sh('wm size 720x1280')
    sh('wm density 320')
    time.sleep(1)
    snap('compact')
finally:
    (out/'frames.txt').write_text(sh('dumpsys gfxinfo dev.velocity.v54 framestats'))
    print((out/'frames.txt').read_text()[:850])
    (out/'crash.txt').write_text(sh('logcat -b crash -d'))


    assert 'Process: dev.velocity.v54,' not in (out/'crash.txt').read_text()
