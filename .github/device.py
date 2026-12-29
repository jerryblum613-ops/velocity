"""Run only against a disposable Android emulator. Capture real views and frame statistics."""
from subprocess import check_output, Popen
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
# Keep software rendering affordable while retaining a 411 x 914 dp viewport.
sh('wm size 720x1600')
sh('wm density 280')
adb('install','-r','app/build/outputs/apk/debug/app-debug.apk')
(out/'startup.txt').write_text(sh('am start -W -S -n dev.velocity/.MainActivity'))
print((out/'startup.txt').read_text())
time.sleep(2)
snap('idle')
sh('dumpsys gfxinfo dev.velocity reset')
rec=Popen(['adb','shell','screenrecord','--size','432x960','--time-limit','25','/sdcard/review.mp4'])
try:
    for name in ['Gaming','Stability','Wi-Fi','Network','History','Settings','Light']:
        tap(name)
        snap(name)
        if name=='Network':
            tap('Device')
            snap('path-device')
            tap('Internet')
    tap('Low data • 12 MB payload')
    rec.wait(timeout=30)
    if rec.returncode==0: adb('pull','/sdcard/review.mp4','review/')
    # Profile a warm route with the recorder off.
    sh('dumpsys gfxinfo dev.velocity reset')
    for destination in ['Network','History','Settings']:
        tap(destination)
    tap('Test')
    tap('Speed')
    snap('light-idle')
    (out/'navigation.txt').write_text(sh('dumpsys gfxinfo dev.velocity framestats'))
    print('Navigation', (out/'navigation.txt').read_text()[:530])
    sh('dumpsys gfxinfo dev.velocity reset')
    movie=Popen(['adb','shell','screenrecord','--size','432x960','--time-limit','18','/sdcard/test.mp4'])
    tap('Start test')
    snap('testing')
    time.sleep(1)
    snap('active')
    time.sleep(12)
    snap('outcome')
    (out/'speed.txt').write_text(sh('dumpsys gfxinfo dev.velocity framestats'))
    print('Measurement', (out/'speed.txt').read_text()[:530])
    sh('uiautomator dump /sdcard/screen.xml')
    doc=ET.fromstring(adb('exec-out','cat','/sdcard/screen.xml'))
    print('Test outcome', [i.get('text') for i in doc.iter('node') if i.get('text')])
    movie.wait(timeout=30)
    if movie.returncode==0:
        adb('pull','/sdcard/test.mp4','review/')
    tap('History')
    snap('after')
    tap('Test')
    tap('Stability')
    tap('Test stability')
    time.sleep(4)
    snap('monitoring')
    sh('input swipe 340 1160 340 700 280')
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
    (out/'frames.txt').write_text(sh('dumpsys gfxinfo dev.velocity framestats'))
    print((out/'frames.txt').read_text()[:850])
    (out/'crash.txt').write_text(sh('logcat -b crash -d'))
    rec.wait(timeout=30)

    assert 'Process: dev.velocity,' not in (out/'crash.txt').read_text()
