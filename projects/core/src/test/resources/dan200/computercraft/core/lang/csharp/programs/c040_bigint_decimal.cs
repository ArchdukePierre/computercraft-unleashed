using System;
using System.Numerics;

class Program
{
    static BigInteger Factorial(int n)
    {
        BigInteger r = 1;
        for (int i = 2; i <= n; i++) r *= i;
        return r;
    }

    static void Main()
    {
        Console.WriteLine(Factorial(30));
        var big = BigInteger.Parse("123456789012345678901234567890");
        Console.WriteLine(big * 2 + 1);
        Console.WriteLine(BigInteger.Pow(2, 100));
        Console.WriteLine(big % 97 + " " + (big / 1000000007) + " " + (-big).Sign);
        Console.WriteLine(BigInteger.GreatestCommonDivisor(Factorial(20), BigInteger.Pow(6, 10)));
        decimal price = 19.99m;
        decimal qty = 3;
        decimal subtotal = price * qty;
        decimal tax = Math.Round(subtotal * 0.0825m, 2);
        Console.WriteLine($"{subtotal} {tax} {subtotal + tax}");
        Console.WriteLine(1m / 3m + 1m / 3m + 1m / 3m);
        Console.WriteLine(decimal.Parse("123.4500") + " " + (0.1m + 0.2m == 0.3m) + " " + (0.1 + 0.2 == 0.3));
        Console.WriteLine(Math.Round(2.345m, 2) + " " + Math.Round(2.355m, 2) + " " + decimal.Round(-2.5m) + " " + Math.Floor(-1.5m));
        Console.WriteLine((int)12.99m + " " + (double)0.1m + " " + (decimal)1.0 / 8);
        Console.WriteLine(100m.ToString("C") + " " + 1234.5m.ToString("N2") + " " + 0.075m.ToString("P1"));
    }
}
