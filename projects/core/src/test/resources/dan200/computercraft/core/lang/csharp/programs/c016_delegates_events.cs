using System;
using System.Collections.Generic;

class Counter
{
    public event Action<int>? Changed;
    private int value;
    public void Increment()
    {
        value++;
        Changed?.Invoke(value);
    }
}

class Program
{
    delegate int BinOp(int a, int b);

    static int Apply(BinOp op, int x, int y) => op(x, y);
    static int Sub(int a, int b) => a - b;

    static void Main()
    {
        BinOp add = (a, b) => a + b;
        Console.WriteLine(Apply(add, 3, 4));
        Console.WriteLine(Apply(Sub, 3, 4));
        Func<int, int> twice = x => x * 2;
        Func<int, int> inc = x => x + 1;
        Func<int, int> both = x => inc(twice(x));
        Console.WriteLine(both(5));
        Action<string> log = s => Console.WriteLine("log: " + s);
        log += s => Console.WriteLine("LOG: " + s.ToUpper());
        log("hi");
        var c = new Counter();
        c.Changed += v => Console.WriteLine("changed to " + v);
        c.Increment();
        c.Increment();
        Predicate<int> even = n => n % 2 == 0;
        Console.WriteLine(even(4) + " " + even(5));
        var actions = new List<Action>();
        for (int i = 0; i < 3; i++)
        {
            int copy = i;
            actions.Add(() => Console.Write(copy + " "));
        }
        foreach (var a in actions) a();
        Console.WriteLine();
        Comparison<string> byLen = (x, y) => x.Length.CompareTo(y.Length);
        var words = new List<string> { "ccc", "a", "bb" };
        words.Sort(byLen);
        Console.WriteLine(string.Join(" ", words));
    }
}
