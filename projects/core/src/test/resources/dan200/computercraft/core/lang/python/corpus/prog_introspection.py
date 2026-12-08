class P:
    def __init__(self):
        self.x = 1
print(dir(P()))
print(list(P.__dict__))
print(dir(P))
class S:
    __slots__ = ("a",)
print(dir(S()))
print(dir(object()))
def f(a):
    b = 2
    return dir()
print(f(1))
class Q(int):
    pass
print([n for n in dir(Q(1)) if n in ("__dict__", "__weakref__")])
class A:
    """Doc."""
    x = 1
class B(A):
    y = 2
class C:
    __slots__ = ("a",)
for k in (A, B, C):
    print(list(k.__dict__))
print(A.__dict__["__dict__"], repr(A.__dict__["__weakref__"]), object.__dict__["__class__"])
class C:
    __slots__ = ("a", "b")
print(list(C.__dict__), C.__dict__["a"])
for src, mode in [('1 +', 'eval'), ('1 +\n', 'eval'), ('x = 1 +', 'exec'), ('x = 1 +\n', 'exec'), ('(1, 2', 'eval'), ('1 2', 'eval'), ('if x', 'exec'), ('a b', 'exec'), ('f(', 'exec')]:
    try:
        compile(src, '<s>', mode)
    except SyntaxError as e:
        print(repr(src), mode, e.msg, e.lineno, e.offset, e.end_lineno, e.end_offset, repr(e.text))
for base in (int, str, tuple, bytes, list, dict, set, float, Exception, object, complex, frozenset, bytearray):
    C = type("C", (base,), {})
    print(base.__name__, "__weakref__" in dir(C()), "__dict__" in dir(C()))
def f(a, b=2, *args, k=3, **kw):
    c = a + b
    def inner():  # noqa
        return c
    d = 1
    return locals()
print({k: v for k, v in f(1).items() if k != "inner"})
print(list(f(1, 2, 3, z=4)))
def g(x):
    y = x
    del y
    return vars()
print(g(5))
print(sorted(k for k in locals() if not k.startswith("_")))
def outer():
    v = 1
    def inn():
        w = v
        return locals()
    return inn()
print(outer())
