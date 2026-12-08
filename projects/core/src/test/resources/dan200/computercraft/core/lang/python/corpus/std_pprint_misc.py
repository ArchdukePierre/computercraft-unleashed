import calendar
import cmath
import inspect
import pprint
import threading
import uuid
from collections import OrderedDict, defaultdict, Counter, deque
from dataclasses import dataclass, field

data = {"name": "turtle", "inventory": [{"item": "minecraft:cobblestone", "count": 64}, {"item": "minecraft:torch", "count": 12}],
        "position": (10, 64, -20), "slots": {7, 64, 1}, "fuel": 9001, "nested": {"a": {"b": {"c": [1, 2, 3] * 10}}}}
pprint.pprint(data)
pprint.pprint(data, width=40, depth=2)
pprint.pprint(list(range(40)), compact=True)
print(pprint.pformat({"z": 1, "a": 2}), pprint.pformat({"z": 1, "a": 2}, sort_dicts=False))
pprint.pprint(OrderedDict([("x", 1), ("y", [1, 2, 3])]))
pprint.pprint(defaultdict(list, {"k": list(range(30))}))
pprint.pprint(Counter("abracadabra" * 5))
pprint.pprint(deque(range(30), maxlen=40))
pprint.pprint("a long string " * 10)
pprint.pp({"b": 1, "a": 2})


@dataclass
class Item:
    name: str
    tags: list = field(default_factory=list)


pprint.pprint([Item("pick", ["tool", "iron"] * 5), Item("x")])
print(pprint.saferepr([1, 2, {"a": 3}]), pprint.isreadable([1, 2]), pprint.isrecursive([1]))
r = [1, 2]
r.append(r)
print(pprint.isrecursive(r))

print(calendar.isleap(2024), calendar.isleap(1900), calendar.leapdays(2000, 2025), calendar.weekday(2024, 1, 1), calendar.monthrange(2024, 2))
print(calendar.month(2024, 2))
print(calendar.monthcalendar(2023, 10), calendar.day_name[0], calendar.month_abbr[12], calendar.timegm((2020, 1, 1, 0, 0, 0)))

print(cmath.sqrt(-1), cmath.sqrt(4), cmath.phase(-1), cmath.polar(1j), abs(cmath.exp(1j * cmath.pi) + 1) < 1e-15, cmath.isclose(1 + 1j, 1 + 1j))


def sample(a, b=2, *args, c, d=4, **kw):
    pass


def typed(x: int, y: str = "s") -> bool:
    return True


class K:
    def __init__(self, p, q=1):
        pass

    def method(self, z):
        pass


print(inspect.signature(sample), inspect.signature(typed), inspect.signature(K), inspect.signature(K(1).method))
print(inspect.isfunction(sample), inspect.isclass(K), inspect.ismethod(K(1).method), inspect.getdoc(K), inspect.cleandoc("  a\n    b\n  c"))
print(sample.__defaults__, sample.__kwdefaults__, typed.__defaults__, [n for n, _ in inspect.getmembers(K) if not n.startswith("_")])

results = []
t = threading.Thread(target=lambda n: results.append(n * 2), args=(21,))
t.start()
t.join()
lock = threading.Lock()
with lock:
    print("locked", lock.locked())
print(results, t.is_alive(), threading.current_thread().name, threading.active_count())

u = uuid.UUID("12345678-1234-5678-1234-567812345678")
print(u, repr(u), u.hex, u.int, u.version, u.variant, uuid.NAMESPACE_DNS, len(str(uuid.uuid4())), uuid.uuid4().version)
