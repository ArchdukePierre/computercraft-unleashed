using System;
using System.Collections.Generic;
using System.Linq;

class Program
{
    static IEnumerable<int> Naturals()
    {
        for (int i = 1; ; i++)
        {
            Console.Write($"<{i}>");
            yield return i;
        }
    }

    static IEnumerable<T> Log<T>(IEnumerable<T> src, string tag)
    {
        foreach (var x in src)
        {
            Console.Write($"[{tag}{x}]");
            yield return x;
        }
    }

    static void Main()
    {
        var q = Log(Naturals().Where(n => n % 3 == 0), "w").Select(n => n * n).Take(3);
        Console.WriteLine("query built");
        foreach (var x in q) Console.Write($" {x} ");
        Console.WriteLine();
        var list = Log(new[] { 1, 2, 3 }, "x").ToList();
        Console.WriteLine();
        Console.WriteLine(list.Count);
        var first = Naturals().First(n => n > 2);
        Console.WriteLine(" first=" + first);
    }
}
