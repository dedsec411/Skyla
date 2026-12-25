import sys,os,json; sys.path.insert(0,'/home/claude/vox/OpenVoice'); sys.path.insert(0,'/home/claude/vox')
import torch,numpy as np,soundfile as sf,librosa,time,collections,random
from openvoice.models import SynthesizerTrn as OV
from types import SimpleNamespace as NS
import warnings; warnings.filterwarnings('ignore')
torch.set_num_threads(2)
H=json.load(open('ov/config.json')); M=OV(0,H['data']['filter_length']//2+1,n_speakers=H['data']['n_speakers'],**H['model']).eval(); print(M.load_state_dict(torch.load('ov/checkpoint.pth',map_location='cpu',weights_only=False)['model'],strict=False))
W=torch.hann_window(1024)
M.dec.remove_weight_norm()
class Dec(torch.nn.Module):
    def __init__(s): super().__init__(); s.d=M.dec; s.g=torch.nn.Parameter(torch.zeros(1,256,1))
    def forward(s,z,g): return s.d(z,g=g)
import onnxruntime as ort
if not os.path.exists('ov/dec.onnx'): torch.onnx.export(Dec().eval(),(torch.randn(1,192,60),torch.randn(1,256,1)),'ov/dec.onnx',input_names=['z','g'],output_names=['o'],dynamic_axes={'z':{2:'t'},'o':{2:'n'}},opset_version=15,dynamo=False)
DS=ort.InferenceSession('ov/dec.onnx')
@torch.no_grad()
def conv(x,src,tgt,tau=.3):
    zero=getattr(M,'zero_g',False); L=torch.LongTensor([x.shape[2]]); z,_,_,m=M.enc_q(x,L,g=torch.zeros_like(src) if zero else src,tau=tau); zp=M.flow(z,m,g=src); zh=M.flow(zp,m,g=tgt,reverse=True); return DS.run(None,{'z':(zh*m).numpy(),'g':(torch.zeros_like(tgt) if zero else tgt).numpy()})[0].ravel()
def spec(a):
    y=torch.from_numpy(a).float()[None]; y=torch.nn.functional.pad(y[:,None],(384,384),mode='reflect')[:,0]; s=torch.stft(y,1024,256,1024,W,center=False,return_complex=True); return torch.sqrt(s.real**2+s.imag**2+1e-6)
@torch.no_grad()
def se(L): return torch.stack([M.ref_enc(spec(a).transpose(1,2)).unsqueeze(-1) for a in L]).mean(0)
def load(f):
    a,_=librosa.load(f,sr=22050); a,_=librosa.effects.trim(a,top_db=35,frame_length=1024,hop_length=256); a=np.pad(a,(1100,1100)); return a*(0.6/max(1e-3,np.abs(a).max()))
if __name__=='__main__':
    import onnxruntime as ort; from voice import ids,AEG
    from phonemizer.backend.espeak.wrapper import EspeakWrapper; import espeakng_loader as e; EspeakWrapper.set_library(e.get_library_path()); EspeakWrapper.set_data_path(e.get_data_path())
    from phonemizer.backend import EspeakBackend; U=EspeakBackend('ur',with_stress=True,preserve_punctuation=True)
    S=ort.InferenceSession(AEG); T=[l.split('\t')[2] for l in open('/home/claude/best/cv.tsv')]; random.seed(1); T=[t for t in random.sample(T,200) if 40<len(t)<90][:12]
    R=[S.run(None,{'input':np.array([ids(p)]),'input_lengths':np.array([len(ids(p))]),'scales':np.array([.667,1,.8],'f')})[0].ravel() for p in U.phonemize(T)]
    sf.write('aegis_ref.wav',np.concatenate(R),22050); tgt=se(R); torch.save(tgt,'aegis_se.pt')
    SP='af922fa0f0 d042cfe615 405f194895 3821d42db1 fc0ab93844 536be20606 d28ccd5c54 3ed275c560 8346e46ba2 9b429f257f bc0cdb7072 dae060f1a6 58fdc64b73 6bba2d7096 be8b382118 ec59c4d530 525f6085c7 e487865963 f46ec1d6e9 0f36bcfc0b 3f978c22f7 27a5db18ec 76f55d4a4f 82e51f2306 dc3b6bf125 bd7ab80ecf 8673eaf4bc aef353c945'.split()
    J=collections.defaultdict(dict)
    TX={l.split('\t')[1].split('/')[-1]:l.rstrip('\n').split('\t')[2] for f in('probe.tsv','train.tsv') for l in open(f) if l.count('\t')==2}
    import csv,glob
    for r in csv.DictReader(open('/home/claude/best/d/cv_validated.tsv'),delimiter='\t',quoting=csv.QUOTE_NONE): TX.setdefault(r['path'].split('/')[-1][:-4]+'.wav',r['sentence'])
    for f in glob.glob('raw/*/*.wav'):
        s=f.split('/')[1]; b=f.split('/')[-1]
        if s in SP and b in TX: J[s][b]=(f,TX[b])
    for l in open('/home/claude/best/cv.tsv'):
        q=l.rstrip('\n').split('\t'); b=q[1].split('/')[-1]
        if q[3] in SP and q[0]=='train' and b not in J[q[3]]: J[q[3]][b]=('/home/claude/best/'+q[1],q[2])
    print({s:len(v) for s,v in J.items()},sum(len(v) for v in J.values()),flush=True); os.makedirs('vc',exist_ok=True); t0=time.time(); n=d=0
    SE={}; Q=[]
    for s in SP:
        L=list(J[s].items()); random.shuffle(L); Q+=[(k,s,b,f,t) for k,(b,(f,t)) in enumerate(L[:90])]
        SE[s]=se([load(v[0]) for b,v in L[:12]])
    Q.sort(key=lambda q:(q[0],q[1])); print(len(Q),'queued',flush=True)
    with open('vc.tsv','w') as o, torch.no_grad():
        for k,s,b,f,t in Q:
            if os.path.exists(f'vc/{b}'): o.write(f'vc/{b}\t{t}\t{s}\n'); continue
            a=load(f)
            if not 1.2<len(a)/22050<9: continue
            y=conv(spec(a),SE[s],tgt); sf.write(f'vc/{b}',y,22050); o.write(f'vc/{b}\t{t}\t{s}\n'); n+=1; d+=len(y)/22050
            if n%50==0: print(n,'%.0f s audio in %.0f s'%(d,time.time()-t0),flush=True); o.flush()
