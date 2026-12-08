"""Record CPython 3.10's output for every corpus program (expected/NAME.out and NAME.err).

Usage: python _difftest.py [REGEX]

PythonProgramsTest compares our output with these files byte for byte, and PythonDifferentialTest runs CPython
directly when it is installed. Tracebacks name files "/NAME.py", as the tests run them.
"""
import os
import re
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))


def run_cpython(name):
    inp = os.path.join(HERE, name[:-3] + ".in")
    stdin = open(inp, "rb").read() if os.path.exists(inp) else b""
    env = dict(os.environ, PYTHONHASHSEED="0", PYTHONIOENCODING="latin-1", PYTHONUTF8="0")
    # No -I: it would ignore the environment variables above. -B writes no bytecode next to the programs.
    p = subprocess.run([sys.executable, "-B", "-s", name], cwd=HERE, input=stdin, capture_output=True, timeout=120, env=env)
    out = p.stdout.replace(b"\r\n", b"\n")
    err = p.stderr.replace(b"\r\n", b"\n")
    err = err.replace(('File "%s"' % name).encode(), ('File "/%s"' % name).encode())
    err = re.sub(rb'File "[^"\n]*[\\/]([A-Za-z_]\w*\.py)"', rb'File "/\1"', err)
    return out, err


def main():
    regex = sys.argv[1] if len(sys.argv) > 1 else None
    expdir = os.path.join(HERE, "expected")
    os.makedirs(expdir, exist_ok=True)
    names = sorted(f for f in os.listdir(HERE) if f.endswith(".py") and not f.startswith("_"))
    for name in names:
        if regex and not re.fullmatch(regex, name):
            continue
        out, err = run_cpython(name)
        open(os.path.join(expdir, name + ".out"), "wb").write(out)
        open(os.path.join(expdir, name + ".err"), "wb").write(err)
        print("recorded", name)


if __name__ == "__main__":
    main()
