import math
import random
import statistics
import struct
from fractions import Fraction

print(2 ** 200, -(3 ** 75), 10 ** 30 // 7, 10 ** 30 % 7, (2 ** 64) * (2 ** 64), 12345678901234567890 * 98765432109876543210)
print(int("9" * 40) + 1, hex(2 ** 70), bin(-(2 ** 33)), oct(8 ** 20), (2 ** 100).bit_length(), int("zz", 36), int("-0b1010", 0))
print(f"{2 ** 64:,}", f"{-(10 ** 20):_}", f"{10 ** 25:e}", f"{2 ** 53 + 1:.3e}", str(2 ** 63), repr(-(2 ** 63)))
print(1e300 * 1e300, -1e300 * 1e300, float("nan") != float("nan"), math.inf > 10 ** 400, 10 ** 400 > 1e308)
print(0.1, 0.2, 0.30000000000000004, 1 / 3, 2 / 3, 1e22, 1e21, 1e16, 123456789.0, 1.5e-10, 5e-324, 1.7976931348623157e308)
print(round(0.5), round(1.5), round(2.5), round(-1.5), round(0.125, 2), round(0.375, 2), round(1.005, 2), round(123.456, -1))
print(math.floor(-2.5), math.ceil(-2.5), math.trunc(-2.7), int(-2.7), math.sqrt(2), math.hypot(3, 4), math.gcd(12, 18), math.lcm(4, 6))
print(math.factorial(25), math.comb(50, 25), math.perm(10, 3), math.isqrt(10 ** 20), math.log(100, 10), math.log2(1024), math.log10(0.001))
print(math.sin(math.pi / 6), math.cos(0), math.atan2(1, 1), math.degrees(math.pi), math.radians(180), math.exp(1), math.fsum([0.1] * 10))
print(sum([0.1] * 10), math.prod([1, 2, 3, 4]), math.copysign(1, -0.0), -0.0, abs(-0.0), 0.0 == -0.0, math.frexp(8.0), math.modf(3.25))
print(divmod(7.5, 2), divmod(-7.5, 2), 7.5 % -2, -7 // 2.0, 2 ** 0.5, (-8) ** (1 / 3), pow(10, -2), pow(-2, 3), 0 ** 0)
print(3 * 1.1, 1.1 + 2.2, 100 * 1.1, 0.1 * 3, 1 - 0.9, 4.35 * 100, 2.675 * 100, float(10 ** 16 + 1), int(1e20))
print(Fraction(3, 4) + Fraction(1, 6), Fraction("0.125"), Fraction(1, 3) * 3, float(Fraction(22, 7)), Fraction(5, 10).limit_denominator())
print(statistics.mean([1, 2, 3, 4]), statistics.median([5, 1, 3, 2]), statistics.mode([1, 2, 2, 3]), statistics.pstdev([2, 4, 4, 4, 5, 5, 7, 9]))
print(round(statistics.stdev([1.5, 2.5, 2.5, 2.75, 3.25, 4.75]), 6), statistics.variance([1, 2, 3, 4, 5]))
random.seed(42)
print(random.random(), random.randint(1, 100), random.choice("abcdef"), random.sample(range(100), 5), random.uniform(1, 2))
lst = list(range(10))
random.shuffle(lst)
print(lst, random.randrange(0, 100, 5), random.getrandbits(40), round(random.gauss(0, 1), 10), random.choices("ab", k=5))
print(struct.pack("<IhB", 1, -2, 255), struct.unpack(">HH", b"\x01\x02\x03\x04"), struct.calcsize("<idq"))
print(int.from_bytes(b"\xff\xfe", "little", signed=True), (1024).to_bytes(4, "big"), bytes([65, 66, 67]), bytearray(b"hi") + b"!")
b = b"Hello"
print(b[0], b[1:3], b.upper(), b.hex(), bytes.fromhex("48 69"), b.decode("ascii"), list(b"ab"), b"x" * 3, b.find(b"l"))
print(f"{3.14159:.2f} {2.5:.0f} {3.5:.0f} {1234.5:,.1f} {0.000123:.2e} {1e6:g} {1e-5:g} {123456789:g} {0.1:.20f}")
print(f"{42:x} {42:o} {42:b} {42:#X} {42:c} {-42:5d}| {42:<5d}| {42:^5d}| {42:=+6d} {3.5:%} {0.25:.1%}")
print(format(1234567.891, ",.2f"), format(-0.0, ".1f"), format(1e100, ".3g"), format(float("inf"), "f"), format(12, "08.3f"))
print("%d %i %u" % (1.9, -2.5, 3), "%5.1f%%" % 99.44, "%e" % 0.0, "%g %g" % (1e-4, 1e-5), "%10.4s|" % "abcdefg", "%-6r|" % "a")
