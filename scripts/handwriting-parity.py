#!/usr/bin/env python3
"""Regenerate cross-language numeric fixtures from authored synthetic strokes."""
import importlib.util,pathlib
import numpy as np
import torch
spec=importlib.util.spec_from_file_location('trainer',pathlib.Path(__file__).with_name('train-handwriting.py'))
trainer=importlib.util.module_from_spec(spec);spec.loader.exec_module(trainer)
shapes=[[[[0,0],[0,100],[100,100]]],[[[100,10],[70,0],[20,10],[0,50],[20,90],[70,100],[100,90]]],[[[0,0],[0,100]],[[100,0],[100,100]],[[0,50],[100,50]]],[[[60,20],[60,85],[40,100],[10,90]],[[60,0],[60,0]]]]
network=trainer.model();weights=np.frombuffer(pathlib.Path('core/data/handwriting.bin').read_bytes(),dtype='<f4').copy();offset=0
with torch.no_grad():
 for parameter in network.parameters():
  count=parameter.numel();parameter.copy_(torch.from_numpy(weights[offset:offset+count].reshape(parameter.shape)));offset+=count
 if offset!=len(weights):raise ValueError('Unexpected model shape')
 network.eval();record=[]
 for strokes in shapes:
  raster=trainer.data.feature(dict(strokes=strokes));logits=network(torch.from_numpy(raster[None])).numpy()[0]
  record.extend((raster.flatten(),logits))
pathlib.Path('core/data/handwriting-parity.bin').write_bytes(np.concatenate(record).astype('<f4').tobytes())
print('Wrote authored-stroke raster/logit reference fixture')
