from fa2 import *
G=re.compile(r'(s?[ckgqt]+h?(?:ay?e?|ai|y|uy|ye|ey|ei|au|ia|aeo|aiy)l+h?(?:a|o|u|er|$)|s[ckgt][aiyeu]*$|skyl)')
def like(t):
    t=re.sub('[^a-z]','',t.lower()); return t=='' or bool(G.search(t[-18:]))
def quick(x,n,tail):
    q=R.create_stream(); q.accept_waveform(16000,x[-n:]); q.accept_waveform(16000,np.zeros(tail,'f')); c=0
    while R.is_ready(q): R.decode_stream(q); c+=1
    return R.get_result(q),c
def strict(x,score,th):
    q=K2[(score,th)].create_stream('▁S K Y LA :%g #%g @S/▁S K Y ▁LA :%g #%g @T/▁S K Y LO :%g #%g @U'%(score,th,score,th,score,th)); q.accept_waveform(16000,np.concatenate([np.zeros(3200,'f'),x[-28800:],np.zeros(6400,'f')])); h=0
    while K.is_ready(q):
        K.decode_stream(q)
        if K.get_result(q): h=1; K.reset_stream(q)
    return h
P=[];N=[]
for l in open('fa_0.tsv').readlines()+open('fa_1.tsv').readlines():
    p,k,e=l.split('\t'); x,_=sf.read(p,dtype='float32'); x=x/(np.abs(x).max()+1e-6)*.3; x=np.concatenate([np.zeros(8000,'f'),x,np.zeros(8000,'f')]); N.append((k,x[max(0,int(e)-40000):int(e)]))
for c in W.C:
    a=sf.read(c[0],dtype='float32')[0]
    for pk in(.5,.13):
        x=W.mix(a,pk); h=which(x)
        if h: P.append((h[0][0],x[max(0,h[0][1]-40000):h[0][1]]))
if __name__=='__main__':
    import collections
    print(len(P),len(N))
    for n,tail in((40000,20480),(35200,8000),(35200,7900),(28800,14300),(25600,17500),(22400,20700)):
        t=time.time(); a=[quick(x,n,tail) for _,x in P]; dt=(time.time()-t)/len(P); b=[quick(x,n,tail) for _,x in N]
        print(n/16000,tail/16000,'chunks',collections.Counter(c for _,c in a),'kept true %d/%d'%(sum(like(z) for z,_ in a),len(P)),'false left %d/%d'%(sum(like(z) for z,_ in b),len(N)),'%.0f ms'%(dt*1000)); print('   lost',[z for z,_ in a if not like(z)][:12],'  left',[z for z,_ in b if like(z)])
    K2=collections.defaultdict(lambda:K)
    for sc in(1.0,1.3,1.5):
        for th in(.15,.25,.35,.5): print('strict',sc,th,'true',sum(strict(x,sc,th) for _,x in P),'false',sum(strict(x,sc,th) for _,x in N))
