from collections import deque, Counter, OrderedDict, defaultdict, namedtuple, ChainMap, UserDict, UserList, UserString
import collections
import collections.abc
from collections.abc import Mapping, MutableMapping, Sequence, Iterable, Iterator, Hashable, Sized, Callable

d = deque([1, 2, 3])
d.append(4)
d.appendleft(0)
print(d, len(d), d[0], d[-1], 3 in d, 9 in d)
print(d.pop(), d.popleft(), d)
d.extend([7, 8])
d.extendleft("ab")
print(d)
d.rotate(2)
print(d)
d.rotate(-3)
print(d, d.count(7), d.index(7))
d.remove("a")
d.reverse()
print(d, list(reversed(d)), d.maxlen)
q = deque(maxlen=3)
for i in range(6):
    q.append(i)
print(q, q.maxlen, deque("hello", 2))
q2 = q.copy()
q2.clear()
print(q, q2, bool(q), bool(q2), deque() == deque([]), deque([1, 2]) == deque([1, 2]), deque([1]) == [1])
q.insert(1, 99) if len(q) < 3 else print("full")
print(deque([1, 2]) + deque([3]), deque([1, 2]) * 2, deque(range(3))[1])
try:
    deque().pop()
except IndexError as e:
    print("IndexError:", e)
try:
    deque([1])[5]
except IndexError as e:
    print("IndexError:", e)
dd = deque([1, 2, 3])
try:
    for x in dd:
        dd.append(x)
except RuntimeError as e:
    print("RuntimeError:", e)

c = Counter("abracadabra")
print(c, c["a"], c["z"], c.most_common(2), sorted(c.elements()))
c.update("aaz")
c.subtract({"b": 5})
print(c, c.total())
print(Counter(a=3, b=1) + Counter(a=1, b=2), Counter(a=3, b=1) - Counter(a=1, b=2))
print(Counter(a=3, b=1) | Counter(a=1, b=2), Counter(a=3, b=1) & Counter(a=1, b=2), -Counter(a=-2, b=3), +Counter(a=-2, b=3))
print(Counter(), Counter([1, 1, 2]) == Counter({1: 2, 2: 1}), Counter(a=1) <= Counter(a=2, b=1))
words = "the quick brown fox jumps over the lazy dog the end".split()
print(Counter(words).most_common(3))
del c["a"]
del c["nothing"]
print(c)

od = OrderedDict()
od["x"] = 1
od["y"] = 2
od["z"] = 3
od.move_to_end("x")
print(od, list(od.keys()))
od.move_to_end("z", last=False)
print(od, od.popitem(), od.popitem(last=False), od)
print(OrderedDict(a=1, b=2) == OrderedDict(b=2, a=1), OrderedDict(a=1, b=2) == {"b": 2, "a": 1}, OrderedDict())
print(list(reversed(OrderedDict.fromkeys("abc"))))

dl = defaultdict(list)
for k, v in [("a", 1), ("b", 2), ("a", 3)]:
    dl[k].append(v)
print(dl, dl["missing"], dict(dl))
di = defaultdict(int)
for ch in "mississippi":
    di[ch] += 1
print(sorted(di.items()), di.default_factory, defaultdict(lambda: "?")["k"])
try:
    defaultdict()["k"]
except KeyError as e:
    print("KeyError", e)

Point = namedtuple("Point", "x y")
p = Point(3, 4)
print(p, p.x, p.y, p[0], p._asdict(), p._replace(x=10), Point._make([5, 6]), Point._fields)
x, y = p
print(x + y, p == (3, 4), isinstance(p, tuple), len(p), hash(p) == hash((3, 4)))
Emp = namedtuple("Emp", ["name", "dept", "salary"], defaults=["none", 0])
print(Emp("ann"), Emp("bob", "it"), Emp._field_defaults, Emp.__name__, Emp.__doc__)
R = namedtuple("R", "a, b, a", rename=True)
print(R._fields, R(1, 2, 3))
try:
    p.x = 5
except AttributeError as e:
    print("AttributeError:", e)
try:
    Point(1)
except TypeError as e:
    print("TypeError:", e)
try:
    namedtuple("Bad", "x class")
except ValueError as e:
    print("ValueError:", e)


class Point3(namedtuple("Point3", "x y z")):
    __slots__ = ()

    @property
    def norm(self):
        return (self.x ** 2 + self.y ** 2 + self.z ** 2) ** 0.5


print(Point3(1, 2, 2).norm, Point3(1, 2, 2))
match p:
    case Point(x=3, y=yy):
        print("matched", yy)

cm = ChainMap({"a": 1}, {"a": 2, "b": 3})
print(cm["a"], cm["b"], len(cm), sorted(cm), cm.get("c", 0), "b" in cm, cm)
child = cm.new_child({"c": 4})
child["a"] = 100
print(child, child.parents, dict(child), list(child.items()))
del child["a"]
print(child.maps)


class Registry(UserDict):
    def __setitem__(self, key, value):
        super().__setitem__(key.upper(), value)


r = Registry(one=1)
r["two"] = 2
print(r, len(r), "ONE" in r, r.get("TWO"), list(r.keys()), r.pop("ONE"), r)
ul = UserList([3, 1, 2])
ul.append(0)
ul.sort()
print(ul, ul[1:], ul + [9], len(ul), ul == [0, 1, 2, 3])
us = UserString("hello")
print(us.upper(), us + "!", len(us), us[1:3], "ell" in us)

print(isinstance({}, Mapping), isinstance({}, MutableMapping), isinstance([], Sequence), isinstance((), Sequence))
print(isinstance("x", Sequence), isinstance(5, Iterable), isinstance([], Iterable), isinstance(iter([]), Iterator))
print(isinstance(1, Hashable), isinstance([], Hashable), isinstance([], Sized), isinstance(len, Callable), isinstance(cm, Mapping))
print(issubclass(dict, Mapping), issubclass(list, MutableMapping), issubclass(OrderedDict, MutableMapping))


class MyMap(Mapping):
    def __init__(self, data):
        self._data = data

    def __getitem__(self, k):
        return self._data[k]

    def __iter__(self):
        return iter(self._data)

    def __len__(self):
        return len(self._data)


mm = MyMap({"k": 1, "j": 2})
print(mm["k"], mm.get("zz", "dflt"), list(mm.keys()), list(mm.items()), list(mm.values()), "j" in mm, mm == {"k": 1, "j": 2})


class Half(Sequence):
    pass


try:
    Half()
except TypeError as e:
    print("TypeError:", e)


class Evens(Sequence):
    def __getitem__(self, i):
        if i >= 5:
            raise IndexError
        return i * 2

    def __len__(self):
        return 5


ev = Evens()
print(list(ev), 4 in ev, ev.index(6), ev.count(2), list(reversed(ev)))
