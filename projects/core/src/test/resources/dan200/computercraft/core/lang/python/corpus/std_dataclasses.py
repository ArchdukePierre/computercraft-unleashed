from dataclasses import dataclass, field, fields, asdict, astuple, replace, is_dataclass, FrozenInstanceError, make_dataclass, InitVar
from typing import List, Dict, Optional, Union, Tuple, Any, Callable, ClassVar, NamedTuple, TypeVar, Generic, Iterable
import typing


@dataclass
class Point:
    x: int
    y: int = 0


p = Point(1, 2)
print(p, Point(5), p == Point(1, 2), p != Point(2, 1), p.x, Point.__doc__)
print(fields(p)[0].name, [f.name for f in fields(Point)], asdict(p), astuple(p), replace(p, y=9), is_dataclass(p))


@dataclass(order=True, frozen=True)
class Version:
    major: int
    minor: int = 0
    tags: tuple = ()


v1, v2 = Version(1, 2), Version(1, 10)
print(v1 < v2, sorted([v2, v1]), hash(v1) == hash(Version(1, 2)), {v1, Version(1, 2)})
try:
    v1.major = 3
except FrozenInstanceError as e:
    print("FrozenInstanceError:", e)


@dataclass
class Inventory:
    items: List[str] = field(default_factory=list)
    counts: Dict[str, int] = field(default_factory=dict, repr=False)
    owner: Optional[str] = None
    total: ClassVar[int] = 0

    def add(self, name):
        self.items.append(name)
        self.counts[name] = self.counts.get(name, 0) + 1
        Inventory.total += 1


inv = Inventory()
inv.add("apple")
inv.add("apple")
other = Inventory(owner="bob")
print(inv, other, inv.counts, Inventory.total, [f.name for f in fields(Inventory)])


@dataclass
class Rect:
    w: float
    h: float
    area: float = field(init=False)
    scale: InitVar[int] = 1

    def __post_init__(self, scale):
        self.w *= scale
        self.h *= scale
        self.area = self.w * self.h


print(Rect(2, 3), Rect(2, 3, scale=2))


@dataclass
class Base:
    a: int
    b: str = "b"


@dataclass
class Child(Base):
    c: float = 1.5


print(Child(1), Child(1, "x", 2.5), asdict(Child(7)))


@dataclass(kw_only=True)
class Opts:
    verbose: bool = False
    level: int = 1


print(Opts(level=3), Opts())
try:
    Opts(True)
except TypeError as e:
    print("TypeError:", e)
try:
    Point()
except TypeError as e:
    print("TypeError:", e)
try:
    @dataclass
    class Bad:
        a: int = 1
        b: int
except TypeError as e:
    print("TypeError:", e)
try:
    @dataclass
    class Bad2:
        a: list = []
except ValueError as e:
    print("ValueError:", e)

Pair = make_dataclass("Pair", [("left", int), ("right", int, field(default=0))])
print(Pair(1), Pair(1, 2))


@dataclass
class Tree:
    value: int
    children: list = field(default_factory=list)


t = Tree(1, [Tree(2), Tree(3, [Tree(4)])])
print(t)
print(asdict(t))
match Point(0, 5):
    case Point(x=0, y=y):
        print("on y axis at", y)
match p:
    case Point(a, b):
        print("positional", a, b)

print(List[int], Dict[str, List[int]], Optional[int], Union[int, str], Tuple[int, ...], Callable[[int], str])
print(typing.Any, Union[int, None] == Optional[int], Union[int, int], List, typing.get_args(Dict[str, int]))
T = TypeVar("T")
print(T, List[T], typing.get_origin(List[int]))


class Stack(Generic[T]):
    def __init__(self) -> None:
        self.items: List[T] = []

    def push(self, item: T) -> None:
        self.items.append(item)

    def pop(self) -> T:
        return self.items.pop()


s = Stack[int]()
s.push(1)
s.push(2)
print(s.pop(), s.items, Stack.__parameters__)


class Employee(NamedTuple):
    name: str
    id: int = 3

    def describe(self):
        return f"{self.name}#{self.id}"


e = Employee("guido")
print(e, e.describe(), e._fields, Employee._field_defaults, Employee.__annotations__)


def greet(name: str, times: int = 1) -> str:
    return " ".join(["hi " + name] * times)


print(greet("a", 2), greet.__annotations__, typing.get_type_hints(greet))
print(typing.cast(int, "x"), isinstance([], typing.List), isinstance({}, typing.Mapping))
