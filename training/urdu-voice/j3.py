from judge import *
import json
A=load('aegis.pt'); C=load(sys.argv[1] if len(sys.argv)>1 else 'c1.pt')
def mix(enc,dp):
    m=load('aegis.pt'); sd=m.state_dict()
    for k in sd:
        if k.startswith('dp.') : sd[k]=(C if dp else A).state_dict()[k]
        if k.startswith('enc_p.'): sd[k]=(C if enc else A).state_dict()[k]
    m.load_state_dict(sd); return m.eval()
def speed(m,ph,ns,nw):
    torch.manual_seed(5); d=c=0
    for t in TS[::3]: a=synth(m,t,ph,ns,nw); d+=len(a)/22050; c+=len(t)
    return c/d
RES={}
def run(name,m,ph,ns=.6,nw=.7,target=12.8,save=None):
    ls=speed(m,ph,ns,nw)/target; n0=len(TS); W=[];M=[];F=[]
    torch.manual_seed(5); er=n=0
    for i,t in enumerate(TS):
        a=synth(m,t,ph,ns,nw,ls); b=librosa.resample(a,orig_sr=22050,target_sr=16000); h=nz(hear(b)); r=nz(re.sub(r'\d+','',t)); er+=lev(r,h); n+=len(r); M.append(mos(b)[0]); F.append(f0(b)); W.append(lev(r,h)/max(1,len(r)))
        if save and i in(0,3,30,33,36,40,44,50): sf.write(f'{save}_{i}.wav',a,22050)
    RES[name]=(M,W); print(f'{name:34s} not understood {100*er/n:5.1f}%  natural {np.mean(M):.3f} (+-{np.std(M)/len(M)**.5:.2f})  moves {np.mean(F,0)[1]:.2f}st  length x{ls:.2f}',flush=True)
def versus(a,b):
    d=np.array(RES[b][0])-np.array(RES[a][0]); w=np.array(RES[b][1])-np.array(RES[a][1]); print(f'   {b} vs {a}: natural {d.mean():+.3f} (se {d.std()/len(d)**.5:.3f}), not understood {100*w.mean():+.1f} (se {100*w.std()/len(w)**.5:.1f})',flush=True)
if __name__=='__main__':
    os.makedirs('out',exist_ok=True)
    run('1 before',A,OLD,save='out/before'); run('2 new pronunciation',A,e); versus('1 before','2 new pronunciation')
    run('3 + rhythm',mix(0,1),e,save='out/rhythm'); versus('2 new pronunciation','3 + rhythm')
    run('4 + rhythm + phonemes',mix(1,1),e,save='out/full'); versus('3 + rhythm','4 + rhythm + phonemes'); versus('1 before','3 + rhythm'); versus('1 before','4 + rhythm + phonemes')
