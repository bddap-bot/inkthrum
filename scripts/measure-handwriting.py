#!/usr/bin/env python3
"""Evaluate an externally supplied UJI archive. Does not certify Android input."""
import argparse, hashlib, json, pathlib, re, subprocess, zipfile
p=argparse.ArgumentParser()
p.add_argument('--archive',type=pathlib.Path,required=True)
p.add_argument('--out',type=pathlib.Path,required=True)
a=p.parse_args()
reference=json.loads(pathlib.Path('docs/validation/handwriting-independent-baseline.json').read_text())
assert hashlib.sha256(a.archive.read_bytes()).hexdigest()==reference['archive_sha256']
a.out.mkdir(parents=True,exist_ok=True)
samples=[]
with zipfile.ZipFile(a.archive) as archive:
    for name in sorted(archive.namelist()):
        if not re.fullmatch(r'UJIpenchars-w\d{2}',name):continue
        for index,segment in enumerate(archive.read(name).decode().split('.SEGMENT ')[1:]):
            label=re.search(r'"([^"]+)"',segment.splitlines()[0])[1]
            if not re.fullmatch('[a-zA-Z]',label):continue
            strokes=[]
            for stroke in segment.split('.PEN_DOWN')[1:]:
                points=[list(map(int,line.split())) for line in stroke.split('.PEN_UP')[0].splitlines()
                        if re.fullmatch(r'\s*\d+\s+\d+\s*',line)]
                strokes.append([{'x':x,'y':y} for x,y in points])
            samples.append({'id':name+'-'+str(index),'label':label,'strokes':strokes})
sample_path=a.out/'samples.json'
sample_path.write_text(json.dumps(samples))
raw=subprocess.check_output(['cargo','run','--release','-p','inkthrum-core','--example','ink-evaluate','--',str(sample_path)],timeout=180)
(a.out/'predictions.json').write_bytes(raw)
results=json.loads(raw)
summary={}
for name,items in [('all',results),('uppercase',[v for v in results if v['label'].isupper()]),('lowercase',[v for v in results if v['label'].islower()])]:
    summary[name]={'samples':len(items),'top1':sum(v['candidates'].startswith(v['label'].upper()) for v in items),
                   'top3':sum(v['label'].upper() in v['candidates'] for v in items)}
(a.out/'summary.json').write_text(json.dumps(summary,indent=2)+'\n')
print(json.dumps(summary))
