import sys,json,random,glob,os,re,numpy as np,soundfile as sf,time
from scipy.signal import resample_poly
sys.path.insert(0,'/home/claude/best')
which,n,seed,tag=sys.argv[1],int(sys.argv[2]),int(sys.argv[3]),sys.argv[4]
os.makedirs(f'syn/{tag}',exist_ok=True); rng=random.Random(seed); import text; text.R.seed(seed*77+5); text.HARD=float(os.environ.get('HARD','0')); text.WAKE=float(os.environ.get('WAKE','0'))
UR='/home/claude/ur/'
P=dict(fasih=('ur',UR+'vits-piper-ur_PK-fasih-medium'),priyamvada=('hi',UR+'vits-piper-hi_IN-priyamvada-medium'),pratham=('hi',UR+'vits-piper-hi_IN-pratham-medium'),rohan=('hi',UR+'vits-piper-hi_IN-rohan-medium'),aegis=('ur','v/aegis'))
def sherpa(d,ns,nw):
    import sherpa_onnx as s
    m=(glob.glob(d+'/aegis.onnx') or glob.glob(d+'/*.onnx'))[0]
    return s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(vits=s.OfflineTtsVitsModelConfig(model=m,tokens=d+'/tokens.txt',data_dir=UR+'vits-piper-ur_PK-fasih-medium/espeak-ng-data',noise_scale=ns,noise_scale_w=nw),num_threads=1)))
if which in P:
    lang,d=P[which]; E=[sherpa(d,a,b) for a,b in ((.5,.6),(.75,.9),(.95,1.1))]
    def say(de,ur):
        a=rng.choice(E).generate(ur if lang=='ur' else de,sid=0,speed=rng.uniform(.82,1.3)); return np.array(a.samples,'f'),a.sample_rate
elif which.startswith('mms'):
    import torch; from transformers import VitsModel,AutoTokenizer; torch.set_num_threads(1)
    nm={'mms-ur':'facebook/mms-tts-urd-script_arabic','mms-hi':'facebook/mms-tts-hin','mms-ud':'facebook/mms-tts-urd-script_devanagari'}[which]
    m=VitsModel.from_pretrained(nm); k=AutoTokenizer.from_pretrained(nm)
    def say(de,ur):
        m.speaking_rate=rng.uniform(.85,1.25); m.noise_scale=rng.uniform(.5,.9)
        with torch.no_grad(): return m(**k(ur if which=='mms-ur' else de,return_tensors='pt')).waveform[0].numpy(),16000
else:
    import onnxruntime as ort; from kokoro_onnx.tokenizer import Tokenizer
    o=ort.SessionOptions(); o.intra_op_num_threads=1; S=ort.InferenceSession('v/kokoro.onnx',o); V=np.fromfile(f'v/{which}.bin','f').reshape(-1,1,256); T=Tokenizer(); tk=json.load(open('v/ktok.json'))['model']['vocab']
    def say(de,ur):
        ph=T.phonemize(de,'hi'); ids=[tk[c] for c in ph if c in tk]
        w=S.run(None,{'input_ids':[[0]+ids+[0]],'style':V[len(ids)],'speed':np.array([rng.uniform(.85,1.2)],'f')})[0].reshape(-1); return w,24000
items=json.load(open(sys.argv[5])) if len(sys.argv)>5 else None
out=open(f'syn/{tag}.tsv','a'); t0=time.time(); done=0
for i in range(n):
    if items: de,ur,lab=items[(i*7919+seed)%len(items)]; s='-'
    else: s=text.cmd(); de,ur,lab=text.three(s)
    try: x,sr=say(de,ur)
    except Exception as e: print('err',repr(e)[:80]); continue
    if sr!=16000: x=resample_poly(x,320,441) if sr==22050 else resample_poly(x,2,3)
    if len(x)<3000: continue
    x=x/(np.abs(x).max()+1e-6)*.6; f=f'syn/{tag}/{i:05d}.flac'; sf.write(f,x,16000); out.write('\t'.join([f,s,lab,which])+'\n'); done+=1
    if i%500==0: out.flush(); print(tag,i,round(time.time()-t0),flush=True)
print('done',tag,done,round(time.time()-t0))
