from collections import defaultdict, namedtuple
from dataclasses import dataclass, field
from typing import Optional
import json
import math

Item = namedtuple("Item", "name count slot")


@dataclass(order=True)
class Stack:
    count: int
    name: str = field(compare=False)
    tags: list = field(default_factory=list, compare=False, repr=False)

    def split(self, n: int) -> "Stack":
        if n > self.count:
            raise ValueError(f"cannot take {n} from {self.count}")
        self.count -= n
        return Stack(n, self.name)


class Inventory:
    SIZE = 16

    def __init__(self):
        self.slots: list[Optional[Stack]] = [None] * self.SIZE

    def add(self, name, count):
        for i, s in enumerate(self.slots):
            if s is not None and s.name == name and s.count < 64:
                take = min(64 - s.count, count)
                s.count += take
                count -= take
                if not count:
                    return i
        for i, s in enumerate(self.slots):
            if s is None:
                self.slots[i] = Stack(min(count, 64), name)
                count -= self.slots[i].count
                if count <= 0:
                    return i
        raise OverflowError("inventory full")

    def __iter__(self):
        return (s for s in self.slots if s)

    def __len__(self):
        return sum(1 for _ in self)

    def __repr__(self):
        return f"Inventory({len(self)} stacks)"


inv = Inventory()
print(inv.add("cobblestone", 100), inv.add("dirt", 3), inv.add("cobblestone", 30))
print(inv, sorted(inv), max(inv))
totals = defaultdict(int)
for s in inv:
    totals[s.name] += s.count
print(dict(totals), json.dumps(totals, sort_keys=True))
a = inv.slots[0].split(10)
print(a, inv.slots[0])
try:
    inv.slots[1].split(1000)
except ValueError as e:
    print("error:", e)
items = [Item(s.name, s.count, i) for i, s in enumerate(inv.slots) if s]
print(items[0], items[0]._asdict(), items[-1].slot)
print(f"{math.pi:8.3f}|{1/3:.5%}|{12345678:_}|{'x':^7}|{-42:+05d}|{3.0:g}|{1e-7:g}|{255:08b}")
grid = [[(x * y) % 10 for x in range(5)] for y in range(4)]
print("\n".join(" ".join(map(str, row)) for row in grid))
print(*zip(*grid), sep="\n")
print(divmod(-7, 2), -7 // 2, -7 % 2, round(-0.5), round(1.5), int("-0"), 0.1 + 0.2 == 0.3, math.isclose(0.1 + 0.2, 0.3))
words = "the quick brown fox jumps over the lazy dog".split()
print(sorted(set(words), key=lambda w: (-len(w), w)))
print({w: words.count(w) for w in words if words.count(w) > 1})
print(list(enumerate("abc", start=1)), list(reversed(range(3))), list(filter(None, [0, 1, "", "a", None])))
inv.add("sand", 10 ** 4)
