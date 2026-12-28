"""Check that a generated landing page and the public release match byte-for-byte."""
import hashlib
import json
from html.parser import HTMLParser
from pathlib import Path
import sys
from urllib.request import urlopen

class Download(HTMLParser):
    def __init__(self):
        super().__init__()
        self.urls = []

    def handle_starttag(self, tag, attrs):
        link = dict(attrs)
        if tag == 'a' and link.get('class') == 'button':
            self.urls.append(link['href'])

root = sys.argv[1].rstrip('/') + '/'
def read(name):
    if root.startswith('https://'):
        with urlopen(root + name, timeout=30) as response:
            return response.read()
    return Path(root + name).read_bytes()

metadata = json.loads(read('release.json'))
html = read('index.html').decode()
parser = Download()
parser.feed(html)
if parser.urls != [metadata['url']] or metadata['sha256'] not in html:
    sys.exit('Release and website metadata do not agree')
if not read('phone.png').startswith(b'\x89PNG'):
    sys.exit('Missing phone render')
if not metadata['url'].startswith('https://github.com/jerryblum613-ops/velocity/releases/download/'):
    sys.exit('Unexpected download host or repository')
with urlopen(metadata['url'], timeout=60) as response:
    digest = hashlib.sha256()
    size = 0
    while block := response.read(262144):
        size += len(block)
        digest.update(block)
if digest.hexdigest() != metadata['sha256'] or metadata['bytes'] != size:
    sys.exit('Downloaded APK does not match website checksum or size')
print(f'Verified {size} bytes, SHA-256 {digest.hexdigest()}')
