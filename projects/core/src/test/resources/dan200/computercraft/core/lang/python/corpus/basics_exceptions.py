def risky(n):
    if n == 0:
        raise ValueError("zero!")
    return 10 / n

for v in [2, 0, "x"]:
    try:
        print(risky(v))
    except ValueError as e:
        print("ValueError:", e)
    except TypeError as e:
        print("TypeError:", e)
    else:
        print("no error")
    finally:
        print("finally", v)

try:
    [1, 2][5]
except IndexError as e:
    print(type(e).__name__, e)

try:
    {"a": 1}["b"]
except KeyError as e:
    print("KeyError", e, repr(e))

try:
    int("abc")
except ValueError as e:
    print(e)

try:
    None.foo
except AttributeError as e:
    print(e)

try:
    undefined_name
except NameError as e:
    print(e)

try:
    "a" + 1
except TypeError as e:
    print(e)

try:
    1 + "a"
except TypeError as e:
    print(e)

try:
    len(5)
except TypeError as e:
    print(e)

nothing = None
try:
    nothing()
except TypeError as e:
    print(e)

try:
    x = 1 / 0
except ZeroDivisionError as e:
    print(e, e.args)

class MyError(Exception):
    def __init__(self, code, msg):
        super().__init__(msg)
        self.code = code

try:
    raise MyError(42, "custom")
except Exception as e:
    print(type(e).__name__, e.code, e, isinstance(e, MyError))

try:
    try:
        raise KeyError("inner")
    except KeyError as e:
        raise RuntimeError("outer") from e
except RuntimeError as e:
    print(e, repr(e.__cause__), e.__suppress_context__)

try:
    try:
        1 / 0
    except ZeroDivisionError:
        raise ValueError("during")
except ValueError as e:
    print(e, type(e.__context__).__name__)

def cleanup():
    try:
        return "from try"
    finally:
        print("cleanup runs")

print(cleanup())

def finally_override():
    try:
        return 1
    finally:
        return 2

print(finally_override())

for i in range(3):
    try:
        if i == 1:
            continue
        print("loop", i)
    finally:
        print("loop finally", i)

try:
    raise
except RuntimeError as e:
    print(e)

try:
    assert 1 == 2, "math is broken"
except AssertionError as e:
    print("assert:", e)

class Resource:
    def __init__(self, name):
        self.name = name

    def __enter__(self):
        print("enter", self.name)
        return self

    def __exit__(self, exc_type, exc, tb):
        print("exit", self.name, exc_type.__name__ if exc_type else None)
        return exc_type is KeyError

with Resource("a") as r:
    print("using", r.name)

with Resource("b"):
    raise KeyError("suppressed")
print("after suppressed")

try:
    with Resource("c"), Resource("d"):
        raise ValueError("not suppressed")
except ValueError as e:
    print("caught", e)

try:
    raise TypeError
except TypeError as e:
    print(repr(e), str(e) == "")

e = Exception("a", 1)
print(e.args, str(e), repr(e))
print(issubclass(ZeroDivisionError, ArithmeticError), issubclass(KeyError, LookupError), issubclass(Exception, BaseException))
try:
    raise StopIteration(5)
except StopIteration as e:
    print("value", e.value)
