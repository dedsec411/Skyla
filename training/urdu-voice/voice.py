import sys; sys.path.insert(0,'/home/claude/vox/lib')
import torch,onnx,onnx.numpy_helper as nh,json,re
from vt.models import SynthesizerTrn
from vt import modules
AEG='/home/claude/best/v/aegis/ur_PK-aegis_female-medium.onnx'; CFG=json.load(open(AEG+'.json')); PM=CFG['phoneme_id_map']
def net(): return SynthesizerTrn(256,513,32,192,192,768,2,6,3,.1,'2',(3,5,7),((1,2),(2,6),(3,12)),(8,8,4),256,(16,16,8),use_sdp=True)
def aegis():
    m=net(); m.dec.remove_weight_norm()
    for f in m.flow.flows:
        if hasattr(f,'enc'): f.enc.remove_weight_norm()
    g=onnx.load(AEG).graph; T={i.name:torch.from_numpy(nh.to_array(i).copy()) for i in g.initializer}; sd=m.state_dict(); got={}
    for n in g.node:
        if n.op_type in('Conv','ConvTranspose'):
            p=re.sub(r'^/|/Conv(Transpose)?$','',n.name).replace('/','.'); 
            p=re.sub(r'(^|\.)(flows|resblocks|ups|convs)\.(\2)\.(\d+)',r'\1\2.\4',p)
            for k,i in(('weight',1),('bias',2)):
                if len(n.input)>i and n.input[i] in T and p+'.'+k in sd: got[p+'.'+k]=T[n.input[i]]
    for k in sd:
        if k in T: got[k]=T[k]
    got['dp.flows.0.logs']=-T['onnx::Exp_9030'].reshape(2,1)
    bad=[k for k in sd if not k.startswith('enc_q') and 'post_' not in k and (k not in got or got[k].shape!=sd[k].shape)]
    f=torch.load('/home/claude/vox/fasih_g.pt'); 
    for k in sd:
        if k in bad or k.startswith('enc_q') or 'post_' in k:
            if 'model_g.'+k in f: got[k]=f['model_g.'+k]
    print('missing from file:',bad); m.load_state_dict({k:got.get(k,sd[k]) for k in sd}); return m.eval()
def ids(ph):
    r=[1]+[0]
    for c in ph:
        if c in PM: r+=PM[c]+[0]
    return r+[2]
