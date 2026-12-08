using System;
using System.Collections.Generic;
using System.Linq;

class Program
{
    static void Main()
    {
        var adders = new List<Func<int, int>>();
        for (int i = 1; i <= 3; i++)
        {
            int n = i * 10;
            adders.Add(x => x + n);
        }
        Console.WriteLine(string.Join(",", adders.Select(f => f(1))));
        int counter = 0;
        Action inc = () => counter++;
        inc(); inc(); inc();
        Console.WriteLine(counter);
        Func<Func<int>> makeCounter = () => { int c = 0; return () => ++c; };
        var c1 = makeCounter();
        var c2 = makeCounter();
        Console.WriteLine($"{c1()} {c1()} {c2()} {c1()}");
        var fns = Enumerable.Range(0, 3).Select(i => (Func<int>)(() => i * i)).ToList();
        Console.WriteLine(string.Join(" ", fns.Select(f => f())));
        string msg = "before";
        Action show = () => Console.WriteLine(msg);
        msg = "after";
        show();
    }
}
