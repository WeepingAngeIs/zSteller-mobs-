"""Write provenance without collecting user worlds, credentials, or dependency assets."""
import hashlib,json,os,pathlib,zipfile,xml.etree.ElementTree as ET
root=pathlib.Path(__file__).resolve().parents[1]
out=root/'evidence-output';out.mkdir(exist_ok=True)
jar=root/'build/libs/stellar-mobs-0.1.0-test.1.jar'
record={'commit':os.environ.get('GITHUB_SHA'),'run_id':os.environ.get('GITHUB_RUN_ID'),
 'run_url':f"https://github.com/{os.environ.get('GITHUB_REPOSITORY')}/actions/runs/{os.environ.get('GITHUB_RUN_ID')}",
 'java':21,'minecraft':'1.21.1','neoforge':'21.1.249',
 'scope':'Standalone synthetic dedicated-server tests; optional OPAC fixture; separate real client visual demonstration. Not full Unyielding or live/TEST verification.',
 'headless_screenshots':False,'screenshots':[],'unit_suites':[]}
if jar.exists():
 record['jar']={'name':jar.name,'sha256':hashlib.sha256(jar.read_bytes()).hexdigest(),'bytes':jar.stat().st_size}
 with zipfile.ZipFile(jar) as z:
  record['production_has_evidence_harness']=any('/evidence/' in n or 'stellarmobsevidence' in n for n in z.namelist())
  if record['production_has_evidence_harness']:raise RuntimeError('Evidence classes leaked into production JAR')
for p in sorted((root/'build/test-results').glob('**/TEST-*.xml')):
 try:
  t=ET.parse(p).getroot();record['unit_suites'].append({k:t.attrib.get(k) for k in ('name','tests','failures','errors','skipped')})
 except Exception:pass
for p in sorted((out/'visual').glob('**/*.png')):
 record['screenshots'].append({'file':str(p.relative_to(out)),'sha256':hashlib.sha256(p.read_bytes()).hexdigest()})
(out/'manifest.json').write_text(json.dumps(record,indent=2)+'\n')
print(json.dumps(record,indent=2))
