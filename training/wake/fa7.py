import sys; sys.argv=['x','0']
src=open('fa4.py').read().split("print('known")[0]; exec(src)
G2=re.compile(r'(s?[ckgqt]+[hu]?(?:ay?e?|ai|y|uy|ye|ey|ei|au|ia|aeo|aiy)l+h?(?:a|o|u|er|$)|s+[ckgq]+[hu]?[ay][aeiouyr]{0,2}l|s[ckgt][aiyeu]*$|skyl)')
def info(x): return strict(x,1.0,.5),strict(x,1.0,.15),re.sub('[^a-z]','',quick(x,40000,20480)[0].lower())
def wav(p,e):
    x,_=sf.read(p,dtype='float32'); x=x/(np.abs(x).max()+1e-6)*.3; x=np.concatenate([np.zeros(8000,'f'),x,np.zeros(8000,'f')]); return x[max(0,int(e)-40000):int(e)]
NN=[wav(p,e) for p,k,e in (l.split('\t') for l in open('fb_0.tsv'))]
body=open('fa4.py').read().split("UR='/home")[1].split("def go(")[0]; exec("UR='/home"+body)
QP=[]
def talk(a,i):
    b,_=sf.read(T[i],dtype='float32'); b=b/(np.abs(b).max()+1e-6)*.3; return np.concatenate([b[-32000:],np.zeros(4000,'f'),a*.4,np.zeros(12000,'f')]).astype('f')
for f in(lambda a,i:W.mix(a,.4),talk):
    for i,(n,a) in enumerate(Q):
        x=f(a,i); h=[e for _,e in which(x)]
        if h: QP.append(x[max(0,h[-1]-40000):h[-1]])
S={'true known':[x for _,x in P],'true new':QP,'false known':[x for _,x in N],'false new':NN}
I={k:[info(x) for x in v] for k,v in S.items()}
R={'strict or text':lambda a,b,z:a or (z and G2.search(z[-18:])),'+blank if loose':lambda a,b,z:a or (z and G2.search(z[-18:])) or (not z and b),'+blank':lambda a,b,z:a or not z or G2.search(z[-18:]),'text or loose':lambda a,b,z:b or (z and G2.search(z[-18:]))}
for n,f in R.items(): print(n,{k:'%d/%d'%(sum(bool(f(*i)) for i in v),len(v)) for k,v in I.items()})
print([i for i in I['true new'] if not R['strict or text'](*i)]); print(I['false new'])
