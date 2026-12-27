#!/usr/bin/env python3
"""Select match-prior strength using only the recorded development cohort."""
import argparse, hashlib, json, pathlib, numpy as np
from scipy.special import logsumexp
parser=argparse.ArgumentParser()
parser.add_argument('--calibration',type=pathlib.Path,required=True)
parser.add_argument('--catalog',type=pathlib.Path,default=pathlib.Path('docs/handwriting-app-catalog.txt'))
parser.add_argument('--out',type=pathlib.Path,required=True)
a=parser.parse_args();a.out.mkdir(parents=True,exist_ok=True)
policy='Require confident authored L to rank Clock above Zebra prefix fixtures; choose scale from 0.5,1,2,4,8,16,32 nats; minimize worst paired top-six loss over lengths one/two/three, then summed loss, then scale. Match penalties exact/prefix/word-prefix/substring are 0/1/2/3 times scale. Pinyin adds one scale.' 
c=np.load(a.calibration/'development-logits.npz'); logits=c['logits']; labels=c['labels']; writers=c['writers']; ids=c['ids']; case=c['sample_labels']
temp=json.loads((a.calibration/'calibration.json').read_text())['temperature']; cost=np.floor((logsumexp(logits/temp,axis=1)[:,None]-logits/temp)*1000+0.5)
catalog=sorted(a.catalog.read_text().splitlines(), key=str.lower); lower=[s.lower() for s in catalog]
if (not 200 <= len(catalog) <= 1000 or len(set(lower)) != len(lower)
        or any(len(name)<3 or not name[:3].isalpha() or any(c not in 'abcdefghijklmnopqrstuvwxyz ' for c in name) for name in lower)):
 raise ValueError('Use a unique ASCII letter/space catalog with three initial letters per name')
groups={}
for i in range(len(labels)):
 variant=('upper' if case[i].isupper() else 'lower')+ids[i].rsplit('-',2)[1]
 groups.setdefault((writers[i],variant),{})[int(labels[i])]=i
split=json.loads(pathlib.Path('docs/handwriting-split.json').read_text())
assert len(labels)==832 and set(writers)==set(split['development'])
assert len(groups)==32 and all(len(g)==26 for g in groups.values())
scales=[0.5,1,2,4,8,16,32]; totals=np.zeros((len(scales),3),int);truth=np.zeros(3,int); count=len(catalog)*len(groups)
for n in [1,2,3]:
 paths=[];tiers=[];owners=[]
 for app,name in enumerate(lower):
  for start in range(len(name)-n+1):
   part=name[start:start+n]
   if not part.isascii() or not part.isalpha():continue
   paths.append([ord(x)-97 for x in part]);owners.append(app)
   tiers.append(0 if len(name)==n else 1 if start==0 else 2 if name[start-1]==' ' else 3)
 paths=np.array(paths);tiers=np.array(tiers);owners=np.array(owners)
 for target,name in enumerate(lower):
  prefix=np.array([ord(x)-97 for x in name[:n]])
  true_scores=np.full(len(catalog),np.inf);np.minimum.at(true_scores,owners,np.where(np.all(paths==prefix,axis=1),tiers,np.inf))
  if int(np.where(np.argsort(true_scores,kind='stable')==target)[0][0])<6:truth[n-1]+=len(groups)
 for g in groups.values():
  for target,name in enumerate(lower):
   matrix=cost[[g[ord(x)-97] for x in name[:n]]]
   pathcost=matrix[np.arange(n)[None,:],paths].sum(1)
   for si,scale in enumerate(scales):
    scores=np.full(len(catalog),np.inf);np.minimum.at(scores,owners,pathcost+tiers*scale*1000)
    if int(np.where(np.argsort(scores,kind='stable')==target)[0][0])<6:totals[si,n-1]+=1
loss=(truth[None,:]-totals)*100/count
fixture=pathlib.Path('core/data/handwriting-parity.bin')
synthetic=np.frombuffer(fixture.read_bytes(),dtype='<f4')[5*32*32:5*32*32+26].astype(np.float64)/temp
synthetic_cost=np.floor((logsumexp(synthetic)-synthetic)*1000+0.5)
eligible=[i for i,s in enumerate(scales) if 2*s*1000 < synthetic_cost[25]-synthetic_cost[11]]
if not eligible:raise ValueError('No candidate preserves the authored confident-L substring regression')
best=min(eligible,key=lambda i:(max(loss[i]),sum(loss[i]),scales[i]))
report=dict(samples=len(labels),writers=sorted(set(writers.tolist())),trials=count,temperature=temp,true_top6=truth.tolist(),candidates=[dict(scale=s,eligible=i in eligible,top6=totals[i].tolist(),loss_points=loss[i].tolist()) for i,s in enumerate(scales)],selected_scale=scales[best],authored_L_cost_gap=float(synthetic_cost[25]-synthetic_cost[11]),authored_fixture_sha256=hashlib.sha256(fixture.read_bytes()).hexdigest(),policy=policy, calibration_sha256=hashlib.sha256((a.calibration/'calibration.json').read_bytes()).hexdigest(), development_logits_sha256=hashlib.sha256((a.calibration/'development-logits.npz').read_bytes()).hexdigest(), catalog_sha256=hashlib.sha256(a.catalog.read_bytes()).hexdigest())
(a.out/'prior-selection.json').write_text(json.dumps(report,indent=2)+'\n');print(json.dumps(report))

(a.out/'match-prior.txt').write_text(str(round(scales[best]*1000))+'\n')
