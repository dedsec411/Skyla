from fa import *
import wake as W
R=s.OnlineRecognizer.from_transducer(tokens=A+'asr/tokens.txt',encoder=A+'asr/encoder.onnx',decoder=A+'asr/decoder.onnx',joiner=A+'asr/joiner.onnx',num_threads=2,decoding_method='greedy_search',model_type='zipformer2') 
def text(x):
    q=R.create_stream(); q.accept_waveform(16000,x); q.accept_waveform(16000,np.zeros(20480,'f')); 
    while R.is_ready(q): R.decode_stream(q)
    return R.get_result(q)
if __name__=='__main__':
    o=open('fa_txt.tsv','w')
    for l in open('fa_0.tsv').readlines()+open('fa_1.tsv').readlines():
        p,k,e=l.split('\t'); x,_=sf.read(p,dtype='float32'); x=x/(np.abs(x).max()+1e-6)*.3; x=np.concatenate([np.zeros(8000,'f'),x,np.zeros(8000,'f')]); e=int(e)
        print('FALSE',k,'|',text(x[max(0,e-40000):e]),'|',text(x[max(0,e-22400):e]))
    miss=0
    for c in W.C:
        a=sf.read(c[0],dtype='float32')[0]
        for pk in(.5,.13):
            x=W.mix(a,pk); h=which(x)
            if not h: miss+=1; continue
            k,e=h[0]; print('TRUE',c[1],k,'|',text(x[max(0,e-40000):e]),'|',text(x[max(0,e-22400):e]))
    print('missed',miss)
