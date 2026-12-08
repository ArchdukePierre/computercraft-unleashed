import contextlib
import sys


def f():
    try:
        return "try"
    finally:
        print("finally runs")


def g():
    for i in range(3):
        try:
            if i == 1:
                continue
            if i == 2:
                break
        finally:
            print("cleanup", i)
    else:
        print("no break")
    return i


print(f(), g())


@contextlib.contextmanager
def tag(name):
    print(f"<{name}>")
    try:
        yield name.upper()
    except ZeroDivisionError:
        print("swallowed")
    finally:
        print(f"</{name}>")


with tag("a") as a, tag("b") as b:
    print(a, b)
with tag("z"):
    1 / 0
print("after")


class Managed:
    def __enter__(self):
        print("enter")
        return self

    def __exit__(self, et, ev, tb):
        print("exit", et.__name__ if et else None, ev)
        return et is KeyError


with Managed():
    raise KeyError("k")
try:
    with Managed():
        raise ValueError("v")
except ValueError as e:
    print("outer caught", repr(e))


def counter():
    count = 0

    def inc(by=1):
        nonlocal count
        count += by
        return count
    return inc


inc = counter()
inc(), inc(5)
print(inc())
total = 0


def add_global(n):
    global total
    total += n


for n in range(4):
    add_global(n)
print(total)
data = [3, 8, 1, 9, 4]
if (n := len(data)) > 3:
    print(f"list of {n} items")
while (item := data.pop()) != 1:
    print("popped", item)


def classify(value):
    match value:
        case 0:
            return "zero"
        case int(x) if x < 0:
            return f"negative {x}"
        case [x, y]:
            return f"pair {x},{y}"
        case [x, *others]:
            return f"list starting {x} with {len(others)} more"
        case {"type": "point", "x": x, "y": y}:
            return f"point {x} {y}"
        case str() as s if s.isdigit():
            return "digits"
        case str(s):
            return "text " + s
        case None:
            return "none"
        case _:
            return "other " + type(value).__name__


for v in [0, -5, [1, 2], [1, 2, 3], {"type": "point", "x": 1, "y": 2}, "42", "hi", None, 3.5]:
    print(classify(v))


def chain():
    try:
        try:
            {}["x"]
        except KeyError as e:
            raise RuntimeError("wrapped") from e
    except RuntimeError as e:
        print(repr(e), repr(e.__cause__), e.__suppress_context__)
    try:
        try:
            1 / 0
        except ZeroDivisionError:
            raise ValueError("during handling")
    except ValueError as e:
        print(repr(e.__context__))


chain()


class MyError(Exception):
    def __init__(self, code, msg):
        super().__init__(msg)
        self.code = code


try:
    raise MyError(404, "not found")
except MyError as e:
    print(e, e.code, e.args, str(e), repr(e))
try:
    assert 1 + 1 == 3, "math is broken"
except AssertionError as e:
    print("AssertionError:", e)
print(sys.argv[0].endswith("prog_flow.py"), sys.version_info[:2], sys.maxsize > 2 ** 31, sys.platform != "")
lambdas = [lambda i=i: i * 10 for i in range(3)]
print([fn() for fn in lambdas])
print(*(f"{k}={v}" for k, v in sorted({"b": 1, "a": 2}.items())), sep=", ", end="!\n")
it = iter([1, 2, 3])
print(next(it), list(it), next(it, "done"))


def deep(n):
    return 1 if n == 0 else 1 + deep(n - 1)


print(deep(500))


def outer():
    def inner():
        raise ValueError("inner failed")
    inner()


def run():
    outer()


run()
