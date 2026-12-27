#!/usr/bin/env python3
"""Fit a scalar temperature on development writers using the selection checkpoint."""
import argparse
import hashlib
import importlib.util
import json
import pathlib

import numpy as np
import torch
from scipy.optimize import minimize_scalar
from scipy.special import logsumexp


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--archive', type=pathlib.Path, required=True)
    parser.add_argument('--checkpoint', type=pathlib.Path, required=True)
    parser.add_argument('--out', type=pathlib.Path, required=True)
    parser.add_argument('--selection-metadata', type=pathlib.Path, required=True)
    args = parser.parse_args()
    spec = importlib.util.spec_from_file_location('training', pathlib.Path(__file__).with_name('train-handwriting.py'))
    training = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(training)
    split = json.loads(pathlib.Path('docs/handwriting-split.json').read_text())
    selection = json.loads(args.selection_metadata.read_text())
    checkpoint_hash = hashlib.sha256(args.checkpoint.read_bytes()).hexdigest()
    if (selection['checkpoint_sha256'] != checkpoint_hash
            or selection['fit_writers'] != split['fit']
            or selection['development_writers'] != split['development']):
        raise ValueError('Selection checkpoint and writer split must match recorded training provenance')
    samples = [s for s in training.data.read_samples(args.archive) if s['writer'] in split['development']]
    assert len(samples) == 832 and len({s['writer'] for s in samples}) == 8
    torch.set_num_threads(4)
    network = training.model()
    network.load_state_dict(torch.load(args.checkpoint, map_location='cpu', weights_only=True))
    network.eval()
    logits = []
    with torch.no_grad():
        for start in range(0, len(samples), 64):
            features = np.array([training.data.feature(s) for s in samples[start:start + 64]])
            logits.append(network(torch.from_numpy(features)).numpy())
    logits = np.concatenate(logits).astype(np.float64)
    labels = np.array([ord(s['label'].upper()) - 65 for s in samples])

    def nll(temperature):
        scaled = logits / temperature
        return float(np.mean(logsumexp(scaled, axis=1) - scaled[np.arange(len(labels)), labels]))

    result = minimize_scalar(nll, bounds=(0.1, 10.0), method='bounded')
    if not result.success:
        raise RuntimeError('Temperature fitting failed')
    args.out.mkdir(parents=True, exist_ok=True)
    report = dict(temperature=float(result.x), nll_before=nll(1.0), nll_after=nll(result.x),
                  samples=len(samples), writers=split['development'],
                  checkpoint_sha256=checkpoint_hash, selection_metadata=selection,
                  archive_sha256=training.data.ARCHIVE_SHA256,
                  method='Bounded scalar minimization of development negative log likelihood; selection checkpoint trained on fitting writers only. Transfer temperature to the final frozen model.',
                  top1=int(np.sum(logits.argmax(1) == labels)))
    np.savez(args.out / 'development-logits.npz', logits=logits, labels=labels, writers=np.array([s['writer'] for s in samples]), ids=np.array([s['id'] for s in samples]), sample_labels=np.array([s['label'] for s in samples]))
    (args.out / 'calibration.json').write_text(json.dumps(report, indent=2) + '\n')
    (args.out / 'temperature.txt').write_text(f'{result.x:.8f}\n')
    print(json.dumps(report))


if __name__ == '__main__':
    main()
