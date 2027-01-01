import os, re, runpy, sys, traceback

class Safe:
    def __init__(self, f): self.f = f
    def write(self, s): return self.f.write(re.sub(r"\d{6,}:[\w-]{30,}", "***", s))
    def flush(self): self.f.flush()

def run(folder, entry, log):
    sys.stdout = sys.stderr = Safe(open(log, "a", buffering=1, encoding="utf-8"))
    os.chdir(folder)
    sys.path.insert(0, folder)
    print("--- بدأ التشغيل ---")
    try:
        runpy.run_path(entry, run_name="__main__")
    except BaseException:
        traceback.print_exc()
    print("--- انتهى التشغيل ---")
