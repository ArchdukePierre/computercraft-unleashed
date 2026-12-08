using System;
using System.Collections.Generic;
using System.Linq;

class Program
{
    static (string, int)[] Pairs() => new[] { ("b", 2), ("a", 2), ("c", 1) };

    static void Main()
    {
        var sorted = Pairs().OrderBy(p => p.Item2).ThenBy(p => p.Item1).ToArray();
        Console.WriteLine(string.Join(" ", sorted.Select(p => $"{p.Item1}{p.Item2}")));
        var dict = new Dictionary<(int, int), string> { [(0, 0)] = "origin", [(1, 2)] = "point" };
        Console.WriteLine(dict[(1, 2)] + " " + dict.ContainsKey((2, 1)));
        (int x, int y) a = (3, 4);
        var b = a;
        b.x = 10;
        Console.WriteLine($"{a} {b} {a.x + b.y}");
        var t3 = (1, "two", 3.0, '4', true, 6L);
        Console.WriteLine(t3);
        Console.WriteLine(t3.Item4 + " " + t3.Item6);
        var nameAge = (Name: "Zed", Age: 40);
        var (n, age) = nameAge;
        Console.WriteLine($"{n} is {age}");
        Console.WriteLine((1, 2).CompareTo((1, 3)) + " " + ((1, 2) != (2, 1)));
        var swapped = Swap((1, "x"));
        Console.WriteLine(swapped);
    }

    static (T2, T1) Swap<T1, T2>((T1, T2) t) => (t.Item2, t.Item1);
}
