from dataclasses import dataclass


@dataclass
class Point:
    x: int
    y: int


class Circle:
    __match_args__ = ("center", "radius")

    def __init__(self, center, radius):
        self.center = center
        self.radius = radius


def describe(shape):
    match shape:
        case Point(x=0, y=0):
            return "origin"
        case Point(x=0, y=y):
            return f"on y axis at {y}"
        case Point(x, 0):
            return f"on x axis at {x}"
        case Point(x, y) if x == y:
            return f"diagonal {x}"
        case Point():
            return "some point"
        case Circle(Point(x=cx, y=cy), r) if r > 10:
            return f"big circle at {cx},{cy}"
        case Circle(center=c, radius=r):
            return f"circle r={r} at {c}"
        case _:
            return "unknown"


for s in [Point(0, 0), Point(0, 5), Point(3, 0), Point(2, 2), Point(1, 2), Circle(Point(1, 1), 20), Circle(Point(0, 0), 1), 42]:
    print(describe(s))


def command(cmd):
    match cmd.split():
        case ["go", direction]:
            return f"going {direction}"
        case ["go", *rest] if rest:
            return f"too many directions {rest}"
        case ["pick", "up", item] | ["take", item]:
            return f"taking {item}"
        case ["drop", *items]:
            return f"dropping {len(items)} items"
        case ["quit" | "exit"]:
            return "bye"
        case []:
            return "nothing"
        case [word]:
            return f"unknown word {word}"
        case _:
            return "unknown command"


for c in ["go north", "go north east", "pick up sword", "take shield", "drop a b c", "drop", "quit", "exit", "", "dance", "sing a song"]:
    print(repr(c), "->", command(c))


def literal(v):
    match v:
        case None:
            return "None"
        case True:
            return "True"
        case False:
            return "False"
        case 0 | 0.0:
            return "zero"
        case -1:
            return "minus one"
        case "hello":
            return "greeting"
        case 1.5:
            return "one and a half"
        case int() | float() as num:
            return f"number {num}"
        case str(s):
            return f"string {s!r}"
        case (1, 2):
            return "tuple 1 2"
        case {"a": 1, "b": b}:
            return f"dict with b={b}"
        case {"type": "node", **kw}:
            return f"node {sorted(kw)}"
        case [1, [2, *inner], 4]:
            return f"nested {inner}"
        case _:
            return f"other {type(v).__name__}"


for v in [None, True, False, 0, 0.0, -1, "hello", 1.5, 7, 2.5, "x", (1, 2), [1, 2], {"a": 1, "b": 9}, {"type": "node", "x": 1, "y": 2},
          [1, [2, 3, 3], 4], [1, [2], 4], {1, 2}]:
    print(literal(v))


def http(status):
    match status:
        case 200 | 201 | 204:
            return "ok"
        case 301 | 302 as code:
            return f"redirect {code}"
        case 400 | 404:
            return "client error"
        case code if 500 <= code < 600:
            return f"server error {code}"
        case _:
            return "?"


print([http(s) for s in [200, 204, 302, 404, 503, 999]])
color = "red"
match color:
    case "red" | "green" as c:
        print("traffic", c)
x = (1, "a", [True])
match x:
    case (int(n), str() as s, [bool(flag)]):
        print(n, s, flag)
match {"k": [1, 2, 3]}:
    case {"k": [first, *_]}:
        print("first", first)
match 5:
    case value:
        print("captured", value)
print(value)
