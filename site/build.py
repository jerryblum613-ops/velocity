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
shutil.copyfile('site/phone.png', out/'phone.png')
shutil.copyfile('app/src/main/res/font/manrope.ttf', out/'manrope.ttf')
shutil.copyfile('Manrope-LICENSE.txt', out/'Manrope-LICENSE.txt')
