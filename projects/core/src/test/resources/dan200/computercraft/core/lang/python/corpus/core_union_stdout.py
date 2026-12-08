import sys, io
print(int | str, int | None, list[int] | dict, (int | str) == (str | int), isinstance(3, int | str), isinstance(3.0, int | str))
def f(x: int | None = None) -> str | bytes:
    pass
print(f.__annotations__)
old = sys.stdout
buf = io.StringIO()
sys.stdout = buf
print("captured")
sys.stdout = old
print("got", repr(buf.getvalue()))
