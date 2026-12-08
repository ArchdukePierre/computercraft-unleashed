def f(a, b=2, *, c, d=4):
    return a, b, c, d


def g(a, /, b, **kw):
    return a, b, kw


def h(x):
    return x


class K:
    def m(self, p, q=1):
        return p, q


tests = [
    lambda: f(1, c=3), lambda: f(1, 2, 3, c=3), lambda: f(1, 2, 3), lambda: f(), lambda: f(1), lambda: f(1, c=3, e=5),
    lambda: f(1, 2, a=1, c=3), lambda: g(1, 2, a=3), lambda: g(a=1, b=2), lambda: h(1, x=2), lambda: h(1, 2, x=3),
    lambda: h(y=1), lambda: h(1, 2), lambda: K().m(), lambda: K().m(1, 2, 3), lambda: K().m(1, p=2), lambda: K.m(1),
    lambda: f(1, 2, 3, 4, c=1), lambda: f(1, 2, 3, c=1, d=2), lambda: h(), lambda: f(1, 2, 3, x=1),
]
for t in tests:
    try:
        print(t())
    except TypeError as e:
        print("TypeError:", e)
