import sys; part=int(sys.argv[1]); mode=sys.argv[2]; sys.argv=['x']
from judge import *
import collections
torch.set_num_threads(1)
A=load('aegis.pt')
W=collections.Counter(w for v in TX.values() for w in re.findall('[\u0621-\u06d3]+',v[0]))
D=collections.defaultdict(collections.Counter)
for l in open('/home/claude/best/d2u.tsv'): d,u,k,n=l.rstrip('\n').split('\t'); D[u][KK(d)]+=int(k)
AW=collections.Counter(re.findall('[\u0621-\u06d3]+',open('/tmp/lines_ur.txt').read()))
cons=lambda s: re.sub("[ˈˌː]",'',s)
C=[w for w,_ in (AW+collections.Counter({k:v//40 for k,v in W.items()})).most_common(1600) if len(w)>2 and w in D and cons(OLD.ipa(w))!=cons(e.ipa(w))][:300]
FR=['اب {} کہو۔','یہ لفظ {} ہے۔']; base=0 if mode=='pick' else 7000
f=open(f'words_{mode}_{part}.tsv','w')
for i,w in enumerate(C):
    if i%2!=part: continue
    r=[]
    for ph in (OLD,e):
        h=0
        for fi,fr in enumerate(FR):
            for s in range(2):
                torch.manual_seed(base+100*i+s); b=librosa.resample(synth(A,fr.format(w),ph,.6,.7,1.05),orig_sr=22050,target_sr=16000); q=RR.create_stream(); q.accept_waveform(16000,np.concatenate([np.zeros(4000,'f'),b,np.zeros(5000,'f')]).astype('f')); RR.decode_stream(q); t=[KK(x) for x in q.result.text.split()]; h+=any(x in D[w] or D2.get(x)==w for x in t)
        r.append(h)
    print(w,*r,OLD.ipa(w),e.ipa(w),sep='\t',file=f,flush=True)
print('done',part)
