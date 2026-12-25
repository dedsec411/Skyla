import onnx,numpy as np,sys
from onnx import numpy_helper as H,helper,TensorProto as T
m=onnx.load(sys.argv[1]); g=m.graph; keep=[]; cast=[]; n=0
for i in g.initializer:
    if i.data_type==T.FLOAT:
        a=H.to_array(i)
        if a.size>=256 and np.abs(a).max()<6e4:
            keep.append(H.from_array(a.astype(np.float16),i.name+'_h')); cast.append(helper.make_node('Cast',[i.name+'_h'],[i.name],name='half_'+str(n),to=T.FLOAT)); n+=1; continue
    keep.append(i)
nodes=cast+list(g.node); del g.initializer[:]; g.initializer.extend(keep); del g.node[:]; g.node.extend(nodes)
onnx.save(m,sys.argv[2]); print(n,'tensors halved')
