using System;
using System.Collections.Generic;

class Program
{
    static (int Min, int Max, double Avg) Stats(List<int> xs)
    {
        int min = int.MaxValue, max = int.MinValue, sum = 0;
        foreach (var x in xs)
        {
            if (x < min) min = x;
            if (x > max) max = x;
            sum += x;
        }
        return (min, max, (double)sum / xs.Count);
    }

    static void Main()
    {
        var s = Stats(new List<int> { 4, 8, 15, 16, 23, 42 });
        Console.WriteLine(s);
        Console.WriteLine($"{s.Min} {s.Max} {s.Avg:F2}");
        var (lo, hi, _) = s;
        Console.WriteLine(lo + hi);
        var t = (Name: "x", Value: 1.5);
        Console.WriteLine(t.Name + t.Value);
        int a = 1, b = 2;
        (a, b) = (b, a);
        Console.WriteLine($"{a} {b}");
        var pairs = new List<(string, int)> { ("a", 2), ("b", 1) };
        pairs.Sort((x, y) => x.Item2.CompareTo(y.Item2));
        foreach (var (k, v) in pairs) Console.Write(k + v + " ");
        Console.WriteLine();
        Console.WriteLine((1, 2) == (1, 2));
        Console.WriteLine((1, "a").Equals((1, "b")));
        var nested = (1, (2, 3));
        Console.WriteLine(nested.Item2.Item1);
        Console.WriteLine(nested);
    }
}
