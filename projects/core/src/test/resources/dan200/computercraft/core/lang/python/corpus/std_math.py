import math

print(math.pi, math.e, math.tau)
print(math.inf, -math.inf, math.nan)
print(math.floor(3.7), math.floor(-3.2), math.ceil(3.2), math.ceil(-3.7), math.trunc(-3.9))
print(type(math.floor(2.5)).__name__, math.floor(10**20 + 0.0))
print(math.fabs(-2), math.sqrt(16), math.sqrt(2), math.isqrt(10**30 + 12345))
print(math.exp(0), math.exp(1), math.log(math.e), math.log(100, 10), math.log(8, 2))
print(math.log2(1024), math.log10(1000), math.log1p(0), math.expm1(0))
print(math.log(10**100), math.log10(10**50), math.log2(2**200))
print(math.pow(2, 10), math.pow(2, -1), math.pow(4, 0.5))
print(math.sin(0), math.cos(0), math.tan(0), math.asin(1), math.acos(1), math.atan(1))
print(math.atan2(1, 1), math.atan2(-1, -1), math.atan2(0, -1))
print(math.degrees(math.pi), math.radians(180), math.hypot(3, 4), math.hypot(1, 2, 2))
print(math.dist((0, 0), (3, 4)), math.dist([1, 1, 1], [2, 2, 2]))
print(math.copysign(3, -0.0), math.copysign(-2, 1), math.fmod(7, 3), math.fmod(-7, 3), math.remainder(7, 3))
print(math.frexp(8.0), math.frexp(0.1), math.ldexp(0.5, 4), math.modf(3.25), math.modf(-2.5))
print(math.isfinite(1.0), math.isinf(math.inf), math.isnan(math.nan), math.isnan(1.0))
print(math.isclose(1.0, 1.0 + 1e-10), math.isclose(1.0, 1.1), math.isclose(0, 1e-12, abs_tol=1e-9))
print(math.factorial(0), math.factorial(5), math.factorial(25))
print(math.comb(10, 3), math.comb(52, 5), math.comb(5, 7), math.perm(5, 2), math.perm(5), math.perm(3, 5))
print(math.gcd(12, 18), math.gcd(0, 0), math.gcd(-4, 6), math.gcd(), math.gcd(12, 18, 27))
print(math.lcm(4, 6), math.lcm(), math.lcm(3, 5, 7), math.lcm(0, 5))
print(math.prod([1, 2, 3, 4]), math.prod([]), math.prod([2.5, 2]), math.prod(range(1, 6), start=10))
print(math.fsum([0.1] * 10), sum([0.1] * 10), math.fsum([1e100, 1.0, -1e100]))
print(round(math.erf(0.5), 12), round(math.erfc(0.5), 12), round(math.gamma(5.5), 9), round(math.lgamma(10.5), 9))
print(math.gamma(5), math.gamma(1), math.lgamma(1), math.lgamma(2))
print(math.nextafter(1.0, 2.0), math.nextafter(1.0, 0.0), math.ulp(1.0), math.ulp(0.0))
print(math.floor(-0.5), math.ceil(-0.5), math.trunc(2.5), math.sqrt(0.0), math.sqrt(-0.0))
print(math.sinh(0), math.cosh(0), math.tanh(0), math.asinh(0), math.acosh(1), math.atanh(0))

for bad in [lambda: math.sqrt(-1), lambda: math.log(0), lambda: math.log(-1), lambda: math.acos(2),
            lambda: math.factorial(-1), lambda: math.factorial(2.5), lambda: math.exp(1000),
            lambda: math.isqrt(-1), lambda: math.comb(-1, 2), lambda: math.floor("x"), lambda: math.fmod(1, 0),
            lambda: math.pow(0, -1), lambda: math.ldexp(1.0, 100000), lambda: math.gcd(1.5, 2)]:
    try:
        print(bad())
    except Exception as e:
        print(type(e).__name__, e)


class Num:
    def __float__(self):
        return 2.25

    def __index__(self):
        return 7


print(math.sqrt(Num()), math.factorial(Num()), math.floor(Num()) if hasattr(Num, "__floor__") else "no floor")


class Fl:
    def __floor__(self):
        return "floored"

    def __ceil__(self):
        return "ceiled"

    def __trunc__(self):
        return "truncated"


print(math.floor(Fl()), math.ceil(Fl()), math.trunc(Fl()))
print(math.floor(True), math.ceil(7), math.isqrt(True), math.factorial(True))
print(math.inf > 10**400, -math.inf < -10**400, math.inf == math.inf, math.nan == math.nan)
print(math.isclose(math.sin(math.pi), 0, abs_tol=1e-15), math.cos(math.pi))
print(f"{math.pi:.10f} {math.e:.3e} {math.sqrt(2):g}")
