import sherpa_onnx as s,numpy as np,soundfile as sf,sys,glob,os
from scipy.signal import resample_poly
A='/home/claude/gpt140/app/src/main/assets/models/'; UR='/home/claude/ur/'
os.makedirs('wk',exist_ok=True)
def tts(m,t,d): return s.OfflineTts(s.OfflineTtsConfig(model=s.OfflineTtsModelConfig(vits=s.OfflineTtsVitsModelConfig(model=m,tokens=t,data_dir=d),num_threads=2)))
D=UR+'vits-piper-ur_PK-fasih-medium/espeak-ng-data'
V={}
for n in ('ur_PK-fasih','hi_IN-pratham','hi_IN-priyamvada','hi_IN-rohan'):
    p=UR+f'vits-piper-{n}-medium'; V[n]=tts(glob.glob(p+'/*.onnx')[0],p+'/tokens.txt',D)
hi=['स्काइला','स्काईला','इस्काइला','सकाइला','हे स्काइला','स्कायला']; ur=['اسکائلا','سکائلا','اسکائیلا','ہے اسکائلا','سکائیلا']
C=[]
if not os.path.exists('wk/list'):
    for n,t in V.items():
        for w in (ur if n.startswith('ur') else hi):
            for sp in (.85,1.0,1.2):
                g=t.generate(w,sid=0,speed=sp); a=np.array(g.samples,'f'); a=resample_poly(a,16000,g.sample_rate).astype('f') if g.sample_rate!=16000 else a; f=f'wk/{len(C)}.wav'; sf.write(f,a/np.abs(a).max()*.9,16000); C.append((f,n,w,str(sp)))
    open('wk/list','w').write('\n'.join('\t'.join(c) for c in C))
C=[l.split('\t') for l in open('wk/list').read().split('\n')]
def spot(kwfile,score,th,active=4): return s.KeywordSpotter(tokens=A+'kws/tokens.txt',encoder=A+'kws/encoder.onnx',decoder=A+'kws/decoder.onnx',joiner=A+'kws/joiner.onnx',keywords_file=kwfile,num_threads=2,max_active_paths=active,keywords_score=score,keywords_threshold=th,num_trailing_blanks=1)
def hits(K,x):
    q=K.create_stream(); n=0
    for j in range(0,len(x),1600):
        q.accept_waveform(16000,x[j:j+1600])
        while K.is_ready(q):
            K.decode_stream(q)
            if K.get_result(q): n+=1; K.reset_stream(q)
    return n
rs=np.random.RandomState(0); N,_=sf.read('me/raw/r1_16.wav',dtype='float32'); N=np.tile(N[int(4.0*16000):int(7.0*16000)],3)
def mix(a,pk): x=np.concatenate([np.zeros(16000,'f'),a*pk,np.zeros(12000,'f')]); return (x+N[:len(x)] if len(x)<=len(N) else x).astype('f')
if __name__=='__main__':
    W=[(c,sf.read(c[0],dtype='float32')[0]) for c in C]; T=[sf.read(f,dtype='float32')[0] for f in sorted(glob.glob('me/raw/*.wav'))]
    for name,kw,sc,th in [('default s=.5',A+'kws/keywords.txt',1.4,.175),('max sens',A+'kws/keywords.txt',1.8,.05)]:
        K=spot(kw,sc,th)
        for pk in (.6,.12): 
            h=[hits(K,mix(a,pk))>0 for _,a in W]; print(name,'peak',pk,'%d/%d'%(sum(h),len(h)),{n:sum(x for x,(c,_) in zip(h,W) if c[1]==n) for n in V})
        print('   false alarms on 60 commands',sum(hits(K,t)>0 for t in T))
