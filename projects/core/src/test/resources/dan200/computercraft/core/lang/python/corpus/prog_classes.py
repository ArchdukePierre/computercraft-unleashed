from abc import ABC, abstractmethod
from enum import Enum, auto, IntFlag
from functools import total_ordering, cached_property, partial, reduce


class Shape(ABC):
    registry = []

    def __init_subclass__(cls, kind="plain", **kw):
        super().__init_subclass__(**kw)
        cls.kind = kind
        Shape.registry.append(cls.__name__)

    @abstractmethod
    def area(self): ...

    def describe(self):
        return f"{type(self).__name__}({self.kind}) area={self.area():.2f}"


class Square(Shape, kind="regular"):
    def __init__(self, side):
        self._side = side

    @property
    def side(self):
        return self._side

    @side.setter
    def side(self, v):
        if v <= 0:
            raise ValueError("side must be positive")
        self._side = v

    def area(self):
        return self._side ** 2

    @classmethod
    def unit(cls):
        return cls(1)

    @staticmethod
    def sides():
        return 4


class Circle(Shape):
    def __init__(self, r):
        self.r = r

    def area(self):
        return 3.14159 * self.r ** 2

    @cached_property
    def diameter(self):
        print("computing")
        return self.r * 2


try:
    Shape()
except TypeError as e:
    print(e)
sq = Square(3)
sq.side = 5
print(sq.describe(), Square.unit().area(), Square.sides(), Shape.registry, Circle(1).describe())
try:
    sq.side = -1
except ValueError as e:
    print("ValueError:", e)
c = Circle(2)
print(c.diameter, c.diameter, vars(c))


class Color(Enum):
    RED = auto()
    GREEN = auto()
    BLUE = 10

    def label(self):
        return self.name.title()


class Perm(IntFlag):
    R = 4
    W = 2
    X = 1


print(Color.RED, Color(10), Color["GREEN"].value, [c.label() for c in Color], Color.RED is Color.RED, len(Color))
print(Perm.R | Perm.W, Perm(7), Perm.R in Perm(5), int(Perm.R | Perm.X), repr(Color.BLUE))


@total_ordering
class Version:
    def __init__(self, s):
        self.parts = tuple(int(p) for p in s.split("."))

    def __eq__(self, o):
        return self.parts == o.parts

    def __lt__(self, o):
        return self.parts < o.parts

    def __repr__(self):
        return "v" + ".".join(map(str, self.parts))


vs = [Version(s) for s in ["1.10.0", "1.2.3", "1.2.10", "0.9"]]
print(sorted(vs), max(vs), Version("1.0") >= Version("1.0"), Version("2.0") <= Version("1.9"))


class A:
    def hello(self):
        return "A"


class B(A):
    def hello(self):
        return "B>" + super().hello()


class C(A):
    def hello(self):
        return "C>" + super().hello()


class D(B, C):
    def hello(self):
        return "D>" + super().hello()


print(D().hello(), [k.__name__ for k in D.__mro__])


class Meta(type):
    def __new__(mcs, name, bases, ns):
        ns["created_by"] = mcs.__name__
        return super().__new__(mcs, name, bases, ns)

    def __call__(cls, *a, **k):
        obj = super().__call__(*a, **k)
        obj.tag = "made"
        return obj


class Thing(metaclass=Meta):
    def __init__(self, n):
        self.n = n


t = Thing(3)
print(t.n, t.tag, Thing.created_by, type(Thing).__name__, isinstance(Thing, Meta))


class Proxy:
    def __init__(self, target):
        self._target = target

    def __getattr__(self, name):
        return getattr(self._target, name)

    def __getitem__(self, key):
        if isinstance(key, slice):
            return f"slice({key.start}, {key.stop}, {key.step})"
        return key * 2

    def __len__(self):
        return 3

    def __contains__(self, x):
        return x == "yes"

    def __call__(self, *args, **kwargs):
        return args, kwargs


p = Proxy([3, 1, 2])
print(p.count(1), p[2], p[1:5], p[::2], len(p), "yes" in p, "no" in p, p(1, k=2))
add3 = partial(lambda a, b, c: a + b + c, 1, 2)
print(add3(3), reduce(lambda a, b: a * b, range(1, 8)), reduce(lambda a, b: a + b, [], "empty"))
try:
    D().missing()
except AttributeError as e:
    print(e)
try:
    Square()
except TypeError as e:
    print(e)
try:
    Square(1, 2, side=3)
except TypeError as e:
    print(e)
try:
    len(5)
except TypeError as e:
    print(e)
try:
    "a" + 1
except TypeError as e:
    print(e)
try:
    [1, 2][5]
except IndexError as e:
    print(e)
try:
    None.foo
except AttributeError as e:
    print(e)
try:
    x = undefined_name
except NameError as e:
    print(e)
