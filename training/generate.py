import sys,json,glob,time; sys.path.insert(0,'/home/claude/acc')
import sherpa_onnx,numpy as np,bench as b
from scipy.signal import resample_poly
from b2 import dec
voices=sys.argv[1].split(','); out=open(sys.argv[2],'w'); rec=b.mk("greedy_search"); rng=np.random.RandomState(int(sys.argv[3]))
P=[l.rstrip('\n').split('|') for l in open('/home/claude/tr/p.txt') if l.strip()]
for v in voices:
    d="/home/claude/ur/vits-piper-"+v
    t=sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(model=sherpa_onnx.OfflineTtsModelConfig(vits=sherpa_onnx.OfflineTtsVitsModelConfig(model=glob.glob(d+"/*.onnx")[0],tokens=d+"/tokens.txt",data_dir=d+"/espeak-ng-data",noise_scale=0.8,noise_scale_w=0.9),num_threads=1)))
    for k,(en,ur,hi) in enumerate(P):
        for sp in (0.88,1.0,1.1,1.22):
            a=t.generate(ur if v.startswith('ur') else hi,sid=0,speed=sp); x=np.array(a.samples,'f')
            up=rng.choice([300,320,340]); x=resample_poly(x,up,441); x=x/np.abs(x).max()*.5
            for nz in (0.003,0.018):
                y=(x+rng.normal(0,nz,len(x))).astype('f')
                out.write(json.dumps([en,v,k,sp,nz,dec(rec,y,None,20480)])+'\n')
        out.flush()
