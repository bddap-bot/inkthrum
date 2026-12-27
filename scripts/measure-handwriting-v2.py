#!/usr/bin/env python3
"""Open the official held-out writers only after freezing model selection."""
import argparse, hashlib, importlib.util, json, pathlib, subprocess
p=argparse.ArgumentParser()
p.add_argument('--archive',type=pathlib.Path,required=True)
p.add_argument('--out',type=pathlib.Path,required=True)
p.add_argument('--retrieval',action='store_true')
a=p.parse_args();a.out.mkdir(parents=True,exist_ok=True)
spec=importlib.util.spec_from_file_location('data',pathlib.Path(__file__).with_name('handwriting-data.py'))
data=importlib.util.module_from_spec(spec);spec.loader.exec_module(data)
split=json.loads(pathlib.Path('docs/handwriting-split.json').read_text())
samples=data.recorded_samples(a.archive,split['test'])
assert len(samples)==2080 and len({s['writer'] for s in samples})==20
path=a.out/'samples.json';path.write_text(json.dumps(samples))
raw=subprocess.check_output(['cargo','run','--release','-p','inkthrum-core','--example','ink-evaluate','--',str(path)],timeout=240)
(a.out/'predictions.json').write_bytes(raw);results=json.loads(raw)
confusion=[[0]*26 for _ in range(26)]
for r in results:
    if r['candidates']:confusion[ord(r['label'].upper())-65][ord(r['candidates'][0])-65]+=1
summary={'dataset':split['dataset'],'license':split['license'],'split':'../handwriting-split.json','model_sha256':hashlib.sha256(pathlib.Path('core/data/handwriting.bin').read_bytes()).hexdigest(),'samples':len(samples),'writers':20,'top1':sum(r['candidates'].startswith(r['label'].upper()) for r in results),'top3':sum(r['label'].upper() in r['candidates'] for r in results),'confusion_rows_expected_columns_predicted':'ABCDEFGHIJKLMNOPQRSTUVWXYZ','confusion':confusion}
for name,rs in [('uppercase',[r for r in results if r['label'].isupper()]),('lowercase',[r for r in results if r['label'].islower()])]:
    summary[name]={'samples':len(rs),'top1':sum(r['candidates'].startswith(r['label'].upper()) for r in rs),'top3':sum(r['label'].upper() in r['candidates'] for r in rs)}
if a.retrieval:
    raw=subprocess.check_output(['cargo','run','--release','-p','inkthrum-core','--example','ink-retrieval','--',str(path),'docs/handwriting-app-catalog.txt'],timeout=1200)
    (a.out/'retrieval.json').write_bytes(raw);trials=json.loads(raw)
    summary['retrieval']={'catalog_size':len(pathlib.Path('docs/handwriting-app-catalog.txt').read_text().splitlines()),'trials':len(trials),'procedure':'Each app equally weighted; each official test writer and all four case/repetition variants. No usage learning; normalized labels and app identities break ties. Visible counts use top six as a host proxy, pending native viewport evidence.'}
    for n in (1,3):
        ranks=[t['ranks'][n-1] for t in trials]
        summary['retrieval'][str(n)]={'in_results':sum(r is not None for r in ranks),'top6':sum(r is not None and r<=6 for r in ranks),'top8':sum(r is not None and r<=8 for r in ranks)}
(a.out/'summary.json').write_text(json.dumps(summary,indent=2)+'\n')
print(json.dumps({k:v for k,v in summary.items() if k!='confusion'}))
