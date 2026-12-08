import functools
import itertools
import operator
import re
import string


def memo(f):
    cache = {}

    @functools.wraps(f)
    def wrapper(*args):
        if args not in cache:
            cache[args] = f(*args)
        return cache[args]
    wrapper.cache = cache
    return wrapper


@memo
def fib(n):
    """Fibonacci."""
    return n if n < 2 else fib(n - 1) + fib(n - 2)


print(fib(90), fib.__name__, fib.__doc__, len(fib.cache))


class Vec:
    __slots__ = ("x", "y")

    def __init__(self, x=0, y=0):
        self.x, self.y = x, y

    def __add__(self, o):
        return Vec(self.x + o.x, self.y + o.y)

    __radd__ = lambda self, o: self if o == 0 else NotImplemented

    def __mul__(self, k):
        return Vec(self.x * k, self.y * k)

    __rmul__ = __mul__

    def __eq__(self, o):
        return isinstance(o, Vec) and (self.x, self.y) == (o.x, o.y)

    def __hash__(self):
        return hash((self.x, self.y))

    def __repr__(self):
        return f"Vec({self.x!r}, {self.y!r})"

    def __bool__(self):
        return bool(self.x or self.y)

    def __iter__(self):
        yield self.x
        yield self.y


v = sum([Vec(1, 2), Vec(3, 4)], Vec())
print(v, 2 * v, v * 0.5, bool(Vec()), list(v), {Vec(1, 1), Vec(1, 1)}, Vec(1, 2) == (1, 2))
try:
    Vec().z = 1
except AttributeError as e:
    print(e)
x, *rest = range(5)
first, (second, third) = "a", "bc"
print(x, rest, first, second, third)
print(list(itertools.accumulate([1, 2, 3, 4], operator.mul)), list(itertools.permutations("abc", 2))[:4])
print([(k, len(list(g))) for k, g in itertools.groupby("aaabccdd")])
print(re.sub(r"(\w+)@(\w+)\.com", r"\2 at \1", "mail bob@example.com now"), re.findall(r"\d+", "a1b22c333"))
m = re.match(r"(?P<key>\w+)\s*=\s*(?P<val>.*)", "speed = 12")
print(m.group("key"), m["val"], m.groupdict(), m.span(2))
print(string.ascii_letters[:10], string.capwords("hello  world"), "{:>{w}}".format("r", w=4))
nums = [5, 3, 8, 1]
nums.sort(key=lambda n: -n)
print(nums, nums.pop(), nums.insert(0, 9), nums, nums[::-2], nums.index(8))
d = {"b": 2, "a": 1}
d |= {"c": 3}
print(d, d.get("z", 0), d.setdefault("a", 7), d.pop("b"), list(d.items()), sorted(d, key=d.get, reverse=True))
s = "Hello, World"
print(s.casefold(), s[::-1], s.split(", "), s.partition(" "), s.center(20, "*"), s.encode()[:5], s.count("l"))
print(f"{s!r:>20}", f"{len(s)=}", "%-8s|%6.2f|%x" % ("ab", 2.345, 255))


def gen():
    total = 0
    while True:
        value = yield total
        if value is None:
            return total
        total += value


g = gen()
next(g)
print(g.send(5), g.send(10))
try:
    g.send(None)
except StopIteration as e:
    print("returned", e.value)
print([y for x in [[1, 2], [3]] for y in x], {k: v for k, v in zip("ab", range(2))}, (i * i for i in range(3)).__class__.__name__)
try:
    {}["missing"]
except KeyError as e:
    print(repr(e), e.args)
try:
    int("12x")
except ValueError as e:
    print(e)
print(max([], default=None), min("bca"), sum(range(101)), any(x > 3 for x in nums), all([]))
print(isinstance(True, int), issubclass(bool, int), type(3) is int, type(3.0).__name__, callable(len), hex(id(None))[:2])
print(sorted([(2, "b"), (1, "z"), (2, "a")]), sorted("bBaA"), sorted("bBaA", key=str.lower))
print(round(2.675, 2), round(1e15 + 0.5), 7 / 2, 2 ** -2, 10 ** 20, 2 ** 64 - 1, -2 ** 63, float("1e308") * 10)
print(repr(1e16), repr(1.0e-5), repr(123456789012345678.0), 1/7, str(0.1 * 3), 3.14j, complex(2, -1) * 1j)
