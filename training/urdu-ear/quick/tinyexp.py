import sys; from cf import *; import onnx,os
from onnxruntime.quantization import quantize_dynamic,QuantType
class W(nn.Module):
    def __init__(s,m): super().__init__(); s.m=m
    def forward(s,x,l): y,_=s.m(x.transpose(1,2)); return y+0*l.float().sum()
src,dst=sys.argv[1:3]; m=Conf(d=144,n=6,rank=32); m.load_state_dict(torch.load(src,weights_only=True)); m.eval()
torch.onnx.export(W(m),(torch.randn(1,80,331),torch.tensor([331])),dst+'.fp32.onnx',input_names=['audio_signal','length'],output_names=['logprobs'],dynamic_axes={'audio_signal':{0:'B',2:'T'},'length':{0:'B'},'logprobs':{0:'B',1:'N'}},opset_version=17,dynamo=False)
quantize_dynamic(dst+'.fp32.onnx',dst,weight_type=QuantType.QInt8,op_types_to_quantize=['MatMul'],per_channel=False)
for f in (dst,dst+'.fp32.onnx'):
    g=onnx.load(f); del g.metadata_props[:]
    for k,v in dict(vocab_size='257',normalize_type='per_feature',subsampling_factor='4',model_type='EncDecCTCModelBPE',version='1',model_author='Skyla',comment='Quick Roman Urdu commands').items(): p=g.metadata_props.add(); p.key=k; p.value=v
    onnx.save(g,f); print(f,os.path.getsize(f)/1e6,'MB')
