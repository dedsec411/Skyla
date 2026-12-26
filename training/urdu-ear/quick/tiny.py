import sys,os; ARGS=dict(x.split('=') for x in sys.argv[1:]); sys.argv=['x','out=/dev/null','hours=0']
import re,glob,random,math,time,numpy as np,soundfile as sf,torch,torch.multiprocessing as mp
src=open('train.py').read(); exec(src.split("syn=[];mas=[]")[0].replace("A=dict(x.split('=') for x in sys.argv[1:])","A=dict(out='x')"))
HRS=float(ARGS.get('hours',2.5)); OUT=ARGS.get('out','m/tiny.pt'); INIT=ARGS.get('init'); LR=float(ARGS.get('lr',2e-3)); USER=float(ARGS.get('me',0))
D,N,RK=144,6,32
def lists():
    syn=[];real=[];seen=set()
    for f in glob.glob('syn/fasih*.tsv')+glob.glob('syn/tin_*.tsv'):
        for l in open(f):
            p=l.rstrip('\n').split('\t')
            if len(p)<4: continue
            b=bpe(de(p[1],p[2]))
            if b: syn+=[(p[0],b)]*(int(ARGS.get('focus',2)) if 'tin_' in f else 1)
    for fn in('cvlab.tsv','cvlab2.tsv'):
        for l in open(fn):
            p=l.rstrip('\n').split('\t')
            if len(p)==6 and p[0]=='train' and float(p[3])>=.9 and p[1] not in seen:
                seen.add(p[1]); b=bpe(p[5]) if p[5] else None
                if b: real.append((p[1],b))
    me=[]
    if USER:
        for l in open('me/takes.tsv'):
            p=l.rstrip('\n').split('\t')
            if not p[0].endswith('_0.wav'): continue
            d=' '.join(TX.W[w][0] if w in TX.W else w for w in p[2].split()); b=bpe(d)
            if b: me.append((p[0],b))
    return syn,real,me
def worker(seed,q):
    torch.set_num_threads(1); os.nice(5); syn,real,me=lists(); global rs,NOI
    g=globals(); body=src.split("NOI=[x[0] for x in real]")[1].split("STASH=[]")[0]; g['rs']=np.random.RandomState(seed); g['NOI']=[x[0] for x in real]; exec(body,g)
    wk=[sf.read(f,dtype='float32')[0] for f in sorted(glob.glob('syn/tinwake/*.wav'))]; r=g['rs']; st=[]
    def one():
        while True:
            k=r.rand(); L,ir=(me,False) if me and k<USER else (real,True) if k<USER+float(ARGS.get('real',.42)) else (syn,False)
            f,b=L[r.randint(len(L))]; a,_=sf.read(f,dtype='float32')
            if len(a)>16000*9: continue
            if wk and not ir and r.rand()<.3:
                w=wk[r.randint(len(wk))]; w=w[-r.randint(800,6400):]; a=np.concatenate([w*np.abs(a).max()/(np.abs(w).max()+1e-6),np.zeros(r.randint(500,9000),'f'),a])
            o=sf.read; sf.read=lambda *_,**__:(a,16000)
            try: x=g['item']((f,b),ir)
            finally: sf.read=o
            if len(x)//4<len(b)*1.1+2: continue
            return x,b
    while True:
        while len(st)<120: st.append(one())
        st.sort(key=lambda z:len(z[0])); i=r.randint(len(st)); X=[]; 
        while st and i<len(st) and (not X or max(len(st[i][0]),max(len(z[0]) for z in X))*(len(X)+1)<=6000): X.append(st.pop(i))
        M=(max(len(x) for x,_ in X)//32+1)*32; Z=torch.zeros(len(X),M,80)
        for j,(x,_) in enumerate(X): Z[j,:len(x)]=torch.from_numpy(x)
        q.put((Z,torch.tensor([len(x) for x,_ in X]),torch.tensor([t for _,y in X for t in y]),torch.tensor([len(y) for _,y in X])))
if __name__=='__main__':
    mp.set_sharing_strategy('file_system'); q=mp.Queue(12)
    for i in range(int(ARGS.get('work',1))): mp.Process(target=worker,args=(int(ARGS.get('seed',1))+i,q),daemon=True).start()
    torch.set_num_threads(2); m=Conf(d=D,n=N,rank=RK); m.p=.05
    if INIT: m.load_state_dict(torch.load(INIT,weights_only=True))
    print(sum(p.numel() for p in m.parameters())/1e6,'M',flush=True)
    opt=torch.optim.AdamW(m.parameters(),lr=LR,weight_decay=1e-2,betas=(.9,.98)); ema={k:v.clone() for k,v in m.state_dict().items()}; t0=last=time.time(); st=0; run=0; wait=0
    def evalall(tag,n=100):
        import ev; S={k:v[:n] for k,v in ev.sets().items() if k in('test_rohan','test_beta')}; S['ME']=[(p.split('\t')[0],'-',p.rstrip('\n').split('\t')[2]) for p in open('me/takes.tsv')]
        w=Conf(d=D,n=N,rank=RK); w.load_state_dict(ema); w.eval()
        def f(a):
            with torch.no_grad(): return dec(w(torch.tensor(nz(fb(a)))[None])[0][0].argmax(-1))
        print('EVAL',tag); ev.run(f,{k:v for k,v in S.items() if k!='ME'})
        rt=[l.rstrip('\n').split('\t') for l in open('cvlab.tsv')]; rt=[p for p in rt if p[0]=='test'][:120]; s=[]
        for p in rt: a,_=sf.read(p[1],dtype='float32'); s.append(sim(p[4],f(np.concatenate([np.zeros(3200,'f'),a/(np.abs(a).max()+1e-6)*.6,np.zeros(8000,'f')]))))
        print(f'  real voices letter match {np.mean(s):.3f}'); 
        for p in S['ME'][44:74:3]: a,_=sf.read(p[0],dtype='float32'); print('   ',p[2],'=>',f(a/(np.abs(a).max()+1e-6)*.5))
        sys.stdout.flush()
    while time.time()-t0<HRS*3600:
        f=(time.time()-t0)/(HRS*3600); lr=LR*min(1,(st+1)/400)*(.5*(1+math.cos(math.pi*f))*.98+.02)
        for g in opt.param_groups: g['lr']=lr
        w0=time.time(); x,xl,y,yl=q.get(); wait+=time.time()-w0
        with torch.autocast('cpu',dtype=torch.bfloat16): lp,ol=m(x,xl)
        l=F.ctc_loss(lp.permute(1,0,2),y,ol,yl,blank=256,reduction='sum',zero_infinity=True)/yl.sum(); l.backward(); run+=float(l)
        gn=torch.nn.utils.clip_grad_norm_(m.parameters(),2.0)
        if math.isfinite(float(gn)): opt.step()
        opt.zero_grad(set_to_none=True); st+=1; k=min(.999,(st+1)/(st+10))
        with torch.no_grad():
            for n,v in m.state_dict().items(): ema[n].lerp_(v,1-k)
        if st%100==0: print(st,f'{(time.time()-t0)/60:.1f}min loss {run/100:.3f} wait {wait:.0f}s lr {lr:.5f}',flush=True); run=wait=0
        if time.time()-last>float(ARGS.get('eval',25))*60: evalall(st); torch.save(ema,OUT); last=time.time()
    torch.save(ema,OUT); evalall('final',200); print('FINISHED',st,flush=True)
