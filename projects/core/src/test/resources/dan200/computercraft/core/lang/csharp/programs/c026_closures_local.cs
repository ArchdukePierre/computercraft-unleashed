using System;
using System.Collections.Generic;

class Program
{
    static Func<int> MakeCounter()
    {
        int count = 0;
        return () => ++count;
    }

    static void Main()
    {
        var c1 = MakeCounter();
        var c2 = MakeCounter();
        Console.WriteLine(c1() + " " + c1() + " " + c1() + " " + c2());
        int total = 0;
        void Add(int x) => total += x;
        Add(5);
        Add(10);
        Console.WriteLine(total);
        int Fact(int n) => n <= 1 ? 1 : n * Fact(n - 1);
        Console.WriteLine(Fact(10));
        var funcs = new List<Func<int>>();
        for (int i = 0; i < 3; i++) funcs.Add(() => i * 10);
        foreach (var f in funcs) Console.Write(f() + " ");
        Console.WriteLine();
        var funcs2 = new List<Func<int>>();
        foreach (var i in new[] { 1, 2, 3 }) funcs2.Add(() => i * 10);
        foreach (var f in funcs2) Console.Write(f() + " ");
        Console.WriteLine();
        Func<int, Func<int, int>> adder = a => b => a + b;
        Console.WriteLine(adder(3)(4));
        static int Pure(int x) => x * x;
        Console.WriteLine(Pure(9));
    }
}
