from wake import *; import random,time
Tk={l.split()[0] for l in open(A+'kws/tokens.txt')}
VAR=dict(l.split('=') for l in open('kwv.txt').read().strip().split('\n'))
for k,v in VAR.items():
    for t in v.split(): assert t in Tk,(k,t)
neg=[l.split('\t')[0] for l in open('cv.tsv')]; 
import os; neg=[l.rstrip('\n').split('\t') for l in open('cvlab.tsv')]; random.Random(1).shuffle(neg); NEG=[]; dur=0
for p in neg[:450]:
    a,_=sf.read(p[1],dtype='float32'); a=a/(np.abs(a).max()+1e-6)*.3; NEG.append(a); dur+=len(a)/16000
ME=[sf.read(f,dtype='float32')[0] for f in sorted(glob.glob('me/raw/*.wav'))]
W=[(c,mix(sf.read(c[0],dtype='float32')[0],pk)) for c in C for pk in (.5,.13)]
from collections import Counter
def which(K,x):
    q=K.create_stream(); o=[]
    for j in range(0,len(x),1600):
        q.accept_waveform(16000,x[j:j+1600])
        while K.is_ready(q):
            K.decode_stream(q); r=K.get_result(q)
            if r: o.append(r); K.reset_stream(q)
    return o
def full(kws,active=8):
    open('wk/kw.txt','w').write('\n'.join(f'{VAR[k]} :{sc} #{t} @{k}' for k,sc,t in kws)+'\n'); K=spot('wk/kw.txt',1.5,.15,active)
    h={};hk=Counter()
    for c,x in W:
        r=which(K,x); h.setdefault(c[1],[]).append(len(r)>0); hk.update(r[:1])
    fk=Counter(); t0=time.time()
    for a in NEG: fk.update(which(K,a))
    ok=Counter()
    for a in ME: ok.update(which(K,a))
    print('caught',sum(map(sum,h.values())),'/',len(W),{k:round(sum(v)/len(v),2) for k,v in h.items()}); print(' by',dict(hk)); print(' false in %.0f min'%(dur/60),sum(fk.values()),dict(fk),'on own commands',dict(ok),flush=True)
if __name__=='__main__':
    full([(k,1.52,.1375) for k in VAR if k not in ('YLA','SKY')])
