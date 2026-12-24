import sys; from cf import *; import onnx,os
from onnxruntime.quantization import quantize_dynamic,QuantType
class W(nn.Module):
    def __init__(s,m): super().__init__(); s.m=m
    def forward(s,x,l): y,_=s.m(x.transpose(1,2)); return y+0*l.float().sum()
def go(src,dst,keep=None):
    m=Conf(rank=64); m.load_state_dict(torch.load(src,weights_only=True)); m.eval()
    if keep: m.layers=nn.ModuleList([m.layers[i] for i in keep])
    torch.onnx.export(W(m),(torch.randn(1,80,331),torch.tensor([331])),dst+'.fp32.onnx',input_names=['audio_signal','length'],output_names=['logprobs'],dynamic_axes={'audio_signal':{0:'B',2:'T'},'length':{0:'B'},'logprobs':{0:'B',1:'N'}},opset_version=17,dynamo=False)
    quantize_dynamic(dst+'.fp32.onnx',dst,weight_type=QuantType.QInt8,op_types_to_quantize=['MatMul'],per_channel=False)
    g=onnx.load(dst); del g.metadata_props[:]
    for k,v in dict(vocab_size='257',normalize_type='per_feature',subsampling_factor='4',model_type='EncDecCTCModelBPE',version='1',model_author='AI4Bharat, fine-tuned for Skyla',url='https://huggingface.co/ai4bharat/indicconformer_stt_hi_hybrid_ctc_rnnt_large',comment='Roman Urdu commands').items():
        p=g.metadata_props.add(); p.key=k; p.value=v
    onnx.save(g,dst); print(dst,os.path.getsize(dst)//10**6,'MB')
if __name__=='__main__': go(sys.argv[1],sys.argv[2])
