print({5, 3, 1}, {10, 20, 30, 40}, {100, 1, 50}, {-1, -2, 3}, {7, 15, 23, 31}, set(range(20, 0, -3)))
print({1.5, 2.5, 0.5}, {(1, 2), (3, 4), (0, 0)}, {True, 2, 3.0}, {0, False}, {1, 1.0, True})
s = set()
for i in [33, 1, 65, 97, 9, 17, 25]:
    s.add(i)
print(s, sorted(s), len(s))
s.discard(65)
s.add(129)
print(s)
a = {1, 2, 3, 4, 5}
b = {4, 5, 6, 7}
print(a | b, a & b, a - b, b - a, a ^ b, a.union(b, {100}), a.intersection(b), a.difference(b), a.symmetric_difference(b))
print(a.issubset(range(10)), a.isdisjoint({8, 9}), {1, 2}.issuperset([1]), a == {5, 4, 3, 2, 1}, a != b)
c = a.copy()
c.update([10, 11], {12})
c.intersection_update(range(5, 13))
print(c)
c.difference_update([10])
c.symmetric_difference_update({5, 99})
print(c, c.pop(), c)
f = frozenset([3, 1, 2])
print(f, f | {9}, hash(f) == hash(frozenset([1, 2, 3])), {f: "frozen"}, frozenset())
print(set("abcabc") == {"a", "b", "c"}, sorted(set("mississippi")))
print({x * x for x in range(-5, 6)}, set([(i, i % 2) for i in range(4)]))
d = {}
for word in "the quick brown fox jumps over the lazy dog the end".split():
    d[word] = d.get(word, 0) + 1
print(d)
print(sorted(d.items(), key=lambda kv: (-kv[1], kv[0])))
print(list(d)[:3], d.keys() & {"the", "cat"}, sorted({k for k in d.keys() if len(k) == 3}))
inv = {v: k for k, v in {"a": 1, "b": 2, "c": 1}.items()}
print(inv)
dd = dict(zip("abc", range(3)))
dd.update(b=10)
del dd["a"]
dd["a"] = 0
print(dd, list(dd.values()), dd.pop("zz", "missing"), dd.popitem(), dd)
print({1: "int", 1.0: "float", True: "bool"}, {(1, 2): "t", (1, 2.0): "t2"}, {None: 0, "None": 1})
nested = {"x": {"y": {"z": 1}}}
nested["x"]["y"]["w"] = 2
print(nested, nested["x"]["y"].get("z"), len(nested["x"]))
print({**{"a": 1}, "b": 2, **{"a": 3}}, dict(**{"k": 1}), {k: v for k, v in [("p", 1), ("q", 2)] if v > 1})
counts = {}
for ch in "hello world":
    counts.setdefault(ch, []).append(ch)
print({k: len(v) for k, v in counts.items()})
print(sorted({3: "c", 1: "a", 2: "b"}), sorted({3: "c", 1: "a"}.items()), max({1: "z", 5: "a"}), min({"b": 1, "a": 2}))
od = {}
od["z"] = 1
od["a"] = 2
od["m"] = 3
del od["a"]
od["a"] = 4
print(od, list(reversed(od)), list(od.items())[-1])
big = {i: i * i for i in range(1000)}
for i in range(0, 1000, 2):
    del big[i]
print(len(big), list(big.items())[:3], sum(big.values()))
print(dict.fromkeys(range(3)), {}.get("a", []), "x" in {"x": None}, dict([(1, 2), [3, 4]]))
s2 = {1000000, 2000000, 3}
print(s2, {2**61 - 1, 2**61, 5}, {-5, 5, -10}, {1e16, 2.0, 3})
