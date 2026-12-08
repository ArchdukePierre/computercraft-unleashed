import functools
from functools import lru_cache, partial, reduce, wraps, total_ordering, cmp_to_key, cached_property, singledispatch, cache

@lru_cache(maxsize=None)
def fib(n):
    return n if n < 2 else fib(n - 1) + fib(n - 2)

print(fib(100), fib.cache_info(), fib.__name__)
@lru_cache
def sq(x):
    return x * x
print([sq(i % 3) for i in range(6)], sq.cache_info())
sq.cache_clear()
print(sq.cache_info())
p = partial(int, base=2)
print(p("1010"), p.func, p.args, p.keywords)
def power(base, exp):
    return base ** exp
cube = partial(power, exp=3)
print(cube(3), repr(partial(power, 2)).startswith("functools.partial(<function power"))
print(reduce(lambda a, b: a * b, range(1, 6)), reduce(lambda a, b: a + b, [], 10))
try:
    reduce(lambda a, b: a, [])
except TypeError as e:
    print(e)
def deco(f):
    @wraps(f)
    def inner(*a, **k):
        "inner doc"
        return f(*a, **k) * 2
    return inner
@deco
def g(x):
    "g doc"
    return x + 1
print(g(1), g.__name__, g.__doc__, g.__wrapped__.__name__)
@total_ordering
class V:
    def __init__(self, v): self.v = v
    def __eq__(self, o): return self.v == o.v
    def __lt__(self, o): return self.v < o.v
print(V(1) < V(2), V(2) >= V(1), V(3) <= V(1), V(1) > V(0))
print(sorted([3, 1, 2], key=cmp_to_key(lambda a, b: b - a)))
class C:
    calls = 0
    @cached_property
    def heavy(self):
        C.calls += 1
        return 42
c = C()
print(c.heavy, c.heavy, C.calls)
@singledispatch
def show(x):
    return "obj"
@show.register
def _(x: int):
    return "int"
@show.register(list)
def _(x):
    return "list"
print(show(1), show([1]), show("s"), show(True))
