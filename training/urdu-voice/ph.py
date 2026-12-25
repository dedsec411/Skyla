import ctypes,unicodedata,re,sys,os
class E:
    def __init__(s,data,lib='/home/claude/vox/es2/bd/src/libespeak-ng/libespeak-ng.so'):
        s.L=ctypes.CDLL(lib); r=s.L.espeak_Initialize(2,0,os.path.abspath(data).encode(),0); assert r>0,r
        s.L.espeak_TextToPhonemesWithTerminator.restype=ctypes.c_char_p; s.L.espeak_TextToPhonemes.restype=ctypes.c_char_p; s.v=None
    def voice(s,v):
        if s.v!=v: assert s.L.espeak_SetVoiceByName(v.encode())==0; s.v=v
    def ascii(s,w,v):
        s.voice(v); b=ctypes.c_char_p(w.encode()); p=ctypes.pointer(b); o=[]
        while p.contents.value is not None: o.append(s.L.espeak_TextToPhonemes(ctypes.byref(b),1,0).decode())
        return ' '.join(o)
    def ipa(s,t,v='ur'):
        s.voice(v); b=ctypes.c_char_p(t.encode()); o=[]; term=ctypes.c_int(0)
        while b.value is not None:
            x=s.L.espeak_TextToPhonemesWithTerminator(ctypes.byref(b),1,2,ctypes.byref(term)).decode(); k=term.value&0xFFFFF
            x=re.sub(r'\([^)]*\)','',unicodedata.normalize('NFD',x))
            pu={0x28000|0x000:'.',}.get(k)
            t0=term.value&0x000FFFFF
            P={('period'):'.'}
            typ=t0&0xF0000; intn=t0&0x7000
            c='?' if intn==0x2000 and typ==0x80000 else '!' if intn==0x3000 and typ==0x80000 else '.' if typ==0x80000 else ', ' if (t0&0xFFF)==0x014 or intn==0x1000 and (t0&0xfff)<0x1e else ': ' if intn==0 and (t0&0xfff)==0x1e else '; ' if intn==0x1000 else ''
            o.append(x+c+(' ' if typ==0x80000 and b.value else ''))
        return ''.join(o).strip()
