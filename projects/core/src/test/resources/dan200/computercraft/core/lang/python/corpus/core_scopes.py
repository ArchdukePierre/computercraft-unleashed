x = "global"


def read_global():
    return x


def shadow():
    x = "local"
    return x


def modify_global():
    global x
    x = "modified"


print(read_global(), shadow(), x)
modify_global()
print(x)


def outer():
    count = 0

    def bump():
        nonlocal count
        count += 1

    for _ in range(3):
        bump()
    return count


print(outer())


def unbound():
    try:
        print(y)
    except NameError as e:
        print(type(e).__name__, e)
    y = 1
    return y


print(unbound())


def unbound_local():
    try:
        z += 1
    except UnboundLocalError as e:
        print("UnboundLocalError:", e)
    z = 0


unbound_local()


class Scoped:
    a = 1
    b = a + 1
    items = [a * i for i in range(3)]

    def method(self):
        return a


print(Scoped.b, Scoped.items)
a = "module a"
print(Scoped().method())
funcs = []
for i in range(3):
    funcs.append(lambda: i)
print([f() for f in funcs])
funcs = []
for i in range(3):
    funcs.append(lambda i=i: i)
print([f() for f in funcs])
squares = [n * n for n in range(5)]
try:
    print(n)
except NameError as e:
    print("comprehension variable does not leak:", e)


def deleter():
    v = 1
    del v
    try:
        return v
    except UnboundLocalError as e:
        return str(e)


print(deleter())
g1 = 10
del g1
try:
    print(g1)
except NameError as e:
    print(e)


def make_counter():
    def counter():
        counter.calls += 1
        return counter.calls
    counter.calls = 0
    return counter


mc = make_counter()
mc()
mc()
print(mc.calls, mc.__name__)


def closure_chain():
    a = 1

    def level1():
        b = 2

        def level2():
            return a + b

        return level2

    return level1()()


print(closure_chain())
if True:
    inside_if = "visible"
print(inside_if)
for loop_var in range(3):
    pass
print(loop_var)
while_var = 0
while while_var < 2:
    while_var += 1
print(while_var)


def walrus_scope():
    data = [1, 2, 3, 4]
    if any((found := v) > 2 for v in data):
        return found
    return None


print(walrus_scope())
total = 0
nums = [1, 2, 3]
print([total := total + n for n in nums], total)


def keyword_only(*, a, b=2):
    return a, b


print(keyword_only(a=1), keyword_only(b=3, a=4))
print(globals()["x"], "read_global" in globals(), sorted(k for k in locals() if k.startswith("mak")))


def show_locals(p, q=5):
    r = p + q
    return sorted(locals().items())


print(show_locals(1))
exec("exec_var = 41 + 1")
print(exec_var, eval("exec_var * 2"), eval("p + 1", {"p": 10}))
