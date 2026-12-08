import statistics as st
from fractions import Fraction
import numbers

data = [2, 4, 4, 4, 5, 5, 7, 9]
print(st.mean(data), st.mean([1, 2, 3]), st.mean([1.5, 2.5, 3.5]), st.fmean(data), st.median(data), st.median([3, 1, 2]))
print(st.median_low(data), st.median_high(data), st.median_grouped([1, 2, 2, 3, 4, 4, 4, 4, 4, 5]), st.mode(data), st.multimode("aabbbcccc"))
print(st.pstdev(data), st.pvariance(data), st.stdev(data), st.variance(data), st.variance([1.5, 2.5, 2.5, 2.75, 3.25, 4.75]))
print(st.harmonic_mean([40, 60]), st.geometric_mean([54, 24, 36]), st.quantiles([1, 2, 3, 4, 5, 6, 7, 8, 9, 10]), st.quantiles(data, n=10, method="inclusive"))
print(st.mean([Fraction(1, 3), Fraction(2, 3)]), st.variance([Fraction(1, 2), Fraction(3, 2), Fraction(5, 2)]), st.mean([True, False, True, True]))
print(st.correlation([1, 2, 3, 4, 5], [2, 4, 5, 4, 5]), st.covariance([1, 2, 3], [1, 2, 3.5]), st.linear_regression([1, 2, 3, 4, 5], [1, 3, 2, 3, 5]))
nd = st.NormalDist(100, 15)
print(nd, nd.mean, nd.stdev, round(nd.cdf(130), 10), round(nd.inv_cdf(0.975), 6), round(nd.pdf(100), 10), nd + 5, nd * 2)
print(round(st.NormalDist(0, 1).overlap(st.NormalDist(1, 1)), 10), st.NormalDist.from_samples([1, 2, 3, 4, 5]).mean, nd.zscore(115))
for bad in [lambda: st.mean([]), lambda: st.variance([1]), lambda: st.mode([]), lambda: st.harmonic_mean([-1, 2])]:
    try:
        bad()
    except st.StatisticsError as e:
        print("StatisticsError:", e)

f = Fraction(3, 4)
print(f, repr(f), f + Fraction(1, 4), f * 2, f / 3, f - 1, -f, abs(-f), f ** 2, f ** -1, 2 ** Fraction(1, 2))
print(Fraction("3/7"), Fraction("1.25"), Fraction("-2e-2"), Fraction(0.5), Fraction(6, -4), Fraction(), Fraction(Fraction(1, 2), 3))
print(f == 0.75, f < 1, f > Fraction(2, 3), f + 0.25, 1 - f, f // Fraction(1, 3), f % Fraction(1, 3), divmod(Fraction(7, 2), 1))
print(Fraction(355, 113).limit_denominator(10), Fraction(3.141592653589793).limit_denominator(1000), Fraction(1, 3).as_integer_ratio())
print(round(Fraction(7, 2)), round(Fraction(5, 2)), round(Fraction(22, 7), 2), int(Fraction(-7, 2)), float(Fraction(1, 8)), hash(Fraction(1, 2)) == hash(0.5))
print(sorted([Fraction(1, 2), Fraction(1, 3), 0.4, 1]), sum([Fraction(1, 3)] * 3), f.numerator, f.denominator, bool(Fraction(0)))
print(isinstance(f, numbers.Rational), isinstance(1, numbers.Integral), isinstance(1.5, numbers.Real), isinstance(1.5, numbers.Integral), isinstance(1j, numbers.Complex))
try:
    Fraction(1, 0)
except ZeroDivisionError as e:
    print("ZeroDivisionError:", e)
try:
    Fraction("abc")
except ValueError as e:
    print("ValueError:", e)
