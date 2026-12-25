# Urdu voice

Base: `mahwizzzz/piper-voice-ur-aegis-female` (MIT).

1. `lexi.py`, `mk.py`, `mk2.py` build the pronunciation dictionary. The result is `ur_extra.txt`, compiled with eSpeak NG's own Urdu rules into `ur_dict`. `back.txt` lists words where the original pronunciation tested better.
2. `j5.py`, `j6.py` test each changed word with a speech recogniser. `j3.py` compares whole sentences.
3. `fp16.py aegis.onnx voice.onnx` halves the file.

Tried and not shipped: `vc.py` moved 1,904 Common Voice Urdu clips (CC0) into her voice with OpenVoice v2, and `trainC.py` taught her rhythm and sounds from them. She scored lower than the original each time.

Paths point at the original workspace. No recordings or checkpoints are included.
