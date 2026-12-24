import sys,sherpa_onnx,soundfile as sf,numpy as np,ev
R=sherpa_onnx.OfflineRecognizer.from_nemo_ctc(model=sys.argv[1],tokens='m/hi_tokens.txt',num_threads=1)
with open(sys.argv[2],'w') as o:
    for t,L in ev.sets().items():
        for i,(f,s,lab) in enumerate(L):
            a,_=sf.read(f,dtype='float32'); x=np.concatenate([np.zeros(3200,'f'),ev.noisy(a,i),np.zeros(8000,'f')]); q=R.create_stream(); q.accept_waveform(16000,x); R.decode_stream(q); o.write(f'{t}\t{s}\t{q.result.text}\n')
