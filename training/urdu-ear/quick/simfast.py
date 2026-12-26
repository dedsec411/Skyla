import sys,numpy as np,soundfile as sf,sherpa_onnx as s,time
A='/home/claude/gpt140/app/src/main/assets/models/'
R=s.OfflineRecognizer.from_nemo_ctc(model=sys.argv[1],tokens=A+'urdu/tokens.txt',num_threads=1)
c=s.VadModelConfig(); c.silero_vad.model=A+'vad/silero_vad.onnx'; c.silero_vad.threshold=.5; c.silero_vad.min_silence_duration=.25; c.silero_vad.min_speech_duration=.1; c.silero_vad.window_size=512; c.sample_rate=16000
out=open('/tmp/sim.tsv','w')
for l in open('/home/claude/best/me/takes.tsv'):
    f,_,lab=l.rstrip('\n').split('\t')[:3]; x,_=sf.read('/home/claude/best/'+f,dtype='float32'); e=np.abs(x); w=np.convolve(e,np.ones(400)/400,'same'); on=np.nonzero(w>w.max()*.12)[0]; true=on[-1]/16000
    x=np.concatenate([x[:on[-1]+1200],np.zeros(16000*2,'f')+np.random.RandomState(1).normal(0,.0015,32000).astype('f')]); x=np.concatenate([np.zeros(8000,'f'),x]); true+=.5
    V=s.VoiceActivityDetector(c,buffer_size_in_seconds=30); hush=0; voiced=0; quick=0; loud=0; seen=False; buf=np.zeros(0,'f'); nf=.003
    for i in range(0,len(x)-800,800):
        k=x[i:i+800]; r=float(np.sqrt((k**2).mean())); buf=np.concatenate([buf,k]); sp=False
        while len(buf)>=512: V.accept_waveform(buf[:512]); buf=buf[512:]; sp|=V.is_speech_detected()
        end=not V.empty()
        while not V.empty(): V.pop()
        if sp or end: loud=max(loud,r); seen=True
        if r<max(.006,nf*3,loud*.16): hush+=50
        else: hush=0; voiced=i+800
        if seen and voiced>quick and (hush>=100 or end):
            quick=voiced; clip=x[max(0,4000):i+800]; t0=time.time(); q=R.create_stream(); q.accept_waveform(16000,np.concatenate([clip,np.zeros(3200,'f')])); R.decode_stream(q); out.write('\t'.join([lab,q.result.text.strip(),f'{(i+800)/16000-true:.2f}',f'{(time.time()-t0)*1000:.0f}',f])+'\n')
        if end and hush>600: break
    out.write('\t'.join([lab,'#END','0','0',f])+'\n')
out.close()
