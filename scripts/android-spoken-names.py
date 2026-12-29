#!/usr/bin/env python3
"""Test Hold to talk on an isolated emulator with the spoken fixture installed."""
import argparse
import array
import json
import os
import pathlib
import re
import subprocess
import time
import wave
from spoken_names import ALIASES, SYSTEM, VOICES

parser = argparse.ArgumentParser()
parser.add_argument('--serial', required=True)
parser.add_argument('--adb-port', required=True, type=int)
parser.add_argument('--pulse-server', required=True)
parser.add_argument('--out', type=pathlib.Path, required=True)
args = parser.parse_args()
if not re.fullmatch(r'emulator-\d+', args.serial):
    parser.error('Select an owned emulator')
adb = ['adb', '-P', str(args.adb_port), '-s', args.serial]
env = dict(os.environ, PULSE_SERVER=args.pulse_server)
sources = subprocess.check_output(['pactl', 'list', 'short', 'sources'], env=env)
if [line.split()[1] for line in sources.splitlines()] != [b'game.monitor']:
    parser.error('Expected only the isolated game monitor')
if subprocess.check_output(adb + ['shell', 'getprop', 'ro.kernel.qemu']).strip() != b'1':
    parser.error('Not an emulator')

cases = [(name, voice) for name in SYSTEM + ALIASES for voice in VOICES]
args.out.mkdir(parents=True, exist_ok=False)
holds = []
for i, (name, voice) in enumerate(cases):
    wav = args.out / f'{i}.wav'
    audio = subprocess.check_output(['espeak-ng', '-v', voice, '-s', '145', '--stdout', name.lower()])
    subprocess.run(['ffmpeg', '-loglevel', 'error', '-i', 'pipe:0', '-ar', '16000', wav],
                   input=audio, check=True)
    with wave.open(str(wav)) as f:
        samples = array.array('h', f.readframes(f.getnframes()))
    holds.append(str(400 + max(j for j, x in enumerate(samples) if abs(x) > 200) // 16))

cmd = adb + ['shell', 'am', 'instrument', '-w', '-e', 'holds', ','.join(holds),
             'dev.inkthrum.tests/.SpokenNames']
results = []
pending = False
with subprocess.Popen(cmd, stdout=subprocess.PIPE, text=True) as proc:
    for line in proc.stdout:
        print(line.rstrip(), flush=True)
        if 'play=' in line:
            index = int(line.split('play=')[1])
            if pending or index != len(results):
                raise RuntimeError('Unexpected trial order')
            pending = True
            time.sleep(.35)
            subprocess.run(['paplay', '--latency-msec=40', '-d', 'game', args.out / f'{index}.wav'],
                           env=env, check=True, timeout=10)
        if 'trial=' in line:
            if not pending:
                raise RuntimeError('Result without playback')
            trial = json.loads(line.split('trial=')[1])
            name, voice = cases[len(results)]
            results.append(dict(trial, name=name, voice=voice, hit=name in trial['shown']))
            pending = False
    if proc.wait() or pending or len(results) != len(cases):
        raise RuntimeError('Incomplete speech run')
(args.out / 'results.json').write_text(json.dumps(results, indent=2) + '\n')
hits = sum(r['hit'] for r in results)
print(f'{hits}/{len(results)} visible')
if hits * 10 < len(results) * 9:
    raise SystemExit('Below the 90% target')
