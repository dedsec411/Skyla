import sys,os; os.environ.setdefault('OMP_NUM_THREADS','2')
sys.path.insert(0,'/home/claude/best'); 
from data import *; from stageA import load; import torch,librosa,sherpa_onnx,onnxruntime as ort,re,unicodedata,warnings; warnings.filterwarnings('ignore')
torch.set_num_threads(2); OLD=E('/home/claude/ur/vits-piper-ur_PK-fasih-medium/espeak-ng-data','/home/claude/vox/libold.so')
nz=lambda s:[re.sub('[آأ]','ا',re.sub('[ئء]','',w)).replace('ۂ','ہ').replace('ۃ','ہ') for w in re.sub('[^\u0621-\u064A\u0671-\u06D3 ]','',unicodedata.normalize('NFC',s)).split()]
KK=lambda w:unicodedata.normalize('NFC',''.join(c for c in unicodedata.normalize('NFD',w) if c not in '\u093c\u200d\u200c'))
D2={l.split('\t')[0]:l.rstrip('\n').split('\t')[1] for l in open('/home/claude/gpt140/app/src/main/assets/deva_urdu.tsv')}
def lev(a,b):
    P=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        p=P[0];P[0]=i
        for j,y in enumerate(b,1): p,P[j]=P[j],min(P[j]+1,P[j-1]+1,p+(x!=y))
    return P[-1]
RR=sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model='/home/claude/best/m/r64.int8.onnx',tokens='/home/claude/best/m/hi_tokens.txt',num_threads=1)
def hear(a16):
    q=RR.create_stream(); q.accept_waveform(16000,np.concatenate([np.zeros(4000,'f'),a16,np.zeros(5000,'f')]).astype('f')); RR.decode_stream(q); return ' '.join(D2.get(KK(w),w) for w in q.result.text.split())
sys.path.insert(0,'/home/claude/vox/SpeechMOS')
from speechmos.utmos22.strong.model import UTMOS22Strong
UT=UTMOS22Strong(); UT.load_state_dict(torch.load('/home/claude/vox/utmos.pt',map_location='cpu')); UT.eval()
def mos(a16):
    with torch.no_grad(): return [UT(torch.from_numpy(a16.astype('f'))[None],16000).item()]
def f0(a16):
    y=librosa.yin(a16.astype('f'),fmin=110,fmax=480,sr=16000,frame_length=1024,hop_length=256); e=librosa.feature.rms(y=a16,frame_length=1024,hop_length=256)[0]; n=min(len(y),len(e)); v=y[:n][e[:n]>0.25*e.max()]; return np.median(v),np.std(12*np.log2(v/np.median(v)))
random.seed(11); used={r[0].split('/')[-1][:-4] for r in real()}
TS=[clean(v[0]) for k,v in sorted(TX.items()) if k not in used and 30<len(v[0])<70]; TS=random.sample(TS,30)+[l for l in random.sample(app_lines(),25)]
def synth(m,t,ph,ns=.6,nw=.7,ls=1.0):
    p=ids(ph.ipa(t)); x=torch.tensor([p]); 
    with torch.no_grad(): return m.infer(x,torch.tensor([len(p)]),noise_scale=ns,noise_scale_w=nw,length_scale=ls)[0][0,0].numpy()
def judge(m,ph,name,save=None,**k):
    torch.manual_seed(5); er=n=0; M=[];F=[];d=c=0
    for i,t in enumerate(TS):
        a=synth(m,t,ph,**k); b=librosa.resample(a,orig_sr=22050,target_sr=16000); h=nz(hear(b)); r=nz(re.sub(r'\d+','',t)); er+=lev(r,h); n+=len(r); M.append(mos(b)); F.append(f0(b)); d+=len(a)/22050; c+=len(t)
        if save and i<8: sf.write(f'{save}_{i}.wav',a,22050)
    M=np.mean(M,0); F=np.mean(F,0); print(f'{name:28s} not understood {100*er/n:5.1f}%  natural {M[0]:.2f}/5  pitch {F[0]:.0f}Hz moves {F[1]:.2f}st  speed {c/d:.1f} cps',flush=True)
