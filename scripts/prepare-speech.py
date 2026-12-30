#!/usr/bin/env python3
"""Fetch pinned Apache-2.0 Vosk binaries and English model for offline packaging."""
import hashlib
import pathlib
import time
import urllib.error
import urllib.request
import zipfile

root = pathlib.Path('build/speech')
root.mkdir(parents=True, exist_ok=True)
assets = [
    ('vosk.aar', 'https://repo.maven.apache.org/maven2/com/alphacephei/vosk-android/0.3.47/vosk-android-0.3.47.aar',
     'e3b82bb877753569f5e5f007807e4bc6165c34ba04e772d1df93552af0d27ffa'),
    ('model.zip', 'https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip',
     '30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498'),
]
for name, url, digest in assets:
    path = root / name
    if not path.exists() or hashlib.sha256(path.read_bytes()).hexdigest() != digest:
        for attempt in range(5):
            try:
                with urllib.request.urlopen(url, timeout=180) as response:
                    path.write_bytes(response.read())
                break
            except urllib.error.HTTPError as error:
                if error.code != 429 or attempt == 4:
                    raise
                delay = 5 * 2**attempt
                hint = error.headers.get("Retry-After", "")
                if hint.isdecimal():
                    delay = max(delay, int(hint))
                if delay > 120:
                    raise
                print(f"Rate limited fetching {name}, retrying in {delay}s", flush=True)
                time.sleep(delay)
    if hashlib.sha256(path.read_bytes()).hexdigest() != digest:
        raise SystemExit('Speech dependency digest mismatch: ' + name)
    with zipfile.ZipFile(path) as archive:
        archive.extractall(root)
