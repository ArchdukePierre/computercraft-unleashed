lst = [3, 1, 4, 1, 5, 9, 2, 6]
print(lst, len(lst), lst[0], lst[-1], lst[2:5], lst[::-1], lst[::3])
lst.append(7)
lst.extend([8, 9])
lst.insert(0, 0)
print(lst, lst.pop(), lst.pop(0), lst.index(5), lst.count(1))
lst.remove(1)
lst.sort()
print(lst)
lst.sort(reverse=True)
print(lst)
lst.reverse()
print(lst, sorted([3, 1, 2]), sorted("bca"), sorted([3, 1, 2], reverse=True))
words = ["banana", "Apple", "cherry", "date"]
print(sorted(words), sorted(words, key=str.lower), sorted(words, key=len), sorted(words, key=lambda w: (len(w), w)))
nums = [1, 2, 3, 4, 5]
nums[1:3] = [20, 30, 40]
print(nums)
del nums[0]
print(nums)
del nums[::2]
print(nums)
nums[:] = []
print(nums, [1, 2] + [3], [0] * 3, [[0] * 2] * 2)
t = (1, 2, 3)
print(t, t[1], t[1:], len(t), (1,), (), t + (4,), t * 2, t.index(2), t.count(1))
a, b, c = t
print(a, b, c)
first, *rest = [1, 2, 3, 4]
print(first, rest)
*init, last = [1, 2, 3]
print(init, last)
x, (y, z) = 1, (2, 3)
print(x, y, z)
d = {"a": 1, "b": 2}
d["c"] = 3
print(d, d["a"], d.get("z"), d.get("z", 0), len(d), "a" in d, "z" in d)
print(list(d.keys()), list(d.values()), list(d.items()))
for k, v in d.items():
    print(k, v)
print(d.pop("a"), d, d.setdefault("x", 10), d)
d.update({"y": 20}, z=30)
print(d)
del d["x"]
print(d, dict(a=1, b=2), dict([("k", "v")]), dict.fromkeys("ab", 0))
print({1: "one", 2: "two"} | {3: "three"}, {k: k * k for k in range(4)})
print(d.popitem(), d)
s = {3, 1, 2}
print(s, len(s), 1 in s, 5 in s, set(), set([1, 2, 2, 3]))
s.add(10)
s.discard(3)
print(s, s | {4}, s & {1, 2, 99}, s - {1}, s ^ {1, 100})
print({1, 2} <= {1, 2, 3}, {1, 2} < {1, 2}, {1, 2, 3} >= {1}, frozenset([1, 2]))
print(sorted({5, 3, 8}), {x % 3 for x in range(10)}, set("hello") == set("olleh"))
print([i * i for i in range(10) if i % 2 == 0], [(i, j) for i in range(3) for j in range(i)])
print(list(range(5)), list(range(2, 10, 3)), list(range(10, 0, -2)), range(5), len(range(0, 100, 7)))
print(list(enumerate("abc")), list(enumerate("ab", 1)), list(zip([1, 2, 3], "ab")), list(map(abs, [-1, 2])))
print(list(filter(None, [0, 1, "", "a"])), list(reversed([1, 2, 3])), any([0, 1]), all([1, 0]), any([]), all([]))
matrix = [[1, 2, 3], [4, 5, 6]]
print([list(row) for row in zip(*matrix)], [[r[i] for r in matrix] for i in range(3)])
print([1, 2, 3] == [1, 2, 3], [1, 2] < [1, 3], (1, 2) < (1, 2, 0), [1, [2, 3]] == [1, [2, 3]])
nested = {"list": [1, 2, {"deep": True}], "tuple": (1,), "none": None}
print(nested, str(nested), repr(nested))
print(list("abc"), tuple([1, 2]), list((1, 2)), list({"a": 1}), sum([[1], [2]], []))
