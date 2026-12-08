from enum import Enum, IntEnum, Flag, IntFlag, auto, unique

class Color(Enum):
    RED = 1
    GREEN = 2
    BLUE = 3

print(Color.RED, repr(Color.RED), Color(2), Color["BLUE"], Color.RED.name, Color.RED.value)
print(list(Color), len(Color), Color.RED in Color, Color.RED is Color(1), Color.RED == 1)
print(f"{Color.GREEN}", Color.__members__)
class Num(IntEnum):
    ONE = 1
    TWO = 2
print(Num.ONE + 1, Num.TWO * 3, f"{Num.ONE}", str(Num.ONE), repr(Num.TWO), Num.ONE == 1, sorted([Num.TWO, Num.ONE]))
class Perm(Flag):
    R = auto()
    W = auto()
    X = auto()
print(Perm.R | Perm.W, repr(Perm.R | Perm.W), Perm.R in (Perm.R | Perm.X), ~Perm.R, bool(Perm(0)))
class Shape(Enum):
    SQUARE = auto()
    CIRCLE = auto()
print(Shape.SQUARE.value, Shape.CIRCLE.value)
try:
    Color(7)
except ValueError as e:
    print(e)
Animal = Enum('Animal', 'ANT BEE CAT')
print(list(Animal), Animal.BEE.value)
class Planet(Enum):
    MERCURY = (3.303e+23, 2.4397e6)
    EARTH = (5.976e+24, 6.37814e6)
    def __init__(self, mass, radius):
        self.mass = mass
        self.radius = radius
    @property
    def surface_gravity(self):
        G = 6.67300E-11
        return G * self.mass / (self.radius * self.radius)
print(Planet.EARTH.value, round(Planet.EARTH.surface_gravity, 3))
class Status(Enum):
    ACTIVE = 1
    RUNNING = 1
print(Status.RUNNING, Status.__members__)
try:
    @unique
    class Mistake(Enum):
        ONE = 1
        TWO = 1
except ValueError as e:
    print(e)
class IP(IntFlag):
    A = 1
    B = 2
print(IP.A | IP.B, IP.A | 4, repr(IP(7)))
match Color.RED:
    case Color.RED:
        print("red!")
try:
    Color.RED = 5
except AttributeError as e:
    print(e)
print(Color, type(Color.RED), isinstance(Color.RED, Color), hash(Color.RED) == hash("RED"))
