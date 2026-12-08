def greet(name, greeting="Hello"):
    return f"{greeting}, {name}!"

print(greet("Ann"), greet("Bob", "Hi"), greet(greeting="Yo", name="Cy"))

def variadic(a, *args, b=2, **kwargs):
    return (a, args, b, kwargs)

print(variadic(1), variadic(1, 2, 3), variadic(1, b=5, c=6), variadic(*[1, 2], **{"b": 3, "d": 4}))

def posonly(a, b, /, c, *, d):
    return a + b + c + d

print(posonly(1, 2, 3, d=4), posonly(1, 2, c=3, d=4))

def counter():
    count = 0
    def inc():
        nonlocal count
        count += 1
        return count
    return inc

c = counter()
print(c(), c(), c())

def make_adders():
    return [lambda x, i=i: x + i for i in range(3)]

print([f(10) for f in make_adders()])
late = [lambda: i for i in range(3)]
print([f() for f in late])

total = 0
def add_global(v):
    global total
    total += v

add_global(5)
add_global(7)
print(total)

def fact(n):
    return 1 if n <= 1 else n * fact(n - 1)

print(fact(10), fact(30))

def fib_gen(limit):
    a, b = 0, 1
    while a < limit:
        yield a
        a, b = b, a + b

print(list(fib_gen(100)), sum(fib_gen(1000)))

def deco(fn):
    def wrapper(*args, **kwargs):
        print("calling", fn.__name__)
        return fn(*args, **kwargs)
    return wrapper

@deco
def square(x):
    return x * x

print(square(7))

def repeat(times):
    def decorator(fn):
        def wrapper(*a):
            return [fn(*a) for _ in range(times)]
        return wrapper
    return decorator

@repeat(3)
def hi(n):
    return "hi" + str(n)

print(hi(1))

print((lambda x, y=2: x * y)(4), (lambda *a: sum(a))(1, 2, 3), (lambda **k: sorted(k))(b=1, a=2))
print(sorted([(1, "b"), (2, "a")], key=lambda p: p[1]))

def doc():
    """A docstring."""
    return doc.__doc__

print(doc(), doc.__name__, square.__name__, fact.__qualname__)

def gen_send():
    received = yield 1
    while received is not None:
        received = yield received * 2

g = gen_send()
print(next(g), g.send(5), g.send(10))
try:
    g.send(None)
except StopIteration:
    print("stopped")

def chain(*iterables):
    for it in iterables:
        yield from it

print(list(chain([1, 2], "ab", range(2))))

def outer():
    x = "outer"
    def middle():
        def inner():
            return x
        return inner()
    return middle()

print(outer())
squares = (n * n for n in range(5))
print(next(squares), list(squares))
print(sum(x for x in range(101)), max(len(w) for w in ["a", "abc", "ab"]))
