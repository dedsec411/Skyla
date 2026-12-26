# Quick ear

A 3 million parameter Conformer CTC for fixed commands, with the same tokens as the big ear.

1. `quick/teach.py` lets the big ear label augmented audio. `quick/kd.py` copies it for 16 minutes.
2. `quick/tiny.py init=m/tiny_kd.pt out=m/tiny.pt hours=1.6` trains on Common Voice Urdu (CC0) and commands spoken by the Fasih and Aegis voices (MIT).
3. A focused run on fixed commands (`focus=5 real=.33`), then 16 minutes with `me=.14` on the owner's first takes. Second takes were kept out for testing. His recordings are not in this repository.
4. `quick/tinyexp.py m/tiny.pt model.onnx`, then `quick/tinyhyp.py` and `quick/ZzReflexLab.kt` count what it would have done.

No voice with a non-commercial licence was used for its own training data. The teacher was fine-tuned with some of them, so check that before selling. Paths point at the original workspace.
