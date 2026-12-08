using System;

class Program
{
    static long Pow(long b, int e, long mod)
    {
        long r = 1;
        b %= mod;
        while (e > 0)
        {
            if ((e & 1) == 1) r = r * b % mod;
            b = b * b % mod;
            e >>= 1;
        }
        return r;
    }

    static void Main()
    {
        long a = 9_000_000_000_000_000_000;
        long b = 1_234_567_890_123;
        Console.WriteLine(a + b);
        Console.WriteLine(a / b + " " + a % b);
        Console.WriteLine(Pow(2, 62, long.MaxValue) + " " + Pow(3, 200, 1_000_000_007));
        Console.WriteLine(long.MaxValue - a + " " + (a * 2));
        Console.WriteLine((a >> 10) + " " + (b << 20) + " " + (a & 0xFFFF) + " " + (~b));
        ulong u = 18_000_000_000_000_000_000;
        Console.WriteLine(u + " " + (u / 1000) + " " + (u > (ulong)a));
        Console.WriteLine(Math.Abs(-b) + " " + Math.Max(a, b) + " " + long.Parse("-9223372036854775808"));
        Console.WriteLine((int)(b % 1000) + " " + (double)b + " " + (b * 1.5));
        Console.WriteLine(unchecked(long.MaxValue + 1) + " " + (0L - long.MaxValue));
    }
}
