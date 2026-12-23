"""Score Skyla step markers without copying private log lines into the report."""
import argparse
from collections import Counter
from pathlib import Path
import re
from statistics import median

STEP = re.compile(r"STEP\s*\|\s*(\d+)\s*\|\s*(\w+)\s*\|\s*(.*?)\s*\|\s*expect=(.*)")
EVENT = re.compile(r"\bSkyla\s*:\s*([A-Z_]+)\s*\|\s*(.*)")

def score(kind, arg, expected, events, complete):
    if not complete:
        return "INCOMPLETE"
    if any(t == "UI_NOT_FOUND" or (t == "STEP" and v.startswith("UI_NOT_FOUND")) for t,v in events):
        return "FAIL"
    if not expected:
        return "UNSCORED"
    if kind in ("AUDIO", "LISTENAUDIO", "AUDIO2"):
        for name in arg.split(","):
            if not any(t == "TEST" and "injected" in v and name in v for t,v in events):
                return "INCOMPLETE"
    if expected == "NO_WAKE":
        return "FAIL" if any(t == "WAKE" for t,_ in events) else "PASS"
    if expected.startswith("AGENT:") and any(t == "AGENT" and re.search(
            r"HttpError|HTTP [45]\d\d|rate limit|free limit|couldn't|busy right now", v, re.I)
            for t,v in events):
        return "FAIL"
    for part in expected.split("~"):
        tag, sep, pattern = part.partition(":")
        if not sep:
            tag, pattern = ("STATE","") if part == "STATE" else ("CMD",part)
        if not any(t == tag and re.search(pattern, v, re.I) for t,v in events):
            return "FAIL"
    return "REVIEW" if expected.startswith("AGENT:") else "PASS"

def analyze(folder):
    data = (folder / "logcat.txt").read_bytes()
    lines = data.decode("utf-16" if data.startswith((b"\xff\xfe", b"\xfe\xff")) else "utf-8-sig",
                        errors="replace").splitlines()
    steps, actions, voices = [], [], []
    crash = False
    for line in lines:
        if "FATAL EXCEPTION" in line or "Fatal signal" in line:
            crash = True
        match = EVENT.search(line)
        if not match:
            continue
        tag, value = match.groups()
        marker = STEP.fullmatch(tag + " | " + value)
        if marker:
            steps.append((*marker.groups(), []))
        elif steps:
            steps[-1][-1].append((tag, value))
            if tag == "TIMING":
                ms = re.search(r"(\d+) ms", value)
                if ms and "understood and acted" in value:
                    actions.append(int(ms[1]))
                if ms and "voice started" in value:
                    voices.append(int(ms[1]))
    done = (folder / "done.txt").is_file()
    counts = Counter()
    report = []
    for i,(number,kind,arg,expected,events) in enumerate(steps):
        state = score(kind,arg,expected.strip(),events,done or i+1 < len(steps))
        counts[state] += 1
        if state != "UNSCORED":
            report.append(f"{number:>4}  {kind:<12} {state}")
    report.extend([f"Summary {dict(counts)}", f"Run completion marker {done}",
                   f"Fatal log entry in captured stream {crash}"])
    for label, samples in [("Action", actions), ("Voice",voices)]:
        if samples:
            report.append(f"{label} median {median(samples):g} ms over {len(samples)} samples")
    if not steps:
        report.append("No steps found.")
    text = "\n".join(report) + "\n"
    (folder / "summary.txt").write_text(text, encoding="utf8")
    print(text)
    return int(not done or crash or not counts["PASS"] or counts["FAIL"] > 0 or
               counts["INCOMPLETE"] > 0 or counts["REVIEW"] > 0)

if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    raise SystemExit(analyze(parser.parse_args().folder))
