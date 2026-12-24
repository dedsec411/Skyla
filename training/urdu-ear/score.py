import re,unicodedata
from deva import rom
LOAN=None
def loan():
    global LOAN
    if LOAN is None:
        g={}; exec(open('/home/claude/best/text.py').read().split("if __name__")[0],g); LOAN={unicodedata.normalize('NFC',d):l for d,u,l in g['W'].values() if re.fullmatch('[a-z]+',l)}
    return LOAN
near=set()
for a in ["sz","kg","bp","td","dr","vw","jz","mn","fp","rl","ch"]: near|={a,a[::-1]}
def key(w):
    w=w.replace('ph','f').replace('sh','s').replace('ch','c').replace('kh','k').replace('gh','g').replace('th','t').replace('dh','d').replace('bh','b').replace('jh','j').replace('q','k').replace('w','v').replace('x','ks').replace('ck','k')
    w=re.sub(r'(?<![aeiou])y','i',w); w=re.sub(r'(.)\1+',r'\1',w); return w
def cost(a,b):
    v='aeiouhy'; D=[[0]*(len(b)+1) for _ in range(len(a)+1)]; dr=lambda c:.35 if c in v else .9
    for i in range(1,len(a)+1): D[i][0]=D[i-1][0]+dr(a[i-1])
    for j in range(1,len(b)+1): D[0][j]=D[0][j-1]+dr(b[j-1])
    for i in range(1,len(a)+1):
        for j in range(1,len(b)+1):
            x,y=a[i-1],b[j-1]; s=0 if x==y else .2 if x in v and y in v else .3 if x+y in near else 1.1
            D[i][j]=min(D[i-1][j]+dr(x),D[i][j-1]+dr(y),D[i-1][j-1]+s)
    return D[-1][-1]/max(sum(map(dr,a)),sum(map(dr,b)),.35)
def same(a,b): a,b=key(a),key(b); return a==b or cost(a,b)<=.28
def words(t):
    L=loan(); t=unicodedata.normalize('NFC',t); return rom(' '.join(L.get(w,w) for w in t.split())).split()
def wer(ref,hyp):
    r,h=words(ref),words(hyp); D=list(range(len(h)+1))
    for i,x in enumerate(r,1):
        p=D[:]; D[0]=i
        for j,y in enumerate(h,1): D[j]=min(p[j]+1,D[j-1]+1,p[j-1]+(not same(x,y)))
    return D[-1],len(r)
