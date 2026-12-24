from cf import *; import soundfile as sf,sys,random
torch.set_num_threads(2); sd=torch.load('m/u1.pt',weights_only=True); m=Conf(); m.load_state_dict(sd); m.eval()
fs=[l.split('\t')[0] for l in open('me/takes.tsv')]; R=[l.split('\t') for l in open('cvlab.tsv')]; random.Random(4).shuffle(R); fs+=[p[1] for p in R if p[0]=='train'][:150]
import glob; g=sorted(glob.glob('syn/fasih2/*.flac'))+sorted(glob.glob('syn/prat3/*.flac')); random.Random(5).shuffle(g); fs+=g[:150]
C=torch.zeros(512,512,dtype=torch.float64); mu=torch.zeros(512,dtype=torch.float64); n=0; rs=np.random.RandomState(0)
with torch.no_grad():
    for f in fs:
        a,_=sf.read(f,dtype='float32'); a=np.concatenate([np.zeros(3200,'f'),a+rs.normal(0,rs.choice([0,.002,.01])*np.abs(a).max()+1e-5,len(a)).astype('f'),np.zeros(6400,'f')]); x=torch.tensor(nz(fb(a)),dtype=torch.float32)[None,None]
        y=m.c2(F.relu(m.c0(x)))[0].permute(1,2,0).reshape(-1,512).double(); C+=y.T@y; mu+=y.sum(0); n+=len(y)
mu/=n; C=C/n-torch.outer(mu,mu); e,V=torch.linalg.eigh(C); e=e.flip(0); V=V.flip(1); c=torch.cumsum(e,0)/e.sum(); print({r:round(float(1-c[r-1]),5) for r in (32,48,64,96,128,192,256)})
W=sd['c2.weight'].double(); b=sd['c2.bias'].double()
for r in (64,96,128):
    U=V[:,:r]; o=dict(sd); del o['c2.weight'],o['c2.bias']; o['c2a.weight']=torch.einsum('or,oihw->rihw',U,W).float(); o['c2b.weight']=U[:,:,None,None].float(); o['c2b.bias']=(b-U@(U.T@b)+0*b+U@(U.T@b)*0+ (mu-b)-U@(U.T@(mu-b))+U@(U.T@b)*0).float()
    # y = Wx+b ; approx: U U^T(y-mu)+mu = U(U^T W x)+U U^T(b-mu)+mu
    o['c2b.bias']=(U@(U.T@(b-mu))+mu).float(); torch.save(o,f'm/r{r}.pt')
