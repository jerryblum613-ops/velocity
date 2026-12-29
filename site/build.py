"""Render the download page only from an APK and its published coordinates."""
from pathlib import Path
import json, hashlib, sys, shutil, zipfile, re

apk = Path(sys.argv[1])
tag, repo = sys.argv[2:4]
assert re.fullmatch(r'v\d+\.\d+\.\d+', tag)
assert re.fullmatch(r'[\w.-]+/[\w.-]+', repo)
with zipfile.ZipFile(apk) as archive:
    assert {'classes.dex', 'AndroidManifest.xml'} <= set(archive.namelist())
digest = hashlib.sha256(apk.read_bytes()).hexdigest()
meta = dict(version=tag, repo='https://github.com/'+repo, size=f'{apk.stat().st_size/1e6:.2f} MB',
            sha256=digest, file=apk.name, bytes=apk.stat().st_size)
meta['url'] = f"https://github.com/{repo}/releases/download/{tag}/{apk.name}"
Path('build/site').mkdir(parents=True, exist_ok=True)
out = Path('build/site')
(out/'release.json').write_text(json.dumps(meta, indent=2))
apk.with_suffix('.apk.sha256').write_text(f'{digest}  {apk.name}\n')
page = Path('site/template.html').read_text()
for key, value in meta.items():
    page = page.replace('{{'+key+'}}',str(value))
assert '{{' not in page
(out/'index.html').write_text(page)
shutil.copyfile('app/build/gallery/Dark-speed.png', out/'phone.png')
shutil.copyfile('app/src/main/res/font/manrope.ttf', out/'manrope.ttf')
shutil.copyfile('Manrope-LICENSE.txt', out/'Manrope-LICENSE.txt')

# Use only the images captured by the Android review tests.
gallery = Path('app/build/gallery')
captures = sorted(gallery.glob('*.png'))
assert len(captures) >= 36, "Run GalleryTest before building the download site"
(out/'screens').mkdir(exist_ok=True)
with zipfile.ZipFile('build/Velocity-screens.zip','w') as archive:
    for source in captures:
        shutil.copyfile(source,out/'screens'/source.name)
        archive.write(source,source.name)

priority = ['speed','sample-download','sample-upload','sample-completed','sample-plan','sample-quality','sample-uses','sample-survey','sample-estimate','gaming','sample-gaming-live',
    'sample-gaming-result','stability','sample-monitor','disconnected','sample-coverage','network',
    'sample-wifi-network','sample-cellular','empty','sample-analytics','sample-history-detail','settings']
names = [p.stem[5:] for p in captures if p.stem.startswith('Dark-')]
assert all(name in names for name in priority)
ordered = priority + sorted(set(names)-set(priority))
rows = []
for name in ordered:
    title = name.removeprefix('sample-').replace('wifi','Wi-Fi').replace('-', ' ').title()
    sample = ' · Sample data' if name.startswith('sample-') else ''
    images = ''.join(f'<a href="screens/{t}-{name}.png"><img alt="{t} {title}" loading="lazy" src="screens/{t}-{name}.png"><span>{t}</span></a>' for t in ['Dark','Light'])
    rows.append(f'<article><h2>{title}<small>{sample}</small></h2><div>{images}</div></article>')
# Android RemoteViews, rendered by the launcher snapshot test.
widget_images = sorted(Path('app/build/renders').glob('widget-*.png'))
assert len(widget_images) == 6
for source in widget_images:
    shutil.copyfile(source, out/source.name)
    title = source.stem.split('-')[1].title().replace('Wifi','Wi-Fi')
    rows.append(f'<article><h2>{title} widget<small> · Sample data</small></h2><a href="{source.name}"><img style="max-height:200px;object-fit:contain" loading="lazy" src="{source.name}" alt="{title} Android widget"></a></article>')
html = Path('site/gallery.html').read_text().replace('<!-- screens -->',''.join(rows))
(out/'gallery.html').write_text(html)
