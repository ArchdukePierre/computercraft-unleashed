x = 10
print(eval("x * 2 + 1"), eval("[i * i for i in range(4)]"), eval("y + 1", {"y": 5}), eval("len(s)", {}, {"s": "abc"}))
ns = {}
exec("def sq(n):\n    return n * n\nresult = sq(7)", ns)
print(ns["result"], ns["sq"](3), "sq" in ns, "__builtins__" in ns)
exec("z = x + 1")
print(z)
code = compile("a + b", "<expr>", "eval")
print(eval(code, {"a": 1, "b": 2}), type(code).__name__)
try:
    eval("1 +")
except SyntaxError as e:
    print("SyntaxError:", e.msg, e.lineno, e.offset)
try:
    print(list(zip([1, 2], [3], strict=True)))
except ValueError as e:
    print("ValueError:", e)
counter = iter([1, 2, 3, 0, 5])
print(list(iter(lambda: next(counter), 0)))
print(getattr(x, "real"), getattr(x, "nope", "default"), hasattr("s", "upper"), callable(print), id(x) == id(x))


class Point:
    def __init__(self, x, y):
        self.x, self.y = x, y


p = Point(1, 2)
setattr(p, "z", 3)
delattr(p, "x")
print(vars(p), sorted(dir(p))[-3:], p.__dict__, type(p).__name__, type(p).__qualname__, p.__class__ is Point)
Dyn = type("Dyn", (Point,), {"norm": lambda self: (self.x ** 2 + self.y ** 2) ** 0.5})
print(Dyn(3, 4).norm(), Dyn.__mro__[1].__name__, isinstance(Dyn(0, 0), (int, Point)), issubclass(Dyn, object))
print(sum([1, 2, 3], 10), min([3, 1, 2], key=lambda v: -v), max("abc", "abd", key=lambda s: s[-1]), min([], default="empty"))
print(list(map(pow, [2, 3], [3, 2])), list(filter(lambda v: v % 2, range(6))), list(reversed(range(1, 10, 3))), list(enumerate("ab", 5)))
print(round(3.14159, 2), round(-2.5), round(7), pow(3, 4, 5), divmod(-9, 4), abs(-3 + 4j), bin(5), oct(-8), hex(255), ascii("é→"))
r = range(10, 0, -3)
print(r, len(r), r[1], r[-1], r[1:3], 4 in r, 7 in r, list(r), r.index(4), range(5) == range(0, 5), hash(range(3)) == hash(range(3)))
s = slice(1, 10, 2)
print(s, s.indices(5), "abcdefgh"[s], [0, 1, 2, 3, 4][slice(None, None, -1)])
print(frozenset([1, 2]) | {3}, {1, 2} ^ {2, 3}, {1, 2} <= {1, 2, 3}, {1, 2}.isdisjoint({3}), set("abc") - set("b") == {"a", "c"})
print(complex(1, 2) + 1, (1 + 2j).imag, complex("3-4j"), abs(complex(3, 4)), (2j) ** 2, 1j * 1j == -1)
print(bool([]), bool([0]), bool(""), bool("0"), bool(None), bool(0.0), bool(Point(0, 0)), int(True) + 1, True & False, True ^ True)
print(object() != object(), NotImplemented, Ellipsis, ..., type(None).__name__, type(...).__name__, type(NotImplemented).__name__)
print(format(255, "#x"), format(3.5, "^8.2f"), format("s", ">3"), "{:>{}}".format("x", 3), format(1234567, ","), format(0.5, ".0%"))
print(int("0x10", 16), int("10", 8), int("z", 36), float("-1.5e-3"), float("inf") > 1e308, int(-7.9), int("  42\n"), float(" -0 "))
print(chr(65), ord("A"), str(b"x"), str(1.0), str(-0.0), repr(1e-7), 1e100)
print(hash(1) == hash(1.0), hash("a") == hash("a"), hash((1, 2)) == hash((1, 2)), isinstance(hash(None), int))
try:
    hash([1])
except TypeError as e:
    print("TypeError:", e)
try:
    int(float("nan"))
except ValueError as e:
    print("ValueError:", e)
try:
    int(float("inf"))
except OverflowError as e:
    print("OverflowError:", e)
try:
    sorted([1, "a"])
except TypeError as e:
    print("TypeError:", e)
try:
    next(iter([]))
except StopIteration as e:
    print("StopIteration", repr(e))
g = globals()
print("x" in g, g["x"], __name__, __file__.endswith(".py"), __doc__, __builtins__ is not None)


def show_locals(a, b=2):
    c = a + b
    return sorted(locals().items())


print(show_locals(1))
print(*range(3), sep="|", end="#\n")
print("%s %s" % ("only",) * 2 if False else "skip")
