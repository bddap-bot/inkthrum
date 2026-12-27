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
summary={'dataset':split['dataset'],'license':split['license'],'split':'../handwriting-split.json','model_sha256':hashlib.sha256(pathlib.Path('core/data/handwriting.bin').read_bytes()).hexdigest(),'samples':len(samples),'writers':20,'top1':sum(r['candidates'].startswith(r['label'].upper()) for r in results),'top3':sum(r['label'].upper() in r['candidates'][:3] for r in results),'confusion_rows_expected_columns_predicted':'ABCDEFGHIJKLMNOPQRSTUVWXYZ','confusion':confusion}
summary['temperature'] = float(pathlib.Path('core/data/handwriting-temperature.txt').read_text())
summary['temperature_sha256'] = hashlib.sha256(pathlib.Path('core/data/handwriting-temperature.txt').read_bytes()).hexdigest()
summary['match_prior_millinats'] = int(pathlib.Path('core/data/handwriting-match-prior.txt').read_text())
summary['match_prior_sha256'] = hashlib.sha256(pathlib.Path('core/data/handwriting-match-prior.txt').read_bytes()).hexdigest()
summary['source_revision'] = subprocess.check_output(['git', 'rev-parse', 'HEAD'], text=True).strip()
summary['source_sha256'] = {name: hashlib.sha256(pathlib.Path(name).read_bytes()).hexdigest() for name in ['core/src/ink.rs', 'core/src/input.rs', 'core/src/catalog.rs', 'core/examples/ink-retrieval.rs']}
for name,rs in [('uppercase',[r for r in results if r['label'].isupper()]),('lowercase',[r for r in results if r['label'].islower()])]:
    summary[name]={'samples':len(rs),'top1':sum(r['candidates'].startswith(r['label'].upper()) for r in rs),'top3':sum(r['label'].upper() in r['candidates'][:3] for r in rs)}
if a.retrieval:
    raw=subprocess.check_output(['cargo','run','--release','-p','inkthrum-core','--example','ink-retrieval','--',str(path),'docs/handwriting-app-catalog.txt'],timeout=1200)
    (a.out/'retrieval.json').write_bytes(raw);trials=json.loads(raw)
    catalog=pathlib.Path('docs/handwriting-app-catalog.txt').read_text().splitlines()
    expected={(s['writer'],s['variant'],app) for s in samples for app in catalog}
    actual=[(t['writer'],t['variant'],t['app']) for t in trials]
    if len(actual)!=len(expected) or set(actual)!=expected:
        raise ValueError('Missing or duplicate retrieval trials')
    true_by_app={}
    for trial in trials:
        for key in ('ranks','true_ranks'):
            if len(trial[key])!=3 or any(r is not None and (type(r) is not int or not 1<=r<=len(catalog)) for r in trial[key]):
                raise ValueError('Invalid retrieval ranks')
        if trial['true_ranks']!=true_by_app.setdefault(trial['app'],trial['true_ranks']):
            raise ValueError('True-letter ranks changed across writers')
    summary['retrieval']={'catalog_size':len(pathlib.Path('docs/handwriting-app-catalog.txt').read_text().splitlines()),'trials':len(trials),'procedure':'Each app equally weighted; each official test writer and all four case/repetition variants. No usage learning; normalized labels and app identities break ties. Visible counts use top six as a host proxy, pending native viewport evidence.'}
    for n in (1,2,3):
        ranks=[t['ranks'][n-1] for t in trials]
        summary['retrieval'][str(n)]={'in_results':sum(r is not None for r in ranks),'top6':sum(r is not None and r<=6 for r in ranks),'top8':sum(r is not None and r<=8 for r in ranks)}
        true_ranks=[t['true_ranks'][n-1] for t in trials]
        truth={f'top{k}':sum(r is not None and r<=k for r in true_ranks) for k in (6,8)}
        summary['retrieval'][str(n)]['true_letters']=truth
        summary['retrieval'][str(n)]['loss_percentage_points']={key:100*(truth[key]-summary['retrieval'][str(n)][key])/len(trials) for key in truth}
(a.out/'summary.json').write_text(json.dumps(summary,indent=2)+'\n')
print(json.dumps({k:v for k,v in summary.items() if k!='confusion'}))
