import sys; from cf import *; import ev,soundfile as sf; from score import words,wer; from label import sim
torch.set_num_threads(2); m=Conf(); m.load_state_dict(torch.load(sys.argv[1],weights_only=True)); m.eval()
def f(a):
    with torch.no_grad(),torch.autocast('cpu',dtype=torch.bfloat16): return dec(m(torch.tensor(nz(fb(a)))[None])[0][0].argmax(-1))
S=ev.sets(); ev.run(f,{k:v[60:] for k,v in S.items()},show=60 if len(sys.argv)>2 else 0)
rt=[l.rstrip('\n').split('\t') for l in open('cvlab.tsv')]; rt=[p for p in rt if p[0]=='test']; s=[];o=[]
for p in rt:
    a,_=sf.read(p[1],dtype='float32'); h=f(np.concatenate([np.zeros(3200,'f'),a/(np.abs(a).max()+1e-6)*.6,np.zeros(8000,'f')])); s.append(sim(p[4],h)); o.append((s[-1],p[4],h))
print(f'REAL n={len(s)} match {np.mean(s):.4f} near-perfect {np.mean(np.array(s)>.93):.1%}')
if len(sys.argv)>2:
    for x in sorted(o)[:14]: print(x)
