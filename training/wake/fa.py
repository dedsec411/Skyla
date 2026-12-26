import sys; part=int(sys.argv[1]); sys.argv=['x']
import sherpa_onnx as s,numpy as np,soundfile as sf,glob,re,random,time
A='/home/claude/gpt140/app/src/main/assets/models/'
src=open('/home/claude/gpt140/app/src/main/java/com/skyla/assistant/ears/WakeWords.kt').read()
S=[(a,b,float(c),float(d)) for a,b,c,d in re.findall(r'Sound\("(\w+)", "([^"]+)", ([\d.]+)f, ([\d.]+)f\)',src)]
sen=.65; lo=1.6-.923*sen
L='/'.join(f'{t} :{b+(sen-.65)*.5:.3f} #{min(.6,max(.04,th*lo)):.3f} @{n}' for n,t,b,th in S)
K=s.KeywordSpotter(tokens=A+'kws/tokens.txt',encoder=A+'kws/encoder.onnx',decoder=A+'kws/decoder.onnx',joiner=A+'kws/joiner.onnx',keywords_file=A+'kws/keywords.txt',num_threads=1,max_active_paths=4,keywords_score=1+sen*.8,keywords_threshold=.3-sen*.25,num_trailing_blanks=1)
def which(x):
    q=K.create_stream(L); o=[]
    for j in range(0,len(x),1600):
        q.accept_waveform(16000,x[j:j+1600])
        while K.is_ready(q):
            K.decode_stream(q); r=K.get_result(q)
            if r: o.append((r,min(len(x),j+1600))); K.reset_stream(q)
    return o
if __name__=='__main__':
    F=sorted(glob.glob('cv/*.wav')); random.Random(4).shuffle(F); F=F[part:12000:2]; f=open(f'fa_{part}.tsv','w'); t=time.time(); d=0
    for i,p in enumerate(F):
        x,_=sf.read(p,dtype='float32'); x=x/(np.abs(x).max()+1e-6)*.3; d+=len(x)/16000; x=np.concatenate([np.zeros(8000,'f'),x,np.zeros(8000,'f')])
        for k,e in which(x): print(p,k,e,sep='\t',file=f,flush=True)
        if time.time()-t>560: break
    print(part,i,'%.2f h'%(d/3600))
