import sys,os,json,random,time,math,glob,numpy as np,soundfile as sf,gc,ctypes,re
from cf import *; from label import *; from score import wer; import text as TX
from scipy.signal import resample_poly,fftconvolve
A=dict(x.split('=') for x in sys.argv[1:]); HRS=float(A.get('hours',1)); LR=float(A.get('lr',3e-5)); INIT=A.get('init','m/base.pt'); OUT=A['out']; BS=float(A.get('sec',20)); ACC=int(A.get('acc',3)); LD=float(A.get('ld',0)); FR=int(A.get('freeze',0)); SEED=int(A.get('seed',1))
torch.set_num_threads(2); random.seed(SEED); torch.manual_seed(SEED); rs=np.random.RandomState(SEED)
inv={}
for de,ur,lab in TX.W.values():
    if re.fullmatch('[a-z]+',lab): inv[lab]=de
inv.update({v:k for k,v in dict(अलार्म='alarm',प्लेलिस्ट='playlist',रेडियो='radio',ट्रेन='train',टिकट='ticket',पॉडकास्ट='podcast',ट्विटर='twitter',गूगल='google',लिस्ट='list',स्पीकर='speaker',कॉफी='coffee',टैक्सी='taxi',रेस्टोरेंट='restaurant',इवेंट='event',गेम='game',लाइट्स='lights').items()})
def de(s,lab): return TX.three(s)[0] if s!='-' else ' '.join(inv.get(w,w) for w in lab.split())
syn=[];mas=[]
for f in glob.glob('syn/*.tsv'):
    t=os.path.basename(f)[:-4]
    if t.startswith(('test','try')): continue
    for l in open(f):
        p=l.rstrip('\n').split('\t')
        if len(p)<4: continue
        d=de(p[1],p[2]); b=bpe(d)
        if b: (mas if t.startswith('mas') else syn).append((p[0],b))
real=[]; seen=set()
for fn in ('cvlab.tsv','cvlab2.tsv'):
    if not os.path.exists(fn): continue
    for l in open(fn):
        p=l.rstrip('\n').split('\t')
        if len(p)==6 and p[0]=='train' and float(p[3])>=.93 and p[1] not in seen:
            seen.add(p[1]); b=bpe(p[5]) if p[5] else None
            if b: real.append((p[1],b))
print('syn',len(syn),'massive',len(mas),'real',len(real),flush=True)
FOLD=int(A.get('fold',-1)); PM=float(A.get('pm',.3)); mine=[];held=[]
for l in open('me/takes.tsv'):
    f,i,w=l.rstrip('\n').split('\t'); d,_,lab=TX.three(w); (held if FOLD>=0 and int(i)%3==FOLD else mine).append((f,bpe(d),lab,w))
print('mine',len(mine),'held',len(held),flush=True)
NOI=[x[0] for x in real]
def rir():
    t=rs.uniform(.08,.45); n=int(16000*t); h=rs.randn(n)*np.exp(-6.9*np.arange(n)/n); h[0]=0; h=h*rs.uniform(.05,.35)/np.sqrt((h**2).sum()+1e-9); h[0]=1; return h.astype('f')
def aug(a,isreal):
    r=rs.uniform(.9,1.12) if not isreal else rs.uniform(.94,1.07)
    if abs(r-1)>.01: a=resample_poly(a,100,int(100*r))
    if not isreal and rs.rand()<.35:
        up=rs.randint(88,114); a=resample_poly(a,up,100)
    if rs.rand()<(.55 if not isreal else .2): a=fftconvolve(a,rir())[:len(a)+3000]
    if rs.rand()<.35:
        F_=np.fft.rfft(a); fr=np.linspace(0,8000,len(F_)); lo,hi=rs.uniform(50,300),rs.uniform(3300,7800); F_*=1/(1+(lo/np.maximum(fr,1))**4)*1/(1+(fr/hi)**6); F_*=10**(np.interp(fr,np.linspace(0,8000,6),rs.uniform(-6,6,6))/20); a=np.fft.irfft(F_,len(a))
    a=np.concatenate([np.zeros(rs.randint(800,7000)),a,np.zeros(rs.randint(2500,10000))]).astype('f'); a/=np.abs(a).max()+1e-6
    k=rs.rand(); snr=rs.uniform(5,30)
    if k<.75:
        w=rs.randn(len(a)); c=rs.choice(3)
        if c: S=np.fft.rfft(w); S/=np.maximum(np.arange(len(S)),1)**(c/2); w=np.fft.irfft(S,len(a))
        if rs.rand()<.25 and NOI:
            b,_=sf.read(NOI[rs.randint(len(NOI))],dtype='float32'); b=np.resize(b,len(a)); w=b; snr=rs.uniform(12,28)
        a=a+w*np.sqrt((a**2).mean()/(np.mean(w**2)+1e-9)/10**(snr/10))
    if rs.rand()<.08: a=np.clip(a,-.4,.4)
    return (a*rs.uniform(.05,.9)/(np.abs(a).max()+1e-6)).astype('f')
def item(e,isreal):
    a,_=sf.read(e[0],dtype='float32'); x=nz(fb(aug(a,isreal))).astype('f'); T=len(x)
    for _ in range(2):
        w=rs.randint(0,16); s=rs.randint(0,80-w); x[:,s:s+w]=0
    for _ in range(max(1,T//150)):
        w=rs.randint(0,min(22,T//6)); s=rs.randint(0,T-w); x[s:s+w]=0
    return x
STASH=[]
def draw():
    while True:
        k=rs.rand(); src,ir=(mine,True) if rs.rand()<PM else (real,True) if (k<.38 and real) else ((mas,False) if (k<.50 and mas) else (syn,False))
        e=src[rs.randint(len(src))]; x=item(e,ir)
        if len(x)//4<len(e[1])*1.1+2 or len(x)>1100: continue
        return x,e[1]
def batch():
    while len(STASH)<24: STASH.append(draw())
    i=rs.randint(len(STASH)); L0=len(STASH[i][0]); STASH.sort(key=lambda q:abs(len(q[0])-L0)); X=[]
    while STASH:
        q=STASH[0]; mx=max([len(q[0])]+[len(z[0]) for z in X])
        if X and mx*(len(X)+1)>BS*100: break
        X.append(STASH.pop(0))
    M=max(len(x) for x,_ in X); M=(M//64+1)*64; Z=torch.zeros(len(X),M,80)
    for i,(x,_) in enumerate(X): Z[i,:len(x)]=torch.from_numpy(x)
    return Z,torch.tensor([len(x) for x,_ in X]),torch.tensor([t for _,y in X for t in y]),torch.tensor([len(y) for _,y in X])
m=Conf(); m.load_state_dict(torch.load(INIT,weights_only=True,mmap=True)); m.ld=LD; m.p=.08
if FR:
    for q in (m.c0,m.c2,m.out,*m.layers[:FR]): q.requires_grad_(False)
P=[p for p in m.parameters() if p.requires_grad]; opt=torch.optim.AdamW(P,lr=LR,weight_decay=1e-3,betas=(.9,.98)); ema={k:v.clone() for k,v in m.state_dict().items()}
def evalall(tag,n=0):
    from score import words
    q=Conf(); q.load_state_dict(ema); q.eval(); ok=b=k=0
    for f,_,lab,w in held:
        a,_=sf.read(f,dtype='float32')
        with torch.no_grad(),torch.autocast('cpu',dtype=torch.bfloat16): h=dec(q(torch.tensor(nz(fb(np.concatenate([np.zeros(3200,'f'),a,np.zeros(6400,'f')]))))[None])[0][0].argmax(-1))
        x,m=wer(lab,h); ok+=x==0; b+=x; k+=m
        if x and tag=='final': print('  ',f[7:11],w,'=>',' '.join(words(h)))
    print('HELD',tag,f'{ok}/{len(held)} werr {b}/{k}',flush=True); del q; gc.collect()
t0=time.time(); st=0; run=0; last=t0; sch=lambda f:min(1,(st+1)/25)*(0.5*(1+math.cos(math.pi*min(1,f)))*.95+.05); evn=float(A.get('eval',40))*60
while time.time()-t0<HRS*3600:
    m.train()
    for g in opt.param_groups: g['lr']=LR*sch((time.time()-t0)/(HRS*3600))
    for _ in range(ACC):
        x,xl,y,yl=batch()
        with torch.autocast('cpu',dtype=torch.bfloat16): lp,ol=m(x,xl)
        l=F.ctc_loss(lp.permute(1,0,2),y,ol,yl,blank=256,reduction='sum',zero_infinity=True)/yl.sum()/ACC; l.backward(); run+=float(l)
    g=torch.nn.utils.clip_grad_norm_(P,2.0); 
    if math.isfinite(float(g)): opt.step()
    opt.zero_grad(set_to_none=True); st+=1; k=min(.985,(st+1)/(st+10))
    with torch.no_grad():
        for n,v in m.state_dict().items(): ema[n].lerp_(v,1-k)
    if st%25==0: print(st,f'{(time.time()-t0)/60:.1f}min loss {run/25:.4f} gn {float(g):.2f}',flush=True); run=0; ctypes.CDLL('libc.so.6').malloc_trim(0)
    if time.time()-last>evn: evalall(f'{st}',60); torch.save(ema,OUT); last=time.time()
torch.save(ema,OUT); evalall('final',150); print('FINISHED',st,flush=True)
