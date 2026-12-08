class Base:
    registry = []

    def __init_subclass__(cls, **kwargs):
        super().__init_subclass__()
        Base.registry.append(cls.__name__)


class One(Base):
    pass


class Two(Base):
    pass


print(Base.registry)


class Lazy:
    def __getattr__(self, name):
        return f"<{name}>"


lz = Lazy()
lz.real = 1
print(lz.real, lz.missing, getattr(lz, "other"))


class Tracked:
    def __setattr__(self, name, value):
        print("set", name, value)
        super().__setattr__(name, value)

    def __delattr__(self, name):
        print("del", name)
        super().__delattr__(name)


t = Tracked()
t.x = 5
t.x += 1
print(t.x)
del t.x
print(hasattr(t, "x"))


class Slotted:
    __slots__ = ("a", "b")

    def __init__(self):
        self.a = 1


sl = Slotted()
sl.b = 2
print(sl.a, sl.b)
try:
    sl.c = 3
except AttributeError as e:
    print("AttributeError", e)


class Descriptor:
    def __set_name__(self, owner, name):
        self.name = "_" + name

    def __get__(self, obj, objtype=None):
        if obj is None:
            return self
        return getattr(obj, self.name, 0) * 10

    def __set__(self, obj, value):
        setattr(obj, self.name, value)


class UsesDescriptor:
    value = Descriptor()


ud = UsesDescriptor()
print(ud.value)
ud.value = 4
print(ud.value, ud._value, type(UsesDescriptor.value).__name__)


class MyList(list):
    def sum(self):
        return sum(self)

    def __repr__(self):
        return "MyList(" + super().__repr__() + ")"


ml = MyList([1, 2, 3])
ml.append(4)
print(ml, ml.sum(), len(ml), ml[1:3], isinstance(ml, list), ml + [5], type(ml + [5]).__name__)


class MyDict(dict):
    def __missing__(self, key):
        return key.upper()


md = MyDict(a=1)
print(md["a"], md["zz"], md.get("zz"), "zz" in md, md)


class Celsius(float):
    def __str__(self):
        return f"{float(self)}C"


c = Celsius(21.5)
print(c, c + 1, isinstance(c, float), repr(c))


class Money(int):
    def __repr__(self):
        return f"${int(self)}"


m = Money(5)
print(m, repr(m), m + 3, m * 2, m == 5, hash(m) == hash(5), {m: 1}[5])


class Name(str):
    def shout(self):
        return self.upper() + "!"


n = Name("bob")
print(n, n.shout(), n + "by", len(n), n.capitalize(), isinstance(n, str), n == "bob")


class Comparable:
    def __init__(self, v):
        self.v = v

    def __eq__(self, other):
        return self.v == other.v

    def __lt__(self, other):
        return self.v < other.v

    def __le__(self, other):
        return self.v <= other.v

    def __repr__(self):
        return f"C{self.v}"


items = [Comparable(3), Comparable(1), Comparable(2)]
print(sorted(items), max(items), min(items), Comparable(1) == Comparable(1), Comparable(1) != Comparable(2))
print(Comparable(2) > Comparable(1), Comparable(2) >= Comparable(3))
try:
    hash(Comparable(1))
except TypeError as e:
    print("TypeError:", e)


class Number:
    def __init__(self, v):
        self.v = v

    def __add__(self, o):
        if isinstance(o, Number):
            return Number(self.v + o.v)
        if isinstance(o, int):
            return Number(self.v + o)
        return NotImplemented

    def __radd__(self, o):
        return self.__add__(o)

    def __iadd__(self, o):
        self.v += o.v if isinstance(o, Number) else o
        return self

    def __repr__(self):
        return f"N({self.v})"


x = Number(1)
y = x
x += 5
print(x, y, x is y, 1 + Number(2), sum([Number(1), Number(2)], Number(0)))
try:
    Number(1) + "s"
except TypeError as e:
    print(e)


class Countdown:
    def __init__(self, start):
        self.current = start

    def __iter__(self):
        return self

    def __next__(self):
        if self.current <= 0:
            raise StopIteration
        self.current -= 1
        return self.current + 1


print(list(Countdown(3)), [x for x in Countdown(2)], 2 in Countdown(5), sum(Countdown(4)))


class Seq:
    def __getitem__(self, i):
        if i >= 3:
            raise IndexError
        return i * 10


print(list(Seq()), 20 in Seq(), [s for s in Seq()])


class WithRepr:
    pass


print(type(WithRepr()).__name__, WithRepr.__name__, WithRepr.__qualname__, str(WithRepr)[:25])


class Meta(type):
    def __new__(mcs, name, bases, ns):
        ns["tag"] = name.lower()
        return super().__new__(mcs, name, bases, ns)


class Tagged(metaclass=Meta):
    pass


print(Tagged.tag, type(Tagged).__name__, isinstance(Tagged, Meta))


class Outer:
    class Inner:
        def hello(self):
            return "inner"

    def make(self):
        return self.Inner()


print(Outer().make().hello(), Outer.Inner.__qualname__)


class Prop:
    def __init__(self):
        self._x = 0

    def get_x(self):
        return self._x

    def set_x(self, v):
        self._x = v * 2

    def del_x(self):
        print("deleting")
        self._x = None

    x = property(get_x, set_x, del_x, "the x")


pr = Prop()
pr.x = 21
print(pr.x, Prop.x.__doc__)
del pr.x
print(pr.x)
print(vars(pr), pr.__dict__, Prop.__name__, Prop.__module__)
