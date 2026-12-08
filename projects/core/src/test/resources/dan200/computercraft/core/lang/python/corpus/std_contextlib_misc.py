import contextlib
import io
import sys
import traceback
import types
import warnings
from contextlib import contextmanager, suppress, redirect_stdout, ExitStack, closing, nullcontext


@contextmanager
def tag(name):
    print(f"<{name}>")
    try:
        yield name.upper()
    finally:
        print(f"</{name}>")


with tag("b") as t:
    print("inside", t)

try:
    with tag("err"):
        raise ValueError("boom")
except ValueError as e:
    print("caught", e)


@contextmanager
def swallow():
    try:
        yield
    except KeyError:
        print("swallowed KeyError")


with swallow():
    {}["missing"]
print("continued")

with suppress(ZeroDivisionError, KeyError):
    1 / 0
print("suppressed")

buf = io.StringIO()
with redirect_stdout(buf):
    print("hidden")
print("buffer:", repr(buf.getvalue()))


class Res:
    def __init__(self, n):
        self.n = n

    def __enter__(self):
        print("enter", self.n)
        return self

    def __exit__(self, *a):
        print("exit", self.n)

    def close(self):
        print("close", self.n)


with ExitStack() as stack:
    for i in range(3):
        stack.enter_context(Res(i))
    stack.callback(print, "callback ran")
    print("body")

with closing(Res(9)) as r:
    print("using", r.n)
with nullcontext(5) as v:
    print("null", v)


@tag("deco")
def decorated():
    print("in decorated")


decorated()

try:
    int("x")
except ValueError:
    text = traceback.format_exc()
    print(text.splitlines()[0], "|", text.splitlines()[-1])
    lines = traceback.format_exception(*sys.exc_info())
    print(len(lines), lines[-1], end="")
try:
    {}["k"]
except KeyError as e:
    print(traceback.format_exception_only(type(e), e))


def f():
    return types.FunctionType


print(types.FunctionType is type(f), types.ModuleType, types.SimpleNamespace(a=1, b="x"), type(len) is types.BuiltinFunctionType)
mp = types.MappingProxyType({"k": 1})
print(mp["k"], len(mp), "k" in mp, list(mp.keys()), mp)
try:
    mp["z"] = 2
except TypeError as e:
    print("TypeError:", e)

with warnings.catch_warnings(record=True) as w:
    warnings.simplefilter("always")
    warnings.warn("careful", UserWarning)
    warnings.warn("old", DeprecationWarning)
    print(len(w), w[0].category.__name__, str(w[0].message), w[1].category.__name__)
with warnings.catch_warnings():
    warnings.simplefilter("error")
    try:
        warnings.warn("now an error", RuntimeWarning)
    except RuntimeWarning as e:
        print("raised", e)
warnings.simplefilter("ignore")
warnings.warn("not shown")
print("end")
