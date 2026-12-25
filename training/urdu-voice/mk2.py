import re,shutil,os,ctypes; from mk import *
PAIR=[('k#','x','کھ','خ'),('g','Q','گ','غ'),('k','q','ک','ق'),('J','z','ج','زذضظ'),('p#','f','پھ','ف')]
def toks(p): return re.findall(r"[a-zA-Z@?*][#.:]*2?|~|['\,;]+|.",p)
def fix(u,p):
    t=toks(p); v=u.replace('کھ','A').replace('گھ','B').replace('جھ','C').replace('پھ','D')
    for a,b,x,y in PAIR:
        X={'کھ':'A','پھ':'D'}.get(x,x)
        want=[b if c in y else a for c in v if c==X or c in y]
        at=[i for i,k in enumerate(t) if k in(a,b)]
        if want and len(at)==len(want):
            for i,w in zip(at,want): t[i]=w
        elif want and set(want)=={b}:
            for i in at: t[i]=b
        if a=='k#' and not at and want:
            at=[i for i,k in enumerate(t) if k=='k']; 
            if len(at)==len(want): 
                for i,w in zip(at,want): t[i]=w
    p=''.join(t); p=re.sub(r'r(?!\.)','R',p).replace('*','R'); p=re.sub(r",?@2(?=H)","'V",p); p=re.sub(r"e:H@(?=['\,]?[bcdfgjklmnpqRstvxzJSZQTDG])","EH",p)
    p=p.replace('*',''); 
    if p.count("'")>1: i=p.rindex("'"); p=p[:i].replace("'",",")+p[i:]
    return p
LEX={u:(p if u in MAN else fix(u,p)) for u,p in out.items()}; LEX={u:re.sub(r'r(?!\.)','R',p) for u,p in LEX.items()}
CL={}
for k,v in {'ب':'b','پ':'p','ت':'t','ط':'t','ٹ':'t','ث':'s','س':'s','ص':'s','ج':'J','چ':'c','خ':'x','د':'d','ڈ':'d','ذ':'z','ز':'z','ض':'z','ظ':'z','ژ':'Z','ر':'r','ڑ':'r','ش':'S','غ':'Q','ف':'f','ق':'q','ک':'k','گ':'g','ل':'l','م':'m'}.items(): CL[k]=v
def sk_u(u):
    o=[CL[c] for c in u if c in CL]; return [c for i,c in enumerate(o) if i==0 or o[i-1]!=c]
def sk_p(p):
    o=[]
    for c in re.sub(r"[^a-zA-Z]","",p):
        c={'R':'r','T':'t','D':'d'}.get(c,c)
        if c in 'bptscxdzZrSQfqkglmJ': o.append(c)
    return [c for i,c in enumerate(o) if i==0 or o[i-1]!=c]
bad=[u for u,p in LEX.items() if sk_u(u)!=sk_p(p) and u not in MAN]
SOFT='کا کی کے کو ہے ہیں ہوں میں نے سے پر تو ہی یہ وہ نہ کہ اور تک جو گا گی گے تھا تھی تھے کر دو ہو اس ان اُس اِس اُن اِن آپ تم ہم مجھے رہا رہی رہے'.split()
for u in bad: del LEX[u]
LEX.update({'گا':"ga:",'گی':"gi:",'گے':"ge:",'کا':"ka:",'کی':"ki:",'کے':"ke:",'کو':"ko:",'ہے':"HE",'ہیں':"HE~",'ہوں':"Hu~:",'میں':"mE~",'نے':"ne:",'سے':"se:",'پر':"pVR",'تو':"to:",'اور':"OR",'تک':"tVk",'جو':"Jo:"})
LEX.update({'موقع':"m'Oka:",'غسل':"Q'Usl",'کروں':"kVR'u~:",'سنبھال':"s@mb#'a:l",'سنبھالتی':"s@mb#'a:lti:",'سنائیں':"sUn'a:e~:",'اپ':"'Vp",'پلے':"pl'e:",'مصروف':"mVsR'u:f",'ٹیلز':"t.'e:lz",'سنوں':"sUn'u~:",'بولوں':"b'o:lu~:",'چلیں':"c'Vle~:",'کس':"kIs"})
for u in SOFT:
    if u in LEX: LEX[u]=LEX[u].replace("'",'').replace(',','')
TAIL=[u for u,p in LEX.items() if u not in MAN and (re.search(r"[bcdfgjklmnpqRstvxzJSZQTDGH][#.:]*2?['\\,]?(@2?-?|V)$",p) and u[-1] not in 'ہہاھعےیىوأآ' or re.search(r"e:$",p) and u[-1] not in 'ےۓیہئءۂعحۃ')]
for u in TAIL: LEX[u]=re.sub(r"['\\,]?(@2?-?|V|e:)$",'',LEX[u])
BACK=[l.strip() for l in open('/home/claude/vox/back.txt')] if os.path.exists('/home/claude/vox/back.txt') else []
for u in BACK: LEX.pop(u,None)
def build(dst='data_new'):
    os.makedirs('ds',exist_ok=True)
    for f in('ur_list','ur_rules','ur_emoji'): shutil.copy('es2/dictsource/'+f,'ds/')
    open('ds/ur_extra','w').write('// Skyla\n'+'\n'.join(f'{u}\t{p}'+('\t$u' if u in SOFT else '') for u,p in LEX.items())+'\n')
    L=ctypes.CDLL('/home/claude/vox/es2/bd/src/libespeak-ng/libespeak-ng.so'); L.espeak_Initialize(2,0,os.path.abspath(dst).encode(),0); L.espeak_SetVoiceByName(b'ur')
    c=ctypes.c_void_p(); print('compile',hex(L.espeak_ng_CompileDictionary(b'/home/claude/vox/ds/',b'ur',None,0,ctypes.byref(c))&0xffffffff),os.path.getsize(dst+'/ur_dict'))
if __name__=='__main__': print('tails',len(TAIL),TAIL[:40],'back',len(BACK)); print(len(LEX),'dropped',len(bad),bad[:60]); build()
