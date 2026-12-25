import re,sys,collections; sys.path.insert(0,'/home/claude/best')
from ph import E
B='/home/claude/best/'
C=collections.defaultdict(collections.Counter)
for l in open(B+'d2u.tsv'):
    d,u,k,n=l.rstrip('\n').split('\t'); C[u][d]+=int(k)
D={u:c.most_common(1)[0][0] for u,c in C.items()}
for f in('lex.txt','names.txt'):
    for l in open(B+f):
        w=l.split(); 
        if len(w)>2: D[w[2]]=w[1]
need=set()
for l in open(B+'hand.txt'):
    w=l.split()
    if len(w)==2: need.add((w[1],w[0]))
app=open('/home/claude/gpt140/app/src/main/assets/roman_urdu.tsv').read().split('\n'); 
exact={l.split('\t')[1] for l in app if l.startswith('=')}
if __name__=='__main__':
    m=sorted(x for x in need if x[0] not in D); print(len(D),len(need),len(m)); print(' '.join(f'{a}:{b}' for a,b in m)); print(len([x for x in exact if x not in D and x not in {a for a,b in m}]),' '.join(x for x in exact if x not in D and x not in {a for a,b in m})[:3000])
