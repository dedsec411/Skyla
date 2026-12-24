import sherpa_onnx,soundfile as sf,numpy as np,os,sys
from label import sim
R=sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model='m/s1.int8.onnx',tokens='m/hi_tokens.txt',num_threads=1)
old={}
for l in open('cvlab.tsv'): p=l.rstrip('\n').split('\t'); old[p[1]]=p
done=set(l.split('\t')[1] for l in open('cvlab2.tsv')) if os.path.exists('cvlab2.tsv') else set()
out=open('cvlab2.tsv','a'); n=k=0
for l in open('cv.tsv'):
    p=l.rstrip('\n').split('\t')
    if len(p)<4 or p[0]!='train' or p[1] in done: continue
    if p[1] in old and float(old[p[1]][3])>=.93: continue
    a,_=sf.read(p[1],dtype='float32')
    if not 8000<len(a)<16000*9: continue
    s=R.create_stream(); s.accept_waveform(16000,np.concatenate([np.zeros(3200,'f'),a/(np.abs(a).max()+1e-6)*.6,np.zeros(8000,'f')])); R.decode_stream(s); h=s.result.text.strip(); r=sim(p[2],h)
    out.write('\t'.join(['train',p[1],p[3],f'{r:.3f}',p[2],h])+'\n'); n+=1; k+=r>=.93
    if n%200==0: out.flush(); print(n,k,flush=True)
print('done',n,k)
