import sys,glob,soundfile as sf,numpy as np,time,math; from score import wer,words
def sets():
    S={}
    for t in ('test_aegis','test_rohan','test_beta','test_psi'):
        try: S[t]=[l.rstrip('\n').split('\t')[:3] for l in open(f'syn/{t}.tsv')]
        except FileNotFoundError: pass
    return S
def noisy(a,i): r=np.random.RandomState(i); return a+r.normal(0,.012,len(a)).astype('f')
def run(fn,S,show=0,log=True):
    tot=[]
    for t,L in S.items():
        e=n=ok=0; d=0; t0=time.time()
        for i,(f,s,lab) in enumerate(L):
            a,_=sf.read(f,dtype='float32'); d+=len(a)/16000; h=fn(np.concatenate([np.zeros(3200,'f'),noisy(a,i),np.zeros(8000,'f')])); x,m=wer(lab,h); e+=x; n+=m; ok+=x==0
            if show and x and i<show: print('   ',' '.join(words(lab)),'=>',' '.join(words(h)))
        print(f'{t:12s} whole sentence right {ok/len(L):.1%}  word errors {e/n:.1%}  RTF {(time.time()-t0)/d:.3f} n={len(L)}',flush=True); tot.append((ok/len(L),e/n))
    print('MEAN right %.1f%% wer %.1f%%'%(100*np.mean([a for a,b in tot]),100*np.mean([b for a,b in tot]))); return tot
if __name__=='__main__':
    S=sets(); S={k:v[:120] for k,v in S.items()}
    import sherpa_onnx
    R=sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model='m/hi_model.int8.onnx',tokens='m/hi_tokens.txt',num_threads=1)
    def A(a): s=R.create_stream(); s.accept_waveform(16000,a); R.decode_stream(s); return s.result.text
    print('== conformer 120M'); run(A,S,12)
    sys.path.insert(0,'z'); from zm import *; torch.set_num_threads(1); m,c=load(); m.eval(); T=[l.rsplit(' ',1)[0] for l in open('m/hing_tokens.txt')]
    def B(a):
        with torch.no_grad(): y,_=m(torch.tensor(np.pad(fb(a),((0,30),(0,0)),constant_values=math.log(1e-10)))[None],torch.tensor([len(fb(a))+30]))
        return ''.join(T[k] for k in torch.unique_consecutive(y[0].argmax(-1)).tolist() if k).replace('▁',' ')
    print('== zipformer 65M'); run(B,S,8)
