exec(open('tiny.py').read().split("if __name__=='__main__':")[0])
import random
D_=torch.load('m/teach0.pt',weights_only=False)+torch.load('m/teach1.pt',weights_only=False); print(len(D_),flush=True); torch.set_num_threads(2); torch.manual_seed(3)
m=Conf(d=D,n=N,rank=RK); m.p=.02; HR=float(ARGS.get('min',14)); opt=torch.optim.AdamW(m.parameters(),lr=2e-3,weight_decay=1e-2,betas=(.9,.98)); t0=time.time(); st=0; run=ok=tot=0; D_.sort(key=lambda z:len(z[0]))
B=[];c=[]
for z in D_:
    if c and len(z[0])*(len(c)+1)>6000: B.append(c); c=[]
    c.append(z)
B.append(c); print(len(B),'batches')
while time.time()-t0<HR*60:
    random.shuffle(B)
    for b in B:
        f=(time.time()-t0)/(HR*60)
        if f>=1: break
        for g in opt.param_groups: g['lr']=3e-3*min(1,(st+1)/100)*(.5*(1+math.cos(math.pi*f))*.9+.1)
        M=max(len(x) for x,_,_ in b); X=torch.zeros(len(b),M,80); L=torch.tensor([len(x) for x,_,_ in b])
        for i,(x,_,_) in enumerate(b):
            v=torch.from_numpy(x.astype('f')); w=rs.randint(1,12); s=rs.randint(0,80-w); v[:,s:s+w]=0; X[i,:len(x)]=v
        with torch.autocast('cpu',dtype=torch.bfloat16): lp,ol=m(X,L)
        loss=0;n=0
        for i,(x,ix,p) in enumerate(b):
            T=min(len(ix),lp.shape[1]); q=torch.from_numpy(p[:T].astype('f')).exp(); ii=torch.from_numpy(ix[:T].astype('int64')); g=lp[i,:T].gather(1,ii); w=torch.where(ii[:,0]==256,.35,1.0); loss=loss-(w*(q*g).sum(1)).sum(); n+=float(w.sum()); nb=ii[:,0]!=256; ok+=int((lp[i,:T].argmax(-1)[nb]==ii[:,0][nb]).sum()); tot+=int(nb.sum())
        loss=loss/n; loss.backward(); torch.nn.utils.clip_grad_norm_(m.parameters(),2.0); opt.step(); opt.zero_grad(); st+=1; run+=float(loss.detach())
        if st%100==0: print(st,f'{(time.time()-t0)/60:.1f}min loss {run/100:.3f} same sound {ok/tot:.1%}',flush=True); run=ok=tot=0; torch.save(m.state_dict(),'m/tiny_kd.pt')
torch.save(m.state_dict(),'m/tiny_kd.pt'); print('done',st)
