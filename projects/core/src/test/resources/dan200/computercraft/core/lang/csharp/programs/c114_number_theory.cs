using System;
using System.Collections.Generic;
using System.Linq;
using System.Numerics;

class Program
{
    static IEnumerable<int> Sieve(int n)
    {
        var composite = new bool[n + 1];
        for (int i = 2; i <= n; i++)
        {
            if (composite[i]) continue;
            yield return i;
            for (long j = (long)i * i; j <= n; j += i) composite[j] = true;
        }
    }

    static long Gcd(long a, long b) => b == 0 ? Math.Abs(a) : Gcd(b, a % b);

    static List<(long Prime, int Exp)> Factor(long n)
    {
        var res = new List<(long, int)>();
        for (long p = 2; p * p <= n; p++)
        {
            int e = 0;
            while (n % p == 0) { n /= p; e++; }
            if (e > 0) res.Add((p, e));
        }
        if (n > 1) res.Add((n, 1));
        return res;
    }

    static long ModPow(long b, long e, long m)
    {
        long r = 1;
        b %= m;
        while (e > 0)
        {
            if ((e & 1) == 1) r = r * b % m;
            b = b * b % m;
            e >>= 1;
        }
        return r;
    }

    static void Main()
    {
        var primes = Sieve(100).ToList();
        Console.WriteLine(primes.Count + " " + string.Join(",", primes.TakeLast(5)) + " " + primes.Sum());
        Console.WriteLine(Gcd(1071, 462) + " " + Gcd(-48, 18) + " " + 1071L * 462 / Gcd(1071, 462));
        foreach (var n in new long[] { 360, 97, 1001, 9_999_999_967, 600851475143 })
            Console.WriteLine(n + " = " + string.Join(" * ", Factor(n).Select(f => f.Exp > 1 ? $"{f.Prime}^{f.Exp}" : f.Prime.ToString())));
        Console.WriteLine(ModPow(2, 1_000_000, 1_000_000_007) + " " + ModPow(7, 222, 1000));
        var fact = BigInteger.One;
        for (int i = 2; i <= 40; i++) fact *= i;
        Console.WriteLine(fact + " " + fact.ToString().Length + " " + BigInteger.Pow(2, 100) + " " + BigInteger.ModPow(3, 200, 1000007));
        var perfect = Enumerable.Range(2, 600).Where(n => Enumerable.Range(1, n / 2).Where(d => n % d == 0).Sum() == n);
        Console.WriteLine(string.Join(",", perfect));
        var collatz = Enumerable.Range(1, 30).Select(start => { long x = start; int steps = 0; while (x != 1) { x = x % 2 == 0 ? x / 2 : 3 * x + 1; steps++; } return (start, steps); }).MaxBy(p => p.steps);
        Console.WriteLine(collatz);
        Console.WriteLine(Convert.ToString(1000, 2) + " " + Convert.ToString(255, 16) + " " + Convert.ToInt32("777", 8) + " " + Convert.ToInt64("ff", 16));
    }
}
