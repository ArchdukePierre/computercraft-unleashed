class Animal:
    kingdom = "animalia"

    def __init__(self, name, sound):
        self.name = name
        self.sound = sound

    def speak(self):
        return f"{self.name} says {self.sound}"

    def __repr__(self):
        return f"Animal({self.name!r})"

    def __str__(self):
        return self.name


class Dog(Animal):
    def __init__(self, name):
        super().__init__(name, "woof")
        self.tricks = []

    def add_trick(self, trick):
        self.tricks.append(trick)
        return self

    def speak(self):
        return super().speak() + "!"


d = Dog("Rex")
d.add_trick("sit").add_trick("roll")
print(d.speak(), d.tricks, d.kingdom, Dog.kingdom, repr(d), str(d), d)
print(isinstance(d, Dog), isinstance(d, Animal), issubclass(Dog, Animal), issubclass(Animal, Dog), type(d).__name__)
print([c.__name__ for c in Dog.__mro__])


class Vector:
    def __init__(self, x, y):
        self.x, self.y = x, y

    def __add__(self, other):
        return Vector(self.x + other.x, self.y + other.y)

    def __sub__(self, other):
        return Vector(self.x - other.x, self.y - other.y)

    def __mul__(self, k):
        return Vector(self.x * k, self.y * k)

    __rmul__ = __mul__

    def __eq__(self, other):
        return isinstance(other, Vector) and (self.x, self.y) == (other.x, other.y)

    def __hash__(self):
        return hash((self.x, self.y))

    def __abs__(self):
        return (self.x ** 2 + self.y ** 2) ** 0.5

    def __neg__(self):
        return Vector(-self.x, -self.y)

    def __len__(self):
        return 2

    def __getitem__(self, i):
        return (self.x, self.y)[i]

    def __iter__(self):
        yield self.x
        yield self.y

    def __bool__(self):
        return bool(self.x or self.y)

    def __repr__(self):
        return f"Vector({self.x}, {self.y})"

    def __lt__(self, other):
        return abs(self) < abs(other)


v = Vector(3, 4)
w = Vector(1, 2)
print(v + w, v - w, v * 2, 3 * v, -v, abs(v), v == Vector(3, 4), v != w, len(v), v[0], list(v), bool(Vector(0, 0)))
print({v: "a", Vector(3, 4): "b"}, sorted([v, w]), v < w, max(v, w))
x, y = v
print(x, y)


class Temperature:
    def __init__(self, celsius):
        self._celsius = celsius

    @property
    def celsius(self):
        return self._celsius

    @celsius.setter
    def celsius(self, value):
        if value < -273.15:
            raise ValueError("too cold")
        self._celsius = value

    @property
    def fahrenheit(self):
        return self._celsius * 9 / 5 + 32

    @staticmethod
    def describe():
        return "temperature"

    @classmethod
    def from_f(cls, f):
        return cls((f - 32) * 5 / 9)


t = Temperature(25)
print(t.celsius, t.fahrenheit)
t.celsius = 100
print(t.celsius, Temperature.describe(), t.describe(), Temperature.from_f(212).celsius)
try:
    t.celsius = -300
except ValueError as e:
    print("error:", e)


class Counter:
    count = 0

    def __init__(self):
        Counter.count += 1
        self.id = Counter.count


a, b, c = Counter(), Counter(), Counter()
print(a.id, b.id, c.id, Counter.count)


class A:
    def who(self):
        return "A"


class B(A):
    def who(self):
        return "B" + super().who()


class C(A):
    def who(self):
        return "C" + super().who()


class D(B, C):
    def who(self):
        return "D" + super().who()


print(D().who(), [k.__name__ for k in D.mro()])


class Stack:
    def __init__(self):
        self._items = []

    def push(self, x):
        self._items.append(x)

    def pop(self):
        return self._items.pop()

    def __len__(self):
        return len(self._items)

    def __contains__(self, x):
        return x in self._items

    def __call__(self, *args):
        return f"called with {args}"


s = Stack()
s.push(1)
s.push(2)
print(len(s), 2 in s, 5 in s, s.pop(), s(1, 2), callable(s), callable(1))
print(hasattr(s, "push"), hasattr(s, "nope"), getattr(s, "nope", "default"))
setattr(s, "extra", 42)
print(s.extra, vars(Temperature(1)))


class Private:
    def __init__(self):
        self.__secret = 42

    def reveal(self):
        return self.__secret


p = Private()
print(p.reveal(), p._Private__secret)
