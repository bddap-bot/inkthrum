"""UJI Pen Characters v2 parsing and deterministic raster features for model fitting."""
import hashlib
import re
import zipfile
import numpy as np
from scipy.ndimage import gaussian_filter

ARCHIVE_SHA256 = "0881b522911b99d9922820289441b50fd3d307f71cd7f9cc70e86872424a5f90"


def read_samples(path):
    if hashlib.sha256(path.read_bytes()).hexdigest() != ARCHIVE_SHA256:
        raise ValueError("Unexpected UJI Pen Characters v2 archive")
    samples = []
    with zipfile.ZipFile(path) as archive:
        for segment in archive.read("ujipenchars2.txt").decode().split("WORD ")[1:]:
            label, session = segment.splitlines()[0].split()
            if not re.fullmatch("[a-zA-Z]", label):
                continue
            strokes = []
            lines = segment.splitlines()
            expected = int(lines[1].split()[1])
            for line in lines[2:]:
                if not line.strip().startswith("POINTS"):
                    break
                values = list(map(int, line.split("#")[1].split()))
                assert len(values) == 2 * int(line.split()[1])
                strokes.append(np.array(values).reshape(-1, 2).tolist())
            assert len(strokes) == expected
            samples.append(dict(id=session + "-" + label, writer=session.split("-")[0],
                                label=label, strokes=strokes))
    assert len(samples) == 6240
    return samples


def feature(sample):
    size = 32
    strokes = [np.asarray(s, dtype=float) for s in sample["strokes"]]
    points = np.concatenate(strokes)
    low = points.min(0)
    extent = points.max(0) - low
    scale = np.maximum(extent, extent.max() * .25)
    image = np.zeros((5, size, size), dtype=np.float32)
    for stroke in strokes:
        points = (stroke - low) / scale * (size - 5) + 2
        distance = np.r_[0, np.cumsum(np.linalg.norm(np.diff(points, axis=0), axis=1))]
        keep = np.r_[True, np.diff(distance) > 0]
        distance, points = distance[keep], points[keep]
        if len(points) == 1:
            x, y = np.rint(points[0]).astype(int)
            image[4, y, x] = 1
            continue
        steps = np.linspace(0, distance[-1], max(2, int(distance[-1] * 3) + 1))
        points = np.array([np.interp(steps, distance, points[:,dim]) for dim in (0,1)]).T
        tangent = points[np.minimum(np.arange(len(points)) + 3, len(points) - 1)] - points[np.maximum(np.arange(len(points)) - 3, 0)]
        angles = (np.arctan2(tangent[:,1], tangent[:,0]) % np.pi) / np.pi * 4
        for point, angle in zip(points, angles):
            x, y = np.rint(point).astype(int)
            index, ratio = int(angle) % 4, angle - int(angle)
            image[index,y,x] = max(image[index,y,x], 1 - ratio)
            image[(index+1)%4,y,x] = max(image[(index+1)%4,y,x], ratio)
            image[4,y,x] = 1
    return gaussian_filter(image, (0,.7,.7))


def recorded_samples(path, writers):
    samples = []
    for sample in read_samples(path):
        if sample['writer'] not in writers:
            continue
        points = [point for stroke in sample['strokes'] for point in stroke]
        xmin = min(p[0] for p in points)
        ymin = min(p[1] for p in points)
        scale = 160 / max(max(p[0] for p in points)-xmin, max(p[1] for p in points)-ymin)
        sample['strokes'] = [[dict(x=20+(x-xmin)*scale,y=20+(y-ymin)*scale) for x,y in stroke] for stroke in sample['strokes']]
        sample['variant'] = ('upper' if sample['label'].isupper() else 'lower') + sample['id'].rsplit('-',2)[1]
        samples.append(sample)
    return samples


def ui_samples(path, writers):
    samples = recorded_samples(path, writers)
    selected = []
    for i,writer in enumerate(sorted(writers)):
        letter = 'CHMRSTVW'[i % 8]
        for label in (letter,letter.lower()):
            selected.append(next(s for s in samples if s['writer']==writer and s['label']==label and s['variant'].endswith('01')))
    return selected
