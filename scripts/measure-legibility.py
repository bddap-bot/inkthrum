"""Inspect English API 30 phone screenshots and bounds from LegibilityTests.

Use NumPy and Pillow. Inspect outliers and edge crops visually too. This measures
the solid foreground against the most frequent local background. A label box
may contain multiple colors, so it cannot replace visual review.
"""
import argparse
from pathlib import Path

import numpy as np
from PIL import Image


def contrast(box):
    pixels = box.reshape(-1, 3).astype(np.int32) @ [65536, 256, 1]
    colors, counts = np.unique(pixels, return_counts=True)
    srgb = ((colors[:, None] >> [16, 8, 0]) & 255) / 255
    linear = np.where(srgb <= .04045, srgb / 12.92, ((srgb + .055) / 1.055) ** 2.4)
    luminance = linear @ [.2126, .7152, .0722] + .05
    background = counts.argmax()
    ratios = np.maximum(luminance / luminance[background], luminance[background] / luminance)
    foreground = np.argmax(ratios * (counts >= 4))
    return ratios[foreground], colors[foreground], colors[background]


def samples(path, image):
    for line in path.read_text().splitlines():
        *bounds, text = line.split(' ', 4)
        x, y, right, bottom = map(int, bounds)
        height = bottom - y
        if height < 25:
            continue  # scroll boundary
        if path.stem in ('icons', 'Search-provider', 'units') and height == 96 and x == 50:
            yield 'radio', image[y:bottom, x:x+100], 3
            x += 100
        if path.stem in ('drawer', 'ink', 'type', 'empty', 'results', 'dock',
                         'home', 'headers', 'media', 'listening', 'decoding', 'web-result'):
            if right-x > 580 and height <= 112 and text in (
                'Café', 'Clock', 'Contacts', 'Ditu', 'Etar', 'Files', 'Gallery',
                'Test Twin', 'Test Orbit', 'Messaging', 'Settings'
            ):
                x += 130  # omit launcher icon
        if text == 'Hold to talk':
            yield 'talk fill', image[y-12:y+8, x+60:right-60], 3
            yield 'microphone', image[y+20:bottom-20, x+28:x+76], 3
            x += 84
        if text in ('Home', 'Widgets', 'Type', 'Apps') and bottom-y == 96 and right-x > 180:
            yield text + ' icon', image[y:y+52, x:right], 3
            y += 52
        if text.startswith(('Draw on the list', 'Other readings', 'Draw to add · swipe', 'Writing · lift')):
            yield 'pen', image[y:bottom, x:x+48], 3
            x += 52
        if text == 'App name':
            yield 'query outline', image[y:y+15, x+40:right-40], 3
        yield text, image[y:bottom, x:right], 4.5
    if path.stem == 'scroll-0':
        yield 'scrollbar', image[235:440, 661:674], 3


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('folders', nargs='+', type=Path)
    failures = 0
    for folder in parser.parse_args().folders:
        paths = sorted(folder.glob('*.txt'))
        if not paths:
            parser.error(f'No bounds in {folder}')
        for path in paths:
            image = np.asarray(Image.open(path.with_suffix('.png')).convert('RGB'))
            for name, box, target in samples(path, image):
                ratio, fg, bg = contrast(box)
                if fg == bg:
                    # An accessibility box can include only blank padding at a scroll edge.
                    print('Inspect', path, name)
                    continue
                print(f'{ratio:.3f} {fg:06x} {bg:06x} {target} {path} {name}')
                failures += ratio < target
    if failures:
        raise SystemExit(f'{failures} samples below target')


if __name__ == '__main__':
    main()
