for i in range(3):
    if i == 0:
        print("zero")
    elif i == 1:
        print("one")
    else:
        print("other", i)

n = 0
while n < 5:
    n += 1
    if n == 2:
        continue
    if n == 4:
        break
    print("n", n)
else:
    print("never")

for i in range(3):
    pass
else:
    print("for-else ran", i)

for x in [1, 2, 3]:
    if x == 2:
        break
else:
    print("not printed")

count = 0
while count < 3:
    count += 1
else:
    print("while-else", count)

total = 0
for i in range(1, 101):
    total += i
print(total)

for i in range(10, 0, -3):
    print(i, end=" ")
print()

for ch in "hey":
    print(ch, end="")
print()

for k in {"b": 1, "a": 2}:
    print(k, end=",")
print()

result = [x if x % 2 else -x for x in range(6)]
print(result)
print("yes" if 3 > 2 else "no", "a" or "b", "" or "default", 0 and 1, 1 and 2, None or 0, not 0, not [])

def classify(v):
    match v:
        case 0:
            return "zero"
        case 1 | 2:
            return "small"
        case int(x) if x > 100:
            return "big " + str(x)
        case [a, b]:
            return f"pair {a} {b}"
        case [first, *others]:
            return f"seq {first} {others}"
        case {"type": t, **rest}:
            return f"dict {t} {rest}"
        case str() as s:
            return "string " + s
        case _:
            return "other"

for v in [0, 2, 500, 7, [1, 2], [1, 2, 3], {"type": "x", "k": 1}, "s", 3.5]:
    print(classify(v))

i = 0
while True:
    i += 1
    if i > 3:
        break
print("i", i)

for i in range(2):
    for j in range(3):
        if j == 1:
            continue
        print(i, j)

if (m := len("hello")) > 3:
    print("walrus", m)
values = [y for x in range(5) if (y := x * 2) > 4]
print(values, y)
