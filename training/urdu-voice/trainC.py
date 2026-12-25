import math
src=open('/home/claude/vox/trainB.py').read().split("if __name__=='__main__':")[0].replace("N=int(sys.argv[1]); out=sys.argv[2]; lr0=float(sys.argv[3]) if len(sys.argv)>3 else 1e-4","N=int(sys.argv[1]); out=sys.argv[2]; lrp=float(sys.argv[3]); share=float(sys.argv[4])"); exec(src)
from copy import deepcopy
C='zp.pt'
def zp_of(z): 
    with torch.no_grad(): return m.flow(z[None],torch.ones(1,1,z.shape[1]))[0]
if os.path.exists(C): Zr,Zv,Zs=torch.load(C)
else:
    t0=time.time(); Zr=[zp_of(post(x)[0].float()) for x in TR]; Zv=[zp_of(post(x)[0].float()) for x in VN]; Zs=[zp_of(z.float()) for p,a,z in torch.load('syn.pt')]; torch.save((Zr,Zv,Zs),C); print('cached %.0fs'%(time.time()-t0),flush=True)
sm=torch.cat(Zs,1); rm=torch.cat(Zr,1); ms,ss=sm.mean(1,keepdim=True),sm.std(1,keepdim=True); mr,sr=rm.mean(1,keepdim=True),rm.std(1,keepdim=True); print('offset %.3f real spread %.3f own spread %.3f'%((ms-mr).abs().mean(),sr.mean(),ss.mean()),flush=True)
Zr=[z-mr+ms for z in Zr]; Zv=[z-mr+ms for z in Zv]
RR_=[(x[0],z,x[3]) for x,z in zip(TR,Zr)]; VV=[(x[0],z,x[3]) for x,z in zip(VN,Zv)]; SS_=[(p,z,12) for (p,a,_),z in zip(torch.load('syn.pt'),Zs)]
T0=deepcopy(m.enc_p).eval()
def step(X,real):
    x=torch.nn.utils.rnn.pad_sequence([torch.tensor(q[0]) for q in X],True); xl=torch.tensor([len(q[0]) for q in X]); T=max(q[1].shape[1] for q in X); yl=torch.tensor([q[1].shape[1] for q in X]); zp=torch.stack([torch.nn.functional.pad(q[1],(0,T-q[1].shape[1])) for q in X]); ym=commons.sequence_mask(yl,T).unsqueeze(1).float()
    h,mp,_,xm=m.enc_p(x,xl)
    with torch.no_grad():
        _,m0,lp,_=T0(x,xl); r=torch.exp(-2*lp); q=lambda mm: torch.sum(-.5*math.log(2*math.pi)-lp,[1],keepdim=True)+torch.matmul(-.5*(zp**2).transpose(1,2),r)+torch.matmul(zp.transpose(1,2),mm*r)+torch.sum(-.5*(mm**2)*r,[1],keepdim=True); am=xm.unsqueeze(2)*ym.unsqueeze(-1); at=maximum_path(q(mp),am.squeeze(1)).unsqueeze(1); w=at.sum(2)
    M=torch.matmul(at.squeeze(1),mp.transpose(1,2)).transpose(1,2); R_=torch.matmul(at.squeeze(1),r.transpose(1,2)).transpose(1,2); d2=((zp-M)**2*R_).clamp(max=25.); nll=(.5*d2*ym).sum()/(ym.sum()*192)
    anch=((mp-m0)**2*r*xm).sum()/(xm.sum()*192); dur=torch.tensor([1. if q[2]>=8.5 else 0. for q in X]); ld=m.dp(h.detach(),xm,w)/xm.sum((1,2)); return nll,(ld*dur).sum()/dur.sum().clamp(min=1),anch
def evc(V):
    m.eval(); o=[]
    with torch.no_grad():
        for i in range(0,len(V),12): torch.manual_seed(i); o.append([v.item() for v in step(V[i:i+12],True)])
    return np.mean(o,0).round(3)
print('start real',evc(VV),'own',evc(SS_[:36]),flush=True)
for p in m.parameters(): p.requires_grad_(False)
A=[p for n,p in m.enc_p.named_parameters()]; B_=list(m.dp.parameters()); [p.requires_grad_(True) for p in A+B_]
opt=torch.optim.AdamW([dict(params=A,lr=lrp,b=lrp),dict(params=B_,lr=1e-4,b=1e-4)],betas=(.8,.99)); RR_.sort(key=lambda q:q[1].shape[1]); SS_.sort(key=lambda q:q[1].shape[1]); t0=time.time(); run=[]
for i in range(N):
    for g in opt.param_groups: g['lr']=g['b']*min(1,(i+1)/80)*(.5*(1+math.cos(math.pi*i/N))*.95+.05)
    k=random.random()>=share; Y=SS_ if k else RR_; j=random.randint(0,len(Y)-24); X=random.sample(Y[j:j+24],12); m.enc_p.train(); m.dp.train(); nll,ld,an=step(X,not k); loss=nll*20+ld+an*2; opt.zero_grad(); loss.backward(); torch.nn.utils.clip_grad_norm_(A+B_,5.); opt.step(); run.append((nll.item(),ld.item(),an.item()))
    if i%200==199: print(i+1,'fit %.3f rhythm %.3f drift %.3f'%tuple(np.mean(run[-200:],0)),'%.0fs'%(time.time()-t0),'| held-out real',evc(VV),'own',evc(SS_[:36]),flush=True); torch.save(m.state_dict(),out)
torch.save(m.state_dict(),out)
