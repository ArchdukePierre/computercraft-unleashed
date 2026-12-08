import itertools
from itertools import (accumulate, chain, combinations, combinations_with_replacement, compress, count, cycle,
                       dropwhile, filterfalse, groupby, islice, pairwise, permutations, product, repeat, starmap,
                       takewhile, tee, zip_longest)
import operator
import heapq
import bisect

print(list(islice(count(), 5)), list(islice(count(10, 3), 4)), list(islice(count(1.5, 0.5), 3)))
print(list(islice(cycle("abc"), 8)), list(cycle([])))
print(list(repeat("x", 3)), list(islice(repeat(7), 4)), repeat(1, 2), count(5), count(2, 3))
print(list(accumulate([1, 2, 3, 4, 5])), list(accumulate([1, 2, 3, 4], operator.mul)))
print(list(accumulate([3, 1, 4, 1, 5], max)), list(accumulate([1, 2, 3], initial=100)), list(accumulate([])))
print(list(chain("ab", [1, 2], (3,))), list(chain.from_iterable(["xy", "z"])))
print(list(compress("ABCDEF", [1, 0, 1, 0, 1, 1])))
print(list(dropwhile(lambda x: x < 5, [1, 4, 6, 4, 1])), list(takewhile(lambda x: x < 5, [1, 4, 6, 4, 1])))
print(list(filterfalse(lambda x: x % 2, range(10))), list(filterfalse(None, [0, 1, "", "a", None])))
print(list(starmap(pow, [(2, 5), (3, 2), (10, 3)])))
print(list(islice("ABCDEFG", 2)), list(islice("ABCDEFG", 2, 4)), list(islice("ABCDEFG", 2, None)),
      list(islice("ABCDEFG", 0, None, 2)))
print(list(zip_longest("ABCD", "xy", fillvalue="-")), list(zip_longest([1, 2], [3])))
print(list(pairwise("ABCDE")), list(pairwise([1])))
print(list(product("AB", "xy")), list(product(range(2), repeat=3)))
print(list(permutations("ABC", 2)), len(list(permutations(range(5)))))
print(list(combinations("ABCD", 2)), list(combinations(range(4), 3)), list(combinations("AB", 3)))
print(list(combinations_with_replacement("ABC", 2)))
print([(k, list(g)) for k, g in groupby("AAAABBBCCDAABBB")])
print([(k, len(list(g))) for k, g in groupby(sorted(["apple", "avocado", "banana", "blueberry", "cherry"]), key=lambda s: s[0])])
groups = groupby([1, 1, 2, 3, 3, 3])
k1, g1 = next(groups)
k2, g2 = next(groups)
print(k1, list(g1), k2, list(g2))
a, b = tee(iter([1, 2, 3, 4]))
print(next(a), next(a), list(b), list(a))
x, y, z = tee("hi", 3)
print(list(x), list(y), list(z))
print(type(count()).__name__, type(chain()).__name__, type(groupby([])).__name__)
it = iter(range(10))
print(list(islice(it, 3)), next(it))

print(operator.add(2, 3), operator.sub(10, 4), operator.mul("ab", 3), operator.truediv(7, 2), operator.floordiv(7, 2))
print(operator.mod(17, 5), operator.pow(2, 8), operator.neg(5), operator.pos(-5), operator.abs(-3), operator.invert(5))
print(operator.lshift(1, 10), operator.rshift(1024, 3), operator.and_(12, 10), operator.or_(12, 10), operator.xor(12, 10))
print(operator.eq(1, 1.0), operator.ne(1, 2), operator.lt(1, 2), operator.le(2, 2), operator.gt(1, 2), operator.ge(3, 2))
print(operator.not_(0), operator.truth([]), operator.is_(None, None), operator.is_not(1, None))
print(operator.contains([1, 2, 3], 2), operator.getitem([1, 2, 3], 1), operator.countOf([1, 2, 1, 1], 1), operator.indexOf("abc", "c"))
lst = [1, 2, 3]
operator.setitem(lst, 0, 99)
operator.delitem(lst, 1)
print(lst, operator.concat([1], [2]), operator.index(7))
getter = operator.itemgetter(1)
multi = operator.itemgetter(0, 2)
print(getter("abc"), multi("abc"), getter, multi)
records = [("bob", 25), ("alice", 30), ("carol", 22)]
print(sorted(records, key=operator.itemgetter(1)), max(records, key=operator.itemgetter(1)))


class P:
    def __init__(self, name, age):
        self.name, self.age = name, age

    def greet(self, greeting, punct="!"):
        return f"{greeting}, {self.name}{punct}"


people = [P("zed", 40), P("amy", 31)]
print([p.name for p in sorted(people, key=operator.attrgetter("age"))], operator.attrgetter("name", "age")(people[0]))
print(operator.methodcaller("greet", "Hi")(people[1]), operator.methodcaller("greet", "Yo", punct="?")(people[0]))
print(operator.attrgetter("name"), operator.methodcaller("greet", "Hi"))
print(operator.iadd([1], [2]), operator.imul(3, 4), operator.__add__(1, 2), operator.length_hint([1, 2, 3]))

h = []
for v in [5, 1, 8, 3, 9, 2, 7]:
    heapq.heappush(h, v)
print(h, heapq.heappop(h), h)
print(heapq.heappushpop(h, 0), heapq.heapreplace(h, 10), h)
data = [9, 4, 7, 1, 8, 2, 6, 3, 5, 0]
heapq.heapify(data)
print(data, [heapq.heappop(data) for _ in range(len(data))])
print(heapq.nlargest(3, [5, 1, 8, 3, 9, 2]), heapq.nsmallest(2, [5, 1, 8, 3, 9, 2]))
print(heapq.nlargest(2, records, key=lambda r: r[1]), heapq.nsmallest(1, records, key=lambda r: r[1]))
print(list(heapq.merge([1, 4, 7], [2, 5, 8], [3, 6, 9])), list(heapq.merge(["a", "c"], ["b"], key=str.upper)))
tasks = []
heapq.heappush(tasks, (2, "write"))
heapq.heappush(tasks, (1, "plan"))
heapq.heappush(tasks, (3, "test"))
print([heapq.heappop(tasks)[1] for _ in range(3)])
try:
    heapq.heappop([])
except IndexError as e:
    print("IndexError", e)

grades = [60, 70, 80, 90]
print(bisect.bisect_left(grades, 70), bisect.bisect_right(grades, 70), bisect.bisect(grades, 75), bisect.bisect(grades, 100))
s = [1, 3, 5]
bisect.insort(s, 4)
bisect.insort_left(s, 3)
bisect.insort_right(s, 0)
print(s, bisect.bisect_left(s, 3, lo=3), bisect.bisect_right(s, 3, 0, 2))
print(bisect.bisect_left([("a", 1), ("c", 3)], "b", key=lambda t: t[0]))


def grade(score, breakpoints=[60, 70, 80, 90], grades="FDCBA"):
    return grades[bisect.bisect(breakpoints, score)]


print([grade(score) for score in [33, 99, 77, 70, 89, 90, 100]])
