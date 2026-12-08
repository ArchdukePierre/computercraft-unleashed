using System;
using System.Collections.Generic;

static class Registry<T>
{
    private static readonly List<T> items = new();
    public static int Count => items.Count;
    public static void Add(T item) => items.Add(item);
    public static T Last => items[^1];
}

class Memo
{
    private readonly Dictionary<int, long> cache = new();
    public int Hits { get; private set; }
    public long Fib(int n)
    {
        if (n < 2) return n;
        if (cache.TryGetValue(n, out var v)) { Hits++; return v; }
        var r = Fib(n - 1) + Fib(n - 2);
        cache[n] = r;
        return r;
    }
}

class Program
{
    static void Main()
    {
        Registry<int>.Add(1);
        Registry<int>.Add(2);
        Console.WriteLine(Registry<int>.Count + " " + Registry<int>.Last);
        var m = new Memo();
        Console.WriteLine(m.Fib(70) + " hits=" + m.Hits);
    }
}
