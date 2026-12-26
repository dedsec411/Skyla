import sys; part=int(sys.argv[1]); WANT=float(sys.argv[2]); sys.argv=['x','work=0']
exec(open('tiny.py').read().split("if __name__=='__main__':")[0])
import onnxruntime as ort,threading,queue
class Q:
    def __init__(s): s.q=queue.Queue(4)
    def put(s,x): s.q.put(x)
o=ort.SessionOptions(); o.intra_op_num_threads=1; o.inter_op_num_threads=1; S=ort.InferenceSession('m/r64.int8.onnx',o); q=Q(); threading.Thread(target=worker,args=(100+part,q),daemon=True).start()
out=[]; t0=time.time(); sec=0; acc=[0,0]
while sec<WANT:
    Z,xl,y,yl=q.q.get()
    for i in range(len(Z)):
        n=int(xl[i]); x=Z[i,:n].numpy(); lp=S.run(None,{'audio_signal':x.T[None].astype('f'),'length':np.array([n])})[0][0]; k=min(3,lp.shape[1]); ix=np.argsort(-lp,1)[:,:4]; out.append((x.astype('float16'),ix.astype('int16'),np.take_along_axis(lp,ix,1).astype('float16'))); sec+=n/100
    if len(out)%200<len(Z): print(part,len(out),f'{sec:.0f}s audio in {time.time()-t0:.0f}s',flush=True)
torch.save(out,f'm/teach{part}.pt'); print('saved',part,len(out))
