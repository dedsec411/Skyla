import sys,re,json,unicodedata,soundfile as sf,sherpa_onnx,time,os,difflib,numpy as np
UK=dict(zip("بپتٹثجچحخدڈذرڑزژسشصضطظعغفقکگلمنںوہھءیےئآاكيةۃؤ","bptTsjchkdDzrRzzsSsztzAghfkkglmnNvhH.yyyAAkyhhv".replace('Agh','AG')[:0] or ["b","p","t","t","s","j","c","h","k","d","d","z","r","r","z","z","s","s","s","z","t","z","","g","f","k","k","g","l","m","n","","","h","","","","","","","","k","","",'h','']))
def sku(t):
    t=unicodedata.normalize('NFC',t); return ''.join(UK.get(c,'') for c in t)
DK=dict(zip("कखगघचछजझटठडढणतथदधनपफबभमयरलवशषसह",["k","k","g","g","c","c","j","j","t","t","d","d","n","t","t","d","d","n","p","f","b","b","m","","r","l","","s","s","s","h"]))
def skd(t):
    t=unicodedata.normalize('NFD',t); o=''
    for i,c in enumerate(t):
        if c=='़': 
            p=t[i-1]
            if p=='ज': o=o[:-1]+'z'
            if p in 'डढ': o=o[:-1]+'r'
            continue
        o+=DK.get(c,'')
    return o
def norm(s): # z/j, t classes merged
    s=s.replace('z','j').replace('f','p').replace('h',''); return re.sub(r'(.)\1+',r'\1',s)
def sim(u,d): return difflib.SequenceMatcher(None,norm(sku(u)),norm(skd(d)),autojunk=False).ratio()
if __name__=='__main__':
    T=sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model='m/hi_model.int8.onnx',tokens='m/hi_tokens.txt',num_threads=int(sys.argv[2]) if len(sys.argv)>2 else 1)
    seen=set(l.split('\t')[1] for l in open('cvlab.tsv')) if os.path.exists('cvlab.tsv') else set()
    n=0; lim=int(sys.argv[1]); out=open('cvlab.tsv','a')
    for l in open('cv.tsv'):
        p=l.rstrip('\n').split('\t')
        if len(p)<4 or p[1] in seen: continue
        a,_=sf.read(p[1],dtype='float32')
        if not 8000<len(a)<16000*10: continue
        a=np.concatenate([np.zeros(4800,'f'),a/(np.abs(a).max()+1e-6)*.6,np.zeros(9600,'f')]); s=T.create_stream(); s.accept_waveform(16000,a); T.decode_stream(s); h=s.result.text.strip(); r=sim(p[2],h)
        out.write('\t'.join([p[0],p[1],p[3],f'{r:.3f}',p[2].replace('\t',' '),h])+'\n'); n+=1
        if n%200==0: out.flush()
        if n>=lim: break
    print('labelled',n)
