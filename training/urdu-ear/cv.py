import csv,random,os,json,subprocess,urllib.request,concurrent.futures as cf,time
random.seed(1); rd=lambda f:list(csv.DictReader(open(f),delimiter='\t',quoting=csv.QUOTE_NONE))
T=rd('d/cv_test.tsv'); V=rd('d/cv_validated.tsv'); tc=set(r['client_id'] for r in T)
by={}
for r in T: by.setdefault(r['client_id'],[]).append(r)
test=[random.choice(v) for v in by.values()]; random.shuffle(test); test=test[:300]
tr={}
for r in V:
    if r['client_id'] not in tc and len(r['sentence'])<90: tr.setdefault(r['client_id'],[]).append(r)
train=[]
for v in tr.values(): random.shuffle(v); train+=v[:110]
random.shuffle(train); print('test',len(test),'train clients',len(tr),'clips',len(train))
L=[('test',r) for r in test]+[('train',r) for r in train]; os.makedirs('cv',exist_ok=True)
def get(x):
    s,r=x; p=r['path'].split('/')[-1][:-4]; o=f'cv/{p}.wav'
    if os.path.exists(o): return s,o,r['sentence'],r['client_id'][:10]
    for k in range(6):
        try:
            b=urllib.request.urlopen('https://huggingface.co/datasets/azeem-ahmed/Common_Voice_Corpus_22_0_Urdu/resolve/main/'+r['path'],timeout=40).read()
            subprocess.run(['ffmpeg','-v','error','-y','-i','-','-ar','16000','-ac','1',o],input=b,check=True); return s,o,r['sentence'],r['client_id'][:10]
        except Exception as e: err=str(e); time.sleep(4*(k+1))
    print('fail',r['path'],err[:60],flush=True)
n=0
with cf.ThreadPoolExecutor(12) as ex, open('cv.tsv','w') as f:
    for z in ex.map(get,L):
        if z: f.write('\t'.join(z)+'\n'); n+=1
        if n%500==0: print(n,flush=True); f.flush()
print('done',n)
