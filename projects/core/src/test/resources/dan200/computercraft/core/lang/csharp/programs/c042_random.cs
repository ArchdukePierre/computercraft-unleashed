using System;
using System.Linq;

class Program
{
    static void Main()
    {
        var r = new Random(42);
        Console.WriteLine(string.Join(" ", Enumerable.Range(0, 8).Select(_ => r.Next(100))));
        Console.WriteLine(r.Next() + " " + r.Next(5, 10) + " " + r.NextDouble().ToString("F6"));
        var r2 = new Random(42);
        Console.WriteLine(r2.Next(100));
        var deck = Enumerable.Range(1, 10).ToArray();
        var r3 = new Random(7);
        r3.Shuffle(deck);
        Console.WriteLine(string.Join(",", deck));
        var r4 = new Random(-123);
        Console.WriteLine(r4.Next(int.MinValue, int.MaxValue) + " " + r4.NextInt64(1000000000000L));
        var bytes = new byte[5];
        new Random(1).NextBytes(bytes);
        Console.WriteLine(string.Join(",", bytes));
    }
}
