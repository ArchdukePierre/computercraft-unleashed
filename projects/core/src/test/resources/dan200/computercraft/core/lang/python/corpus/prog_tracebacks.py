import traceback
import sys


def show(fn):
    try:
        fn()
    except Exception:
        traceback.print_exc()
        print("---", file=sys.stderr)


def in_listcomp():
    return [1 / x for x in [1, 0]]


def in_genexpr():
    return sum(10 // x for x in (2, 0))


def in_dictcomp():
    return {k: int(k) for k in ["1", "x"]}


def in_lambda():
    f = lambda v: v["missing"]
    return f({})


def nested():
    def level2():
        def level3():
            raise LookupError("deep")
        level3()
    level2()


def chained():
    try:
        [][1]
    except IndexError:
        raise KeyError("while handling")


def caused():
    try:
        int("nope")
    except ValueError as e:
        raise RuntimeError("bad input") from e


def suppressed():
    try:
        {}["k"]
    except KeyError:
        raise TypeError("clean") from None


class Widget:
    def __init__(self, size):
        self.size = size
        self.check()

    def check(self):
        if self.size < 0:
            raise ValueError(f"size {self.size} is negative")

    @property
    def area(self):
        return self.size * self.missing


def in_init():
    Widget(-1)


def in_property():
    return Widget(2).area


def gen():
    yield 1
    raise StopIteration("inside")


def in_generator():
    return list(gen())


def multiline_call():
    return max(
        1,
        "two",
    )


for fn in [in_listcomp, in_genexpr, in_dictcomp, in_lambda, nested, chained, caused, suppressed, in_init, in_property,
           in_generator, multiline_call]:
    show(fn)
print(traceback.format_exception_only(ValueError, ValueError("only")), repr(traceback.format_exc()))
try:
    raise OSError(2, "No such file", "x.txt")
except OSError as e:
    print(e, e.errno, e.strerror, e.filename, isinstance(e, FileNotFoundError), type(e).__name__)
e = Exception("a", 1)
print(e, repr(e), e.args, str(Exception()), repr(Exception()), str(KeyError("k")), str(KeyError("a", "b")))


def final():
    try:
        1 / 0
    finally:
        print("cleanup before the traceback")


final()
