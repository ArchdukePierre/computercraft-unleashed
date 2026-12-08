using System;
using System.Collections.Generic;
using System.Linq;

delegate int BinOp(int a, int b);
delegate void Notify(string msg);

class Program
{
    static int Apply(BinOp op, int a, int b) => op(a, b);
    static int Add(int a, int b) => a + b;

    static Func<int, int> Compose(Func<int, int> f, Func<int, int> g) => x => g(f(x));
    static Func<int, Func<int, int>> Curry(Func<int, int, int> f) => a => b => f(a, b);

    static void Main()
    {
        BinOp mul = (a, b) => a * b;
        BinOp add = Add;
        Console.WriteLine(Apply(mul, 6, 7) + " " + Apply(add, 6, 7) + " " + Apply((a, b) => a - b, 6, 7));
        Notify log = m => Console.WriteLine("log: " + m);
        log += m => Console.WriteLine("audit: " + m.ToUpper());
        log("saved");
        log -= log;
        Console.WriteLine(log == null);
        Func<int, int> inc = x => x + 1, dbl = x => x * 2;
        Console.WriteLine(Compose(inc, dbl)(5) + " " + Compose(dbl, inc)(5) + " " + Curry((a, b) => a * 10 + b)(4)(2));
        var ops = new Dictionary<string, Func<double, double, double>>
        {
            ["+"] = (a, b) => a + b, ["-"] = (a, b) => a - b, ["*"] = (a, b) => a * b, ["/"] = (a, b) => a / b,
        };
        foreach (var kv in ops) Console.Write(kv.Key + "=" + kv.Value(9, 4) + " ");
        Console.WriteLine();
        var actions = new List<Action>();
        for (int i = 0; i < 3; i++)
        {
            int copy = i;
            actions.Add(() => Console.Write(copy + " "));
        }
        foreach (var a in actions) a();
        Console.WriteLine();
        Predicate<string> isEmpty = string.IsNullOrEmpty;
        Converter<int, string> toHex = n => n.ToString("X");
        Comparison<string> byLen = (a, b) => a.Length.CompareTo(b.Length);
        var words = new List<string> { "ccc", "a", "bb" };
        words.Sort(byLen);
        Console.WriteLine(isEmpty("") + " " + toHex(255) + " " + string.Join(",", words) + " " + string.Join(",", new List<int> { 10, 11 }.ConvertAll(toHex)));
        Func<int> counter = MakeCounter();
        counter(); counter();
        Console.WriteLine(counter());
        Action<string, int> repeat = (s, n) => Console.WriteLine(string.Concat(Enumerable.Repeat(s, n)));
        repeat("ab", 3);
        Func<int, bool> isEven = n => n % 2 == 0;
        Console.WriteLine(string.Join(",", Enumerable.Range(1, 10).Where(isEven).Select(n => n * n)));
        Func<string, int> parse = int.Parse;
        Console.WriteLine(parse("123") + 1);
        var memo = new Dictionary<int, long>();
        Func<int, long> fib = null!;
        fib = n => n < 2 ? n : memo.TryGetValue(n, out var v) ? v : memo[n] = fib(n - 1) + fib(n - 2);
        Console.WriteLine(fib(60));
    }

    static Func<int> MakeCounter()
    {
        int count = 0;
        return () => ++count;
    }
}
