def countdown(n):
    if n == 0:
        return "done"
    return countdown(n - 1)


print(countdown(500))


def forever(x):
    return forever(x + 1)


try:
    forever(0)
except RecursionError as e:
    print("caught:", e)


class Node:
    def __init__(self):
        self.child = self

    def __repr__(self):
        return f"Node({self.child!r})"


try:
    repr(Node())
except RecursionError as e:
    print("caught repr:", type(e).__name__)


def a(n):
    return b(n + 1)


def b(n):
    return a(n + 1)


a(0)
