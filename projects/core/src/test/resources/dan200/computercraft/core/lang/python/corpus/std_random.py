import random

random.seed(42)
print([random.random() for _ in range(5)])
print([random.randint(1, 100) for _ in range(10)])
print([random.randrange(10) for _ in range(10)])
print([random.randrange(5, 50, 5) for _ in range(5)], random.randrange(-10, -1), random.randrange(100, 0, -7))
print(random.choice("abcdefg"), random.choice([10, 20, 30]), random.choice(range(1000)))
deck = list(range(20))
random.shuffle(deck)
print(deck)
print(random.sample(range(100), 10))
print(random.sample(["red", "green", "blue", "cyan"], k=2))
print(random.sample(range(10000), 30))
print(random.uniform(1, 10), random.triangular(), random.triangular(0, 10, 2))
print(random.gauss(0, 1), random.gauss(5, 2), random.normalvariate(0, 1))
print(random.expovariate(1.5), random.lognormvariate(0, 0.5), random.vonmisesvariate(1, 4))
print(random.gammavariate(2.5, 1.0), random.gammavariate(0.5, 2.0), random.gammavariate(1.0, 3.0))
print(random.betavariate(2, 3), random.paretovariate(3), random.weibullvariate(1, 2))
print(random.getrandbits(1), random.getrandbits(16), random.getrandbits(32), random.getrandbits(100))
print(random.choices("abc", k=8))
print(random.choices(["x", "y", "z"], weights=[10, 1, 1], k=6))
print(random.choices(range(5), cum_weights=[1, 2, 3, 4, 100], k=5))
print(random.sample(["a", "b", "c"], k=4, counts=[1, 2, 2]))
print(random.randbytes(6))

for seed in [0, 1, 123456789, 2**64 + 5, -7, "hello", b"bytes", 3.5, True]:
    random.seed(seed)
    print(repr(seed), random.random(), random.randint(0, 10**12))

r1 = random.Random(2024)
r2 = random.Random(2024)
print(r1.random() == r2.random(), r1.randint(1, 6), r2.randint(1, 6))
state = r1.getstate()
a = [r1.random() for _ in range(3)]
r1.setstate(state)
b = [r1.random() for _ in range(3)]
print(a == b, len(state), state[0], len(state[1]), state[2])
print(type(r1).__name__, isinstance(r1, random.Random))

random.seed(7)
x = random.random()
random.seed(7)
print(x == random.random())

for bad in [lambda: random.randrange(0), lambda: random.randrange(10, 5), lambda: random.randint(5, 1),
            lambda: random.choice([]), lambda: random.sample([1, 2], 3), lambda: random.randrange(1, 10, 0),
            lambda: random.choices([1, 2], weights=[1], k=2), lambda: random.getrandbits(-1),
            lambda: random.gammavariate(-1, 1)]:
    try:
        print(bad())
    except Exception as e:
        print(type(e).__name__, e)


class Dice(random.Random):
    def roll(self):
        return self.randint(1, 6)


d = Dice(99)
print([d.roll() for _ in range(12)])
