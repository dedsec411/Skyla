import json,re,numpy as np,collections
from sklearn.feature_extraction.text import CountVectorizer
from sklearn.linear_model import LogisticRegression
D=[("ph","f"),("sh","S"),("ch","C"),("kh","k"),("gh","g"),("th","t"),("ck","k"),("qu","kw"),("q","k"),("x","ks")]
def sounds(r):
    s=re.sub('[^a-z0-9]','',r.lower())
    for a,b in D: s=s.replace(a,b)
    o=''
    for i,c in enumerate(s):
        if c=='c': c='s' if i+1<len(s) and s[i+1] in 'eiy' else 'k'
        if not o or o[-1]!=c: o+=c
    return o
R=[json.loads(l) for f in 'abcd' for l in open(f'/home/claude/tr/{f}.jsonl')]
R=[r for r in R if len(sounds(r[5]))>=3]
eng=[l.strip() for l in open('/home/claude/ur/en.txt') if l.strip()]+sorted(set(l.rstrip('\n').split('\t')[-1] for l in open('/home/claude/acc/t.tsv')))
eng=[e for e in eng if len(sounds(e))>=3]
def model(X,y,C=6): 
    v=CountVectorizer(analyzer='char',ngram_range=(1,4),min_df=2,binary=True,lowercase=False); F=v.fit_transform(['^'+x+'$' for x in X])
    return v,LogisticRegression(C=C,max_iter=600).fit(F,y)
if __name__=='__main__':
    N=[json.loads(l) for f in 'cd' for l in open(f'/home/claude/tr/{f}.jsonl')]
    key=lambda r:(r[0],r[2],)
    V=sorted(set(r[1] for r in R)); print(len(R))
    newnone={json.dumps(r) for r in N if r[0]=='none'}
    for hold in (V if len(__import__('sys').argv)<2 else []):
        tr=[r for r in R if r[1]!=hold and not (json.dumps(r) in newnone and r[2]%2)]; te=[r for r in R if r[1]==hold]
        v,m=model([sounds(r[5]) for r in tr]+[sounds(e) for e in eng[::2]],[r[0] for r in tr]+['none']*len(eng[::2]))
        P=m.predict_proba(v.transform(['^'+sounds(r[5])+'$' for r in te])); cl=m.classes_; line=[hold[:12]]
        for th in (.35,.5,.65):
            ok=bad=n=nb=nn=sb=sn=0
            for r,p in zip(te,P):
                k=p.argmax(); c=cl[k] if p[k]>=th else 'none'; act=c not in('none','slot')
                if r[0]=='none':
                    if json.dumps(r) in newnone and r[2]%2: nn+=1; nb+=act
                elif r[0]=='slot': sn+=1; sb+=act
                else: n+=1; ok+= c==r[0]; bad+= act and c!=r[0]
            line.append(f'| {th} right {ok/n:.0%} wrong {bad/n:.0%} unseen-chat {nb}/{nn} names-hijacked {sb}/{sn}')
        print(*line)
    import sys; H=sys.argv[1] if len(sys.argv)>1 else None; OUT='/home/claude/tr/'+('hold_'+H if H else 'heard')+'.bin'
    if H: R=[r for r in R if r[1]!=H]
    v,m=model([sounds(r[5]) for r in R]+[sounds(e) for e in eng],[r[0] for r in R]+['none']*len(eng))
    W=m.coef_; keep=np.abs(W).max(0)>0.12; import struct
    voc=sorted(v.vocabulary_,key=v.vocabulary_.get); voc=[g for g,k in zip(voc,keep) if k]; W=W[:,keep]; sc=np.abs(W).max()/127; Q=np.round(W/sc).astype(np.int8)
    with open(OUT,'wb') as f:
        head=('\t'.join(m.classes_)+'\n'+'\t'.join(voc)+'\n').encode(); f.write(struct.pack('>if',len(head),float(sc))); f.write(head); f.write(m.intercept_.astype('>f4').tobytes()); f.write(Q.tobytes())
    X=v.transform(['^'+sounds(r[5])+'$' for r in R[:400]]).toarray()[:,keep]; a=(X@(Q*sc).T+m.intercept_).argmax(1); print('quantised agrees',np.mean(m.classes_[a]==m.predict(v.transform(['^'+sounds(r[5])+'$' for r in R[:400]]))))
    print('classes',len(m.classes_),'grams',len(voc)); json.dump([[r[5],m.classes_[k],float(p[k])] for r,p in zip(R[:60],m.predict_proba(v.transform(['^'+sounds(r[5])+'$' for r in R[:60]]))) for k in [p.argmax()]],open('/home/claude/tr/check.json','w'))
    if not H:
        with open('/home/claude/tr/all.tsv','w') as f:
            for r in R: f.write('\t'.join([r[0],r[1],r[5]])+'\n')
