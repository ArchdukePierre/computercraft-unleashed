using System;
using System.Collections.Generic;
using System.Linq;

static class Algo
{
    public static void Swap<T>(T[] a, int i, int j) => (a[i], a[j]) = (a[j], a[i]);

    public static void BubbleSort<T>(T[] a, Comparison<T> cmp)
    {
        for (int i = 0; i < a.Length; i++)
            for (int j = 0; j + 1 < a.Length - i; j++)
                if (cmp(a[j], a[j + 1]) > 0) Swap(a, j, j + 1);
    }

    public static Dictionary<TKey, List<TValue>> GroupInto<TKey, TValue>(IEnumerable<TValue> items, Func<TValue, TKey> key) where TKey : notnull
    {
        var d = new Dictionary<TKey, List<TValue>>();
        foreach (var x in items)
        {
            var k = key(x);
            if (!d.TryGetValue(k, out var list)) d[k] = list = new List<TValue>();
            list.Add(x);
        }
        return d;
    }

    public static T? FirstOrNull<T>(IEnumerable<T> xs, Predicate<T> p) where T : class
    {
        foreach (var x in xs) if (p(x)) return x;
        return null;
    }

    public static (T Min, T Max) MinMax<T>(IEnumerable<T> xs) where T : IComparable<T>
    {
        var e = xs.GetEnumerator();
        e.MoveNext();
        T min = e.Current, max = e.Current;
        while (e.MoveNext())
        {
            if (e.Current.CompareTo(min) < 0) min = e.Current;
            if (e.Current.CompareTo(max) > 0) max = e.Current;
        }
        return (min, max);
    }
}

class Program
{
    static void Main()
    {
        var a = new[] { 5, 2, 8, 1, 9 };
        Algo.BubbleSort(a, (x, y) => x - y);
        Console.WriteLine(string.Join(",", a));
        var words = new[] { "pear", "plum", "apple", "avocado", "fig" };
        foreach (var (k, v) in Algo.GroupInto(words, w => w[0])) Console.Write($"{k}:{string.Join("/", v)} ");
        Console.WriteLine();
        Console.WriteLine(Algo.FirstOrNull(words, w => w.Length > 5) ?? "none");
        Console.WriteLine(Algo.FirstOrNull(words, w => w.Length > 50) ?? "none");
        Console.WriteLine(Algo.MinMax(words) + " " + Algo.MinMax(new[] { 3.5, -1.0, 2.0 }));
    }
}
