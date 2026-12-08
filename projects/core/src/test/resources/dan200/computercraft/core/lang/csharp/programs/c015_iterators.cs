using System;
using System.Collections.Generic;
using System.Linq;

class Program
{
    static IEnumerable<int> Fib()
    {
        int a = 0, b = 1;
        while (true)
        {
            yield return a;
            (a, b) = (b, a + b);
        }
    }

    static IEnumerable<string> Words(string text)
    {
        Console.WriteLine("start");
        foreach (var w in text.Split(' '))
        {
            if (w == "stop") yield break;
            yield return w.ToUpper();
        }
        Console.WriteLine("end");
    }

    static IEnumerable<T> Every<T>(IEnumerable<T> src, int n)
    {
        int i = 0;
        foreach (var x in src)
        {
            if (i++ % n == 0) yield return x;
        }
    }

    static void Main()
    {
        Console.WriteLine(string.Join(" ", Fib().Take(12)));
        var w = Words("one two stop three");
        Console.WriteLine("before");
        foreach (var x in w) Console.WriteLine(x);
        Console.WriteLine(string.Join(",", Words("a b")));
        Console.WriteLine(string.Join(",", Every(Enumerable.Range(0, 20), 5)));
        var e = Fib().GetEnumerator();
        e.MoveNext(); e.MoveNext(); e.MoveNext();
        Console.WriteLine(e.Current);
    }
}
