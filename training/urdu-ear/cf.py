import torch,torch.nn as nn,torch.nn.functional as F,math,numpy as np,unicodedata
import kaldi_native_fbank as knf
class FF(nn.Module):
    def __init__(s,d): super().__init__(); s.linear1=nn.Linear(d,4*d); s.linear2=nn.Linear(4*d,d)
    def forward(s,x,p): return F.dropout(s.linear2(F.dropout(F.silu(s.linear1(x)),p,s.training)),p,s.training)
class Att(nn.Module):
    def __init__(s,d,h=8):
        super().__init__(); s.h=h; s.k=d//h
        for n in 'qkv': setattr(s,'linear_'+n,nn.Linear(d,d))
        s.linear_out=nn.Linear(d,d); s.linear_pos=nn.Linear(d,d,bias=False); s.pos_bias_u=nn.Parameter(torch.zeros(h,s.k)); s.pos_bias_v=nn.Parameter(torch.zeros(h,s.k))
    def forward(s,x,pe,mask,p):
        B,T,D=x.shape; v=lambda l,y:l(y).view(y.shape[0],-1,s.h,s.k).transpose(1,2)
        q,k,w=v(s.linear_q,x),v(s.linear_k,x),v(s.linear_v,x); P=v(s.linear_pos,pe)
        a=torch.matmul(q+s.pos_bias_u[:,None],k.transpose(-2,-1)); b=torch.matmul(q+s.pos_bias_v[:,None],P.transpose(-2,-1))
        L=2*T-1; b=F.pad(b,(1,0)).view(B,s.h,L+1,T)[:,:,1:].view(B,s.h,T,L)[...,:T]
        a=(a+b)/math.sqrt(s.k)
        if mask is not None: a=a.masked_fill(mask[:,None,None],-1e4); a=torch.softmax(a.float(),-1).masked_fill(mask[:,None,None],0.0).to(w.dtype)
        else: a=torch.softmax(a,-1)
        return F.dropout(s.linear_out(torch.matmul(F.dropout(a,p,s.training),w).transpose(1,2).reshape(B,T,D)),p,s.training)
class Cv(nn.Module):
    def __init__(s,d): super().__init__(); s.pointwise_conv1=nn.Conv1d(d,2*d,1); s.depthwise_conv=nn.Conv1d(d,d,31,padding=15,groups=d); s.pointwise_conv2=nn.Conv1d(d,d,1)
    def forward(s,x,mask,p):
        y=F.glu(F.linear(x,s.pointwise_conv1.weight[...,0],s.pointwise_conv1.bias),-1).transpose(1,2)
        if mask is not None: y=y.masked_fill(mask[:,None],0.0)
        y=F.silu(s.depthwise_conv(y)).transpose(1,2); return F.dropout(F.linear(y,s.pointwise_conv2.weight[...,0],s.pointwise_conv2.bias),p,s.training)
class Layer(nn.Module):
    def __init__(s,d):
        super().__init__(); s.norm_feed_forward1=nn.LayerNorm(d); s.feed_forward1=FF(d); s.norm_self_att=nn.LayerNorm(d); s.self_attn=Att(d); s.norm_conv=nn.LayerNorm(d); s.conv=Cv(d); s.norm_feed_forward2=nn.LayerNorm(d); s.feed_forward2=FF(d); s.norm_out=nn.LayerNorm(d)
    def forward(s,x,pe,m,p):
        x=x+.5*s.feed_forward1(s.norm_feed_forward1(x),p); x=x+s.self_attn(s.norm_self_att(x),pe,m,p); x=x+s.conv(s.norm_conv(x),m,p); x=x+.5*s.feed_forward2(s.norm_feed_forward2(x),p); return s.norm_out(x)
class Conf(nn.Module):
    def __init__(s,d=512,n=17,voc=257,rank=0):
        super().__init__(); s.c0=nn.Conv2d(1,d,3,2,1); s.c2=nn.Conv2d(d,d,3,2,1) if not rank else None; s.c2a=nn.Conv2d(d,rank,3,2,1,bias=False) if rank else None; s.c2b=nn.Conv2d(rank,d,1) if rank else None; s.out=nn.Linear(d*20,d); s.layers=nn.ModuleList([Layer(d) for _ in range(n)]); s.head=nn.Linear(d,voc); s.d=d; s.p=0.05; s.ld=0.0
        pos=torch.arange(3000-1,-3000,-1.0)[:,None]; dv=torch.exp(torch.arange(0,d,2.0)*-(math.log(10000.0)/d)); pe=torch.zeros(5999,d); pe[:,0::2]=torch.sin(pos*dv); pe[:,1::2]=torch.cos(pos*dv); s.register_buffer('pe',pe,persistent=False)
    def enc(s,x,xl=None):
        x=F.relu(s.c0(x[:,None])); x=F.relu(s.c2(x) if s.c2 is not None else s.c2b(s.c2a(x))); B,C,T,Q=x.shape; x=s.out(x.transpose(1,2).reshape(B,T,C*Q))*math.sqrt(s.d); mask=None
        if xl is not None: xl=torch.div(torch.div(xl+1,2,rounding_mode='floor')+1,2,rounding_mode='floor'); mask=torch.arange(T)[None]>=xl[:,None]
        x=F.dropout(x,s.p,s.training); pe=s.pe[2999-(T-1):2999+T][None]
        for l in s.layers:
            if s.training and s.ld and torch.rand(())<s.ld: continue
            x=l(x,pe,mask,s.p)
        return x,xl
    def forward(s,x,xl=None): e,l=s.enc(x,xl); return F.log_softmax(s.head(e).float(),-1),l
def frombig(path='m/indic_fp32.onnx',blk=6):
    import onnx; from onnx import numpy_helper as nh
    g=onnx.load(path).graph; I={i.name:i for i in g.initializer}; A=lambda n:torch.tensor(nh.to_array(I[n]).copy()); m=Conf(); sd=m.state_dict(); done=set()
    def put(k,v): assert sd[k].shape==v.shape,(k,v.shape,sd[k].shape); sd[k]=v; done.add(k)
    for n in g.node:
        w=[x for x in n.input if x in I]
        if not w: continue
        p=n.name.replace('/encoder/','',1).split('/'); 
        if 'pre_encode' in n.name:
            if 'conv.0' in n.name or 'conv.2' in n.name: c='c0' if 'conv.0' in n.name else 'c2'; put(c+'.weight',A(w[0])); put(c+'.bias',A(w[1]))
            elif n.op_type=='MatMul': put('out.weight',A(w[0]).T)
            elif n.name.endswith('out/Add'): put('out.bias',A(w[0]))
        elif 'layers.' in n.name and n.name.startswith('/encoder'):
            b='.'.join(p[:-1])
            if n.op_type=='LayerNormalization' or n.op_type=='Conv': put(b+'.weight',A(w[0])); put(b+'.bias',A(w[1]))
            elif n.op_type=='MatMul': put(b+'.weight',A(w[0]).T)
            elif n.op_type=='Add': put(b+('.bias' if 'linear' in b else '.pos_bias_v' if n.name.endswith('Add_1') else '.pos_bias_u'),A(w[0]))
        elif n.op_type=='Conv': W=A(w[0]); B=A(w[1]); ix=list(range(blk*256,blk*256+256))+[5632]; print('head',W.shape); put('head.weight',W[ix,:,0]); put('head.bias',B[ix])
    print('unset',set(sd)-done); m.load_state_dict(sd); return m
O=knf.FbankOptions(); O.frame_opts.dither=0; O.frame_opts.samp_freq=16000; O.frame_opts.snip_edges=False; O.frame_opts.remove_dc_offset=False; O.frame_opts.window_type='hann'; O.mel_opts.num_bins=80; O.mel_opts.low_freq=0; O.mel_opts.high_freq=8000; O.mel_opts.is_librosa=True
def fb(a):
    f=knf.OnlineFbank(O); f.accept_waveform(16000,np.asarray(a,'f').tolist()); f.input_finished(); x=np.stack([f.get_frame(i) for i in range(f.num_frames_ready)]); return x
def nz(x): return (x-x.mean(0))/(x.std(0,ddof=1)+1e-5)
TK=[l.rstrip('\n').rsplit(' ',1)[0] for l in open('/home/claude/best/m/hi_tokens.txt')]
RK={t:i for i,t in enumerate(TK)}
def bpe(t):
    t=unicodedata.normalize('NFC',t); o=[]
    for w in t.split():
        s=['▁']+list(w)
        while True:
            b=min(((RK.get(s[i]+s[i+1],10**9),i) for i in range(len(s)-1)),default=(10**9,0))
            if b[0]==10**9: break
            s[b[1]:b[1]+2]=[s[b[1]]+s[b[1]+1]]
        if any(c not in RK for c in s): return None
        o+=[RK[c] for c in s]
    return o
def dec(i): 
    i=[k for k in torch.unique_consecutive(i).tolist() if k!=256]; return ''.join(TK[k] for k in i).replace('▁',' ').strip()
