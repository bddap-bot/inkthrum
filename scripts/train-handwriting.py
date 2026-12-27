#!/usr/bin/env python3
"""Fit the bundled classifier using official training writers only."""
import argparse
import importlib.util
import json
import pathlib
import hashlib
import numpy as np
import torch
from torch import nn
from torch.nn import functional as F

spec = importlib.util.spec_from_file_location("data", pathlib.Path(__file__).with_name("handwriting-data.py"))
data = importlib.util.module_from_spec(spec)
spec.loader.exec_module(data)


def model():
    return nn.Sequential(
        nn.Conv2d(5,24,3,padding=1), nn.ReLU(), nn.MaxPool2d(2),
        nn.Conv2d(24,48,3,padding=1), nn.ReLU(), nn.MaxPool2d(2),
        nn.Conv2d(48,64,3,padding=1), nn.ReLU(), nn.MaxPool2d(2),
        nn.Flatten(), nn.Linear(64*4*4,128), nn.ReLU(), nn.Dropout(.25), nn.Linear(128,26))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--archive", type=pathlib.Path, required=True)
    parser.add_argument("--out", type=pathlib.Path, required=True)
    parser.add_argument("--epochs", type=int, required=True)
    parser.add_argument("--select", action="store_true", help="Use 32 fitting and 8 development writers; never read test features")
    args = parser.parse_args()
    if not 1 <= args.epochs <= 200:
        raise ValueError("Epoch count must be in 1..200")
    torch.set_num_threads(4)
    torch.manual_seed(1731)
    torch.use_deterministic_algorithms(True)
    samples = [s for s in data.read_samples(args.archive) if s["writer"].startswith("trn_")]
    assert len(samples) == 4160 and len({s['writer'] for s in samples}) == 40
    x = torch.from_numpy(np.array([data.feature(s) for s in samples]))
    y = torch.tensor([ord(s["label"].upper()) - 65 for s in samples])
    if args.select:
        split = json.loads(pathlib.Path('docs/handwriting-split.json').read_text())
        mask = np.array([s['writer'] in split['fit'] for s in samples])
        validation_x, validation_y = x[~mask], y[~mask]
        x, y = x[mask], y[mask]
    network = model()
    best_accuracy = -1
    selection = []
    args.out.mkdir(parents=True,exist_ok=True)
    optimizer = torch.optim.AdamW(network.parameters(), lr=.001, weight_decay=.01)
    for epoch in range(args.epochs):
        network.train()
        for batch in torch.randperm(len(x)).split(96):
            inputs = x[batch]
            affine = torch.eye(2,3).repeat(len(inputs),1,1)
            affine[:,:,:2] += torch.randn(len(inputs),2,2) * .12
            affine[:,:,2] = torch.randn(len(inputs),2) * .06
            inputs = F.grid_sample(inputs, F.affine_grid(affine,inputs.shape,align_corners=False), align_corners=False)
            optimizer.zero_grad()
            loss = F.cross_entropy(network(inputs), y[batch])
            loss.backward()
            optimizer.step()
        if args.select:
            network.eval()
            with torch.no_grad():
                order = network(validation_x).argsort(descending=True)
                accuracy = (order[:,0] == validation_y).float().mean().item()
                top3 = (order[:,:3] == validation_y[:,None]).any(1).float().mean().item()
            selection.append(dict(epoch=epoch, top1=accuracy, top3=top3))
            if accuracy > best_accuracy:
                best_accuracy = accuracy
                torch.save(network.state_dict(),args.out/'selected.pt')
                (args.out/'selected.json').write_text(json.dumps(selection[-1],indent=2)+'\n')
        if epoch % 10 == 0:
            print(json.dumps(dict(epoch=epoch,loss=loss.item())),flush=True)
    if args.select:
        (args.out/'selection.json').write_text(json.dumps(selection,indent=2)+'\n')
        return
    torch.save(network.state_dict(),args.out/'model.pt')
    weights = b''.join(value.detach().numpy().astype('<f4').tobytes() for value in network.state_dict().values())
    (args.out/'weights.bin').write_bytes(weights)
    (args.out/'fit.json').write_text(json.dumps(dict(epochs=args.epochs,seed=1731,
        writers=40,samples=4160,weights_bytes=len(weights),sha256=hashlib.sha256(weights).hexdigest(),
        torch=torch.__version__,numpy=np.__version__,archive_sha256=data.ARCHIVE_SHA256),indent=2)+'\n')


if __name__ == '__main__':
    main()
