def counter(n):
    i = 0
    while i < n:
        received = yield i
        if received is not None:
            i = received
        else:
            i += 1
    return "done"


g = counter(10)
print(next(g), next(g), g.send(7), next(g), next(g))
try:
    next(g)
except StopIteration as e:
    print("stop", e.value)


def delegator():
    result = yield from counter(3)
    print("delegated result", result)
    yield "after"


print(list(delegator()))


def thrower():
    try:
        yield 1
        yield 2
    except ValueError as e:
        print("caught inside", e)
        yield "recovered"
    finally:
        print("generator finally")


t = thrower()
print(next(t), t.throw(ValueError("boom")))
t.close()


def closer():
    try:
        yield 1
    except GeneratorExit:
        print("got GeneratorExit")
        raise


c = closer()
next(c)
c.close()
print("closed")


def fib():
    a, b = 0, 1
    while True:
        yield a
        a, b = b, a + b


f = fib()
print([next(f) for _ in range(15)])


def take(n, it):
    for i, x in enumerate(it):
        if i >= n:
            return
        yield x


print(list(take(5, fib())), list(take(3, "abcdef")))
gen = (x * x for x in range(5) if x % 2 == 0)
print(gen.__class__.__name__, list(gen), list(gen))
nested = ((i, j) for i in range(3) for j in range(i))
print(list(nested))


def pipeline():
    nums = (n for n in range(20))
    evens = (n for n in nums if n % 2 == 0)
    squares = (n * n for n in evens)
    return list(squares)


print(pipeline())


def gen_with_return():
    yield 1
    return 2


def outer_gen():
    x = yield from gen_with_return()
    yield x * 10


print(list(outer_gen()))
print(sum(x for x in range(10)), any(x > 8 for x in range(10)), all(x < 5 for x in range(10)), max(x % 7 for x in range(20)))
print(sorted((x for x in [3, 1, 2]), reverse=True), tuple(x for x in "ab"), set(x % 3 for x in range(9)), dict((x, x * 2) for x in range(3)))


def infinite():
    n = 0
    while True:
        n += 1
        yield n


for v in infinite():
    if v > 3:
        break
    print("inf", v)

it = iter([1, 2, 3])
print(next(it), next(it), next(it), next(it, "end"))
calls = iter(lambda: len(it.__class__.__name__), 13)
print(next(calls))


def lazy_eval():
    print("started")
    yield 1


lg = lazy_eval()
print("created")
print(next(lg))
gl = (print("eager iter") or [1, 2])
gen2 = (x for x in gl)
print(list(gen2))


class Tree:
    def __init__(self, value, children=()):
        self.value = value
        self.children = list(children)

    def __iter__(self):
        yield self.value
        for child in self.children:
            yield from child


tree = Tree(1, [Tree(2, [Tree(4)]), Tree(3)])
print(list(tree), sum(tree))


def stateful():
    total = 0
    while True:
        x = yield total
        if x is None:
            break
        total += x


s = stateful()
next(s)
for v in [5, 10, 15]:
    print(s.send(v))
try:
    s.send(None)
except StopIteration:
    print("finished")
