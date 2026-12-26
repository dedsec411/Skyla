import sys,glob,random,time,numpy as np,soundfile as sf,sherpa_onnx as s
R=s.OfflineRecognizer.from_nemo_ctc(model=sys.argv[1],tokens='/home/claude/gpt140/app/src/main/assets/models/urdu/tokens.txt',num_threads=1); out=open(sys.argv[2],'w'); NC=int(sys.argv[3]) if len(sys.argv)>3 else 1200
def hear(a): q=R.create_stream(); q.accept_waveform(16000,np.concatenate([a,np.zeros(3200,'f')]).astype('f')); R.decode_stream(q); return q.result.text.strip()
def prep(a,i): r=np.random.RandomState(i); a=a/(np.abs(a).max()+1e-6)*.4; return np.concatenate([np.zeros(4000,'f'),a])+r.normal(0,.003,len(a)+4000).astype('f')
t0=time.time(); d=0; n=0
S=[('me',*l.rstrip('\n').split('\t')[0:3:2]) for l in open('me/takes.tsv')]
for t in('test_rohan','test_beta','test_psi'): S+=[(t,l.split('\t')[0],l.split('\t')[1]) for l in open(f'syn/{t}.tsv')]
C=[l.rstrip('\n').split('\t') for l in open('cvlab.tsv')+open('cvlab2.tsv')] if False else [l.rstrip('\n').split('\t') for f in('cvlab.tsv','cvlab2.tsv') for l in open(f)]
seen=set(); T=[]
for p in C:
    if p[1] not in seen and (p[0]=='test'): seen.add(p[1]); T.append(('talk',p[1],'-'))
import os; known={p[1] for p in C}; rest=[f for f in sorted(glob.glob('cv/*.wav')) if f not in known]; random.Random(2).shuffle(rest); T+=[('talk',f,'-') for f in rest[:NC]]
for k,(w,f,lab) in enumerate(S+T):
    a,_=sf.read(f,dtype='float32')
    if w=='talk': a=a[:16000*4]
    x=prep(a,k); d+=len(x)/16000; h=hear(x); out.write('\t'.join([w,lab,h])+'\n'); n+=1
print(n,'clips','%.1f ms per second of audio'%((time.time()-t0)/d*1000))
