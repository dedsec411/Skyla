# Urdu ear training

1. `text.py` writes commands, `tts.py` speaks them, `cv.py` picks Common Voice Urdu clips, `label.py` and `relabel.py` label them.
2. `train.py init=base.pt out=new.pt hours=2 lr=2.5e-5` trains. `err.py new.pt show` scores it on voices kept out of training.
3. `slim.py` splits the slow second convolution into two small ones (rank 64). `export.py slim.pt model.int8.onnx`, then `split -b 48000000 -d -a 2 model.int8.onnx ear/model.part`.

Paths point at the original workspace. Audio and checkpoints are not included.
