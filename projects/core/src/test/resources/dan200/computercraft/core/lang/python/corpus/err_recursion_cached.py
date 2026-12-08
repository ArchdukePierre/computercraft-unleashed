from functools import cache


@cache
def deep(n):
    return 0 if n == 0 else 1 + deep(n - 1)


print(deep(400))
print(deep(900))
