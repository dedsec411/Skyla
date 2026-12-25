import glob,sys
m=sys.argv[1]; R=[l.rstrip('\n').split('\t') for f in sorted(glob.glob(f'words_{m}_*.tsv')) for l in open(f)]
o=sum(int(r[1]) for r in R); n=sum(int(r[2]) for r in R); print(m,'old',o,'new',n,'of',4*len(R))
if m=='pick':
    w=[r for r in R if int(r[2])<int(r[1])]; b=[r for r in R if int(r[2])>int(r[1])]
    print('worse',len(w)); print('\n'.join(' '.join(r) for r in sorted(w,key=lambda r:int(r[2])-int(r[1])))); print('better',len(b)); print(' | '.join(' '.join(r) for r in sorted(b,key=lambda r:int(r[1])-int(r[2]))[:40]))
